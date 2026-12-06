#include "dsp_engine.h"
#include <cmath>
#include <algorithm>
#include <cstring>

#if defined(__ARM_NEON) || defined(__aarch64__)
#include <arm_neon.h>
#define HAS_ARM_NEON 1
#else
#define HAS_ARM_NEON 0
#endif

namespace dsp {

static constexpr int MAX_IR_LENGTH = 2048;

Engine::Engine()
    : mEnabled(true),
      mPreampGainLinear(1.0f),
      mSampleRate(48000.0f),
      mLimiterEnabled(true),
      mBassBoostEnabled(false),
      mCrossfeedEnabled(false),
      mCrossfeedStrength(0.5f),
      mClarityEnabled(false),
      mVirtualizerEnabled(false),
      mVirtualizerStrength(0.0f),
      mChannelBalance(0.0f),
      mIsMono(false),
      mConvolutionEnabled(false),
      mConvolutionWetDry(0.5f),
      mConvHistoryIndex(0) {

    double frequencies[] = {31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0};
    for (int i = 0; i < 10; ++i) {
        Biquad bqLeft;
        bqLeft.setType(BiquadType::PEAK);
        bqLeft.setSampleRate(mSampleRate);
        bqLeft.setFc(frequencies[i]);
        bqLeft.setQ(1.414);
        bqLeft.setPeakGain(0.0);
        mBandsLeft.push_back(bqLeft);

        Biquad bqRight = bqLeft;
        mBandsRight.push_back(bqRight);
    }

    // Bass Boost setup (Low Shelf at 80Hz)
    mBassBoostLeft.setType(BiquadType::LOWSHELF);
    mBassBoostLeft.setSampleRate(mSampleRate);
    mBassBoostLeft.setFc(80.0);
    mBassBoostLeft.setQ(0.707);
    mBassBoostLeft.setPeakGain(0.0);
    mBassBoostRight = mBassBoostLeft;

    // Clarity Exciter setup (High Shelf at 8500Hz)
    mClarityLeft.setType(BiquadType::HIGHSHELF);
    mClarityLeft.setSampleRate(mSampleRate);
    mClarityLeft.setFc(8500.0);
    mClarityLeft.setQ(0.707);
    mClarityLeft.setPeakGain(0.0);
    mClarityRight = mClarityLeft;

    // Crossfeed setup (Lowpass around 700Hz for head-shadowing simulation)
    mCrossfeedLowpassLeft.setType(BiquadType::LOWPASS);
    mCrossfeedLowpassLeft.setSampleRate(mSampleRate);
    mCrossfeedLowpassLeft.setFc(700.0);
    mCrossfeedLowpassLeft.setQ(0.707);
    mCrossfeedLowpassRight = mCrossfeedLowpassLeft;
}

Engine::~Engine() = default;

void Engine::setEnabled(bool enabled) {
    std::lock_guard<std::mutex> lock(mLock);
    mEnabled = enabled;
}

void Engine::setSampleRate(float sampleRate) {
    std::lock_guard<std::mutex> lock(mLock);
    if (sampleRate < 8000.0f) return;
    mSampleRate = sampleRate;
    for (auto& band : mBandsLeft) band.setSampleRate(sampleRate);
    for (auto& band : mBandsRight) band.setSampleRate(sampleRate);
    mBassBoostLeft.setSampleRate(sampleRate);
    mBassBoostRight.setSampleRate(sampleRate);
    mClarityLeft.setSampleRate(sampleRate);
    mClarityRight.setSampleRate(sampleRate);
    mCrossfeedLowpassLeft.setSampleRate(sampleRate);
    mCrossfeedLowpassRight.setSampleRate(sampleRate);
}

void Engine::setPreampGain(float gainDb) {
    std::lock_guard<std::mutex> lock(mLock);
    float clamped = std::max(-24.0f, std::min(24.0f, gainDb));
    mPreampGainLinear = powf(10.0f, clamped / 20.0f);
}

void Engine::setBandGain(int index, float gain) {
    std::lock_guard<std::mutex> lock(mLock);
    if (index >= 0 && index < static_cast<int>(mBandsLeft.size())) {
        mBandsLeft[index].setPeakGain(gain);
        mBandsRight[index].setPeakGain(gain);
    }
}

void Engine::setBandCount(int count) {
    std::lock_guard<std::mutex> lock(mLock);
    if (count > 0 && count <= 64) {
        mBandsLeft.resize(count);
        mBandsRight.resize(count);
    }
}

void Engine::setBandParameters(int index, int type, float fc, float q, float gain) {
    std::lock_guard<std::mutex> lock(mLock);
    if (index < 0 || index >= 64) return;
    if (index >= static_cast<int>(mBandsLeft.size())) {
        mBandsLeft.resize(index + 1);
        mBandsRight.resize(index + 1);
    }

    auto bqType = static_cast<BiquadType>(std::max(0, std::min(6, type)));
    mBandsLeft[index].setSampleRate(mSampleRate);
    mBandsLeft[index].setType(bqType);
    mBandsLeft[index].setFc(fc);
    mBandsLeft[index].setQ(q);
    mBandsLeft[index].setPeakGain(gain);

    mBandsRight[index].setSampleRate(mSampleRate);
    mBandsRight[index].setType(bqType);
    mBandsRight[index].setFc(fc);
    mBandsRight[index].setQ(q);
    mBandsRight[index].setPeakGain(gain);
}

void Engine::setLimiterEnabled(bool enabled) {
    std::lock_guard<std::mutex> lock(mLock);
    mLimiterEnabled = enabled;
}

void Engine::setBassBoost(bool enabled, float gainDb, float cutoffFreq) {
    std::lock_guard<std::mutex> lock(mLock);
    mBassBoostEnabled = enabled;
    float clampedFc = std::max(30.0f, std::min(250.0f, cutoffFreq));
    mBassBoostLeft.setFc(clampedFc);
    mBassBoostLeft.setPeakGain(enabled ? gainDb : 0.0f);
    mBassBoostRight.setFc(clampedFc);
    mBassBoostRight.setPeakGain(enabled ? gainDb : 0.0f);
}

void Engine::setCrossfeed(bool enabled, float strength) {
    std::lock_guard<std::mutex> lock(mLock);
    mCrossfeedEnabled = enabled;
    mCrossfeedStrength = std::max(0.0f, std::min(1.0f, strength));
}

void Engine::setClarity(bool enabled, float gainDb) {
    std::lock_guard<std::mutex> lock(mLock);
    mClarityEnabled = enabled;
    float clamped = std::max(0.0f, std::min(12.0f, gainDb));
    mClarityLeft.setPeakGain(enabled ? clamped : 0.0f);
    mClarityRight.setPeakGain(enabled ? clamped : 0.0f);
}

void Engine::setVirtualizer(bool enabled, float strength) {
    std::lock_guard<std::mutex> lock(mLock);
    mVirtualizerEnabled = enabled;
    mVirtualizerStrength = std::max(0.0f, std::min(100.0f, strength));
}

void Engine::setChannelBalance(float balance) {
    std::lock_guard<std::mutex> lock(mLock);
    mChannelBalance = std::max(-1.0f, std::min(1.0f, balance));
}

void Engine::setMono(bool isMono) {
    std::lock_guard<std::mutex> lock(mLock);
    mIsMono = isMono;
}

void Engine::setImpulseResponse(const float* leftIR, const float* rightIR, int length) {
    std::lock_guard<std::mutex> lock(mLock);
    int validLen = std::min(length, MAX_IR_LENGTH);
    if (validLen <= 0 || leftIR == nullptr) {
        mIrLeft.clear();
        mIrRight.clear();
        mConvHistoryLeft.clear();
        mConvHistoryRight.clear();
        mConvHistoryIndex = 0;
        return;
    }

    // Store time-reversed IR so contiguous linear dot products can be computed cleanly
    mIrLeft.resize(validLen);
    mIrRight.resize(validLen);
    for (int i = 0; i < validLen; ++i) {
        mIrLeft[i] = leftIR[validLen - 1 - i];
        mIrRight[i] = (rightIR != nullptr) ? rightIR[validLen - 1 - i] : mIrLeft[i];
    }

    // Double-length ring buffer eliminates wrap-around branching in inner convolution loop
    mConvHistoryLeft.assign(validLen * 2, 0.0f);
    mConvHistoryRight.assign(validLen * 2, 0.0f);
    mConvHistoryIndex = 0;
}

void Engine::setConvolutionEnabled(bool enabled, float wetDryRatio) {
    std::lock_guard<std::mutex> lock(mLock);
    mConvolutionEnabled = enabled;
    mConvolutionWetDry = std::max(0.0f, std::min(1.0f, wetDryRatio));
}

float Engine::dotProduct(const float* a, const float* b, int count) {
    float sum = 0.0f;
    int i = 0;
#if HAS_ARM_NEON
    float32x4_t acc = vdupq_n_f32(0.0f);
    for (; i + 4 <= count; i += 4) {
        float32x4_t va = vld1q_f32(a + i);
        float32x4_t vb = vld1q_f32(b + i);
        acc = vmlaq_f32(acc, va, vb);
    }
#if defined(__aarch64__)
    sum = vaddvq_f32(acc);
#else
    float32x2_t pair = vadd_f32(vget_low_f32(acc), vget_high_f32(acc));
    pair = vpadd_f32(pair, pair);
    sum = vget_lane_f32(pair, 0);
#endif
#endif
    for (; i < count; ++i) {
        sum += a[i] * b[i];
    }
    return sum;
}

void Engine::applyConvolution(float* left, float* right, int numSamples) {
    if (!mConvolutionEnabled || mIrLeft.empty() || mConvHistoryLeft.empty()) {
        return;
    }

    int irLen = static_cast<int>(mIrLeft.size());
    float wet = mConvolutionWetDry;
    float dry = 1.0f - wet;

    for (int i = 0; i < numSamples; ++i) {
        int writeIdx = mConvHistoryIndex;
        mConvHistoryLeft[writeIdx] = left[i];
        mConvHistoryLeft[writeIdx + irLen] = left[i];
        mConvHistoryRight[writeIdx] = right[i];
        mConvHistoryRight[writeIdx + irLen] = right[i];

        int startIdx = writeIdx + 1;
        float convL = dotProduct(&mConvHistoryLeft[startIdx], mIrLeft.data(), irLen);
        float convR = dotProduct(&mConvHistoryRight[startIdx], mIrRight.data(), irLen);

        left[i] = (left[i] * dry) + (convL * wet);
        right[i] = (right[i] * dry) + (convR * wet);

        mConvHistoryIndex = (writeIdx + 1) % irLen;
    }
}

float Engine::applyLimiter(float sample) {
    if (!mLimiterEnabled) return sample;
    const float threshold = 0.92f;
    if (sample > threshold) {
        return threshold + (1.0f - threshold) * tanhf((sample - threshold) / (1.0f - threshold));
    } else if (sample < -threshold) {
        return -threshold + (1.0f - threshold) * tanhf((sample + threshold) / (1.0f - threshold));
    }
    return sample;
}

void Engine::processStereoFrame(float& sL, float& sR) {
    sL *= mPreampGainLinear;
    sR *= mPreampGainLinear;

    // Crossfeed processing (Bauer binaural)
    if (mCrossfeedEnabled && !mIsMono) {
        float crossL = mCrossfeedLowpassLeft.process(sR) * mCrossfeedStrength * 0.35f;
        float crossR = mCrossfeedLowpassRight.process(sL) * mCrossfeedStrength * 0.35f;
        sL = (sL * (1.0f - mCrossfeedStrength * 0.15f)) + crossL;
        sR = (sR * (1.0f - mCrossfeedStrength * 0.15f)) + crossR;
    }

    // M/S Stereo Virtualizer
    if (mVirtualizerEnabled && !mIsMono && mVirtualizerStrength > 0.1f) {
        float widthScale = 1.0f + (mVirtualizerStrength / 100.0f) * 0.75f;
        float mid = (sL + sR) * 0.5f;
        float side = (sL - sR) * 0.5f * widthScale;
        sL = mid + side;
        sR = mid - side;
    }

    // Bass Boost
    if (mBassBoostEnabled) {
        sL = mBassBoostLeft.process(sL);
        sR = mBassBoostRight.process(sR);
    }

    // EQ bands
    for (size_t b = 0; b < mBandsLeft.size(); ++b) {
        sL = mBandsLeft[b].process(sL);
        sR = mBandsRight[b].process(sR);
    }

    // Clarity Exciter
    if (mClarityEnabled) {
        sL = mClarityLeft.process(sL);
        sR = mClarityRight.process(sR);
    }

    // Mono Summing
    if (mIsMono) {
        float mono = (sL + sR) * 0.5f;
        sL = mono;
        sR = mono;
    }

    // Channel Balance (-1.0 = Left, +1.0 = Right)
    if (mChannelBalance < -0.001f) {
        sR *= (1.0f + mChannelBalance);
    } else if (mChannelBalance > 0.001f) {
        sL *= (1.0f - mChannelBalance);
    }
}

void Engine::process(float* buffer, int numSamples) {
    std::lock_guard<std::mutex> lock(mLock);
    if (!mEnabled || buffer == nullptr || numSamples <= 0) return;

#if HAS_ARM_NEON
    int vecCount = numSamples / 4;
    float32x4_t vGain = vdupq_n_f32(mPreampGainLinear);

    for (int i = 0; i < vecCount; ++i) {
        float32x4_t vSamples = vld1q_f32(buffer + i * 4);
        vSamples = vmulq_f32(vSamples, vGain);
        vst1q_f32(buffer + i * 4, vSamples);
    }
    for (int i = vecCount * 4; i < numSamples; ++i) {
        buffer[i] *= mPreampGainLinear;
    }
#else
    for (int i = 0; i < numSamples; ++i) {
        buffer[i] *= mPreampGainLinear;
    }
#endif

    for (int i = 0; i < numSamples; ++i) {
        float sample = buffer[i];
        if (mBassBoostEnabled) {
            sample = mBassBoostLeft.process(sample);
        }
        for (auto& band : mBandsLeft) {
            sample = band.process(sample);
        }
        if (mClarityEnabled) {
            sample = mClarityLeft.process(sample);
        }
        buffer[i] = sample;
    }

    if (mConvolutionEnabled && !mIrLeft.empty() && !mConvHistoryLeft.empty()) {
        int irLen = static_cast<int>(mIrLeft.size());
        float wet = mConvolutionWetDry;
        float dry = 1.0f - wet;

        for (int i = 0; i < numSamples; ++i) {
            int writeIdx = mConvHistoryIndex;
            mConvHistoryLeft[writeIdx] = buffer[i];
            mConvHistoryLeft[writeIdx + irLen] = buffer[i];
            float convL = dotProduct(&mConvHistoryLeft[writeIdx + 1], mIrLeft.data(), irLen);
            buffer[i] = (buffer[i] * dry) + (convL * wet);
            mConvHistoryIndex = (writeIdx + 1) % irLen;
        }
    }

    for (int i = 0; i < numSamples; ++i) {
        buffer[i] = applyLimiter(buffer[i]);
    }
}

void Engine::processStereo(float* left, float* right, int numSamples) {
    std::lock_guard<std::mutex> lock(mLock);
    if (!mEnabled || left == nullptr || right == nullptr || numSamples <= 0) return;

    for (int i = 0; i < numSamples; ++i) {
        processStereoFrame(left[i], right[i]);
    }

    if (mConvolutionEnabled) {
        applyConvolution(left, right, numSamples);
    }

    for (int i = 0; i < numSamples; ++i) {
        left[i] = applyLimiter(left[i]);
        right[i] = applyLimiter(right[i]);
    }
}

void Engine::processInterleavedStereo(float* interleavedBuffer, int numFrames) {
    std::lock_guard<std::mutex> lock(mLock);
    if (!mEnabled || interleavedBuffer == nullptr || numFrames <= 0) return;

    if (mConvolutionEnabled && !mIrLeft.empty() && !mConvHistoryLeft.empty()) {
        int irLen = static_cast<int>(mIrLeft.size());
        float wet = mConvolutionWetDry;
        float dry = 1.0f - wet;

        for (int i = 0; i < numFrames; ++i) {
            float sL = interleavedBuffer[i * 2];
            float sR = interleavedBuffer[i * 2 + 1];
            processStereoFrame(sL, sR);

            int writeIdx = mConvHistoryIndex;
            mConvHistoryLeft[writeIdx] = sL;
            mConvHistoryLeft[writeIdx + irLen] = sL;
            mConvHistoryRight[writeIdx] = sR;
            mConvHistoryRight[writeIdx + irLen] = sR;

            int startIdx = writeIdx + 1;
            float convL = dotProduct(&mConvHistoryLeft[startIdx], mIrLeft.data(), irLen);
            float convR = dotProduct(&mConvHistoryRight[startIdx], mIrRight.data(), irLen);

            sL = (sL * dry) + (convL * wet);
            sR = (sR * dry) + (convR * wet);
            mConvHistoryIndex = (writeIdx + 1) % irLen;

            interleavedBuffer[i * 2] = applyLimiter(sL);
            interleavedBuffer[i * 2 + 1] = applyLimiter(sR);
        }
    } else {
        for (int i = 0; i < numFrames; ++i) {
            float sL = interleavedBuffer[i * 2];
            float sR = interleavedBuffer[i * 2 + 1];
            processStereoFrame(sL, sR);
            interleavedBuffer[i * 2] = applyLimiter(sL);
            interleavedBuffer[i * 2 + 1] = applyLimiter(sR);
        }
    }
}

} // namespace dsp
