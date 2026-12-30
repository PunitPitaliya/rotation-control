package com.rotationcontrol.app.service

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.rotationcontrol.app.R
import com.rotationcontrol.app.data.RotationPrefs

/**
 * Android Quick Settings tile allowing one-tap toggle of Rotation Control
 * straight from the notification shade.
 */
class RotationTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = RotationPrefs(this)
        if (prefs.serviceEnabled) {
            RotationService.stop(this)
            prefs.serviceEnabled = false
        } else {
            prefs.serviceEnabled = true
            RotationService.start(this)
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val prefs = RotationPrefs(this)
        val enabled = prefs.serviceEnabled
        val mode = prefs.selectedMode

        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.icon = Icon.createWithResource(
            this,
            if (enabled) mode.iconRes else R.drawable.ic_tile_rotate
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enabled) {
                getString(mode.shortLabelRes)
            } else {
                getString(R.string.tile_subtitle_off)
            }
        }
        tile.updateTile()
    }
}
