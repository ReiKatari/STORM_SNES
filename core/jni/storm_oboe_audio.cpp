#ifdef ANDROID

#include <oboe/Oboe.h>
#include "storm_snes_core.h"
#include <algorithm>
#include <atomic>
#include <memory>
#include <mutex>

namespace storm {

class OboeAudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    bool start(StormSnesContext* ctx, int sample_rate = 0, int latency_ms = 0) {
        std::lock_guard<std::mutex> lock(mu_);
        stop_locked();
        ctx_.store(ctx, std::memory_order_release);
        if (sample_rate > 0) {
            sample_rate_ = sample_rate;
        }
        if (latency_ms > 0) {
            latency_ms_ = latency_ms;
        }
        return open_and_start_locked();
    }

    void configure(int sample_rate, int latency_ms) {
        std::lock_guard<std::mutex> lock(mu_);
        const int clamped_sr = (sample_rate > 0) ? std::clamp(sample_rate, 8000, 192000) : 0;
        const int clamped_lat = (latency_ms > 0) ? std::clamp(latency_ms, 8, 250) : 0;
        const bool sr_changed = (clamped_sr != sample_rate_);
        const bool lat_changed = (clamped_lat != latency_ms_);
        sample_rate_ = clamped_sr;
        latency_ms_ = clamped_lat;

        if (stream_ && lat_changed && !sr_changed) {
            apply_latency_locked();
        } else if (stream_ && sr_changed) {
            StormSnesContext* ctx = ctx_.load(std::memory_order_acquire);
            if (running_.load(std::memory_order_acquire) && ctx) {
                stream_->stop();
                stream_->close();
                stream_.reset();
                open_and_start_locked();
            }
        }
    }

    void stop() {
        std::lock_guard<std::mutex> lock(mu_);
        stop_locked();
    }

    void set_paused(bool paused) {
        paused_.store(paused, std::memory_order_release);
    }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* stream, void* audioData, int32_t numFrames) override {
        auto* dst = static_cast<int16_t*>(audioData);
        StormSnesContext* ctx = ctx_.load(std::memory_order_acquire);
        if (!running_.load(std::memory_order_acquire) || paused_.load(std::memory_order_acquire) || !ctx) {
            emit_fade_tail_and_zero(dst, 0, numFrames);
            was_underrun_ = true;
            return oboe::DataCallbackResult::Continue;
        }
        // AudioDsp::read_frames already generates a smooth fade tail into remaining frames on underrun.
        int got = storm_snes_read_audio(ctx, dst, numFrames);
        if (got > 0 && was_underrun_) {
            const int32_t fade_in = std::min<int32_t>(got, 64);
            for (int32_t i = 0; i < fade_in; ++i) {
                const float g = static_cast<float>(i + 1) / static_cast<float>(fade_in);
                dst[i * 2 + 0] = static_cast<int16_t>(dst[i * 2 + 0] * g);
                dst[i * 2 + 1] = static_cast<int16_t>(dst[i * 2 + 1] * g);
            }
            was_underrun_ = false;
        }
        if (got > 0) {
            last_out_l_ = dst[(got - 1) * 2];
            last_out_r_ = dst[(got - 1) * 2 + 1];
        }
        if (got < numFrames) {
            emit_fade_tail_and_zero(dst, got, numFrames);
            was_underrun_ = true;
        }
        if (stream) {
            auto avail = stream->getAvailableFrames();
            const int32_t cap = stream->getBufferSizeInFrames();
            if (avail && cap > 0) {
                const float ratio = std::clamp(
                    static_cast<float>(avail.value()) / static_cast<float>(cap),
                    0.0f, 1.0f);
                storm_snes_set_audio_buffer_level(ctx, ratio);
            }
        }
        return oboe::DataCallbackResult::Continue;
    }

    void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override {
        (void)stream;
        (void)error;
        std::lock_guard<std::mutex> lock(mu_);
        if (!running_.load(std::memory_order_acquire) || !ctx_.load(std::memory_order_acquire)) {
            return;
        }
        stream_.reset();
        open_and_start_locked();
    }

