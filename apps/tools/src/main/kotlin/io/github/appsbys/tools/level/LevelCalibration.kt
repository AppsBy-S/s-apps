package io.github.appsbys.tools.level

import android.content.Context
import androidx.core.content.edit
import io.github.appsbys.tools.ToolsPrefs

/** Zero offsets set with "Calibrate", in degrees. */
data class LevelOffsets(val flatX: Float = 0f, val flatY: Float = 0f, val edge: Float = 0f)

class LevelCalibration(context: Context) {
    private val prefs = ToolsPrefs.of(context)

    fun load() = LevelOffsets(
        flatX = prefs.getFloat(ToolsPrefs.KEY_LEVEL_FLAT_X, 0f),
        flatY = prefs.getFloat(ToolsPrefs.KEY_LEVEL_FLAT_Y, 0f),
        edge = prefs.getFloat(ToolsPrefs.KEY_LEVEL_EDGE, 0f),
    )

    fun save(offsets: LevelOffsets) = prefs.edit {
        putFloat(ToolsPrefs.KEY_LEVEL_FLAT_X, offsets.flatX)
        putFloat(ToolsPrefs.KEY_LEVEL_FLAT_Y, offsets.flatY)
        putFloat(ToolsPrefs.KEY_LEVEL_EDGE, offsets.edge)
    }
}
