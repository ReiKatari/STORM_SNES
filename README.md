<p align="center">
  <img src="logo.png" width="220" alt="STORM SNES Logo" />
</p>

<h1 align="center">STORM SNES</h1>

<p align="center">
  <strong>Cross-platform 16-bit emulator for Super Nintendo (SNES), Nintendo Super Famicom, Satellaview (BS-X), Bandai Sufami Turbo, Nintendo Super System (NSS), and Super Nintendo Entertainment System (MSU-1) Enhanced on Android and Windows x64</strong><br />
  Version <code>1.2.0</code> | Platforms: <code>Android (arm64-v8a, armeabi-v7a, x86_64)</code> &amp; <code>Windows x64</code>
</p>

<p align="center">
  <a href="https://github.com/ReiKatari/STORM_SNES">GitHub Repository</a> -
  <a href="https://github.com/ReiKatari/STORM_SNES/releases/tag/1.2.0">Release 1.2.0</a> -
  <a href="https://stormgamesworld.ru/programs?repo=STORM_SNES">STORM GAMES WORLD</a> -
  <a href="PRIVACY_POLICY.md">Privacy Policy</a> -
  <a href="THIRD_PARTY_LICENSES.md">Third-Party Licenses</a>
</p>

---

## Overview

**STORM SNES** is a free, open-source (MPL-2.0, zero ads, zero paywalls, zero telemetry) emulator for the **Super Nintendo** hardware ecosystem on **Android 8.0+ (API 26+)** and **Windows 10/11 (x64)** built on the unified **STORM CORE** engine and **STORM COMPILER** accelerator.

### Supported Platforms (All 6 Systems)

1. **Super Nintendo Entertainment System (`SNES`)** - `.sfc`, `.smc`, `.swc`, `.fig`, `.mgd`
2. **Nintendo Super Famicom (`Super Famicom`)** - `.sfc`, `.smc` (NTSC-J)
3. **Nintendo Satellaview (`Satellaview`)** - `.bs`, `.sfc` (`BS-X.bin` BIOS + broadcast clock support)
4. **Bandai Sufami Turbo (`Sufami Turbo`)** - `.st`, `.sfc` (`STBIOS.bin` + dual-slot cartridge linking)
5. **Nintendo Super System (`NSS`)** - `.sfc`, `.smc` (Arcade Coin, 1P Start, Instruction controls)
6. **Super Nintendo Entertainment System (MSU-1)** - `.sfc`, `.msu` (CD-quality PCM streaming + video enhancement)

### Special Co-Processors & Enhancements

- Full support for **SuperFX / GSU-1/2** (with 100%-800% overclocking), **SA-1**, **CX4**, **S-DD1**, **SPC7110**, **DSP-1/2/3/4**, **OBC1**, and **MSU-1**.
- **5-Profile STORM COMPILER**: `Auto`, `Compatibility`, `Balanced`, `Performance`, and `Ultra` controlling fast-paths, Run-Ahead (`0-2` frames), Reduce Slowdown, Hi-Res `512x448`/`512x478` blending, and SPC700 audio interpolation.
- **60 Unique 3D Console Skins** (10 dedicated photorealistic 3D shells for every single one of the 6 platforms on both Android and Windows) plus **6 System Bezels** with custom PNG import.
- **13 Touch & Button Deck Styles** featuring a non-overlapping SNES `A/B/X/Y` diamond, `L/R` shoulders, `SELECT/START`, `NSS COIN/1P/INST`, and unified customizable hotkeys strip.
- **RetroAchievements (`RC_CONSOLE_SUPER_NINTENDO`)**: Softcore & Hardcore badges, Rich Presence, leaderboards, and offline submission queue.
- **GPU Shaders & CRT Filters**: Vulkan / GLES 3.2 `librashader` (`.glsl` / `.slang` / `.slangp`) on Android, SkiaSharp SkSL on Windows, AMD FidelityFX FSR 3.1 (6 tiers, Super Quality 80% default), CRT Mask, Scanlines, Hi-Res Merge/Blur, and overscan crop.
- **Memory & Cheats**: Live WRAM/SRAM/APU RAM/VRAM search, Pro Action Replay & Game Genie cheats, Rewind buffer, Save States (`0-9`), and 12-language UI localization.

---

## Release History

See [RELEASE_NOTES.md](RELEASE_NOTES.md) for full 12-language release notes for version `1.0.0`.
