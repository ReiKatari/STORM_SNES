#include "storm_internal.hpp"
#include "StormAudioStereoPanorama.hpp"
#include <algorithm>
#include <cmath>
#include <cstring>

namespace storm {

namespace {

inline float hermite4(float y0, float y1, float y2, float y3, float mu) {
    const float mu2 = mu * mu;
    const float a0 = -0.5f * y0 + 1.5f * y1 - 1.5f * y2 + 0.5f * y3;
    const float a1 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3;
    const float a2 = -0.5f * y0 + 0.5f * y2;
    const float a3 = y1;
    return ((a0 * mu + a1) * mu2 + a2 * mu + a3);
}

inline float gaussian4(float y0, float y1, float y2, float y3, float mu) {
    // 4-point B-spline / Gaussian kernel (matching SNES S-DSP smooth ultrasonic rolloff, exact unity DC)
    const float omt = 1.0f - mu;
    const float mu2 = mu * mu;
    const float mu3 = mu2 * mu;
    const float w0 = (omt * omt * omt) * (1.0f / 6.0f);
    const float w1 = (3.0f * mu3 - 6.0f * mu2 + 4.0f) * (1.0f / 6.0f);
    const float w2 = (-3.0f * mu3 + 3.0f * mu2 + 3.0f * mu + 1.0f) * (1.0f / 6.0f);
    const float w3 = mu3 * (1.0f / 6.0f);
    return y0 * w0 + y1 * w1 + y2 * w2 + y3 * w3;
}

inline float cubic_mitchell4(float y0, float y1, float y2, float y3, float mu) {
    // 4-point Mitchell-Netravali cubic (B=1/3, C=1/3) distinct from Catmull-Rom Hermite
    auto m_weight = [](float x) -> float {
        constexpr float B = 1.0f / 3.0f;
        constexpr float C = 1.0f / 3.0f;
        x = std::fabs(x);
        const float x2 = x * x;
        const float x3 = x2 * x;
        if (x < 1.0f) {
            return ((12.0f - 9.0f * B - 6.0f * C) * x3 + (-18.0f + 12.0f * B + 6.0f * C) * x2 + (6.0f - 2.0f * B)) * (1.0f / 6.0f);
        }
        if (x < 2.0f) {
            return ((-B - 6.0f * C) * x3 + (6.0f * B + 30.0f * C) * x2 + (-12.0f * B - 48.0f * C) * x + (8.0f * B + 24.0f * C)) * (1.0f / 6.0f);
        }
        return 0.0f;
    };
    const float w0 = m_weight(1.0f + mu);
    const float w1 = m_weight(mu);
    const float w2 = m_weight(1.0f - mu);
    const float w3 = m_weight(2.0f - mu);
    return y0 * w0 + y1 * w1 + y2 * w2 + y3 * w3;
}

inline float sinc8(const float h[8], float mu) {
    // 8-tap Blackman-windowed Sinc filter (cutoff 0.90 Nyquist, normalized weights for exact DC unity)
    constexpr float kPi = 3.14159265358979323846f;
    constexpr float kCutoff = 0.90f;
    constexpr float kRadius = 4.0f;
    float sum = 0.0f;
    float wsum = 0.0f;
    for (int k = 0; k < 8; ++k) {
        const float x = static_cast<float>(k - 3) - mu;
        float s;
        if (std::fabs(x) < 1e-5f) {
            s = kCutoff;
        } else {
            const float px = kPi * x;
            s = std::sin(kCutoff * px) / px;
        }
        const float n = (x + kRadius) / (2.0f * kRadius);
        const float w = 0.42f - 0.50f * std::cos(2.0f * kPi * n) + 0.08f * std::cos(4.0f * kPi * n);
        const float kw = s * w;
        sum += h[k] * kw;
        wsum += kw;
    }
    return (std::fabs(wsum) > 1e-5f) ? (sum / wsum) : h[3];
}

inline int16_t clamp_s16_fast(float v) {
    if (!(v >= -32768.0f)) return (v == v) ? -32768 : 0;
    if (v >= 32767.0f) return 32767;
    return static_cast<int16_t>(v + (v >= 0.0f ? 0.5f : -0.5f));
}

template <int HighpassMode, int InterpMode>
void process_source_specialized(AudioDsp& dsp,
                                const int16_t* src_interleaved,
                                int src_frames,
                                float step,
                                float master,
                                bool to_scratch) {
    constexpr float hp_alpha = (HighpassMode == STORM_AUDIO_HIGHPASS_ACCURATE) ? 0.9958f : 0.9992f;
    constexpr float one_minus_hp = 1.0f - hp_alpha;

    uint32_t w = dsp.write_pos_.load(std::memory_order_relaxed);
    uint32_t r = dsp.read_pos_.load(std::memory_order_acquire);
    if (dsp.flush_pending_.load(std::memory_order_acquire)) {
        const uint32_t target = dsp.flush_target_.load(std::memory_order_acquire);
        if (static_cast<int32_t>(target - r) > 0) {
            r = target;
        }
    }
    const uint32_t cap_limit = static_cast<uint32_t>(AudioDsp::kRingFrames - 512);
    int16_t* ring = dsp.out_ring.data();

    if (to_scratch) {
        dsp.resamp_scratch_.clear();
        const size_t est_out = static_cast<size_t>(static_cast<float>(src_frames) / std::max(step, 0.1f)) + 8u;
        dsp.resamp_scratch_.reserve(est_out * 2u);
    } else if constexpr (HighpassMode == STORM_AUDIO_HIGHPASS_OFF && InterpMode == STORM_AUDIO_INTERP_NEAREST) {
        if (std::fabs(step - 1.0f) < 1e-5f && std::fabs(master - 1.0f) < 1e-5f) {
            const uint32_t used = static_cast<uint32_t>(w - r);
            if (used < cap_limit) {
                const uint32_t can_write = std::min(static_cast<uint32_t>(src_frames), cap_limit - used);
                const size_t start_idx = static_cast<size_t>(w & AudioDsp::kRingMask);
                const size_t first = std::min<size_t>(can_write, AudioDsp::kRingFrames - start_idx);
                std::memcpy(ring + start_idx * 2u, src_interleaved, first * 2u * sizeof(int16_t));
                const size_t second = can_write - first;
                if (second > 0) {
                    std::memcpy(ring, src_interleaved + first * 2u, second * 2u * sizeof(int16_t));
                }
                w += can_write;
            }
            if (src_frames > 0) {
                dsp.hist_l[7] = static_cast<float>(src_interleaved[(src_frames - 1) * 2 + 0]);
                dsp.hist_r[7] = static_cast<float>(src_interleaved[(src_frames - 1) * 2 + 1]);
            }
            dsp.write_pos_.store(w, std::memory_order_release);
            return;
        }
    }

    float hp_il = dsp.hp_prev_in_l, hp_ir = dsp.hp_prev_in_r;
    float hp_ol = dsp.hp_prev_out_l, hp_or = dsp.hp_prev_out_r;
    float dc_l = dsp.dc_acc_l, dc_r = dsp.dc_acc_r;
    float hl[8], hr[8];
    std::memcpy(hl, dsp.hist_l, sizeof(hl));
    std::memcpy(hr, dsp.hist_r, sizeof(hr));
    float frac = dsp.frac_pos;

    for (int i = 0; i < src_frames; ++i) {
        float sl = static_cast<float>(src_interleaved[i * 2 + 0]) * master;
        float sr = static_cast<float>(src_interleaved[i * 2 + 1]) * master;

        if constexpr (HighpassMode == STORM_AUDIO_HIGHPASS_ACCURATE) {
            const float out_l = sl - hp_il + hp_alpha * hp_ol;
            const float out_r = sr - hp_ir + hp_alpha * hp_or;
            hp_il = sl; hp_ir = sr;
            hp_ol = out_l; hp_or = out_r;
            sl = out_l; sr = out_r;
        } else if constexpr (HighpassMode == STORM_AUDIO_HIGHPASS_REMOVE_DC) {
            dc_l = dc_l * hp_alpha + sl * one_minus_hp;
            dc_r = dc_r * hp_alpha + sr * one_minus_hp;
            sl -= dc_l;
            sr -= dc_r;
        }

        for (int k = 0; k < 7; ++k) {
            hl[k] = hl[k + 1];
            hr[k] = hr[k + 1];
        }
        hl[7] = sl;
        hr[7] = sr;

        while (frac < 1.0f) {
            float out_l = hl[6];
            float out_r = hr[6];
            if constexpr (InterpMode == STORM_AUDIO_INTERP_LINEAR) {
                out_l = hl[5] + (hl[6] - hl[5]) * frac;
                out_r = hr[5] + (hr[6] - hr[5]) * frac;
            } else if constexpr (InterpMode == STORM_AUDIO_INTERP_GAUSSIAN) {
                out_l = gaussian4(hl[4], hl[5], hl[6], hl[7], frac);
                out_r = gaussian4(hr[4], hr[5], hr[6], hr[7], frac);
            } else if constexpr (InterpMode == STORM_AUDIO_INTERP_HERMITE) {
                out_l = hermite4(hl[4], hl[5], hl[6], hl[7], frac);
                out_r = hermite4(hr[4], hr[5], hr[6], hr[7], frac);
            } else if constexpr (InterpMode == STORM_AUDIO_INTERP_CUBIC) {
                out_l = cubic_mitchell4(hl[4], hl[5], hl[6], hl[7], frac);
                out_r = cubic_mitchell4(hr[4], hr[5], hr[6], hr[7], frac);
            } else if constexpr (InterpMode == STORM_AUDIO_INTERP_SINC) {
                out_l = sinc8(hl, frac);
                out_r = sinc8(hr, frac);
            }

            if (to_scratch) {
                dsp.resamp_scratch_.push_back(out_l);
                dsp.resamp_scratch_.push_back(out_r);
            } else if (static_cast<uint32_t>(w - r) < cap_limit) {
                const size_t slot = static_cast<size_t>(w & AudioDsp::kRingMask) * 2u;
                ring[slot + 0] = clamp_s16_fast(out_l);
                ring[slot + 1] = clamp_s16_fast(out_r);
                ++w;
            }
            frac += step;
        }
        frac -= 1.0f;
    }

    dsp.hp_prev_in_l = hp_il; dsp.hp_prev_in_r = hp_ir;
    dsp.hp_prev_out_l = hp_ol; dsp.hp_prev_out_r = hp_or;
    dsp.dc_acc_l = dc_l; dsp.dc_acc_r = dc_r;
    std::memcpy(dsp.hist_l, hl, sizeof(hl));
    std::memcpy(dsp.hist_r, hr, sizeof(hr));
    dsp.frac_pos = frac;
    if (!to_scratch) {
        dsp.write_pos_.store(w, std::memory_order_release);
    }
}

template <int HighpassMode>
void dispatch_interp(AudioDsp& dsp,
                     const int16_t* src,
                     int src_frames,
                     float step,
                     float master,
                     int interp_mode,
                     bool to_scratch) {
    switch (interp_mode) {
        case STORM_AUDIO_INTERP_NEAREST:
            process_source_specialized<HighpassMode, STORM_AUDIO_INTERP_NEAREST>(dsp, src, src_frames, step, master, to_scratch);
            break;
        case STORM_AUDIO_INTERP_LINEAR:
            process_source_specialized<HighpassMode, STORM_AUDIO_INTERP_LINEAR>(dsp, src, src_frames, step, master, to_scratch);
            break;
        case STORM_AUDIO_INTERP_GAUSSIAN:
            process_source_specialized<HighpassMode, STORM_AUDIO_INTERP_GAUSSIAN>(dsp, src, src_frames, step, master, to_scratch);
            break;
        case STORM_AUDIO_INTERP_CUBIC:
            process_source_specialized<HighpassMode, STORM_AUDIO_INTERP_CUBIC>(dsp, src, src_frames, step, master, to_scratch);
            break;
        case STORM_AUDIO_INTERP_SINC:
            process_source_specialized<HighpassMode, STORM_AUDIO_INTERP_SINC>(dsp, src, src_frames, step, master, to_scratch);
            break;
        case STORM_AUDIO_INTERP_HERMITE:
        default:
            process_source_specialized<HighpassMode, STORM_AUDIO_INTERP_HERMITE>(dsp, src, src_frames, step, master, to_scratch);
            break;
    }
}

} // namespace

AudioDsp::AudioDsp() : out_ring(kRingFrames * 2u, 0) {
    init_wsola_tables();
}

void AudioDsp::init_wsola_tables() {
    wsola_prev_tail_.assign(kWsolaOverlap * 2u, 0.0f);
    wsola_hann_in_.resize(kWsolaOverlap);
    wsola_hann_out_.resize(kWsolaOverlap);
    constexpr float kPi = 3.14159265358979323846f;
    for (size_t i = 0; i < kWsolaOverlap; ++i) {
        const float w = 0.5f * (1.0f - std::cos(kPi * static_cast<float>(i) / static_cast<float>(kWsolaOverlap)));
        wsola_hann_in_[i] = w;
        wsola_hann_out_[i] = 1.0f - w;
    }
    wsola_in_.reserve(8192u * 2u);
    resamp_scratch_.reserve(4096u * 2u);
}

void AudioDsp::reset_wsola_state() {
    wsola_in_.clear();
    std::fill(wsola_prev_tail_.begin(), wsola_prev_tail_.end(), 0.0f);
    wsola_cursor_ = 0;
    wsola_acc_ = 0.0;
    wsola_primed_ = false;
}

void AudioDsp::reset() {
    hp_prev_in_l = hp_prev_in_r = 0.0f;
    hp_prev_out_l = hp_prev_out_r = 0.0f;
    dc_acc_l = dc_acc_r = 0.0f;
    std::memset(hist_l, 0, sizeof(hist_l));
    std::memset(hist_r, 0, sizeof(hist_r));
    frac_pos = 0.0f;
    drc_integral_ = 0.0;
    drc_smooth_adj_ = 1.0;
    fill_ema_ = 0.5;
    prev_interp_mode_ = -1;
    prev_ff_high_ = false;
    ext_fill_ratio_.store(-1.0f, std::memory_order_relaxed);
    rewind_active_.store(false, std::memory_order_release);
    fast_forward_mult_.store(1.0f, std::memory_order_release);
    user_muted_.store(false, std::memory_order_release);
    stereo_panorama_state_ = {};
    wsola_reset_pending_.store(true, std::memory_order_release);
    clear_ring();
}

void AudioDsp::clear_ring() {
    const uint32_t w = write_pos_.load(std::memory_order_relaxed);
    flush_target_.store(w, std::memory_order_release);
    flush_pending_.store(true, std::memory_order_release);
}

void AudioDsp::flush_rewind_audio() {
    wsola_reset_pending_.store(true, std::memory_order_release);
    drc_integral_ = 0.0;
    drc_smooth_adj_ = 1.0;
    fill_ema_ = 0.5;
    hp_prev_in_l = hp_prev_in_r = 0.0f;
    hp_prev_out_l = hp_prev_out_r = 0.0f;
    dc_acc_l = dc_acc_r = 0.0f;
    std::memset(hist_l, 0, sizeof(hist_l));
    std::memset(hist_r, 0, sizeof(hist_r));
    frac_pos = 0.0f;
    clear_ring();
}

void AudioDsp::set_rewind_active(bool active) {
    const bool prev = rewind_active_.exchange(active, std::memory_order_acq_rel);
    if (active && !prev) {
        wsola_reset_pending_.store(true, std::memory_order_release);
    }
}

void AudioDsp::flush_on_ff_exit() {
    wsola_reset_pending_.store(true, std::memory_order_release);
    drc_integral_ = 0.0;
    drc_smooth_adj_ = 1.0;
    clear_ring();
}

void AudioDsp::set_fast_forward_mult(float mult) {
    if (!std::isfinite(mult)) mult = 1.0f;
    if (mult <= 0.0f) mult = 16.0f;
    const float clamped = std::clamp(mult, 0.25f, 16.0f);
    const float prev = fast_forward_mult_.exchange(clamped, std::memory_order_acq_rel);
    const bool was_wsola = (prev <= 0.97f || prev >= 1.03f);
    const bool now_wsola = (clamped <= 0.97f || clamped >= 1.03f);
    if (prev >= 1.03f && clamped >= 0.97f && clamped < 1.03f) {
        flush_on_ff_exit();
    } else if (was_wsola != now_wsola) {
        wsola_reset_pending_.store(true, std::memory_order_release);
    }
}

void AudioDsp::set_muted(bool muted) {
    const bool prev = user_muted_.exchange(muted, std::memory_order_acq_rel);
    if (muted && !prev) {
        clear_ring();
    }
}

void AudioDsp::set_stereo_panorama(int level_0_to_12) {
    const int clamped = std::clamp(level_0_to_12, 0, 12);
    stereo_panorama_level_.store(clamped, std::memory_order_release);
}

void AudioDsp::trim_ring_buffer(int sample_rate, int max_latency_ms, int target_latency_ms) {
    const uint32_t w = write_pos_.load(std::memory_order_relaxed);
    uint32_t r = read_pos_.load(std::memory_order_acquire);
    if (flush_pending_.load(std::memory_order_relaxed)) {
        const uint32_t target = flush_target_.load(std::memory_order_relaxed);
        if (static_cast<int32_t>(target - r) > 0) {
            r = target;
        }
    }
    const size_t queued = static_cast<size_t>(w - r);
    if (queued > kMaxBufferedFrames) {
        storm::audio::storm_trim_ring_overrun(
            queued,
            sample_rate,
            max_latency_ms,
            target_latency_ms,
            [&](size_t drop) {
                flush_target_.store(r + static_cast<uint32_t>(drop), std::memory_order_relaxed);
                flush_pending_.store(true, std::memory_order_release);
            }
        );
    }
}

void AudioDsp::set_external_fill_ratio(float ratio) {
    ext_fill_ratio_.store(std::clamp(ratio, 0.0f, 1.0f), std::memory_order_relaxed);
}

void AudioDsp::write_ring_frames_f32(const float* src_interleaved, int frames) {
    if (!src_interleaved || frames <= 0) return;

    uint32_t w = write_pos_.load(std::memory_order_relaxed);
    uint32_t r = read_pos_.load(std::memory_order_acquire);
    if (flush_pending_.load(std::memory_order_acquire)) {
        const uint32_t target = flush_target_.load(std::memory_order_acquire);
        if (static_cast<int32_t>(target - r) > 0) {
            r = target;
        }
    }
    const uint32_t cap_limit = static_cast<uint32_t>(kRingFrames - 512);
    const uint32_t used = static_cast<uint32_t>(w - r);
    if (used >= cap_limit) return;

    const uint32_t can_write = std::min(static_cast<uint32_t>(frames), cap_limit - used);
    int16_t* ring = out_ring.data();
    for (uint32_t i = 0; i < can_write; ++i) {
        const size_t slot = static_cast<size_t>((w + i) & kRingMask) * 2u;
        ring[slot + 0] = clamp_s16_fast(src_interleaved[i * 2u + 0]);
        ring[slot + 1] = clamp_s16_fast(src_interleaved[i * 2u + 1]);
    }
    write_pos_.store(w + can_write, std::memory_order_release);
}

void AudioDsp::apply_wsola_stretch(const float* src_48k, int frames, float tempo) {
    if (!src_48k || frames <= 0) return;
    if (wsola_hann_in_.size() != kWsolaOverlap) {
        init_wsola_tables();
    }

    wsola_in_.insert(wsola_in_.end(), src_48k, src_48k + static_cast<size_t>(frames) * 2u);

    constexpr size_t kMaxWsolaInFrames = 16384u;
    size_t in_frames = wsola_in_.size() / 2u;
    if (in_frames > kMaxWsolaInFrames) {
        const size_t excess = in_frames - kMaxWsolaInFrames;
        wsola_in_.erase(wsola_in_.begin(), wsola_in_.begin() + static_cast<ptrdiff_t>(excess * 2u));
        wsola_cursor_ = (wsola_cursor_ > excess) ? (wsola_cursor_ - excess) : 0u;
        in_frames = wsola_in_.size() / 2u;
    }

    float ola_out[kWsolaHopOut * 2u];
    const float* prev_ptr = wsola_prev_tail_.data();

    while (in_frames >= wsola_cursor_ + kWsolaSeek + kWsolaWin) {
        size_t best_off = wsola_cursor_;

        if (wsola_primed_) {
            double prev_energy = 0.0;
            for (size_t i = 0; i < kWsolaOverlap; i += 4) {
                const float pl = prev_ptr[i * 2u + 0];
                const float pr = prev_ptr[i * 2u + 1];
                prev_energy += static_cast<double>(pl) * pl + static_cast<double>(pr) * pr;
            }

            if (prev_energy > 1e-2) {
                const size_t max_off = (in_frames >= kWsolaWin) ? std::min(wsola_cursor_ + kWsolaSeek, in_frames - kWsolaWin) : 0u;
                const size_t min_off = std::min((wsola_cursor_ > kWsolaSeek) ? (wsola_cursor_ - kWsolaSeek) : 0u, max_off);
                const float* in_ptr = wsola_in_.data();

                auto eval_score = [&](size_t off, size_t stride) -> double {
                    const float* cand = in_ptr + off * 2u;
                    double dot = 0.0;
                    double cand_e = 0.0;
                    for (size_t i = 0; i < kWsolaOverlap; i += stride) {
                        const float pl = prev_ptr[i * 2u + 0];
                        const float pr = prev_ptr[i * 2u + 1];
                        const float cl = cand[i * 2u + 0];
                        const float cr = cand[i * 2u + 1];
                        dot += static_cast<double>(pl) * cl + static_cast<double>(pr) * cr;
                        cand_e += static_cast<double>(cl) * cl + static_cast<double>(cr) * cr;
                    }
                    if (dot <= 0.0 || cand_e < 1e-2) return -1e30;
                    return (dot * dot) / cand_e;
                };

                size_t coarse_best = wsola_cursor_;
                double best_score = -1e31;
                for (size_t off = min_off; off <= max_off; off += 4u) {
                    const double sc = eval_score(off, 4u);
                    if (sc > best_score) {
                        best_score = sc;
                        coarse_best = off;
                    }
                }

                const size_t fine_lo = (coarse_best > min_off + 3u) ? (coarse_best - 3u) : min_off;
                const size_t fine_hi = std::min(max_off, coarse_best + 3u);
                best_off = coarse_best;
                best_score = -1e31;
                for (size_t off = fine_lo; off <= fine_hi; ++off) {
                    const double sc = eval_score(off, 2u);
                    if (sc > best_score) {
                        best_score = sc;
                        best_off = off;
                    }
                }
            }
        }

        if (best_off + kWsolaWin > in_frames) break;
        const float* win_ptr = wsola_in_.data() + best_off * 2u;
        for (size_t i = 0; i < kWsolaOverlap; ++i) {
            const float fi = wsola_hann_in_[i];
            const float fo = wsola_hann_out_[i];
            ola_out[i * 2u + 0] = prev_ptr[i * 2u + 0] * fo + win_ptr[i * 2u + 0] * fi;
            ola_out[i * 2u + 1] = prev_ptr[i * 2u + 1] * fo + win_ptr[i * 2u + 1] * fi;
        }
        write_ring_frames_f32(ola_out, static_cast<int>(kWsolaHopOut));

        std::memcpy(wsola_prev_tail_.data(),
                    win_ptr + kWsolaOverlap * 2u,
                    kWsolaOverlap * 2u * sizeof(float));
        wsola_primed_ = true;

        wsola_acc_ += static_cast<double>(kWsolaHopOut) * static_cast<double>(std::clamp(tempo, 0.25f, 8.0f));
        const size_t ha = static_cast<size_t>(wsola_acc_);
        wsola_acc_ -= static_cast<double>(ha);
        wsola_cursor_ += ha;

        if (wsola_cursor_ > kWsolaSeek + 2048u) {
            const size_t desired_drop = wsola_cursor_ - kWsolaSeek;
            const size_t drop = std::min(desired_drop, in_frames);
            if (drop > 0u) {
                wsola_in_.erase(wsola_in_.begin(), wsola_in_.begin() + static_cast<ptrdiff_t>(drop * 2u));
                wsola_cursor_ -= drop;
                in_frames = wsola_in_.size() / 2u;
            }
        }
    }
}

void AudioDsp::push_source_frames(const int16_t* src_interleaved, int src_frames,
                                  double src_rate, const StormSnesAudioConfig& cfg) {
    if (!src_interleaved || src_frames <= 0) return;

    if (wsola_reset_pending_.exchange(false, std::memory_order_acq_rel)) {
        reset_wsola_state();
    }

    const float ff = fast_forward_mult_.load(std::memory_order_acquire);
    const bool rw = rewind_active_.load(std::memory_order_acquire);
    const bool muted = user_muted_.load(std::memory_order_acquire) || (cfg.master_volume <= 0.001f);
    if (prev_ff_high_) {
        prev_ff_high_ = false;
        flush_rewind_audio();
    }
    if (rw || muted) {
        return;
    }
    if (ff > 6.05f) {
        const uint32_t w = write_pos_.load(std::memory_order_relaxed);
        const uint32_t r = read_pos_.load(std::memory_order_acquire);
        if ((w - r) >= kMaxBufferedFrames) {
            return;
        }
    }
    if (prev_interp_mode_ != cfg.interp_mode) {
        prev_interp_mode_ = cfg.interp_mode;
        frac_pos = 0.0f;
    }

    const bool use_wsola = (ff <= 0.97f || ff >= 1.03f);
    const double dst_rate = (cfg.target_sample_rate > 0) ? static_cast<double>(cfg.target_sample_rate) : 48000.0;
    target_sample_rate_.store(static_cast<int>(dst_rate), std::memory_order_relaxed);
    double drc_adj = 1.0;
    if (cfg.dynamic_rate_control && !use_wsola) {
        const float ext = ext_fill_ratio_.load(std::memory_order_relaxed);
        double fill_ratio;
        if (ext >= 0.0f) {
            fill_ratio = static_cast<double>(ext);
        } else {
            uint32_t eff_r = read_pos_.load(std::memory_order_acquire);
            if (flush_pending_.load(std::memory_order_acquire)) {
                const uint32_t target = flush_target_.load(std::memory_order_acquire);
                if (static_cast<int32_t>(target - eff_r) > 0) {
                    eff_r = target;
                }
            }
            const uint32_t buffered = write_pos_.load(std::memory_order_relaxed) - eff_r;
            const double drc_span = std::max(1024.0, static_cast<double>(dst_rate) * 0.064);
            fill_ratio = std::clamp(static_cast<double>(buffered) / drc_span, 0.0, 1.0);
        }
        // OutputPacer jitter-adaptive resampling micro-nudge (+-0.4% cap) + PI controller
        fill_ema_ = fill_ema_ * 0.90 + fill_ratio * 0.10;
        const double max_skew = std::clamp(static_cast<double>(cfg.drc_max_skew), 0.0, 0.010);
        const double err = fill_ema_ - 0.5;
        drc_integral_ = std::clamp(drc_integral_ * 0.992 + err * 0.004, -max_skew, max_skew);
        const double raw_skew = std::clamp(err * (2.0 * max_skew * 0.75) + drc_integral_, -max_skew, max_skew);
        const double target_adj = 1.0 + raw_skew;
        drc_smooth_adj_ = drc_smooth_adj_ * 0.85 + target_adj * 0.15;
        drc_adj = std::clamp(drc_smooth_adj_, 1.0 - max_skew, 1.0 + max_skew);
    } else {
        drc_integral_ *= 0.9;
        drc_smooth_adj_ = drc_smooth_adj_ * 0.9 + 0.1;
    }
    const float step = static_cast<float>((src_rate * drc_adj) / dst_rate);
    const float master = std::clamp(cfg.master_volume, 0.0f, 2.0f);

    switch (cfg.highpass_mode) {
        case STORM_AUDIO_HIGHPASS_ACCURATE:
            dispatch_interp<STORM_AUDIO_HIGHPASS_ACCURATE>(*this, src_interleaved, src_frames, step, master, cfg.interp_mode, use_wsola);
            break;
        case STORM_AUDIO_HIGHPASS_REMOVE_DC:
            dispatch_interp<STORM_AUDIO_HIGHPASS_REMOVE_DC>(*this, src_interleaved, src_frames, step, master, cfg.interp_mode, use_wsola);
            break;
        case STORM_AUDIO_HIGHPASS_OFF:
        default:
            dispatch_interp<STORM_AUDIO_HIGHPASS_OFF>(*this, src_interleaved, src_frames, step, master, cfg.interp_mode, use_wsola);
            break;
    }

    if (use_wsola && !resamp_scratch_.empty()) {
        apply_wsola_stretch(resamp_scratch_.data(), static_cast<int>(resamp_scratch_.size() / 2u), ff);
    }
    trim_ring_buffer(static_cast<int>(dst_rate));
}

int AudioDsp::read_frames(int16_t* dst_interleaved, int max_frames) {
    if (!dst_interleaved || max_frames <= 0 || out_ring.empty()) return 0;

    const uint32_t w = write_pos_.load(std::memory_order_acquire);
    uint32_t r = read_pos_.load(std::memory_order_relaxed);
    if (flush_pending_.exchange(false, std::memory_order_acq_rel)) {
        const uint32_t target = flush_target_.load(std::memory_order_acquire);
        if (static_cast<int32_t>(target - r) > 0) {
            r = target;
            read_pos_.store(r, std::memory_order_release);
        }
        // Keep previous sample for smooth ramp instead of snapping to 0 (avoids overrun pop/click).
        gain_ = std::min(gain_, 0.25f);
    }

    const bool rw = rewind_active_.load(std::memory_order_acquire);
    const bool um = user_muted_.load(std::memory_order_acquire);
    const float ff = fast_forward_mult_.load(std::memory_order_acquire);
    const bool want_mute = rw || um;
    const float target_gain = want_mute ? 0.0f : (ff > 6.05f ? 0.45f : 1.0f);
    constexpr float kFadeStep = 1.0f / static_cast<float>(kFadeFrames);

    uint32_t avail = w - r;
    if (avail > kMaxBufferedFrames) {
        const int sr = target_sample_rate_.load(std::memory_order_relaxed);
        storm::audio::storm_trim_ring_overrun(
            static_cast<size_t>(avail),
            sr,
            96,
            48,
            [&](size_t drop) {
                r += static_cast<uint32_t>(drop);
                read_pos_.store(r, std::memory_order_release);
            }
        );
        avail = w - r;
    }
    const uint32_t to_read = std::min(static_cast<uint32_t>(max_frames), avail);

    if (to_read > 0) {
        const size_t start_idx = static_cast<size_t>(r & kRingMask);
        const size_t first_chunk = std::min<size_t>(to_read, kRingFrames - start_idx);
        std::memcpy(dst_interleaved,
                    out_ring.data() + start_idx * 2u,
                    first_chunk * 2u * sizeof(int16_t));
        const size_t second_chunk = to_read - first_chunk;
        if (second_chunk > 0) {
            std::memcpy(dst_interleaved + first_chunk * 2u,
                        out_ring.data(),
                        second_chunk * 2u * sizeof(int16_t));
        }
        read_pos_.store(r + to_read, std::memory_order_release);

        if (gain_ < 0.9999f || target_gain < 0.9999f) {
            for (uint32_t i = 0; i < to_read; ++i) {
                if (gain_ < target_gain) {
                    gain_ = std::min(target_gain, gain_ + kFadeStep);
                } else if (gain_ > target_gain) {
                    gain_ = std::max(target_gain, gain_ - kFadeStep);
                }
                dst_interleaved[i * 2u + 0] = static_cast<int16_t>(static_cast<float>(dst_interleaved[i * 2u + 0]) * gain_);
                dst_interleaved[i * 2u + 1] = static_cast<int16_t>(static_cast<float>(dst_interleaved[i * 2u + 1]) * gain_);
            }
        }

        const int pano_level = stereo_panorama_level_.load(std::memory_order_acquire);
        if (pano_level > 0) {
            const int sr = target_sample_rate_.load(std::memory_order_relaxed);
            storm::audio::storm_apply_stereo_panorama_s16(
                dst_interleaved,
                static_cast<size_t>(to_read),
                pano_level,
                stereo_panorama_state_,
                static_cast<float>(sr > 8000 ? sr : 48000),
                true
            );
        } else {
            stereo_panorama_state_.initialized = false;
        }
        last_out_l_ = dst_interleaved[(to_read - 1) * 2u + 0];
        last_out_r_ = dst_interleaved[(to_read - 1) * 2u + 1];
    } else if (want_mute) {
        gain_ = 0.0f;
    }

    // Smooth click-free decay tail into caller's remaining frames on underrun (no duplicate Oboe ramp needed)
    if (to_read < static_cast<uint32_t>(max_frames)) {
        const int remain = max_frames - static_cast<int>(to_read);
        int16_t* tail = dst_interleaved + static_cast<size_t>(to_read) * 2u;
        if (last_out_l_ != 0 || last_out_r_ != 0) {
            const int ramp = std::min(remain, kFadeFrames);
            for (int i = 0; i < ramp; ++i) {
                const float decay = static_cast<float>(ramp - 1 - i) / static_cast<float>(ramp);
                tail[i * 2 + 0] = static_cast<int16_t>(last_out_l_ * decay);
                tail[i * 2 + 1] = static_cast<int16_t>(last_out_r_ * decay);
            }
            if (remain > ramp) {
                std::memset(tail + ramp * 2, 0, static_cast<size_t>(remain - ramp) * 2u * sizeof(int16_t));
            }
            last_out_l_ = 0;
            last_out_r_ = 0;
        } else {
            std::memset(tail, 0, static_cast<size_t>(remain) * 2u * sizeof(int16_t));
        }
        // Arm 64-sample linear fade-in when audio resumes after underrun
        gain_ = 0.0f;
    }

    return static_cast<int>(to_read);
}

} // namespace storm
