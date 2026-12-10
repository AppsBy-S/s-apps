package io.github.appsbys.tools.flashlight

import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.appsbys.tools.R

/** Quick Settings tile that toggles the flashlight at the brightness last picked in the app. */
class FlashlightTileService : TileService() {
    private val torch by lazy { Torch(this) }
    private var on = false
    private var busy = false
    private var listening = false

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != torch.cameraId) return
            on = enabled
            busy = false
            refresh()
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId != torch.cameraId) return
            on = false
            busy = true
            refresh()
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        if (torch.cameraId != null && !listening) {
            torch.register(callback, Handler(Looper.getMainLooper()))
            listening = true
        }
        refresh()
    }

    override fun onStopListening() {
        if (listening) {
            torch.unregister(callback)
            listening = false
        }
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (torch.cameraId == null || busy) return
        if (on) torch.turnOff() else torch.turnOn()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        tile.state = when {
            torch.cameraId == null || busy -> Tile.STATE_UNAVAILABLE
            on -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.subtitle = when {
            on && torch.hasBrightness -> getString(R.string.percent, torch.percent(torch.savedLevel))
            on -> getString(R.string.flashlight_on)
            else -> getString(R.string.flashlight_off)
        }
        tile.updateTile()
    }
}
