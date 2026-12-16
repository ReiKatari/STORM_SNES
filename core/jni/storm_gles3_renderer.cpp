#ifdef ANDROID

#include <GLES3/gl3.h>
#include <android/log.h>
#include "storm_snes_core.h"
#include "storm_internal.hpp"
#include "storm_postprocess.hpp"
#include "storm_gles3_shaders.hpp"
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>

namespace storm {

extern bool librashader_apply_gl(GLuint src_tex, uint32_t src_w, uint32_t src_h,
                                 int vp_x, int vp_y, uint32_t vp_w, uint32_t vp_h, int rotation_deg,
                                 float target_fps, GLuint out_fbo);
extern void librashader_reset_gl();

static std::mutex g_gles_ver_mu;
static std::string g_gles_version_str;
static std::string g_gles_cache_dir;

static std::string current_cache_dir() {
    std::lock_guard<std::mutex> lock(g_gles_ver_mu);
    return g_gles_cache_dir;
}

void gles_set_cache_dir(const std::string& cache_dir) {
    std::lock_guard<std::mutex> lock(g_gles_ver_mu);
    g_gles_cache_dir = cache_dir;
}

int gles_clear_shader_cache() {
    return gles_clear_cache_dir(current_cache_dir());
}

std::string gles_get_version_string() {
    std::lock_guard<std::mutex> lock(g_gles_ver_mu);
    return g_gles_version_str;
}

static void parse_gles_version(const char* ver, int& out_major, int& out_minor) {
    out_major = 2;
    out_minor = 0;
    if (!ver) return;
    for (const char* p = ver; *p; ++p) {
        if (*p >= '0' && *p <= '9' && p[1] == '.' && p[2] >= '0' && p[2] <= '9') {
            out_major = *p - '0';
            out_minor = p[2] - '0';
            return;
        }
    }
}

class Gles3Renderer {
public:
    bool init(const std::string& shader_source) {
        destroy();

        const GLubyte* gl_ver = glGetString(GL_VERSION);
        const char* gl_ver_cstr = reinterpret_cast<const char*>(gl_ver);
        if (gl_ver_cstr) {
            std::lock_guard<std::mutex> lock(g_gles_ver_mu);
            g_gles_version_str = gl_ver_cstr;
        }
        parse_gles_version(gl_ver_cstr, gl_major_, gl_minor_);
        is_gles3_ = (gl_major_ >= 3);

        const std::string cache_dir = current_cache_dir();
        const uint32_t settings_flags = is_gles3_ ? 1u : 0u;
        if (!is_gles3_) {
            prog_ = link_program(
                cache_dir, kGles2VertexShader, kGles2FragmentShader,
                false, gl_major_, gl_minor_, settings_flags);
        } else {
            std::string body = shader_source.empty()
                ? std::string(kFallbackShader)
                : strip_version_directive(shader_source);

            std::string vs_src = "#version 300 es\n#define STORM_VERTEX_SHADER\n" + body;
            std::string fs_src = "#version 300 es\n#define STORM_FRAGMENT_SHADER\n" + body;

            prog_ = link_program(cache_dir, vs_src.c_str(), fs_src.c_str(), true, gl_major_, gl_minor_, settings_flags);
            if (!prog_ && !shader_source.empty()) {
                std::string fb(kFallbackShader);
                prog_ = link_program(
                    cache_dir,
                    ("#version 300 es\n#define STORM_VERTEX_SHADER\n" + fb).c_str(),
                    ("#version 300 es\n#define STORM_FRAGMENT_SHADER\n" + fb).c_str(),
                    true, gl_major_, gl_minor_, settings_flags);
            }
        }
        if (!prog_) return false;

        // Lazy-compile optional Frame Gen, AMD FSR 1/3, and 2.5D Depth programs only on first use
        glGenTextures(2, tex_);
        for (int i = 0; i < 2; ++i) {
            glBindTexture(GL_TEXTURE_2D, tex_[i]);
            set_tex_clamp_params(GL_NEAREST);
        }

        static const float kQuadFlipped[4][16] = {
            { -1.0f,-1.0f, 0.0f, 1.0f,   1.0f,-1.0f, 1.0f, 1.0f,  -1.0f, 1.0f, 0.0f, 0.0f,   1.0f, 1.0f, 1.0f, 0.0f }, // 0
            { -1.0f,-1.0f, 1.0f, 1.0f,   1.0f,-1.0f, 1.0f, 0.0f,  -1.0f, 1.0f, 0.0f, 1.0f,   1.0f, 1.0f, 0.0f, 0.0f }, // 90 CW
            { -1.0f,-1.0f, 1.0f, 0.0f,   1.0f,-1.0f, 0.0f, 0.0f,  -1.0f, 1.0f, 1.0f, 1.0f,   1.0f, 1.0f, 0.0f, 1.0f }, // 180
            { -1.0f,-1.0f, 0.0f, 0.0f,   1.0f,-1.0f, 0.0f, 1.0f,  -1.0f, 1.0f, 1.0f, 0.0f,   1.0f, 1.0f, 1.0f, 1.0f }, // 270 CW
        };
        static const float kQuadUnflipped[4][16] = {
            { -1.0f,-1.0f, 0.0f, 0.0f,   1.0f,-1.0f, 1.0f, 0.0f,  -1.0f, 1.0f, 0.0f, 1.0f,   1.0f, 1.0f, 1.0f, 1.0f }, // 0
            { -1.0f,-1.0f, 1.0f, 0.0f,   1.0f,-1.0f, 1.0f, 1.0f,  -1.0f, 1.0f, 0.0f, 0.0f,   1.0f, 1.0f, 0.0f, 1.0f }, // 90 CW
            { -1.0f,-1.0f, 1.0f, 1.0f,   1.0f,-1.0f, 0.0f, 1.0f,  -1.0f, 1.0f, 1.0f, 0.0f,   1.0f, 1.0f, 0.0f, 0.0f }, // 180
            { -1.0f,-1.0f, 0.0f, 1.0f,   1.0f,-1.0f, 0.0f, 0.0f,  -1.0f, 1.0f, 1.0f, 1.0f,   1.0f, 1.0f, 1.0f, 0.0f }, // 270 CW
        };
        if (is_gles3_) {
            glGenVertexArrays(4, vao_rot_);
            glGenVertexArrays(4, vao_fbo_rot_);
            glGenBuffers(4, vbo_fbo_rot_);
        }
        glGenBuffers(4, vbo_rot_);
        for (int r = 0; r < 4; ++r) {
            upload_quad(vao_rot_[r], vbo_rot_[r], kQuadFlipped[r], sizeof(kQuadFlipped[r]), is_gles3_);
            if (is_gles3_) {
                upload_quad(vao_fbo_rot_[r], vbo_fbo_rot_[r], kQuadUnflipped[r], sizeof(kQuadUnflipped[r]), true);
            }
        }
        if (is_gles3_) glBindVertexArray(0);

        loc_tex_ = glGetUniformLocation(prog_, "u_tex");
        loc_prev_tex_ = glGetUniformLocation(prog_, "u_prev_tex");
        loc_lcd_size_ = glGetUniformLocation(prog_, "u_emu_lcd_size");
        loc_render_size_ = glGetUniformLocation(prog_, "u_render_size");
        loc_display_mode_ = glGetUniformLocation(prog_, "u_display_mode");
        loc_grayscale_ = glGetUniformLocation(prog_, "u_lcd_is_grayscale");
        loc_integer_ = glGetUniformLocation(prog_, "u_integer_scaling");
        loc_cc_strength_ = glGetUniformLocation(prog_, "u_color_correction_strength");
        loc_red_ = glGetUniformLocation(prog_, "u_red_color");
        loc_green_ = glGetUniformLocation(prog_, "u_green_color");
        loc_blue_ = glGetUniformLocation(prog_, "u_blue_color");
        loc_gamma_ = glGetUniformLocation(prog_, "u_input_gamma");
        loc_contrast_ = glGetUniformLocation(prog_, "u_contrast");
        loc_brightness_ = glGetUniformLocation(prog_, "u_brightness");
        loc_ghosting_ = glGetUniformLocation(prog_, "u_ghosting");

        has_cur_ = false;
        has_prev_ = false;
        history_valid_ = false;
        last_uploaded_seq_ = 0;
        fsr3_frame_idx_ = 0;
        return true;
    }

