package io.github.appsbys.calendar.data

import android.content.Context

/** Small settings kept in SharedPreferences. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("calendar", Context.MODE_PRIVATE)

    var mode: String?
        get() = sp.getString("mode", null)
        set(value) = sp.edit().putString("mode", value).apply()

    /** Calendars the user switched off in the drawer. */
    var hidden: Set<Long>
        get() = sp.getStringSet("hidden", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        set(value) = sp.edit().putStringSet("hidden", value.map { it.toString() }.toSet()).apply()

    var lastCalendar: Long
        get() = sp.getLong("lastCalendar", -1)
        set(value) = sp.edit().putLong("lastCalendar", value).apply()

    var createdDefault: Boolean
        get() = sp.getBoolean("createdDefault", false)
        set(value) = sp.edit().putBoolean("createdDefault", value).apply()
}
