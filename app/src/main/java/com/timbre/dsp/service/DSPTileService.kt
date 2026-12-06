package com.timbre.dsp.service

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.timbre.dsp.DSPForegroundService
import com.timbre.dsp.DspController
import com.timbre.dsp.R

class DSPTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val enabled = DspController.getInstance(this).settings.value.isEnabled
        updateTileState(enabled)
    }

    override fun onClick() {
        super.onClick()
        val controller = DspController.getInstance(this)
        val newState = !controller.settings.value.isEnabled
        controller.toggleMaster(newState)

        if (newState) {
            val intent = Intent(this, DSPForegroundService::class.java)
            try {
                ContextCompat.startForegroundService(this, intent)
            } catch (_: Throwable) {
            }
        }

        updateTileState(newState)
    }

    private fun updateTileState(enabled: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enabled) getString(R.string.tile_active) else getString(R.string.tile_bypassed)
        }
        tile.updateTile()
    }
}
