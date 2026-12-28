#ifdef ANDROID

#include "storm_snes_jni_internal.hpp"

using storm::jni::jstr_to_utf8;
using storm::jni::safe_new_string_utf;
using storm::jni::sanitize_field;

namespace storm { std::string vk_last_driver_info(); }

namespace storm {

static std::atomic<bool> g_pin_big_cores{true};
static std::atomic<bool> g_adpf_enabled{true};
static std::atomic<uint32_t> g_thread_policy_gen{1};
static std::atomic<float> g_fast_forward_mult{1.0f};

int jni_run_frame_with_tuning(StormSnesContext* ctx) {
    static thread_local uint32_t tl_policy_gen = 0;
    static thread_local AdpfHintSession tl_adpf;
    static thread_local int64_t tl_last_target_ns = 16639266LL;
    const uint32_t gen = g_thread_policy_gen.load(std::memory_order_relaxed);
    float fps = 60.098814f;
    if (ctx) {
        storm_snes_get_video_info(ctx, nullptr, nullptr, &fps);
        if (fps < 20.0f || fps > 120.0f) fps = 60.098814f;
    }
    const float ff = std::clamp(g_fast_forward_mult.load(std::memory_order_relaxed), 0.5f, 16.0f);
    const int64_t target_ns = std::clamp<int64_t>(
        static_cast<int64_t>(1000000000.0 / (static_cast<double>(fps) * static_cast<double>(ff))),
        2000000LL, 40000000LL);

    if (tl_policy_gen != gen) {
        tl_policy_gen = gen;
        pin_current_thread_to_big_cores(g_pin_big_cores.load(std::memory_order_relaxed));
        if (g_adpf_enabled.load(std::memory_order_relaxed)) {
            tl_adpf.begin_session(0, target_ns);
            tl_last_target_ns = target_ns;
        } else {
            tl_adpf.close_session();
        }
    } else if (g_adpf_enabled.load(std::memory_order_relaxed) && std::abs(target_ns - tl_last_target_ns) > 50000LL) {
        tl_adpf.update_target_duration(target_ns);
        tl_last_target_ns = target_ns;
    }

    const bool do_adpf = g_adpf_enabled.load(std::memory_order_relaxed);
    const auto t0 = do_adpf ? std::chrono::steady_clock::now() : std::chrono::steady_clock::time_point{};
    int rc = storm_snes_run_frame(ctx);
    if (rc == 0) {
        pp_bump_frame_seq();
        android_audio_poll_xrun_recovery();
        if (do_adpf) {
            const auto dt = std::chrono::duration_cast<std::chrono::nanoseconds>(
                std::chrono::steady_clock::now() - t0).count();
            tl_adpf.report_actual_duration(dt);
        }
    }
    return rc;
}

void jni_set_fast_forward(StormSnesContext* ctx, float mult) {
    if (!std::isfinite(mult)) mult = 1.0f;
    if (mult <= 0.0f) mult = 16.0f;
    g_fast_forward_mult.store(std::clamp(mult, 0.25f, 16.0f), std::memory_order_relaxed);
    storm_snes_set_fast_forward(ctx, mult);
}

} // namespace storm

