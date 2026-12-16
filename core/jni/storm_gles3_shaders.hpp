#pragma once

#ifdef ANDROID

#include <GLES3/gl3.h>
#include <android/log.h>
#include "storm_postprocess.hpp"
#include <dirent.h>
#include <unistd.h>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <string>
#include <vector>

#ifndef LOGE
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "StormSnesGLES3", __VA_ARGS__)
#endif

namespace storm {

inline constexpr const char* kFallbackShader = R"GLSL(
#ifdef STORM_VERTEX_SHADER
layout(location = 0) in vec2 a_pos;
layout(location = 1) in vec2 a_uv;
out vec2 v_uv;
void main() {
    v_uv = a_uv;
    gl_Position = vec4(a_pos, 0.0, 1.0);
}
#endif
#ifdef STORM_FRAGMENT_SHADER
precision highp float;
uniform sampler2D u_tex;
in vec2 v_uv;
out vec4 frag_color;
void main() {
    frag_color = texture(u_tex, v_uv);
}
#endif
)GLSL";

inline constexpr const char* kGles2VertexShader = R"GLSL(#version 100
attribute vec2 a_pos;
attribute vec2 a_uv;
varying vec2 v_uv;
void main() {
    v_uv = a_uv;
    gl_Position = vec4(a_pos, 0.0, 1.0);
}
)GLSL";

inline constexpr const char* kGles2FragmentShader = R"GLSL(#version 100
precision mediump float;
uniform sampler2D u_tex;
uniform vec2 u_emu_lcd_size;
uniform vec2 u_render_size;
uniform int u_display_mode;
uniform float u_lcd_is_grayscale;
uniform float u_color_correction_strength;
uniform vec3 u_red_color;
uniform vec3 u_green_color;
uniform vec3 u_blue_color;
uniform float u_input_gamma;
uniform float u_contrast;
uniform float u_brightness;
varying vec2 v_uv;

void main() {
    vec3 col = texture2D(u_tex, v_uv).rgb;
    if (u_lcd_is_grayscale > 0.5) {
        float lum = dot(col, vec3(0.299, 0.587, 0.114));
        col = vec3(lum);
    }
    if (u_color_correction_strength > 0.001) {
        vec3 lin = pow(max(col, vec3(0.0001)), vec3(max(u_input_gamma, 1.0)));
        vec3 corr = lin.r * u_red_color + lin.g * u_green_color + lin.b * u_blue_color;
        float contrast = (u_contrast > 0.001) ? u_contrast : 1.0;
        corr = clamp(pow(clamp(corr, 0.0001, 1.0), vec3(1.0 / 2.2)) * contrast + u_brightness, 0.0, 1.0);
        col = mix(col, corr, clamp(u_color_correction_strength, 0.0, 1.0));
    }
    if (u_display_mode == 5 && u_emu_lcd_size.y > 1.0 && u_render_size.y > u_emu_lcd_size.y * 1.5) {
        float scan = 0.88 + 0.12 * cos(v_uv.y * u_emu_lcd_size.y * 6.2831853);
        col *= scan;
    }
    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
)GLSL";

inline constexpr const char* kPostVertexShader = R"GLSL(#version 300 es
precision highp float;
layout(location = 0) in vec2 a_pos;
layout(location = 1) in vec2 a_uv;
out vec2 v_uv;
void main() {
    v_uv = a_uv;
    gl_Position = vec4(a_pos, 0.0, 1.0);
}
)GLSL";

inline constexpr const char* kFrameGenFragmentShader = R"GLSL(#version 300 es
precision highp float;
uniform sampler2D u_prev_tex;
uniform sampler2D u_cur_tex;
uniform vec2 u_texel_size;
uniform float u_alpha;
in vec2 v_uv;
out vec4 frag_color;

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

