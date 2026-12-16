#include "storm_snes_core_internal.hpp"

#include <algorithm>
#include <cstdio>
#include <cstring>

namespace storm_core {

namespace {

constexpr uint16_t kPadBits[12] = {
    0,  // STORM_KEY_B
    1,  // STORM_KEY_Y
    2,  // STORM_KEY_SELECT
    3,  // STORM_KEY_START
    4,  // STORM_KEY_UP
    5,  // STORM_KEY_DOWN
    6,  // STORM_KEY_LEFT
    7,  // STORM_KEY_RIGHT
    8,  // STORM_KEY_A
    9,  // STORM_KEY_X
    10, // STORM_KEY_L
    11, // STORM_KEY_R
};

const char* const kPadNames[5][12] = {
    { "Joypad1 B", "Joypad1 Y", "Joypad1 Select", "Joypad1 Start",
      "Joypad1 Up", "Joypad1 Down", "Joypad1 Left", "Joypad1 Right",
      "Joypad1 A", "Joypad1 X", "Joypad1 L", "Joypad1 R" },
    { "Joypad2 B", "Joypad2 Y", "Joypad2 Select", "Joypad2 Start",
      "Joypad2 Up", "Joypad2 Down", "Joypad2 Left", "Joypad2 Right",
      "Joypad2 A", "Joypad2 X", "Joypad2 L", "Joypad2 R" },
    { "Joypad3 B", "Joypad3 Y", "Joypad3 Select", "Joypad3 Start",
      "Joypad3 Up", "Joypad3 Down", "Joypad3 Left", "Joypad3 Right",
      "Joypad3 A", "Joypad3 X", "Joypad3 L", "Joypad3 R" },
    { "Joypad4 B", "Joypad4 Y", "Joypad4 Select", "Joypad4 Start",
      "Joypad4 Up", "Joypad4 Down", "Joypad4 Left", "Joypad4 Right",
      "Joypad4 A", "Joypad4 X", "Joypad4 L", "Joypad4 R" },
    { "Joypad5 B", "Joypad5 Y", "Joypad5 Select", "Joypad5 Start",
      "Joypad5 Up", "Joypad5 Down", "Joypad5 Left", "Joypad5 Right",
      "Joypad5 A", "Joypad5 X", "Joypad5 L", "Joypad5 R" },
};

constexpr uint32_t kMouseBtnL = 0x100u;
constexpr uint32_t kMouseBtnR = 0x101u;
constexpr uint32_t kScopeFire = 0x110u;
constexpr uint32_t kScopeCursor = 0x111u;
constexpr uint32_t kScopeTurbo = 0x112u;
constexpr uint32_t kScopePause = 0x113u;
constexpr uint32_t kScopeOffscreen = 0x114u;
constexpr uint32_t kJustTrigger = 0x120u;
constexpr uint32_t kJustStart = 0x121u;
constexpr uint32_t kJustOffscreen = 0x122u;
constexpr uint32_t kPtrMouse = 0x200u;
constexpr uint32_t kPtrScope = 0x201u;
constexpr uint32_t kPtrJustifier = 0x202u;

} // namespace

void apply_peripheral_controllers(StormSnesContext* ctx) {
    if (!ctx || !ctx->snes9x_initialized) return;
    const int dev = ctx->peripheral_device.load(std::memory_order_acquire);
    switch (dev) {
        case STORM_EXP_DEVICE_MOUSE:
            S9xSetController(0, CTL_MOUSE, 0, 0, 0, 0);
            S9xSetController(1, CTL_JOYPAD, 1, 0, 0, 0);
            break;
        case STORM_EXP_DEVICE_SUPERSCOPE:
            S9xSetController(0, CTL_JOYPAD, 0, 0, 0, 0);
            S9xSetController(1, CTL_SUPERSCOPE, 0, 0, 0, 0);
            break;
        case STORM_EXP_DEVICE_JUSTIFIER:
            S9xSetController(0, CTL_JOYPAD, 0, 0, 0, 0);
            S9xSetController(1, CTL_JUSTIFIER, 0, 0, 0, 0);
            break;
        case STORM_EXP_DEVICE_MULTITAP:
            S9xSetController(0, CTL_JOYPAD, 0, 0, 0, 0);
            S9xSetController(1, CTL_MP5, 1, 2, 3, 4);
            break;
        case STORM_EXP_DEVICE_PAD:
        default:
            S9xSetController(0, CTL_JOYPAD, 0, 0, 0, 0);
            S9xSetController(1, CTL_JOYPAD, 1, 0, 0, 0);
            break;
    }
}

void map_snes_controls(StormSnesContext* ctx) {
    S9xUnmapAllControls();
    for (int p = 0; p < 5; ++p) {
        const uint32_t base = static_cast<uint32_t>(p + 1) << 4;
        for (int i = 0; i < 12; ++i) {
            S9xMapButton(base | kPadBits[i], S9xGetCommandT(kPadNames[p][i]), false);
        }
    }
    S9xMapButton(kMouseBtnL, S9xGetCommandT("Mouse1 L"), false);
    S9xMapButton(kMouseBtnR, S9xGetCommandT("Mouse1 R"), false);
    S9xMapPointer(kPtrMouse, S9xGetCommandT("Pointer Mouse1"), false);

    S9xMapButton(kScopeFire, S9xGetCommandT("Superscope Fire"), false);
    S9xMapButton(kScopeCursor, S9xGetCommandT("Superscope Cursor"), false);
    S9xMapButton(kScopeTurbo, S9xGetCommandT("Superscope ToggleTurbo"), false);
    S9xMapButton(kScopePause, S9xGetCommandT("Superscope Pause"), false);
    S9xMapButton(kScopeOffscreen, S9xGetCommandT("Superscope AimOffscreen"), false);
    S9xMapPointer(kPtrScope, S9xGetCommandT("Pointer Superscope"), false);

    S9xMapButton(kJustTrigger, S9xGetCommandT("Justifier1 Trigger"), false);
    S9xMapButton(kJustStart, S9xGetCommandT("Justifier1 Start"), false);
    S9xMapButton(kJustOffscreen, S9xGetCommandT("Justifier1 AimOffscreen"), false);
    S9xMapPointer(kPtrJustifier, S9xGetCommandT("Pointer Justifier1"), false);

    apply_peripheral_controllers(ctx);
}

void report_snes_inputs_and_nss(StormSnesContext* ctx) {
    if (!ctx) return;

    uint32_t p0 = ctx->key_masks[0].load(std::memory_order_acquire);
    uint32_t p1 = ctx->key_masks[1].load(std::memory_order_acquire);

    // Process NSS cabinet controls (Coin, 1P, 2P, Inst, Service) & arcade timer/credits
    const uint32_t nss_bits = p0 & (STORM_KEY_COIN | STORM_KEY_1P | STORM_KEY_INST | STORM_KEY_2P | STORM_KEY_SERVICE);
    const uint32_t rising = nss_bits & ~ctx->prev_nss_keys;
    ctx->prev_nss_keys = nss_bits;

    const int32_t time_per_credit = std::max(60, 60 * ((ctx->nss_dip_mask & 0x07) + 1));
    const bool free_play = (ctx->nss_dip_mask & 0x08) != 0;

    if (rising & STORM_KEY_COIN) {
        ctx->nss_credits = std::min<int32_t>(99, ctx->nss_credits + 1);
    }
    if (rising & STORM_KEY_1P) {
        if (ctx->nss_credits > 0 || free_play) {
            if (ctx->nss_credits > 0) --ctx->nss_credits;
            ctx->nss_timer_seconds = std::min<int32_t>(999, ctx->nss_timer_seconds + time_per_credit);
        }
    }
    if (rising & STORM_KEY_2P) {
        if (ctx->nss_credits > 0 || free_play) {
            if (ctx->nss_credits > 0) --ctx->nss_credits;
            ctx->nss_timer_seconds = std::min<int32_t>(999, ctx->nss_timer_seconds + time_per_credit);
        }
    }
    if (rising & STORM_KEY_INST) {
        ctx->nss_inst_active = !ctx->nss_inst_active;
    }
    if (rising & STORM_KEY_SERVICE) {
        ctx->nss_service_mode = !ctx->nss_service_mode;
    }
    if (ctx->nss_timer_seconds > 0 && !ctx->nss_service_mode && !ctx->nss_inst_active) {
        if (++ctx->nss_timer_frames >= 60) {
            ctx->nss_timer_frames = 0;
            --ctx->nss_timer_seconds;
        }
    }

    if (p0 & STORM_KEY_1P) p0 |= STORM_KEY_START;
    if (p0 & STORM_KEY_2P) p1 |= STORM_KEY_START;

    for (int i = 0; i < 12; ++i) {
        S9xReportButton((1u << 4) | kPadBits[i], (p0 & (1u << i)) != 0);
        S9xReportButton((2u << 4) | kPadBits[i], (p1 & (1u << i)) != 0);
    }
    for (int p = 2; p < 5; ++p) {
        const uint32_t pm = ctx->key_masks[p].load(std::memory_order_acquire);
        const uint32_t base = static_cast<uint32_t>(p + 1) << 4;
        for (int i = 0; i < 12; ++i) {
            S9xReportButton(base | kPadBits[i], (pm & (1u << i)) != 0);
        }
    }

    const int dev = ctx->peripheral_device.load(std::memory_order_acquire);
    if (dev == STORM_EXP_DEVICE_MOUSE || dev == STORM_EXP_DEVICE_SUPERSCOPE || dev == STORM_EXP_DEVICE_JUSTIFIER) {
        const float nx = std::clamp(ctx->pointer_x.load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float ny = std::clamp(ctx->pointer_y.load(std::memory_order_relaxed), 0.0f, 1.0f);
        const int btns = ctx->pointer_buttons.load(std::memory_order_relaxed);
        const bool offscr = ctx->pointer_offscreen.load(std::memory_order_relaxed);
        const int16 px = static_cast<int16>(std::clamp(static_cast<int>(nx * 255.0f + 0.5f), 0, 255));
        const int16 py = static_cast<int16>(std::clamp(static_cast<int>(ny * 223.0f + 0.5f), 0, 223));

        if (dev == STORM_EXP_DEVICE_MOUSE) {
            S9xReportPointer(kPtrMouse, px, py);
            S9xReportButton(kMouseBtnL, (btns & 1) != 0);
            S9xReportButton(kMouseBtnR, (btns & 2) != 0);
        } else if (dev == STORM_EXP_DEVICE_SUPERSCOPE) {
            S9xReportPointer(kPtrScope, px, py);
            S9xReportButton(kScopeFire, (btns & 1) != 0 && !offscr);
            S9xReportButton(kScopeCursor, (btns & 2) != 0);
            S9xReportButton(kScopeTurbo, (btns & 4) != 0);
            S9xReportButton(kScopePause, (btns & 8) != 0);
            S9xReportButton(kScopeOffscreen, offscr);
        } else {
            S9xReportPointer(kPtrJustifier, px, py);
            S9xReportButton(kJustTrigger, (btns & 1) != 0 && !offscr);
            S9xReportButton(kJustStart, (btns & 2) != 0);
            S9xReportButton(kJustOffscreen, offscr);
        }
    }
}

int netplay_sync_state_impl(StormSnesContext* ctx) {
    if (!ctx || !ctx->rom_loaded || !ctx->snes9x_initialized) return -1;
    std::vector<uint8_t> raw;
    if (!save_raw_state(ctx, raw) || raw.empty()) return -1;
    const uint32_t total = static_cast<uint32_t>(raw.size());
    constexpr uint32_t kChunk = 32768u;
    for (uint32_t off = 0; off < total; off += kChunk) {
        const uint32_t sz = std::min(kChunk, total - off);
        storm::StormMpPacket pkt{};
        pkt.frame = ctx->netplay_frame;
        pkt.channel = 5;
        pkt.player_slot = 0;
        pkt.flags = (off + sz >= total) ? 1 : 0;
        pkt.payload.resize(10u + sz);
        pkt.payload[0] = 'S';
        pkt.payload[1] = 'T';
        pkt.payload[2] = static_cast<uint8_t>(total & 0xFFu);
        pkt.payload[3] = static_cast<uint8_t>((total >> 8) & 0xFFu);
        pkt.payload[4] = static_cast<uint8_t>((total >> 16) & 0xFFu);
        pkt.payload[5] = static_cast<uint8_t>((total >> 24) & 0xFFu);
        pkt.payload[6] = static_cast<uint8_t>(off & 0xFFu);
        pkt.payload[7] = static_cast<uint8_t>((off >> 8) & 0xFFu);
        pkt.payload[8] = static_cast<uint8_t>((off >> 16) & 0xFFu);
        pkt.payload[9] = static_cast<uint8_t>((off >> 24) & 0xFFu);
        std::memcpy(pkt.payload.data() + 10u, raw.data() + off, sz);
        ctx->netplay.send_packet(pkt);
    }
    return 0;
}

void netplay_pre_frame(StormSnesContext* ctx) {
    if (!ctx) return;
    storm::StormMpStatus np_st = ctx->netplay.get_status();
    if (!np_st.active) return;
    if (np_st.mode == STORM_NETPLAY_MODE_LOCAL) return;

    const bool is_host = (np_st.mode == STORM_NETPLAY_MODE_LAN_HOST ||
                          np_st.mode == STORM_NETPLAY_MODE_INTERNET_HOST ||
                          np_st.mode == STORM_NETPLAY_MODE_LOCAL_NET_HOST);
    if (is_host && np_st.connected && !ctx->netplay_state_synced) {
        netplay_sync_state_impl(ctx);
        ctx->netplay_state_synced = true;
    }

    storm::StormMpPacket spkt{};
    while (ctx->netplay.poll_packet_channel(5, spkt)) {
        if (spkt.payload.size() >= 10 && spkt.payload[0] == 'S' && spkt.payload[1] == 'T') {
            const uint32_t total_sz = static_cast<uint32_t>(spkt.payload[2]) |
                                      (static_cast<uint32_t>(spkt.payload[3]) << 8) |
                                      (static_cast<uint32_t>(spkt.payload[4]) << 16) |
                                      (static_cast<uint32_t>(spkt.payload[5]) << 24);
            const uint32_t off = static_cast<uint32_t>(spkt.payload[6]) |
                                 (static_cast<uint32_t>(spkt.payload[7]) << 8) |
                                 (static_cast<uint32_t>(spkt.payload[8]) << 16) |
                                 (static_cast<uint32_t>(spkt.payload[9]) << 24);
            const size_t chunk_len = spkt.payload.size() - 10u;
            if (total_sz > 0 && total_sz <= 4u * 1024u * 1024u && off + chunk_len <= total_sz) {
                if (ctx->netplay_rx_total != total_sz) {
                    ctx->netplay_rx_state_buf.assign(total_sz, 0);
                    ctx->netplay_rx_total = total_sz;
                    ctx->netplay_rx_got = 0;
                }
                std::memcpy(ctx->netplay_rx_state_buf.data() + off, spkt.payload.data() + 10, chunk_len);
                ctx->netplay_rx_got += static_cast<uint32_t>(chunk_len);
                if (ctx->netplay_rx_got >= total_sz) {
                    load_raw_state(ctx, ctx->netplay_rx_state_buf.data(), total_sz);
                    ctx->netplay_frame = spkt.frame;
                    ctx->netplay_snapshots.clear();
                    ctx->netplay_remote_inputs.clear();
                    ctx->netplay_rx_total = 0;
                    ctx->netplay_rx_got = 0;
                }
            }
        }
    }

    const uint8_t my_slot = static_cast<uint8_t>(std::clamp(np_st.player_slot, 0, 4));
    const uint8_t peer_slot = (my_slot == 0) ? 1 : 0;
    const uint32_t local_pad = ctx->key_masks[my_slot].load(std::memory_order_acquire);
    ctx->netplay.send_input_state(ctx->netplay_frame, my_slot, local_pad);

    uint32_t rf = 0, rmask = 0;
    uint8_t rslot = 0;
    uint32_t earliest_mismatch = UINT32_MAX;
    while (ctx->netplay.poll_remote_input(rf, rslot, rmask)) {
        if (rslot != my_slot || np_st.mode == STORM_NETPLAY_MODE_LOCAL) {
            ctx->netplay_remote_inputs[rf] = rmask;
            if (rf < ctx->netplay_frame && rf < earliest_mismatch) {
                earliest_mismatch = rf;
            }
        }
    }

    if (earliest_mismatch != UINT32_MAX) {
        for (size_t idx = 0; idx < ctx->netplay_snapshots.size(); ++idx) {
            if (ctx->netplay_snapshots[idx].frame == earliest_mismatch) {
                const uint32_t old_pred = (peer_slot == 0) ? ctx->netplay_snapshots[idx].p0_mask : ctx->netplay_snapshots[idx].p1_mask;
                auto it_in = ctx->netplay_remote_inputs.find(earliest_mismatch);
                if (it_in != ctx->netplay_remote_inputs.end() && it_in->second != old_pred) {
                    if (load_raw_state(ctx, ctx->netplay_snapshots[idx].state.data(), ctx->netplay_snapshots[idx].state.size())) {
                        ctx->suppress_audio_push = true;
                        const uint32_t end_f = ctx->netplay_frame;
                        for (uint32_t rf_i = earliest_mismatch; rf_i < end_f; ++rf_i) {
                            auto it_r = ctx->netplay_remote_inputs.find(rf_i);
                            if (it_r != ctx->netplay_remote_inputs.end()) {
                                ctx->key_masks[peer_slot].store(it_r->second, std::memory_order_release);
                            }
                            run_single_core_frame(ctx, false);
                        }
                        ctx->suppress_audio_push = false;
                    }
                }
                break;
            }
        }
    }

    auto it_cur = ctx->netplay_remote_inputs.find(ctx->netplay_frame);
    if (it_cur != ctx->netplay_remote_inputs.end()) {
        ctx->key_masks[peer_slot].store(it_cur->second, std::memory_order_release);
    }

    if (np_st.mode != STORM_NETPLAY_MODE_LOCAL) {
        NetplayFrameSnapshot snap;
        if (save_raw_state(ctx, snap.state) && !snap.state.empty()) {
            snap.frame = ctx->netplay_frame;
            snap.p0_mask = ctx->key_masks[0].load(std::memory_order_relaxed);
            snap.p1_mask = ctx->key_masks[1].load(std::memory_order_relaxed);
            if (ctx->netplay_snapshots.size() >= 32) ctx->netplay_snapshots.pop_front();
            ctx->netplay_snapshots.push_back(std::move(snap));
        }
    }
    ++ctx->netplay_frame;
}

} // namespace storm_core

using namespace storm_core;

void S9xInitInputDevices(void) {}
void S9xHandlePortCommand(s9xcommand_t, int16, int16) {}
bool S9xPollButton(uint32, bool*) { return false; }
bool S9xPollPointer(uint32, int16*, int16*) { return false; }
bool S9xPollAxis(uint32, int16*) { return false; }

extern "C" {

STORM_SNES_API void storm_snes_set_keys(StormSnesContext* ctx, uint32_t mask) {
    if (!ctx) return;
    ctx->key_masks[0].store(mask, std::memory_order_release);
}

STORM_SNES_API void storm_snes_set_port_keys(StormSnesContext* ctx, int port, uint32_t mask) {
    storm_snes_set_player_keys(ctx, port, mask);
}

STORM_SNES_API void storm_snes_set_player_keys(StormSnesContext* ctx, int player_0_to_4, uint32_t mask) {
    if (!ctx || player_0_to_4 < 0 || player_0_to_4 > 4) return;
    ctx->key_masks[player_0_to_4].store(mask, std::memory_order_release);
}

STORM_SNES_API void storm_snes_set_peripheral_device(StormSnesContext* ctx, int device) {
    if (!ctx) return;
    const int clamped = std::clamp<int>(device, STORM_EXP_DEVICE_PAD, STORM_EXP_DEVICE_MULTITAP);
    ctx->peripheral_device.store(clamped, std::memory_order_release);
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->snes9x_initialized) {
        std::lock_guard<std::mutex> slock(g_snes_singleton_mu);
        g_active_snes_ctx = ctx;
        apply_peripheral_controllers(ctx);
    }
}

STORM_SNES_API void storm_snes_set_pointer_input(StormSnesContext* ctx, float norm_x, float norm_y, int buttons_mask, int offscreen) {
    if (!ctx) return;
    ctx->pointer_x.store(std::clamp(norm_x, 0.0f, 1.0f), std::memory_order_relaxed);
    ctx->pointer_y.store(std::clamp(norm_y, 0.0f, 1.0f), std::memory_order_relaxed);
    ctx->pointer_buttons.store(buttons_mask, std::memory_order_relaxed);
    ctx->pointer_offscreen.store(offscreen != 0, std::memory_order_relaxed);
}

STORM_SNES_API int storm_snes_nss_get_state(const StormSnesContext* ctx, int32_t* out_credits, int32_t* out_timer_seconds,
                                            int32_t* out_dip_mask, int32_t* out_flags) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (out_credits) *out_credits = ctx->nss_credits;
    if (out_timer_seconds) *out_timer_seconds = ctx->nss_timer_seconds;
    if (out_dip_mask) *out_dip_mask = ctx->nss_dip_mask;
    if (out_flags) {
        int32_t f = 0;
        if (ctx->rom_loaded && ctx->rom_info.platform == STORM_PLATFORM_NSS) f |= 1;
        if (ctx->nss_service_mode) f |= 2;
        if (ctx->nss_inst_active) f |= 4;
        *out_flags = f;
    }
    return 0;
}

