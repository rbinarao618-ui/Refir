package com.example.service

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.example.R
import com.example.audio.EffectdroidCoordinator

/**
 * Android Quick Settings Tile allowing 1-tap real-time toggle of all audio effects
 * from the Quick Settings shade while listening to any media app.
 */
@RequiresApi(Build.VERSION_CODES.N)
class EffectdroidTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileUi()
    }

    override fun onClick() {
        super.onClick()
        val coordinator = EffectdroidCoordinator.getInstance(this)
        coordinator.toggleMasterEnabled()
        syncTileUi()
    }

    private fun syncTileUi() {
        val tile = qsTile ?: return
        val state = EffectdroidCoordinator.getInstance(this).effectState.value
        tile.label = getString(R.string.qs_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_fx_tile)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (state.masterEnabled) {
                "${state.activeModuleCount()} FX Active"
            } else {
                "Bypassed"
            }
        }
        tile.contentDescription = if (state.masterEnabled) {
            "Effectdroid active: ${state.activeSummary()}"
        } else {
            "Effectdroid bypassed"
        }
        tile.state = if (state.masterEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