void main() {
    vec3 p0_center = texture(u_prev_tex, v_uv).rgb;
    vec3 p1_center = texture(u_cur_tex,  v_uv).rgb;

    float l0_c = luma(p0_center);
    float l1_c = luma(p1_center);
    float it = l1_c - l0_c;

    float l1_r = luma(texture(u_cur_tex, clamp(v_uv + vec2( u_texel_size.x, 0.0), vec2(0.0), vec2(1.0))).rgb);
    float l1_l = luma(texture(u_cur_tex, clamp(v_uv + vec2(-u_texel_size.x, 0.0), vec2(0.0), vec2(1.0))).rgb);
    float l1_d = luma(texture(u_cur_tex, clamp(v_uv + vec2(0.0,  u_texel_size.y), vec2(0.0), vec2(1.0))).rgb);
    float l1_u = luma(texture(u_cur_tex, clamp(v_uv + vec2(0.0, -u_texel_size.y), vec2(0.0), vec2(1.0))).rgb);

    vec2 mv = vec2(0.0);
    if (abs(it) > 0.02) {
        float ix = 0.5 * (l1_r - l1_l);
        float iy = 0.5 * (l1_d - l1_u);
        float grad2 = ix * ix + iy * iy + 0.004;
        mv = clamp(vec2(-it * ix, -it * iy) / grad2, vec2(-3.0), vec2(3.0));
    }

    vec2 uv0 = clamp(v_uv - mv * u_texel_size * u_alpha, vec2(0.0), vec2(1.0));
    vec2 uv1 = clamp(v_uv + mv * u_texel_size * (1.0 - u_alpha), vec2(0.0), vec2(1.0));
    vec3 w0 = texture(u_prev_tex, uv0).rgb;
    vec3 w1 = texture(u_cur_tex,  uv1).rgb;

    float warped_sad = luma(abs(w0 - w1));
    float raw_sad = luma(abs(p0_center - p1_center));

    vec3 linear_mix = mix(p0_center, p1_center, u_alpha);
    vec3 warped_mix = mix(w0, w1, u_alpha);

    float disocc_blend = smoothstep(0.12, 0.36, warped_sad);
    float cut_blend = smoothstep(0.40, 0.65, raw_sad);
    vec3 hard_cut = (u_alpha >= 0.5) ? p1_center : p0_center;
    vec3 res = mix(warped_mix, linear_mix, disocc_blend);
    res = mix(res, hard_cut, cut_blend);
    frag_color = vec4(clamp(res, 0.0, 1.0), 1.0);
}
)GLSL";

inline constexpr const char* kDepth3dFragmentShader = R"GLSL(#version 300 es
precision highp float;
uniform sampler2D u_tex;
uniform vec2 u_inv_size;
uniform int u_depth_mode;
uniform float u_strength;
uniform vec2 u_tilt;
in vec2 v_uv;
out vec4 frag_color;

float depth_luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

float estimate_depth(vec2 uv) {
    float persp = mix(0.32, -0.18, clamp(uv.y, 0.0, 1.0));
    vec2 stepUv = u_inv_size * 2.0;
    float lc = depth_luma(texture(u_tex, uv).rgb);
    float l1 = depth_luma(texture(u_tex, clamp(uv + vec2(stepUv.x, 0.0), vec2(0.001), vec2(0.999))).rgb);
    float l2 = depth_luma(texture(u_tex, clamp(uv - vec2(stepUv.x, 0.0), vec2(0.001), vec2(0.999))).rgb);
    float l3 = depth_luma(texture(u_tex, clamp(uv + vec2(0.0, stepUv.y), vec2(0.001), vec2(0.999))).rgb);
    float l4 = depth_luma(texture(u_tex, clamp(uv - vec2(0.0, stepUv.y), vec2(0.001), vec2(0.999))).rgb);
    float lBlur = 0.25 * (l1 + l2 + l3 + l4);
    float pop = clamp((lc - lBlur) * 1.45, -0.10, 0.16);
    float margin = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
    float edgeTaper = smoothstep(0.0, 0.06, margin);
    return clamp((persp + pop) * edgeTaper, -0.25, 0.42);
}