STORM_SNES_API void storm_snes_nss_set_dip(StormSnesContext* ctx, int32_t dip_mask) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->nss_dip_mask = dip_mask & 0xFF;
}

STORM_SNES_API void storm_snes_cheats_clear(StormSnesContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cheats.clear();
    rebuild_cheats_on_core(ctx);
}

STORM_SNES_API int storm_snes_cheat_add(StormSnesContext* ctx, const char* name, const char* code, int enabled) {
    if (!ctx || !code) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    CheatEntry entry;
    entry.name = name ? name : "Cheat";
    entry.raw_code = code;
    entry.enabled = enabled ? 1 : 0;
    bool all_valid = false;
    entry.lines = storm::parse_and_normalize_cheat_lines(code, &all_valid);
    if (!all_valid || entry.lines.empty()) return -1;
    ctx->cheats.push_back(std::move(entry));
    rebuild_cheats_on_core(ctx);
    return 0;
}

STORM_SNES_API size_t storm_snes_read_memory(const StormSnesContext* ctx, int region, uint32_t addr, uint8_t* dst, size_t len) {
    if (!ctx || !dst || len == 0) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return 0;

    const uint8_t* base = nullptr;
    size_t blk_size = 0;
    int fast_slot = -1;

    switch (region) {
        case STORM_MEM_WRAM:       base = Memory.RAM; blk_size = sizeof(Memory.RAM); fast_slot = storm::FASTMEM_SLOT_0; break;
        case STORM_MEM_CART_RAM:   base = Memory.SRAM; blk_size = get_sram_byte_size(); fast_slot = storm::FASTMEM_SLOT_1; break;
        case STORM_MEM_VRAM:       base = Memory.VRAM; blk_size = sizeof(Memory.VRAM); fast_slot = storm::FASTMEM_SLOT_2; break;
        case STORM_MEM_IRAM:       if (Memory.FillRAM && Settings.SA1) { base = Memory.FillRAM + 0x3000; blk_size = 0x800; fast_slot = storm::FASTMEM_SLOT_3; } break;
        case STORM_MEM_CART_ROM:   base = Memory.ROM; blk_size = Memory.CalculatedSize; fast_slot = storm::FASTMEM_SLOT_4; break;
        case STORM_MEM_OAM:        base = PPU.OAMData; blk_size = sizeof(PPU.OAMData); break;
        case STORM_MEM_CGRAM:      base = reinterpret_cast<const uint8_t*>(PPU.CGDATA); blk_size = sizeof(PPU.CGDATA); break;
        case STORM_MEM_APU_RAM:    base = SNES::smp.apuram; blk_size = 65536; break;
        case STORM_MEM_SYSTEM_BUS: base = Memory.RAM; blk_size = sizeof(Memory.RAM); break;
        default: return 0;
    }

    if (ctx->compiler.enabled() && fast_slot >= 0) {
        size_t copied = 0;
        if (ctx->compiler.fastmem().try_read(fast_slot, addr, dst, len, &copied)) {
            return copied;
        }
    }
    if (!base || addr >= blk_size) return 0;
    const size_t to_copy = std::min(len, blk_size - addr);
    std::memcpy(dst, base + addr, to_copy);
    return to_copy;
}

