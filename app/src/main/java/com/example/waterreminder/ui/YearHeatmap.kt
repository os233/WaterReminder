package com.example.waterreminder.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.example.waterreminder.data.*
import com.example.waterreminder.ui.theme.successColor
import java.time.LocalDate

internal fun yearGridDate(year: Int, col: Int, row: Int): LocalDate? {
    if (col < 0 || row !in 0..6) return null
    val first = LocalDate.of(year, 1, 1)
    return first.plusDays(col * 7L + row - first.dayOfWeek.value % 7).takeIf { it.year == year }
}

@Composable
internal fun YearHeatmap(
    year: Int, today: LocalDate, totals: List<DailyTotal>, goal: Int,
    selected: LocalDate, setYear: (Int) -> Unit, select: (LocalDate) -> Unit, openMonth: (LocalDate) -> Unit
) {
    val daily = remember(totals) { totals.associate { it.recordDate to it.total } }
    val first = LocalDate.of(year, 1, 1)
    val columns = (first.lengthOfYear() + first.dayOfWeek.value % 7 + 6) / 7
    val counts = remember(year, today, daily, goal) {
        (1..first.lengthOfYear()).map { LocalDate.ofYearDay(year, it) }
            .groupingBy { dayState(it, today, daily[it.toString()], goal) }.eachCount()
    }
    val reached = counts[DayState.REACHED] ?: 0
    val logged = reached + (counts[DayState.LOGGED] ?: 0)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { setYear(year - 1) }) { Text("上一年") }
        Text("$year 年", style = MaterialTheme.typography.titleLarge)
        TextButton(enabled = year < today.year, onClick = { setYear(year + 1) }) { Text("下一年") }
    }
    Text("记录 $logged 天 · 达标 $reached 天", style = MaterialTheme.typography.titleMedium)
    val colors = MaterialTheme.colorScheme
    val success = MaterialTheme.successColor
    val cell = 14.dp
    val scroll = rememberScrollState()
    val cellPx = with(LocalDensity.current) { cell.roundToPx() }
    val offset = first.dayOfWeek.value % 7
    // 首次进入今年时直接展示所选日期附近的记录，保留手动滚动位置。
    LaunchedEffect(year, cellPx, scroll.maxValue) {
        if (scroll.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        val column = if (selected.year == year) (selected.dayOfYear - 1 + offset) / 7 else 0
        val visible = columns * cellPx - scroll.maxValue
        scroll.scrollTo((column * cellPx - visible / 2).coerceIn(0, scroll.maxValue))
    }
    Column(Modifier.horizontalScroll(scroll).padding(vertical = 12.dp)) {
        Box(Modifier.width(cell * columns).padding(bottom = 4.dp)) {
            for (month in 1..12) {
                val column = (first.withMonth(month).dayOfYear - 1 + offset) / 7
                Text("$month 月", Modifier.offset(x = cell * column), style = MaterialTheme.typography.bodySmall)
            }
        }
        Canvas(Modifier.size(cell * columns, cell * 7)
            .semantics { contentDescription = "$year 年热力图，记录 $logged 天，达标 $reached 天。可用下方月份选择日期。" }
            .pointerInput(year, today) {
                detectTapGestures { pos ->
                    val date = yearGridDate(year, (pos.x / cell.toPx()).toInt(), (pos.y / cell.toPx()).toInt())
                    if (date != null && date <= today) select(date)
                }
            }) {
            val step = cell.toPx()
            repeat(columns) { col ->
                repeat(7) { row ->
                    val day = yearGridDate(year, col, row)
                    if (day != null) {
                        val pos = Offset(col * step + 1.dp.toPx(), row * step + 1.dp.toPx())
                        val size = Size(step - 2.dp.toPx(), step - 2.dp.toPx())
                        val value = daily[day.toString()]
                        val status = dayState(day, today, value, goal)
                        val color = when (status) {
                            DayState.FUTURE -> colors.outlineVariant
                            DayState.EMPTY -> colors.surfaceContainerHighest
                            DayState.LOGGED -> colors.primary.copy(alpha = if ((value ?: 0) * 2 >= goal) .85f else .5f)
                            DayState.REACHED -> success
                        }
                        if (status == DayState.FUTURE) drawCircle(color, 1.dp.toPx(), pos + size.center)
                        else drawRoundRect(color, pos, size, CornerRadius(2.dp.toPx()))
                        if (status == DayState.REACHED) drawCircle(colors.background, 2.dp.toPx(), pos + size.center)
                        if (selected == day) drawRect(colors.onSurface, pos, size, style = Stroke(2.dp.toPx()))
                    }
                }
            }
        }
    }
    Text("空白格未记录 · 实色格有记录 · 圆心达标 · 小点未来", style = MaterialTheme.typography.bodySmall)
    val monthRowScroll = rememberScrollState()
    LaunchedEffect(year, selected, monthRowScroll.maxValue) {
        if (monthRowScroll.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        val target = if (selected.year == year) {
            (monthRowScroll.maxValue * ((selected.monthValue - 1) / 11f)).toInt()
        } else 0
        monthRowScroll.scrollTo(target.coerceIn(0, monthRowScroll.maxValue))
    }
    Row(Modifier.horizontalScroll(monthRowScroll)) {
        for (month in 1..12) {
            val date = first.withMonth(month)
            TextButton(enabled = date <= today, onClick = { openMonth(date) }) { Text("$month 月") }
        }
    }
}