void main() {
    float s = clamp(u_strength, 0.0, 1.0);
    if (u_depth_mode == 1) {
        float d = estimate_depth(v_uv);
        vec2 localShift = vec2(u_tilt.x, -u_tilt.y) * (0.005 + 0.016 * s);
        vec2 shiftedUv = clamp(v_uv + localShift * d, vec2(0.001), vec2(0.999));
        vec3 col = texture(u_tex, shiftedUv).rgb;
        float sheen = clamp((u_tilt.x * (v_uv.x - 0.5) + u_tilt.y * (v_uv.y - 0.5)) * 0.10 * s, -0.05, 0.05) * max(d, 0.0);
        float fgBoost = 1.0 + max(d, 0.0) * 0.06 * s;
        frag_color = vec4(clamp(col * fgBoost + vec3(sheen), 0.0, 1.0), 1.0);
        return;
    }
    if (u_depth_mode == 2) {
        float d = estimate_depth(v_uv);
        float shift = (0.003 + 0.011 * s) * (d - 0.06);
        vec3 leftSrgb = texture(u_tex, clamp(v_uv - vec2(shift, 0.0), vec2(0.001), vec2(0.999))).rgb;
        vec3 rightSrgb = texture(u_tex, clamp(v_uv + vec2(shift, 0.0), vec2(0.001), vec2(0.999))).rgb;
        vec3 leftLin = pow(max(leftSrgb, vec3(0.0)), vec3(2.2));
        vec3 rightLin = pow(max(rightSrgb, vec3(0.0)), vec3(2.2));
        vec3 anaglyphLin;
        anaglyphLin.r = clamp(dot(leftLin, vec3(0.4561, 0.50048, 0.17638)) + dot(rightLin, vec3(-0.04347, -0.08794, -0.00156)), 0.0, 1.0);
        anaglyphLin.g = clamp(dot(leftLin, vec3(-0.04008, -0.03782, -0.01576)) + dot(rightLin, vec3(0.37848, 0.73364, -0.01845)), 0.0, 1.0);
        anaglyphLin.b = clamp(dot(leftLin, vec3(-0.01522, -0.02059, -0.00547)) + dot(rightLin, vec3(-0.07215, -0.11296, 1.2264)), 0.0, 1.0);
        frag_color = vec4(pow(anaglyphLin, vec3(1.0 / 2.2)), 1.0);
        return;
    }
    if (u_depth_mode == 3) {
        if (abs(v_uv.x - 0.5) < max(u_inv_size.x * 1.5, 0.0015)) {
            frag_color = vec4(0.0, 0.0, 0.0, 1.0);
            return;
        }
        bool rightEye = (v_uv.x >= 0.5);
        vec2 sbsUv = vec2(rightEye ? ((v_uv.x - 0.5) * 2.0) : (v_uv.x * 2.0), v_uv.y);
        float d = estimate_depth(sbsUv);
        float shift = (0.003 + 0.011 * s) * (d - 0.06) * (rightEye ? 1.0 : -1.0);
        vec2 eyeUv = clamp(vec2(sbsUv.x + shift, sbsUv.y), vec2(0.001), vec2(0.999));
        frag_color = vec4(texture(u_tex, eyeUv).rgb, 1.0);
        return;
    }
    frag_color = texture(u_tex, v_uv);
}
)GLSL";

inline constexpr const char* kFsr1EasuFragmentShader = R"GLSL(#version 300 es
precision highp float;
uniform sampler2D u_tex;
uniform sampler2D u_prev_tex;
uniform vec2 u_src_size;
uniform vec2 u_inv_src_size;
uniform float u_ghosting;
in vec2 v_uv;
out vec4 frag_color;

vec3 fetch_src(vec2 uv) {
    vec3 c = texture(u_tex, clamp(uv, vec2(0.0), vec2(1.0))).rgb;
    if (u_ghosting > 0.001) {
        vec3 p = texture(u_prev_tex, clamp(uv, vec2(0.0), vec2(1.0))).rgb;
        c = mix(c, p, clamp(u_ghosting * 0.55, 0.0, 0.65));
    }
    return c;
}

float fsr_luma(vec3 c) {
    return 0.5 * c.g + 0.25 * (c.r + c.b);
}

void easu_set(inout vec2 dir, inout float len, vec2 pp, bool biS, bool biT, bool biU, bool biV,
              float lA, float lB, float lC, float lD, float lE) {
    float w = 0.0;
    if (biS) w = (1.0 - pp.x) * (1.0 - pp.y);
    if (biT) w =        pp.x  * (1.0 - pp.y);
    if (biU) w = (1.0 - pp.x) *        pp.y;
    if (biV) w =        pp.x  *        pp.y;

    float dc = lD - lC;
    float cb = lC - lB;
    float lenX = max(abs(dc), abs(cb));
    float dirX = lD - lB;
    dir.x += dirX * w;
    lenX = clamp(abs(dirX) / max(lenX, 1e-5), 0.0, 1.0);
    lenX *= lenX;
    len += lenX * w;

    float ec = lE - lC;
    float ca = lC - lA;
    float lenY = max(abs(ec), abs(ca));
    float dirY = lE - lA;
    dir.y += dirY * w;
    lenY = clamp(abs(dirY) / max(lenY, 1e-5), 0.0, 1.0);
    lenY *= lenY;
    len += lenY * w;
}

void easu_tap(inout vec3 aC, inout float aW, vec2 off, vec2 dir, vec2 len2, float lob, float clp, vec3 c) {
    vec2 v;
    v.x = (off.x * ( dir.x)) + (off.y * dir.y);
    v.y = (off.x * (-dir.y)) + (off.y * dir.x);
    v *= len2;
    float d2 = min(dot(v, v), clp);
    float wB = (2.0 / 5.0) * d2 - 1.0;
    float wA = lob * d2 - 1.0;
    wB *= wB;
    wA *= wA;
    wB = (25.0 / 16.0) * wB - (25.0 / 16.0 - 1.0);
    float w = wB * wA;
    aC += c * w;
    aW += w;
}

