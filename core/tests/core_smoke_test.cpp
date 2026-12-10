#include "storm_snes_core.h"
#include <cassert>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <vector>

namespace {

// Build a minimal valid 32 KiB SNES LoROM (.sfc) image in memory.
// Sets screen brightness $2100 = $0F, backdrop color $2122 = white ($7FFF),
// writes marker 0x42 to WRAM $7E0000, and loops cleanly.
static std::vector<uint8_t> make_synthetic_snes_lorom(const char* title, uint8_t country = 0x01) {
    std::vector<uint8_t> rom(32768, 0xEA); // fill with NOP

    // Reset handler at $8000 (file offset 0x0000 in 32KB LoROM):
    //   18        CLC
    //   FB        XCE          (native mode, M=1, X=1 by default after XCE)
    //   C2 30     REP #$30? No, keep E=0 with SEP #$30 -> 8-bit A/X/Y:
    //   E2 30     SEP #$30     (8-bit A, X, Y)
    //   A9 0F     LDA #$0F
    //   8D 00 21  STA $2100    (INIDISP: brightness 15, screen on)
    //   A9 00     LDA #$00
    //   8D 21 21  STA $2121    (CGADD = 0, backdrop color)
    //   A9 FF     LDA #$FF
    //   8D 22 21  STA $2122    (CGDATA low = 0xFF)
    //   A9 7F     LDA #$7F
    //   8D 22 21  STA $2122    (CGDATA high = 0x7F -> RGB555 white!)
    //   A9 42     LDA #$42
    //   8F 00 00 7E STA $7E0000 (WRAM[0] = 0x42)
    //   80 FE     BRA -2       (infinite loop)
    const uint8_t prog[] = {
        0x18,                   // CLC
        0xFB,                   // XCE
        0xE2, 0x30,             // SEP #$30
        0xA9, 0x0F,             // LDA #$0F
        0x8D, 0x00, 0x21,       // STA $2100
        0xA9, 0x00,             // LDA #$00
        0x8D, 0x21, 0x21,       // STA $2121
        0xA9, 0xFF,             // LDA #$FF
        0x8D, 0x22, 0x21,       // STA $2122
        0xA9, 0x7F,             // LDA #$7F
        0x8D, 0x22, 0x21,       // STA $2122
        0xA9, 0x42,             // LDA #$42
        0x8F, 0x00, 0x00, 0x7E, // STA $7E0000
        0x80, 0xFE              // BRA -2
    };
    std::memcpy(&rom[0x0000], prog, sizeof(prog));

    // LoROM header at 0x7FC0..0x7FDF
    std::memset(&rom[0x7FC0], ' ', 21);
    std::memcpy(&rom[0x7FC0], title, std::min<size_t>(std::strlen(title), 21));
    rom[0x7FD5] = 0x20; // LoROM, slow
    rom[0x7FD6] = 0x02; // ROM + RAM + Battery
    rom[0x7FD7] = 0x05; // 32 KiB ROM
    rom[0x7FD8] = 0x03; // 8 KiB SRAM
    rom[0x7FD9] = country;
    rom[0x7FDA] = 0x01; // Maker
    rom[0x7FDB] = 0x00; // Version 1.0

    // Reset vector at 0x7FFC..0x7FFD -> $8000
    rom[0x7FFC] = 0x00;
    rom[0x7FFD] = 0x80;
    // Emulation NMI / IRQ vectors -> $801E (BRA -2)
    rom[0x7FFA] = 0x1E; rom[0x7FFB] = 0x80;
    rom[0x7FFE] = 0x1E; rom[0x7FFF] = 0x80;

    // Zero checksum placeholders before summing
    rom[0x7FDC] = 0xFF; rom[0x7FDD] = 0xFF;
    rom[0x7FDE] = 0x00; rom[0x7FDF] = 0x00;

    uint32_t sum = 0;
    for (uint8_t b : rom) sum += b;
    uint16_t chk = static_cast<uint16_t>(sum & 0xFFFFu);
    uint16_t comp = static_cast<uint16_t>(chk ^ 0xFFFFu);
    rom[0x7FDC] = static_cast<uint8_t>(comp & 0xFFu);
    rom[0x7FDD] = static_cast<uint8_t>((comp >> 8) & 0xFFu);
    rom[0x7FDE] = static_cast<uint8_t>(chk & 0xFFu);
    rom[0x7FDF] = static_cast<uint8_t>((chk >> 8) & 0xFFu);
    return rom;
}

} // namespace


