package com.example.waterreminder.ui

import android.database.sqlite.SQLiteException
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.waterreminder.R
import com.example.waterreminder.chineseDate
import com.example.waterreminder.data.*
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
        snackbarHost = { SnackbarHost(snack) }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 600.dp
            val edge = if (maxWidth < 360.dp) 16.dp else 20.dp
            Column(Modifier.widthIn(max = 1040.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(vertical = if (compact) 4.dp else 14.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = edge, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.today), style = MaterialTheme.typography.headlineMedium)
                        Text(chineseDate(today), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    IconButton(onClick = onHistoryClick) { Icon(Icons.Default.DateRange, "历史记录") }
                    IconButton(onClick = onSettings ?: { showAbout = true }) { Icon(Icons.Default.Settings, "设置") }
                }
                val header: @Composable () -> Unit = {
                    Column(Modifier.fillMaxWidth()) {
                        when {
                            unavailable -> TextButton(onClick = { retry++ }) { Text("记录读取失败，点按重试") }
                            days == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(edge))
                            else -> {
                                val ratio = (total.toFloat() / goal).coerceIn(0f, 1f)
                                Column(Modifier.padding(horizontal = edge, vertical = if (compact) 6.dp else 18.dp)) {
                                    val percent = WaterStats.percent(total, goal)
                                    AmountHeading(total, goal, percent, compact) { showGoalDialog = true }
                                    Text("折算补水   $percent%    " +
                                        if (total >= goal) "今日已达标" else if (streak > 0) "连续达标 $streak 天" else "",
                                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                }
                                TideProgress(ratio, bay?.selected(options.visitor), pulse,
                                    Modifier.fillMaxWidth().height(when {
                                        compact -> 82.dp
                                        wide -> 168.dp
                                        else -> 138.dp
                                    }))
                            }
                        }
                    }
                }
                val controls: @Composable () -> Unit = {
                    Column(Modifier.fillMaxWidth().padding(horizontal = edge)) {
                        Row(Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.record), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            TextButton(onClick = { showCustomDialog = true }) { Text("自定义  ›") }
                        }
                        DrinkDotSelector(DrinkType.entries, selectedDrink, { selectedDrink = it })
                        Spacer(Modifier.height(10.dp))
                        val amounts = options.amounts
                        val scale = LocalDensity.current.fontScale
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            if (maxWidth.value / scale < (if (amounts.any { it > 999 }) 315f else 240f)) {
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
                        Spacer(Modifier.height(20.dp))
                        HorizontalDivider()
                        ReminderSection()
                        if (!unavailable && days != null && bay != null && onBay != null) {
                            HorizontalDivider()
                            TextButton(onClick = onBay, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.bay), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text("发现 ${bay.found.size} 种  ›")
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
                if (wide) Row {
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
private fun AmountHeading(total: Int, goal: Int, percent: Int, compact: Boolean, onGoal: () -> Unit) {
    val options = LocalOptions.current
    val quantity by animateIntAsState(total, if (options.motion) tween(260) else snap(), label = "补水量")
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "修改每日目标", onClick = onGoal)
            .semantics(mergeDescendants = true) {
                contentDescription = "折算补水 $total 毫升，目标 $goal 毫升，进度 $percent%"
            }
    ) {
        val stacked = maxWidth.value / LocalDensity.current.fontScale < 305 || total >= 10000
        val digits: @Composable () -> Unit = {
            Text("%,d".format(Locale.US, quantity), Modifier.clearAndSetSemantics {},
                color = colors.onBackground, fontWeight = FontWeight.ExtraBold,
                fontSize = if (stacked || compact) 42.sp else 52.sp,
                lineHeight = if (stacked || compact) 50.sp else 60.sp)
        }
        val target: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("/ %,d ml".format(Locale.US, goal), Modifier.clearAndSetSemantics {},
                    color = colors.onSurfaceVariant, fontSize = 18.sp)
                Icon(Icons.Default.Edit, null, Modifier.padding(start = 8.dp).size(18.dp), tint = colors.primary)
            }
        }
        if (stacked) Column { digits(); target() }
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            digits()
            target()
        }
    }
}
