package com.timbre.dsp.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.timbre.dsp.model.DeviceProfile
import com.timbre.dsp.model.OutputDeviceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class DeviceProfileManager private constructor(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("timbre_device_profiles_prefs", Context.MODE_PRIVATE)
    private val audioManager = context.getSystemService(AudioManager::class.java)

    private val deviceProfiles = ConcurrentHashMap<String, DeviceProfile>()
    private val _currentDevice = MutableStateFlow<DeviceProfile?>(null)
    val currentDevice: StateFlow<DeviceProfile?> = _currentDevice.asStateFlow()

    private var lastHandledDeviceId: String? = null
    private var onDeviceProfileChangeListener: ((presetId: String) -> Unit)? = null

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            detectCurrentOutputDevice()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            detectCurrentOutputDevice()
        }
    }

    init {
        loadProfiles()
        try {
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, null)
            detectCurrentOutputDevice()
        } catch (e: Throwable) {
            Log.e(TAG, "Failed registering audio device callback", e)
        }
    }

    fun reloadProfiles() {
        deviceProfiles.clear()
        loadProfiles()
        detectCurrentOutputDevice()
    }

    private fun loadProfiles() {
        val savedJson = prefs.getString(KEY_DEVICE_PROFILES_JSON, null) ?: return
        try {
            val array = JSONArray(savedJson)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.getString("deviceId")
                val name = obj.getString("deviceName")
                val typeStr = obj.getString("deviceType")
                val presetId = obj.getString("presetId")
                val isEnabled = obj.optBoolean("isEnabled", true)
                val type = try { OutputDeviceType.valueOf(typeStr) } catch (e: Exception) { OutputDeviceType.OTHER }
                deviceProfiles[id] = DeviceProfile(id, name, type, presetId, isEnabled)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed loading device profiles", e)
        }
    }

    private fun saveProfiles() {
        try {
            val array = JSONArray()
            for (profile in deviceProfiles.values) {
                val obj = JSONObject().apply {
                    put("deviceId", profile.deviceId)
                    put("deviceName", profile.deviceName)
                    put("deviceType", profile.deviceType.name)
                    put("presetId", profile.presetId)
                    put("isEnabled", profile.isEnabled)
                }
                array.put(obj)
            }
            prefs.edit().putString(KEY_DEVICE_PROFILES_JSON, array.toString()).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving device profiles", e)
        }
    }

    fun setOnProfileChangeListener(listener: (presetId: String) -> Unit) {
        this.onDeviceProfileChangeListener = listener
    }

    fun bindPresetToDevice(deviceId: String, deviceName: String, type: OutputDeviceType, presetId: String) {
        val profile = DeviceProfile(deviceId, deviceName, type, presetId, isEnabled = true)
        deviceProfiles[deviceId] = profile
        if (_currentDevice.value?.deviceId == deviceId) {
            _currentDevice.value = profile
        }
        saveProfiles()
        Log.i(TAG, "Bound preset '$presetId' to device '$deviceName' ($deviceId)")
    }

    fun unbindDevice(deviceId: String) {
        val removed = deviceProfiles.remove(deviceId)
        val current = _currentDevice.value
        if (current?.deviceId == deviceId) {
            _currentDevice.value = current.copy(presetId = "", isEnabled = false)
        }
        if (removed != null) {
            saveProfiles()
            Log.i(TAG, "Unbound preset from device '${removed.deviceName}' ($deviceId)")
        }
    }

    fun detectCurrentOutputDevice() {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: return
        var selectedInfo: AudioDeviceInfo? = null

        val priorityOrder = buildList {
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AudioDeviceInfo.TYPE_BLE_HEADSET)
                add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
            }
            add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
            add(AudioDeviceInfo.TYPE_USB_DEVICE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(AudioDeviceInfo.TYPE_USB_HEADSET)
            }
            add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
            add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
            add(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        }

        for (targetType in priorityOrder) {
            val match = devices.firstOrNull { it.type == targetType }
            if (match != null) {
                selectedInfo = match
                break
            }
        }

        if (selectedInfo == null) {
            selectedInfo = devices.firstOrNull()
        }

        if (selectedInfo != null) {
            val (devType, name) = resolveDeviceInfo(selectedInfo)
            val devId = "${devType.name}_${name.trim().replace(" ", "_")}"
            val existing = deviceProfiles[devId] ?: DeviceProfile(
                deviceId = devId,
                deviceName = name,
                deviceType = devType,
                presetId = ""
            )
            _currentDevice.value = existing

            val deviceChanged = (lastHandledDeviceId != devId)
            lastHandledDeviceId = devId

            Log.i(TAG, "Active audio output device: $name (${devType.name}) [changed=$deviceChanged]")

            if (deviceChanged && existing.isEnabled && existing.presetId.isNotBlank()) {
                Log.i(TAG, "Auto-switching to bound preset: ${existing.presetId} for device $name")
                onDeviceProfileChangeListener?.invoke(existing.presetId)
            }
        }
    }

    private fun resolveDeviceInfo(info: AudioDeviceInfo): Pair<OutputDeviceType, String> {
        val rawName = if (info.productName.isNotBlank()) info.productName.toString().trim() else ""
        val isBle = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (info.type == AudioDeviceInfo.TYPE_BLE_HEADSET || info.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        val type = when {
            isBle -> OutputDeviceType.BLUETOOTH
            info.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || info.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> OutputDeviceType.BLUETOOTH
            info.type == AudioDeviceInfo.TYPE_USB_DEVICE || info.type == AudioDeviceInfo.TYPE_USB_HEADSET -> OutputDeviceType.USB
            info.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET -> OutputDeviceType.WIRED
            info.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputDeviceType.SPEAKER
            else -> OutputDeviceType.OTHER
        }

        val name = when (type) {
            OutputDeviceType.SPEAKER -> {
                if (rawName.isBlank() || rawName.equals(Build.MODEL, ignoreCase = true) || rawName.equals(Build.PRODUCT, ignoreCase = true) || rawName.startsWith("SM-", ignoreCase = true)) {
                    "Built-in Speaker (${Build.MODEL})"
                } else {
                    rawName
                }
            }
            OutputDeviceType.WIRED -> {
                if (rawName.isBlank() || rawName.equals(Build.MODEL, ignoreCase = true) || rawName.startsWith("SM-", ignoreCase = true)) {
                    "Wired Headphones"
                } else {
                    rawName
                }
            }
            OutputDeviceType.USB -> {
                if (rawName.isBlank() || rawName.equals(Build.MODEL, ignoreCase = true)) {
                    "USB Audio DAC"
                } else {
                    rawName
                }
            }
            OutputDeviceType.BLUETOOTH -> {
                if (rawName.isBlank()) "Bluetooth Audio" else rawName
            }
            OutputDeviceType.OTHER -> if (rawName.isBlank()) "External Output" else rawName
        }

        return Pair(type, name)
    }

    companion object {
        private const val TAG = "DeviceProfileManager"
        private const val KEY_DEVICE_PROFILES_JSON = "key_device_profiles_json"

        @Volatile
        private var instance: DeviceProfileManager? = null

        fun getInstance(context: Context): DeviceProfileManager {
            return instance ?: synchronized(this) {
                instance ?: DeviceProfileManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
