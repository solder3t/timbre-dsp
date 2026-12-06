package com.timbre.dsp.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.timbre.dsp.model.PermissionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class PermissionManager(private val context: Context) {

    private val _status = MutableStateFlow(PermissionStatus())
    val status: StateFlow<PermissionStatus> = _status.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        refreshStatus()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            Log.i(TAG, "Shizuku permission result: granted=$granted")
            if (granted) {
                scope.launch {
                    grantDumpPermissionViaShizuku()
                    refreshStatus()
                }
            } else {
                refreshStatus()
            }
        }
    }

    init {
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to register Shizuku listeners", e)
        }
        refreshStatus()
    }

    fun refreshStatus() {
        scope.launch {
            val shizukuInstalled = isPackageInstalled(SHIZUKU_PACKAGE)
            val shizukuRunning = isShizukuAvailable()
            val shizukuGranted = if (shizukuRunning) {
                try {
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                } catch (e: Throwable) {
                    false
                }
            } else false

            val dumpGranted = context.checkPermission(
                Manifest.permission.DUMP,
                Process.myPid(),
                Process.myUid()
            ) == PackageManager.PERMISSION_GRANTED

            val notifAccess = isNotificationListenerEnabled()
            val batteryIgnored = isBatteryOptimizationIgnored()
            val postNotifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

            val recordAudioGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            _status.value = PermissionStatus(
                isShizukuInstalled = shizukuInstalled,
                isShizukuRunning = shizukuRunning,
                hasShizukuPermission = shizukuGranted,
                hasDumpPermission = dumpGranted,
                hasNotificationAccess = notifAccess,
                isBatteryOptimizationIgnored = batteryIgnored,
                hasPostNotificationPermission = postNotifGranted,
                hasRecordAudioPermission = recordAudioGranted
            )
        }
    }

    fun requestShizukuPermission() {
        try {
            if (!isShizukuAvailable()) {
                openShizukuOrStore(context)
                return
            }
            if (Shizuku.getVersion() < 11) {
                Log.w(TAG, "Shizuku version is older than 11")
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                scope.launch {
                    grantDumpPermissionViaShizuku()
                    refreshStatus()
                }
            } else {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error requesting Shizuku permission", e)
        }
    }

    suspend fun grantDumpPermissionViaShizuku(): Boolean = withContext(Dispatchers.IO) {
        if (!isShizukuAvailable() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return@withContext false
        }
        try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true

            val cmd = arrayOf("pm", "grant", context.packageName, Manifest.permission.DUMP)
            val process = method.invoke(null, cmd, null, null) as? java.lang.Process
            val exitCode = process?.waitFor() ?: -1
            Log.i(TAG, "Granted DUMP via Shizuku: exitCode=$exitCode")
            refreshStatus()
            exitCode == 0
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to grant DUMP via Shizuku", e)
            false
        }
    }

    fun openShizukuOrStore(context: Context) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        } else {
            val storeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            try {
                context.startActivity(storeIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Could not open Shizuku Play Store listing", e)
            }
        }
    }

    fun openNotificationAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Could not open notification listener settings", e)
        }
    }

    /**
     * Opens system battery optimization settings in a Google Play policy-compliant way
     * without requesting the restricted REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission.
     */
    fun openBatteryOptimizationSettings(context: Context) {
        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val batteryListIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(batteryListIntent)
        } catch (e: Exception) {
            try {
                context.startActivity(appDetailsIntent)
            } catch (ignored: Exception) {
            }
        }
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun isShizukuAvailable(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (e: Throwable) {
            false
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val listeners = NotificationManagerCompat.getEnabledListenerPackages(context)
        return listeners.contains(context.packageName)
    }

    private fun isBatteryOptimizationIgnored(): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    companion object {
        private const val TAG = "PermissionManager"
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val SHIZUKU_PERMISSION_REQUEST_CODE = 4201
        const val ADB_DUMP_COMMAND = "adb shell pm grant com.timbre.dsp android.permission.DUMP"
    }
}
