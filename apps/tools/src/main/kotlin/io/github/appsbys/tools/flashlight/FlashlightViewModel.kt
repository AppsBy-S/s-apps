package io.github.appsbys.tools.flashlight

import android.app.Application
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import io.github.appsbys.tools.ToolsPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class FlashlightState(
    val available: Boolean,
    val on: Boolean = false,
    /** Another app (usually the camera) holds the flash. */
    val busy: Boolean = false,
    val level: Int,
    val maxLevel: Int,
    val tileAdded: Boolean,
)

class FlashlightViewModel(app: Application) : AndroidViewModel(app) {
    val torch = Torch(app)
    private val prefs = ToolsPrefs.of(app)

    private val _state = MutableStateFlow(
        FlashlightState(
            available = torch.cameraId != null,
            level = torch.savedLevel,
            maxLevel = torch.maxLevel,
            tileAdded = prefs.getBoolean(ToolsPrefs.KEY_TILE_ADDED, false),
        ),
    )
    val state: StateFlow<FlashlightState> = _state.asStateFlow()

    // Follows the real torch state, so changes from the tile or the system show up here too.
    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torch.cameraId) _state.update { it.copy(on = enabled, busy = false) }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torch.cameraId) _state.update { it.copy(on = false, busy = true) }
        }
    }

    init {
        if (torch.cameraId != null) torch.register(callback, Handler(Looper.getMainLooper()))
    }

    fun toggle() {
        val ok = if (_state.value.on) torch.turnOff() else torch.turnOn(_state.value.level)
        if (!ok) _state.update { it.copy(busy = true) }
    }

    fun setLevel(level: Int) {
        val clamped = level.coerceIn(1, torch.maxLevel)
        if (clamped == _state.value.level) return
        torch.savedLevel = clamped
        _state.update { it.copy(level = clamped) }
        if (_state.value.on) torch.turnOn(clamped)
    }

    fun onTileAdded() {
        prefs.edit { putBoolean(ToolsPrefs.KEY_TILE_ADDED, true) }
        _state.update { it.copy(tileAdded = true) }
    }

    override fun onCleared() {
        if (torch.cameraId != null) torch.unregister(callback)
    }
}
