# Multi-License Architecture & Core Separation - STORM SNES

**Version:** 1.4.25
**Original Wrapper & UI License:** MPL-2.0 (Mozilla Public License Version 2.0)
**Bundled Emulation Cores:** Snes9x Non-Commercial / Custom License (Snes9x)

---

## 1. License Separation Notice

STORM SNES is structured with explicit separation between original STORM TEAM application/wrapper code and third-party emulation cores:

1. **Original STORM TEAM Code (`app/`, `core/src/`, `core/include/`, `windows/`)**:
   - Android Jetpack Compose UI, Kotlin runtime bridges, native C++ JNI/audio/shader wrapper layers, and the Rust/WebView2 Windows desktop client are original works licensed under **MPL-2.0** (see [LICENSE](LICENSE)).
2. **Third-Party Emulation Cores (`core/third_party/`)**:
   - Upstream emulation cores remain governed by their respective upstream licenses listed below.
3. **Combined Binary Distributions**:
   - Original STORM SNES wrapper, Kotlin/Compose UI, and Rust desktop host source files are licensed under MPL-2.0. The bundled Snes9x emulation core is governed by the Snes9x Non-Commercial License; commercial redistribution of Snes9x or combined binaries containing Snes9x is strictly prohibited without prior permission from the Snes9x authors.

---

## 2. Emulation Cores in This Repository

| Core / Engine | Upstream License | Source Directory | Upstream Repository |
| --- | --- | --- | --- |
| Snes9x | **Snes9x Non-Commercial / Custom** | `core/third_party/snes9x` | https://github.com/snes9xgit/snes9x |

---

## 3. Additional Components & Assets

- Hardware bezel packs and RetroArch shader presets are documented in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
- Complete source code for all copyleft and third-party cores is shipped intact under `core/third_party/`.
- STORM SNES is 100% free software with zero advertisements, zero subscriptions, and zero telemetry.
