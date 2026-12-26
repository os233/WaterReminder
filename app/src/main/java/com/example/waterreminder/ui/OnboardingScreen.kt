package com.example.waterreminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.waterreminder.data.ActivityLevel
import com.example.waterreminder.data.Gender
import com.example.waterreminder.data.GoalCalculator
import com.example.waterreminder.data.UserPrefs
import com.example.waterreminder.data.Visitor

/**
 * 首启引导：① 欢迎 ② 资料与目标（推荐值实时计算、可手改）③ 提醒。
 *
 * 仅在「无记录且未完成引导」时进入（见 AppNavigation 门控），老用户升级不受影响。
 * 提醒权限仅在用户选择开启时请求。
 */
@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    val context = LocalContext.current
    val viewModel: OnboardingViewModel = viewModel(factory = OnboardingViewModel.factory(context))
    var step by rememberSaveable { mutableIntStateOf(0) }

    // 资料项：重新运行引导时预填已存档的个人资料
    var gender by rememberSaveable { mutableStateOf(UserPrefs.getUserGender(context)) }
    var weightText by rememberSaveable { mutableStateOf(UserPrefs.getUserWeightKg(context)?.toString() ?: "") }
    var activity by rememberSaveable { mutableStateOf(UserPrefs.getUserActivityLevel(context) ?: ActivityLevel.MODERATE) }
    var goal by rememberSaveable { mutableIntStateOf(UserPrefs.getDailyGoal(context)) }
    var showClampNote by rememberSaveable { mutableStateOf(false) }
    var intervalHours by rememberSaveable { mutableIntStateOf(viewModel.savedInterval()) }
    var notificationAllowed by remember { mutableStateOf(true) }
    var exactAlarmAllowed by remember { mutableStateOf(true) }

    val weightKg = weightText.toIntOrNull()?.takeIf { it in 20..200 }

    var finishAfterRequest by rememberSaveable { mutableStateOf(false) }

    fun refreshRecommendation() {
        val selected = gender ?: return
        val weight = weightText.toIntOrNull()?.takeIf { it in 20..200 }
        val raw = GoalCalculator.calculateRawGoal(selected, weight, activity)
        goal = GoalCalculator.calculateRecommendedGoal(selected, weight, activity)
        showClampNote = GoalCalculator.exceedsRecommendationLimit(raw)
    }

    fun refreshPermissionStatus() {
        notificationAllowed = hasNotificationPermission(context)
        exactAlarmAllowed = viewModel.canScheduleExactAlarms()
    }

    LaunchedEffect(step) {
        if (step == 2) {
            refreshPermissionStatus()
        }
    }

    // 从系统设置授权回来只触发 ON_RESUME：不重读的话状态一直是旧值（2026-09-18 真机实测过的同类缺陷）
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshPermissionStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun saveAndComplete() {
        viewModel.finishOnboarding(
            gender = gender ?: Gender.OTHER,
            weightKg = weightKg,
            activity = activity,
            goal = goal,
            intervalHours = intervalHours
        )
        onComplete()
    }

    val requestNotifications = rememberNotificationRequest {
        refreshPermissionStatus()
        if (finishAfterRequest) {
            finishAfterRequest = false
            saveAndComplete()
        }
    }

    fun finishOnboarding() {
        if (finishAfterRequest) return
        if (intervalHours > 0 && !hasNotificationPermission(context)) {
            finishAfterRequest = true
            requestNotifications()
        } else {
            saveAndComplete()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 600.dp)
            .padding(20.dp)
    ) {
        Text(
            text = "第 ${step + 1} / 3 步",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { index ->
                Box(Modifier.weight(1f).height(4.dp).clip(MaterialTheme.shapes.small)
                    .background(if (index <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // 每一步独立滚动，底部操作保持可见。
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (step) {
                0 -> WelcomeStep()
                1 -> ProfileStep(
                    gender = gender,
                    onGenderChange = { gender = it; refreshRecommendation() },
                    weightText = weightText,
                    onWeightChange = { weightText = it.filter { c -> c.isDigit() }; refreshRecommendation() },
                    activity = activity,
                    onActivityChange = { activity = it; refreshRecommendation() },
                    goal = goal,
                    onGoalChange = { goal = GoalCalculator.snapManualGoal(it.toInt()) }
                )
                else -> ReminderStep(
                    intervalHours = intervalHours,
                    onIntervalChange = { intervalHours = it },
                    notificationAllowed = notificationAllowed,
                    requestNotifications = requestNotifications,
                    exactAlarmAllowed = exactAlarmAllowed,
                    goalMl = goal,
                    onOpenAlarmSettings = { viewModel.openAlarmSettings() }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step -= 1 },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("上一步")
                }
            }
            when (step) {
                0 -> Column(modifier = Modifier.weight(2f)) {
                    Button(
                        onClick = { step = 1 },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text("下一步")
                    }
                    TextButton(
                        onClick = {
                            viewModel.skipOnboarding()
                            onComplete()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("跳过，稍后自己设置", fontSize = 13.sp)
                    }
                }
                1 -> Button(
                    onClick = { step = 2 },
                    modifier = Modifier.weight(2f).heightIn(min = 52.dp),
                    shape = RoundedCornerShape(14.dp),
                    enabled = gender != null && (weightText.isEmpty() || weightKg != null)
                ) {
                    Text("下一步")
                }
                else -> Button(
                    onClick = { finishOnboarding() },
                    modifier = Modifier.weight(2f).heightIn(min = 52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("开始使用")
                }
            }
        }
    }

    if (showClampNote && step == 1) {
        AlertDialog(
            onDismissRequest = { showClampNote = false },
            title = { Text("推荐值已封顶") },
            text = {
                Text(
                    "按你的体重计算出的每日饮水量超过了 ${GoalCalculator.MAX_GOAL_ML} ml 的建议上限，" +
                        "已按上限设置。请按实际需要调整目标。"
                )
            },
            confirmButton = {
                TextButton(onClick = { showClampNote = false }) { Text("知道了") }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }
}

@Composable
private fun WelcomeStep() {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TideProgress(Visitor.RAY, 0L, Modifier.fillMaxWidth().height(if (isCompactViewport()) 168.dp else 262.dp)
            .clip(MaterialTheme.shapes.extraLarge), gallery = true)
        Spacer(Modifier.height(24.dp))
        Text("欢迎使用喝水提醒", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text("记下每一杯，看看今天补了多少水。", color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text("不同饮品自动折算，提醒时间由你设置。也可以直接在桌面或通知里记录。",
            Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProfileStep(
    gender: Gender?,
    onGenderChange: (Gender) -> Unit,
    weightText: String,
    onWeightChange: (String) -> Unit,
    activity: ActivityLevel,
    onActivityChange: (ActivityLevel) -> Unit,
    goal: Int,
    onGoalChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "关于你",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(16.dp))

        Text("性别", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Gender.MALE to "男", Gender.FEMALE to "女", Gender.OTHER to "其他")
                .forEach { (value, label) ->
                    FilterChip(
                        selected = gender == value,
                        onClick = { onGenderChange(value) },
                        label = { Text(label) },
                        modifier = Modifier.weight(1f)
                    )
                }
        }

        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = weightText,
            onValueChange = onWeightChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("体重（可选，kg）") },
            supportingText = { Text("20–200 kg，留空则不按体重校准") },
            isError = weightText.isNotEmpty() && weightText.toIntOrNull() !in 20..200,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))
        Text("日常运动量", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(8.dp))
        listOf(
            ActivityLevel.SEDENTARY to "久坐（几乎不动）",
            ActivityLevel.LIGHT to "轻度（每周 1–2 次）",
            ActivityLevel.MODERATE to "中度（每周 3–4 次）",
            ActivityLevel.ACTIVE to "较高（每周 5–6 次）",
            ActivityLevel.VERY_ACTIVE to "很高（几乎每天）"
        ).forEach { (value, label) ->
            FilterChip(
                selected = activity == value,
                onClick = { onActivityChange(value) },
                label = { Text(label) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "推荐每日目标",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$goal ml",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = goal.toFloat(),
                    onValueChange = onGoalChange,
                    valueRange = 1000f..5000f
                )
                Text(
                    text = "1000–5000 ml，每档 100 ml。估算含食物水分，请按实际需要调整。",
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ReminderStep(
    intervalHours: Int,
    onIntervalChange: (Int) -> Unit,
    notificationAllowed: Boolean,
    requestNotifications: () -> Unit,
    exactAlarmAllowed: Boolean,
    goalMl: Int,
    onOpenAlarmSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "定时提醒",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (intervalHours == 0) "提醒已关闭 · 可选每 ${GoalCalculator.suggestedIntervalHours(goalMl)} 小时提醒" else "目标 $goalMl ml · 每 $intervalHours 小时提醒一次",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        ChoiceRow(listOf("不提醒", "每小时", "每2小时", "每3小时"), intervalHours, onIntervalChange)
        if (intervalHours == 0) return@Column

        Spacer(modifier = Modifier.height(20.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(16.dp))

        PermissionRow(
            title = "通知权限",
            granted = notificationAllowed,
            grantedText = "已开启，提醒可以正常显示",
            missingActionLabel = "去开启",
            onMissingAction = requestNotifications
        )
        Spacer(modifier = Modifier.height(12.dp))
        PermissionRow(
            title = "精确闹钟",
            granted = exactAlarmAllowed,
            grantedText = "已允许安排精确提醒",
            missingActionLabel = "去设置",
            onMissingAction = onOpenAlarmSettings
        )

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "可在「定时提醒」中调整免打扰时段、查看权限和后台运行设置。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    grantedText: String,
    missingActionLabel: String,
    onMissingAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$title · ${if (granted) "已开启" else "未开启"}",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (granted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
            )
            Text(
                text = if (granted) grantedText else "提醒可能不会显示或不够准时",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!granted) {
            FilledTonalButton(onClick = onMissingAction) {
                Text(missingActionLabel)
            }
        }
    }
}
