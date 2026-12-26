package com.example.waterreminder.ui

import android.database.sqlite.SQLiteException
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.waterreminder.chineseDate
import com.example.waterreminder.data.*
import com.example.waterreminder.image
import com.example.waterreminder.R
import com.example.waterreminder.ui.theme.Lagoon
import com.example.waterreminder.ui.theme.LocalOptions
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun WaterReminderScreen(
    onHistoryClick: () -> Unit,
    onCheckUpdate: () -> Unit,
    onRerunOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
    onSettings: (() -> Unit)? = null,
    onBay: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(context))
    val options = LocalOptions.current
    val feedback = LocalHapticFeedback.current
    val snack = remember { SnackbarHostState() }
    val today = rememberToday()
    val goal by viewModel.goal.collectAsStateWithLifecycle()
    var retry by remember { mutableIntStateOf(0) }
    var unavailable by remember(retry) { mutableStateOf(false) }
    val days = viewModel.allDailyTotals.collectRecords(retry) { unavailable = true }
    val total = days?.firstOrNull { it.recordDate == today.toString() }?.total ?: 0
    val streak = remember(days, goal, today) { WaterStats.computeStreak(days.orEmpty(), goal, today) }
    val bay = remember(days, options.bay, today) {
        if (options.bay) BayProgress.from(days.orEmpty(), today) else null
    }
    var selectedDrink by rememberSaveable { mutableStateOf(DrinkType.WATER) }
    var showGoalDialog by rememberSaveable { mutableStateOf(false) }
    var showCustomDialog by rememberSaveable { mutableStateOf(false) }
    var customAmount by rememberSaveable { mutableStateOf("") }
    var showAbout by remember { mutableStateOf(false) }
    var pulse by remember(today) { mutableLongStateOf(0) }
    var celebratedDate by rememberSaveable { mutableStateOf<String?>(null) }

    fun recordDrink(drink: DrinkType, amount: Int) {
        scope.launch {
            try {
                val receipt = viewModel.record(drink, amount)
                val celebrate = receipt.date == today && receipt.reached && celebratedDate != receipt.date.toString()
                if (celebrate) celebratedDate = receipt.date.toString()
                pulse = receipt.id
                if (options.haptic) feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                snack.currentSnackbarData?.dismiss()
                val message = if (celebrate) "今日目标已达成 · 已记 $amount ml" else "已记录 ${drink.label} $amount ml"
                if (snack.showSnackbar(message, "撤销", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                    viewModel.undoRecord(receipt.id)
                    pulse = 0
                }
            } catch (e: SQLiteException) {
                snack.showSnackbar("无法修改记录，请检查可用存储空间")
            }
        }
    }

    val compact = isCompactViewport()
    val colors = MaterialTheme.colorScheme
    Scaffold(modifier = modifier, containerColor = colors.background,
        snackbarHost = { FeedbackHost(snack) }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 680.dp
            val edge = if (maxWidth < 380.dp) 16.dp else 20.dp
            val gap = if (compact) 12.dp else 20.dp
            Column(Modifier.widthIn(max = 1040.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = edge).padding(top = if (compact) 6.dp else 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.today), style = MaterialTheme.typography.headlineMedium)
                        Text(chineseDate(today), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    FilledIconButton(onClick = onHistoryClick, modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(colors.surface, colors.onSurface)) {
                        Icon(Icons.Default.DateRange, "历史记录")
                    }
                    FilledIconButton(onClick = onSettings ?: { showAbout = true }, modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(colors.surface, colors.onSurface)) {
                        Icon(Icons.Default.Settings, "设置")
                    }
                }
                val header: @Composable () -> Unit = {
                    when {
                        unavailable -> TextButton(onClick = { retry++ }) { Text("记录读取失败，点按重试") }
                        days == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        else -> DailyLagoon(total, goal, streak, compact, bay?.selected(options.visitor), pulse) {
                            showGoalDialog = true
                        }
                    }
                }
                val controls: @Composable () -> Unit = {
                    Column(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.record), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            TextButton(onClick = { showCustomDialog = true }) {
                                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                Text(" 自定义")
                            }
                        }
                        DrinkDotSelector(DrinkType.entries, selectedDrink, { selectedDrink = it })
                        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
                        val amounts = options.amounts
                        val scale = LocalDensity.current.fontScale
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            if (maxWidth.value / scale < (if (amounts.any { it > 999 }) 324f else 280f)) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    amounts.forEach { amount ->
                                        Button(onClick = { recordDrink(selectedDrink, amount) },
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                            Text("+$amount ml · ${selectedDrink.label}")
                                        }
                                    }
                                }
                            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                amounts.forEach { amount ->
                                    WaterAmountCard(amount, selectedDrink.icon, colors.primary,
                                        { recordDrink(selectedDrink, amount) }, Modifier.weight(1f))
                                }
                            }
                        }
                        Spacer(Modifier.height(gap))
                        ReminderSection()
                        if (!unavailable && days != null && bay != null && onBay != null) {
                            Spacer(Modifier.height(12.dp))
                            Surface(onClick = onBay, shape = MaterialTheme.shapes.large, color = colors.surface) {
                                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val partner = bay.selected(options.visitor)
                                    if (partner != null) {
                                        Image(painterResource(partner.image), null, Modifier.size(44.dp))
                                    } else {
                                        Icon(Icons.Default.Star, null, Modifier.size(44.dp).padding(9.dp), tint = colors.primary)
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.bay), style = MaterialTheme.typography.titleMedium)
                                        Text("已发现 ${bay.found.size} / ${Visitor.entries.size} 种伙伴",
                                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Box(Modifier.weight(1f)) { header() }
                    Box(Modifier.weight(1f)) { controls() }
                } else {
                    header()
                    controls()
                }
            }
        }
    }
    if (showAbout) AboutDialog({ showAbout = false }, onCheckUpdate, onRerunOnboarding)

    // 自定义水量弹窗
    if (showCustomDialog) {
        // 弹窗每次打开都从零开始校验；remember 在弹窗关闭时随之释放
        var amountError by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            icon = {
                Icon(
                    imageVector = selectedDrink.icon,
                    contentDescription = null,
                    tint = selectedDrink.color,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("输入${selectedDrink.label}量") },
            text = {
                OutlinedTextField(
                    value = customAmount,
                    onValueChange = {
                        customAmount = it.filter { c -> c.isDigit() }
                        amountError = false
                    },
                    label = { Text("${selectedDrink.label}量 (ml)") },
                    isError = amountError,
                    supportingText = {
                        if (amountError) {
                            Text(
                                "请输入 ${WaterRecord.MIN_AMOUNT_ML} – ${WaterRecord.MAX_AMOUNT_ML} 的整数",
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (selectedDrink.hydration < 1.0) {
                            Text("按水合系数 ${(selectedDrink.hydration * 100).toInt()}% 折算计入总量")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    leadingIcon = {
                        Icon(selectedDrink.icon, contentDescription = null)
                    },
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val amount = customAmount.toIntOrNull()
                    // 非法输入不再静默丢弃：标红报错并留在弹窗里改
                    if (amount != null && amount in WaterRecord.MIN_AMOUNT_ML..WaterRecord.MAX_AMOUNT_ML) {
                        recordDrink(selectedDrink, amount)
                        showCustomDialog = false
                        customAmount = ""
                    } else {
                        amountError = true
                    }
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text("取消")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (showGoalDialog) GoalDialog(goal, { showGoalDialog = false }) { viewModel.saveGoal(it) }
}

@Composable
internal fun GoalDialog(goal: Int, onDismiss: () -> Unit, save: (Int) -> Unit) {
    var sliderValue by remember { mutableFloatStateOf(goal.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = { Text("每日目标") },
        text = {
            Column {
                Text(
                    text = "${sliderValue.toInt()} ml",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = GoalCalculator.snapManualGoal(it.toInt()).toFloat() },
                    valueRange = 1000f..5000f
                )
                Text(
                    text = "范围 1000 – 5000 ml，步长 100。历史达标也按新目标计算。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // 目标保存与小部件推送都收口在 HomeViewModel → repository
                save(sliderValue.toInt())
                onDismiss()
            }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
        shape = RoundedCornerShape(20.dp)
    )
}

@Composable
private fun DailyLagoon(
    total: Int, goal: Int, streak: Int, compact: Boolean, visitor: Visitor?, pulse: Long, onGoal: () -> Unit
) {
    val motion = LocalOptions.current.motion && android.animation.ValueAnimator.areAnimatorsEnabled()
    val percent = WaterStats.percent(total, goal)
    val fraction = (total.toFloat() / goal).coerceIn(0f, 1f)
    val level by animateFloatAsState(fraction, if (motion) tween(620) else snap(), label = "水位")
    val amount = "%,d".format(Locale.US, total)
    var previous by remember { mutableIntStateOf(total) }
    val direction = remember(total) { if (total < previous) -1 else 1 }
    SideEffect { previous = total }
    val size = when {
        amount.length > 7 -> 30.sp
        compact || amount.length > 5 -> 42.sp
        else -> 52.sp
    }
    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
        .background(Color(0xFF053453))) {
        TideProgress(visitor, pulse, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
            Color(0xA800223F), Color(0x34001D36), Color.Transparent
        ))).background(Brush.verticalGradient(0f to Color.Transparent, .5f to Color.Transparent,
            1f to Color(0xE300213D))))
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.fillMaxWidth().heightIn(min = if (compact) 178.dp else 228.dp)
                .padding(horizontal = 20.dp, vertical = if (compact) 14.dp else 20.dp),
                verticalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = "修改每日目标", onClick = onGoal)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "折算补水 $total 毫升，目标 $goal 毫升，进度 $percent%"
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clearAndSetSemantics {}) {
                        Icon(DrinkType.WATER.icon, null, Modifier.size(17.dp), tint = Lagoon)
                        Text(" 折算补水", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
                        val digitSize = if (LocalDensity.current.fontScale > 1.35f) 30.sp else size
                        amount.forEachIndexed { index, digit ->
                            key(amount.lastIndex - index) {
                                AnimatedContent(targetState = digit, label = "补水数字", transitionSpec = {
                                    val ms = if (motion) 360 else 0
                                    (slideInVertically(tween(ms)) { it * direction } + fadeIn(tween(ms))) togetherWith
                                        (slideOutVertically(tween(ms)) { -it * direction } + fadeOut(tween(ms)))
                                }) {
                                    Text(it.toString(), fontSize = digitSize, lineHeight = digitSize * 1.16f,
                                        fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                                }
                            }
                        }
                        Text(" ml", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clearAndSetSemantics {}.padding(vertical = 3.dp)) {
                        Text("目标 %,d ml".format(Locale.US, goal), style = MaterialTheme.typography.bodyMedium)
                        Icon(Icons.Default.Edit, null, Modifier.padding(start = 6.dp).size(15.dp))
                    }
                }
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$percent%", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        val label = when {
                            total >= goal -> "今日已达标"
                            streak > 0 -> "连续达标 $streak 天"
                            else -> "还差 ${goal - total} ml"
                        }
                        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                    Box(Modifier.fillMaxWidth().height(7.dp).clip(MaterialTheme.shapes.small)
                        .background(Color.White.copy(.33f))) {
                        Box(Modifier.fillMaxWidth(level).fillMaxHeight().clip(MaterialTheme.shapes.small)
                            .background(Brush.horizontalGradient(listOf(Color(0xFF32C8FF), Lagoon))))
                    }
                }
            }
        }
    }
}

@Composable
internal fun FeedbackHost(state: SnackbarHostState) {
    SnackbarHost(state) { data ->
        Snackbar(snackbarData = data, modifier = Modifier.padding(16.dp), shape = MaterialTheme.shapes.medium,
            containerColor = Color(0xFF0C2A42), contentColor = Color.White, actionColor = Lagoon)
    }
}