STORM_SNES_API int storm_snes_write_memory(StormSnesContext* ctx, int region, uint32_t addr, const uint8_t* src, size_t len) {
    if (!ctx || !src || len == 0) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded || !ctx->snes9x_initialized) return -1;

    uint8_t* base = nullptr;
    size_t blk_size = 0;
    switch (region) {
        case STORM_MEM_WRAM:       base = Memory.RAM; blk_size = sizeof(Memory.RAM); break;
        case STORM_MEM_CART_RAM:   base = Memory.SRAM; blk_size = get_sram_byte_size(); break;
        case STORM_MEM_VRAM:       base = Memory.VRAM; blk_size = sizeof(Memory.VRAM); break;
        case STORM_MEM_IRAM:       if (Memory.FillRAM && Settings.SA1) { base = Memory.FillRAM + 0x3000; blk_size = 0x800; } break;
        case STORM_MEM_OAM:        base = PPU.OAMData; blk_size = sizeof(PPU.OAMData); break;
        case STORM_MEM_CGRAM:      base = reinterpret_cast<uint8_t*>(PPU.CGDATA); blk_size = sizeof(PPU.CGDATA); break;
        case STORM_MEM_APU_RAM:    base = SNES::smp.apuram; blk_size = 65536; break;
        case STORM_MEM_SYSTEM_BUS: base = Memory.RAM; blk_size = sizeof(Memory.RAM); break;
        default:                   return -1;
    }
    if (!base || addr >= blk_size) return -1;
    const size_t to_copy = std::min(len, blk_size - addr);
    std::memcpy(base + addr, src, to_copy);
    return 0;
}

