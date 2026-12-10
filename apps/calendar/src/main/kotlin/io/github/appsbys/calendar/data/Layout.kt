package io.github.appsbys.calendar.data

/** An item placed side by side with the items it overlaps, as in day and week views. */
data class Placed<T>(val item: T, val start: Int, val end: Int, val column: Int, val columns: Int)

/**
 * Splits items (with start/end in minutes of the day) into groups of overlapping items and
 * gives each item a column, so overlapping events sit next to each other.
 * [minLength] makes very short events count as at least that long, since they are drawn that tall.
 */
fun <T> layoutColumns(items: List<Triple<T, Int, Int>>, minLength: Int = 30): List<Placed<T>> {
    val sorted = items.sortedWith(compareBy<Triple<T, Int, Int>> { it.second }.thenByDescending { it.third })
    val result = mutableListOf<Placed<T>>()
    val group = mutableListOf<Pair<Triple<T, Int, Int>, Int>>()
    val columnEnds = mutableListOf<Int>()
    var groupEnd = Int.MIN_VALUE

    fun flush() {
        val n = columnEnds.size
        group.forEach { (it, col) -> result += Placed(it.first, it.second, it.third, col, n) }
        group.clear()
        columnEnds.clear()
    }

    for (item in sorted) {
        val start = item.second
        val end = maxOf(item.third, start + minLength)
        if (start >= groupEnd) {
            flush()
            groupEnd = Int.MIN_VALUE
        }
        var col = columnEnds.indexOfFirst { it <= start }
        if (col < 0) {
            col = columnEnds.size
            columnEnds += end
        } else {
            columnEnds[col] = end
        }
        group += item to col
        groupEnd = maxOf(groupEnd, end)
    }
    flush()
    return result
}
