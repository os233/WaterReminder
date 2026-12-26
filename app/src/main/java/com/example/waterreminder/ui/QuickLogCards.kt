package com.example.waterreminder.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.waterreminder.data.DrinkType
import com.example.waterreminder.ui.theme.LocalOptions
import kotlinx.coroutines.launch
import kotlin.math.sin

@Composable
fun DrinkDotSelector(
    drinks: List<DrinkType>, selected: DrinkType,
    onSelect: (DrinkType) -> Unit, modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val itemWidth = ((maxWidth - 5.dp * (drinks.size - 1)) / drinks.size).coerceAtLeast(56.dp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            drinks.forEach { drink ->
                val active = selected == drink
                Column(Modifier.widthIn(min = itemWidth).clip(shape)
                    .background(if (active) colors.primary else Color.Transparent)
                    .selectable(active, role = Role.RadioButton, onClick = { onSelect(drink) })
                    .padding(horizontal = 8.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val tint = if (active) colors.onPrimary else colors.onSurfaceVariant
                    Icon(drink.icon, null, Modifier.size(23.dp), tint = tint)
                    Spacer(Modifier.height(4.dp))
                    Text(drink.label, color = tint, style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun WaterAmountCard(
    amount: Int, icon: ImageVector, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    val drink = DrinkType.entries.firstOrNull { it.icon == icon }
    val scope = rememberCoroutineScope()
    val motion = LocalOptions.current.motion && android.animation.ValueAnimator.areAnimatorsEnabled()
    val wave = remember { Animatable(1f) }
    val compact = isCompactViewport()
    Surface(
        onClick = {
            onClick()
            if (motion) scope.launch {
                wave.snapTo(0f)
                wave.animateTo(1f, tween(durationMillis = 720))
            }
        },
        modifier = modifier.semantics { contentDescription = "记录 ${drink?.label.orEmpty()} $amount 毫升" },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier
            .clearAndSetSemantics {}.padding(vertical = if (compact) 9.dp else 14.dp)) {
            val cup = Modifier.size(if (compact) 46.dp else 64.dp)
            if (drink == null) Icon(icon, null, cup, tint = color)
            else Glass(amount, drink, cup) { wave.value }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("+$amount", fontWeight = FontWeight.Bold, fontSize = if (amount >= 1000) 19.sp else 22.sp,
                    letterSpacing = (-.5).sp, color = color)
                Text(" ml", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Glass(amount: Int, drink: DrinkType, modifier: Modifier, wave: () -> Float) {
    val fluid = drink.color
    val rim = MaterialTheme.colorScheme.onSurfaceVariant
    val level = (amount / 620f).coerceIn(.13f, .92f)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val l = w * .17f
        val r = w - l
        val top = h * .13f
        val bottom = h * .87f
        val water = bottom - (bottom - top) * level
        val phase = wave()
        val tilt = 16f * sin(phase * 13f) * (1f - phase)
        val side = l + w * .092f * (1 - level)
        val glass = Path().apply {
            moveTo(l, top)
            lineTo(w * .255f, bottom)
            cubicTo(w * .27f, h * .985f, w * .73f, h * .985f, w * .745f, bottom)
            lineTo(r, top)
            cubicTo(r, 0f, l, 0f, l, top)
            close()
        }
        drawOval(rim.copy(alpha = .12f), Offset(.21f*w, .88f*h), Size(.62f*w, .1f*h))
        drawPath(glass, Brush.horizontalGradient(listOf(rim.copy(.23f), Color.White.copy(.28f),
            fluid.copy(.09f), rim.copy(.18f)), l, r))
        clipPath(glass) {
            rotate(tilt, Offset(w * .5f, water)) {
                drawRect(Brush.horizontalGradient(listOf(lerp(fluid, Color.Black, .24f), fluid,
                    lerp(fluid, Color.White, .27f), fluid, lerp(fluid, Color.Black, .2f)), l, r),
                    Offset(-w * .25f, water), Size(w * 1.5f, h))
                drawOval(lerp(fluid, Color.White, .46f), Offset(side, water - .065f*h), Size(w-2*side, .13f*h))
                drawOval(Color.White.copy(.38f), Offset(side, water - .065f*h), Size(w-2*side, .13f*h),
                    style = Stroke(.8.dp.toPx()))
            }
            drawLine(Color.White.copy(.65f), Offset(.252f*w,.28f*h), Offset(.306f*w,.73f*h),
                w*.042f, StrokeCap.Round)
            drawLine(Color.White.copy(.4f), Offset(.743f*w,.32f*h), Offset(.698f*w,.8f*h),
                w*.017f, StrokeCap.Round)
            drawOval(Color.White.copy(.28f), Offset(.252f*w,.815f*h), Size(.496f*w,.125f*h))
        }
        drawPath(glass, rim.copy(.27f), style = Stroke(1.dp.toPx()))
        drawOval(rim.copy(.32f), Offset(l, .0325f*h), Size(r-l,.195f*h), style = Stroke(1.dp.toPx()))
    }
}