// ==================== Step B2 SIMD + TripleBuffer + Netplay Suite ====================
#include "storm_netplay_transport.hpp"
#include <atomic>
#include <chrono>
#include <thread>

namespace {

struct B2RelayCapture {
    std::string room_code;
    uint32_t frame = 0;
    uint16_t channel = 0;
    uint8_t player_slot = 0;
    uint8_t flags = 0;
    std::vector<uint8_t> payload;
    int calls = 0;
};

static int b2_relay_cb(const char* room_code, uint32_t frame, uint16_t channel,
                       uint8_t player_slot, uint8_t flags,
                       const uint8_t* payload, uint16_t payload_len, void* user_data) {
    auto* cap = static_cast<B2RelayCapture*>(user_data);
    if (!cap) return 0;
    cap->room_code = room_code ? room_code : "";
    cap->frame = frame;
    cap->channel = channel;
    cap->player_slot = player_slot;
    cap->flags = flags;
    cap->payload.assign(payload ? payload : nullptr, payload ? (payload + payload_len) : nullptr);
    ++cap->calls;
    return 1;
}

static bool test_b2_optimizations_and_netplay() {
    // 1. SIMD (AVX2 / ARM64 NEON / SSE2) vs Scalar bit-exact parity + throughput
    int hw_simd = 0;
    const char* simd_name = storm_snes_b2_detect_simd(&hw_simd);
    const int sw = 643;
    const int sh = 479;
    const int px_count = sw * sh;
    std::vector<uint32_t> src(static_cast<size_t>(px_count));
    for (int i = 0; i < px_count; ++i) {
        const uint32_t v = static_cast<uint32_t>(i) * 2654435761u;
        src[static_cast<size_t>(i)] = (v & 0x00FFFFFFu) | ((static_cast<uint32_t>((i * 17) & 0xFF)) << 24);
    }

    std::vector<uint32_t> dst_simd(static_cast<size_t>(px_count), 0);
    std::vector<uint32_t> dst_scalar(static_cast<size_t>(px_count), 0);
    storm_snes_b2_swizzle_rgba_to_bgra(src.data(), dst_simd.data(), px_count, 1);
    storm_snes_b2_swizzle_rgba_to_bgra(src.data(), dst_scalar.data(), px_count, 0);
    if (std::memcmp(dst_simd.data(), dst_scalar.data(), static_cast<size_t>(px_count) * sizeof(uint32_t)) != 0) {
        std::printf("[FAIL] B2 SIMD swizzle bit-exact parity mismatch\n");
        return false;
    }

    // 2x & 4x Nearest scale bit-exact parity
    std::vector<uint32_t> up2_simd(static_cast<size_t>(sw * 2) * (sh * 2), 0);
    std::vector<uint32_t> up2_scalar(static_cast<size_t>(sw * 2) * (sh * 2), 0);
    storm_snes_b2_upscale_nearest(src.data(), sw, sh, 2, up2_simd.data(), sw * 2, 1);
    storm_snes_b2_upscale_nearest(src.data(), sw, sh, 2, up2_scalar.data(), sw * 2, 0);
    if (std::memcmp(up2_simd.data(), up2_scalar.data(), up2_simd.size() * sizeof(uint32_t)) != 0) {
        std::printf("[FAIL] B2 SIMD 2x upscale bit-exact parity mismatch\n");
        return false;
    }

    std::vector<uint32_t> up4_simd(static_cast<size_t>(sw * 4) * (sh * 4), 0);
    std::vector<uint32_t> up4_scalar(static_cast<size_t>(sw * 4) * (sh * 4), 0);
    storm_snes_b2_upscale_nearest(src.data(), sw, sh, 4, up4_simd.data(), sw * 4, 1);
    storm_snes_b2_upscale_nearest(src.data(), sw, sh, 4, up4_scalar.data(), sw * 4, 0);
    if (std::memcmp(up4_simd.data(), up4_scalar.data(), up4_simd.size() * sizeof(uint32_t)) != 0) {
        std::printf("[FAIL] B2 SIMD 4x upscale bit-exact parity mismatch\n");
        return false;
    }

    auto t0 = std::chrono::steady_clock::now();
    for (int it = 0; it < 40; ++it) {
        storm_snes_b2_swizzle_rgba_to_bgra(src.data(), dst_simd.data(), px_count, 1);
    }
    auto t1 = std::chrono::steady_clock::now();
    for (int it = 0; it < 40; ++it) {
        storm_snes_b2_swizzle_rgba_to_bgra(src.data(), dst_scalar.data(), px_count, 0);
    }
    auto t2 = std::chrono::steady_clock::now();
    const double simd_ms = std::chrono::duration<double, std::milli>(t1 - t0).count();
    const double scal_ms = std::chrono::duration<double, std::milli>(t2 - t1).count();
    std::printf("[PASS] B2 SIMD (%s, hw=%d): 40x %dx%d swizzle simd=%.2fms scalar=%.2fms, 2x/4x bit-exact\n",
                simd_name ? simd_name : "?", hw_simd, sw, sh, simd_ms, scal_ms);

    // 2. StormTripleBuffer lock-free producer/consumer integrity
    struct TestFrame {
        uint32_t seq = 0;
        uint32_t data[64]{};
    };
    storm::StormTripleBuffer<TestFrame> tb;
    tb.reset();
    TestFrame* out_ptr = nullptr;
    if (tb.try_acquire_read(&out_ptr)) {
        std::printf("[FAIL] B2 StormTripleBuffer: expected empty after reset\n");
        return false;
    }
    std::atomic<bool> prod_done{false};
    std::atomic<bool> tb_ok{true};
    std::thread producer([&]() {
        for (uint32_t s = 1; s <= 4000; ++s) {
            TestFrame& wslot = tb.begin_write();
            wslot.seq = s;
            for (int k = 0; k < 64; ++k) wslot.data[k] = s ^ static_cast<uint32_t>(k * 131);
            tb.publish_write();
        }
        prod_done.store(true, std::memory_order_release);
    });
    uint32_t last_seq = 0;
    uint32_t reads = 0;
    while (!prod_done.load(std::memory_order_acquire) || tb.try_acquire_read(&out_ptr)) {
        TestFrame* f = nullptr;
        if (tb.try_acquire_read(&f)) {
            if (!f || f->seq <= last_seq) {
                tb_ok.store(false, std::memory_order_release);
                break;
            }
            for (int k = 0; k < 64; ++k) {
                if (f->data[k] != (f->seq ^ static_cast<uint32_t>(k * 131))) {
                    tb_ok.store(false, std::memory_order_release);
                    break;
                }
            }
            last_seq = f->seq;
            ++reads;
        } else {
            std::this_thread::yield();
        }
    }
    producer.join();
    if (!tb_ok.load() || last_seq == 0 || reads == 0) {
        std::printf("[FAIL] B2 StormTripleBuffer integrity failed (last_seq=%u, reads=%u)\n", last_seq, reads);
        return false;
    }
    std::printf("[PASS] B2 StormTripleBuffer: 4000 frames published, %u torn-free reads (last_seq=%u)\n", reads, last_seq);

    // 3. StormNetplayTransport 3-mode + Local-over-Internet C API tests
    StormSnesContext* host = storm_snes_create();
    StormSnesContext* cli = storm_snes_create();
    if (!host || !cli) {
        if (host) storm_snes_destroy(host);
        if (cli) storm_snes_destroy(cli);
        std::printf("[FAIL] B2 Netplay context creation failed\n");
        return false;
    }

    // 3a. Local loopback
    if (storm_snes_netplay_start_local(host, "B2 Loopback") != 0) {
        std::printf("[FAIL] B2 Netplay local start failed\n");
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }
    StormNetplayStatus st{};
    if (storm_snes_netplay_get_status(host, &st) != 0 || st.mode != STORM_NETPLAY_MODE_LOCAL || !st.connected) {
        std::printf("[FAIL] B2 Netplay local status invalid\n");
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }
    storm_snes_netplay_send_input(host, 42u, 0u, 0x00A5u);
    uint32_t rf = 0, rm = 0;
    uint8_t rs = 0;
    if (storm_snes_netplay_poll_input(host, &rf, &rs, &rm) != 1 || rf != 42u || rs != 0u || rm != 0x00A5u) {
        std::printf("[FAIL] B2 Netplay local loopback input mismatch\n");
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }
    storm_snes_netplay_stop(host);

    // 3b. Real TCP LAN host <-> client on 127.0.0.1
    const uint16_t tcp_port = 54382;
    if (storm_snes_netplay_start_lan_host(host, "B2 LAN Game", "TestRoom", tcp_port) != 0) {
        std::printf("[FAIL] B2 Netplay LAN host start failed on port %u\n", tcp_port);
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }
    if (storm_snes_netplay_start_lan_client(cli, "127.0.0.1", tcp_port) != 0) {
        std::printf("[FAIL] B2 Netplay LAN client connect failed on port %u\n", tcp_port);
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }
    bool lan_connected = false;
    for (int w = 0; w < 100; ++w) {
        storm_snes_netplay_get_status(host, &st);
        if (st.connected && st.player_count >= 2) { lan_connected = true; break; }
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    if (!lan_connected) {
        std::printf("[FAIL] B2 Netplay LAN host did not observe client connection\n");
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }
    storm_snes_netplay_send_input(host, 100u, 0u, 0x1234u);
    storm_snes_netplay_send_input(cli, 101u, 1u, 0x5678u);
    bool got_cli_rx = false, got_host_rx = false;
    for (int w = 0; w < 100 && (!got_cli_rx || !got_host_rx); ++w) {
        if (!got_cli_rx && storm_snes_netplay_poll_input(cli, &rf, &rs, &rm) == 1) {
            if (rf == 100u && rs == 0u && rm == 0x1234u) got_cli_rx = true;
        }
        if (!got_host_rx && storm_snes_netplay_poll_input(host, &rf, &rs, &rm) == 1) {
            if (rf == 101u && rs == 1u && rm == 0x5678u) got_host_rx = true;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(5));
    }
    storm_snes_netplay_stop(cli);
    storm_snes_netplay_stop(host);
    if (!got_cli_rx || !got_host_rx) {
        std::printf("[FAIL] B2 Netplay LAN TCP exchange failed (cli_rx=%d host_rx=%d)\n", got_cli_rx ? 1 : 0, got_host_rx ? 1 : 0);
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }

    // 3c. Local-over-Internet relay callback + push_relay_packet roundtrip
    B2RelayCapture cap{};
    if (storm_snes_netplay_start_internet(host, STORM_NETPLAY_MODE_LOCAL_NET_HOST, "STORM99", 0, "B2 Tunnel", b2_relay_cb, &cap) != 0 ||
        storm_snes_netplay_start_internet(cli, STORM_NETPLAY_MODE_LOCAL_NET_CLIENT, "STORM99", 1, "B2 Tunnel", nullptr, nullptr) != 0) {
        std::printf("[FAIL] B2 Netplay Internet/Local-over-Internet start failed\n");
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }
    storm_snes_netplay_set_relay_info(host, 2, 18);
    storm_snes_netplay_send_input(host, 777u, 0u, 0xCAFEu);
    if (cap.calls != 1 || cap.room_code != "STORM99" || cap.frame != 777u || cap.payload.size() != 4) {
        std::printf("[FAIL] B2 Netplay relay callback capture invalid\n");
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }
    storm_snes_netplay_push_relay_packet(cli, cap.frame, cap.channel, cap.player_slot, cap.flags,
                                     cap.payload.data(), static_cast<uint16_t>(cap.payload.size()));
    if (storm_snes_netplay_poll_input(cli, &rf, &rs, &rm) != 1 || rf != 777u || rs != 0u || rm != 0xCAFEu) {
        std::printf("[FAIL] B2 Netplay relay push/poll roundtrip failed\n");
        storm_snes_destroy(host); storm_snes_destroy(cli);
        return false;
    }
    storm_snes_netplay_stop(cli);
    storm_snes_netplay_stop(host);
    storm_snes_destroy(cli);
    storm_snes_destroy(host);
    std::printf("[PASS] B2 Netplay (Local loopback + TCP LAN 127.0.0.1:%u + Local-over-Internet relay)\n", tcp_port);
    return true;
}

} // namespace

int main() {
    std::setvbuf(stdout, nullptr, _IONBF, 0);
    std::printf("STORM SNES Core Version: %s\n", storm_snes_version());
    if (std::strcmp(storm_snes_version(), "1.2.0") != 0) {
        std::printf("[FAIL] Expected version 1.2.0, got %s\n", storm_snes_version());
        return 1;
    }

    StormSnesContext* ctx = storm_snes_create();
    if (!ctx) {
        std::printf("[FAIL] storm_snes_create returned null\n");
        return 1;
    }

    auto snes_rom = make_synthetic_snes_lorom("STORM SNES SMOKE", 0x01); // USA NTSC
    auto sfc_rom  = make_synthetic_snes_lorom("STORM SFC SMOKE ", 0x00); // JPN NTSC

    bool ok = true;

    // 1. Inspect ROM buffer (SNES + SFC)
    {
        StormSnesRomInfo info_us{}, info_jp{};
        ok &= (storm_snes_inspect_rom_buffer(snes_rom.data(), snes_rom.size(), "test_us.sfc", &info_us) == 0);
        ok &= (info_us.platform == STORM_PLATFORM_SNES);
        ok &= (storm_snes_inspect_rom_buffer(sfc_rom.data(), sfc_rom.size(), "test_jp.sfc", &info_jp) == 0);
        ok &= (info_jp.platform == STORM_PLATFORM_SFC);
        std::printf("[%s] ROM-Inspect   | US plat=%d title='%s' | JP plat=%d region='%s'\n",
                    ok ? "PASS" : "FAIL", info_us.platform, info_us.title, info_jp.platform, info_jp.region);
    }

    // 2. Load SNES ROM, test all 5 STORM COMPILER profiles, step 32 frames, verify video/audio/state/rewind/cheats/RAM/RA
    {
        StormSnesConfig cfg{};
        storm_snes_get_default_config(&cfg);
        cfg.rewind_enabled = 1;
        cfg.rewind_buffer_mb = 8;
        cfg.rewind_interval = 1;
        cfg.run_ahead_frames = 1;
        ok &= (storm_snes_set_config(ctx, &cfg) == 0);
        ok &= (storm_snes_load_rom_buffer(ctx, snes_rom.data(), snes_rom.size(), "smoke.sfc") == 0);

        StormSnesRomInfo info{};
        ok &= (storm_snes_get_rom_info(ctx, &info) == 0);
        ok &= (std::strcmp(info.active_core, STORM_CORE_BRAND_NAME) == 0);

        const int profiles[5] = {
            STORM_COMPILER_COMPATIBILITY,
            STORM_COMPILER_BALANCED,
            STORM_COMPILER_PERFORMANCE,
            STORM_COMPILER_ULTRA,
            STORM_COMPILER_AUTO,
        };
        int total_audio_frames = 0;
        std::vector<int16_t> abuf(4096 * 2);

        for (int p = 0; p < 5; ++p) {
            storm_snes_set_compiler_config(ctx, 1, profiles[p]);
            StormSnesCompilerStats stats{};
            ok &= (storm_snes_get_compiler_stats(ctx, &stats) == 0);
            for (int f = 0; f < 8; ++f) {
                storm_snes_set_keys(ctx, STORM_KEY_A | STORM_KEY_B | STORM_KEY_START);
                ok &= (storm_snes_run_frame(ctx) == 0);
                total_audio_frames += storm_snes_read_audio(ctx, abuf.data(), 4096);
            }
        }

        int w = 0, h = 0;
        float fps = 0.0f;
        ok &= (storm_snes_get_video_info(ctx, &w, &h, &fps) == 0 && w >= 256 && h >= 224 && fps > 50.0f);

        std::vector<uint32_t> rgba(static_cast<size_t>(w) * static_cast<size_t>(h), 0);
        ok &= (storm_snes_copy_frame(ctx, rgba.data(), w, STORM_PIXEL_FORMAT_RGBA8888) == 0);
        bool has_non_black = false;
        for (uint32_t px : rgba) {
            if ((px & 0x00FFFFFFu) != 0) { has_non_black = true; break; }
        }
        ok &= has_non_black && (total_audio_frames > 0);

        // Verify WRAM marker written by 65c816 program ($7E0000 == 0x42)
        uint8_t wram_marker = 0;
        ok &= (storm_snes_read_memory(ctx, STORM_MEM_WRAM, 0, &wram_marker, 1) == 1 && wram_marker == 0x42);

        // Save/Load state roundtrip
        size_t st_sz = 0;
        ok &= (storm_snes_save_state_buffer(ctx, nullptr, 0, &st_sz) == 0 && st_sz > 0);
        std::vector<uint8_t> st_buf(st_sz);
        ok &= (storm_snes_save_state_buffer(ctx, st_buf.data(), st_buf.size(), &st_sz) == 0);
        uint8_t zero = 0x00;
        ok &= (storm_snes_write_memory(ctx, STORM_MEM_WRAM, 0, &zero, 1) == 0);
        ok &= (storm_snes_load_state_buffer(ctx, st_buf.data(), st_sz) == 0);
        wram_marker = 0;
        ok &= (storm_snes_read_memory(ctx, STORM_MEM_WRAM, 0, &wram_marker, 1) == 1 && wram_marker == 0x42);

        // Rewind check
        int rw_avail = storm_snes_rewind_available_frames(ctx);
        ok &= (rw_avail > 0 && storm_snes_rewind_step(ctx) == 0);

        // Pro Action Replay cheat + RAM search
        ok &= (storm_snes_cheat_add(ctx, "TestPAR", "7E001077", 1) == 0);
        ok &= (storm_snes_run_frame(ctx) == 0);
        uint8_t cheat_val = 0;
        ok &= (storm_snes_read_memory(ctx, STORM_MEM_WRAM, 0x10, &cheat_val, 1) == 1 && cheat_val == 0x77);
        storm_snes_cheats_clear(ctx);

        // RetroAchievements hash + live trigger on SNES WRAM[0x20] == 99
        char ra_hash[33] = {};
        ok &= (storm_snes_get_loaded_ra_hash(ctx, ra_hash) == 0 && std::strlen(ra_hash) == 32);
        ok &= (storm_snes_ra_activate_achievement(ctx, 1001u, "0xH000020=99") == 0);
        ok &= (storm_snes_run_frame(ctx) == 0);
        uint8_t v99 = 99;
        ok &= (storm_snes_write_memory(ctx, STORM_MEM_WRAM, 0x20, &v99, 1) == 0);
        ok &= (storm_snes_run_frame(ctx) == 0);
        bool ra_fired = false;
        StormSnesRaEvent ev{};
        while (storm_snes_ra_poll_event(ctx, &ev) == 1) {
            if (ev.type == STORM_RA_EVENT_ACH_TRIGGERED && ev.id == 1001u) ra_fired = true;
        }
        ok &= ra_fired;

        // 2x xBRZ upscale check
        storm_snes_set_upscale(ctx, 2, STORM_UPSCALE_XBRZ);
        int uw = 0, uh = 0;
        ok &= (storm_snes_get_upscaled_size(ctx, &uw, &uh) == 0 && uw == w * 2 && uh == h * 2);
        std::vector<uint32_t> up_rgba(static_cast<size_t>(uw) * static_cast<size_t>(uh));
        ok &= (storm_snes_copy_upscaled_frame(ctx, up_rgba.data(), uw, STORM_PIXEL_FORMAT_BGRA8888, &uw, &uh) == 0);

        std::printf("[%s] SNES-Core     | %dx%d @ %.2ffps | audio=%d | state=%zuB | rewind=%d | ra=%s | 5-profiles=OK\n",
                    ok ? "PASS" : "FAIL", w, h, fps, total_audio_frames, st_sz, rw_avail, ra_hash);
    }

    storm_snes_destroy(ctx);
    ok &= test_b2_optimizations_and_netplay();
    return ok ? 0 : 1;
}
