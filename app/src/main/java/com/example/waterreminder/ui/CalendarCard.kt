package com.example.waterreminder.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.waterreminder.chineseDate
import com.example.waterreminder.data.*
import com.example.waterreminder.ui.theme.successColor
import java.time.LocalDate
import java.time.YearMonth

/**
 * 日历网格几何（纯函数）：返回 [首格前的偏移, 行数]。网格以周日开头 ——
 * ISO 的 dayOfWeek 是周一=1…周日=7，`% 7` 把周日折成 0。
 */
internal fun calendarGrid(month: YearMonth): Pair<Int, Int> {
    val firstDayWeekday = month.atDay(1).dayOfWeek.value % 7
    val totalCells = firstDayWeekday + month.lengthOfMonth()
    return firstDayWeekday to (totalCells + 6) / 7
}

@Composable
fun CalendarView(
    dailyTotals: List<DailyTotal>,
    selectedDate: String,
    goal: Int,
    today: LocalDate,
    onCollapse: () -> Unit,
    onDateSelected: (String) -> Unit
) {
    val month = YearMonth.from(LocalDate.parse(selectedDate))
    val (offset, rows) = calendarGrid(month)
    val daily = remember(dailyTotals) { dailyTotals.associate { it.recordDate to it.total } }
    val (reached, elapsed) = remember(month, dailyTotals, goal, today) {
        WaterStats.monthReachedStats(dailyTotals, goal, month, today)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { onDateSelected(month.minusMonths(1).atDay(1).toString()) }) { Text("上月") }
        Text("${month.year} 年 ${month.monthValue} 月", style = MaterialTheme.typography.titleMedium)
        TextButton(enabled = month < YearMonth.from(today),
            onClick = { onDateSelected(month.plusMonths(1).atDay(1).toString()) }) { Text("下月") }
    }
    Text("本月达标 $reached / $elapsed 天", style = MaterialTheme.typography.bodyMedium)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        if (maxWidth < 336.dp || LocalDensity.current.fontScale > 1.3f) {
            Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                for (day in 1..month.lengthOfMonth()) {
                    val date = month.atDay(day)
                    val key = date.toString()
                    val status = dayState(date, today, daily[key], goal)
                    TextButton(enabled = date <= today, onClick = { onDateSelected(key) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(chineseDate(date) + if (key == selectedDate) " · 已选" else "", Modifier.weight(1f))
                        Text(status.label)
                    }
                }
            }
        } else Column {
            Row(Modifier.fillMaxWidth()) {
                "日一二三四五六".forEach { Text(it.toString(), Modifier.weight(1f), textAlign = TextAlign.Center) }
            }
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val day = row * 7 + col - offset + 1
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (day in 1..month.lengthOfMonth()) {
                                val date = month.atDay(day)
                                val key = date.toString()
                                CalendarDayCell(day, daily[key] ?: 0, key == selectedDate, date == today,
                                    onClick = { onDateSelected(key) }, status = dayState(date, today, daily[key], goal))
                            }
                        }
                    }
                }
            }
        }
    }
    Text("✓ 已达标    • 有记录    – 未来", style = MaterialTheme.typography.bodySmall)
    TextButton(onClick = onCollapse) { Text("返回近 7 天") }
}

@Composable
fun CalendarDayCell(
    day: Int, total: Int, goal: Int, isSelected: Boolean, isToday: Boolean, onClick: () -> Unit
) {
    val status = when {
        total >= goal -> DayState.REACHED
        total > 0 -> DayState.LOGGED
        else -> DayState.EMPTY
    }
    CalendarDayCell(day, total, isSelected, isToday, onClick, status)
}

@Composable
private fun CalendarDayCell(
    day: Int, total: Int, isSelected: Boolean, isToday: Boolean, onClick: () -> Unit, status: DayState
) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, enabled = status != DayState.FUTURE,
        modifier = Modifier.size(48.dp).semantics {
            selected = isSelected
            contentDescription = "$day 日，${status.label}，折算补水 $total 毫升"
        }, shape = CircleShape,
        border = if (isToday) BorderStroke(2.dp, colors.primary) else null,
        color = when {
            isSelected -> colors.primary
            status == DayState.REACHED -> MaterialTheme.successColor.copy(alpha = .13f)
            status == DayState.LOGGED -> colors.primaryContainer.copy(alpha = .55f)
            else -> colors.surface
        }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(day.toString(), fontSize = 14.sp, lineHeight = 16.sp)
            Text(when (status) {
                DayState.FUTURE -> "–"
                DayState.EMPTY -> ""
                DayState.LOGGED -> "•"
                DayState.REACHED -> "✓"
            }, fontSize = 12.sp, lineHeight = 14.sp,
                color = if (isSelected) colors.onPrimary else MaterialTheme.successColor)
        }
    }
}
