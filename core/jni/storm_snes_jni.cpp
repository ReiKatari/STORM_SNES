#ifdef ANDROID

#include "storm_snes_jni_internal.hpp"
#include <mutex>

namespace {
std::mutex g_relay_jni_mu;
JavaVM* g_relay_jvm = nullptr;
jclass g_relay_core_cls = nullptr;
jmethodID g_relay_outbound_mid = nullptr;

int android_relay_send_cb(
    const char* room_code,
    uint32_t frame,
    uint16_t channel,
    uint8_t player_slot,
    uint8_t flags,
    const uint8_t* payload,
    uint16_t payload_len,
    void*
) {
    JavaVM* vm = nullptr;
    jclass cls = nullptr;
    jmethodID mid = nullptr;
    {
        std::lock_guard<std::mutex> lk(g_relay_jni_mu);
        vm = g_relay_jvm;
        cls = g_relay_core_cls;
        mid = g_relay_outbound_mid;
    }
    if (!vm || !cls || !mid) return -1;
    JNIEnv* env = nullptr;
    bool attached = false;
    jint get_rc = vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    if (get_rc == JNI_EDETACHED) {
        if (vm->AttachCurrentThread(&env, nullptr) != JNI_OK || !env) return -1;
        attached = true;
    } else if (get_rc != JNI_OK || !env) {
        return -1;
    }
    jstring jcode = env->NewStringUTF(room_code ? room_code : "");
    jbyteArray jpay = env->NewByteArray(static_cast<jsize>(payload_len));
    if (jpay && payload && payload_len > 0) {
        env->SetByteArrayRegion(jpay, 0, static_cast<jsize>(payload_len), reinterpret_cast<const jbyte*>(payload));
    }
    env->CallStaticVoidMethod(
        cls,
        mid,
        jcode,
        static_cast<jint>(frame),
        static_cast<jint>(channel),
        static_cast<jint>(player_slot),
        static_cast<jint>(flags),
        jpay
    );
    if (env->ExceptionCheck()) env->ExceptionClear();
    if (jpay) env->DeleteLocalRef(jpay);
    if (jcode) env->DeleteLocalRef(jcode);
    if (attached) vm->DetachCurrentThread();
    return 0;
}
} // namespace

using storm::jni::format_rom_info;
using storm::jni::jstr_to_utf8;
using storm::jni::make_req_pair;
using storm::jni::safe_new_string_utf;
using storm::jni::sanitize_field;