    void resize(int surface_w, int surface_h) {
        if (surface_w <= 0 || surface_h <= 0) return;
        surface_w_ = surface_w;
        surface_h_ = surface_h;
    }

    void render(const uint32_t* rgba, int w, int h,
                int vp_x, int vp_y, int vp_w, int vp_h,
                int display_mode, float ghosting, float cc_strength,
                bool is_grayscale, bool integer_scaling,
                int cc_mode = 0, float target_fps = 60.0988f) {
        if (!prog_ || surface_w_ <= 0 || surface_h_ <= 0) return;

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glDisable(GL_SCISSOR_TEST);
        glDisable(GL_BLEND);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_CULL_FACE);
        glViewport(0, 0, surface_w_, surface_h_);
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);

        if (!rgba || w <= 0 || h <= 0 || vp_w <= 0 || vp_h <= 0) return;

        if (w != last_w_ || h != last_h_) {
            has_cur_ = false;
            has_prev_ = false;
            history_valid_ = false;
            last_uploaded_seq_ = 0;
            fsr3_frame_idx_ = 0;
            last_w_ = w;
            last_h_ = h;
        }

        const PostProcessParams post = get_post_process_params();
        const bool fg_midpoint = is_gles3_ &&
                                 post.frame_gen_enabled &&
                                 post.frame_gen_alpha > 0.01f &&
                                 post.frame_gen_alpha < 0.99f;