void main() {
    vec2 pp = v_uv * u_src_size - 0.5;
    vec2 fp = floor(pp);
    pp -= fp;
    vec2 p0 = (fp + 0.5) * u_inv_src_size;

    vec3 b = fetch_src(p0 + vec2( 0.0, -1.0) * u_inv_src_size);
    vec3 c = fetch_src(p0 + vec2( 1.0, -1.0) * u_inv_src_size);
    vec3 e = fetch_src(p0 + vec2(-1.0,  0.0) * u_inv_src_size);
    vec3 f = fetch_src(p0 + vec2( 0.0,  0.0) * u_inv_src_size);
    vec3 g = fetch_src(p0 + vec2( 1.0,  0.0) * u_inv_src_size);
    vec3 h = fetch_src(p0 + vec2( 2.0,  0.0) * u_inv_src_size);
    vec3 i = fetch_src(p0 + vec2(-1.0,  1.0) * u_inv_src_size);
    vec3 j = fetch_src(p0 + vec2( 0.0,  1.0) * u_inv_src_size);
    vec3 k = fetch_src(p0 + vec2( 1.0,  1.0) * u_inv_src_size);
    vec3 l = fetch_src(p0 + vec2( 2.0,  1.0) * u_inv_src_size);
    vec3 n = fetch_src(p0 + vec2( 0.0,  2.0) * u_inv_src_size);
    vec3 o = fetch_src(p0 + vec2( 1.0,  2.0) * u_inv_src_size);

    float bL = fsr_luma(b); float cL = fsr_luma(c);
    float eL = fsr_luma(e); float fL = fsr_luma(f);
    float gL = fsr_luma(g); float hL = fsr_luma(h);
    float iL = fsr_luma(i); float jL = fsr_luma(j);
    float kL = fsr_luma(k); float lL = fsr_luma(l);
    float nL = fsr_luma(n); float oL = fsr_luma(o);

    vec2 dir = vec2(0.0);
    float len = 0.0;
    easu_set(dir, len, pp, true,  false, false, false, bL, eL, fL, gL, jL);
    easu_set(dir, len, pp, false, true,  false, false, cL, fL, gL, hL, kL);
    easu_set(dir, len, pp, false, false, true,  false, fL, iL, jL, kL, nL);
    easu_set(dir, len, pp, false, false, false, true,  gL, jL, kL, lL, oL);

    float dirR = dot(dir, dir);
    if (dirR < (1.0 / 32768.0)) {
        dir = vec2(1.0, 0.0);
    } else {
        dir *= inversesqrt(dirR);
    }

    len = len * 0.5;
    len *= len;
    float stretch = 1.0 / max(abs(dir.x), abs(dir.y));
    vec2 len2 = vec2(1.0 + (stretch - 1.0) * len, 1.0 - 0.5 * len);
    float lob = 0.5 + (0.29 - 0.5) * len;
    float clp = 1.0 / lob;

    vec3 min4 = min(min(f, g), min(j, k));
    vec3 max4 = max(max(f, g), max(j, k));

    vec3 aC = vec3(0.0);
    float aW = 0.0;
    easu_tap(aC, aW, vec2( 0.0, -1.0) - pp, dir, len2, lob, clp, b);
    easu_tap(aC, aW, vec2( 1.0, -1.0) - pp, dir, len2, lob, clp, c);
    easu_tap(aC, aW, vec2(-1.0,  0.0) - pp, dir, len2, lob, clp, e);
    easu_tap(aC, aW, vec2( 0.0,  0.0) - pp, dir, len2, lob, clp, f);
    easu_tap(aC, aW, vec2( 1.0,  0.0) - pp, dir, len2, lob, clp, g);
    easu_tap(aC, aW, vec2( 2.0,  0.0) - pp, dir, len2, lob, clp, h);
    easu_tap(aC, aW, vec2(-1.0,  1.0) - pp, dir, len2, lob, clp, i);
    easu_tap(aC, aW, vec2( 0.0,  1.0) - pp, dir, len2, lob, clp, j);
    easu_tap(aC, aW, vec2( 1.0,  1.0) - pp, dir, len2, lob, clp, k);
    easu_tap(aC, aW, vec2( 2.0,  1.0) - pp, dir, len2, lob, clp, l);
    easu_tap(aC, aW, vec2( 0.0,  2.0) - pp, dir, len2, lob, clp, n);
    easu_tap(aC, aW, vec2( 1.0,  2.0) - pp, dir, len2, lob, clp, o);

    vec3 res = clamp(aC / max(aW, 1e-5), min4, max4);
    frag_color = vec4(res, 1.0);
}
)GLSL";