extern "C" {

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeVersion(JNIEnv* env, jclass) {
    return env->NewStringUTF(storm_snes_version());
}

JNIEXPORT jlong JNICALL
Java_ru_stormgames_snes_NativeCore_nativeCreate(JNIEnv*, jclass) {
    return reinterpret_cast<jlong>(storm_snes_create());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeDestroy(JNIEnv*, jclass, jlong handle) {
    storm::android_audio_stop();
    storm_snes_destroy(reinterpret_cast<StormSnesContext*>(handle));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeReset(JNIEnv*, jclass, jlong handle) {
    storm_snes_reset(reinterpret_cast<StormSnesContext*>(handle));
    storm::pp_bump_frame_seq();
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeLoadRomFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !path) return -1;
    std::string cpath = jstr_to_utf8(env, path);
    int rc = storm_snes_load_rom_file(ctx, cpath.c_str());
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeLoadRomBuffer(JNIEnv* env, jclass, jlong handle, jbyteArray data, jstring virtualName) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !data) return -1;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return -1;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return -1;
    std::string vname = jstr_to_utf8(env, virtualName);
    int rc = storm_snes_load_rom_buffer(ctx, bytes, static_cast<size_t>(len), vname.c_str());
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeUnloadRom(JNIEnv*, jclass, jlong handle) {
    storm::android_audio_stop();
    storm_snes_unload_rom(reinterpret_cast<StormSnesContext*>(handle));
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeInspectRomFile(JNIEnv* env, jclass, jstring path) {
    if (!path) return nullptr;
    std::string cpath = jstr_to_utf8(env, path);
    StormSnesRomInfo info{};
    if (storm_snes_inspect_rom_file(cpath.c_str(), &info) != 0) return nullptr;
    return format_rom_info(env, info);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeInspectRomBuffer(JNIEnv* env, jclass, jbyteArray data, jstring virtualName) {
    if (!data) return nullptr;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return nullptr;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return nullptr;
    std::string vname = jstr_to_utf8(env, virtualName);
    StormSnesRomInfo info{};
    int rc = storm_snes_inspect_rom_buffer(bytes, static_cast<size_t>(len), vname.c_str(), &info);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    if (rc != 0) return nullptr;
    return format_rom_info(env, info);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeGetRomInfo(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx) return nullptr;
    StormSnesRomInfo info{};
    if (storm_snes_get_rom_info(ctx, &info) != 0) return nullptr;
    return format_rom_info(env, info);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeApplyPatchFile(JNIEnv* env, jclass, jlong handle, jstring patchPath) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !patchPath) return -1;
    std::string cpath = jstr_to_utf8(env, patchPath);
    return storm_snes_apply_patch_file(ctx, cpath.c_str());
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetConfig(
    JNIEnv* env, jclass, jlong handle,
    jint regionOverride, jboolean overscanCrop, jint hiresBlend,
    jint superfxOverclockPct, jboolean reduceSlowdown,
    jint colorCorrectionMode, jint videoFilter,
    jint audioHighpassMode, jint audioInterpMode,
    jfloatArray channelVolumes, jfloat masterVolume, jfloat msu1Volume,
    jint runAheadFrames, jboolean rewindEnabled, jint rewindBufferMb, jint rewindInterval,
    jboolean dynamicRateControl, jfloat drcMaxSkew,
    jstring bsxBiosPath, jstring sufamiBiosPath, jstring sufamiSlotBPath
) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx) return -1;

    StormSnesConfig cfg{};
    storm_snes_get_default_config(&cfg);
    cfg.region_override = regionOverride;
    cfg.overscan_crop = overscanCrop ? 1 : 0;
    cfg.hires_blend = hiresBlend;
    cfg.superfx_overclock_pct = superfxOverclockPct;
    cfg.reduce_slowdown = reduceSlowdown ? 1 : 0;
    cfg.color_correction_mode = colorCorrectionMode;
    cfg.video_filter = videoFilter;
    cfg.audio_highpass_mode = audioHighpassMode;
    cfg.audio_interp_mode = audioInterpMode;

    if (channelVolumes && env->GetArrayLength(channelVolumes) >= 8) {
        jfloat* vols = env->GetFloatArrayElements(channelVolumes, nullptr);
        if (vols) {
            for (int i = 0; i < 8; ++i) cfg.channel_volumes[i] = vols[i];
            env->ReleaseFloatArrayElements(channelVolumes, vols, JNI_ABORT);
        }
    }

    cfg.master_volume = masterVolume;
    cfg.msu1_volume = msu1Volume;
    cfg.run_ahead_frames = runAheadFrames;
    cfg.rewind_enabled = rewindEnabled ? 1 : 0;
    cfg.rewind_buffer_mb = rewindBufferMb;
    cfg.rewind_interval = rewindInterval;
    cfg.dynamic_rate_control = dynamicRateControl ? 1 : 0;
    cfg.drc_max_skew = drcMaxSkew;

    auto copyPath = [&](jstring src, char* dst, size_t cap) {
        std::string s = jstr_to_utf8(env, src);
        std::snprintf(dst, cap, "%s", s.c_str());
    };
    copyPath(bsxBiosPath, cfg.bsx_bios_path, sizeof(cfg.bsx_bios_path));
    copyPath(sufamiBiosPath, cfg.sufami_bios_path, sizeof(cfg.sufami_bios_path));
    copyPath(sufamiSlotBPath, cfg.sufami_slot_b_path, sizeof(cfg.sufami_slot_b_path));

    return storm_snes_set_config(ctx, &cfg);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetKeys(JNIEnv*, jclass, jlong handle, jint mask) {
    storm_snes_set_keys(reinterpret_cast<StormSnesContext*>(handle), static_cast<uint32_t>(mask));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetPortKeys(JNIEnv*, jclass, jlong handle, jint port, jint mask) {
    storm_snes_set_port_keys(reinterpret_cast<StormSnesContext*>(handle), port, static_cast<uint32_t>(mask));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetPlayerKeys(JNIEnv*, jclass, jlong handle, jint playerIndex, jint mask) {
    storm_snes_set_player_keys(reinterpret_cast<StormSnesContext*>(handle), playerIndex, static_cast<uint32_t>(mask));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetPeripheralDevice(JNIEnv*, jclass, jlong handle, jint device) {
    storm_snes_set_peripheral_device(reinterpret_cast<StormSnesContext*>(handle), device);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetPointerInput(JNIEnv*, jclass, jlong handle, jfloat normX, jfloat normY, jint buttonsMask, jboolean offscreen) {
    storm_snes_set_pointer_input(reinterpret_cast<StormSnesContext*>(handle), normX, normY, buttonsMask, offscreen == JNI_TRUE ? 1 : 0);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetSufamiSlotB(JNIEnv* env, jclass, jlong handle, jstring slotBPath) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx) return -1;
    std::string path = jstr_to_utf8(env, slotBPath);
    return storm_snes_set_sufami_slot_b(ctx, path.empty() ? nullptr : path.c_str());
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNssGetState(JNIEnv* env, jclass, jlong handle, jintArray outState4) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    int32_t credits = 0, timer_sec = 0, dip = 0, flags = 0;
    if (storm_snes_nss_get_state(ctx, &credits, &timer_sec, &dip, &flags) != 0) return -1;
    if (outState4 && env->GetArrayLength(outState4) >= 4) {
        jint buf[4] = { credits, timer_sec, dip, flags };
        env->SetIntArrayRegion(outState4, 0, 4, buf);
    }
    return 0;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNssSetDip(JNIEnv*, jclass, jlong handle, jint dipMask) {
    storm_snes_nss_set_dip(reinterpret_cast<StormSnesContext*>(handle), dipMask);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeRunFrame(JNIEnv*, jclass, jlong handle) {
    return storm::jni_run_frame_with_tuning(reinterpret_cast<StormSnesContext*>(handle));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetFastForward(JNIEnv*, jclass, jlong handle, jfloat mult) {
    storm::jni_set_fast_forward(reinterpret_cast<StormSnesContext*>(handle), mult);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeRewindStep(JNIEnv*, jclass, jlong handle) {
    int rc = storm_snes_rewind_step(reinterpret_cast<StormSnesContext*>(handle));
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeRewindAvailableFrames(JNIEnv*, jclass, jlong handle) {
    return storm_snes_rewind_available_frames(reinterpret_cast<StormSnesContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSaveStateFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !path) return -1;
    std::string cpath = jstr_to_utf8(env, path);
    return storm_snes_save_state_file(ctx, cpath.c_str());
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeLoadStateFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !path) return -1;
    std::string cpath = jstr_to_utf8(env, path);
    int rc = storm_snes_load_state_file(ctx, cpath.c_str());
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSaveSramFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !path) return -1;
    std::string cpath = jstr_to_utf8(env, path);
    return storm_snes_save_sram_file(ctx, cpath.c_str());
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeLoadSramFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !path) return -1;
    std::string cpath = jstr_to_utf8(env, path);
    return storm_snes_load_sram_file(ctx, cpath.c_str());
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_nativeIsSramDirty(JNIEnv*, jclass, jlong handle) {
    return storm_snes_is_sram_dirty(reinterpret_cast<StormSnesContext*>(handle)) != 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeCheatsClear(JNIEnv*, jclass, jlong handle) {
    storm_snes_cheats_clear(reinterpret_cast<StormSnesContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeCheatAdd(JNIEnv* env, jclass, jlong handle, jstring name, jstring code, jboolean enabled) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !code) return -1;
    std::string cname = jstr_to_utf8(env, name);
    std::string ccode = jstr_to_utf8(env, code);
    return storm_snes_cheat_add(ctx, cname.empty() ? "Cheat" : cname.c_str(), ccode.c_str(), enabled ? 1 : 0);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeReadMemory(JNIEnv* env, jclass, jlong handle, jint region, jint addr, jbyteArray dst) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !dst) return 0;
    jsize len = env->GetArrayLength(dst);
    if (len <= 0) return 0;
    jbyte* buf = env->GetByteArrayElements(dst, nullptr);
    if (!buf) return 0;
    size_t got = storm_snes_read_memory(ctx, region, static_cast<uint32_t>(addr),
                                        reinterpret_cast<uint8_t*>(buf), static_cast<size_t>(len));
    env->ReleaseByteArrayElements(dst, buf, 0);
    return static_cast<jint>(got);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeWriteMemory(JNIEnv*, jclass, jlong handle, jint region, jint addr, jint value, jint sizeBytes) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx) return -1;
    uint8_t bytes[4] = {
        static_cast<uint8_t>(value & 0xFF),
        static_cast<uint8_t>((value >> 8) & 0xFF),
        static_cast<uint8_t>((value >> 16) & 0xFF),
        static_cast<uint8_t>((value >> 24) & 0xFF),
    };
    size_t n = (sizeBytes == 2 || sizeBytes == 4) ? static_cast<size_t>(sizeBytes) : 1;
    return storm_snes_write_memory(ctx, region, static_cast<uint32_t>(addr), bytes, n);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeMemSearchReset(JNIEnv*, jclass, jlong handle, jint region, jint valueSize) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx) return -1;
    return storm_snes_mem_search_reset(ctx, region, valueSize);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeMemSearchFilter(JNIEnv*, jclass, jlong handle, jint cmpOp, jint targetValue) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx) return -1;
    return storm_snes_mem_search_filter(ctx, cmpOp, static_cast<uint32_t>(targetValue));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeMemSearchGetResults(JNIEnv* env, jclass, jlong handle, jintArray outAddrs, jintArray outVals) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !outAddrs || !outVals) return 0;
    jsize maxN = std::min(env->GetArrayLength(outAddrs), env->GetArrayLength(outVals));
    if (maxN <= 0) return 0;
    std::vector<uint32_t> addrs(static_cast<size_t>(maxN));
    std::vector<uint32_t> vals(static_cast<size_t>(maxN));
    int got = storm_snes_mem_search_get_results(ctx, addrs.data(), vals.data(), static_cast<int>(maxN));
    if (got > 0) {
        env->SetIntArrayRegion(outAddrs, 0, got, reinterpret_cast<const jint*>(addrs.data()));
        env->SetIntArrayRegion(outVals, 0, got, reinterpret_cast<const jint*>(vals.data()));
    }
    return got;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetMsu1Volume(JNIEnv*, jclass, jlong handle, jfloat volume) {
    storm_snes_set_msu1_volume(reinterpret_cast<StormSnesContext*>(handle), volume);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_nativeIsMsu1Active(JNIEnv*, jclass, jlong handle) {
    return storm_snes_is_msu1_active(reinterpret_cast<StormSnesContext*>(handle)) != 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeSetRewindActive(JNIEnv*, jclass, jlong handle, jboolean active) {
    storm_snes_set_rewind_active(reinterpret_cast<StormSnesContext*>(handle), active == JNI_TRUE ? 1 : 0);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeFlushRewindAudio(JNIEnv*, jclass, jlong handle) {
    storm_snes_flush_rewind_audio(reinterpret_cast<StormSnesContext*>(handle));
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeComputeRaHash(JNIEnv* env, jclass, jstring path, jint platform) {
    if (!path) return nullptr;
    std::string cpath = jstr_to_utf8(env, path);
    char hash[33] = {};
    int rc = storm_snes_compute_ra_hash(cpath.c_str(), platform, hash);
    return (rc == 0) ? safe_new_string_utf(env, hash) : nullptr;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeComputeRaHashBuffer(JNIEnv* env, jclass, jbyteArray data, jint platform) {
    if (!data) return nullptr;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return nullptr;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return nullptr;
    char hash[33] = {};
    int rc = storm_snes_compute_ra_hash_buffer(bytes, static_cast<size_t>(len), platform, hash);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return (rc == 0) ? safe_new_string_utf(env, hash) : nullptr;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_setHardcoreMode(JNIEnv*, jclass, jlong handle, jboolean enabled) {
    return storm_snes_set_hardcore_mode(reinterpret_cast<StormSnesContext*>(handle), enabled == JNI_TRUE ? 1 : 0);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_snes_NativeCore_isHardcoreMode(JNIEnv*, jclass, jlong handle) {
    return storm_snes_get_hardcore_mode(reinterpret_cast<StormSnesContext*>(handle)) != 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_raGetLoadedRomHash(JNIEnv* env, jclass, jlong handle) {
    char hash[33] = {};
    if (storm_snes_get_loaded_ra_hash(reinterpret_cast<StormSnesContext*>(handle), hash) != 0) return nullptr;
    return env->NewStringUTF(hash);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_raReset(JNIEnv*, jclass, jlong handle) {
    storm_snes_ra_reset(reinterpret_cast<StormSnesContext*>(handle));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_raClearAll(JNIEnv*, jclass, jlong handle) {
    storm_snes_ra_clear_all(reinterpret_cast<StormSnesContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_raActivateAchievement(JNIEnv* env, jclass, jlong handle, jint id, jstring memaddr) {
    return storm_snes_ra_activate_achievement(reinterpret_cast<StormSnesContext*>(handle), static_cast<uint32_t>(id), jstr_to_utf8(env, memaddr).c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_raDeactivateAchievement(JNIEnv*, jclass, jlong handle, jint id) {
    storm_snes_ra_deactivate_achievement(reinterpret_cast<StormSnesContext*>(handle), static_cast<uint32_t>(id));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_raActivateLeaderboard(JNIEnv* env, jclass, jlong handle, jint id, jstring memaddr, jstring format) {
    return storm_snes_ra_activate_leaderboard(reinterpret_cast<StormSnesContext*>(handle), static_cast<uint32_t>(id),
                                              jstr_to_utf8(env, memaddr).c_str(), jstr_to_utf8(env, format).c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_raDeactivateLeaderboard(JNIEnv*, jclass, jlong handle, jint id) {
    storm_snes_ra_deactivate_leaderboard(reinterpret_cast<StormSnesContext*>(handle), static_cast<uint32_t>(id));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_raActivateRichPresence(JNIEnv* env, jclass, jlong handle, jstring script) {
    return storm_snes_ra_activate_rich_presence(reinterpret_cast<StormSnesContext*>(handle), jstr_to_utf8(env, script).c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_raPollEvent(JNIEnv* env, jclass, jlong handle) {
    StormSnesRaEvent ev{};
    if (storm_snes_ra_poll_event(reinterpret_cast<StormSnesContext*>(handle), &ev) != 1) return nullptr;
    std::string fmt = sanitize_field(ev.formatted);
    for (char& c : fmt) if (c == '|') c = '/';
    char buf[256];
    std::snprintf(buf, sizeof(buf), "%d|%u|%d|%d|%s", ev.type, ev.id, ev.value, ev.target, fmt.c_str());
    return safe_new_string_utf(env, buf);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_raGetRichPresence(JNIEnv* env, jclass, jlong handle) {
    char buf[256] = {};
    int rc = storm_snes_ra_get_rich_presence(reinterpret_cast<StormSnesContext*>(handle), buf, sizeof(buf));
    return safe_new_string_utf(env, rc < 0 ? "" : buf);
}

JNIEXPORT jlongArray JNICALL
Java_ru_stormgames_snes_NativeCore_raGetAchievementMeasured(JNIEnv* env, jclass, jlong handle, jint id) {
    uint32_t val = 0, target = 0;
    if (storm_snes_ra_get_achievement_measured(reinterpret_cast<StormSnesContext*>(handle), static_cast<uint32_t>(id), &val, &target) != 0 || target == 0) {
        return nullptr;
    }
    jlongArray arr = env->NewLongArray(2);
    if (!arr) return nullptr;
    jlong vals[2] = { static_cast<jlong>(val), static_cast<jlong>(target) };
    env->SetLongArrayRegion(arr, 0, 2, vals);
    return arr;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_raGetAchievementState(JNIEnv*, jclass, jlong handle, jint id) {
    return storm_snes_ra_get_achievement_state(reinterpret_cast<StormSnesContext*>(handle), static_cast<uint32_t>(id));
}

JNIEXPORT jbyteArray JNICALL
Java_ru_stormgames_snes_NativeCore_raSerializeProgress(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    int sz = storm_snes_ra_serialize_progress(ctx, nullptr, 0);
    if (sz <= 0) return nullptr;
    std::vector<uint8_t> buf(static_cast<size_t>(sz));
    int wrote = storm_snes_ra_serialize_progress(ctx, buf.data(), sz);
    if (wrote <= 0) return nullptr;
    jbyteArray arr = env->NewByteArray(wrote);
    if (!arr) return nullptr;
    env->SetByteArrayRegion(arr, 0, wrote, reinterpret_cast<const jbyte*>(buf.data()));
    return arr;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_raDeserializeProgress(JNIEnv* env, jclass, jlong handle, jbyteArray data) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    if (!ctx || !data) return -1;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return -1;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return -1;
    int rc = storm_snes_ra_deserialize_progress(ctx, reinterpret_cast<const uint8_t*>(bytes), static_cast<int>(len));
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return rc;
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_snes_NativeCore_raBuildLoginRequest(JNIEnv* env, jclass, jstring username, jstring password, jstring apiToken) {
    char url[512] = {}, post[1024] = {};
    int rc = storm_snes_ra_build_login_request(jstr_to_utf8(env, username).c_str(),
                                               jstr_to_utf8(env, password).c_str(),
                                               jstr_to_utf8(env, apiToken).c_str(),
                                               url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_snes_NativeCore_raBuildStartSessionRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint gameId, jstring gameHash, jboolean hardcore) {
    char url[512] = {}, post[1024] = {};
    int rc = storm_snes_ra_build_start_session_request(jstr_to_utf8(env, username).c_str(),
                                                       jstr_to_utf8(env, apiToken).c_str(),
                                                       static_cast<uint32_t>(gameId),
                                                       jstr_to_utf8(env, gameHash).c_str(),
                                                       hardcore == JNI_TRUE ? 1 : 0, url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_snes_NativeCore_raBuildAwardRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint achievementId, jboolean hardcore, jstring gameHash) {
    char url[512] = {}, post[1024] = {};
    int rc = storm_snes_ra_build_award_request(jstr_to_utf8(env, username).c_str(),
                                               jstr_to_utf8(env, apiToken).c_str(),
                                               static_cast<uint32_t>(achievementId),
                                               hardcore == JNI_TRUE ? 1 : 0,
                                               jstr_to_utf8(env, gameHash).c_str(),
                                               url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_snes_NativeCore_raBuildLboardRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint lboardId, jint score, jstring gameHash) {
    char url[512] = {}, post[1024] = {};
    int rc = storm_snes_ra_build_lboard_request(jstr_to_utf8(env, username).c_str(),
                                                jstr_to_utf8(env, apiToken).c_str(),
                                                static_cast<uint32_t>(lboardId),
                                                static_cast<int32_t>(score),
                                                jstr_to_utf8(env, gameHash).c_str(),
                                                url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_snes_NativeCore_raBuildPingRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint gameId, jstring richPresence, jstring gameHash, jboolean hardcore) {
    char url[512] = {}, post[2048] = {};
    int rc = storm_snes_ra_build_ping_request(jstr_to_utf8(env, username).c_str(),
                                              jstr_to_utf8(env, apiToken).c_str(),
                                              static_cast<uint32_t>(gameId),
                                              jstr_to_utf8(env, richPresence).c_str(),
                                              jstr_to_utf8(env, gameHash).c_str(),
                                              hardcore == JNI_TRUE ? 1 : 0,
                                              url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplayStartLocal(JNIEnv* env, jclass, jlong handle, jstring gameTitle) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    std::string gt = jstr_to_utf8(env, gameTitle);
    return static_cast<jint>(storm_snes_netplay_start_local(ctx, gt.c_str()));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplayStartLanHost(JNIEnv* env, jclass, jlong handle, jstring gameTitle, jstring roomName, jint tcpPort) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    std::string gt = jstr_to_utf8(env, gameTitle);
    std::string rn = jstr_to_utf8(env, roomName);
    return static_cast<jint>(storm_snes_netplay_start_lan_host(ctx, gt.c_str(), rn.c_str(), static_cast<uint16_t>(tcpPort)));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplayStartLanClient(JNIEnv* env, jclass, jlong handle, jstring hostIp, jint tcpPort) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    std::string ip = jstr_to_utf8(env, hostIp);
    return static_cast<jint>(storm_snes_netplay_start_lan_client(ctx, ip.c_str(), static_cast<uint16_t>(tcpPort)));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplayStartInternet(JNIEnv* env, jclass cls, jlong handle, jint mode, jstring roomCode, jint playerSlot, jstring gameTitle) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    {
        std::lock_guard<std::mutex> lk(g_relay_jni_mu);
        if (!g_relay_jvm) env->GetJavaVM(&g_relay_jvm);
        if (!g_relay_core_cls && cls) {
            g_relay_core_cls = reinterpret_cast<jclass>(env->NewGlobalRef(cls));
            if (env->ExceptionCheck()) env->ExceptionClear();
        }
        if (g_relay_core_cls && !g_relay_outbound_mid) {
            g_relay_outbound_mid = env->GetStaticMethodID(
                g_relay_core_cls,
                "onNativeRelayOutboundPacket",
                "(Ljava/lang/String;IIII[B)V"
            );
            if (!g_relay_outbound_mid || env->ExceptionCheck()) {
                env->ExceptionClear();
                g_relay_outbound_mid = nullptr;
            }
        }
    }
    std::string rc = jstr_to_utf8(env, roomCode);
    std::string gt = jstr_to_utf8(env, gameTitle);
    return static_cast<jint>(storm_snes_netplay_start_internet(ctx, static_cast<int>(mode), rc.c_str(),
                                                               static_cast<int>(playerSlot), gt.c_str(),
                                                               android_relay_send_cb, nullptr));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplaySetRelayInfo(JNIEnv*, jclass, jlong handle, jint playerCount, jint pingMs) {
    return static_cast<jint>(storm_snes_netplay_set_relay_info(
        reinterpret_cast<StormSnesContext*>(handle),
        static_cast<int>(playerCount),
        static_cast<int>(pingMs)
    ));
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplayDiscoverLan(JNIEnv* env, jclass, jint timeoutMs) {
    StormNetplayLanRoom rooms[16]{};
    int n = storm_snes_netplay_discover_lan(rooms, 16, static_cast<int>(timeoutMs));
    jclass strCls = env->FindClass("java/lang/String");
    if (!strCls || env->ExceptionCheck()) { env->ExceptionClear(); return nullptr; }
    jobjectArray arr = env->NewObjectArray(n > 0 ? n : 0, strCls, nullptr);
    if (!arr || env->ExceptionCheck()) { env->ExceptionClear(); return nullptr; }
    for (int i = 0; i < n; ++i) {
        char line[512]{};
        std::snprintf(line, sizeof(line), "%s|%u|%s|%s|%s|%d",
                      rooms[i].host_ip, static_cast<unsigned>(rooms[i].port),
                      rooms[i].room_name, rooms[i].emulator, rooms[i].game_title, rooms[i].player_count);
        env->SetObjectArrayElement(arr, i, safe_new_string_utf(env, line));
    }
    return arr;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplayPushRelayPacket(JNIEnv* env, jclass, jlong handle, jint frame, jint channel,
                                                               jint playerSlot, jint flags, jbyteArray payload) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    jbyte* ptr = nullptr;
    jsize len = 0;
    if (payload) {
        len = env->GetArrayLength(payload);
        if (len > 0) ptr = env->GetByteArrayElements(payload, nullptr);
    }
    int rc = storm_snes_netplay_push_relay_packet(ctx, static_cast<uint32_t>(frame), static_cast<uint16_t>(channel),
                                                 static_cast<uint8_t>(playerSlot), static_cast<uint8_t>(flags),
                                                 reinterpret_cast<const uint8_t*>(ptr),
                                                 static_cast<uint16_t>(len > 0 ? len : 0));
    if (ptr) env->ReleaseByteArrayElements(payload, ptr, JNI_ABORT);
    return static_cast<jint>(rc);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplayGetStatus(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormSnesContext*>(handle);
    StormNetplayStatus st{};
    if (storm_snes_netplay_get_status(ctx, &st) != 0) return safe_new_string_utf(env, "");
    char buf[384]{};
    std::snprintf(buf, sizeof(buf), "%d|%d|%d|%d|%d|%d|%llu|%llu|%s|%s",
                  st.mode, st.active, st.connected, st.player_slot, st.player_count, st.ping_ms,
                  static_cast<unsigned long long>(st.tx_packets),
                  static_cast<unsigned long long>(st.rx_packets),
                  st.room_code, st.status_text);
    return safe_new_string_utf(env, buf);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplayStop(JNIEnv*, jclass, jlong handle) {
    storm_snes_netplay_stop(reinterpret_cast<StormSnesContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplaySendInput(JNIEnv*, jclass, jlong handle, jint frame, jint playerSlot, jint padMask) {
    return storm_snes_netplay_send_input(reinterpret_cast<StormSnesContext*>(handle),
                                         static_cast<uint32_t>(frame),
                                         static_cast<uint8_t>(playerSlot),
                                         static_cast<uint32_t>(padMask));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplayPollInput(JNIEnv* env, jclass, jlong handle, jintArray outFrameSlotMask3) {
    uint32_t frame = 0, mask = 0;
    uint8_t slot = 0;
    int got = storm_snes_netplay_poll_input(reinterpret_cast<StormSnesContext*>(handle), &frame, &slot, &mask);
    if (got == 1 && outFrameSlotMask3 && env->GetArrayLength(outFrameSlotMask3) >= 3) {
        jint buf[3] = { static_cast<jint>(frame), static_cast<jint>(slot), static_cast<jint>(mask) };
        env->SetIntArrayRegion(outFrameSlotMask3, 0, 3, buf);
    }
    return got;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_snes_NativeCore_nativeNetplaySyncState(JNIEnv*, jclass, jlong handle) {
    return storm_snes_netplay_sync_state(reinterpret_cast<StormSnesContext*>(handle));
}

} // extern "C"

#endif // ANDROID
