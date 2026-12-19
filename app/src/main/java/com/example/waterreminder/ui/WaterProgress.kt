package com.example.waterreminder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 紧凑圆形指示器，保留原有调用方式，无常驻帧循环。 */
@Composable
fun WaterProgressCircle(
    progress: Float,
    modifier: Modifier = Modifier,
    waterColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    borderWidth: Dp = 2.dp
) {
    Canvas(modifier) {
        val radius = (size.minDimension - borderWidth.toPx()).coerceAtLeast(0f) / 2
        drawCircle(trackColor, radius)
        clipPath(Path().apply { addOval(Rect(center, radius)) }) {
            val level = size.height * (1 - progress.coerceIn(0f, 1f))
            drawRect(waterColor, Offset(0f, level), Size(size.width, size.height - level))
        }
        drawCircle(borderColor, radius, style = Stroke(borderWidth.toPx()))
    }
}
