package com.timbre.dsp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.timbre.dsp.audio.AudioEffectManager
import com.timbre.dsp.audio.AudioSessionTracker
import com.timbre.dsp.data.PresetRepository

class DSPForegroundService : Service() {

    private val channelId = "timbre_dsp_service_channel"

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        DspController.getInstance(this)
        AudioSessionTracker.getInstance(this).scanAudioFlinger()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = DspController.getInstance(this)

        when (intent?.action) {
            ACTION_TOGGLE_DSP -> {
                val isEnabled = intent.getBooleanExtra(EXTRA_DSP_STATE, !controller.settings.value.isEnabled)
                controller.toggleMaster(isEnabled, notifyService = false)
            }
            ACTION_NEXT_PRESET -> {
                controller.cyclePreset(+1, notifyService = false)
            }
            ACTION_PREV_PRESET -> {
                controller.cyclePreset(-1, notifyService = false)
            }
        }

        val current = controller.settings.value

        val mainIntent = Intent(this, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingMainIntent = PendingIntent.getActivity(
            this,
            0,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = Intent(this, DSPForegroundService::class.java).apply {
            action = ACTION_PREV_PRESET
        }
        val pendingPrevIntent = PendingIntent.getService(
            this,
            1,
            prevIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, DSPForegroundService::class.java).apply {
            action = ACTION_TOGGLE_DSP
            putExtra(EXTRA_DSP_STATE, !current.isEnabled)
        }
        val pendingToggleIntent = PendingIntent.getService(
            this,
            2,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextIntent = Intent(this, DSPForegroundService::class.java).apply {
            action = ACTION_NEXT_PRESET
        }
        val pendingNextIntent = PendingIntent.getService(
            this,
            3,
            nextIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val activePreset = PresetRepository.getPresetById(current.currentPresetId)?.name ?: "Custom"
        val toggleTitle = if (current.isEnabled) getString(R.string.notif_action_bypass) else getString(R.string.notif_action_enable)
        val statusText = if (current.isEnabled) {
            getString(R.string.notif_status_active, activePreset)
        } else {
            getString(R.string.notif_status_bypassed)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_stat_timbre)
            .setContentIntent(pendingMainIntent)
            .addAction(android.R.drawable.ic_media_previous, getString(R.string.notif_action_prev), pendingPrevIntent)
            .addAction(
                if (current.isEnabled) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                toggleTitle,
                pendingToggleIntent
            )
            .addAction(android.R.drawable.ic_media_next, getString(R.string.notif_action_next), pendingNextIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(NOTIFICATION_ID, notification)

        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
        DSPEngine.stop()
        AudioEffectManager.getInstance(this).releaseAll()
    }

    override fun onBind(intent: Intent): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                channelId,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(serviceChannel)
        }
    }

    companion object {
        const val NOTIFICATION_ID = 101
        const val ACTION_TOGGLE_DSP = "com.timbre.dsp.ACTION_TOGGLE_DSP"
        const val ACTION_NEXT_PRESET = "com.timbre.dsp.ACTION_NEXT_PRESET"
        const val ACTION_PREV_PRESET = "com.timbre.dsp.ACTION_PREV_PRESET"
        const val ACTION_REFRESH_NOTIFICATION = "com.timbre.dsp.ACTION_REFRESH_NOTIFICATION"
        const val EXTRA_DSP_STATE = "extra_dsp_state"

        @Volatile
        var isRunning: Boolean = false
    }
}
