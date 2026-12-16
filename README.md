<p align="center">
  <img src="logo.png" width="220" alt="STORM SNES Logo" />
</p>

<h1 align="center">STORM SNES</h1>

<p align="center">
  <strong>Cross-platform 16-bit emulator for Super Nintendo Entertainment System, Super Famicom, Nintendo Satellaview, Bandai Sufami Turbo, Nintendo Super System, and Super Nintendo Entertainment System (MSU-1) on Android and Windows x64</strong><br />
  Version <code>1.4.3</code> | Platforms: <code>Android (arm64-v8a, armeabi-v7a, x86_64)</code> &amp; <code>Windows x64</code>
</p>

<p align="center">
  <a href="https://github.com/ReiKatari/STORM_SNES">GitHub Repository</a> -
  <a href="https://github.com/ReiKatari/STORM_SNES/releases/tag/1.4.3">Release 1.4.3</a> -
  <a href="https://stormgamesworld.ru/programs?repo=STORM_SNES">STORM GAMES WORLD</a> -
  <a href="PRIVACY_POLICY.md">Privacy Policy</a> -
  <a href="THIRD_PARTY_LICENSES.md">Third-Party Licenses</a>
</p>

---

## Overview

**STORM SNES** is a free, open-source (MPL-2.0, zero ads, zero paywalls, zero telemetry) emulator for the **Super Nintendo** hardware ecosystem on **Android 8.0+ (API 26+)** and **Windows 10/11 (x64)** powered by the upstream **Snes9x** C++ emulation core.

### Supported Platforms (All 6 Systems)

1. **Super Nintendo Entertainment System** - `.sfc`, `.smc`, `.swc`, `.fig`, `.mgd`
2. **Super Famicom** - `.sfc`, `.smc` (NTSC-J)
3. **Nintendo Satellaview** - `.bs`, `.sfc` (`BS-X.bin` built-in BIOS + broadcast clock support)
4. **Bandai Sufami Turbo** - `.st`, `.sfc` (`STBIOS.bin` built-in BIOS + Slot A/B dual-cartridge linking)
5. **Nintendo Super System** - `.sfc`, `.smc` (Arcade Coin, 1P Start, Instruction, and DIP switch controls)
6. **Super Nintendo Entertainment System (MSU-1)** - `.sfc`, `.msu` (CD-quality PCM streaming + volume control)

### Special Co-Processors, Peripherals & Enhancements

- Full support for **SuperFX / GSU-1/2** (with 100%-800% overclocking), **SA-1**, **CX4**, **S-DD1**, **SPC7110**, **DSP-1/2/3/4**, **ST010/011/018**, **OBC1**, and **MSU-1** with built-in BIOS/coprocessor ROMs plus custom BIOS import and reset.
- **Peripherals & Audio Mixer**: Standard SNES Pad, SNES Mouse, Super Scope, Konami Justifier, 5-player Super Multitap, and 8-channel SNES S-DSP APU audio mixer.
- **Official 4K Duimon-Mega-Bezel & HSM Mega Bezel Studio Bezels**: 6 text-free landscape (`2560x1440`) and portrait (`1080x2400`) hardware bezels (Super Nintendo Entertainment System, Super Famicom, PVM-20M4U Broadcast CRT, TM-20 Studio Monitor, Retro CRT TV, and Arcade Cabinet) plus custom PNG import and 60 unique 3D console skins.
- **Customizable Touch Overlays**: 3 D-Pad visual styles, left-handed layout mode, configurable hotkey strip placement/order/scale, and non-overlapping `A/B/X/Y` + `L/R` + `NSS COIN/1P/INST` controls.
- **RetroAchievements**: Softcore & Hardcore badges, Rich Presence, leaderboards, and offline submission queue.
- **GPU Shaders & CRT Filters**: Vulkan / GLES 3.2 `librashader` (`.glsl` / `.slang` / `.slangp`) on Android, SkiaSharp SkSL on Windows, AMD FidelityFX FSR 1 & FSR 3.1, CRT Aperture Mask, Scanlines, Hi-Res `512px` blending, and CRT 4:3 aspect mode.
- **12-Language UI Localization**: English, Russian, German, French, Spanish, Italian, Portuguese (Brazil), Indonesian, Japanese, Korean, Simplified Chinese, and Hindi.

---

## Credits & Acknowledgements

- **Snes9x** (Snes9x Team, Gary Henderson, Jerremy Koot, BearOso & contributors) - Core SNES/SFC emulation engine ([https://github.com/snes9xgit/snes9x](https://github.com/snes9xgit/snes9x))
- **Duimon-Mega-Bezel** (Duimon) & **HSM Mega Bezel** (HyperspaceMadness) - Official 4K console, broadcast monitor, CRT TV, and arcade cabinet bezel artwork
- **rcheevos** (RetroAchievements.org) - RetroAchievements integration
- **librashader** (Ronny Chan / SnowflakePowered) - Cross-platform RetroArch `.slangp` shader pipeline
- **AMD FidelityFX FSR**, **Google Oboe**, **Avalonia UI**, **SkiaSharp**, and **Libretro Thumbnails**

See [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) for full license details.

---

## Release History

See [RELEASE_NOTES_1.4.3.md](RELEASE_NOTES_1.4.3.md) and [RELEASE_NOTES.md](RELEASE_NOTES.md) for full 12-language release notes for version `1.4.3`.