        const uint64_t cur_seq = pp_get_frame_seq();
        const bool need_upload = !has_cur_ || !has_prev_ || (last_uploaded_seq_ != cur_seq) ||
                                 (tex_w_[cur_tex_] != w) || (tex_h_[cur_tex_] != h);
        if (need_upload) {
            if (has_cur_) cur_tex_ ^= 1;
            int prev_idx = cur_tex_ ^ 1;
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, tex_[cur_tex_]);
            if (tex_w_[cur_tex_] != w || tex_h_[cur_tex_] != h) {
                const GLint internal_fmt = is_gles3_ ? GL_RGBA8 : GL_RGBA;
                glTexImage2D(GL_TEXTURE_2D, 0, internal_fmt, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
                tex_w_[cur_tex_] = w;
                tex_h_[cur_tex_] = h;
            } else if (is_gles3_) {
                upload_texture_pbo(rgba, w, h);
            } else {
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
            }
            has_cur_ = true;
            last_uploaded_seq_ = cur_seq;
            if (is_gles3_ && (!has_prev_ || tex_w_[prev_idx] != w || tex_h_[prev_idx] != h)) {
                glBindTexture(GL_TEXTURE_2D, tex_[prev_idx]);
                if (tex_w_[prev_idx] != w || tex_h_[prev_idx] != h) {
                    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
                    tex_w_[prev_idx] = w;
                    tex_h_[prev_idx] = h;
                } else {
                    glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
                }
                has_prev_ = true;
            } else if (!is_gles3_) {
                has_prev_ = true;
            }
        }

        int prev = cur_tex_ ^ 1;
        GLuint input_tex = tex_[cur_tex_];
        const int rot_idx = ((rotation_deg_ / 90) & 3);
        const ColorCorrectionProfile& cc_prof = get_color_correction_profile(cc_mode);
        const float eff_cc_strength = (cc_mode == STORM_COLOR_CORRECTION_DISABLED) ? 0.0f : std::clamp(cc_strength, 0.0f, 1.0f);

