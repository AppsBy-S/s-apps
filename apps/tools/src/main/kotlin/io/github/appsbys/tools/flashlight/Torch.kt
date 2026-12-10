package io.github.appsbys.tools.flashlight

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import androidx.core.content.edit
import io.github.appsbys.tools.ToolsPrefs

/**
 * Thin wrapper over the camera torch, shared by the flashlight screen and the Quick Settings tile.
 *
 * Brightness uses the torch strength API (Android 13+) when the flash supports more than one level.
 */
class Torch(context: Context) {
    private val manager: CameraManager = context.applicationContext.getSystemService(CameraManager::class.java)
    private val prefs = ToolsPrefs.of(context)

    /** The camera with a flash unit, preferring the back camera. Null if the device has no flash. */
    val cameraId: String? = runCatching { findFlashCamera() }.getOrNull()

    /** Highest brightness level. 1 means the brightness can't be changed. */
    val maxLevel: Int
    private val defaultLevel: Int

    init {
        var max = 1
        var default = 1
        val id = cameraId
        if (id != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val chars = manager.getCameraCharacteristics(id)
                max = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                default = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: max
            }
        }
        maxLevel = max.coerceAtLeast(1)
        defaultLevel = default.coerceIn(1, maxLevel)
    }

    val hasBrightness: Boolean get() = maxLevel > 1

    /** The brightness the user picked last, used by both the app and the tile. */
    var savedLevel: Int
        get() = prefs.getInt(ToolsPrefs.KEY_TORCH_LEVEL, defaultLevel).coerceIn(1, maxLevel)
        set(value) = prefs.edit { putInt(ToolsPrefs.KEY_TORCH_LEVEL, value.coerceIn(1, maxLevel)) }

    fun percent(level: Int): Int = if (maxLevel <= 1) 100 else (level * 100f / maxLevel).toInt().coerceIn(1, 100)

    /** Turns the torch on at [level]. Returns false if the camera is busy or the call failed. */
    fun turnOn(level: Int = savedLevel): Boolean {
        val id = cameraId ?: return false
        return try {
            if (hasBrightness && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.turnOnTorchWithStrengthLevel(id, level.coerceIn(1, maxLevel))
            } else {
                manager.setTorchMode(id, true)
            }
            true
        } catch (e: CameraAccessException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    fun turnOff(): Boolean {
        val id = cameraId ?: return false
        return try {
            manager.setTorchMode(id, false)
            true
        } catch (e: CameraAccessException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    fun register(callback: CameraManager.TorchCallback, handler: Handler) =
        manager.registerTorchCallback(callback, handler)

    fun unregister(callback: CameraManager.TorchCallback) =
        manager.unregisterTorchCallback(callback)

    private fun findFlashCamera(): String? {
        val withFlash = manager.cameraIdList.filter { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        return withFlash.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: withFlash.firstOrNull()
    }
}
