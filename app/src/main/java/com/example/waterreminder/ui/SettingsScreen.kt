package com.example.waterreminder.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.waterreminder.data.validAmount
import com.example.waterreminder.R
import com.example.waterreminder.ui.theme.LocalOptions
import com.example.waterreminder.widget.WaterWidgetProvider
import com.example.waterreminder.widget.WidgetSettingsActivity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(onBack: () -> Unit, onCheckUpdate: () -> Unit, onProfile: () -> Unit, onHistory: () -> Unit) {
    val context = LocalContext.current
    val model: BayViewModel = viewModel(factory = BayViewModel.factory(context))
    val home: HomeViewModel = viewModel(factory = HomeViewModel.factory(context))
    val goal by home.goal.collectAsStateWithLifecycle()
    val options = LocalOptions.current
    var dialog by remember { mutableStateOf("") }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.settings)) }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { pads ->
        Column(Modifier.fillMaxWidth().padding(pads).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 600.dp).padding(horizontal = 20.dp).fillMaxWidth()) {
                SettingsGroup("饮水") {
                    ActionRow("每日目标", "$goal ml") { dialog = "goal" }
                    ActionRow("快捷容量", options.amounts.joinToString(" / ") + " ml") { dialog = "cups" }
                    ActionRow("个人资料与初始引导", onClick = onProfile)
                }
                SettingsGroup("提醒") {
                    ReminderSection()
                    OptionSwitch("温柔提醒文案", options.gentle) { model.save(options.copy(gentle = it)) }
                }
                SettingsGroup("外观与陪伴") {
                    Spacer(Modifier.height(8.dp))
                    ChoiceRow(listOf("跟随系统", "浅色", "深色"), options.theme) { model.save(options.copy(theme = it)) }
                    if (Build.VERSION.SDK_INT >= 31) {
                        OptionSwitch("使用系统动态配色", options.dynamicColor) { model.save(options.copy(dynamicColor = it)) }
                    }
                    OptionSwitch("潮汐湾 · 记录日解锁伙伴", options.bay) { model.save(options.copy(bay = it)) }
                    OptionSwitch("减少动画", !options.motion) { model.save(options.copy(motion = !it)) }
                    OptionSwitch("记录时触觉反馈", options.haptic) { model.save(options.copy(haptic = it)) }
                }
                var ids by remember { mutableStateOf(emptyList<Int>()) }
                LifecycleResumeEffect(context) {
                    ids = AppWidgetManager.getInstance(context)
                        .getAppWidgetIds(ComponentName(context, WaterWidgetProvider::class.java)).toList()
                    onPauseOrDispose { }
                }
                if (ids.isNotEmpty()) {
                    SettingsGroup("桌面组件") {
                        ids.forEach { id ->
                            ActionRow("组件 $id", "单键容量、外观和伙伴") {
                                context.startActivity(Intent(context, WidgetSettingsActivity::class.java)
                                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                            }
                        }
                    }
                }
                SettingsGroup("数据与隐私") {
                    ActionRow("历史记录与 CSV 导出", onClick = onHistory)
                    Text("应用不主动上传饮水记录。Android 可按系统设置备份或迁移本地数据。CSV 会保存至你指定的位置。",
                        Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SettingsGroup("关于") {
                    ActionRow("检查更新", onClick = onCheckUpdate)
                    ActionRow("关于喝水提醒") { dialog = "about" }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    val dismiss = { dialog = "" }
    when (dialog) {
        "goal" -> GoalDialog(goal, dismiss, home::saveGoal)
        "about" -> AboutDialog(dismiss, { dismiss(); onCheckUpdate() }, { dismiss(); onProfile() })
        "cups" -> {
            val text = remember { options.amounts.map { it.toString() }.toMutableStateList() }
            val values = text.map { it.toIntOrNull() ?: 0 }
            AlertDialog(onDismissRequest = dismiss, title = { Text("快捷容量") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("首页、下一条提醒和宽桌面组件共用这三档容量，每档 1–5000 ml。")
                        text.forEachIndexed { i, value ->
                            OutlinedTextField(value, { text[i] = it.filter(Char::isDigit) },
                                label = { Text("第 ${i + 1} 档 (ml)") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                isError = !validAmount(values[i]))
                        }
                    }
                },
                confirmButton = { TextButton(enabled = values.all(::validAmount), onClick = {
                    model.save(options.copy(amounts = values)); dismiss()
                }) { Text("保存") } },
                dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
        }
    }
}

@Composable
private fun SettingsGroup(text: String, content: @Composable ColumnScope.() -> Unit) {
    Text(text, Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = content)
    }
}

@Composable
internal fun OptionSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
internal fun ChoiceRow(labels: List<String>, selected: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surfaceVariant)
        .padding(4.dp).selectableGroup()) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                .background(if (active) colors.surface else colors.surfaceVariant)
                .selectable(active, role = Role.Tab, onClick = { select(index) })
                .heightIn(min = 46.dp).padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) colors.primary else colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ActionRow(label: String, detail: String = "", onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
