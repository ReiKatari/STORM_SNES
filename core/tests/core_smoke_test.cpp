#include "StormAudioStereoPanorama.hpp"
#include "storm_snes_core.h"
#include "storm_internal.hpp"
#include <cassert>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <fstream>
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
    for (;;) {
        const bool done = prod_done.load(std::memory_order_acquire);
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
        } else if (done) {
            break;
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

    // 3b. Real TCP LAN host <-> client on 127.0.0.1 (try non-excluded candidate ports)
    const uint16_t candidate_ports[] = { 42382, 45382, 47382, 39382, 54382 };
    uint16_t tcp_port = 0;
    for (uint16_t p : candidate_ports) {
        if (storm_snes_netplay_start_lan_host(host, "B2 LAN Game", "TestRoom", p) == 0) {
            tcp_port = p;
            break;
        }
    }
    if (tcp_port == 0) {
        std::printf("[FAIL] B2 Netplay LAN host start failed on all candidate ports\n");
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

// Build a valid 32 KiB SNES LoROM (.sfc) exercising real MSU-1 hardware ports $2000..$2007:
// - Enables video output ($2100=$0F, white backdrop $2122=$7FFF)
// - Verifies $2002..$2007 == "S-MSU1" -> writes 0x01 to WRAM $7E0010 (0xEE on mismatch)
// - Seeks $2000..$2003 to offset 0x00000010 and reads 4 bytes from $2001 -> WRAM $7E0000..$7E0003
// - Starts track 1 ($2004..$2007) at full volume with Play|Repeat, stores $2000 status -> $7E0011
static std::vector<uint8_t> make_msu1_test_lorom(const char* title) {
    std::vector<uint8_t> rom(32768, 0xEA);
    const uint8_t prog[] = {
        0x18,                   // 0000: CLC
        0xFB,                   // 0001: XCE
        0xE2, 0x30,             // 0002: SEP #$30
        0xA9, 0x0F,             // 0004: LDA #$0F
        0x8D, 0x00, 0x21,       // 0006: STA $2100
        0xA9, 0x00,             // 0009: LDA #$00
        0x8D, 0x21, 0x21,       // 000B: STA $2121
        0xA9, 0xFF,             // 000E: LDA #$FF
        0x8D, 0x22, 0x21,       // 0010: STA $2122
        0xA9, 0x7F,             // 0013: LDA #$7F
        0x8D, 0x22, 0x21,       // 0015: STA $2122

        0xAD, 0x02, 0x20,       // 0018: LDA $2002
        0xC9, 0x53,             // 001B: CMP #'S'
        0xD0, 0x7C,             // 001D: BNE 009B
        0xAD, 0x03, 0x20,       // 001F: LDA $2003
        0xC9, 0x2D,             // 0022: CMP #'-'
        0xD0, 0x75,             // 0024: BNE 009B
        0xAD, 0x04, 0x20,       // 0026: LDA $2004
        0xC9, 0x4D,             // 0029: CMP #'M'
        0xD0, 0x6E,             // 002B: BNE 009B
        0xAD, 0x05, 0x20,       // 002D: LDA $2005
        0xC9, 0x53,             // 0030: CMP #'S'
        0xD0, 0x67,             // 0032: BNE 009B
        0xAD, 0x06, 0x20,       // 0034: LDA $2006
        0xC9, 0x55,             // 0037: CMP #'U'
        0xD0, 0x60,             // 0039: BNE 009B
        0xAD, 0x07, 0x20,       // 003B: LDA $2007
        0xC9, 0x31,             // 003E: CMP #'1'
        0xD0, 0x59,             // 0040: BNE 009B

        0xA9, 0x01,             // 0042: LDA #$01
        0x8F, 0x10, 0x00, 0x7E, // 0044: STA $7E0010

        0xA9, 0x10,             // 0048: LDA #$10
        0x8D, 0x00, 0x20,       // 004A: STA $2000
        0xA9, 0x00,             // 004D: LDA #$00
        0x8D, 0x01, 0x20,       // 004F: STA $2001
        0x8D, 0x02, 0x20,       // 0052: STA $2002
        0x8D, 0x03, 0x20,       // 0055: STA $2003
        0xAD, 0x00, 0x20,       // 0058: LDA $2000
        0x30, 0xFB,             // 005B: BMI 0058

        0xAD, 0x01, 0x20,       // 005D: LDA $2001
        0x8F, 0x00, 0x00, 0x7E, // 0060: STA $7E0000
        0xAD, 0x01, 0x20,       // 0064: LDA $2001
        0x8F, 0x01, 0x00, 0x7E, // 0067: STA $7E0001
        0xAD, 0x01, 0x20,       // 006B: LDA $2001
        0x8F, 0x02, 0x00, 0x7E, // 006E: STA $7E0002
        0xAD, 0x01, 0x20,       // 0072: LDA $2001
        0x8F, 0x03, 0x00, 0x7E, // 0075: STA $7E0003

        0xA9, 0x01,             // 0079: LDA #$01
        0x8D, 0x04, 0x20,       // 007B: STA $2004
        0xA9, 0x00,             // 007E: LDA #$00
        0x8D, 0x05, 0x20,       // 0080: STA $2005
        0x2C, 0x00, 0x20,       // 0083: BIT $2000
        0x70, 0xFB,             // 0086: BVS 0083
        0xA9, 0xFF,             // 0088: LDA #$FF
        0x8D, 0x06, 0x20,       // 008A: STA $2006
        0xA9, 0x03,             // 008D: LDA #$03
        0x8D, 0x07, 0x20,       // 008F: STA $2007

        0xAD, 0x00, 0x20,       // 0092: LDA $2000
        0x8F, 0x11, 0x00, 0x7E, // 0095: STA $7E0011

        0x80, 0xFE,             // 0099: BRA 0099 (loop)

        0xA9, 0xEE,             // 009B: LDA #$EE (fail)
        0x8F, 0x10, 0x00, 0x7E, // 009D: STA $7E0010
        0x80, 0xFE              // 00A1: BRA 00A1
    };
    std::memcpy(&rom[0x0000], prog, sizeof(prog));

    std::memset(&rom[0x7FC0], ' ', 21);
    std::memcpy(&rom[0x7FC0], title, std::min<size_t>(std::strlen(title), 21));
    rom[0x7FD5] = 0x20;
    rom[0x7FD6] = 0x02;
    rom[0x7FD7] = 0x05;
    rom[0x7FD8] = 0x03;
    rom[0x7FD9] = 0x01;
    rom[0x7FDA] = 0x01;
    rom[0x7FDB] = 0x00;

    rom[0x7FFC] = 0x00; rom[0x7FFD] = 0x80;
    rom[0x7FFA] = 0x99; rom[0x7FFB] = 0x80;
    rom[0x7FFE] = 0x99; rom[0x7FFF] = 0x80;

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

static bool write_bin_file(const std::filesystem::path& p, const uint8_t* data, size_t size) {
    std::ofstream ofs(p, std::ios::binary | std::ios::trunc);
    if (!ofs.is_open()) return false;
    if (size > 0 && data) {
        ofs.write(reinterpret_cast<const char*>(data), static_cast<std::streamsize>(size));
    }
    return ofs.good();
}

static std::vector<uint8_t> make_msu1_pcm_track(size_t stereo_frames = 22050) {
    std::vector<uint8_t> pcm(8 + stereo_frames * 4, 0);
    pcm[0] = 'M'; pcm[1] = 'S'; pcm[2] = 'U'; pcm[3] = '1';
    // Loop point = 0 (little-endian uint32)
    for (size_t i = 0; i < stereo_frames; ++i) {
        const int16_t l = static_cast<int16_t>(((i / 16) & 1) ? 12000 : -12000);
        const int16_t r = static_cast<int16_t>(((i / 16) & 1) ? -10000 : 10000);
        const size_t off = 8 + i * 4;
        pcm[off + 0] = static_cast<uint8_t>(l & 0xFF);
        pcm[off + 1] = static_cast<uint8_t>((l >> 8) & 0xFF);
        pcm[off + 2] = static_cast<uint8_t>(r & 0xFF);
        pcm[off + 3] = static_cast<uint8_t>((r >> 8) & 0xFF);
    }
    return pcm;
}

static bool test_msu1_suite() {
    namespace fs = std::filesystem;
    const fs::path base_tmp = fs::temp_directory_path() / "storm_snes_msu1_smoke_test";
    std::error_code ec;
    fs::remove_all(base_tmp, ec);

    const fs::path dir_a = base_tmp / "case_a";
    const fs::path dir_b = base_tmp / "case_b";
    fs::create_directories(dir_a, ec);
    fs::create_directories(dir_b, ec);

    auto rom = make_msu1_test_lorom("STORM MSU1 SMOKE");
    auto pcm = make_msu1_pcm_track(22050);

    bool ok = true;

    // Case (a): Populated .msu + valid "MSU1" -1.pcm with spaces/parens/brackets in filename
    {
        const fs::path rom_path = dir_a / "Test Game (USA) [MSU-1].sfc";
        const fs::path msu_path = dir_a / "Test Game (USA) [MSU-1].msu";
        const fs::path pcm_path = dir_a / "Test Game (USA) [MSU-1]-1.pcm";

        std::vector<uint8_t> msu_data(64, 0x11);
        msu_data[16] = 0xDE; msu_data[17] = 0xAD; msu_data[18] = 0xBE; msu_data[19] = 0xEF;

        ok &= write_bin_file(rom_path, rom.data(), rom.size());
        ok &= write_bin_file(msu_path, msu_data.data(), msu_data.size());
        ok &= write_bin_file(pcm_path, pcm.data(), pcm.size());

        StormSnesContext* c = storm_snes_create();
        StormSnesConfig cfg{};
        storm_snes_get_default_config(&cfg);
        cfg.rewind_enabled = 0;
        ok &= (storm_snes_set_config(c, &cfg) == 0);
        ok &= (storm_snes_load_rom_file(c, rom_path.string().c_str()) == 0);
        ok &= (storm_snes_is_msu1_active(c) == 1);

        int total_audio = 0;
        int16_t max_abs = 0;
        std::vector<int16_t> abuf(8192);
        for (int f = 0; f < 10; ++f) {
            ok &= (storm_snes_run_frame(c) == 0);
            int got = storm_snes_read_audio(c, abuf.data(), 4096);
            total_audio += got;
            for (int i = 0; i < got * 2; ++i) {
                int16_t v = abuf[static_cast<size_t>(i)];
                int16_t av = (v == -32768) ? 32767 : static_cast<int16_t>(v < 0 ? -v : v);
                if (av > max_abs) max_abs = av;
            }
        }

        uint8_t id_flag = 0, msu_status = 0;
        uint8_t data_bytes[4] = {};
        ok &= (storm_snes_read_memory(c, STORM_MEM_WRAM, 0x10, &id_flag, 1) == 1 && id_flag == 0x01);
        ok &= (storm_snes_read_memory(c, STORM_MEM_WRAM, 0x11, &msu_status, 1) == 1);
        ok &= ((msu_status & 0x07) == 0x02 && (msu_status & 0xC8) == 0x00 && (msu_status & 0x30) == 0x30);
        ok &= (storm_snes_read_memory(c, STORM_MEM_WRAM, 0x00, data_bytes, 4) == 4);
        ok &= (data_bytes[0] == 0xDE && data_bytes[1] == 0xAD && data_bytes[2] == 0xBE && data_bytes[3] == 0xEF);

        int w = 0, h = 0;
        ok &= (storm_snes_get_video_info(c, &w, &h, nullptr) == 0 && w >= 256 && h >= 224);
        std::vector<uint32_t> rgba(static_cast<size_t>(w) * static_cast<size_t>(h), 0);
        ok &= (storm_snes_copy_frame(c, rgba.data(), w, STORM_PIXEL_FORMAT_RGBA8888) == 0);
        bool has_non_black = false;
        for (uint32_t px : rgba) {
            if ((px & 0x00FFFFFFu) != 0) { has_non_black = true; break; }
        }
        ok &= has_non_black;
        ok &= (total_audio > 4000 && max_abs > 1000);

        // Verify reset & save/load state preserve MSU-1
        size_t st_sz = 0;
        ok &= (storm_snes_save_state_buffer(c, nullptr, 0, &st_sz) == 0 && st_sz > 0);
        std::vector<uint8_t> st_buf(st_sz);
        ok &= (storm_snes_save_state_buffer(c, st_buf.data(), st_buf.size(), &st_sz) == 0);
        storm_snes_reset(c);
        ok &= (storm_snes_is_msu1_active(c) == 1);
        ok &= (storm_snes_load_state_buffer(c, st_buf.data(), st_sz) == 0);
        ok &= (storm_snes_is_msu1_active(c) == 1);
        ok &= (storm_snes_run_frame(c) == 0);
        int post_audio = storm_snes_read_audio(c, abuf.data(), 4096);
        ok &= (post_audio > 0);

        storm_snes_destroy(c);
        std::printf("[%s] MSU1-CaseA    | active=1 | id=0x%02X | data=%02X%02X%02X%02X | audio=%d peak=%d\n",
                    ok ? "PASS" : "FAIL", id_flag, data_bytes[0], data_bytes[1], data_bytes[2], data_bytes[3],
                    total_audio, static_cast<int>(max_abs));
    }

    // Case (b): 0-byte .msu marker file + _1.pcm / -1.pcm audio track
    {
        bool b_ok = true;
        const fs::path rom_path = dir_b / "Test Game (USA) [MSU-1].sfc";
        const fs::path msu_path = dir_b / "Test Game (USA) [MSU-1].msu";
        const fs::path pcm_path = dir_b / "Test Game (USA) [MSU-1]-1.pcm";

        b_ok &= write_bin_file(rom_path, rom.data(), rom.size());
        b_ok &= write_bin_file(msu_path, nullptr, 0); // 0-byte marker file
        b_ok &= write_bin_file(pcm_path, pcm.data(), pcm.size());

        StormSnesContext* c = storm_snes_create();
        StormSnesConfig cfg{};
        storm_snes_get_default_config(&cfg);
        cfg.rewind_enabled = 0;
        b_ok &= (storm_snes_set_config(c, &cfg) == 0);
        b_ok &= (storm_snes_load_rom_file(c, rom_path.string().c_str()) == 0);
        b_ok &= (storm_snes_is_msu1_active(c) == 1);

        int total_audio = 0;
        int16_t max_abs = 0;
        std::vector<int16_t> abuf(8192);
        for (int f = 0; f < 10; ++f) {
            b_ok &= (storm_snes_run_frame(c) == 0);
            int got = storm_snes_read_audio(c, abuf.data(), 4096);
            total_audio += got;
            for (int i = 0; i < got * 2; ++i) {
                int16_t v = abuf[static_cast<size_t>(i)];
                int16_t av = (v == -32768) ? 32767 : static_cast<int16_t>(v < 0 ? -v : v);
                if (av > max_abs) max_abs = av;
            }
        }

        uint8_t id_flag = 0, msu_status = 0;
        b_ok &= (storm_snes_read_memory(c, STORM_MEM_WRAM, 0x10, &id_flag, 1) == 1 && id_flag == 0x01);
        b_ok &= (storm_snes_read_memory(c, STORM_MEM_WRAM, 0x11, &msu_status, 1) == 1);
        b_ok &= ((msu_status & 0x07) == 0x02 && (msu_status & 0xC8) == 0x00);
        b_ok &= (total_audio > 4000 && max_abs > 1000);

        storm_snes_destroy(c);
        std::printf("[%s] MSU1-CaseB-0B | active=1 | id=0x%02X | status=0x%02X | audio=%d peak=%d\n",
                    b_ok ? "PASS" : "FAIL", id_flag, msu_status, total_audio, static_cast<int>(max_abs));
        ok &= b_ok;
    }

    // Case (c): 0-byte .msu + Track 0 (-0.pcm) + STORM_COMPILER_ULTRA + 1.5x/6x/16x FF multipliers
    {
        bool c_ok = true;
        const fs::path dir_c = base_tmp / "case_c_track0";
        fs::create_directories(dir_c, ec);
        auto rom0 = make_msu1_test_lorom("STORM MSU1 TRK0");
        // Switch track request at 0x0079 from track 1 ($01) to track 0 ($00) and update checksum
        rom0[0x007A] = 0x00;
        rom0[0x7FDC] = 0xFF; rom0[0x7FDD] = 0xFF;
        rom0[0x7FDE] = 0x00; rom0[0x7FDF] = 0x00;
        uint32_t sum = 0;
        for (uint8_t b : rom0) sum += b;
        uint16_t chk = static_cast<uint16_t>(sum & 0xFFFFu);
        uint16_t comp = static_cast<uint16_t>(chk ^ 0xFFFFu);
        rom0[0x7FDC] = static_cast<uint8_t>(comp & 0xFFu);
        rom0[0x7FDD] = static_cast<uint8_t>((comp >> 8) & 0xFFu);
        rom0[0x7FDE] = static_cast<uint8_t>(chk & 0xFFu);
        rom0[0x7FDF] = static_cast<uint8_t>((chk >> 8) & 0xFFu);

        const fs::path rom_path = dir_c / "Track Zero (USA) (MSU1).sfc";
        const fs::path msu_path = dir_c / "Track Zero (USA) (MSU1).msu";
        const fs::path pcm0_path = dir_c / "Track Zero (USA) (MSU1)-0.pcm";
        c_ok &= write_bin_file(rom_path, rom0.data(), rom0.size());
        c_ok &= write_bin_file(msu_path, nullptr, 0);
        c_ok &= write_bin_file(pcm0_path, pcm.data(), pcm.size());

        StormSnesContext* c = storm_snes_create();
        StormSnesConfig cfg{};
        storm_snes_get_default_config(&cfg);
        cfg.rewind_enabled = 0;
        c_ok &= (storm_snes_set_config(c, &cfg) == 0);
        storm_snes_set_compiler_config(c, 1, STORM_COMPILER_ULTRA);
        c_ok &= (storm_snes_load_rom_file(c, rom_path.string().c_str()) == 0);
        c_ok &= (storm_snes_is_msu1_active(c) == 1);

        int total_audio = 0;
        int16_t max_abs = 0;
        std::vector<int16_t> abuf(8192);
        const float ff_speeds[] = {1.0f, 1.5f, 6.0f, 16.0f};
        for (int s = 0; s < 4; ++s) {
            storm_snes_set_fast_forward(c, ff_speeds[s]);
            for (int f = 0; f < 3; ++f) {
                c_ok &= (storm_snes_run_frame(c) == 0);
                int got = storm_snes_read_audio(c, abuf.data(), 4096);
                total_audio += got;
                for (int i = 0; i < got * 2; ++i) {
                    int16_t v = abuf[static_cast<size_t>(i)];
                    int16_t av = (v == -32768) ? 32767 : static_cast<int16_t>(v < 0 ? -v : v);
                    if (av > max_abs) max_abs = av;
                }
            }
        }
        storm_snes_set_fast_forward(c, 1.0f);

        uint8_t id_flag = 0, msu_status = 0;
        c_ok &= (storm_snes_read_memory(c, STORM_MEM_WRAM, 0x10, &id_flag, 1) == 1 && id_flag == 0x01);
        c_ok &= (storm_snes_read_memory(c, STORM_MEM_WRAM, 0x11, &msu_status, 1) == 1);
        c_ok &= ((msu_status & 0x07) == 0x02 && (msu_status & 0xC8) == 0x00 && (msu_status & 0x30) == 0x30);
        c_ok &= (total_audio > 1000 && max_abs > 1000);

        storm_snes_destroy(c);
        std::printf("[%s] MSU1-CaseC-T0 | active=1 | id=0x%02X | status=0x%02X | audio=%d peak=%d\n",
                    c_ok ? "PASS" : "FAIL", id_flag, msu_status, total_audio, static_cast<int>(max_abs));
        ok &= c_ok;
    }

    fs::remove_all(base_tmp, ec);
    return ok;
}

} // namespace


static bool test_stereo_panorama_e319() {
    static constexpr size_t kFrames = 1024;
    auto make_buf = [&](int16_t* dst, bool stereo) {
        for (size_t i = 0; i < kFrames; ++i) {
            if (!stereo) {
                const int16_t v = static_cast<int16_t>(std::sin(6.2831853 * 1000.0 * static_cast<double>(i) / 48000.0) * 11000.0);
                dst[i * 2] = v;
                dst[i * 2 + 1] = v;
            } else {
                dst[i * 2] = static_cast<int16_t>(std::sin(6.2831853 * 600.0 * static_cast<double>(i) / 48000.0) * 9800.0);
                dst[i * 2 + 1] = static_cast<int16_t>(std::sin(6.2831853 * 1400.0 * static_cast<double>(i) / 48000.0) * 9800.0);
            }
        }
    };
    auto measure_side_rms = [&](int level, bool stereo) -> double {
        int16_t orig[kFrames * 2];
        int16_t buf[kFrames * 2];
        make_buf(orig, stereo);
        std::memcpy(buf, orig, sizeof(buf));
        storm::audio::StormStereoPanoramaState st{};
        storm::audio::storm_apply_stereo_panorama_s16(buf, kFrames, level, st, 48000.0f, true);
        if (level == 0 && std::memcmp(buf, orig, sizeof(buf)) != 0) {
            return -1.0;
        }
        double acc = 0.0;
        for (size_t i = 256; i < kFrames; ++i) {
            const double d = static_cast<double>(buf[i * 2]) - static_cast<double>(buf[i * 2 + 1]);
            acc += d * d;
        }
        return std::sqrt(acc / static_cast<double>(kFrames - 256));
    };
    const double l0_mono = measure_side_rms(0, false);
    const double l0_st = measure_side_rms(0, true);
    const double m1 = measure_side_rms(1, false);
    const double m3 = measure_side_rms(3, false);
    const double m6 = measure_side_rms(6, false);
    const double m12 = measure_side_rms(12, false);
    const double s1 = measure_side_rms(1, true);
    const double s3 = measure_side_rms(3, true);
    const double s6 = measure_side_rms(6, true);
    const double s12 = measure_side_rms(12, true);
    const bool ok = (l0_mono == 0.0) && (l0_st >= 0.0) &&
                    (m1 < m3 && m3 < m6 && m6 < m12) &&
                    (s1 < s3 && s3 < s6 && s6 < s12);
    std::printf("[%s] E319-Panorama | L0=bit-exact mono(%.1f<%.1f<%.1f<%.1f) stereo(%.1f<%.1f<%.1f<%.1f)\n",
                ok ? "PASS" : "FAIL", m1, m3, m6, m12, s1, s3, s6, s12);
    return ok;
}

int main() {
    std::setvbuf(stdout, nullptr, _IONBF, 0);
    std::printf("STORM SNES Core Version: %s\n", storm_snes_version());
    if (std::strcmp(storm_snes_version(), "1.4.18") != 0) {
        std::printf("[FAIL] Expected version 1.4.18, got %s\n", storm_snes_version());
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

    // 3. v1.4.0 Subsystems, Audio, CC, Peripherals, Cheats, Patcher, Hardcore, E242 & Dirty-SRAM checks
    {
        bool v14_ok = true;
        auto rom = make_synthetic_snes_lorom("STORM V140 CHECK", 0x01);

        // 3a. Initial SRAM non-dirty check (even when untouched SRAM is filled or checked, SNES-065)
        StormSnesContext* c = storm_snes_create();
        StormSnesConfig cfg{};
        storm_snes_get_default_config(&cfg);
        v14_ok &= (storm_snes_set_config(c, &cfg) == 0);
        v14_ok &= (storm_snes_load_rom_buffer(c, rom.data(), rom.size(), "v140.sfc") == 0);
        v14_ok &= (storm_snes_is_sram_dirty(c) == 0);

        // Dynamic frame dimensions API (SNES-039)
        int fw = 0, fh = 0;
        v14_ok &= (storm_snes_get_frame_dimensions(c, &fw, &fh) == 0 && fw >= 256 && fh >= 224);

        // Run-Ahead audio parity (SNES-019): 0 frames vs 2 frames must produce ~same 1x audio samples
        cfg.run_ahead_frames = 0;
        storm_snes_set_config(c, &cfg);
        storm_snes_read_audio(c, nullptr, 0);
        std::vector<int16_t> abuf(8192);
        storm_snes_read_audio(c, abuf.data(), 4096); // drain
        int a0 = 0;
        for (int i = 0; i < 6; ++i) {
            storm_snes_run_frame(c);
            a0 += storm_snes_read_audio(c, abuf.data(), 4096);
        }
        cfg.run_ahead_frames = 2;
        storm_snes_set_config(c, &cfg);
        storm_snes_read_audio(c, abuf.data(), 4096); // drain
        int a2 = 0;
        for (int i = 0; i < 6; ++i) {
            storm_snes_run_frame(c);
            a2 += storm_snes_read_audio(c, abuf.data(), 4096);
        }
        v14_ok &= (a0 > 2000 && a2 > 2000 && std::abs(a2 - a0) < a0 / 3);

        // Rewind E242: after rewind_step, audio ring must have 0 stale residual frames AND rewind_active cleared
        for (int i = 0; i < 6; ++i) storm_snes_run_frame(c);
        v14_ok &= (storm_snes_rewind_step(c) == 0);
        int after_rw = storm_snes_read_audio(c, abuf.data(), 4096);
        v14_ok &= (after_rw == 0);

        // Independent CPU overclock & SuperFX overclock & frame_skip
        cfg.superfx_overclock_pct = 200;
        storm_snes_set_config(c, &cfg);
        storm_snes_set_performance(c, 150, 2);
        v14_ok &= (storm_snes_run_frame(c) == 0);

        // Audio DSP: test Gaussian / Cubic / Sinc + proportional 8-channel gain + MSU-1 volume + sample rate
        storm_snes_set_output_sample_rate(c, 44100);
        float vols[8] = {0.5f, 0.25f, 1.0f, 0.8f, 0.0f, 0.6f, 0.9f, 1.0f};
        storm_snes_set_channel_volumes(c, vols);
        storm_snes_set_msu1_volume(c, 0.75f);
        v14_ok &= (storm_snes_is_msu1_active(c) == 0);
        StormSnesAudioConfig ac{};
        ac.highpass_mode = STORM_AUDIO_HIGHPASS_ACCURATE;
        ac.master_volume = 1.0f;
        ac.msu1_volume = 0.75f;
        ac.dynamic_rate_control = 1;
        ac.drc_max_skew = 0.005f;
        ac.target_sample_rate = 44100;
        for (int i = 0; i < 8; ++i) ac.channel_volumes[i] = vols[i];
        int modes[3] = { STORM_AUDIO_INTERP_GAUSSIAN, STORM_AUDIO_INTERP_CUBIC, STORM_AUDIO_INTERP_SINC };
        for (int m : modes) {
            ac.interp_mode = m;
            v14_ok &= (storm_snes_set_audio_config(c, &ac) == 0);
            storm_snes_run_frame(c);
            int got_aud = storm_snes_read_audio(c, abuf.data(), 4096);
            v14_ok &= (got_aud > 0);
        }

        // Direct DSP interpolation unit distinction check (Gaussian vs Cubic vs Sinc on step/ramp)
        storm::AudioDsp dsp_g, dsp_c, dsp_s;
        StormSnesAudioConfig dac = ac;
        std::vector<int16_t> pulse(512 * 2, 0);
        for (int i = 0; i < 512; ++i) {
            pulse[i * 2] = static_cast<int16_t>((i & 7) == 0 ? 18000 : -4000);
            pulse[i * 2 + 1] = static_cast<int16_t>((i & 7) == 0 ? -18000 : 4000);
        }
        dac.interp_mode = STORM_AUDIO_INTERP_GAUSSIAN;
        dsp_g.push_source_frames(pulse.data(), 512, 32040, dac);
        dac.interp_mode = STORM_AUDIO_INTERP_CUBIC;
        dsp_c.push_source_frames(pulse.data(), 512, 32040, dac);
        dac.interp_mode = STORM_AUDIO_INTERP_SINC;
        dsp_s.push_source_frames(pulse.data(), 512, 32040, dac);
        std::vector<int16_t> og(1024), oc(1024), os(1024);
        int ng = dsp_g.read_frames(og.data(), 512);
        int nc = dsp_c.read_frames(oc.data(), 512);
        int ns = dsp_s.read_frames(os.data(), 512);
        v14_ok &= (ng > 100 && nc > 100 && ns > 100);
        v14_ok &= (std::memcmp(og.data(), oc.data(), static_cast<size_t>(std::min(ng, nc)) * 4) != 0);
        v14_ok &= (std::memcmp(oc.data(), os.data(), static_cast<size_t>(std::min(nc, ns)) * 4) != 0);

        // 6 Color Correction profiles + Post-Process preview render check (SNES-035)
        const int32_t sample_px[4] = { static_cast<int32_t>(0xFFC86432u), static_cast<int32_t>(0xFF32C864u),
                                       static_cast<int32_t>(0xFF6432C8u), static_cast<int32_t>(0xFFFFFFFFu) };
        int32_t prev_out[4]{};
        for (int cc = 1; cc <= 6; ++cc) {
            int32_t out_cc[4]{};
            v14_ok &= (storm_snes_render_postprocess_preview(sample_px, 2, 2, STORM_VIDEO_FILTER_NEAREST,
                                                             cc, 1.0f, 0, 0.5f, 1, 0, 0.5f,
                                                             out_cc, 2, 2) == 0);
            v14_ok &= (std::memcmp(out_cc, sample_px, sizeof(sample_px)) != 0);
            if (cc == 1) std::memcpy(prev_out, out_cc, sizeof(prev_out));
            else if (cc == 3) v14_ok &= (std::memcmp(out_cc, prev_out, sizeof(prev_out)) != 0);
        }

        // Peripherals (Pad/Mouse/SuperScope/Justifier/Multitap + 5-player keys) (SNES-064)
        for (int dev = STORM_EXP_DEVICE_PAD; dev <= STORM_EXP_DEVICE_MULTITAP; ++dev) {
            storm_snes_set_peripheral_device(c, dev);
            storm_snes_set_pointer_input(c, 0.35f, 0.65f, 1, 0);
            for (int p = 0; p < 5; ++p) storm_snes_set_player_keys(c, p, STORM_KEY_B | STORM_KEY_A);
            v14_ok &= (storm_snes_run_frame(c) == 0);
        }
        storm_snes_set_peripheral_device(c, STORM_EXP_DEVICE_PAD);

        // NSS cabinet coin / 1P / 2P / INST / SERVICE + DIP + state check (SNES-061)
        storm_snes_nss_set_dip(c, 0x05);
        storm_snes_set_keys(c, STORM_KEY_COIN | STORM_KEY_1P | STORM_KEY_2P | STORM_KEY_INST | STORM_KEY_SERVICE);
        storm_snes_run_frame(c);
        int32_t nss_cr = 0, nss_tm = 0, nss_dip = 0, nss_fl = 0;
        v14_ok &= (storm_snes_nss_get_state(c, &nss_cr, &nss_tm, &nss_dip, &nss_fl) == 0 && nss_dip == 0x05);

        // Sufami Slot B setter does not crash (SNES-063)
        v14_ok &= (storm_snes_set_sufami_slot_b(c, nullptr) == 0);

        // Cheat validation rejects malformed codes (SNES-059)
        v14_ok &= (storm_snes_cheat_add(c, "Bad", "NOT-A-CHEAT", 1) != 0);
        v14_ok &= (storm_snes_cheat_add(c, "GoodGG", "DD62-67D7", 1) == 0);
        storm_snes_cheats_clear(c);

        // CGRAM write + invalid region rejection + 1-byte step mem_search (SNES-058)
        uint8_t cg_pair[2] = { 0x1F, 0x00 };
        v14_ok &= (storm_snes_write_memory(c, STORM_MEM_CGRAM, 2, cg_pair, 2) == 0);
        v14_ok &= (storm_snes_write_memory(c, 999, 0, cg_pair, 2) != 0);
        uint8_t wram_unaligned[2] = { 0x34, 0x12 };
        v14_ok &= (storm_snes_write_memory(c, STORM_MEM_WRAM, 3, wram_unaligned, 2) == 0);
        v14_ok &= (storm_snes_mem_search_reset(c, STORM_MEM_WRAM, 2) > 0);
        v14_ok &= (storm_snes_mem_search_filter(c, STORM_SEARCH_EQ, 0x1234u) > 0);
        std::vector<uint32_t> maddrs(256), mvals(256);
        int mcnt = storm_snes_mem_search_get_results(c, maddrs.data(), mvals.data(), 256);
        bool found_odd = false;
        for (int i = 0; i < mcnt; ++i) if (maddrs[static_cast<size_t>(i)] == 3u) found_odd = true;
        v14_ok &= found_odd;

        // Hardcore blocks overclock, rewind, cheats, memory write (SNES-017/059)
        v14_ok &= (storm_snes_set_hardcore_mode(c, 1) >= 0);
        v14_ok &= (storm_snes_rewind_step(c) == STORM_ERR_HARDCORE_BLOCKED);
        v14_ok &= (storm_snes_cheat_add(c, "Blocked", "7E001055", 1) == STORM_ERR_HARDCORE_BLOCKED);
        v14_ok &= (storm_snes_write_memory(c, STORM_MEM_WRAM, 0, cg_pair, 1) == STORM_ERR_HARDCORE_BLOCKED);
        v14_ok &= (storm_snes_set_hardcore_mode(c, 0) >= 0);

        // No dead GBA JIT in StormCompiler
        StormSnesCompilerStats cst{};
        v14_ok &= (storm_snes_get_compiler_stats(c, &cst) == 0);
        v14_ok &= (std::strcmp(cst.compiler_name, STORM_COMPILER_BRAND_NAME) == 0);

        // UPS / BPS malformed bounds rejection
        const uint8_t bad_ups[8] = { 'U', 'P', 'S', '1', 0xFF, 0xFF, 0xFF, 0xFF };
        uint8_t* patched_out = nullptr;
        size_t patched_sz = 0;
        v14_ok &= (storm_snes_apply_patch_buffer(rom.data(), rom.size(), bad_ups, sizeof(bad_ups), &patched_out, &patched_sz) != 0);
        const uint8_t bad_bps[8] = { 'B', 'P', 'S', '1', 0x80, 0x80, 0x80, 0x00 };
        v14_ok &= (storm_snes_apply_patch_buffer(rom.data(), rom.size(), bad_bps, sizeof(bad_bps), &patched_out, &patched_sz) != 0);

        storm_snes_destroy(c);
        std::printf("[%s] V140-Suite    | NonDirtySRAM | RunAheadAudio | E242 | DSP3 | CC6 | Periph5P | NSS | Cheats/Mem | Hardcore\n",
                    v14_ok ? "PASS" : "FAIL");
        ok &= v14_ok;
    }

    // 4. Atomic savestate + STMC CRC32 corruption detection check
    {
        namespace fs = std::filesystem;
        bool stmc_ok = true;
        std::error_code ec;
        const fs::path tmp_dir = fs::temp_directory_path(ec) / "storm_snes_atomic_state_test";
        fs::remove_all(tmp_dir, ec);
        fs::create_directories(tmp_dir, ec);
        const fs::path state_path = tmp_dir / "slot1.sst";
        const fs::path state_tmp  = tmp_dir / "slot1.sst.tmp";

        StormSnesContext* sc = storm_snes_create();
        auto rom = make_synthetic_snes_lorom("STORM ATOMIC CHK", 0x01);
        StormSnesConfig cfg{};
        storm_snes_get_default_config(&cfg);
        stmc_ok &= (storm_snes_set_config(sc, &cfg) == 0);
        stmc_ok &= (storm_snes_load_rom_buffer(sc, rom.data(), rom.size(), "atomic.sfc") == 0);
        for (int i = 0; i < 4; ++i) stmc_ok &= (storm_snes_run_frame(sc) == 0);

        stmc_ok &= (storm_snes_save_state_file(sc, state_path.string().c_str()) == 0);
        stmc_ok &= fs::is_regular_file(state_path, ec);
        stmc_ok &= !fs::exists(state_tmp, ec);

        std::vector<uint8_t> bytes;
        {
            std::ifstream is(state_path, std::ios::binary | std::ios::ate);
            if (is) {
                const auto sz = is.tellg();
                if (sz > 12) {
                    bytes.resize(static_cast<size_t>(sz));
                    is.seekg(0);
                    is.read(reinterpret_cast<char*>(bytes.data()), sz);
                }
            }
        }
        stmc_ok &= (bytes.size() > 16 && std::memcmp(&bytes[bytes.size() - 12], "STMC", 4) == 0);
        stmc_ok &= (storm_snes_load_state_file(sc, state_path.string().c_str()) == 0);

        // Corrupt payload byte -> CRC32 trailer must reject (fail-closed)
        if (bytes.size() > 16) {
            bytes[10] ^= 0xFFu;
            write_bin_file(state_path, bytes.data(), bytes.size());
            stmc_ok &= (storm_snes_load_state_file(sc, state_path.string().c_str()) != 0);
        } else {
            stmc_ok = false;
        }

        storm_snes_destroy(sc);
        fs::remove_all(tmp_dir, ec);
        std::printf("[%s] Atomic-STMC   | SaveState CRC32 + CorruptReject\n", stmc_ok ? "PASS" : "FAIL");
        ok &= stmc_ok;
    }

    ok &= test_b2_optimizations_and_netplay();
    ok &= test_msu1_suite();
    ok &= test_stereo_panorama_e319();
    return ok ? 0 : 1;
}
