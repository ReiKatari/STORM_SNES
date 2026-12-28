# Third-Party Licenses & Open-Source Attributions

Original wrapper and application code in this repository (version `1.4.25`) is distributed under the **Mozilla Public License Version 2.0 (MPL-2.0)** and links against open-source emulation, artwork, and graphics components listed below. See [LICENSE](LICENSE) and [LICENSES.md](LICENSES.md) for full MPL-2.0 terms.

---

## 1. Native Emulation Core & C/C++ Libraries (`core/third_party/`)

| Component | Version | License | Copyright Holder | Upstream Repository |
| --- | --- | --- | --- | --- |
| **Snes9x** | 1.63+ | **Snes9x Non-Commercial / Custom** (source included) | Snes9x Team, Gary Henderson, Jerremy Koot, BearOso & contributors | https://github.com/snes9xgit/snes9x |
| **zlib** | 1.3.1 | **zlib License** | Jean-loup Gailly & Mark Adler | https://github.com/madler/zlib |
| **rcheevos** | 12.5.0 | **MIT** | RetroAchievements.org (Jamiras & contributors) | https://github.com/RetroAchievements/rcheevos |
| **librashader** | 0.8+ | **MPL-2.0 / MIT** | Ronny Chan (SnowflakePowered) | https://github.com/SnowflakePowered/librashader |
| **Google Oboe** | 1.11.2 | **Apache-2.0** | Google LLC | https://github.com/google/oboe |
| **libadrenotools** | master | **MIT / BSD** | Mark Harmstone (bylaws) & contributors | https://github.com/bylaws/libadrenotools |
| **AMD FidelityFX FSR (EASU / RCAS)** | 1.0 | **MIT** | Advanced Micro Devices, Inc. | https://github.com/GPUOpen-Effects/FidelityFX-FSR |

### Source Availability Notice

- The upstream **Snes9x** C++ emulation core sources and license files are included directly in [`core/third_party/snes9x`](core/third_party/snes9x).
- **rcheevos** (MIT) sources are located in [`core/third_party/rcheevos`](core/third_party/rcheevos).
- **librashader** C headers are included in [`core/third_party/librashader`](core/third_party/librashader), with upstream Rust/C sources available at https://github.com/SnowflakePowered/librashader.
- **Google Oboe** sources are included in [`core/third_party/oboe`](core/third_party/oboe).

---

## 2. Studio Bezel Artwork & Reference Sources

| Component | License | Author / Maintainer | Upstream Repository |
| --- | --- | --- | --- |
| **Duimon-Mega-Bezel** (4K SNES, Super Famicom, PVM-20M4U, TM-20, CRT TV, Arcade Cabinet artwork) | **GPL-3.0** | Duimon | https://github.com/Duimon/Duimon-Mega-Bezel |
| **HSM Mega Bezel** (Reflection Shader & Bezel Framework) | **GPL-3.0** | HyperspaceMadness | https://github.com/HyperspaceMadness/Mega_Bezel |
| **Libretro Thumbnails** | Public Metadata / Boxart | Libretro | https://github.com/libretro-thumbnails |
| **ares & bsnes technical documentation** | **ISC** | Near & ares contributors | https://github.com/ares-emulator/ares |

---

## 3. Windows Desktop Dependencies (`windows/`)

| Component | Version | License | Copyright Holder | Upstream Repository |
| --- | --- | --- | --- | --- |
| **Avalonia UI** (`Avalonia`, `Avalonia.Desktop`, `Avalonia.Skia`, `Avalonia.Themes.Fluent`) | 12.2+ | **MIT** | AvaloniaUI OÜ & contributors | https://github.com/AvaloniaUI/Avalonia |
| **SkiaSharp** | 3.119+ | **MIT** | Mono / Microsoft Corporation | https://github.com/mono/SkiaSharp |
| **Windows Multimedia Audio (`winmm.dll`)** | Windows OS API | System API | Microsoft Corporation | Built-in OS P/Invoke (`WinMmAudioOutput.cs`) |

---

## 4. Android Application Dependencies (`app/build.gradle.kts` & `gradle/libs.versions.toml`)

| Component | Version | License | Copyright Holder | Upstream Repository |
| --- | --- | --- | --- | --- |
| **Jetpack Compose BOM** (`compose-foundation`, `compose-material`, `compose-material-icons`, `compose-ui`, `compose-ui-tooling`) | 2026.05.00 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Activity & Activity Compose** | 1.13.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX AppCompat** | 1.7.1 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Core KTX** | 1.18.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX DocumentFile** | 1.1.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Lifecycle ViewModel & Compose** | 2.10.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Preference KTX** | 1.2.1 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Core SplashScreen** | 1.2.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **Material Components for Android** | 1.13.0 | **Apache-2.0** | Google LLC | https://github.com/material-components/material-components-android |
| **Kotlin Coroutines Core** | 1.10.2 | **Apache-2.0** | JetBrains s.r.o. | https://github.com/Kotlin/kotlinx.coroutines |
| **Kotlinx Serialization JSON** | 1.11.0 | **Apache-2.0** | JetBrains s.r.o. | https://github.com/Kotlin/kotlinx.serialization |
| **Coil Compose** | 2.7.0 | **Apache-2.0** | Coil Contributors | https://github.com/coil-kt/coil |
| **OkHttp** | 5.3.2 | **Apache-2.0** | Square, Inc. | https://github.com/square/okhttp |
| **Apache Commons Compress** | 1.27.1 | **Apache-2.0** | The Apache Software Foundation | https://github.com/apache/commons-compress |
| **XZ for Java** | 1.11 | **0BSD (Public Domain)** | Lasse Collin | https://tukaani.org/xz/java.html |
| **Markwon** | 4.6.2 | **Apache-2.0** | Dimitry Ivanov | https://github.com/noties/Markwon |