namespace {

template <typename RenderFn>
bool copy_and_render_frame(StormSnesContext* ctx, int display_mode, RenderFn&& render_fn) {
    const int cc_mode = storm_snes_get_color_correction_mode(ctx);
    float fps = 60.098814f;
    storm_snes_get_video_info(ctx, nullptr, nullptr, &fps);
    if (fps < 20.0f || fps > 120.0f) fps = 60.098814f;

    const bool bypass_cpu_upscale = (storm::pp_get_fsr_mode() != 0) || storm::pp_get_frame_gen() ||
                                    (display_mode == STORM_VIDEO_FILTER_FSR1) || (display_mode == STORM_VIDEO_FILTER_FSR3);
    if (!bypass_cpu_upscale) {
        int uw = 0, uh = 0;
        if (storm_snes_get_upscaled_size(ctx, &uw, &uh) == 0 && uw > 0 && uh > 0) {
            int raw_w = 0, raw_h = 0;
            storm_snes_get_video_info(ctx, &raw_w, &raw_h, nullptr);
            if (uw > raw_w || uh > raw_h) {
                static thread_local std::vector<uint32_t> up_buf;
                up_buf.resize(static_cast<size_t>(uw) * static_cast<size_t>(uh));
                int out_w = uw, out_h = uh;
                if (storm_snes_copy_upscaled_frame(ctx, up_buf.data(), uw, STORM_PIXEL_FORMAT_RGBA8888, &out_w, &out_h) == 0) {
                    return render_fn(up_buf.data(), out_w, out_h, STORM_COLOR_CORRECTION_DISABLED, fps);
                }
            }
        }
    }

    static thread_local std::vector<uint32_t> raw_copy(512 * 478);
    int w = 0, h = 0;
    if (storm_snes_copy_raw_frame_rgba(ctx, raw_copy.data(), static_cast<int>(raw_copy.size()), &w, &h) != 0 || w <= 0 || h <= 0) {
        return false;
    }
    return render_fn(raw_copy.data(), w, h, cc_mode, fps);
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGetFrameDimensions(JNIEnv* env, jclass, jlong handle, jintArray outWH) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    int w = 0, h = 0;
    if (storm_snes_get_frame_dimensions(ctx, &w, &h) != 0) return -1;
    if (outWH && env->GetArrayLength(outWH) >= 2) {
        jint buf[2] = {w, h};
        env->SetIntArrayRegion(outWH, 0, 2, buf);
    }
    return 0;
}

JNIEXPORT jfloat JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGetVideoInfo(JNIEnv* env, jclass, jlong handle, jintArray outWH) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    int w = 0, h = 0;
    float fps = 60.0988f;
    if (storm_snes_get_video_info(ctx, &w, &h, &fps) != 0) return -1.0f;
    if (outWH && env->GetArrayLength(outWH) >= 2) {
        jint buf[2] = {w, h};
        env->SetIntArrayRegion(outWH, 0, 2, buf);
    }
    return fps;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeCopyFrame(JNIEnv* env, jclass, jlong handle, jintArray dstPixels, jint dstStridePx, jint pixelFormat) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !dstPixels) return -1;
    jint* ptr = env->GetIntArrayElements(dstPixels, nullptr);
    if (!ptr) return -1;
    int rc = storm_snes_copy_frame(ctx, reinterpret_cast<uint32_t*>(ptr), dstStridePx, pixelFormat);
    env->ReleaseIntArrayElements(dstPixels, ptr, 0);
    return rc;
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_nativeAudioStart(JNIEnv*, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx) return JNI_FALSE;
    return storm::android_audio_start(ctx) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeAudioStop(JNIEnv*, jclass) {
    storm::android_audio_stop();
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeAudioPause(JNIEnv*, jclass, jboolean paused) {
    storm::android_audio_pause(paused == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetAudioLatencyMs(JNIEnv*, jclass, jlong handle, jint latencyMs) {
    storm_snes_set_audio_latency_ms(reinterpret_cast<StormSnesContext*>(handle), latencyMs);
    storm::android_audio_set_latency_ms(latencyMs);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetAudioStereoPanorama(JNIEnv*, jclass, jlong handle, jint level) {
    storm_snes_set_audio_stereo_panorama(reinterpret_cast<StormSnesContext*>(handle), level);
}



JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetAudioConfig(
    JNIEnv* env, jclass, jlong handle,
    jint highpassMode, jint interpMode, jfloatArray channelVolumes,
    jfloat masterVolume, jfloat msu1Volume,
    jboolean dynamicRateControl, jfloat drcMaxSkew,
    jint targetSampleRate, jint audioLatencyMs
) {
    storm::android_audio_configure(static_cast<int>(targetSampleRate), static_cast<int>(audioLatencyMs));
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx) return -1;
    StormSnesAudioConfig ac{};
    ac.highpass_mode = highpassMode;
    ac.interp_mode = interpMode;
    for (int i = 0; i < 8; ++i) ac.channel_volumes[i] = 1.0f;
    if (channelVolumes && env->GetArrayLength(channelVolumes) >= 8) {
        jfloat* vols = env->GetFloatArrayElements(channelVolumes, nullptr);
        if (vols) {
            for (int i = 0; i < 8; ++i) ac.channel_volumes[i] = vols[i];
            env->ReleaseFloatArrayElements(channelVolumes, vols, JNI_ABORT);
        }
    }
    ac.master_volume = masterVolume;
    ac.msu1_volume = msu1Volume;
    ac.dynamic_rate_control = (dynamicRateControl == JNI_TRUE) ? 1 : 0;
    ac.drc_max_skew = drcMaxSkew;
    ac.target_sample_rate = targetSampleRate > 0 ? targetSampleRate : 48000;
    return storm_snes_set_audio_config(ctx, &ac);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetChannelVolumes(JNIEnv* env, jclass, jlong handle, jfloatArray vols) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !vols || env->GetArrayLength(vols) < 8) return;
    jfloat* ptr = env->GetFloatArrayElements(vols, nullptr);
    if (!ptr) return;
    float cvols[8];
    for (int i = 0; i < 8; ++i) cvols[i] = ptr[i];
    env->ReleaseFloatArrayElements(vols, ptr, JNI_ABORT);
    storm_snes_set_channel_volumes(ctx, cvols);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGlesInit(JNIEnv* env, jclass, jstring shaderSource) {
    return storm::gles_init(jstr_to_utf8(env, shaderSource)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGlesResize(JNIEnv*, jclass, jint width, jint height) {
    storm::gles_resize(width, height);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGlesRender(
    JNIEnv*, jclass, jlong handle,
    jint vpX, jint vpY, jint vpW, jint vpH,
    jint displayMode, jfloat ghosting, jfloat ccStrength,
    jboolean isGrayscale, jboolean integerScaling
) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    const bool gray = (isGrayscale == JNI_TRUE);
    const bool integer = (integerScaling == JNI_TRUE);
    if (!ctx) {
        storm::gles_render(nullptr, 0, 0, vpX, vpY, vpW, vpH, displayMode, ghosting, ccStrength, gray, integer, 0, 60.0988f);
        return;
    }
    const bool rendered = copy_and_render_frame(ctx, displayMode, [&](const uint32_t* rgba, int w, int h, int cc, float fps) {
        storm::gles_render(rgba, w, h, vpX, vpY, vpW, vpH, displayMode, ghosting, ccStrength, gray, integer, cc, fps);
        return true;
    });
    if (!rendered) {
        const int cc_mode = storm_snes_get_color_correction_mode(ctx);
        float fps = 60.098814f;
        storm_snes_get_video_info(ctx, nullptr, nullptr, &fps);
        if (fps < 20.0f || fps > 120.0f) fps = 60.098814f;
        storm::gles_render(nullptr, 0, 0, vpX, vpY, vpW, vpH, displayMode, ghosting, ccStrength, gray, integer, cc_mode, fps);
    }
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGlesSetRotation(JNIEnv*, jclass, jint rotDeg) {
    storm::gles_set_rotation(rotDeg);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGlesDestroy(JNIEnv*, jclass) {
    storm::gles_destroy();
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetUpscale(JNIEnv*, jclass, jlong handle, jint scale, jint mode) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (ctx) storm_snes_set_upscale(ctx, scale, mode);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetPerformance(JNIEnv*, jclass, jlong handle, jint cpuOverclockPct, jint frameSkip) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (ctx) storm_snes_set_performance(ctx, cpuOverclockPct, frameSkip);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_nativeIsLibrashaderAvailable(JNIEnv*, jclass) {
    return storm::librashader_is_available() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGetLibrashaderStatus(JNIEnv* env, jclass) {
    return safe_new_string_utf(env, storm::librashader_status().c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetRetroArchShader(JNIEnv* env, jclass, jstring presetPath) {
    storm::librashader_set_preset(jstr_to_utf8(env, presetPath));
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_nativeIsVulkanSupported(JNIEnv*, jclass) {
    std::string dev;
    return storm::vk_probe_support(dev) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGetVulkanDeviceName(JNIEnv* env, jclass) {
    std::string dev;
    storm::vk_probe_support(dev);
    return safe_new_string_utf(env, dev.c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGetVulkanInfo(JNIEnv* env, jclass) {
    std::string dev, dev_ver, inst_ver;
    if (!storm::vk_probe_info(dev, dev_ver, inst_ver)) return safe_new_string_utf(env, "|||");
    return safe_new_string_utf(env, (dev + "|" + dev_ver + "|" + inst_ver + "|" + storm::vk_last_driver_info()).c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGetVulkanInfoWithDriver(
    JNIEnv* env, jclass, jstring customDriverPath, jstring nativeLibDir, jstring tmpDir
) {
    std::string dev, dev_ver, inst_ver;
    if (!storm::vk_probe_info(dev, dev_ver, inst_ver,
                              jstr_to_utf8(env, customDriverPath),
                              jstr_to_utf8(env, nativeLibDir),
                              jstr_to_utf8(env, tmpDir))) {
        return safe_new_string_utf(env, "|||");
    }
    return safe_new_string_utf(env, (dev + "|" + dev_ver + "|" + inst_ver + "|" + storm::vk_last_driver_info()).c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGetGlesVersion(JNIEnv* env, jclass) {
    return safe_new_string_utf(env, storm::gles_get_version_string().c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetPostProcess(
    JNIEnv*, jclass, jint fsrMode, jfloat rcasSharpness, jint fsrQuality, jboolean frameGenEnabled
) {
    auto& st = storm::post_process_state();
    st.fsr_mode.store(std::clamp(static_cast<int>(fsrMode), 0, 2), std::memory_order_relaxed);
    st.rcas_sharpness.store(std::clamp(static_cast<float>(rcasSharpness), 0.0f, 1.0f), std::memory_order_relaxed);
    st.fsr_quality.store(std::clamp(static_cast<int>(fsrQuality), 0, 5), std::memory_order_relaxed);
    st.frame_gen_enabled.store(frameGenEnabled == JNI_TRUE, std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetFrameGenAlpha(JNIEnv*, jclass, jfloat alpha) {
    auto& st = storm::post_process_state();
    st.frame_gen_alpha.store(std::clamp(static_cast<float>(alpha), 0.0f, 1.0f), std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetDepth3d(JNIEnv*, jclass, jint mode, jfloat strength) {
    auto& st = storm::post_process_state();
    st.depth_3d_mode.store(std::clamp(static_cast<int>(mode), 0, 3), std::memory_order_relaxed);
    st.depth_3d_strength.store(std::clamp(static_cast<float>(strength), 0.0f, 1.0f), std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetDepth3dTilt(JNIEnv*, jclass, jfloat tiltX, jfloat tiltY) {
    auto& st = storm::post_process_state();
    st.depth_tilt_x.store(std::clamp(static_cast<float>(tiltX), -1.0f, 1.0f), std::memory_order_relaxed);
    st.depth_tilt_y.store(std::clamp(static_cast<float>(tiltY), -1.0f, 1.0f), std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetCacheDir(JNIEnv* env, jclass, jstring cacheDir) {
    std::string dir = jstr_to_utf8(env, cacheDir);
    storm::vk_set_cache_dir(dir);
    storm::gles_set_cache_dir(dir);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeClearShaderCache(JNIEnv*, jclass) {
    return storm::vk_clear_shader_cache() + storm::gles_clear_shader_cache();
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeRenderPostProcessPreview(
    JNIEnv* env, jclass,
    jintArray srcPixels, jint srcW, jint srcH,
    jint displayMode, jint colorCorrectionMode,
    jintArray dstPixels, jint dstW, jint dstH
) {
    if (!srcPixels || !dstPixels || srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) return -1;
    if (env->GetArrayLength(srcPixels) < srcW * srcH || env->GetArrayLength(dstPixels) < dstW * dstH) return -1;
    jint* srcPtr = env->GetIntArrayElements(srcPixels, nullptr);
    jint* dstPtr = env->GetIntArrayElements(dstPixels, nullptr);
    if (!srcPtr || !dstPtr) {
        if (srcPtr) env->ReleaseIntArrayElements(srcPixels, srcPtr, JNI_ABORT);
        if (dstPtr) env->ReleaseIntArrayElements(dstPixels, dstPtr, JNI_ABORT);
        return -1;
    }
    int fsrMode = 0;
    if (displayMode == STORM_VIDEO_FILTER_FSR1) fsrMode = 1;
    else if (displayMode == STORM_VIDEO_FILTER_FSR3) fsrMode = 2;
    const int rc = storm_snes_render_postprocess_preview(
        reinterpret_cast<const int32_t*>(srcPtr), srcW, srcH,
        displayMode, colorCorrectionMode, 1.0f,
        fsrMode, 0.5f, 1, 0, 0.5f,
        reinterpret_cast<int32_t*>(dstPtr), dstW, dstH);
    env->ReleaseIntArrayElements(srcPixels, srcPtr, JNI_ABORT);
    env->ReleaseIntArrayElements(dstPixels, dstPtr, 0);
    return rc;
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_nativeRenderSlangPresetPreview(
    JNIEnv* env, jclass,
    jintArray srcPixels, jint srcW, jint srcH,
    jstring presetPath, jintArray dstPixels, jint dstW, jint dstH,
    jint colorCorrectionMode
) {
    if (!srcPixels || !dstPixels || !presetPath || srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) {
        return JNI_FALSE;
    }
    if (env->GetArrayLength(srcPixels) < srcW * srcH || env->GetArrayLength(dstPixels) < dstW * dstH) {
        return JNI_FALSE;
    }
    jint* srcPtr = env->GetIntArrayElements(srcPixels, nullptr);
    jint* dstPtr = env->GetIntArrayElements(dstPixels, nullptr);
    if (!srcPtr || !dstPtr) {
        if (srcPtr) env->ReleaseIntArrayElements(srcPixels, srcPtr, JNI_ABORT);
        if (dstPtr) env->ReleaseIntArrayElements(dstPixels, dstPtr, JNI_ABORT);
        return JNI_FALSE;
    }
    std::string path = jstr_to_utf8(env, presetPath);
    const bool ok = storm::StormOffscreenSlangPreviewer::instance().render(
        reinterpret_cast<const int32_t*>(srcPtr), srcW, srcH,
        path, reinterpret_cast<int32_t*>(dstPtr), dstW, dstH, colorCorrectionMode);
    env->ReleaseIntArrayElements(srcPixels, srcPtr, JNI_ABORT);
    env->ReleaseIntArrayElements(dstPixels, dstPtr, ok ? 0 : JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeReleaseSlangPreviewer(JNIEnv*, jclass) {
    storm::StormOffscreenSlangPreviewer::instance().release();
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetEmulationThreadTuning(JNIEnv*, jclass, jboolean pinBigCores, jboolean adpfEnabled) {
    storm::g_pin_big_cores.store(pinBigCores == JNI_TRUE, std::memory_order_relaxed);
    storm::g_adpf_enabled.store(adpfEnabled == JNI_TRUE, std::memory_order_relaxed);
    storm::g_thread_policy_gen.fetch_add(1, std::memory_order_relaxed);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_nativeVkInit(
    JNIEnv* env, jclass, jobject surface,
    jstring customDriverPath, jstring nativeLibDir, jstring tmpDir
) {
    if (!surface) return JNI_FALSE;
    ANativeWindow* win = ANativeWindow_fromSurface(env, surface);
    if (!win) return JNI_FALSE;
    std::string tDir = jstr_to_utf8(env, tmpDir);
    if (!tDir.empty()) {
        storm::vk_set_cache_dir(tDir);
        storm::gles_set_cache_dir(tDir);
    }
    bool ok = storm::vk_init(win, jstr_to_utf8(env, customDriverPath), jstr_to_utf8(env, nativeLibDir), tDir);
    ANativeWindow_release(win);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeVkResize(JNIEnv*, jclass, jint width, jint height) {
    storm::vk_resize(width, height);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_nativeVkRender(
    JNIEnv*, jclass, jlong handle,
    jint vpX, jint vpY, jint vpW, jint vpH,
    jint displayMode, jint rotDeg,
    jfloat ghosting, jfloat ccStrength,
    jboolean isGrayscale, jboolean integerScaling
) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx) return JNI_FALSE;
    const bool gray = (isGrayscale == JNI_TRUE);
    const bool integer = (integerScaling == JNI_TRUE);
    bool vk_ok = true;
    const bool has_frame = copy_and_render_frame(ctx, displayMode, [&](const uint32_t* rgba, int w, int h, int cc, float fps) {
        vk_ok = storm::vk_render(rgba, w, h, vpX, vpY, vpW, vpH, displayMode, rotDeg, ghosting, ccStrength, gray, integer, cc, fps);
        return true;
    });
    return (!has_frame || vk_ok) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeVkDestroy(JNIEnv*, jclass) {
    storm::vk_destroy();
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetOptimizationProfile(JNIEnv*, jclass, jlong handle, jint profile) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (ctx) storm_snes_set_optimization_profile(ctx, profile);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetCompilerConfig(JNIEnv*, jclass, jlong handle, jboolean enabled, jint mode) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (ctx) storm_snes_set_compiler_config(ctx, enabled == JNI_TRUE ? 1 : 0, mode);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGetCompilerStats(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    StormSnesCompilerStats st{};
    storm_snes_get_compiler_stats(ctx, &st);
    char buf[512];
    std::snprintf(buf, sizeof(buf), "%d|%d|%d|%d|%llu|%llu|%llu|%llu|%.2f|%s|%s|%s",
                  st.enabled, st.mode, st.idle_opt_active, st.simd_enabled,
                  static_cast<unsigned long long>(st.fastmem_hits),
                  static_cast<unsigned long long>(st.fastmem_misses),
                  static_cast<unsigned long long>(st.simd_frames_processed),
                  static_cast<unsigned long long>(st.zero_copy_frames),
                  st.avg_frame_time_us,
                  sanitize_field(st.simd_backend).c_str(),
                  sanitize_field(st.core_name).c_str(),
                  sanitize_field(st.compiler_name).c_str());
    return safe_new_string_utf(env, buf);
}

} // extern "C"

#endif // ANDROID
