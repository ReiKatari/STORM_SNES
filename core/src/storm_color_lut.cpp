#include "storm_internal.hpp"
#include <algorithm>
#include <cmath>
#include <cstring>

namespace storm {

namespace {

inline uint8_t clamp_u8(float v) {
    if (v <= 0.0f) return 0;
    if (v >= 255.0f) return 255;
    return static_cast<uint8_t>(v + 0.5f);
}

struct ColorLutTables {
    float pow_22[256];
    float pow_24[256];
    float inv_22[4097];

    ColorLutTables() {
        for (int i = 0; i < 256; ++i) {
            const double x = static_cast<double>(i) / 255.0;
            pow_22[i] = static_cast<float>(std::pow(x, 2.2));
            pow_24[i] = static_cast<float>(std::pow(x, 2.4));
        }
        for (int i = 0; i <= 4096; ++i) {
            const double x = std::clamp(static_cast<double>(i) / 4095.0, 0.0, 1.0);
            inv_22[i] = static_cast<float>(std::pow(x, 1.0 / 2.2) * 255.0);
        }
    }
};

const ColorLutTables& get_color_luts() {
    static const ColorLutTables kLuts;
    return kLuts;
}

inline float lookup_inv_lut(const float* inv_lut, float x) {
    const float clamped = std::clamp(x, 0.0f, 1.0f) * 4095.0f;
    const int idx = static_cast<int>(clamped);
    const float frac = clamped - static_cast<float>(idx);
    return inv_lut[idx] + (inv_lut[idx + 1] - inv_lut[idx]) * frac;
}

inline uint32_t pack_px(uint8_t r, uint8_t g, uint8_t b, int pixel_format) {
    if (pixel_format == STORM_PIXEL_FORMAT_BGRA8888) {
        return (0xFFu << 24) | (static_cast<uint32_t>(r) << 16) |
               (static_cast<uint32_t>(g) << 8) | static_cast<uint32_t>(b);
    }
    return (0xFFu << 24) | (static_cast<uint32_t>(b) << 16) |
           (static_cast<uint32_t>(g) << 8) | static_cast<uint32_t>(r);
}

inline void unpack_rgba(uint32_t px, uint8_t& r, uint8_t& g, uint8_t& b) {
    r = static_cast<uint8_t>(px & 0xFFu);
    g = static_cast<uint8_t>((px >> 8) & 0xFFu);
    b = static_cast<uint8_t>((px >> 16) & 0xFFu);
}

inline size_t rgb555_key(uint32_t px) {
    return static_cast<size_t>(((px & 0xF8u) >> 3) | (((px >> 8) & 0xF8u) << 2) | (((px >> 16) & 0xF8u) << 7));
}

void apply_snes_color_correction(uint8_t& r, uint8_t& g, uint8_t& b, int mode) {
    if (mode == STORM_COLOR_CORRECTION_DISABLED) {
        return;
    }

    const ColorCorrectionProfile& prof = get_color_correction_profile(mode);
    const float inv255 = 1.0f / 255.0f;
    const float lr = std::pow(static_cast<float>(r) * inv255, prof.gamma);
    const float lg = std::pow(static_cast<float>(g) * inv255, prof.gamma);
    const float lb = std::pow(static_cast<float>(b) * inv255, prof.gamma);

    const float mr = prof.matrix[0] * lr + prof.matrix[1] * lg + prof.matrix[2] * lb;
    const float mg = prof.matrix[3] * lr + prof.matrix[4] * lg + prof.matrix[5] * lb;
    const float mb = prof.matrix[6] * lr + prof.matrix[7] * lg + prof.matrix[8] * lb;

    auto clamp01 = [](float x) -> float {
        return (x < 0.0f) ? 0.0f : ((x > 1.0f) ? 1.0f : x);
    };
    const float inv_srgb = 1.0f / 2.2f;
    const float sr = clamp01(std::pow(clamp01(mr), inv_srgb) * prof.contrast + prof.brightness);
    const float sg = clamp01(std::pow(clamp01(mg), inv_srgb) * prof.contrast + prof.brightness);
    const float sb = clamp01(std::pow(clamp01(mb), inv_srgb) * prof.contrast + prof.brightness);

    r = clamp_u8(sr * 255.0f);
    g = clamp_u8(sg * 255.0f);
    b = clamp_u8(sb * 255.0f);
}

} // namespace

const ColorCorrectionProfile& get_color_correction_profile(int cc_mode) {
    // 0: Disabled / Identity
    static constexpr ColorCorrectionProfile kIdentity = {
        { 1.0f, 0.0f, 0.0f,
          0.0f, 1.0f, 0.0f,
          0.0f, 0.0f, 1.0f },
        2.2f, 1.0f, 0.0f
    };
    // 1: SMPTE-C CRT -> sRGB gamut (NTSC 1987 broadcast phosphors, gamma 2.35)
    static constexpr ColorCorrectionProfile kSmpteC = {
        { 0.9395f,  0.0502f,  0.0103f,
          0.0178f,  0.9658f,  0.0164f,
         -0.0016f, -0.0044f,  1.0060f },
        2.35f, 1.0f, 0.0f
    };
    // 2: ITU-R BT.601 NTSC CRT (warm consumer CRT, gamma 2.22)
    static constexpr ColorCorrectionProfile kRec601 = {
        { 0.955f,  0.038f,  0.007f,
          0.014f,  0.972f,  0.014f,
         -0.004f,  0.002f,  1.002f },
        2.22f, 1.0f, 0.0f
    };
    // 3: EBU / PAL CRT phosphors (higher saturation / deeper contrast, gamma 2.40)
    static constexpr ColorCorrectionProfile kEbu = {
        { 1.0440f, -0.0440f,  0.0000f,
          0.0000f,  1.0000f,  0.0000f,
          0.0000f,  0.0118f,  0.9882f },
        2.40f, 1.02f, -0.01f
    };
    // 4: Reduced Contrast (soft highlight/shadow compression for bright OLEDs)
    static constexpr ColorCorrectionProfile kReducedContrast = {
        { 0.94f, 0.04f, 0.02f,
          0.02f, 0.95f, 0.03f,
          0.01f, 0.03f, 0.96f },
        2.15f, 0.86f, 0.055f
    };
    // 5: NTSC-J (Japan 9300K CRT whitepoint + consumer phosphor compensation)
    static constexpr ColorCorrectionProfile kNtscJ = {
        { 0.915f,  0.045f,  0.012f,
          0.018f,  0.955f,  0.028f,
         -0.008f,  0.012f,  1.065f },
        2.30f, 1.0f, 0.0f
    };
    // 6: Modern Accurate (Trinitron P22 phosphor gamut + CRT gamma 2.45)
    static constexpr ColorCorrectionProfile kModernAccurate = {
        { 0.926f,  0.058f,  0.016f,
          0.012f,  0.968f,  0.020f,
          0.002f,  0.008f,  0.990f },
        2.45f, 1.0f, 0.0f
    };

    switch (cc_mode) {
        case STORM_COLOR_CORRECTION_CRT_GAMMA:       return kSmpteC;
        case STORM_COLOR_CORRECTION_MODERN_BALANCED: return kRec601;
        case STORM_COLOR_CORRECTION_MODERN_BOOST:    return kEbu;
        case STORM_COLOR_CORRECTION_REDUCE_CONTRAST: return kReducedContrast;
        case STORM_COLOR_CORRECTION_LOW_CONTRAST:    return kNtscJ;
        case STORM_COLOR_CORRECTION_MODERN_ACCURATE: return kModernAccurate;
        case STORM_COLOR_CORRECTION_DISABLED:
        default:                                     return kIdentity;
    }
}

namespace {

[[maybe_unused]] inline float unused_inv_lut_guard() {
    const ColorLutTables& l = get_color_luts();
    return lookup_inv_lut(l.inv_22, 0.0f);
}

} // namespace

void VideoPostProcessor::reset() {
    prev_frame.clear();
    prev_w = 0;
    prev_h = 0;
}

void VideoPostProcessor::ensure_lut(int cc_mode, int pixel_format) {
    if (!rgb555_lut.empty() &&
        lut_cc_mode == cc_mode &&
        lut_pixel_format == pixel_format) {
        return;
    }
    lut_cc_mode = cc_mode;
    lut_pixel_format = pixel_format;
    rgb555_lut.resize(32768);
    for (int b5 = 0; b5 < 32; ++b5) {
        const uint8_t b8 = static_cast<uint8_t>((b5 << 3) | (b5 >> 2));
        for (int g5 = 0; g5 < 32; ++g5) {
            const uint8_t g8 = static_cast<uint8_t>((g5 << 3) | (g5 >> 2));
            for (int r5 = 0; r5 < 32; ++r5) {
                uint8_t r = static_cast<uint8_t>((r5 << 3) | (r5 >> 2));
                uint8_t g = g8;
                uint8_t b = b8;
                apply_snes_color_correction(r, g, b, cc_mode);
                const size_t key = static_cast<size_t>(r5 | (g5 << 5) | (b5 << 10));
                rgb555_lut[key] = pack_px(r, g, b, pixel_format);
            }
        }
    }
}

void VideoPostProcessor::process_frame(const uint32_t* src_rgba, int w, int h,
                                       int color_correction_mode,
                                       int video_filter,
                                       uint32_t* dst, int dst_stride_px, int pixel_format,
                                       bool use_simd) {
    if (!src_rgba || !dst || w <= 0 || h <= 0) return;
    if (dst_stride_px < w) dst_stride_px = w;

    const bool sw_scan = (video_filter == STORM_VIDEO_FILTER_CRT_SCANLINES);
    const bool sw_bilin = (video_filter == STORM_VIDEO_FILTER_BILINEAR);

    if (color_correction_mode == STORM_COLOR_CORRECTION_DISABLED && !sw_scan && !sw_bilin) {
        if (pixel_format == STORM_PIXEL_FORMAT_RGBA8888) {
            if (dst_stride_px == w) {
                std::memcpy(dst, src_rgba, static_cast<size_t>(w) * static_cast<size_t>(h) * sizeof(uint32_t));
            } else {
                for (int y = 0; y < h; ++y) {
                    std::memcpy(dst + static_cast<size_t>(y) * dst_stride_px,
                                src_rgba + static_cast<size_t>(y) * w,
                                static_cast<size_t>(w) * sizeof(uint32_t));
                }
            }
        } else {
            if (dst_stride_px == w) {
                StormCompiler::swizzle_rgba_to_bgra(src_rgba, dst, w * h, use_simd);
            } else {
                for (int y = 0; y < h; ++y) {
                    StormCompiler::swizzle_rgba_to_bgra(src_rgba + static_cast<size_t>(y) * w,
                                                        dst + static_cast<size_t>(y) * dst_stride_px,
                                                        w, use_simd);
                }
            }
        }
        return;
    }

    if (!sw_scan && !sw_bilin) {
        ensure_lut(color_correction_mode, pixel_format);
        const uint32_t* lut = rgb555_lut.data();
        if (dst_stride_px == w) {
            StormCompiler::apply_rgb555_lut_row(src_rgba, dst, w * h, lut, use_simd);
        } else {
            for (int y = 0; y < h; ++y) {
                StormCompiler::apply_rgb555_lut_row(src_rgba + static_cast<size_t>(y) * w,
                                                    dst + static_cast<size_t>(y) * dst_stride_px,
                                                    w, lut, use_simd);
            }
        }
        return;
    }

    const bool use_lut = (color_correction_mode != STORM_COLOR_CORRECTION_DISABLED);
    if (use_lut) {
        ensure_lut(color_correction_mode, STORM_PIXEL_FORMAT_RGBA8888);
    }
    const uint32_t* lut = use_lut ? rgb555_lut.data() : nullptr;

    for (int y = 0; y < h; ++y) {
        const uint32_t* srow = src_rgba + static_cast<size_t>(y) * w;
        uint32_t* drow = dst + static_cast<size_t>(y) * dst_stride_px;

        for (int x = 0; x < w; ++x) {
            uint32_t c = lut ? lut[rgb555_key(srow[x])] : srow[x];
            uint8_t r, g, b;
            unpack_rgba(c, r, g, b);
            if (sw_scan && (y & 1)) {
                r = static_cast<uint8_t>((r * 216) >> 8);
                g = static_cast<uint8_t>((g * 216) >> 8);
                b = static_cast<uint8_t>((b * 216) >> 8);
            } else if (sw_bilin && x + 1 < w) {
                uint32_t nc = lut ? lut[rgb555_key(srow[x + 1])] : srow[x + 1];
                uint8_t nr, ng, nb;
                unpack_rgba(nc, nr, ng, nb);
                r = static_cast<uint8_t>((r * 3 + nr) >> 2);
                g = static_cast<uint8_t>((g * 3 + ng) >> 2);
                b = static_cast<uint8_t>((b * 3 + nb) >> 2);
            }
            drow[x] = pack_px(r, g, b, pixel_format);
        }
    }
}

} // namespace storm
