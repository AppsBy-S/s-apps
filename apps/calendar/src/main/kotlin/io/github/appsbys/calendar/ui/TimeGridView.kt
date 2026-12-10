package io.github.appsbys.calendar.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.appsbys.calendar.R
import io.github.appsbys.calendar.data.Occurrence
import io.github.appsbys.calendar.data.layoutColumns
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private val HourHeight = 60.dp
private val Gutter = 52.dp

/** Day view ([dayCount] = 1) or week view ([dayCount] = 7): a vertical timeline per day. */
@Composable
fun TimeGridView(vm: CalendarViewModel, dayCount: Int) {
    val base = remember(dayCount) {
        if (dayCount == 7) vm.today.with(TemporalAdjusters.previousOrSame(vm.firstDayOfWeek)) else vm.today
    }
    fun startOf(page: Int): LocalDate = base.plusDays((page - CENTER_PAGE).toLong() * dayCount)
    fun pageOf(date: LocalDate) = CENTER_PAGE + Math.floorDiv(ChronoUnit.DAYS.between(base, date), dayCount.toLong()).toInt()

    val pager = rememberPagerState(initialPage = pageOf(vm.anchor)) { PAGE_COUNT }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page ->
            val start = startOf(page)
            vm.onPeriodShown(start, start.plusDays(dayCount.toLong()))
        }
    }
    LaunchedEffect(vm.jumpToken) {
        val target = pageOf(vm.anchor)
        if (pager.currentPage != target) pager.animateScrollToPage(target)
    }
    HorizontalPager(state = pager, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize()) { page ->
        TimeGridPage(vm, startOf(page), dayCount, isCurrent = page == pager.currentPage)
    }
}

@Composable
private fun TimeGridPage(vm: CalendarViewModel, start: LocalDate, dayCount: Int, isCurrent: Boolean) {
    val zone = vm.zone
    val days = remember(start, dayCount) { List(dayCount) { start.plusDays(it.toLong()) } }
    val end = start.plusDays(dayCount.toLong())
    val occurrences by produceState<List<Occurrence>>(emptyList(), start, dayCount, vm.version, vm.hidden) {
        value = vm.occurrences(start, end)
    }
    val lane = remember(occurrences, days) { days.map { d -> occurrences.filter { it.spansDays && it.covers(d, zone) } } }
    val timed = remember(occurrences, days) { days.map { d -> occurrences.filter { !it.spansDays && it.covers(d, zone) } } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = Gutter, top = 4.dp, bottom = 6.dp)) {
            days.forEach { day ->
                DayHeader(day, day == vm.today, wide = dayCount == 1, onClick = { if (dayCount > 1) vm.openDay(day) })
            }
        }
        if (lane.any { it.isNotEmpty() }) AllDayLane(vm, lane)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        val density = LocalDensity.current
        val hourPx = with(density) { HourHeight.toPx() }
        val scroll = rememberScrollState(if (vm.gridScroll >= 0) vm.gridScroll else (hourPx * 7.5f).toInt())
        // The page on screen publishes its scroll; the neighbours follow it, so swiping keeps the same hours.
        LaunchedEffect(scroll, isCurrent) {
            if (isCurrent) snapshotFlow { scroll.value }.collect { vm.gridScroll = it }
            else snapshotFlow { vm.gridScroll }.collect { if (it >= 0 && it != scroll.value) scroll.scrollTo(it) }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll),
        ) {
            Row(Modifier.fillMaxWidth().height(HourHeight * 24)) {
                HourLabels()
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    GridLines(dayCount)
                    Row(Modifier.fillMaxSize()) {
                        days.forEachIndexed { i, day ->
                            DayColumn(vm, day, timed[i], isToday = day == vm.today)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.DayHeader(day: LocalDate, isToday: Boolean, wide: Boolean, onClick: () -> Unit) {
    val formats = rememberFormats()
    val colors = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Box(
            Modifier
                .size(34.dp)
                .background(if (isToday) colors.primary else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) colors.onPrimary else colors.onSurface,
            )
        }
    }
    if (wide) {
        Row(
            Modifier.weight(1f).padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
            Text(
                day.format(formats.longDate).replaceFirstChar { it.uppercase() },
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.titleSmall,
                color = if (isToday) colors.primary else colors.onSurfaceVariant,
            )
        }
    } else {
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                day.format(formats.weekdayShort).trimEnd('.').uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = if (isToday) colors.primary else colors.onSurfaceVariant,
                maxLines = 1,
            )
            content()
        }
    }
}

