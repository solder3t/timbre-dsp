#ifndef TIMBRE_DSP_ENGINE_H
#define TIMBRE_DSP_ENGINE_H

#include <vector>
#include <mutex>
#include "biquad.h"

namespace dsp {

class Engine {
public:
    Engine();
    ~Engine();

    void process(float* buffer, int numSamples);
    void processStereo(float* left, float* right, int numSamples);
    void processInterleavedStereo(float* interleavedBuffer, int numFrames);

    // Master & Equalizer controls
    void setEnabled(bool enabled);
    void setBandGain(int index, float gain);
    void setBandParameters(int index, int type, float fc, float q, float gain);
    void setBandCount(int count);
    void setPreampGain(float gainDb);
    void setSampleRate(float sampleRate);

    // Advanced DSP modules
    void setLimiterEnabled(bool enabled);
    void setBassBoost(bool enabled, float gainDb, float cutoffFreq);
    void setCrossfeed(bool enabled, float strength);
    void setClarity(bool enabled, float gainDb);
    void setVirtualizer(bool enabled, float strength);
    void setChannelBalance(float balance);
    void setMono(bool isMono);

    // Convolution engine (.wav / .irs Impulse Response)
    void setImpulseResponse(const float* leftIR, const float* rightIR, int length);
    void setConvolutionEnabled(bool enabled, float wetDryRatio);

private:
    bool mEnabled;
    float mPreampGainLinear;
    float mSampleRate;
    bool mLimiterEnabled;
    bool mBassBoostEnabled;
    bool mCrossfeedEnabled;
    float mCrossfeedStrength;
    bool mClarityEnabled;
    bool mVirtualizerEnabled;
    float mVirtualizerStrength;
    float mChannelBalance;
    bool mIsMono;

    // Convolution state (linear double-buffered ring for fast contiguous dot products)
    bool mConvolutionEnabled;
    float mConvolutionWetDry;
    std::vector<float> mIrLeft;
    std::vector<float> mIrRight;
    std::vector<float> mConvHistoryLeft;
    std::vector<float> mConvHistoryRight;
    int mConvHistoryIndex;

    std::vector<Biquad> mBandsLeft;
    std::vector<Biquad> mBandsRight;
    Biquad mBassBoostLeft;
    Biquad mBassBoostRight;
    Biquad mClarityLeft;
    Biquad mClarityRight;

    // Crossfeed filters (Bauer / Chu Moy model)
    Biquad mCrossfeedLowpassLeft;
    Biquad mCrossfeedLowpassRight;

    std::mutex mLock;

    float applyLimiter(float sample);
    void applyConvolution(float* left, float* right, int numSamples);
    void processStereoFrame(float& sL, float& sR);
    static float dotProduct(const float* a, const float* b, int count);
};

} // namespace dsp

#endif // TIMBRE_DSP_ENGINE_H
