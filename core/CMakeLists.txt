cmake_minimum_required(VERSION 3.22)
project(storm_snes_core LANGUAGES C CXX)


# STORM Fast-Build: auto-enable sccache / ccache compiler launcher when available
if((ANDROID OR NOT MSVC) AND NOT CMAKE_C_COMPILER_LAUNCHER AND NOT CMAKE_CXX_COMPILER_LAUNCHER)
    find_program(STORM_SCCACHE_BIN NAMES sccache sccache.exe ccache ccache.exe
        PATHS
            "$ENV{LOCALAPPDATA}/Microsoft/WinGet/Packages/Mozilla.sccache_Microsoft.Winget.Source_8wekyb3d8bbwe/sccache-v0.21.0-x86_64-pc-windows-msvc"
            "$ENV{LOCALAPPDATA}/Microsoft/WinGet/Links"
        NO_CMAKE_FIND_ROOT_PATH
    )
    if(STORM_SCCACHE_BIN)
        message(STATUS "STORM Fast-Build: using compiler cache ${STORM_SCCACHE_BIN}")
        set(CMAKE_C_COMPILER_LAUNCHER "${STORM_SCCACHE_BIN}")
        set(CMAKE_CXX_COMPILER_LAUNCHER "${STORM_SCCACHE_BIN}")
    endif()
endif()

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

option(STORM_SNES_BUILD_TESTS "Build desktop native smoke test" ON)

if(MSVC)
    add_compile_options(/MP2 /Gy /wd4244 /wd4267 /wd4146 /wd4996)
    add_link_options($<$<NOT:$<CONFIG:Debug>>:/OPT:REF> $<$<NOT:$<CONFIG:Debug>>:/OPT:ICF>)
    add_compile_definitions(_CRT_SECURE_NO_WARNINGS NOMINMAX WIN32_LEAN_AND_MEAN)
endif()