inline constexpr const char* kFsr3TemporalFragmentShader = R"GLSL(#version 300 es
precision highp float;
uniform sampler2D u_tex;
uniform sampler2D u_prev_tex;
uniform sampler2D u_history_tex;
uniform vec2 u_src_size;
uniform vec2 u_inv_src_size;
uniform vec2 u_inv_stage_size;
uniform vec2 u_jitter;
uniform float u_reset_history;
uniform float u_ghosting;
in vec2 v_uv;
out vec4 frag_color;

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

vec3 rgb_to_ycocg(vec3 c) {
    float y  = dot(c, vec3( 0.25, 0.50,  0.25));
    float co = dot(c, vec3( 0.50, 0.00, -0.50));
    float cg = dot(c, vec3(-0.25, 0.50, -0.25));
    return vec3(y, co, cg);
}

vec3 ycocg_to_rgb(vec3 ycc) {
    float tmp = ycc.x - ycc.z;
    return clamp(vec3(tmp + ycc.y, ycc.x + ycc.z, tmp - ycc.y), 0.0, 1.0);
}

vec3 clip_aabb(vec3 aabb_min, vec3 aabb_max, vec3 hist) {
    vec3 p_clip = 0.5 * (aabb_max + aabb_min);
    vec3 e_clip = 0.5 * (aabb_max - aabb_min) + vec3(1e-5);
    vec3 v_clip = hist - p_clip;
    vec3 v_unit = v_clip / e_clip;
    vec3 a_unit = abs(v_unit);
    float ma_unit = max(a_unit.x, max(a_unit.y, a_unit.z));
    if (ma_unit > 1.0) {
        return p_clip + v_clip / ma_unit;
    }
    return hist;
}