STORM_SNES_API int storm_snes_compute_ra_hash(const char* rom_path, int platform, char* out_hash_33) {
    if (!rom_path || !out_hash_33) return -1;
    std::vector<uint8_t> bytes;
    if (!read_file_bytes(rom_path, bytes)) return -1;
    return storm_snes_compute_ra_hash_buffer(bytes.data(), bytes.size(), platform, out_hash_33);
}

STORM_SNES_API int storm_snes_compute_ra_hash_buffer(const void* data, size_t size, int platform, char* out_hash_33) {
    (void)platform;
    if (!data || size == 0 || !out_hash_33) return -1;
    return rc_hash_generate_from_buffer(out_hash_33, RC_CONSOLE_SUPER_NINTENDO,
                                        static_cast<const uint8_t*>(data), size) ? 0 : -1;
}

STORM_SNES_API int storm_snes_get_loaded_ra_hash(const StormSnesContext* ctx, char* out_hash_33) {
    if (!ctx || !out_hash_33) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || ctx->rom_data.empty()) return -1;
    return storm_snes_compute_ra_hash_buffer(ctx->rom_data.data(), ctx->rom_data.size(),
                                             ctx->rom_info.platform, out_hash_33);
}

static size_t read_region_snapshot(const StormSnesContext* ctx, int region, std::vector<uint8_t>& buf) {
    size_t expected = 0x20000;
    if (region == STORM_MEM_CART_RAM) expected = 0x80000;
    else if (region == STORM_MEM_VRAM) expected = 0x10000;
    else if (region == STORM_MEM_IRAM) expected = 0x800;
    else if (region == STORM_MEM_CGRAM) expected = 0x200;
    else if (region == STORM_MEM_OAM) expected = 0x220;
    else if (region == STORM_MEM_APU_RAM) expected = 0x10000;
    buf.assign(expected, 0);
    const size_t got = storm_snes_read_memory(ctx, region, 0, buf.data(), buf.size());
    buf.resize(got);
    return got;
}

