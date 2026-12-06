package com.timbre.dsp

import android.content.Context
import android.util.Log
import com.timbre.dsp.model.RoutingMode
import com.timbre.dsp.permission.PermissionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RoutingStatus(
    val selectedMode: RoutingMode = RoutingMode.AUTO,
    val effectiveMode: RoutingMode = RoutingMode.STANDALONE,
    val statusDescription: String = "Initializing",
    val isOperational: Boolean = false
)

class RoutingManager(context: Context, private val permissionManager: PermissionManager = PermissionManager(context)) {

    private val _status = MutableStateFlow(RoutingStatus())
    val status: StateFlow<RoutingStatus> = _status.asStateFlow()

    fun initialize(desiredMode: RoutingMode = RoutingMode.AUTO, globalMixEnabled: Boolean = false) {
        permissionManager.refreshStatus()
        evaluateRoutingMode(desiredMode, globalMixEnabled)
    }

    fun setMode(mode: RoutingMode, globalMixEnabled: Boolean = false) {
        evaluateRoutingMode(mode, globalMixEnabled)
    }

    fun evaluateRoutingMode(desiredMode: RoutingMode, globalMixEnabled: Boolean = false) {
        val perm = permissionManager.status.value
        val normalizedDesired = if (desiredMode == RoutingMode.ROOT) RoutingMode.AUTO else desiredMode

        val effective = when (normalizedDesired) {
            RoutingMode.AUTO -> {
                when {
                    perm.hasShizukuPermission || perm.hasDumpPermission -> RoutingMode.SHIZUKU
                    perm.hasNotificationAccess || globalMixEnabled -> RoutingMode.BROADCAST
                    else -> RoutingMode.STANDALONE
                }
            }
            RoutingMode.SHIZUKU -> if (perm.hasShizukuPermission || perm.hasDumpPermission) RoutingMode.SHIZUKU else RoutingMode.STANDALONE
            RoutingMode.BROADCAST -> RoutingMode.BROADCAST
            RoutingMode.STANDALONE, RoutingMode.ROOT -> RoutingMode.STANDALONE
        }

        val desc = when (effective) {
            RoutingMode.SHIZUKU -> "Shizuku / DUMP Active: System Audio Session Interception Ready"
            RoutingMode.BROADCAST -> if (globalMixEnabled) {
                "Session Broadcast + Global Output Mix Active"
            } else {
                "Session Broadcast Mode: Auto-attaches to compatible media players"
            }
            RoutingMode.STANDALONE -> "Standard Session Mode: Listening for compatible audio players & In-App Studio"
            RoutingMode.AUTO, RoutingMode.ROOT -> "Auto Routing"
        }

        _status.value = RoutingStatus(
            selectedMode = normalizedDesired,
            effectiveMode = effective,
            statusDescription = desc,
            isOperational = effective != RoutingMode.STANDALONE
        )

        Log.i(TAG, "Routing configured: selected=$normalizedDesired, effective=$effective")
    }

    companion object {
        private const val TAG = "RoutingManager"
    }
}
