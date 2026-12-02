package com.jarvis.app
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class JarvisTile : TileService() {
  override fun onStartListening() { qsTile?.let { it.state = if (JarvisService.running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; it.updateTile() } }
  override fun onClick() {
    val i = Intent(this, JarvisService::class.java)
    if (JarvisService.running) { stopService(i); JarvisService.running = false } else startForegroundService(i)
    onStartListening()
  }
}