STORM_SNES_API int storm_snes_mem_search_reset(StormSnesContext* ctx, int region, int value_size_bytes) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded) return -1;
    std::vector<uint8_t> snap;
    if (read_region_snapshot(ctx, region, snap) == 0) return 0;
    ctx->mem_search.reset(region, value_size_bytes, snap.data(), snap.size());
    return ctx->mem_search.count();
}

STORM_SNES_API int storm_snes_mem_search_filter(StormSnesContext* ctx, int cmp_op, uint32_t target_value) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    if (!ctx->rom_loaded || !ctx->mem_search.initialized()) return -1;
    std::vector<uint8_t> snap;
    if (read_region_snapshot(ctx, ctx->mem_search.region(), snap) == 0) return 0;
    return ctx->mem_search.filter(cmp_op, target_value, snap.data(), snap.size());
}

STORM_SNES_API int storm_snes_mem_search_get_results(const StormSnesContext* ctx, uint32_t* out_addrs, uint32_t* out_vals, int max_count) {
    if (!ctx || !out_addrs || !out_vals || max_count <= 0) return 0;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded || !ctx->mem_search.initialized()) return 0;
    std::vector<uint8_t> snap;
    read_region_snapshot(ctx, ctx->mem_search.region(), snap);
    return ctx->mem_search.get_results(out_addrs, out_vals, max_count, snap.data(), snap.size());
}