void main() {
    vec3 c_raw = texture(u_tex, clamp(v_uv, vec2(0.0), vec2(1.0))).rgb;
    vec3 p_c   = texture(u_prev_tex, clamp(v_uv, vec2(0.0), vec2(1.0))).rgb;
    float motion_alpha = smoothstep(0.015, 0.06, abs(luma(c_raw) - luma(p_c)));
    vec2 eff_jitter = u_jitter * motion_alpha;

    vec2 p = v_uv * u_src_size + eff_jitter;
    vec2 pf = floor(p - 0.5) + 0.5;
    vec2 d = p - pf;
    vec2 tex_center = clamp(pf * u_inv_src_size, vec2(0.0), vec2(1.0));

    vec3 s_c  = texture(u_tex, tex_center).rgb;
    vec3 s_l  = texture(u_tex, clamp(tex_center + vec2(-u_inv_src_size.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
    vec3 s_r  = texture(u_tex, clamp(tex_center + vec2( u_inv_src_size.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
    vec3 s_u  = texture(u_tex, clamp(tex_center + vec2(0.0, -u_inv_src_size.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 s_d  = texture(u_tex, clamp(tex_center + vec2(0.0,  u_inv_src_size.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 s_lu = texture(u_tex, clamp(tex_center + vec2(-u_inv_src_size.x, -u_inv_src_size.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 s_ru = texture(u_tex, clamp(tex_center + vec2( u_inv_src_size.x, -u_inv_src_size.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 s_ld = texture(u_tex, clamp(tex_center + vec2(-u_inv_src_size.x,  u_inv_src_size.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 s_rd = texture(u_tex, clamp(tex_center + vec2( u_inv_src_size.x,  u_inv_src_size.y), vec2(0.0), vec2(1.0))).rgb;

    if (u_ghosting > 0.001) {
        s_c = mix(s_c, p_c, clamp(u_ghosting * 0.55, 0.0, 0.65));
    }

    vec3 wx = vec3(0.5 * d.x * (d.x - 1.0), 1.0 - d.x * d.x, 0.5 * d.x * (d.x + 1.0));
    vec3 wy = vec3(0.5 * d.y * (d.y - 1.0), 1.0 - d.y * d.y, 0.5 * d.y * (d.y + 1.0));
    vec3 nmin = min(s_c, min(min(s_l, s_r), min(s_u, s_d)));
    vec3 nmax = max(s_c, max(max(s_l, s_r), max(s_u, s_d)));
    vec3 current_rgb = clamp(s_c * (wx.y + wy.y - 1.0) + s_l * wx.x + s_r * wx.z + s_u * wy.x + s_d * wy.z, nmin, nmax);

    if (u_reset_history > 0.5) {
        frag_color = vec4(current_rgb, 1.0);
        return;
    }

    vec3 y0 = rgb_to_ycocg(s_c);
    vec3 y1 = rgb_to_ycocg(s_l);
    vec3 y2 = rgb_to_ycocg(s_r);
    vec3 y3 = rgb_to_ycocg(s_u);
    vec3 y4 = rgb_to_ycocg(s_d);
    vec3 y5 = rgb_to_ycocg(s_lu);
    vec3 y6 = rgb_to_ycocg(s_ru);
    vec3 y7 = rgb_to_ycocg(s_ld);
    vec3 y8 = rgb_to_ycocg(s_rd);
    vec3 m1 = y0 + y1 + y2 + y3 + y4 + y5 + y6 + y7 + y8;
    vec3 m2 = y0*y0 + y1*y1 + y2*y2 + y3*y3 + y4*y4 + y5*y5 + y6*y6 + y7*y7 + y8*y8;
    vec3 mu = m1 / 9.0;
    vec3 sigma = sqrt(max(m2 / 9.0 - mu * mu, vec3(0.0)));
    vec3 aabb_min = mu - 1.15 * sigma;
    vec3 aabb_max = mu + 1.15 * sigma;

    float it = luma(s_c) - luma(p_c);
    vec2 mv = vec2(0.0);
    if (abs(it) > 0.018) {
        float ix = 0.5 * (luma(s_r) - luma(s_l));
        float iy = 0.5 * (luma(s_d) - luma(s_u));
        float grad2 = ix * ix + iy * iy + 0.0035;
        mv = clamp(vec2(-it * ix, -it * iy) / grad2, vec2(-3.5), vec2(3.5));
    }

    vec2 hist_uv = v_uv - mv * u_inv_src_size;
    bool in_bounds = all(greaterThanEqual(hist_uv, vec2(0.0))) && all(lessThanEqual(hist_uv, vec2(1.0)));
    vec3 hist_rgb = texture(u_history_tex, clamp(hist_uv, vec2(0.0), vec2(1.0))).rgb;
    vec3 hist_clipped = ycocg_to_rgb(clip_aabb(aabb_min, aabb_max, rgb_to_ycocg(hist_rgb)));

    float l_min3 = min(nmin.r, min(nmin.g, nmin.b));
    float l_max3 = max(nmax.r, max(nmax.g, nmax.b));
    float local_contrast = l_max3 - l_min3;
    float chroma_delta = length(s_c - p_c);
    float reactive_mask = clamp((chroma_delta * 2.4 + local_contrast * 0.30) * 0.85, 0.0, 0.92);

    float disocc = luma(abs(current_rgb - hist_rgb));
    float motion_mag = length(mv);
    float hist_weight = in_bounds
        ? (0.76 * (1.0 - smoothstep(0.07, 0.30, disocc)) * (1.0 - 0.35 * clamp(motion_mag * 0.25, 0.0, 1.0)) * (1.0 - reactive_mask))
        : 0.0;

    vec3 out_rgb = mix(current_rgb, hist_clipped, hist_weight);
    frag_color = vec4(clamp(out_rgb, 0.0, 1.0), 1.0);
}
)GLSL";

inline constexpr const char* kFsrRcasFragmentShader = R"GLSL(#version 300 es
precision highp float;
uniform sampler2D u_tex;
uniform vec2 u_inv_tex_size;
uniform float u_sharpness;
uniform float u_color_correction_strength;
uniform vec3 u_red_color;
uniform vec3 u_green_color;
uniform vec3 u_blue_color;
uniform float u_input_gamma;
uniform float u_contrast;
uniform float u_brightness;
in vec2 v_uv;
out vec4 frag_color;

float fsr_luma(vec3 c) {
    return 0.5 * c.g + 0.25 * (c.r + c.b);
}

void main() {
    vec3 b = texture(u_tex, clamp(v_uv + vec2( 0.0, -u_inv_tex_size.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 d = texture(u_tex, clamp(v_uv + vec2(-u_inv_tex_size.x,  0.0), vec2(0.0), vec2(1.0))).rgb;
    vec3 e = texture(u_tex, clamp(v_uv, vec2(0.0), vec2(1.0))).rgb;
    vec3 f = texture(u_tex, clamp(v_uv + vec2( u_inv_tex_size.x,  0.0), vec2(0.0), vec2(1.0))).rgb;
    vec3 h = texture(u_tex, clamp(v_uv + vec2( 0.0,  u_inv_tex_size.y), vec2(0.0), vec2(1.0))).rgb;

    float bL = fsr_luma(b);
    float dL = fsr_luma(d);
    float eL = fsr_luma(e);
    float fL = fsr_luma(f);
    float hL = fsr_luma(h);

    float mnL = min(min(bL, dL), min(fL, hL));
    float mxL = max(max(bL, dL), max(fL, hL));
    float nz = 0.25 * (bL + dL + fL + hL) - eL;
    nz = clamp(abs(nz) / max(max(mxL, eL) - min(mnL, eL), 1e-5), 0.0, 1.0);
    nz = -0.5 * nz + 1.0;

    vec3 mn4 = min(min(b, d), min(f, h));
    vec3 mx4 = max(max(b, d), max(f, h));

    vec3 hitMin = min(mn4, e) / max(4.0 * mx4, vec3(1e-5));
    vec3 hitMax = (vec3(1.0) - max(mx4, e)) / max(4.0 * (vec3(1.0) - mn4), vec3(1e-5));
    vec3 lobeRGB = max(-vec3(0.1875), -min(hitMin, hitMax));
    float lobe = max(lobeRGB.r, max(lobeRGB.g, lobeRGB.b));

    float sharp = clamp(u_sharpness, 0.0, 1.0);
    float gain = sharp * nz;
    lobe *= gain;

    float rcpL = 1.0 / (4.0 * lobe + 1.0);
    vec3 res = clamp((lobe * (b + d + f + h) + e) * rcpL, 0.0, 1.0);

    if (u_color_correction_strength > 0.001) {
        vec3 lin = pow(max(res, vec3(1e-5)), vec3(max(u_input_gamma, 1.0)));
        vec3 corrected = lin.r * u_red_color + lin.g * u_green_color + lin.b * u_blue_color;
        float contrast = (u_contrast > 0.001) ? u_contrast : 1.0;
        corrected = clamp(pow(clamp(corrected, 1e-5, 1.0), vec3(1.0 / 2.2)) * contrast + u_brightness, 0.0, 1.0);
        res = mix(res, corrected, u_color_correction_strength);
    }

    frag_color = vec4(res, 1.0);
}
)GLSL";

struct FgUniforms { GLint prev = -1, cur = -1, texel = -1, alpha = -1; };
struct EasuUniforms { GLint tex = -1, prev = -1, src_size = -1, inv_src = -1, ghosting = -1; };
struct TempUniforms {
    GLint tex = -1, prev = -1, history = -1;
    GLint src_size = -1, inv_src = -1, inv_stage = -1;
    GLint jitter = -1, reset = -1, ghosting = -1;
};
struct RcasUniforms {
    GLint tex = -1, inv_tex = -1, sharp = -1;
    GLint cc = -1, red = -1, green = -1, blue = -1, gamma = -1, contrast = -1, brightness = -1;
};
struct DepthUniforms { GLint tex = -1, inv_size = -1, mode = -1, strength = -1, tilt = -1; };

inline int gles_clear_cache_dir(const std::string& dir) {
    if (dir.empty()) return 0;
    DIR* d = opendir(dir.c_str());
    if (!d) return 0;
    int removed = 0;
    struct dirent* ent = nullptr;
    while ((ent = readdir(d)) != nullptr) {
        if (std::strncmp(ent->d_name, "gles_prog_", 10) == 0) {
            const std::string full = dir + "/" + ent->d_name;
            if (unlink(full.c_str()) == 0) ++removed;
        }
    }
    closedir(d);
    return removed;
}

inline uint64_t fnv1a_hash(const char* s, uint64_t seed = 14695981039346656037ULL) {
    uint64_t h = seed;
    if (!s) return h;
    for (const unsigned char* p = reinterpret_cast<const unsigned char*>(s); *p; ++p) {
        h ^= static_cast<uint64_t>(*p);
        h *= 1099511628211ULL;
    }
    return h;
}

inline std::string program_cache_path(const std::string& dir,
                                        const char* vs_src,
                                        const char* fs_src,
                                        int gl_major,
                                        int gl_minor,
                                        uint32_t settings_flags) {
    if (dir.empty()) return {};
    const char* rend = reinterpret_cast<const char*>(glGetString(GL_RENDERER));
    const char* ver = reinterpret_cast<const char*>(glGetString(GL_VERSION));
    uint64_t h = fnv1a_hash(rend ? rend : "");
    h = fnv1a_hash(ver ? ver : "", h);
    h = fnv1a_hash(vs_src, h);
    h = fnv1a_hash(fs_src, h);
    const uint64_t cfg_h = GetShaderCacheSettingsHash(0, gl_major, gl_minor, settings_flags, h);
    char buf[112];
    std::snprintf(buf, sizeof(buf), "/gles_prog_%016llx_%08llx.bin",
                  static_cast<unsigned long long>(h),
                  static_cast<unsigned long long>(cfg_h & 0xFFFFFFFFULL));
    return dir + buf;
}

inline std::string strip_version_directive(const std::string& src) {
    std::string out = src;
    size_t pos = 0;
    while ((pos = out.find("#version 300 es", pos)) != std::string::npos) {
        out.replace(pos, 15, "// #version 300 es");
        pos += 18;
    }
    return out;
}

inline GLuint compile_shader(GLenum type, const char* src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, nullptr);
    glCompileShader(s);
    GLint ok = 0;
    glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char log[1024] = {};
        glGetShaderInfoLog(s, sizeof(log) - 1, nullptr, log);
        LOGE("Shader compile failed: %s", log);
        glDeleteShader(s);
        return 0;
    }
    return s;
}

inline GLuint link_program(const std::string& cache_dir,
                           const char* vs_src,
                           const char* fs_src,
                           bool is_gles3 = true,
                           int gl_major = 3,
                           int gl_minor = 0,
                           uint32_t settings_flags = 0) {
    GLint num_fmts = 0;
    if (is_gles3) {
        glGetIntegerv(GL_NUM_PROGRAM_BINARY_FORMATS, &num_fmts);
    }
    const std::string cache_path = (is_gles3 && num_fmts > 0)
        ? program_cache_path(cache_dir, vs_src, fs_src, gl_major, gl_minor, settings_flags)
        : std::string();

    if (is_gles3 && !cache_path.empty()) {
        std::ifstream is(cache_path, std::ios::binary | std::ios::ate);
        if (is) {
            const auto sz = is.tellg();
            if (sz > static_cast<std::streamoff>(sizeof(GLenum)) && sz < static_cast<std::streamoff>(16 * 1024 * 1024)) {
                std::vector<uint8_t> buf(static_cast<size_t>(sz));
                is.seekg(0);
                if (is.read(reinterpret_cast<char*>(buf.data()), sz)) {
                    GLenum fmt = 0;
                    std::memcpy(&fmt, buf.data(), sizeof(GLenum));
                    GLuint cached_prog = glCreateProgram();
                    glProgramBinary(cached_prog, fmt, buf.data() + sizeof(GLenum),
                                    static_cast<GLsizei>(buf.size() - sizeof(GLenum)));
                    GLint ok = 0;
                    glGetProgramiv(cached_prog, GL_LINK_STATUS, &ok);
                    if (ok) return cached_prog;
                    glDeleteProgram(cached_prog);
                }
            }
        }
    }

    GLuint vs = compile_shader(GL_VERTEX_SHADER, vs_src);
    GLuint fs = compile_shader(GL_FRAGMENT_SHADER, fs_src);
    if (!vs || !fs) {
        if (vs) glDeleteShader(vs);
        if (fs) glDeleteShader(fs);
        return 0;
    }
    GLuint prog = glCreateProgram();
    if (!is_gles3) {
        glBindAttribLocation(prog, 0, "a_pos");
        glBindAttribLocation(prog, 1, "a_uv");
    }
    if (is_gles3 && !cache_path.empty()) {
        glProgramParameteri(prog, GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL_TRUE);
    }
    glAttachShader(prog, vs);
    glAttachShader(prog, fs);
    glLinkProgram(prog);
    glDeleteShader(vs);
    glDeleteShader(fs);
    GLint ok = 0;
    glGetProgramiv(prog, GL_LINK_STATUS, &ok);
    if (!ok) {
        char log[1024] = {};
        glGetProgramInfoLog(prog, sizeof(log) - 1, nullptr, log);
        LOGE("Program link failed: %s", log);
        glDeleteProgram(prog);
        return 0;
    }

    if (is_gles3 && !cache_path.empty()) {
        GLint bin_len = 0;
        glGetProgramiv(prog, GL_PROGRAM_BINARY_LENGTH, &bin_len);
        if (bin_len > 0 && bin_len < 16 * 1024 * 1024) {
            std::vector<uint8_t> out(sizeof(GLenum) + static_cast<size_t>(bin_len));
            GLenum fmt = 0;
            GLsizei written = 0;
            glGetProgramBinary(prog, bin_len, &written, &fmt, out.data() + sizeof(GLenum));
            if (written > 0) {
                std::memcpy(out.data(), &fmt, sizeof(GLenum));
                const std::string tmp = cache_path + ".tmp";
                std::ofstream os(tmp, std::ios::binary | std::ios::trunc);
                if (os) {
                    os.write(reinterpret_cast<const char*>(out.data()),
                             static_cast<std::streamsize>(sizeof(GLenum) + static_cast<size_t>(written)));
                    os.close();
                    if (os.good()) {
                        std::rename(tmp.c_str(), cache_path.c_str());
                    } else {
                        std::remove(tmp.c_str());
                    }
                }
            }
        }
    }
    return prog;
}

inline void set_tex_clamp_params(GLenum filter) {
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, static_cast<GLint>(filter));
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, static_cast<GLint>(filter));
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
}

inline float halton_seq(int index, int base) {
    float f = 1.0f;
    float r = 0.0f;
    int i = index;
    while (i > 0) {
        f /= static_cast<float>(base);
        r += f * static_cast<float>(i % base);
        i /= base;
    }
    return r;
}

} // namespace storm

#endif // ANDROID
