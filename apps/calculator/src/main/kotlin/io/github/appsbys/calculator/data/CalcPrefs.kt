package io.github.appsbys.calculator.data

import android.content.Context
import io.github.appsbys.calculator.engine.AngleUnit
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(val expression: String, val result: String, val timestamp: Long)

/** Settings and history, kept in SharedPreferences. Small enough not to need a database. */
class CalcPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("calculator", Context.MODE_PRIVATE)

    var angleUnit: AngleUnit
        get() = if (prefs.getBoolean(KEY_DEGREES, true)) AngleUnit.Degrees else AngleUnit.Radians
        set(value) = prefs.edit().putBoolean(KEY_DEGREES, value == AngleUnit.Degrees).apply()

    var scientificOpen: Boolean
        get() = prefs.getBoolean(KEY_SCIENTIFIC, false)
        set(value) = prefs.edit().putBoolean(KEY_SCIENTIFIC, value).apply()

    fun loadHistory(): List<HistoryEntry> {
        val json = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                HistoryEntry(o.getString("e"), o.getString("r"), o.getLong("t"))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveHistory(entries: List<HistoryEntry>) {
        val array = JSONArray()
        entries.take(MAX_HISTORY).forEach {
            array.put(JSONObject().put("e", it.expression).put("r", it.result).put("t", it.timestamp))
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    companion object {
        const val MAX_HISTORY = 100
        private const val KEY_DEGREES = "degrees"
        private const val KEY_SCIENTIFIC = "scientific_open"
        private const val KEY_HISTORY = "history"
    }
}
