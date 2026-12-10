package io.github.appsbys.contacts.ui

import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** "1990-05-17" -> "17 May 1990" (localized); "--05-17" -> "17 May". Unknown formats are shown as is. */
fun formatBirthday(value: String): String {
    runCatching {
        return LocalDate.parse(value).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    }
    runCatching {
        return MonthDay.parse(value).format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))
    }
    return value
}

fun parseBirthday(value: String): LocalDate? = runCatching { LocalDate.parse(value) }.getOrNull()
