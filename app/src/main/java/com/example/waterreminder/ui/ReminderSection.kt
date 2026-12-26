package com.example.waterreminder.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.waterreminder.notification.AlarmReceiver
import com.example.waterreminder.notification.isQuietHour
import com.example.waterreminder.notification.notificationBlock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ReminderSection() {
    val context = LocalContext.current
    val viewModel: ReminderViewModel = viewModel(factory = ReminderViewModel.factory(context))
    var selectedInterval by remember { mutableIntStateOf(viewModel.savedInterval()) }
    var showDialog by remember { mutableStateOf(false) }
    var dndEnabled by remember { mutableStateOf(viewModel.isDndEnabled()) }
    var dndStart by remember { mutableIntStateOf(viewModel.dndStartHour()) }
    var dndEnd by remember { mutableIntStateOf(viewModel.dndEndHour()) }
    var notificationsAllowed by remember { mutableStateOf(true) }
    var exactAllowed by remember { mutableStateOf(viewModel.canSchedule()) }
    var pendingHours by rememberSaveable { mutableIntStateOf(0) }

    fun applyInterval(hours: Int) {
        viewModel.setReminder(hours)
        selectedInterval = viewModel.savedInterval()
        exactAllowed = viewModel.canSchedule()
    }

    val requestNotifications = rememberNotificationRequest {
        notificationsAllowed = hasNotificationPermission(context)
        val hours = pendingHours
        pendingHours = 0
        if (hours > 0) applyInterval(hours)
    }

    var batteryUnrestricted by remember { mutableStateOf(true) }

    // OPPO 系 ROM 的白名单状态在系统里**探测不到**（加与不加，dumpsys 里没有任何标志位变化），
    // 所以这个入口只能常驻显示，不能做成「已开启就隐藏」—— 否则就是现有电池优化提示的翻版：
    // 条件永不成立，用户永远看不到。
    val isOplus = remember { isOplusDevice() }

    LaunchedEffect(Unit) {
        selectedInterval = viewModel.savedInterval()
        notificationsAllowed = hasNotificationPermission(context)
        batteryUnrestricted = isIgnoringBatteryOptimizations(context)
    }

    // 每次回到前台都重读权限类状态：点「关闭电池优化」会跳到系统对话框，授权后返回
    // 只触发 ON_RESUME —— LaunchedEffect(Unit) 与 LaunchedEffect(showDialog) 都不会重跑，
    // 卡片会一直显示「未关闭电池优化」直到重启 App（2026-09-18 真机实测到的缺陷）
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exactAllowed = viewModel.canSchedule()
                selectedInterval = viewModel.savedInterval()
                notificationsAllowed = hasNotificationPermission(context)
                batteryUnrestricted = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 每次打开设置弹窗都重读一次 —— 用户可能刚从系统设置里改完回来，
    // 不重读的话卡片会一直显示旧状态
    LaunchedEffect(showDialog) {
        if (showDialog) {
            notificationsAllowed = hasNotificationPermission(context)
            batteryUnrestricted = isIgnoringBatteryOptimizations(context)
        }
    }

    val statusText = if (selectedInterval == 0) {
        "提醒已关闭"
    } else {
        if (!exactAllowed) "等待精确闹钟授权" else "每 ${selectedInterval} 小时提醒一次"
    }
    val trigger by viewModel.nextTrigger.collectAsStateWithLifecycle(initialValue = 0L)
    val nextText = if (selectedInterval > 0 && exactAllowed && trigger > 0L) {
        val next = Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault())
        val muted = dndEnabled && isQuietHour(next.hour, dndStart, dndEnd)
        " · 下次计划 " + next.format(DateTimeFormatter.ofPattern("M/d HH:mm")) +
            if (muted) "（免打扰，跳过）" else ""
    } else ""
    val dndText = if (dndEnabled) " · ${"%02d".format(dndStart)}:00–${"%02d".format(dndEnd)}:00 免打扰" else ""
    // 通知权限被拒时闹钟照常触发，通知却被系统静默丢弃 —— 界面必须讲出来，
    // 否则用户只会看到「设了提醒却从来不响」，无从判断问题在哪
    val notifText =
        if (selectedInterval != 0 && !notificationsAllowed) " · 通知权限未开启，提醒不会显示" else ""
    // 未加入电池优化白名单时，系统（国产 ROM 尤其激进）会在后台清掉应用连同已排好的闹钟，
    // 而 prefs 里的开关仍是「开启」—— 界面看着正常，实际再也不会响
    val batteryText =
        if (selectedInterval != 0 && !batteryUnrestricted) " · 未关闭电池优化，可能不提醒" else ""
    // OPPO 系的延后机制探测不到，只能常驻给一句提醒；用「若…请…」的说法，
    // 不宣称「已受限」（用户很可能已经加过白名单了）
    val oplusText =
        if (isOplus && selectedInterval != 0) " · 若后台不提醒，请开后台运行权限" else ""

    Card(
        onClick = { showDialog = true },
        modifier = Modifier
            .fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "定时提醒",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$statusText$nextText$dndText$notifText$batteryText$oplusText",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FilledTonalIconButton(
                onClick = { showDialog = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "设置提醒",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    // 提醒设置弹窗
    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("设置提醒间隔") },
            text = {
                // 内容（间隔列表 + 免打扰 + OPPO/电池区块）在矮屏或免打扰展开时会超过
                // 弹窗高度：不加 scroll 的话底部「应用耗电管理 / 应用设置」等引导入口
                // 被直接裁掉（realme 真机实测），而它们必须常驻可达
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    if (!notificationsAllowed) {
                        Text(notificationBlock(context, AlarmReceiver.CHANNEL_ID).orEmpty())
                        TextButton(onClick = requestNotifications) { Text("允许通知") }
                        TextButton(onClick = { openAppSettings(context) }) { Text("系统通知设置") }
                    }
                    if (!exactAllowed) TextButton(onClick = viewModel::openAlarmSettings) { Text("允许精确闹钟") }
                    Text("选择每隔多久提醒一次：", modifier = Modifier.padding(bottom = 12.dp))
                    listOf(
                        0 to ("关闭提醒" to MaterialTheme.colorScheme.error),
                        1 to ("每小时提醒" to MaterialTheme.colorScheme.primary),
                        2 to ("每2小时提醒" to MaterialTheme.colorScheme.primary),
                        3 to ("每3小时提醒" to MaterialTheme.colorScheme.primary)
                    ).forEach { (hours, pair) ->
                        val (label, color) = pair
                        val isSelected = selectedInterval == hours
                        Card(
                            onClick = {
                                if (hours > 0 && !hasNotificationPermission(context)) {
                                    pendingHours = hours
                                    requestNotifications()
                                } else {
                                    applyInterval(hours)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected)
                                    color.copy(alpha = 0.12f)
                                else
                                    MaterialTheme.colorScheme.surface
                            ),
                            border = if (isSelected) {
                                androidx.compose.foundation.BorderStroke(
                                    1.5.dp,
                                    color.copy(alpha = 0.5f)
                                )
                            } else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 15.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) color else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = color,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    // 夜间免打扰
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "夜间免打扰",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "免打扰时段内的提醒只顺延不弹通知",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = dndEnabled,
                            onCheckedChange = {
                                dndEnabled = it
                                viewModel.saveDnd(it, dndStart, dndEnd)
                            }
                        )
                    }
                    if (dndEnabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            HourPicker("开始", dndStart) { h ->
                                dndStart = h
                                viewModel.saveDnd(dndEnabled, h, dndEnd)
                            }
                            HourPicker("结束", dndEnd) { h ->
                                dndEnd = h
                                viewModel.saveDnd(dndEnabled, dndStart, h)
                            }
                        }
                    }

                    // 被系统 force-stop 后闹钟会被一起清掉，而唯一的补排入口是「打开 App」——
                    // 未加白名单时这是提醒失效的头号原因，光提示不给入口等于什么都没做。
                    // OPPO 系另有「延后后台闹钟 3 天」的机制（2026-09-21 实测），
                    // 且其白名单状态探测不到，所以对这类 ROM 一律常驻入口。
                    if (isOplus || !batteryUnrestricted) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        Text(
                            text = if (isOplus) "让提醒在后台也能响" else "后台运行受限",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isOplus) {
                                "本机系统会延后后台应用的提醒（实测最多延后 3 天），" +
                                    "到点不会响，只有重新打开本应用才会补上。请到系统设置里放行：" +
                                    "「应用耗电管理」里点进本应用，打开「允许完全后台行为」；" +
                                    "再到「设置 → 应用 → 自启动」里允许本应用。"
                            } else {
                                "系统可能在本应用退到后台后清掉它，连同已排好的提醒；" +
                                    "被清掉后只有重新打开本应用才会恢复，这期间不会有任何提醒。" +
                                    "关闭电池优化能明显降低被清的概率。"
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isOplus) {
                                // 「自启动管理」那一页要 OPLUS 签名级权限，第三方应用拉不起来，
                                // 所以它只写在文案里；这里给的两个入口都是实测能打开的
                                FilledTonalButton(
                                    onClick = { openOplusPowerConsumption(context) },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text("应用耗电管理", fontSize = 14.sp)
                                }
                                FilledTonalButton(
                                    onClick = { openAppSettings(context) },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text("应用设置", fontSize = 14.sp)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { requestIgnoreBatteryOptimization(context) },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    Text("关闭电池优化", fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text("关闭")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }
}

@Composable
private fun HourPicker(label: String, hour: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.width(8.dp))
        Box {
            FilledTonalButton(
                onClick = { open = true },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Text("%02d:00".format(hour))
            }
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                modifier = Modifier.heightIn(max = 280.dp)
            ) {
                (0..23).forEach { h ->
                    DropdownMenuItem(
                        text = { Text("%02d:00".format(h)) },
                        onClick = {
                            onPick(h)
                            open = false
                        }
                    )
                }
            }
        }
    }
}