        if (!is_gles3_) {
            const GLenum gles2_filter = (display_mode == STORM_VIDEO_FILTER_BILINEAR ||
                                         display_mode == STORM_VIDEO_FILTER_CRT_SCANLINES ||
                                         display_mode == STORM_VIDEO_FILTER_SHARP_BILINEAR)
                ? GL_LINEAR : GL_NEAREST;
            glBindTexture(GL_TEXTURE_2D, input_tex);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, gles2_filter);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, gles2_filter);

            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glViewport(vp_x, vp_y, vp_w, vp_h);
            glUseProgram(prog_);
            if (loc_tex_ >= 0) {
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, input_tex);
                glUniform1i(loc_tex_, 0);
            }
            if (loc_lcd_size_ >= 0) glUniform2f(loc_lcd_size_, static_cast<float>(w), static_cast<float>(h));
            if (loc_render_size_ >= 0) glUniform2f(loc_render_size_, static_cast<float>(vp_w), static_cast<float>(vp_h));
            if (loc_display_mode_ >= 0) glUniform1i(loc_display_mode_, display_mode);
            if (loc_grayscale_ >= 0) glUniform1f(loc_grayscale_, is_grayscale ? 1.0f : 0.0f);
            if (loc_cc_strength_ >= 0) glUniform1f(loc_cc_strength_, eff_cc_strength);
            if (loc_red_ >= 0) glUniform3f(loc_red_, cc_prof.matrix[0], cc_prof.matrix[3], cc_prof.matrix[6]);
            if (loc_green_ >= 0) glUniform3f(loc_green_, cc_prof.matrix[1], cc_prof.matrix[4], cc_prof.matrix[7]);
            if (loc_blue_ >= 0) glUniform3f(loc_blue_, cc_prof.matrix[2], cc_prof.matrix[5], cc_prof.matrix[8]);
            if (loc_gamma_ >= 0) glUniform1f(loc_gamma_, cc_prof.gamma);
            if (loc_contrast_ >= 0) glUniform1f(loc_contrast_, cc_prof.contrast);
            if (loc_brightness_ >= 0) glUniform1f(loc_brightness_, cc_prof.brightness);
            draw_quad(vao_rot_[rot_idx], vbo_rot_[rot_idx], false);
            return;
        }

        if (fg_midpoint && ensure_fg_prog() && ensure_fg_fbo(w, h)) {
            glBindFramebuffer(GL_FRAMEBUFFER, fbo_fg_);
            glViewport(0, 0, w, h);
            glUseProgram(prog_fg_);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, tex_[prev]);
            if (fg_loc_.prev >= 0) glUniform1i(fg_loc_.prev, 0);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, tex_[cur_tex_]);
            if (fg_loc_.cur >= 0) glUniform1i(fg_loc_.cur, 1);
            if (fg_loc_.texel >= 0) glUniform2f(fg_loc_.texel, 1.0f / static_cast<float>(w), 1.0f / static_cast<float>(h));
            if (fg_loc_.alpha >= 0) glUniform1f(fg_loc_.alpha, post.frame_gen_alpha);
            glBindVertexArray(vao_fbo_rot_[0]);
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            input_tex = tex_fg_;
        }

        const bool use_depth = (post.depth_3d_mode != 0) && ensure_depth3d_prog() && ensure_depth_fbo(vp_w, vp_h);
        const GLuint out_fbo = use_depth ? fbo_depth_ : 0;
        const int out_x = use_depth ? 0 : vp_x;
        const int out_y = use_depth ? 0 : vp_y;

        // If Depth3D follows librashader, librashader rotates in apply_gl and Depth3D draws unrotated onto screen; otherwise Depth3D applies rot_idx
        const int libra_rot = rotation_deg_;
        if (librashader_apply_gl(input_tex, static_cast<uint32_t>(w), static_cast<uint32_t>(h),
                                 out_x, out_y, static_cast<uint32_t>(vp_w), static_cast<uint32_t>(vp_h),
                                 libra_rot, target_fps, out_fbo)) {
            if (use_depth) draw_depth3d_to_screen(vp_x, vp_y, vp_w, vp_h, post, 0);
            return;
        }

        int eff_fsr = post.fsr_mode;
        if (eff_fsr == 0) {
            if (display_mode == STORM_VIDEO_FILTER_FSR1) eff_fsr = 1;
            else if (display_mode == STORM_VIDEO_FILTER_FSR3) eff_fsr = 2;
        }

        if (eff_fsr == 1 || eff_fsr == 2) {
            float q_scale = fsr_quality_scale(post.fsr_quality);
            int desired_w = static_cast<int>(std::lround(static_cast<float>(vp_w) * q_scale));
            int desired_h = static_cast<int>(std::lround(static_cast<float>(vp_h) * q_scale));
            int st_w = std::max(1, std::clamp(desired_w, std::min(w, vp_w), std::max(w, vp_w)));
            int st_h = std::max(1, std::clamp(desired_h, std::min(h, vp_h), std::max(h, vp_h)));
            float sharp = std::clamp(post.rcas_sharpness + fsr_quality_sharpness_bias(post.fsr_quality), 0.0f, 1.0f);

            if (eff_fsr == 1 && ensure_fsr1_progs() && ensure_stage_fbos(st_w, st_h, false)) {
                glBindFramebuffer(GL_FRAMEBUFFER, fbo_stage1_);
                glViewport(0, 0, st_w, st_h);
                glUseProgram(prog_easu_);
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, input_tex);
                if (easu_loc_.tex >= 0) glUniform1i(easu_loc_.tex, 0);
                glActiveTexture(GL_TEXTURE1);
                glBindTexture(GL_TEXTURE_2D, tex_[prev]);
                if (easu_loc_.prev >= 0) glUniform1i(easu_loc_.prev, 1);
                if (easu_loc_.src_size >= 0) glUniform2f(easu_loc_.src_size, static_cast<float>(w), static_cast<float>(h));
                if (easu_loc_.inv_src >= 0) glUniform2f(easu_loc_.inv_src, 1.0f / static_cast<float>(w), 1.0f / static_cast<float>(h));
                if (easu_loc_.ghosting >= 0) glUniform1f(easu_loc_.ghosting, std::clamp(ghosting, 0.0f, 1.0f));
                glBindVertexArray(vao_fbo_rot_[0]);
                glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);

                draw_rcas_to_target(out_fbo, out_x, out_y, vp_w, vp_h, st_w, st_h, sharp, eff_cc_strength, cc_prof, use_depth ? 0 : rot_idx);
                if (use_depth) draw_depth3d_to_screen(vp_x, vp_y, vp_w, vp_h, post, rot_idx);
                return;
            }

            if (eff_fsr == 2 && ensure_fsr3_progs() && ensure_stage_fbos(st_w, st_h, true)) {
                float jx = (halton_seq((fsr3_frame_idx_ & 15) + 1, 2) - 0.5f) * 0.5f;
                float jy = (halton_seq((fsr3_frame_idx_ & 15) + 1, 3) - 0.5f) * 0.5f;

                glBindFramebuffer(GL_FRAMEBUFFER, fbo_stage1_);
                glViewport(0, 0, st_w, st_h);
                glUseProgram(prog_temporal_);
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, input_tex);
                if (temp_loc_.tex >= 0) glUniform1i(temp_loc_.tex, 0);
                glActiveTexture(GL_TEXTURE1);
                glBindTexture(GL_TEXTURE_2D, tex_[prev]);
                if (temp_loc_.prev >= 0) glUniform1i(temp_loc_.prev, 1);
                glActiveTexture(GL_TEXTURE2);
                glBindTexture(GL_TEXTURE_2D, tex_history_);
                if (temp_loc_.history >= 0) glUniform1i(temp_loc_.history, 2);
                if (temp_loc_.src_size >= 0) glUniform2f(temp_loc_.src_size, static_cast<float>(w), static_cast<float>(h));
                if (temp_loc_.inv_src >= 0) glUniform2f(temp_loc_.inv_src, 1.0f / static_cast<float>(w), 1.0f / static_cast<float>(h));
                if (temp_loc_.inv_stage >= 0) glUniform2f(temp_loc_.inv_stage, 1.0f / static_cast<float>(st_w), 1.0f / static_cast<float>(st_h));
                if (temp_loc_.jitter >= 0) glUniform2f(temp_loc_.jitter, jx, jy);
                if (temp_loc_.reset >= 0) glUniform1f(temp_loc_.reset, history_valid_ ? 0.0f : 1.0f);
                if (temp_loc_.ghosting >= 0) glUniform1f(temp_loc_.ghosting, std::clamp(ghosting, 0.0f, 1.0f));
                glBindVertexArray(vao_fbo_rot_[0]);
                glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);

                draw_rcas_to_target(out_fbo, out_x, out_y, vp_w, vp_h, st_w, st_h, sharp, eff_cc_strength, cc_prof, use_depth ? 0 : rot_idx);
                if (use_depth) draw_depth3d_to_screen(vp_x, vp_y, vp_w, vp_h, post, rot_idx);

                std::swap(fbo_stage1_, fbo_history_);
                std::swap(tex_stage1_, tex_history_);
                history_valid_ = true;
                fsr3_frame_idx_ = (fsr3_frame_idx_ + 1) & 15;
                return;
            }
        }

        glBindFramebuffer(GL_FRAMEBUFFER, out_fbo);
        glViewport(out_x, out_y, vp_w, vp_h);
        glUseProgram(prog_);

        if (loc_tex_ >= 0) {
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, input_tex);
            glUniform1i(loc_tex_, 0);
        }
        if (loc_prev_tex_ >= 0) {
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, tex_[prev]);
            glUniform1i(loc_prev_tex_, 1);
        }
        if (loc_lcd_size_ >= 0) glUniform2f(loc_lcd_size_, static_cast<float>(w), static_cast<float>(h));
        if (loc_render_size_ >= 0) glUniform2f(loc_render_size_, static_cast<float>(vp_w), static_cast<float>(vp_h));
        if (loc_display_mode_ >= 0) glUniform1i(loc_display_mode_, display_mode);
        if (loc_grayscale_ >= 0) glUniform1f(loc_grayscale_, is_grayscale ? 1.0f : 0.0f);
        if (loc_integer_ >= 0) glUniform1f(loc_integer_, integer_scaling ? 1.0f : 0.0f);
        if (loc_ghosting_ >= 0) glUniform1f(loc_ghosting_, std::clamp(ghosting, 0.0f, 1.0f));
        if (loc_cc_strength_ >= 0) glUniform1f(loc_cc_strength_, eff_cc_strength);
        if (loc_red_ >= 0) glUniform3f(loc_red_, cc_prof.matrix[0], cc_prof.matrix[3], cc_prof.matrix[6]);
        if (loc_green_ >= 0) glUniform3f(loc_green_, cc_prof.matrix[1], cc_prof.matrix[4], cc_prof.matrix[7]);
        if (loc_blue_ >= 0) glUniform3f(loc_blue_, cc_prof.matrix[2], cc_prof.matrix[5], cc_prof.matrix[8]);
        if (loc_gamma_ >= 0) glUniform1f(loc_gamma_, cc_prof.gamma);
        if (loc_contrast_ >= 0) glUniform1f(loc_contrast_, cc_prof.contrast);
        if (loc_brightness_ >= 0) glUniform1f(loc_brightness_, cc_prof.brightness);

        draw_quad(vao_rot_[use_depth ? 0 : rot_idx], vbo_rot_[use_depth ? 0 : rot_idx], is_gles3_);
        if (use_depth) draw_depth3d_to_screen(vp_x, vp_y, vp_w, vp_h, post, rot_idx);
    }

    void set_rotation(int deg) { rotation_deg_ = ((deg % 360) + 360) % 360; }

    void destroy() {
        librashader_reset_gl();
        destroy_fbos();
        if (vbo_fbo_rot_[0]) { glDeleteBuffers(4, vbo_fbo_rot_); std::memset(vbo_fbo_rot_, 0, sizeof(vbo_fbo_rot_)); }
        if (vao_fbo_rot_[0]) { glDeleteVertexArrays(4, vao_fbo_rot_); std::memset(vao_fbo_rot_, 0, sizeof(vao_fbo_rot_)); }
        if (pbo_[0] || pbo_[1]) { glDeleteBuffers(2, pbo_); pbo_[0] = pbo_[1] = 0; }
        pbo_bytes_ = 0;
        pbo_idx_ = 0;
        if (vbo_rot_[0]) { glDeleteBuffers(4, vbo_rot_); std::memset(vbo_rot_, 0, sizeof(vbo_rot_)); }
        if (vao_rot_[0]) { glDeleteVertexArrays(4, vao_rot_); std::memset(vao_rot_, 0, sizeof(vao_rot_)); }
        if (tex_[0] || tex_[1]) { glDeleteTextures(2, tex_); tex_[0] = tex_[1] = 0; }
        for (GLuint* p : {&prog_fg_, &prog_easu_, &prog_temporal_, &prog_rcas_, &prog_depth3d_, &prog_}) {
            if (*p) { glDeleteProgram(*p); *p = 0; }
        }
        tried_fg_ = tried_rcas_ = tried_easu_ = tried_temporal_ = tried_depth3d_ = false;
        fg_loc_ = {};
        easu_loc_ = {};
        temp_loc_ = {};
        rcas_loc_ = {};
        depth_loc_ = {};
        has_cur_ = has_prev_ = history_valid_ = false;
        last_uploaded_seq_ = 0;
        fsr3_frame_idx_ = 0;
        last_w_ = last_h_ = 0;
        tex_w_[0] = tex_w_[1] = tex_h_[0] = tex_h_[1] = 0;
    }

