package com.timbre.dsp.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.timbre.dsp.model.DSPSettings
import com.timbre.dsp.model.EQBand
import com.timbre.dsp.model.EQMode
import com.timbre.dsp.model.FilterType
import com.timbre.dsp.model.HearingAudiogram
import com.timbre.dsp.model.RoutingMode
import com.timbre.dsp.model.TargetCurve
import org.json.JSONObject

object SettingsRepository {

    private const val TAG = "SettingsRepository"
    private const val PREFS_NAME = "timbre_dsp_settings_prefs"
    private const val KEY_SETTINGS_JSON = "key_dsp_settings_json"

    fun loadSettings(context: Context): DSPSettings {
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_SETTINGS_JSON, null) ?: return DSPSettings()
        return parseFromJsonString(jsonStr)
    }

    fun parseFromJsonString(jsonStr: String): DSPSettings {
        return try {
            val obj = JsonParser.parseString(jsonStr).asJsonObject
            val isEnabled = obj.optBoolean("isEnabled", true)
            val rawRouting = obj.optString("routingMode", "AUTO")
            val routingMode = try {
                val parsed = RoutingMode.valueOf(rawRouting)
                if (parsed == RoutingMode.ROOT) RoutingMode.AUTO else parsed
            } catch (_: Exception) {
                RoutingMode.AUTO
            }
            val globalMixEnabled = obj.optBoolean("globalMixEnabled", false)
            val eqMode = try {
                EQMode.valueOf(obj.optString("eqMode", "GRAPHIC_10"))
            } catch (_: Exception) {
                EQMode.GRAPHIC_10
            }
            val currentPresetId = obj.optString("currentPresetId", "flat")
            val preampGain = obj.optFloat("preampGain", 0f)
            val autoPreampEnabled = obj.optBoolean("autoPreampEnabled", false)
            val targetCurve = try {
                TargetCurve.valueOf(obj.optString("targetCurve", "NONE"))
            } catch (_: Exception) {
                TargetCurve.NONE
            }

            val bands = mutableListOf<EQBand>()
            val bandsArray = obj.optJsonArray("bands")
            if (bandsArray != null && bandsArray.size() > 0) {
                for (i in 0 until bandsArray.size()) {
                    val bObj = bandsArray.get(i).asJsonObject
                    bands.add(
                        EQBand(
                            index = bObj.optInt("index", i),
                            frequency = bObj.optFloat("frequency", 1000f),
                            gain = bObj.optFloat("gain", 0f),
                            q = bObj.optFloat("q", 1.414f),
                            type = try {
                                FilterType.valueOf(bObj.optString("type", "PEAK"))
                            } catch (_: Exception) {
                                FilterType.PEAK
                            },
                            enabled = bObj.optBoolean("enabled", true)
                        )
                    )
                }
            } else {
                bands.addAll(DSPSettings.default10Bands())
            }

            val bassBoostEnabled = obj.optBoolean("bassBoostEnabled", false)
            val bassBoostGain = obj.optFloat("bassBoostGain", 0f)
            val bassBoostCutoffFreq = obj.optFloat("bassBoostCutoffFreq", 80f)

            val virtualizerEnabled = obj.optBoolean("virtualizerEnabled", false)
            val virtualizerStrength = obj.optFloat("virtualizerStrength", 0f)

            val crossfeedEnabled = obj.optBoolean("crossfeedEnabled", false)
            val crossfeedStrength = obj.optFloat("crossfeedStrength", 0.5f)

            val clarityEnabled = obj.optBoolean("clarityEnabled", false)
            val clarityGain = obj.optFloat("clarityGain", 0f)

            val convolutionEnabled = obj.optBoolean("convolutionEnabled", false)
            val convolutionWetDry = obj.optFloat("convolutionWetDry", 0.5f)
            val activeConvolutionId = obj.optString("activeConvolutionId", "studio_room")

            val limiterEnabled = obj.optBoolean("limiterEnabled", true)
            val channelBalance = obj.optFloat("channelBalance", 0f)
            val isMono = obj.optBoolean("isMono", false)
            val isVisualizerEnabled = obj.optBoolean("isVisualizerEnabled", true)

            val hearingAudiogram = parseAudiogram(obj.optJsonObject("hearingAudiogram"))

            DSPSettings(
                isEnabled = isEnabled,
                routingMode = routingMode,
                globalMixEnabled = globalMixEnabled,
                eqMode = eqMode,
                currentPresetId = currentPresetId,
                preampGain = preampGain,
                autoPreampEnabled = autoPreampEnabled,
                targetCurve = targetCurve,
                bands = bands,
                bassBoostEnabled = bassBoostEnabled,
                bassBoostGain = bassBoostGain,
                bassBoostCutoffFreq = bassBoostCutoffFreq,
                virtualizerEnabled = virtualizerEnabled,
                virtualizerStrength = virtualizerStrength,
                crossfeedEnabled = crossfeedEnabled,
                crossfeedStrength = crossfeedStrength,
                clarityEnabled = clarityEnabled,
                clarityGain = clarityGain,
                convolutionEnabled = convolutionEnabled,
                convolutionWetDry = convolutionWetDry,
                activeConvolutionId = activeConvolutionId,
                limiterEnabled = limiterEnabled,
                channelBalance = channelBalance,
                isMono = isMono,
                isVisualizerEnabled = isVisualizerEnabled,
                hearingAudiogram = hearingAudiogram
            )
        } catch (e: Throwable) {
            try {
                Log.e(TAG, "Failed parsing saved DSPSettings", e)
            } catch (_: Throwable) {
            }
            DSPSettings()
        }
    }

    fun toJsonString(settings: DSPSettings): String {
        val obj = JsonObject().apply {
            addProperty("isEnabled", settings.isEnabled)
            addProperty("routingMode", settings.routingMode.name)
            addProperty("globalMixEnabled", settings.globalMixEnabled)
            addProperty("eqMode", settings.eqMode.name)
            addProperty("currentPresetId", settings.currentPresetId)
            addProperty("preampGain", settings.preampGain)
            addProperty("autoPreampEnabled", settings.autoPreampEnabled)
            addProperty("targetCurve", settings.targetCurve.name)

            val bandsArray = JsonArray()
            for (band in settings.bands) {
                bandsArray.add(JsonObject().apply {
                    addProperty("index", band.index)
                    addProperty("frequency", band.frequency)
                    addProperty("gain", band.gain)
                    addProperty("q", band.q)
                    addProperty("type", band.type.name)
                    addProperty("enabled", band.enabled)
                })
            }
            add("bands", bandsArray)

            addProperty("bassBoostEnabled", settings.bassBoostEnabled)
            addProperty("bassBoostGain", settings.bassBoostGain)
            addProperty("bassBoostCutoffFreq", settings.bassBoostCutoffFreq)

            addProperty("virtualizerEnabled", settings.virtualizerEnabled)
            addProperty("virtualizerStrength", settings.virtualizerStrength)

            addProperty("crossfeedEnabled", settings.crossfeedEnabled)
            addProperty("crossfeedStrength", settings.crossfeedStrength)

            addProperty("clarityEnabled", settings.clarityEnabled)
            addProperty("clarityGain", settings.clarityGain)

            addProperty("convolutionEnabled", settings.convolutionEnabled)
            addProperty("convolutionWetDry", settings.convolutionWetDry)
            addProperty("activeConvolutionId", settings.activeConvolutionId)

            addProperty("limiterEnabled", settings.limiterEnabled)
            addProperty("channelBalance", settings.channelBalance)
            addProperty("isMono", settings.isMono)
            addProperty("isVisualizerEnabled", settings.isVisualizerEnabled)

            add("hearingAudiogram", JsonObject().apply {
                addProperty("isCalibrated", settings.hearingAudiogram.isCalibrated)
                add("leftOffsets", JsonObject().apply {
                    settings.hearingAudiogram.leftOffsets.forEach { (freq, gain) ->
                        addProperty(freq.toString(), gain)
                    }
                })
                add("rightOffsets", JsonObject().apply {
                    settings.hearingAudiogram.rightOffsets.forEach { (freq, gain) ->
                        addProperty(freq.toString(), gain)
                    }
                })
            })
        }
        return obj.toString()
    }

    fun toJsonObject(settings: DSPSettings): JSONObject {
        return JSONObject(toJsonString(settings))
    }

    private fun parseAudiogram(obj: JsonObject?): HearingAudiogram {
        if (obj == null) return HearingAudiogram()
        val isCalibrated = obj.optBoolean("isCalibrated", false)
        val leftMap = mutableMapOf<Int, Float>()
        val rightMap = mutableMapOf<Int, Float>()

        obj.optJsonObject("leftOffsets")?.entrySet()?.forEach { (key, value) ->
            key.toIntOrNull()?.let { freq ->
                if (value.isJsonPrimitive) leftMap[freq] = value.asFloat
            }
        }
        obj.optJsonObject("rightOffsets")?.entrySet()?.forEach { (key, value) ->
            key.toIntOrNull()?.let { freq ->
                if (value.isJsonPrimitive) rightMap[freq] = value.asFloat
            }
        }
        return HearingAudiogram(leftMap, rightMap, isCalibrated)
    }

    fun saveSettings(context: Context, settings: DSPSettings) {
        try {
            val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_SETTINGS_JSON, toJsonString(settings)).apply()
        } catch (e: Throwable) {
            Log.e(TAG, "Failed saving DSPSettings", e)
        }
    }

    private fun JsonObject.optBoolean(key: String, default: Boolean): Boolean =
        get(key)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: default

    private fun JsonObject.optString(key: String, default: String): String =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString ?: default

    private fun JsonObject.optFloat(key: String, default: Float): Float =
        get(key)?.takeIf { it.isJsonPrimitive }?.asFloat ?: default

    private fun JsonObject.optInt(key: String, default: Int): Int =
        get(key)?.takeIf { it.isJsonPrimitive }?.asInt ?: default

    private fun JsonObject.optJsonArray(key: String): JsonArray? =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonObject.optJsonObject(key: String): JsonObject? =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject
}
