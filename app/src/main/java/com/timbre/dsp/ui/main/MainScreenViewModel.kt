package com.timbre.dsp.ui.main

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.timbre.dsp.DSPEngine
import com.timbre.dsp.DspController
import com.timbre.dsp.RoutingManager
import com.timbre.dsp.RoutingStatus
import com.timbre.dsp.audio.AppProfileManager
import com.timbre.dsp.audio.AudioEffectManager
import com.timbre.dsp.audio.AudioSessionTracker
import com.timbre.dsp.audio.DeviceProfileManager
import com.timbre.dsp.audio.InstalledAppItem
import com.timbre.dsp.audio.LiveAudioVisualizer
import com.timbre.dsp.audio.SleepTimerManager
import com.timbre.dsp.data.BackupManager
import com.timbre.dsp.data.ConvolutionRepository
import com.timbre.dsp.data.ImpulseResponseProfile
import com.timbre.dsp.data.PresetRepository
import com.timbre.dsp.model.AppProfile
import com.timbre.dsp.model.AudioSessionInfo
import com.timbre.dsp.model.AutoEqProfile
import com.timbre.dsp.model.DSPSettings
import com.timbre.dsp.model.DeviceProfile
import com.timbre.dsp.model.EQBand
import com.timbre.dsp.model.EQMode
import com.timbre.dsp.model.EQPreset
import com.timbre.dsp.model.FilterType
import com.timbre.dsp.model.HearingAudiogram
import com.timbre.dsp.model.PermissionStatus
import com.timbre.dsp.model.RoutingMode
import com.timbre.dsp.model.TargetCurve
import com.timbre.dsp.permission.PermissionManager
import com.timbre.dsp.theme.ThemeMode
import com.timbre.dsp.theme.ThemeRepository
import com.timbre.dsp.theme.ThemeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainScreenViewModel(application: Application) : AndroidViewModel(application) {

    private val controller = DspController.getInstance(application)
    private val permissionManager = PermissionManager(application)
    private val routingManager = RoutingManager(application, permissionManager)
    private val sessionTracker = AudioSessionTracker.getInstance(application)
    private val effectManager = AudioEffectManager.getInstance(application)
    private val visualizer = LiveAudioVisualizer.getInstance(application)
    private val deviceManager = DeviceProfileManager.getInstance(application)
    private val appProfileManager = AppProfileManager.getInstance(application)

    val settings: StateFlow<DSPSettings> = controller.settings
    val permissionStatus: StateFlow<PermissionStatus> = permissionManager.status
    val routingStatus: StateFlow<RoutingStatus> = routingManager.status
    val activeSessions: StateFlow<List<AudioSessionInfo>> = sessionTracker.activeSessions
    val globalMixActive: StateFlow<Boolean> = effectManager.globalMixActive
    val presets: StateFlow<List<EQPreset>> = PresetRepository.presets
    val fftMagnitudes: StateFlow<FloatArray> = visualizer.fftMagnitudes
    val peakLevels: StateFlow<Pair<Float, Float>> = visualizer.peakLevels
    val currentDevice: StateFlow<DeviceProfile?> = deviceManager.currentDevice
    val appProfiles: StateFlow<List<AppProfile>> = appProfileManager.profilesList
    val irProfiles: StateFlow<List<ImpulseResponseProfile>> = ConvolutionRepository.profiles
    val sleepTimerSeconds: StateFlow<Int> = SleepTimerManager.remainingSeconds
    val isSleepTimerRunning: StateFlow<Boolean> = SleepTimerManager.isTimerRunning
    val themeSettings: StateFlow<ThemeSettings> = ThemeRepository.themeSettings

    private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

    init {
        ThemeRepository.init(application)
        routingManager.initialize(settings.value.routingMode, settings.value.globalMixEnabled)
        refreshPermissions()
        refreshInstalledApps()
        sessionTracker.scanAudioFlinger()

        if (settings.value.globalMixEnabled) {
            effectManager.attachGlobalMixIfNeeded()
        }

        deviceManager.setOnProfileChangeListener { presetId ->
            val preset = PresetRepository.getPresetById(presetId)
            if (preset != null) {
                selectPreset(preset)
            }
        }

        appProfileManager.setOnProfileChangeListener { presetId ->
            val preset = PresetRepository.getPresetById(presetId)
            if (preset != null) {
                selectPreset(preset)
            }
        }

        viewModelScope.launch {
            permissionManager.status.collect {
                routingManager.evaluateRoutingMode(settings.value.routingMode, settings.value.globalMixEnabled)
                syncVisualizerState()
            }
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _installedApps.value = appProfileManager.getInstalledMediaApps()
        }
    }

    private fun pushSettings(newSettings: DSPSettings) {
        controller.updateSettings(newSettings)
        syncVisualizerState()
    }

    private fun syncVisualizerState() {
        val current = settings.value
        val hasPerm = permissionStatus.value.hasRecordAudioPermission
        if (current.isEnabled && current.isVisualizerEnabled && hasPerm) {
            visualizer.start()
        } else {
            visualizer.stop()
        }
    }

    fun toggleMaster(enabled: Boolean) {
        pushSettings(settings.value.copy(isEnabled = enabled))
    }

    fun setEQMode(mode: EQMode) {
        pushSettings(settings.value.copy(eqMode = mode))
    }

    fun setBandGain(index: Int, gain: Float) {
        val currentBands = settings.value.bands.toMutableList()
        if (index in currentBands.indices) {
            currentBands[index] = currentBands[index].copy(gain = gain)
            pushSettings(settings.value.copy(bands = currentBands, currentPresetId = "custom"))
        }
    }

    fun updateParametricBand(band: EQBand) {
        val currentBands = settings.value.bands.toMutableList()
        if (band.index in currentBands.indices) {
            currentBands[band.index] = band
        } else {
            currentBands.add(band.copy(index = currentBands.size))
        }
        pushSettings(settings.value.copy(bands = currentBands, eqMode = EQMode.PARAMETRIC, currentPresetId = "custom"))
    }

    fun addParametricBand(
        freq: Float = 1000f,
        gain: Float = 0f,
        q: Float = 1.414f,
        type: FilterType = FilterType.PEAK
    ) {
        val currentBands = settings.value.bands.toMutableList()
        if (currentBands.size >= 32) return
        val newBand = EQBand(
            index = currentBands.size,
            frequency = freq,
            gain = gain,
            q = q,
            type = type
        )
        currentBands.add(newBand)
        pushSettings(settings.value.copy(bands = currentBands, eqMode = EQMode.PARAMETRIC, currentPresetId = "custom"))
    }

    fun deleteParametricBand(index: Int) {
        val currentBands = settings.value.bands.toMutableList()
        if (index in currentBands.indices && currentBands.size > 1) {
            currentBands.removeAt(index)
            val reindexed = currentBands.mapIndexed { idx, b -> b.copy(index = idx) }
            pushSettings(settings.value.copy(bands = reindexed, currentPresetId = "custom"))
        }
    }

    fun resetBands() {
        val flatBands = DSPSettings.default10Bands()
        pushSettings(
            settings.value.copy(
                bands = flatBands,
                preampGain = 0f,
                autoPreampEnabled = false,
                eqMode = EQMode.GRAPHIC_10,
                currentPresetId = "flat"
            )
        )
    }

    fun setPreampGain(gain: Float) {
        pushSettings(settings.value.copy(preampGain = gain, autoPreampEnabled = false))
    }

    fun setAutoPreamp(enabled: Boolean) {
        pushSettings(settings.value.copy(autoPreampEnabled = enabled))
    }

    fun setTargetCurve(curve: TargetCurve) {
        pushSettings(settings.value.copy(targetCurve = curve))
    }

    fun applyAiSettings(newSettings: DSPSettings) {
        pushSettings(newSettings)
    }

    fun setChannelBalance(balance: Float) {
        pushSettings(settings.value.copy(channelBalance = balance))
    }

    fun setMono(isMono: Boolean) {
        pushSettings(settings.value.copy(isMono = isMono))
    }

    fun setLimiter(enabled: Boolean) {
        pushSettings(settings.value.copy(limiterEnabled = enabled))
    }

    fun setBassBoost(enabled: Boolean, gain: Float, cutoff: Float) {
        pushSettings(settings.value.copy(bassBoostEnabled = enabled, bassBoostGain = gain, bassBoostCutoffFreq = cutoff))
    }

    fun setCrossfeed(enabled: Boolean, strength: Float) {
        pushSettings(settings.value.copy(crossfeedEnabled = enabled, crossfeedStrength = strength))
    }

    fun setVirtualizer(enabled: Boolean, strength: Float) {
        pushSettings(settings.value.copy(virtualizerEnabled = enabled, virtualizerStrength = strength))
    }

    fun setClarity(enabled: Boolean, gain: Float) {
        pushSettings(settings.value.copy(clarityEnabled = enabled, clarityGain = gain))
    }

    fun setConvolution(enabled: Boolean, profileId: String, wetDry: Float) {
        val profile = ConvolutionRepository.getProfileById(profileId)
        if (profile != null) {
            DSPEngine.setImpulseResponse(profile.leftChannel, profile.rightChannel, profile.leftChannel.size)
        }
        pushSettings(
            settings.value.copy(
                convolutionEnabled = enabled,
                activeConvolutionId = profileId,
                convolutionWetDry = wetDry
            )
        )
    }

    fun importCustomIR(uri: Uri, fileName: String): Boolean {
        val profile = ConvolutionRepository.importCustomIR(getApplication(), uri, fileName)
        if (profile != null) {
            setConvolution(enabled = true, profileId = profile.id, wetDry = settings.value.convolutionWetDry)
            return true
        }
        return false
    }

    fun startSleepTimer(minutes: Int) {
        SleepTimerManager.startTimer(minutes) {
            toggleMaster(false)
        }
    }

    fun cancelSleepTimer() {
        SleepTimerManager.cancelTimer()
    }

    fun exportFullBackup(uri: Uri): Boolean {
        return BackupManager.exportBackup(getApplication(), uri)
    }

    fun importFullBackup(uri: Uri): Boolean {
        val success = BackupManager.importBackup(getApplication(), uri)
        if (success) {
            PresetRepository.refreshPresets(getApplication())
            controller.reloadFromDisk()
        }
        return success
    }

    fun selectPreset(preset: EQPreset) {
        controller.selectPreset(preset)
        syncVisualizerState()
    }

    fun applyAutoEq(profile: AutoEqProfile) {
        val updatedBands = profile.bands.map { it.copy() }
        pushSettings(
            settings.value.copy(
                currentPresetId = "autoeq_${profile.model}",
                eqMode = EQMode.GRAPHIC_10,
                bands = updatedBands,
                preampGain = profile.preampGain
            )
        )
    }

    fun applyImportedPreset(preset: EQPreset, saveToLibrary: Boolean = false) {
        if (saveToLibrary) {
            val saved = PresetRepository.addCustomPreset(preset, getApplication())
            selectPreset(saved)
        } else {
            selectPreset(preset)
        }
    }

    fun saveCustomPreset(name: String) {
        val newPreset = PresetRepository.saveCustomPreset(name, settings.value, getApplication())
        pushSettings(settings.value.copy(currentPresetId = newPreset.id))
    }

    fun deleteCustomPreset(id: String) {
        PresetRepository.deleteCustomPreset(id, getApplication())
        if (settings.value.currentPresetId == id) {
            resetBands()
        }
    }

    fun bindPresetToCurrentDevice(presetId: String) {
        val dev = currentDevice.value ?: return
        deviceManager.bindPresetToDevice(dev.deviceId, dev.deviceName, dev.deviceType, presetId)
    }

    fun unbindCurrentDevice() {
        val dev = currentDevice.value ?: return
        deviceManager.unbindDevice(dev.deviceId)
    }

    fun bindAppToPreset(packageName: String, appName: String, presetId: String) {
        appProfileManager.addAppProfile(packageName, appName, presetId)
        val preset = PresetRepository.getPresetById(presetId)
        if (preset != null) {
            selectPreset(preset)
        }
    }

    fun updateAppProfile(packageName: String, presetId: String, isEnabled: Boolean) {
        appProfileManager.updateAppProfile(packageName, presetId, isEnabled)
        if (isEnabled) {
            val preset = PresetRepository.getPresetById(presetId)
            if (preset != null) {
                selectPreset(preset)
            }
        }
    }

    fun toggleAppProfile(packageName: String, isEnabled: Boolean) {
        appProfileManager.toggleAppProfile(packageName, isEnabled)
        if (isEnabled) {
            val profile = appProfileManager.profilesList.value.find { it.packageName == packageName }
            if (profile != null && profile.presetId.isNotBlank()) {
                val preset = PresetRepository.getPresetById(profile.presetId)
                if (preset != null) {
                    selectPreset(preset)
                }
            }
        }
    }

    fun removeAppProfile(packageName: String) {
        appProfileManager.removeAppProfile(packageName)
    }

    fun applyHearingAudiogram(audiogram: HearingAudiogram, preset: EQPreset) {
        pushSettings(settings.value.copy(hearingAudiogram = audiogram))
        selectPreset(preset)
    }

    fun resetHearingAudiogram() {
        pushSettings(settings.value.copy(hearingAudiogram = HearingAudiogram()))
    }

    fun refreshPermissions() {
        permissionManager.refreshStatus()
        routingManager.evaluateRoutingMode(settings.value.routingMode, settings.value.globalMixEnabled)
        sessionTracker.scanAudioFlinger()
        syncVisualizerState()
    }

    fun requestShizukuPermission() {
        viewModelScope.launch {
            permissionManager.requestShizukuPermission()
        }
    }

    fun grantDumpViaShizuku() {
        viewModelScope.launch {
            permissionManager.grantDumpPermissionViaShizuku()
            refreshPermissions()
        }
    }

    fun openShizukuOrStore() {
        permissionManager.openShizukuOrStore(getApplication())
    }

    fun openNotificationSettings() {
        permissionManager.openNotificationAccessSettings(getApplication())
    }

    fun openBatteryOptimizationSettings() {
        permissionManager.openBatteryOptimizationSettings(getApplication())
    }

    fun setThemeMode(mode: ThemeMode) {
        ThemeRepository.setThemeMode(mode, getApplication())
    }

    fun setDynamicColor(dynamic: Boolean) {
        ThemeRepository.setUseDynamicColor(dynamic, getApplication())
    }

    fun setSeedColor(seed: Long) {
        ThemeRepository.setSeedColor(seed, getApplication())
    }

    fun setRoutingMode(mode: RoutingMode) {
        pushSettings(settings.value.copy(routingMode = mode))
        routingManager.setMode(mode, settings.value.globalMixEnabled)
    }

    fun setGlobalMixEnabled(enabled: Boolean) {
        pushSettings(settings.value.copy(globalMixEnabled = enabled))
        routingManager.evaluateRoutingMode(settings.value.routingMode, enabled)
    }

    fun toggleVisualizer(enabled: Boolean) {
        pushSettings(settings.value.copy(isVisualizerEnabled = enabled))
    }

    fun toggleLimiter(enabled: Boolean) {
        pushSettings(settings.value.copy(limiterEnabled = enabled))
    }

    fun rescanSessions() {
        sessionTracker.scanAudioFlinger()
    }
}