private:
    static void upload_quad(GLuint vao, GLuint vbo, const float* data, size_t bytes, bool use_vao) {
        if (use_vao) glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, static_cast<GLsizeiptr>(bytes), data, GL_STATIC_DRAW);
        if (use_vao) {
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 4 * sizeof(float), nullptr);
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, 4 * sizeof(float), reinterpret_cast<void*>(2 * sizeof(float)));
        }
        glBindBuffer(GL_ARRAY_BUFFER, 0);
    }

    static void draw_quad(GLuint vao, GLuint vbo, bool use_vao) {
        if (use_vao) {
            glBindVertexArray(vao);
        } else {
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 4 * sizeof(float), nullptr);
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, 4 * sizeof(float), reinterpret_cast<void*>(2 * sizeof(float)));
        }
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        if (!use_vao) {
            glBindBuffer(GL_ARRAY_BUFFER, 0);
        }
    }

    void upload_texture_pbo(const uint32_t* rgba, int w, int h) {
        const size_t bytes = static_cast<size_t>(w) * static_cast<size_t>(h) * sizeof(uint32_t);
        if (!pbo_[0]) glGenBuffers(2, pbo_);
        if (pbo_[0] && pbo_[1] && bytes > 0) {
            if (pbo_bytes_ != bytes) {
                for (int i = 0; i < 2; ++i) {
                    glBindBuffer(GL_PIXEL_UNPACK_BUFFER, pbo_[i]);
                    glBufferData(GL_PIXEL_UNPACK_BUFFER, static_cast<GLsizeiptr>(bytes), nullptr, GL_STREAM_DRAW);
                }
                pbo_bytes_ = bytes;
            }
            pbo_idx_ ^= 1;
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, pbo_[pbo_idx_]);
            void* mapped = glMapBufferRange(GL_PIXEL_UNPACK_BUFFER, 0, static_cast<GLsizeiptr>(bytes),
                                            GL_MAP_WRITE_BIT | GL_MAP_INVALIDATE_BUFFER_BIT);
            if (mapped) {
                std::memcpy(mapped, rgba, bytes);
                glUnmapBuffer(GL_PIXEL_UNPACK_BUFFER);
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
                glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
                return;
            }
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
        }
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
    }

    bool ensure_fg_prog() {
        if (prog_fg_) return true;
        if (tried_fg_) return false;
        tried_fg_ = true;
        prog_fg_ = link_program(current_cache_dir(), kPostVertexShader, kFrameGenFragmentShader);
        if (prog_fg_) {
            fg_loc_.prev = glGetUniformLocation(prog_fg_, "u_prev_tex");
            fg_loc_.cur = glGetUniformLocation(prog_fg_, "u_cur_tex");
            fg_loc_.texel = glGetUniformLocation(prog_fg_, "u_texel_size");
            fg_loc_.alpha = glGetUniformLocation(prog_fg_, "u_alpha");
        }
        return prog_fg_ != 0;
    }

    bool ensure_rcas_prog() {
        if (prog_rcas_) return true;
        if (tried_rcas_) return false;
        tried_rcas_ = true;
        prog_rcas_ = link_program(current_cache_dir(), kPostVertexShader, kFsrRcasFragmentShader);
        if (prog_rcas_) {
            rcas_loc_.tex = glGetUniformLocation(prog_rcas_, "u_tex");
            rcas_loc_.inv_tex = glGetUniformLocation(prog_rcas_, "u_inv_tex_size");
            rcas_loc_.sharp = glGetUniformLocation(prog_rcas_, "u_sharpness");
            rcas_loc_.cc = glGetUniformLocation(prog_rcas_, "u_color_correction_strength");
            rcas_loc_.red = glGetUniformLocation(prog_rcas_, "u_red_color");
            rcas_loc_.green = glGetUniformLocation(prog_rcas_, "u_green_color");
            rcas_loc_.blue = glGetUniformLocation(prog_rcas_, "u_blue_color");
            rcas_loc_.gamma = glGetUniformLocation(prog_rcas_, "u_input_gamma");
            rcas_loc_.contrast = glGetUniformLocation(prog_rcas_, "u_contrast");
            rcas_loc_.brightness = glGetUniformLocation(prog_rcas_, "u_brightness");
        }
        return prog_rcas_ != 0;
    }

    bool ensure_fsr1_progs() {
        if (!ensure_rcas_prog()) return false;
        if (prog_easu_) return true;
        if (tried_easu_) return false;
        tried_easu_ = true;
        prog_easu_ = link_program(current_cache_dir(), kPostVertexShader, kFsr1EasuFragmentShader);
        if (prog_easu_) {
            easu_loc_.tex = glGetUniformLocation(prog_easu_, "u_tex");
            easu_loc_.prev = glGetUniformLocation(prog_easu_, "u_prev_tex");
            easu_loc_.src_size = glGetUniformLocation(prog_easu_, "u_src_size");
            easu_loc_.inv_src = glGetUniformLocation(prog_easu_, "u_inv_src_size");
            easu_loc_.ghosting = glGetUniformLocation(prog_easu_, "u_ghosting");
        }
        return prog_easu_ != 0;
    }

    bool ensure_fsr3_progs() {
        if (!ensure_rcas_prog()) return false;
        if (prog_temporal_) return true;
        if (tried_temporal_) return false;
        tried_temporal_ = true;
        prog_temporal_ = link_program(current_cache_dir(), kPostVertexShader, kFsr3TemporalFragmentShader);
        if (prog_temporal_) {
            temp_loc_.tex = glGetUniformLocation(prog_temporal_, "u_tex");
            temp_loc_.prev = glGetUniformLocation(prog_temporal_, "u_prev_tex");
            temp_loc_.history = glGetUniformLocation(prog_temporal_, "u_history_tex");
            temp_loc_.src_size = glGetUniformLocation(prog_temporal_, "u_src_size");
            temp_loc_.inv_src = glGetUniformLocation(prog_temporal_, "u_inv_src_size");
            temp_loc_.inv_stage = glGetUniformLocation(prog_temporal_, "u_inv_stage_size");
            temp_loc_.jitter = glGetUniformLocation(prog_temporal_, "u_jitter");
            temp_loc_.reset = glGetUniformLocation(prog_temporal_, "u_reset_history");
            temp_loc_.ghosting = glGetUniformLocation(prog_temporal_, "u_ghosting");
        }
        return prog_temporal_ != 0;
    }

    bool ensure_depth3d_prog() {
        if (prog_depth3d_) return true;
        if (tried_depth3d_) return false;
        tried_depth3d_ = true;
        prog_depth3d_ = link_program(current_cache_dir(), kPostVertexShader, kDepth3dFragmentShader);
        if (prog_depth3d_) {
            depth_loc_.tex = glGetUniformLocation(prog_depth3d_, "u_tex");
            depth_loc_.inv_size = glGetUniformLocation(prog_depth3d_, "u_inv_size");
            depth_loc_.mode = glGetUniformLocation(prog_depth3d_, "u_depth_mode");
            depth_loc_.strength = glGetUniformLocation(prog_depth3d_, "u_strength");
            depth_loc_.tilt = glGetUniformLocation(prog_depth3d_, "u_tilt");
        }
        return prog_depth3d_ != 0;
    }

    bool ensure_depth_fbo(int w, int h) {
        if (w <= 0 || h <= 0) return false;
        if (fbo_depth_ && tex_depth_ && depth_w_ == w && depth_h_ == h) return true;
        if (!create_fbo_tex(fbo_depth_, tex_depth_, w, h, GL_LINEAR)) return false;
        depth_w_ = w;
        depth_h_ = h;
        return true;
    }

    void draw_depth3d_to_screen(int vp_x, int vp_y, int vp_w, int vp_h, const PostProcessParams& post, int rot_idx) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(vp_x, vp_y, vp_w, vp_h);
        glUseProgram(prog_depth3d_);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, tex_depth_);
        if (depth_loc_.tex >= 0) glUniform1i(depth_loc_.tex, 0);
        if (depth_loc_.inv_size >= 0) {
            glUniform2f(depth_loc_.inv_size, 1.0f / static_cast<float>(std::max(1, depth_w_)), 1.0f / static_cast<float>(std::max(1, depth_h_)));
        }
        if (depth_loc_.mode >= 0) glUniform1i(depth_loc_.mode, post.depth_3d_mode);
        if (depth_loc_.strength >= 0) glUniform1f(depth_loc_.strength, post.depth_3d_strength);
        if (depth_loc_.tilt >= 0) glUniform2f(depth_loc_.tilt, post.depth_tilt_x, post.depth_tilt_y);
        glBindVertexArray(vao_fbo_rot_[rot_idx & 3]);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    }

    static bool create_fbo_tex(GLuint& fbo, GLuint& tex, int w, int h, GLenum filter) {
        if (w <= 0 || h <= 0) return false;
        if (!fbo) glGenFramebuffers(1, &fbo);
        if (!tex) glGenTextures(1, &tex);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, tex);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
        set_tex_clamp_params(filter);
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0);
        GLenum st = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        return st == GL_FRAMEBUFFER_COMPLETE;
    }

    bool ensure_fg_fbo(int w, int h) {
        if (fbo_fg_ && tex_fg_ && fg_w_ == w && fg_h_ == h) return true;
        if (!create_fbo_tex(fbo_fg_, tex_fg_, w, h, GL_NEAREST)) return false;
        fg_w_ = w;
        fg_h_ = h;
        return true;
    }

    bool ensure_stage_fbos(int w, int h, bool need_history) {
        if (stage_w_ != w || stage_h_ != h || !fbo_stage1_ || !tex_stage1_) {
            if (!create_fbo_tex(fbo_stage1_, tex_stage1_, w, h, GL_LINEAR)) return false;
            if (need_history && !create_fbo_tex(fbo_history_, tex_history_, w, h, GL_LINEAR)) return false;
            stage_w_ = w;
            stage_h_ = h;
            history_valid_ = false;
            return true;
        }
        if (need_history && (!fbo_history_ || !tex_history_)) {
            if (!create_fbo_tex(fbo_history_, tex_history_, w, h, GL_LINEAR)) return false;
            history_valid_ = false;
        }
        return true;
    }

    void draw_rcas_to_target(GLuint target_fbo, int vp_x, int vp_y, int vp_w, int vp_h,
                             int st_w, int st_h, float sharp, float cc_strength,
                             const ColorCorrectionProfile& cc_prof, int rot_idx) {
        glBindFramebuffer(GL_FRAMEBUFFER, target_fbo);
        glViewport(vp_x, vp_y, vp_w, vp_h);
        glUseProgram(prog_rcas_);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, tex_stage1_);
        if (rcas_loc_.tex >= 0) glUniform1i(rcas_loc_.tex, 0);
        if (rcas_loc_.inv_tex >= 0) glUniform2f(rcas_loc_.inv_tex, 1.0f / static_cast<float>(st_w), 1.0f / static_cast<float>(st_h));
        if (rcas_loc_.sharp >= 0) glUniform1f(rcas_loc_.sharp, sharp);
        if (rcas_loc_.cc >= 0) glUniform1f(rcas_loc_.cc, std::clamp(cc_strength, 0.0f, 1.0f));
        if (rcas_loc_.red >= 0) glUniform3f(rcas_loc_.red, cc_prof.matrix[0], cc_prof.matrix[3], cc_prof.matrix[6]);
        if (rcas_loc_.green >= 0) glUniform3f(rcas_loc_.green, cc_prof.matrix[1], cc_prof.matrix[4], cc_prof.matrix[7]);
        if (rcas_loc_.blue >= 0) glUniform3f(rcas_loc_.blue, cc_prof.matrix[2], cc_prof.matrix[5], cc_prof.matrix[8]);
        if (rcas_loc_.gamma >= 0) glUniform1f(rcas_loc_.gamma, cc_prof.gamma);
        if (rcas_loc_.contrast >= 0) glUniform1f(rcas_loc_.contrast, cc_prof.contrast);
        if (rcas_loc_.brightness >= 0) glUniform1f(rcas_loc_.brightness, cc_prof.brightness);
        glBindVertexArray(vao_rot_[rot_idx & 3]);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    }

    void destroy_fbos() {
        for (GLuint* f : {&fbo_fg_, &fbo_stage1_, &fbo_history_, &fbo_depth_}) {
            if (*f) { glDeleteFramebuffers(1, f); *f = 0; }
        }
        for (GLuint* t : {&tex_fg_, &tex_stage1_, &tex_history_, &tex_depth_}) {
            if (*t) { glDeleteTextures(1, t); *t = 0; }
        }
        fg_w_ = fg_h_ = stage_w_ = stage_h_ = depth_w_ = depth_h_ = 0;
    }

    int gl_major_ = 3, gl_minor_ = 0;
    bool is_gles3_ = true;
    GLuint prog_ = 0, prog_fg_ = 0, prog_easu_ = 0, prog_temporal_ = 0, prog_rcas_ = 0, prog_depth3d_ = 0;
    bool tried_fg_ = false, tried_rcas_ = false, tried_easu_ = false, tried_temporal_ = false, tried_depth3d_ = false;
    GLuint tex_[2] = {0, 0}, pbo_[2] = {0, 0};
    size_t pbo_bytes_ = 0;
    int pbo_idx_ = 0;
    GLuint vao_rot_[4] = {}, vbo_rot_[4] = {}, vao_fbo_rot_[4] = {}, vbo_fbo_rot_[4] = {};
    GLuint fbo_fg_ = 0, tex_fg_ = 0;
    int fg_w_ = 0, fg_h_ = 0;
    GLuint fbo_stage1_ = 0, tex_stage1_ = 0, fbo_history_ = 0, tex_history_ = 0;
    int stage_w_ = 0, stage_h_ = 0;
    GLuint fbo_depth_ = 0, tex_depth_ = 0;
    int depth_w_ = 0, depth_h_ = 0;
    int cur_tex_ = 0;
    bool has_cur_ = false, has_prev_ = false, history_valid_ = false;
    uint64_t last_uploaded_seq_ = 0;
    int fsr3_frame_idx_ = 0, last_w_ = 0, last_h_ = 0;
    int tex_w_[2] = {0, 0}, tex_h_[2] = {0, 0};
    int surface_w_ = 1, surface_h_ = 1, rotation_deg_ = 0;

    GLint loc_tex_ = -1, loc_prev_tex_ = -1, loc_lcd_size_ = -1, loc_render_size_ = -1;
    GLint loc_display_mode_ = -1, loc_grayscale_ = -1, loc_integer_ = -1, loc_cc_strength_ = -1;
    GLint loc_red_ = -1, loc_green_ = -1, loc_blue_ = -1, loc_gamma_ = -1;
    GLint loc_contrast_ = -1, loc_brightness_ = -1, loc_ghosting_ = -1;
    FgUniforms fg_loc_{};
    EasuUniforms easu_loc_{};
    TempUniforms temp_loc_{};
    RcasUniforms rcas_loc_{};
    DepthUniforms depth_loc_{};
};

static Gles3Renderer g_gles3;

bool gles_init(const std::string& shader_source) { return g_gles3.init(shader_source); }
void gles_resize(int w, int h) { g_gles3.resize(w, h); }
void gles_set_rotation(int deg) { g_gles3.set_rotation(deg); }
void gles_render(const uint32_t* rgba, int w, int h, int vp_x, int vp_y, int vp_w, int vp_h,
                 int display_mode, float ghosting, float cc_strength, bool is_grayscale, bool integer_scaling,
                 int cc_mode = 0, float target_fps = 60.0988f) {
    g_gles3.render(rgba, w, h, vp_x, vp_y, vp_w, vp_h, display_mode, ghosting, cc_strength,
                   is_grayscale, integer_scaling, cc_mode, target_fps);
}
void gles_destroy() { g_gles3.destroy(); }

} // namespace storm

#endif // ANDROID
