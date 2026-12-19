package com.example.waterreminder.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.waterreminder.data.UserPrefs
import com.example.waterreminder.data.validAmount
import com.example.waterreminder.ui.ChoiceRow
import com.example.waterreminder.ui.OptionSwitch
import com.example.waterreminder.ui.theme.WaterReminderTheme
import kotlinx.coroutines.launch

class WidgetSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, WaterWidgetProvider::class.java)
        if (id !in manager.getAppWidgetIds(provider)) {
            finish()
            return
        }
        val initial = WidgetPreferences.read(this, id)
        enableEdgeToEdge()
        setContent {
            var theme by rememberSaveable { mutableIntStateOf(initial.theme) }
            var show by rememberSaveable { mutableStateOf(initial.companionVisible) }
            var cup by rememberSaveable { mutableStateOf(initial.cup.toString()) }
            var saving by remember { mutableStateOf(false) }
            val amount = cup.toIntOrNull() ?: 0
            WaterReminderTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("桌面组件 · $id", style = MaterialTheme.typography.headlineMedium)
                        ChoiceRow(listOf("跟随系统", "浅色", "深色"), theme) { theme = it }
                        OptionSwitch("潮汐湾开启时展示伙伴", show) { show = it }
                        OutlinedTextField(cup, { cup = it.filter(Char::isDigit) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            label = { Text("紧凑组件的单键容量 (ml)") }, isError = !validAmount(amount))
                        Text("请填写 1–5000 ml。宽组件显示应用内的三档容量，当前为 " +
                            UserPrefs.options(this@WidgetSettingsActivity).amounts.joinToString(" / ") + " ml。")
                        Button(enabled = validAmount(amount) && !saving, onClick = {
                            if (id !in manager.getAppWidgetIds(provider)) {
                                finish()
                                return@Button
                            }
                            saving = true
                            WidgetPreferences(theme, show, amount).save(this@WidgetSettingsActivity, id)
                            lifecycleScope.launch {
                                WaterWidgetUpdater.refresh(applicationContext)
                                setResult(RESULT_OK, result)
                                finish()
                            }
                        }) { Text("保存组件") }
                        TextButton(onClick = { finish() }) { Text("取消") }
                    }
                }
            }
        }
    }
}
