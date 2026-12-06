package com.timbre.dsp

import android.util.Log
import com.timbre.dsp.model.DSPSettings
import com.timbre.dsp.model.FilterType

object DSPEngine {
    @Volatile
    private var engineHandle: Long = 0

    @Volatile
    private var isNativeLoaded: Boolean = false

    init {
        try {
            System.loadLibrary("timbre_dsp")
            isNativeLoaded = true
        } catch (e: UnsatisfiedLinkError) {
            Log.e("DSPEngine", "Failed to load timbre_dsp library", e)
        }
    }

    @Synchronized
    fun start() {
        if (!isNativeLoaded) return
        if (engineHandle == 0L) {
            engineHandle = createEngine()
        }
    }

    @Synchronized
    fun stop() {
        if (!isNativeLoaded) return
        if (engineHandle != 0L) {
            destroyEngine(engineHandle)
            engineHandle = 0
        }
    }

    fun setSampleRate(sampleRate: Float) {
        if (engineHandle != 0L) {
            setSampleRate(engineHandle, sampleRate)
        }
    }

    fun process(buffer: FloatArray) {
        if (engineHandle != 0L) {
            processBuffer(engineHandle, buffer, buffer.size)
        }
    }

    fun processStereo(left: FloatArray, right: FloatArray) {
        if (engineHandle != 0L) {
            val numSamples = minOf(left.size, right.size)
            processStereoBuffer(engineHandle, left, right, numSamples)
        }
    }

    fun processInterleavedStereo(buffer: FloatArray, numFrames: Int = buffer.size / 2) {
        if (engineHandle != 0L) {
            processInterleavedStereoBuffer(engineHandle, buffer, numFrames)
        }
    }

    fun setImpulseResponse(leftIR: FloatArray?, rightIR: FloatArray?, length: Int) {
        if (engineHandle != 0L && leftIR != null) {
            setImpulseResponse(engineHandle, leftIR, rightIR ?: leftIR, length)
        }
    }

    fun setConvolutionEnabled(enabled: Boolean, wetDry: Float) {
        if (engineHandle != 0L) {
            setConvolutionEnabled(engineHandle, enabled, wetDry)
        }
    }

    fun applySettings(settings: DSPSettings) {
        if (engineHandle == 0L) return
        setEnabled(engineHandle, settings.isEnabled)
        setPreampGain(engineHandle, settings.preampGain)
        setLimiterEnabled(engineHandle, settings.limiterEnabled)
        setBassBoost(engineHandle, settings.bassBoostEnabled, settings.bassBoostGain, settings.bassBoostCutoffFreq)
        setCrossfeed(engineHandle, settings.crossfeedEnabled, settings.crossfeedStrength)
        setClarity(engineHandle, settings.clarityEnabled, settings.clarityGain)
        setVirtualizer(engineHandle, settings.virtualizerEnabled, settings.virtualizerStrength)
        setChannelBalance(engineHandle, settings.channelBalance)
        setMono(engineHandle, settings.isMono)
        setConvolutionEnabled(engineHandle, settings.convolutionEnabled, settings.convolutionWetDry)

        setBandCount(engineHandle, settings.bands.size)
        settings.bands.forEachIndexed { index, band ->
            val typeInt = when (band.type) {
                FilterType.LOW_PASS -> 0
                FilterType.HIGH_PASS -> 1
                FilterType.BAND_PASS -> 2
                FilterType.NOTCH -> 3
                FilterType.PEAK -> 4
                FilterType.LOW_SHELF -> 5
                FilterType.HIGH_SHELF -> 6
            }
            setBandParameters(engineHandle, index, typeInt, band.frequency, band.q, if (band.enabled) band.gain else 0f)
        }
    }

    fun setBandGain(index: Int, gain: Float) {
        if (engineHandle != 0L) {
            setBandGain(engineHandle, index, gain)
        }
    }

    // Native methods mapping to jni_bridge.cpp
    private external fun createEngine(): Long
    private external fun destroyEngine(handle: Long)
    private external fun setEnabled(handle: Long, enabled: Boolean)
    private external fun setSampleRate(handle: Long, sampleRate: Float)
    private external fun processBuffer(handle: Long, buffer: FloatArray, numSamples: Int)
    private external fun processStereoBuffer(handle: Long, left: FloatArray, right: FloatArray, numSamples: Int)
    private external fun processInterleavedStereoBuffer(handle: Long, buffer: FloatArray, numFrames: Int)
    private external fun setBandGain(handle: Long, index: Int, gain: Float)
    private external fun setBandCount(handle: Long, count: Int)
    private external fun setBandParameters(handle: Long, index: Int, type: Int, fc: Float, q: Float, gain: Float)
    private external fun setPreampGain(handle: Long, gainDb: Float)
    private external fun setLimiterEnabled(handle: Long, enabled: Boolean)
    private external fun setBassBoost(handle: Long, enabled: Boolean, gainDb: Float, cutoffFreq: Float)
    private external fun setCrossfeed(handle: Long, enabled: Boolean, strength: Float)
    private external fun setClarity(handle: Long, enabled: Boolean, gainDb: Float)
    private external fun setVirtualizer(handle: Long, enabled: Boolean, strength: Float)
    private external fun setChannelBalance(handle: Long, balance: Float)
    private external fun setMono(handle: Long, isMono: Boolean)
    private external fun setImpulseResponse(handle: Long, leftIR: FloatArray?, rightIR: FloatArray?, length: Int)
    private external fun setConvolutionEnabled(handle: Long, enabled: Boolean, wetDryRatio: Float)
}