@Composable
private fun AllDayLane(vm: CalendarViewModel, lane: List<List<Occurrence>>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val limit = if (expanded) Int.MAX_VALUE else 2
    Row(Modifier.fillMaxWidth().padding(start = Gutter, bottom = 6.dp)) {
        lane.forEach { list ->
            Column(
                Modifier.weight(1f).padding(horizontal = 1.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val shown = if (list.size <= limit + 1) list else list.take(limit)
                shown.forEach { o ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(o.color))
                            .clickable { vm.showOccurrence(o) }
                            .padding(horizontal = 5.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            o.title.ifBlank { stringResource(R.string.no_title) },
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = contentColorOn(Color(o.color)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (list.size > shown.size) {
                    Text(
                        "+${list.size - shown.size}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .clickable { expanded = true }
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HourLabels() {
    val formats = rememberFormats()
    Box(Modifier.width(Gutter).fillMaxHeight()) {
        for (h in 1 until 24) {
            Text(
                LocalTime.of(h, 0).format(formats.hour),
                modifier = Modifier
                    .width(Gutter)
                    .offset(y = HourHeight * h - 7.dp)
                    .padding(end = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun GridLines(dayCount: Int) {
    val line = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    Canvas(Modifier.fillMaxSize()) {
        val hour = size.height / 24f
        for (h in 1 until 24) {
            drawLine(line, Offset(0f, hour * h), Offset(size.width, hour * h), strokeWidth = 1f)
        }
        val col = size.width / dayCount
        for (d in 0 until dayCount) {
            drawLine(line, Offset(col * d, 0f), Offset(col * d, size.height), strokeWidth = 1f)
        }
    }
}

@Composable
private fun RowScope.DayColumn(vm: CalendarViewModel, day: LocalDate, events: List<Occurrence>, isToday: Boolean) {
    val zone = vm.zone
    val placed = remember(events, day) {
        val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        layoutColumns(
            events.map { o ->
                val s = ((maxOf(o.begin, dayStart) - dayStart) / 60_000).toInt()
                val e = ((minOf(o.end, dayEnd) - dayStart) / 60_000).toInt().coerceAtMost(24 * 60)
                Triple(o, s, e)
            },
        )
    }
    val density = LocalDensity.current
    val hourPx = with(density) { HourHeight.toPx() }
    BoxWithConstraints(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .pointerInput(day) {
                detectTapGestures { offset ->
                    val minutes = (offset.y / hourPx * 60).toInt()
                    val slot = (minutes / 30 * 30).coerceIn(0, 23 * 60 + 30)
                    vm.newEvent(day.atTime(slot / 60, slot % 60))
                }
            },
    ) {
        val columnWidth = maxWidth
        placed.forEach { p ->
            val top = HourHeight * (p.start / 60f)
            val height = maxOf(HourHeight * ((p.end - p.start) / 60f), 22.dp)
            val width = columnWidth / p.columns
            EventBlock(
                p.item,
                height = height,
                modifier = Modifier
                    .offset(x = width * p.column, y = top)
                    .width(width)
                    .height(height)
                    .padding(start = 1.dp, end = 2.dp, bottom = 1.dp),
                onClick = { vm.showOccurrence(p.item) },
            )
        }
        if (isToday) NowLine()
    }
}

@Composable
private fun EventBlock(o: Occurrence, height: Dp, modifier: Modifier, onClick: () -> Unit) {
    val formats = rememberFormats()
    val color = Color(o.color)
    val onColor = contentColorOn(color)
    Column(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 3.dp),
    ) {
        Text(
            o.title.ifBlank { stringResource(R.string.no_title) },
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = onColor,
            maxLines = if (height < 44.dp) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (height >= 44.dp) {
            val zone = java.time.ZoneId.systemDefault()
            val s = Instant.ofEpochMilli(o.begin).atZone(zone).toLocalTime()
            val e = Instant.ofEpochMilli(o.end).atZone(zone).toLocalTime()
            Text(
                "${formats.time(s)} – ${formats.time(e)}",
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = onColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (height >= 72.dp && o.location.isNotBlank()) {
            Text(
                o.location,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = onColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NowLine() {
    val now by produceState(LocalTime.now()) {
        while (true) {
            delay(30_000)
            value = LocalTime.now()
        }
    }
    val color = MaterialTheme.colorScheme.primary
    val y = HourHeight * (now.toSecondOfDay() / 3600f)
    Box(
        Modifier
            .fillMaxWidth()
            .offset(y = y - 1.dp)
            .height(2.dp)
            .background(color),
    )
    Box(
        Modifier
            .offset(x = (-5).dp, y = y - 5.dp)
            .size(10.dp)
            .background(color, CircleShape),
    )
}