/**
 * 是否是 OPPO 系（OPPO / realme / 一加）。
 *
 * 这几家的 ROM 会把**后台应用的闹钟整体搬到 3 天后**（2026-09-21 在 realme RMX3800 /
 * Android 16 / realme UI 16 上实测：`dumpsys alarm` 里 `whenElapsed` 被直接改写，
 * 前台时又原样搬回来），表现就是「后台到点不提醒，回到 App 才补上」。
 * 它与用哪个闹钟 API 无关（`setAlarmClock` 也挡不住），唯一解药是系统里的白名单 ——
 * 「允许完全后台行为」可以直跳，见 [openOplusPowerConsumption]；「自启动」页因 OPLUS
 * 签名级权限拉不起来，只能在文案里写路径引导（见 [openAppSettings] 的说明）。
 */
private fun isOplusDevice(): Boolean {
    val brand = (Build.BRAND + Build.MANUFACTURER).lowercase()
    return brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus")
}

/**
 * 跳「应用耗电管理」。点进本应用后可开「允许完全后台行为」——
 * 2026-09-21 真机实测：这一项 + 自启动打开后，后台闹钟的 3 天延后立刻消失。
 *
 * ⚠️ **不能用组件名直跳**：`com.oplus.battery/com.oplus.powermanager.fuelgaue.PowerConsumptionActivity`
 * 声明了 `oplus.permission.OPLUS_COMPONENT_SAFE`（OPLUS 签名级权限），第三方应用显式启动会被
 * `SecurityException: Permission Denial` 拒掉 —— 实测连 shell（uid 2000）都起不来。
 * 改用标准 action `ACTION_POWER_USAGE_SUMMARY`：它解析到的**正是同一个页面**，且不受该权限限制。
 */
