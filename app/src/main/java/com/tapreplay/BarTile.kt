package com.tapreplay

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** The tile in the panel you swipe down from the status bar: shows or hides the floating bar. */
class BarTile : TileService() {
    override fun onStartListening() {
        val tile = qsTile ?: return
        tile.state = if (RecorderService.instance?.barShown == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        val service = RecorderService.instance
        if (service == null) openApp() else service.toggleBar()
        onStartListening()
    }

    /** The accessibility service is off, and the app explains how to turn it on. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        /** Makes the system ask the tile to redraw itself. */
        fun refresh(context: Context) =
            requestListeningState(context, ComponentName(context, BarTile::class.java))
    }
}
