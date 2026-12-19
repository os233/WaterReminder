package com.example.waterreminder.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.waterreminder.data.Visitor
import com.example.waterreminder.image
import com.example.waterreminder.ui.theme.*
import kotlin.math.sin

/** 静止时没有帧循环。波形只更新绘制阶段，数值和快捷键独立布局。 */
@Composable
internal fun TideProgress(
    fraction: Float, visitor: Visitor?, pulse: Long, modifier: Modifier = Modifier,
    scene: Boolean = false
) {
    val options = LocalOptions.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val animated = options.motion && lifecycle.isAtLeast(Lifecycle.State.RESUMED) && ValueAnimator.areAnimatorsEnabled()
    val swell = remember { Animatable(1f) }
    var handled by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pulse, animated) {
        val fresh = pulse != handled
        handled = pulse
        if (fresh && pulse > 0L && animated) {
            swell.snapTo(0f)
            swell.animateTo(1f, tween(780))
        } else swell.snapTo(1f)
    }
    val level = animateFloatAsState(fraction.coerceIn(0f, 1f),
        if (animated) tween(420) else snap(), label = "水位")
    val colors = MaterialTheme.colorScheme
    val night = colors.background.luminance() < .4f
    val ocean = if (night || scene) Color(0xFF186C83) else Color(0xFF208BA1)
    val sky = if (night || scene) Ink else colors.background
    Box(modifier.clipToBounds().semantics {
        if (!scene) progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f,1f), 0f..1f)
    }.drawWithCache {
        val w = size.width
        val h = size.height
        val island = Path().apply {
            moveTo(0f,h*.55f)
            cubicTo(w*.16f,h*.55f,w*.23f,h*.08f,w*.44f,h*.41f)
            cubicTo(w*.73f,h*.72f,w*.78f,h*.02f,w,h*.25f)
            lineTo(w,h)
            lineTo(0f,h)
            close()
        }
        val water = Path()
        val fill = Brush.verticalGradient(listOf(ocean, if (scene) Ink else ocean.copy(blue = .55f)))
        onDrawBehind {
            drawRect(sky)
            val wave = sin(swell.value * Math.PI).toFloat()
            val y = if (scene) h*.09f else h*(.86f-.69f*level.value)
            if (!scene) {
                drawCircle(Sun,h*.085f, Offset(w*.65f,h*.175f))
                drawPath(island, if (night) Color(0xFF245664) else Color(0xFFADDCDB))
            }
            val dy = h*(.085f+wave*.10f)
            fun curve(top: Float, depth: Float) {
                water.rewind()
                water.moveTo(0f, top)
                water.cubicTo(w*.35f,top-depth,w*.58f,top+depth*1.6f,w,top-depth*.3f)
                water.lineTo(w,h)
                water.lineTo(0f,h)
                water.close()
            }
            curve(y - h*.035f, -dy)
            drawPath(water, Lagoon)
            curve(y,dy)
            drawPath(water,fill)
            curve(y+(h-y)*.56f,-dy*.7f)
            drawPath(water, Shallows.copy(alpha=.16f), style=Stroke(2.dp.toPx()))
            if (!scene) {
                repeat(5) { n ->
                    val tick = h*(.86f-.69f*n/4)
                    drawLine(if (tick > y) Color.White else colors.onBackground,
                        Offset(w*.04f,tick),Offset(w*.04f+if(n%2==0) 14.dp.toPx() else 8.dp.toPx(),tick), 1.5.dp.toPx())
                }
            }
            if (options.bay) {
                val base = h - 2.dp.toPx()
                repeat(5) { n ->
                    val x = w*(.1f+n*.016f)
                    val height = h*(.08f+.05f*(n%3))
                    drawLine(if(n%2==0) Lagoon else Shallows, Offset(x, base), Offset(x+(n-2)*4f, base-height),
                        3.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }) {
        if (visitor != null) {
            Image(painterResource(visitor.image), null,
                Modifier.align(if (scene) Alignment.Center else Alignment.CenterEnd)
                    .fillMaxHeight(if (scene) .56f else .48f).aspectRatio(1.2f)
                    .graphicsLayer {
                        val arc = sin(swell.value * Math.PI).toFloat()
                        translationX = if (scene) 0f else -size.width * (.52f + .14f * arc)
                        translationY = if (scene) 0f else size.height * (.34f - .45f * level.value - .12f * arc)
                        rotationZ = -8f * arc
                    })
        }
    }
}