private fun openOplusPowerConsumption(context: Context) {
    val intent = Intent(Intent.ACTION_POWER_USAGE_SUMMARY).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        // 个别 ROM 没有这个页面时至少把应用详情页给出来，别让点击静默无效
        .onFailure { openAppSettings(context) }
}

/**
 * 跳本应用的系统详情页。
 *
 * 「自启动管理」（`com.oplus.battery/...startupapp.view.StartupAppListActivity`）同样要
 * OPLUS 签名级权限，第三方应用拉不起来，所以那一项只能在文案里写路径、给不出按钮。
 */
private fun appDetailsIntent(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
    }

private inline fun tryOpenSettings(open: () -> Unit): Boolean = try {
    open()
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

private fun openAppSettings(context: Context) {
    val intent = appDetailsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (!tryOpenSettings { context.startActivity(intent) }) {
        Toast.makeText(context, "无法打开应用详情，请在系统设置中手动打开", Toast.LENGTH_LONG).show()
    }
}

internal fun hasNotificationPermission(context: Context): Boolean =
    notificationBlock(context, AlarmReceiver.CHANNEL_ID) == null

@Composable
internal fun rememberNotificationRequest(onResult: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult() }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onResult() }
    return {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!hasNotificationPermission(context)) {
            val notifications = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            // 两个页面都用同一个结果回调，返回后再继续引导或应用待选间隔。
            if (!tryOpenSettings { settings.launch(notifications) } &&
                !tryOpenSettings { settings.launch(appDetailsIntent(context)) }
            ) {
                Toast.makeText(context, "无法打开通知设置，请在系统设置中手动开启通知", Toast.LENGTH_LONG).show()
                onResult()
            }
        } else {
            onResult()
        }
    }
}

/**
 * 是否已加入电池优化白名单（即系统不再限制它后台运行）。
 * 未加入时系统可能在后台清掉应用连同已排好的闹钟，而 prefs 里的开关仍是「开启」——
 * 界面看着正常，实际再也不会响。国产 ROM 尤其激进。
 */
private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

/**
 * 弹系统的「允许后台运行」对话框（即关闭电池优化）。
 * 国产 ROM 的自启动 / 后台运行开关没有公开 API，只能靠文案引导用户自己去设置里找，
 * 这里先把系统层面能做的做掉。
 */
private fun requestIgnoreBatteryOptimization(context: Context) {
    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = "package:${context.packageName}".toUri()
    }
    // 部分 ROM 会拦这个 intent，不能让 Compose 的点击回调跟着崩
    runCatching { context.startActivity(intent) }
}
