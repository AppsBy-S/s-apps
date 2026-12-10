package io.github.appsbys.tools

import android.content.Context
import android.content.SharedPreferences

/** All of the app's small settings live in one SharedPreferences file. */
object ToolsPrefs {
    const val KEY_LAST_TOOL = "last_tool"
    const val KEY_TORCH_LEVEL = "torch_level"
    const val KEY_TILE_ADDED = "tile_added"
    const val KEY_LEVEL_FLAT_X = "level_flat_x"
    const val KEY_LEVEL_FLAT_Y = "level_flat_y"
    const val KEY_LEVEL_EDGE = "level_edge"

    fun of(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("tools", Context.MODE_PRIVATE)
}
