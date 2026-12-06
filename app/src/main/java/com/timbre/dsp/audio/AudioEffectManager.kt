@file:Suppress("DEPRECATION")

package com.timbre.dsp.audio

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.timbre.dsp.model.DSPSettings
import com.timbre.dsp.model.EQBand
import com.timbre.dsp.model.HearingAudiogram
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class AudioEffectManager private constructor(private val context: Context) {

    private val activeDynamics = ConcurrentHashMap<Int, DynamicsProcessing>()
    private val activeDynamicsBandCount = ConcurrentHashMap<Int, Int>()
    private val activeEqualizers = ConcurrentHashMap<Int, Equalizer>()
    private val activeBassBoosts = ConcurrentHashMap<Int, BassBoost>()
    private val activeVirtualizers = ConcurrentHashMap<Int, Virtualizer>()

    private val _globalMixActive = MutableStateFlow(false)
    val globalMixActive: StateFlow<Boolean> = _globalMixActive.asStateFlow()

    @Volatile
    private var currentSettings: DSPSettings = DSPSettings()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun updateSettings(settings: DSPSettings) {
        val prevGlobalMix = currentSettings.globalMixEnabled
        currentSettings = settings
        scope.launch {
            if (settings.globalMixEnabled && !prevGlobalMix) {
                attachGlobalMixIfNeeded()
            } else if (!settings.globalMixEnabled && prevGlobalMix) {
                releaseEffectForSession(GLOBAL_SESSION_ID)
                _globalMixActive.value = false
            }
            applySettingsToAllSessions()
        }
    }

    fun attachGlobalMixIfNeeded() {
        if (!currentSettings.globalMixEnabled) return
        if (activeDynamics.containsKey(GLOBAL_SESSION_ID) || activeEqualizers.containsKey(GLOBAL_SESSION_ID)) {
            _globalMixActive.value = true
            return
        }
        val attached = attachEffectToSessionInternal(GLOBAL_SESSION_ID)
        _globalMixActive.value = attached
        Log.i(TAG, "Global mix session 0 attach result: $attached")
    }

    fun attachEffectToSession(sessionId: Int) {
        if (sessionId <= 0) return
        attachEffectToSessionInternal(sessionId)
    }

    private fun attachEffectToSessionInternal(sessionId: Int): Boolean {
        Log.i(TAG, "Attaching audio effect to session $sessionId")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                if (!activeDynamics.containsKey(sessionId)) {
                    val bandCount = currentSettings.bands.size.coerceIn(10, 32)
                    val dp = createDynamicsProcessing(sessionId, bandCount)
                    if (dp != null) {
                        activeDynamics[sessionId] = dp
                        activeDynamicsBandCount[sessionId] = bandCount
                        applySettingsToDynamics(dp, bandCount, currentSettings)
                        attachVirtualizerOnly(sessionId)
                        return true
                    }
                } else {
                    return true
                }
            } catch (e: Throwable) {
                Log.w(TAG, "DynamicsProcessing unavailable for session $sessionId, trying legacy AudioFX", e)
            }
        }

        return setupLegacyEffects(sessionId)
    }

    private fun attachVirtualizerOnly(sessionId: Int) {
        if (activeVirtualizers.containsKey(sessionId)) return
        try {
            val virt = Virtualizer(0, sessionId).apply {
                enabled = currentSettings.isEnabled && currentSettings.virtualizerEnabled
                if (strengthSupported) {
                    setStrength((currentSettings.virtualizerStrength * 10f).toInt().coerceIn(0, 1000).toShort())
                }
            }
            activeVirtualizers[sessionId] = virt
        } catch (e: Throwable) {
            Log.d(TAG, "Concurrent Virtualizer not supported on session $sessionId: ${e.message}")
        }
    }

    private fun setupLegacyEffects(sessionId: Int): Boolean {
        var anyAttached = false
        try {
            val eq = Equalizer(0, sessionId).apply {
                enabled = currentSettings.isEnabled
            }
            activeEqualizers[sessionId] = eq
            applyLegacyEQ(eq, currentSettings.bands)
            anyAttached = true
        } catch (e: Throwable) {
            Log.w(TAG, "Equalizer not available for session $sessionId: ${e.message}")
        }

        try {
            val bb = BassBoost(0, sessionId).apply {
                enabled = currentSettings.isEnabled && currentSettings.bassBoostEnabled
                if (strengthSupported) {
                    setStrength((currentSettings.bassBoostGain * 66.6f).toInt().coerceIn(0, 1000).toShort())
                }
            }
            activeBassBoosts[sessionId] = bb
        } catch (e: Throwable) {
            Log.d(TAG, "BassBoost not available for session $sessionId: ${e.message}")
        }

        attachVirtualizerOnly(sessionId)
        return anyAttached
    }

    fun releaseEffectForSession(sessionId: Int) {
        Log.i(TAG, "Releasing audio effect for session $sessionId")
        if (sessionId == GLOBAL_SESSION_ID) {
            _globalMixActive.value = false
        }
        activeDynamicsBandCount.remove(sessionId)
        try {
            activeDynamics.remove(sessionId)?.apply {
                enabled = false
                release()
            }
            activeEqualizers.remove(sessionId)?.apply {
                enabled = false
                release()
            }
            activeBassBoosts.remove(sessionId)?.apply {
                enabled = false
                release()
            }
            activeVirtualizers.remove(sessionId)?.apply {
                enabled = false
                release()
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error releasing effect for session $sessionId", e)
        }
    }

    fun releaseAll() {
        val allIds = (activeDynamics.keys + activeEqualizers.keys + activeBassBoosts.keys + activeVirtualizers.keys).toSet()
        for (sessionId in allIds) {
            releaseEffectForSession(sessionId)
        }
    }

    private fun applySettingsToAllSessions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val requiredBandCount = currentSettings.bands.size.coerceIn(10, 32)
            for ((sessionId, dp) in activeDynamics.toMap()) {
                try {
                    val configuredBands = activeDynamicsBandCount[sessionId] ?: 10
                    if (requiredBandCount != configuredBands) {
                        // Recreate DynamicsProcessing when parametric band count changes
                        activeDynamics.remove(sessionId)?.apply {
                            enabled = false
                            release()
                        }
                        val recreated = createDynamicsProcessing(sessionId, requiredBandCount)
                        if (recreated != null) {
                            activeDynamics[sessionId] = recreated
                            activeDynamicsBandCount[sessionId] = requiredBandCount
                            applySettingsToDynamics(recreated, requiredBandCount, currentSettings)
                        }
                    } else {
                        applySettingsToDynamics(dp, configuredBands, currentSettings)
                    }
                } catch (e: Throwable) {
                    Log.e(TAG, "Error applying settings to DynamicsProcessing on session $sessionId", e)
                }
            }
        }

        for ((_, eq) in activeEqualizers) {
            try {
                eq.enabled = currentSettings.isEnabled
                applyLegacyEQ(eq, currentSettings.bands)
            } catch (e: Throwable) {
                Log.e(TAG, "Error applying settings to legacy Equalizer", e)
            }
        }

        for ((_, bb) in activeBassBoosts) {
            try {
                bb.enabled = currentSettings.isEnabled && currentSettings.bassBoostEnabled
                if (bb.strengthSupported) {
                    bb.setStrength((currentSettings.bassBoostGain * 66.6f).toInt().coerceIn(0, 1000).toShort())
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Error applying settings to BassBoost", e)
            }
        }

        for ((_, virt) in activeVirtualizers) {
            try {
                virt.enabled = currentSettings.isEnabled && currentSettings.virtualizerEnabled
                if (virt.strengthSupported) {
                    virt.setStrength((currentSettings.virtualizerStrength * 10f).toInt().coerceIn(0, 1000).toShort())
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Error applying settings to Virtualizer", e)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createDynamicsProcessing(sessionId: Int, bandCount: Int): DynamicsProcessing? {
        return try {
            val builder = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true,
                bandCount,
                false,
                0,
                true,
                POST_EQ_BANDS,
                true
            )
            val config = builder.build()
            val dp = DynamicsProcessing(0, sessionId, config)
            dp.enabled = currentSettings.isEnabled
            dp
        } catch (e: Throwable) {
            Log.w(TAG, "DynamicsProcessing constructor failed for session $sessionId", e)
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun applySettingsToDynamics(dp: DynamicsProcessing, configuredBandCount: Int, settings: DSPSettings) {
        dp.enabled = settings.isEnabled
        if (!settings.isEnabled) return

        // 1. Input Gain (Pre-amp + Stereo Channel Balance in dB)
        val balanceAttenDbL = if (settings.channelBalance > 0.01f) {
            (-24f * settings.channelBalance).coerceAtLeast(-24f)
        } else 0f
        val balanceAttenDbR = if (settings.channelBalance < -0.01f) {
            (-24f * -settings.channelBalance).coerceAtLeast(-24f)
        } else 0f

        dp.setInputGainbyChannel(0, settings.preampGain + balanceAttenDbL)
        dp.setInputGainbyChannel(1, settings.preampGain + balanceAttenDbR)

        // 2. Pre-EQ bands sorted ascending by frequency (required by DynamicsProcessing)
        val sortedBands = settings.bands
            .sortedBy { it.frequency }
            .take(configuredBandCount)

        for (i in 0 until configuredBandCount) {
            val band = sortedBands.getOrNull(i)
            val eqBand = if (band != null) {
                DynamicsProcessing.EqBand(
                    band.enabled,
                    band.frequency.coerceIn(20f, 20000f),
                    if (band.enabled) band.gain.coerceIn(-15f, 15f) else 0f
                )
            } else {
                val fallbackFreq = 20000f
                DynamicsProcessing.EqBand(false, fallbackFreq, 0f)
            }
            dp.setPreEqBandByChannelIndex(0, i, eqBand)
            dp.setPreEqBandByChannelIndex(1, i, eqBand)
        }

        // 3. Post-EQ: Bass Boost + Clarity Exciter + Per-Ear Hearing Audiogram Compensation
        val postFreqs = floatArrayOf(60f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 12000f, 16000f)
        for (i in 0 until POST_EQ_BANDS) {
            val freq = postFreqs[i]
            val bassContribution = if (settings.bassBoostEnabled && freq <= settings.bassBoostCutoffFreq * 1.4f) {
                val factor = if (freq <= settings.bassBoostCutoffFreq) 1.0f else 0.5f
                settings.bassBoostGain * factor
            } else 0f

            val clarityContribution = if (settings.clarityEnabled && freq >= 6000f) {
                val factor = if (freq >= 10000f) 1.0f else 0.55f
                settings.clarityGain * factor
            } else 0f

            val audiogramL = interpolateAudiogramOffset(settings.hearingAudiogram, isLeft = true, freq = freq)
            val audiogramR = interpolateAudiogramOffset(settings.hearingAudiogram, isLeft = false, freq = freq)

            val gainL = (bassContribution + clarityContribution + audiogramL).coerceIn(-15f, 15f)
            val gainR = (bassContribution + clarityContribution + audiogramR).coerceIn(-15f, 15f)

            dp.setPostEqBandByChannelIndex(0, i, DynamicsProcessing.EqBand(abs(gainL) > 0.05f, freq, gainL))
            dp.setPostEqBandByChannelIndex(1, i, DynamicsProcessing.EqBand(abs(gainR) > 0.05f, freq, gainR))
        }

        // 4. Peak Limiter configuration (anti-clipping protection)
        val limiter = DynamicsProcessing.Limiter(
            settings.limiterEnabled,
            true,
            0,
            1.0f,
            60.0f,
            10.0f,
            -0.2f,
            0.0f
        )
        dp.setLimiterAllChannelsTo(limiter)
    }

    private fun interpolateAudiogramOffset(audiogram: HearingAudiogram, isLeft: Boolean, freq: Float): Float {
        if (!audiogram.isCalibrated) return 0f
        val map = if (isLeft) audiogram.leftOffsets else audiogram.rightOffsets
        if (map.isEmpty()) return 0f
        val closest = map.minByOrNull { abs(it.key - freq) } ?: return 0f
        return if (abs(closest.key - freq) <= freq * 0.65f) closest.value else 0f
    }

    private fun applyLegacyEQ(eq: Equalizer, bands: List<EQBand>) {
        val numBands = eq.numberOfBands.toInt()
        for (i in 0 until numBands) {
            val band = bands.getOrNull(i) ?: continue
            val gain = if (band.enabled) band.gain else 0f
            val levelMb = (gain * 100).toInt().coerceIn(
                eq.bandLevelRange[0].toInt(),
                eq.bandLevelRange[1].toInt()
            ).toShort()
            eq.setBandLevel(i.toShort(), levelMb)
        }
    }

    companion object {
        private const val TAG = "AudioEffectManager"
        private const val POST_EQ_BANDS = 10
        private const val GLOBAL_SESSION_ID = 0

        @Volatile
        private var instance: AudioEffectManager? = null

        fun getInstance(context: Context): AudioEffectManager {
            return instance ?: synchronized(this) {
                instance ?: AudioEffectManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
