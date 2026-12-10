package io.github.appsbys.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.appsbys.calendar.R
import io.github.appsbys.calendar.data.Occurrence
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private sealed interface AgendaRow {
    val date: LocalDate
    val key: String

    data class Month(val month: YearMonth) : AgendaRow {
        override val date: LocalDate get() = month.atDay(1)
        override val key get() = "m$month"
    }

    data class Day(override val date: LocalDate, val events: List<Occurrence>) : AgendaRow {
        override val key get() = "d$date"
    }
}

/** A scrolling list of the days that have events, grouped by month. */
@Composable
fun AgendaView(vm: CalendarViewModel) {
    val base = remember(vm.jumpToken) { vm.anchor }
    val from = base.minusDays(60)
    val to = base.plusDays(366)
    val zone = vm.zone
    val occurrences by produceState<List<Occurrence>?>(null, from, vm.version, vm.hidden) {
        value = vm.occurrences(from, to)
    }
    val list = occurrences ?: return
    val rows = remember(list, vm.today, base) { buildRows(list, from, to, vm.today, zone) }

    key(base) {
        val target = remember(rows) {
            val day = rows.indexOfFirst { it is AgendaRow.Day && !it.date.isBefore(base) }.coerceAtLeast(0)
            if (day > 0 && rows[day - 1] is AgendaRow.Month) day - 1 else day
        }
        val state = rememberLazyListState(initialFirstVisibleItemIndex = target)
        LaunchedEffect(state, rows) {
            snapshotFlow { state.firstVisibleItemIndex }.collect { i -> rows.getOrNull(i)?.let { vm.anchor = it.date } }
        }
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            items(rows, key = { it.key }) { row ->
                when (row) {
                    is AgendaRow.Month -> MonthHeader(row.month)
                    is AgendaRow.Day -> AgendaDay(vm, row, isToday = row.date == vm.today)
                }
            }
        }
    }
}

private fun buildRows(
    list: List<Occurrence>,
    from: LocalDate,
    to: LocalDate,
    today: LocalDate,
    zone: ZoneId,
): List<AgendaRow> {
    val byDay = sortedMapOf<LocalDate, MutableList<Occurrence>>()
    for (o in list) {
        var d = maxOf(o.firstDay(zone), from)
        val last = minOf(o.lastDay(zone), to.minusDays(1))
        while (!d.isAfter(last)) {
            byDay.getOrPut(d) { mutableListOf() } += o
            d = d.plusDays(1)
        }
    }
    if (!today.isBefore(from) && today.isBefore(to)) byDay.getOrPut(today) { mutableListOf() }

    val rows = mutableListOf<AgendaRow>()
    var month: YearMonth? = null
    for ((date, events) in byDay) {
        val m = YearMonth.from(date)
        if (m != month) {
            rows += AgendaRow.Month(m)
            month = m
        }
        rows += AgendaRow.Day(date, events)
    }
    return rows
}

@Composable
private fun MonthHeader(month: YearMonth) {
    val formats = rememberFormats()
    Text(
        month.format(formats.monthYear).replaceFirstChar { it.uppercase() },
        modifier = Modifier.padding(start = 24.dp, top = 28.dp, bottom = 8.dp),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun AgendaDay(vm: CalendarViewModel, row: AgendaRow.Day, isToday: Boolean) {
    val formats = rememberFormats()
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)) {
        Column(
            Modifier
                .width(60.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { vm.openDay(row.date) }
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                row.date.format(formats.weekdayShort).trimEnd('.').uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = if (isToday) colors.primary else colors.onSurfaceVariant,
            )
            Box(
                Modifier
                    .size(36.dp)
                    .background(if (isToday) colors.primary else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    row.date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) colors.onPrimary else colors.onSurface,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (row.events.isEmpty()) {
                Text(
                    stringResource(R.string.nothing_planned),
                    modifier = Modifier.padding(top = 14.dp, start = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            row.events.forEach { o -> AgendaCard(vm, o, row.date) }
        }
    }
}

@Composable
private fun AgendaCard(vm: CalendarViewModel, o: Occurrence, day: LocalDate) {
    val formats = rememberFormats()
    val color = Color(o.color)
    val onColor = contentColorOn(color)
    val zone = vm.zone
    val time = when {
        o.spansDays -> stringResource(R.string.all_day)
        else -> {
            val s = Instant.ofEpochMilli(o.begin).atZone(zone)
            val e = Instant.ofEpochMilli(o.end).atZone(zone)
            val startText = if (s.toLocalDate() == day) formats.time(s.toLocalTime()) else formats.mediumDate(s.toLocalDate()) + ", " + formats.time(s.toLocalTime())
            val endText = if (e.toLocalDate() == day) formats.time(e.toLocalTime()) else formats.mediumDate(e.toLocalDate()) + ", " + formats.time(e.toLocalTime())
            "$startText – $endText"
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(color)
            .clickable { vm.showOccurrence(o) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            o.title.ifBlank { stringResource(R.string.no_title) },
            style = MaterialTheme.typography.titleSmall,
            color = onColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            if (o.location.isBlank()) time else "$time · ${o.location}",
            style = MaterialTheme.typography.bodySmall,
            color = onColor.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
