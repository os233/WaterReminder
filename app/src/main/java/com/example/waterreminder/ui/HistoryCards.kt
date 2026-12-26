package com.example.waterreminder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.waterreminder.data.WaterStats
import com.example.waterreminder.ui.theme.successColor
import java.time.LocalDate

/**
 * 最近 7 天统计：柱状图 + 目标参考线 + 星期标签 + 达标/日均小字。
 * 不再自带卡片底——挂在历史页统计分组卡内，由外层提供表面。
 */
@Composable
fun WeeklyStatsSection(
    weekData: List<Pair<LocalDate, Int>>, goal: Int, today: LocalDate,
    summary: WaterStats.WeeklySummary = WaterStats.weeklySummary(weekData, goal),
    onSelect: ((LocalDate) -> Unit)? = null
) {
    val avg = summary.average
    val reachedColor = MaterialTheme.successColor
    val barColor = MaterialTheme.colorScheme.primary
    val goalLineColor = MaterialTheme.colorScheme.outline
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val track = MaterialTheme.colorScheme.surfaceVariant

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("近 7 天 · 有记录日均", style = MaterialTheme.typography.bodySmall, color = labelColor)
                Text(if (summary.loggedDays > 0) "$avg ml" else "—", style = MaterialTheme.typography.headlineMedium)
            }
            Text(
                text = "达标 ${summary.reachedDays}/7 天",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                // Canvas 对 TalkBack 是不透明的；给一句概述代替逐日播报
                .semantics {
                    contentDescription =
                        "最近 7 天饮水柱状图：达标 ${summary.reachedDays} 天" +
                            if (summary.loggedDays > 0) "，有记录日均 $avg 毫升" else ""
                }
        ) {
            val maxVal = maxOf(goal.toFloat(), (weekData.maxOfOrNull { it.second } ?: 0).toFloat()) * 1.15f
            val barWidth = size.width / weekData.size
            weekData.forEachIndexed { index, (_, total) ->
                val start = index * barWidth + barWidth * .27f
                val radius = CornerRadius(10.dp.toPx())
                drawRoundRect(track, Offset(start, 0f), Size(barWidth * .46f, size.height), radius)
                if (total > 0) {
                    val barHeight = (size.height * (total / maxVal)).coerceAtLeast(4.dp.toPx())
                    val tone = if (total >= goal) reachedColor else barColor
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(tone.copy(.65f), tone), startY = size.height - barHeight),
                        topLeft = Offset(start, size.height - barHeight),
                        size = Size(barWidth * .46f, barHeight),
                        cornerRadius = radius
                    )
                }
            }
            // 目标参考线（虚线）。柱子自底向上生长（topLeft.y = H - barHeight），
            // 线的高度同样要从底部量：H·(1 − goal/maxVal)。写成 H·(goal/maxVal)
            // 是它的上下镜像，只有 goal 恰为 maxVal 的一半时才碰巧重合。
            val goalY = size.height * (1 - goal / maxVal)
            drawLine(
                color = goalLineColor,
                start = Offset(0f, goalY),
                end = Offset(size.width, goalY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            weekData.forEach { (date, ml) ->
                val enabled = onSelect != null
                val click = if (enabled) Modifier.clickable { onSelect?.invoke(date) } else Modifier
                Box(Modifier.weight(1f).heightIn(min = 48.dp).then(click).semantics {
                    contentDescription = "$date，折算补水 $ml 毫升" + if (ml >= goal) "，已达标" else ""
                }, contentAlignment = Alignment.Center) {
                    Text(if (date == today) "今" else "日一二三四五六"[date.dayOfWeek.value % 7].toString(),
                        fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal,
                        color = if (date == today) barColor else labelColor)
                }
            }
        }
    }
}