private:
    void apply_latency_locked() {
        if (!stream_ || latency_ms_ <= 0) return;
        const int sr = std::max(8000, stream_->getSampleRate());
        const int32_t burst = std::max(1, stream_->getFramesPerBurst());
        const int32_t cap = std::max(burst * 2, stream_->getBufferCapacityInFrames());
        const int32_t desired = std::clamp((sr * latency_ms_) / 1000, burst * 2, cap);
        stream_->setBufferSizeInFrames(desired);
    }

    bool open_and_start_locked() {
        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output)
               ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
               ->setSharingMode(oboe::SharingMode::Shared)
               ->setFormat(oboe::AudioFormat::I16)
               ->setChannelCount(oboe::ChannelCount::Stereo)
               ->setDataCallback(this)
               ->setErrorCallback(this);
        if (sample_rate_ > 0) {
            builder.setSampleRate(sample_rate_);
        }

        oboe::Result res = builder.openStream(stream_);
        if (res != oboe::Result::OK || !stream_) {
            builder.setPerformanceMode(oboe::PerformanceMode::None);
            res = builder.openStream(stream_);
            if (res != oboe::Result::OK || !stream_) return false;
        }
        apply_latency_locked();
        if (StormSnesContext* ctx = ctx_.load(std::memory_order_acquire)) {
            const int actual_sr = stream_->getSampleRate();
            if (actual_sr > 0) {
                storm_snes_set_output_sample_rate(ctx, actual_sr);
            }
        }
        res = stream_->requestStart();
        if (res != oboe::Result::OK) {
            stream_->close();
            stream_.reset();
            return false;
        }
        paused_.store(false, std::memory_order_release);
        running_.store(true, std::memory_order_release);
        return true;
    }

    void stop_locked() {
        running_.store(false, std::memory_order_release);
        ctx_.store(nullptr, std::memory_order_release);
        if (stream_) {
            stream_->stop();
            stream_->close();
            stream_.reset();
        }
    }

    std::mutex mu_;
    std::shared_ptr<oboe::AudioStream> stream_;
    std::atomic<StormSnesContext*> ctx_{nullptr};
    int sample_rate_ = 0; // 0 = device native sample rate
    int latency_ms_ = 0;  // 0 = Oboe low-latency default
    std::atomic<bool> running_{false};
    std::atomic<bool> paused_{false};
    int16_t last_out_l_ = 0;
    int16_t last_out_r_ = 0;
    bool was_underrun_ = false;

    void emit_fade_tail_and_zero(int16_t* dst, int32_t offset_frames, int32_t total_frames) {
        const int32_t remain = total_frames - offset_frames;
        if (remain <= 0) return;
        int16_t* out = dst + offset_frames * 2;
        if (last_out_l_ != 0 || last_out_r_ != 0) {
            const int32_t ramp = std::min<int32_t>(remain, 64);
            for (int32_t i = 0; i < ramp; ++i) {
                const float g = static_cast<float>(ramp - 1 - i) / static_cast<float>(ramp);
                out[i * 2 + 0] = static_cast<int16_t>(last_out_l_ * g);
                out[i * 2 + 1] = static_cast<int16_t>(last_out_r_ * g);
            }
            if (remain > ramp) {
                std::fill(out + ramp * 2, out + remain * 2, int16_t(0));
            }
            last_out_l_ = 0;
            last_out_r_ = 0;
        } else {
            std::fill_n(out, remain * 2, int16_t(0));
        }
    }
};

static OboeAudioEngine g_oboe;

bool android_audio_start(StormSnesContext* ctx) { return g_oboe.start(ctx); }
void android_audio_configure(int sample_rate, int latency_ms) { g_oboe.configure(sample_rate, latency_ms); }
void android_audio_stop() { g_oboe.stop(); }
void android_audio_pause(bool paused) { g_oboe.set_paused(paused); }

} // namespace storm

#endif // ANDROID
