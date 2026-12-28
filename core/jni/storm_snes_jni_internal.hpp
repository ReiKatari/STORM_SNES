#pragma once

#ifdef ANDROID

#include <jni.h>
#include <android/native_window_jni.h>
#include "storm_snes_core.h"
#include "storm_postprocess.hpp"
#include "storm_adpf.hpp"
#include "storm_cpu_policy.hpp"
#include "storm_slang_previewer.hpp"
#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>

namespace storm {

bool android_audio_start(StormSnesContext* ctx);
void android_audio_stop();
void android_audio_pause(bool paused);
void android_audio_set_latency_ms(int latency_ms);
void android_audio_configure(int sample_rate, int latency_ms);
void android_audio_poll_xrun_recovery();

bool gles_init(const std::string& shader_source);
void gles_resize(int w, int h);
void gles_set_rotation(int deg);
void gles_render(const uint32_t* rgba, int w, int h, int vp_x, int vp_y, int vp_w, int vp_h,
                 int display_mode, float ghosting, float cc_strength, bool is_grayscale, bool integer_scaling,
                 int cc_mode = 0, float target_fps = 60.0988f);
void gles_destroy();
std::string gles_get_version_string();
void gles_set_cache_dir(const std::string& cache_dir);
int gles_clear_shader_cache();

bool librashader_is_available();
std::string librashader_status();
void librashader_set_preset(const std::string& path);

bool vk_probe_info(std::string& out_device_name,
                   std::string& out_device_api_ver,
                   std::string& out_instance_api_ver,
                   const std::string& custom_driver_path = "",
                   const std::string& native_lib_dir = "",
                   const std::string& tmp_dir = "");
bool vk_probe_support(std::string& device_name);
bool vk_init(ANativeWindow* window,
             const std::string& custom_driver_path,
             const std::string& native_lib_dir,
             const std::string& tmp_dir);
void vk_resize(int w, int h);
bool vk_render(const uint32_t* rgba, int w, int h, int vp_x, int vp_y, int vp_w, int vp_h,
               int display_mode, int rotation_deg,
               float ghosting = 0.0f, float cc_strength = 0.0f,
               bool is_grayscale = false, bool integer_scaling = false,
               int cc_mode = 0, float target_fps = 60.0988f);
void vk_destroy();
std::string vk_device_name();
void vk_set_cache_dir(const std::string& cache_dir);
int vk_clear_shader_cache();

int jni_run_frame_with_tuning(StormSnesContext* ctx);
void jni_set_fast_forward(StormSnesContext* ctx, float mult);

namespace jni {

inline jstring safe_new_string_utf(JNIEnv* env, const char* src) {
    if (!src) return env->NewStringUTF("");
    std::string clean;
    const unsigned char* s = reinterpret_cast<const unsigned char*>(src);
    clean.reserve(std::strlen(src));
    while (*s) {
        unsigned char c = *s;
        if (c < 0x80u) {
            clean.push_back(static_cast<char>(c));
            ++s;
        } else if ((c & 0xE0u) == 0xC0u) {
            if (c >= 0xC2u && c <= 0xDFu && (s[1] & 0xC0u) == 0x80u) {
                clean.push_back(static_cast<char>(s[0]));
                clean.push_back(static_cast<char>(s[1]));
                s += 2;
            } else {
                clean.push_back('?');
                ++s;
            }
        } else if ((c & 0xF0u) == 0xE0u) {
            bool ok = (s[1] & 0xC0u) == 0x80u && (s[2] & 0xC0u) == 0x80u;
            if (ok && c == 0xE0u && s[1] < 0xA0u) ok = false;
            if (ok && c == 0xEDu && s[1] > 0x9Fu) ok = false;
            if (ok) {
                clean.push_back(static_cast<char>(s[0]));
                clean.push_back(static_cast<char>(s[1]));
                clean.push_back(static_cast<char>(s[2]));
                s += 3;
            } else {
                clean.push_back('?');
                ++s;
            }
        } else if ((c & 0xF8u) == 0xF0u) {
            bool ok = (c <= 0xF4u) &&
                      (s[1] & 0xC0u) == 0x80u &&
                      (s[2] & 0xC0u) == 0x80u &&
                      (s[3] & 0xC0u) == 0x80u;
            if (ok && c == 0xF0u && s[1] < 0x90u) ok = false;
            if (ok && c == 0xF4u && s[1] > 0x8Fu) ok = false;
            if (ok) {
                clean.push_back(static_cast<char>(s[0]));
                clean.push_back(static_cast<char>(s[1]));
                clean.push_back(static_cast<char>(s[2]));
                clean.push_back(static_cast<char>(s[3]));
                s += 4;
            } else {
                clean.push_back('?');
                ++s;
            }
        } else {
            clean.push_back('?');
            ++s;
        }
    }
    return env->NewStringUTF(clean.c_str());
}

inline std::string sanitize_field(const char* src) {
    if (!src) return {};
    std::string out(src);
    for (char& c : out) {
        if (c == '\t' || c == '\n' || c == '\r') c = ' ';
    }
    return out;
}

inline std::string jstr_to_utf8(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (!c) return {};
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

inline jstring format_rom_info(JNIEnv* env, const StormSnesRomInfo& info) {
    char buf[512];
    std::string title = sanitize_field(info.title);
    std::string code = sanitize_field(info.game_code);
    std::string maker = sanitize_field(info.maker);
    std::string region = sanitize_field(info.region);
    std::string md5 = sanitize_field(info.md5);
    std::string core = sanitize_field(info.active_core);
    std::snprintf(
        buf, sizeof(buf),
        "%d\t%s\t%s\t%s\t%s\t%u\t%s\t%u\t%u\t%s",
        info.platform,
        title.c_str(),
        code.c_str(),
        maker.c_str(),
        region.c_str(),
        info.crc32,
        md5.c_str(),
        info.rom_size,
        info.hw_flags,
        core.c_str()
    );
    return safe_new_string_utf(env, buf);
}

inline jobjectArray make_req_pair(JNIEnv* env, int rc, const char* url, const char* post) {
    if (rc != 0) return nullptr;
    jclass strCls = env->FindClass("java/lang/String");
    if (!strCls || env->ExceptionCheck()) { env->ExceptionClear(); return nullptr; }
    jobjectArray arr = env->NewObjectArray(2, strCls, nullptr);
    if (!arr || env->ExceptionCheck()) { env->ExceptionClear(); return nullptr; }
    jstring jurl = env->NewStringUTF(url ? url : "");
    jstring jpost = env->NewStringUTF(post ? post : "");
    env->SetObjectArrayElement(arr, 0, jurl);
    env->SetObjectArrayElement(arr, 1, jpost);
    env->DeleteLocalRef(jurl);
    env->DeleteLocalRef(jpost);
    return arr;
}

} // namespace jni
} // namespace storm

#endif // ANDROID
