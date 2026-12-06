package com.timbre.dsp

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.timbre.dsp.audio.AudioEffectManager
import com.timbre.dsp.data.ConvolutionRepository
import com.timbre.dsp.data.PresetRepository
import com.timbre.dsp.data.SettingsRepository
import com.timbre.dsp.model.DSPSettings
import com.timbre.dsp.model.EQPreset
import com.timbre.dsp.service.DSPTileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for active DSP state across UI, Foreground Service, Quick Settings Tile,
 * and automatic Device/App profile switches.
 */
class DspController private constructor(private val appContext: Context) {

    private val effectManager = AudioEffectManager.getInstance(appContext)

    private val _settings = MutableStateFlow(SettingsRepository.loadSettings(appContext))
    val settings: StateFlow<DSPSettings> = _settings.asStateFlow()

    init {
        PresetRepository.init(appContext)
        ConvolutionRepository.initialize(appContext)
        DSPEngine.start()

        val initial = _settings.value
        val profile = ConvolutionRepository.getProfileById(initial.activeConvolutionId)
            ?: ConvolutionRepository.profiles.value.firstOrNull()
        if (profile != null) {
            DSPEngine.setImpulseResponse(profile.leftChannel, profile.rightChannel, profile.leftChannel.size)
        }
        applyAll(initial, persist = false)
    }

    fun updateSettings(newSettings: DSPSettings, notifyService: Boolean = true) {
        val effectivePreamp = computeEffectivePreamp(newSettings)
        val finalSettings = if (newSettings.autoPreampEnabled) {
            newSettings.copy(preampGain = effectivePreamp)
        } else {
            newSettings
        }
        applyAll(finalSettings, persist = true, notifyService = notifyService)
    }

    fun reloadFromDisk() {
        val loaded = SettingsRepository.loadSettings(appContext)
        applyAll(loaded, persist = false, notifyService = true)
    }

    fun toggleMaster(enabled: Boolean, notifyService: Boolean = true) {
        updateSettings(_settings.value.copy(isEnabled = enabled), notifyService = notifyService)
    }

    fun selectPreset(preset: EQPreset, notifyService: Boolean = true) {
        val current = _settings.value
        val updatedBands = preset.bands.map { it.copy() }
        updateSettings(
            current.copy(
                currentPresetId = preset.id,
                eqMode = preset.eqMode,
                bands = updatedBands,
                preampGain = preset.preampGain,
                bassBoostGain = preset.bassBoostGain,
                bassBoostEnabled = preset.bassBoostGain > 0f,
                clarityGain = preset.clarityGain,
                clarityEnabled = preset.clarityGain > 0f,
                virtualizerStrength = preset.virtualizerStrength,
                virtualizerEnabled = preset.virtualizerStrength > 0f,
                crossfeedStrength = preset.crossfeedStrength,
                crossfeedEnabled = preset.crossfeedStrength > 0f
            ),
            notifyService = notifyService
        )
    }

    fun cyclePreset(delta: Int, notifyService: Boolean = false) {
        val presets = PresetRepository.presets.value
        if (presets.isEmpty()) return
        val currentIdx = presets.indexOfFirst { it.id == _settings.value.currentPresetId }
        val targetIdx = if (currentIdx == -1) {
            0
        } else {
            (currentIdx + delta + presets.size) % presets.size
        }
        selectPreset(presets[targetIdx], notifyService = notifyService)
    }

    private fun computeEffectivePreamp(settings: DSPSettings): Float {
        if (!settings.autoPreampEnabled) return settings.preampGain
        val maxBandGain = settings.bands.filter { it.enabled }.maxOfOrNull { it.gain } ?: 0f
        val bassExtra = if (settings.bassBoostEnabled) settings.bassBoostGain else 0f
        val clarityExtra = if (settings.clarityEnabled) settings.clarityGain else 0f
        val totalBoost = maxOf(0f, maxBandGain + bassExtra * 0.5f + clarityExtra * 0.5f)
        return (-totalBoost).coerceIn(-15f, 0f)
    }

    private fun applyAll(finalSettings: DSPSettings, persist: Boolean, notifyService: Boolean = true) {
        _settings.value = finalSettings
        if (persist) {
            SettingsRepository.saveSettings(appContext, finalSettings)
        }
        effectManager.updateSettings(finalSettings)
        DSPEngine.applySettings(finalSettings)
        requestTileRefresh()
        if (notifyService) {
            refreshServiceNotificationIfRunning()
        }
    }

    private fun requestTileRefresh() {
        try {
            TileService.requestListeningState(
                appContext,
                ComponentName(appContext, DSPTileService::class.java)
            )
        } catch (_: Throwable) {
        }
    }

    private fun refreshServiceNotificationIfRunning() {
        if (!DSPForegroundService.isRunning) return
        try {
            val intent = Intent(appContext, DSPForegroundService::class.java).apply {
                action = DSPForegroundService.ACTION_REFRESH_NOTIFICATION
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(appContext, intent)
            } else {
                appContext.startService(intent)
            }
        } catch (_: Throwable) {
        }
    }

    companion object {
        @Volatile
        private var instance: DspController? = null

        fun getInstance(context: Context): DspController {
            return instance ?: synchronized(this) {
                instance ?: DspController(context.applicationContext).also { instance = it }
            }
        }
    }
}