STORM_SNES_API int storm_snes_netplay_start_local(StormSnesContext* ctx, const char* game_title) {
    if (!ctx) return -1;
    ctx->netplay_frame = 0;
    ctx->netplay_state_synced = false;
    return ctx->netplay.start_local_loopback("STORM SNES", game_title ? game_title : "") ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_start_lan_host(StormSnesContext* ctx, const char* game_title, const char* room_name, uint16_t tcp_port) {
    if (!ctx) return -1;
    ctx->netplay_frame = 0;
    ctx->netplay_state_synced = false;
    const uint16_t port = (tcp_port == 0) ? 54325 : tcp_port;
    return ctx->netplay.start_lan_host("STORM SNES", game_title ? game_title : "", room_name ? room_name : "", port) ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_start_lan_client(StormSnesContext* ctx, const char* host_ip, uint16_t tcp_port) {
    if (!ctx) return -1;
    ctx->netplay_frame = 0;
    ctx->netplay_state_synced = false;
    const uint16_t port = (tcp_port == 0) ? 54325 : tcp_port;
    return ctx->netplay.start_lan_client(host_ip ? host_ip : "127.0.0.1", port) ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_start_internet(StormSnesContext* ctx, int mode, const char* room_code, int player_slot,
                                                     const char* game_title, StormNetplayRelaySendCallback relay_cb, void* user_data) {
    if (!ctx) return -1;
    ctx->netplay_frame = 0;
    ctx->netplay_state_synced = false;
    storm::StormNetplayTransport::RelaySendFn fn = nullptr;
    if (relay_cb) {
        fn = [relay_cb, user_data](const std::string& code, const storm::StormMpPacket& pkt) -> bool {
            const uint8_t* ptr = pkt.payload.empty() ? nullptr : pkt.payload.data();
            const uint16_t len = static_cast<uint16_t>(std::min<size_t>(pkt.payload.size(), 60000u));
            return relay_cb(code.c_str(), pkt.frame, pkt.channel, pkt.player_slot, pkt.flags, ptr, len, user_data) != 0;
        };
    }
    return ctx->netplay.start_internet_room(mode, room_code ? room_code : "", player_slot,
                                            "STORM SNES", game_title ? game_title : "", std::move(fn)) ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_discover_lan(StormNetplayLanRoom* out_rooms, int max_rooms, int timeout_ms) {
    if (!out_rooms || max_rooms <= 0) return 0;
    auto rooms = storm::StormNetplayTransport::discover_lan_rooms(timeout_ms);
    const int n = static_cast<int>(std::min<size_t>(rooms.size(), static_cast<size_t>(max_rooms)));
    for (int i = 0; i < n; ++i) {
        std::memset(&out_rooms[i], 0, sizeof(StormNetplayLanRoom));
        std::snprintf(out_rooms[i].host_ip, sizeof(out_rooms[i].host_ip), "%s", rooms[i].host_ip.c_str());
        out_rooms[i].port = rooms[i].port;
        std::snprintf(out_rooms[i].room_name, sizeof(out_rooms[i].room_name), "%s", rooms[i].room_name.c_str());
        std::snprintf(out_rooms[i].emulator, sizeof(out_rooms[i].emulator), "%s", rooms[i].emulator.c_str());
        std::snprintf(out_rooms[i].game_title, sizeof(out_rooms[i].game_title), "%s", rooms[i].game_title.c_str());
        out_rooms[i].player_count = rooms[i].player_count;
    }
    return n;
}

STORM_SNES_API int storm_snes_netplay_push_relay_packet(StormSnesContext* ctx, uint32_t frame, uint16_t channel, uint8_t player_slot,
                                                        uint8_t flags, const uint8_t* payload, uint16_t payload_len) {
    if (!ctx) return -1;
    storm::StormMpPacket pkt{};
    pkt.frame = frame;
    pkt.channel = channel;
    pkt.player_slot = player_slot;
    pkt.flags = flags;
    if (payload && payload_len > 0) pkt.payload.assign(payload, payload + payload_len);
    ctx->netplay.push_incoming_relay_packet(pkt);
    return 0;
}

STORM_SNES_API int storm_snes_netplay_get_status(const StormSnesContext* ctx, StormNetplayStatus* out_status) {
    if (!ctx || !out_status) return -1;
    storm::StormMpStatus st = ctx->netplay.get_status();
    std::memset(out_status, 0, sizeof(StormNetplayStatus));
    out_status->mode = st.mode;
    out_status->active = st.active ? 1 : 0;
    out_status->connected = st.connected ? 1 : 0;
    out_status->player_slot = st.player_slot;
    out_status->player_count = st.player_count;
    out_status->ping_ms = st.ping_ms;
    out_status->tx_packets = st.tx_packets;
    out_status->rx_packets = st.rx_packets;
    std::snprintf(out_status->room_code, sizeof(out_status->room_code), "%s", st.room_code.c_str());
    std::snprintf(out_status->status_text, sizeof(out_status->status_text), "%s", st.status_text.c_str());
    return 0;
}

STORM_SNES_API void storm_snes_netplay_stop(StormSnesContext* ctx) {
    if (!ctx) return;
    ctx->netplay.stop();
}

STORM_SNES_API int storm_snes_netplay_send_input(StormSnesContext* ctx, uint32_t frame, uint8_t player_slot, uint32_t pad_mask) {
    if (!ctx) return -1;
    return ctx->netplay.send_input_state(frame, player_slot, pad_mask) ? 0 : -1;
}

STORM_SNES_API int storm_snes_netplay_poll_input(StormSnesContext* ctx, uint32_t* out_frame, uint8_t* out_player_slot, uint32_t* out_pad_mask) {
    if (!ctx) return 0;
    uint32_t f = 0;
    uint8_t s = 0;
    uint32_t m = 0;
    if (!ctx->netplay.poll_remote_input(f, s, m)) return 0;
    if (out_frame) *out_frame = f;
    if (out_player_slot) *out_player_slot = s;
    if (out_pad_mask) *out_pad_mask = m;
    return 1;
}

STORM_SNES_API int storm_snes_netplay_sync_state(StormSnesContext* ctx) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    return storm_core::netplay_sync_state_impl(ctx);
}

STORM_SNES_API int storm_snes_netplay_set_relay_info(StormSnesContext* ctx, int player_count, int ping_ms) {
    if (!ctx) return -1;
    ctx->netplay.set_relay_player_count(player_count, ping_ms);
    return 0;
}

} // extern "C"

namespace storm {

StormRaState* ra_state_from_ctx(const StormSnesContext* ctx) { return ctx ? ctx->ra_state : nullptr; }
std::recursive_mutex& core_mutex_from_ctx(const StormSnesContext* ctx) { return ctx->core_mu; }
bool is_hardcore_from_ctx(const StormSnesContext* ctx) { return ctx ? ctx->hardcore_mode : false; }

uint32_t ra_peek_core_memory(const StormSnesContext* ctx, uint32_t address, uint8_t* buffer, uint32_t num_bytes) {
    if (!ctx || !ctx->rom_loaded || !ctx->snes9x_initialized || !buffer || num_bytes == 0) return 0;
    std::memset(buffer, 0, num_bytes);
    const uint8_t* wram = Memory.RAM;
    const uint8_t* sram = Memory.SRAM;
    const size_t sram_sz = storm_core::get_sram_byte_size();
    const uint8_t* iram = (Memory.FillRAM && Settings.SA1) ? (Memory.FillRAM + 0x3000) : nullptr;
    for (uint32_t i = 0; i < num_bytes; ++i) {
        const uint32_t addr = address + i;
        if (addr <= 0x01FFFFu) {
            buffer[i] = wram[addr];
        } else if (addr >= 0x020000u && addr <= 0x09FFFFu) {
            const uint32_t off = addr - 0x020000u;
            if (sram && off < sram_sz) buffer[i] = sram[off];
        } else if (addr >= 0x0A0000u && addr <= 0x0A07FFu) {
            const uint32_t off = addr - 0x0A0000u;
            if (iram) buffer[i] = iram[off];
        }
    }
    return num_bytes;
}

} // namespace storm
