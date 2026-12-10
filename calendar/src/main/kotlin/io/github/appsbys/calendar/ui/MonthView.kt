package io.github.appsbys.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.appsbys.calendar.R
import io.github.appsbys.calendar.data.Occurrence
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

internal const val CENTER_PAGE = 50_000
internal const val PAGE_COUNT = 100_000

@Composable
fun MonthView(vm: CalendarViewModel) {
    val base = remember { YearMonth.from(vm.today) }
    fun monthOf(page: Int): YearMonth = base.plusMonths((page - CENTER_PAGE).toLong())
    fun pageOf(date: LocalDate) = CENTER_PAGE + ChronoUnit.MONTHS.between(base, YearMonth.from(date)).toInt()

    val pager = rememberPagerState(initialPage = pageOf(vm.anchor)) { PAGE_COUNT }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page ->
            val month = monthOf(page)
            val preferred = month.atDay(minOf(vm.anchor.dayOfMonth, month.lengthOfMonth()))
            vm.onPeriodShown(month.atDay(1), month.plusMonths(1).atDay(1), preferred)
        }
    }
    LaunchedEffect(vm.jumpToken) {
        val target = pageOf(vm.anchor)
        if (pager.currentPage != target) pager.animateScrollToPage(target)
    }
    HorizontalPager(state = pager, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize()) { page ->
        MonthPage(vm, monthOf(page))
    }
}

@Composable
private fun MonthPage(vm: CalendarViewModel, month: YearMonth) {
    val formats = rememberFormats()
    val zone = vm.zone
    val first = month.atDay(1).with(TemporalAdjusters.previousOrSame(vm.firstDayOfWeek))
    val weeks = (ChronoUnit.DAYS.between(first, month.atEndOfMonth()) / 7 + 1).toInt()
    val end = first.plusDays(weeks * 7L)

    val occurrences by produceState<List<Occurrence>>(emptyList(), first, vm.version, vm.hidden) {
        value = vm.occurrences(first, end)
    }
    val byDay = remember(occurrences) {
        val map = HashMap<LocalDate, MutableList<Occurrence>>()
        for (o in occurrences) {
            var d = maxOf(o.firstDay(zone), first)
            val last = minOf(o.lastDay(zone), end.minusDays(1))
            while (!d.isAfter(last)) {
                map.getOrPut(d) { mutableListOf() } += o
                d = d.plusDays(1)
            }
        }
        map
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            repeat(7) { i ->
                val day = first.plusDays(i.toLong())
                Text(
                    day.format(formats.weekdayShort).trimEnd('.').uppercase(),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        for (w in 0 until weeks) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (i in 0 until 7) {
                    val day = first.plusDays(w * 7L + i)
                    DayCell(
                        day = day,
                        inMonth = YearMonth.from(day) == month,
                        isToday = day == vm.today,
                        events = byDay[day].orEmpty(),
                        onClick = { vm.openDay(day) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.DayCell(
    day: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    events: List<Occurrence>,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(1.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(top = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .background(if (isToday) colors.primary else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    isToday -> colors.onPrimary
                    inMonth -> colors.onSurface
                    else -> colors.onSurfaceVariant.copy(alpha = 0.45f)
                },
            )
        }
        Spacer(Modifier.height(3.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val chip = 16.dp
            val gap = 2.dp
            val capacity = ((maxHeight + gap) / (chip + gap)).toInt().coerceAtLeast(0)
            val shown = if (events.size <= capacity) events else events.take((capacity - 1).coerceAtLeast(0))
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                shown.forEach { MonthChip(it, dim = !inMonth, height = chip) }
                if (events.size > shown.size && capacity > 0) {
                    Text(
                        "+${events.size - shown.size}",
                        modifier = Modifier.padding(start = 4.dp),
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** All-day events are filled bars; timed events are a colored dot and the title. */
@Composable
private fun MonthChip(o: Occurrence, dim: Boolean, height: androidx.compose.ui.unit.Dp) {
    val color = Color(o.color).copy(alpha = if (dim) 0.5f else 1f)
    val title = o.title.ifBlank { stringResource(R.string.no_title) }
    if (o.spansDays) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .padding(horizontal = 1.dp)
                .background(color, RoundedCornerShape(4.dp))
                .padding(horizontal = 3.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                title,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                color = contentColorOn(Color(o.color)).copy(alpha = if (dim) 0.7f else 1f),
                maxLines = 1,
                overflow = TextOverflow.Clip,
                softWrap = false,
            )
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .height(height)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).background(color, CircleShape))
            Spacer(Modifier.width(2.dp))
            Text(
                title,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (dim) 0.5f else 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Clip,
                softWrap = false,
            )
        }
    }
}