# ------------------------------------------------------------------------------
# 1. Unified SNES hardware core static library (SuperFX, SA-1, CX4, S-DD1, SPC7110, DSP1-4, OBC1, BS-X, Sufami, MSU-1)
# ------------------------------------------------------------------------------
set(SNES9X_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/snes9x")
set(SNES9X_C_SRC
    "${SNES9X_DIR}/filter/snes_ntsc.c"
)
set(SNES9X_CXX_SRC
    "${SNES9X_DIR}/apu/apu.cpp"
    "${SNES9X_DIR}/apu/bapu/dsp/sdsp.cpp"
    "${SNES9X_DIR}/apu/bapu/smp/smp.cpp"
    "${SNES9X_DIR}/apu/bapu/smp/smp_state.cpp"
    "${SNES9X_DIR}/bsx.cpp"
    "${SNES9X_DIR}/c4.cpp"
    "${SNES9X_DIR}/c4emu.cpp"
    "${SNES9X_DIR}/cheats.cpp"
    "${SNES9X_DIR}/cheats2.cpp"
    "${SNES9X_DIR}/clip.cpp"
    "${SNES9X_DIR}/conffile.cpp"
    "${SNES9X_DIR}/controls.cpp"
    "${SNES9X_DIR}/cpu.cpp"
    "${SNES9X_DIR}/cpuexec.cpp"
    "${SNES9X_DIR}/cpuops.cpp"
    "${SNES9X_DIR}/crosshairs.cpp"
    "${SNES9X_DIR}/dma.cpp"
    "${SNES9X_DIR}/dsp.cpp"
    "${SNES9X_DIR}/dsp1.cpp"
    "${SNES9X_DIR}/dsp2.cpp"
    "${SNES9X_DIR}/dsp3.cpp"
    "${SNES9X_DIR}/dsp4.cpp"
    "${SNES9X_DIR}/fxinst.cpp"
    "${SNES9X_DIR}/fxemu.cpp"
    "${SNES9X_DIR}/gfx.cpp"
    "${SNES9X_DIR}/globals.cpp"
    "${SNES9X_DIR}/memmap.cpp"
    "${SNES9X_DIR}/obc1.cpp"
    "${SNES9X_DIR}/msu1.cpp"
    "${SNES9X_DIR}/ppu.cpp"
    "${SNES9X_DIR}/stream.cpp"
    "${SNES9X_DIR}/sa1.cpp"
    "${SNES9X_DIR}/sa1cpu.cpp"
    "${SNES9X_DIR}/screenshot.cpp"
    "${SNES9X_DIR}/sdd1.cpp"
    "${SNES9X_DIR}/sdd1emu.cpp"
    "${SNES9X_DIR}/seta.cpp"
    "${SNES9X_DIR}/seta010.cpp"
    "${SNES9X_DIR}/seta011.cpp"
    "${SNES9X_DIR}/seta018.cpp"
    "${SNES9X_DIR}/snapshot.cpp"
    "${SNES9X_DIR}/snes9x.cpp"
    "${SNES9X_DIR}/spc7110.cpp"
    "${SNES9X_DIR}/srtc.cpp"
    "${SNES9X_DIR}/tile.cpp"
    "${SNES9X_DIR}/tileimpl-n1x1.cpp"
    "${SNES9X_DIR}/tileimpl-n2x1.cpp"
    "${SNES9X_DIR}/tileimpl-h2x1.cpp"
    "${SNES9X_DIR}/sha256.cpp"
    "${SNES9X_DIR}/bml.cpp"
    "${SNES9X_DIR}/movie.cpp"
    "${SNES9X_DIR}/fscompat.cpp"
)

add_library(snes9x_core STATIC ${SNES9X_C_SRC} ${SNES9X_CXX_SRC})
target_include_directories(snes9x_core
    PUBLIC
        "${SNES9X_DIR}"
        "${SNES9X_DIR}/apu"
        "${SNES9X_DIR}/apu/bapu"
)
target_compile_definitions(snes9x_core PUBLIC
    RIGHTSHIFT_IS_SAR
    ALLOW_CPU_OVERCLOCK
    HAVE_STDINT_H
    PIXEL_FORMAT=RGB565
)
if(WIN32)
    target_compile_definitions(snes9x_core PUBLIC __WIN32__)
endif()
if(MSVC)
    target_compile_options(snes9x_core PRIVATE
        $<$<COMPILE_LANGUAGE:CXX>:/std:c++17>
        /wd4200 /wd4018 /wd4244 /wd4267 /wd4146 /wd4996 /wd4090 /wd4311 /wd4805 /wd4065 /wd4305 /wd4309 /wd4101
        $<$<NOT:$<CONFIG:Debug>>:/O2> $<$<NOT:$<CONFIG:Debug>>:/Oi> $<$<NOT:$<CONFIG:Debug>>:/Ot>
    )
else()
    target_compile_definitions(snes9x_core PUBLIC HAVE_STRINGS_H=1)
    target_compile_options(snes9x_core PRIVATE
        -Wno-unused-parameter -Wno-sign-compare -Wno-missing-field-initializers
        $<$<NOT:$<CONFIG:Debug>>:-O3> $<$<NOT:$<CONFIG:Debug>>:-fno-math-errno> $<$<NOT:$<CONFIG:Debug>>:-fno-trapping-math> $<$<NOT:$<CONFIG:Debug>>:-fomit-frame-pointer>
    )
endif()

# ------------------------------------------------------------------------------
# 2. rcheevos static library (RetroAchievements hashing + runtime)
# ------------------------------------------------------------------------------
file(GLOB_RECURSE RCHEEVOS_SRC
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/rcheevos/src/api/*.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/rcheevos/src/hash/*.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/rcheevos/src/runtime/*.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/rcheevos/src/util/*.c"
)
add_library(rcheevos STATIC ${RCHEEVOS_SRC})
target_include_directories(rcheevos
    PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/third_party/rcheevos/include"
    PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/third_party/rcheevos/src"
)
target_compile_definitions(rcheevos PRIVATE RC_HASH_NO_DISC RC_HASH_NO_ENCRYPTED)
if(MSVC)
    target_compile_options(rcheevos PRIVATE /wd4244 /wd4267 /wd4996 $<$<NOT:$<CONFIG:Debug>>:/O2> $<$<NOT:$<CONFIG:Debug>>:/Oi> $<$<NOT:$<CONFIG:Debug>>:/Ot>)
else()
    target_compile_options(rcheevos PRIVATE $<$<NOT:$<CONFIG:Debug>>:-O3> $<$<NOT:$<CONFIG:Debug>>:-fno-math-errno> $<$<NOT:$<CONFIG:Debug>>:-fno-trapping-math> $<$<NOT:$<CONFIG:Debug>>:-fomit-frame-pointer>)
endif()

# ------------------------------------------------------------------------------
# 3. Oboe & libadrenotools (Android only)
# ------------------------------------------------------------------------------
if(ANDROID)
    option(STORM_ENABLE_ADRENOTOOLS "Enable libadrenotools custom Vulkan driver loader on arm64-v8a" ON)
    add_subdirectory(third_party/oboe EXCLUDE_FROM_ALL)
    if(CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a" AND STORM_ENABLE_ADRENOTOOLS)
        add_subdirectory(third_party/libadrenotools EXCLUDE_FROM_ALL)
    endif()
endif()

# ------------------------------------------------------------------------------
# 4. Unified storm_snes_core shared library
# ------------------------------------------------------------------------------
set(STORM_CORE_SRC
    src/storm_snes_core.cpp
    src/storm_snes_archive.cpp
    src/storm_snes_input.cpp
    src/storm_snes_video_audio.cpp
    src/storm_compiler.cpp
    src/storm_color_lut.cpp
    src/storm_audio_dsp.cpp
    src/storm_rewind.cpp
    src/storm_patcher.cpp
    src/storm_cheats.cpp
    src/storm_upscaler.cpp
    src/storm_mem_search.cpp
    src/storm_ra_runtime.cpp
    src/storm_netplay_transport.cpp
)

if(ANDROID)
    list(APPEND STORM_CORE_SRC
        jni/storm_snes_jni.cpp
        jni/storm_snes_jni_video.cpp
        jni/storm_oboe_audio.cpp
        jni/storm_librashader.cpp
        jni/storm_slang_previewer.cpp
        jni/storm_gles3_renderer.cpp
        jni/storm_vulkan_renderer.cpp
        jni/storm_vk_swapchain.cpp
        jni/storm_vk_pipelines.cpp
        jni/storm_vk_postprocess.cpp
        jni/storm_adpf.cpp
        jni/storm_cpu_policy.cpp
    )
endif()

add_library(storm_snes_core SHARED ${STORM_CORE_SRC})
target_include_directories(storm_snes_core
    PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/include"
    PRIVATE
        "${CMAKE_CURRENT_SOURCE_DIR}/src"
        "${CMAKE_CURRENT_SOURCE_DIR}/jni"
        "${CMAKE_CURRENT_SOURCE_DIR}/third_party/snes9x"
        "${CMAKE_CURRENT_SOURCE_DIR}/third_party/snes9x/apu"
        "${CMAKE_CURRENT_SOURCE_DIR}/third_party/snes9x/apu/bapu"
        "${CMAKE_CURRENT_SOURCE_DIR}/third_party/rcheevos/include"
        "${CMAKE_CURRENT_SOURCE_DIR}/third_party/librashader"
)
target_compile_definitions(storm_snes_core PRIVATE STORM_SNES_EXPORTS)
if(MSVC)
    target_compile_options(storm_snes_core PRIVATE /std:c++17 $<$<NOT:$<CONFIG:Debug>>:/O2> $<$<NOT:$<CONFIG:Debug>>:/Oi> $<$<NOT:$<CONFIG:Debug>>:/Ot> $<$<NOT:$<CONFIG:Debug>>:/Oy>)
else()
    target_compile_options(storm_snes_core PRIVATE $<$<NOT:$<CONFIG:Debug>>:-O3> $<$<NOT:$<CONFIG:Debug>>:-fno-math-errno> $<$<NOT:$<CONFIG:Debug>>:-fno-trapping-math> $<$<NOT:$<CONFIG:Debug>>:-fomit-frame-pointer> $<$<NOT:$<CONFIG:Debug>>:-funroll-loops> $<$<NOT:$<CONFIG:Debug>>:-fno-semantic-interposition>)
    if(CMAKE_CXX_COMPILER_ID MATCHES "Clang")
        target_compile_options(storm_snes_core PRIVATE $<$<NOT:$<CONFIG:Debug>>:-fvectorize> $<$<NOT:$<CONFIG:Debug>>:-fslp-vectorize>)
    endif()
endif()
target_link_libraries(storm_snes_core PRIVATE snes9x_core rcheevos)

if(ANDROID)
    if(CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a")
        foreach(_t snes9x_core rcheevos storm_snes_core)
            target_compile_options(${_t} PRIVATE $<$<NOT:$<CONFIG:Debug>>:-march=armv8-a> $<$<NOT:$<CONFIG:Debug>>:-mtune=cortex-a55>)
        endforeach()
    elseif(CMAKE_ANDROID_ARCH_ABI STREQUAL "armeabi-v7a")
        foreach(_t snes9x_core rcheevos storm_snes_core)
            target_compile_definitions(${_t} PRIVATE _FILE_OFFSET_BITS=64)
        endforeach()
    endif()
    target_compile_definitions(storm_snes_core PRIVATE STORM_HAS_ZLIB=1)
    target_link_libraries(storm_snes_core PRIVATE oboe GLESv3 EGL android log z dl)
    target_link_options(storm_snes_core PRIVATE "-Wl,-z,max-page-size=16384" $<$<NOT:$<CONFIG:Debug>>:-Wl,-Bsymbolic-functions>)
    if(CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a" AND STORM_ENABLE_ADRENOTOOLS)
        target_link_libraries(storm_snes_core PRIVATE adrenotools)
        target_compile_definitions(storm_snes_core PRIVATE STORM_HAS_ADRENOTOOLS=1 STORM_ENABLE_ADRENOTOOLS=1)
    endif()
elseif(WIN32)
    find_package(ZLIB QUIET)
    if(ZLIB_FOUND)
        target_compile_definitions(storm_snes_core PRIVATE STORM_HAS_ZLIB=1)
        target_link_libraries(storm_snes_core PRIVATE ZLIB::ZLIB)
    endif()
    target_link_libraries(storm_snes_core PRIVATE ws2_32 shlwapi)
    set_target_properties(storm_snes_core PROPERTIES PREFIX "" OUTPUT_NAME "storm_snes_core")
else()
    find_package(ZLIB QUIET)
    if(ZLIB_FOUND)
        target_compile_definitions(storm_snes_core PRIVATE STORM_HAS_ZLIB=1)
        target_link_libraries(storm_snes_core PRIVATE ZLIB::ZLIB)
    endif()
endif()

# ------------------------------------------------------------------------------
# 5. Native smoke test executable (Desktop)
# ------------------------------------------------------------------------------

if(MSVC AND CMAKE_SIZEOF_VOID_P EQUAL 8 AND NOT CMAKE_SYSTEM_PROCESSOR MATCHES "ARM64|aarch64")
    set_source_files_properties("src/storm_compiler.cpp" "src/storm_upscaler.cpp" PROPERTIES COMPILE_OPTIONS "/arch:AVX2")
endif()

if(NOT ANDROID AND STORM_SNES_BUILD_TESTS)
    add_executable(core_smoke_test tests/core_smoke_test.cpp)
    target_include_directories(core_smoke_test PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/include" "${CMAKE_CURRENT_SOURCE_DIR}/src")
    target_link_libraries(core_smoke_test PRIVATE storm_snes_core)
endif()
