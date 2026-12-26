package com.example.waterreminder.ui

import android.database.sqlite.SQLiteException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.waterreminder.R
import com.example.waterreminder.data.DrinkType
import com.example.waterreminder.data.WaterRecord
import com.example.waterreminder.data.WaterStats
import com.example.waterreminder.data.WeeklyReport
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.factory(context))
    val goal by viewModel.goals.collectAsStateWithLifecycle(initialValue = viewModel.currentGoal())
    val snackbarHostState = remember { SnackbarHostState() }
    var retry by remember { mutableIntStateOf(0) }
    var unavailable by remember(retry) { mutableStateOf(false) }
    val allTotals = viewModel.allDailyTotals().collectRecords(retry) { unavailable = true }
    val today = rememberToday()
    var pinnedDate by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedDate = pinnedDate ?: today.toString()
    val selectedRecords = remember(selectedDate) { viewModel.recordsByDate(selectedDate) }
        .collectRecords(retry) { unavailable = true }
    val selectedTotal = allTotals?.firstOrNull { it.recordDate == selectedDate }?.total ?: 0
    var clearTarget by remember(today) { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var year by rememberSaveable { mutableIntStateOf(today.year) }
    val report = remember(allTotals, today, goal) { WeeklyReport.from(allTotals.orEmpty(), today, goal) }
    val streak = remember(allTotals, today, goal) { WaterStats.computeStreak(allTotals.orEmpty(), goal, today) }
    fun select(date: LocalDate) { pinnedDate = if (date == today) null else date.toString() }

    fun changeRecords(action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (e: SQLiteException) {
                snackbarHostState.showSnackbar("无法修改记录，请检查可用存储空间")
            }
        }
    }

    fun deleteRecord(record: WaterRecord) {
        changeRecords {
            viewModel.deleteRecord(record)
            val result = snackbarHostState.showSnackbar(
                message = "已删除 ${DrinkType.byId(record.drinkType).label} ${record.amount} ml",
                actionLabel = "撤销",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoDelete(record)
            }
        }
    }

    // CSV 导出：SAF CreateDocument 零权限；用户取消（uri == null）静默返回
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val count = viewModel.exportCsv(uri)
                    Toast.makeText(context, "已导出 $count 条记录", Toast.LENGTH_SHORT).show()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, "导出失败：${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { FeedbackHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { exportLauncher.launch(exportFileName(today)) }) { Text("导出 CSV") }
                    if (!unavailable && selectedDate == today.toString() && !selectedRecords.isNullOrEmpty()) {
                        IconButton(onClick = { clearTarget = selectedDate }) {
                            Icon(Icons.Default.Delete, "清空今日", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (unavailable) {
            TextButton(onClick = { retry++ }, modifier = Modifier.padding(padding)) { Text("记录读取失败，点按重试") }
            return@Scaffold
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 840.dp
            val chart: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChoiceRow(listOf("周", "月", "年"), tab) { tab = it }
                    if (allTotals == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else Surface(shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = if (tab == 1) 6.dp else 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (tab) {
                                0 -> {
                                    WeeklyStatsSection(report.days, goal, today, report.summary, ::select)
                                    val delta = report.change?.let { if (it >= 0) " · 较前 7 天 +$it ml" else " · 较前 7 天 $it ml" }.orEmpty()
                                    Text("合计 ${report.total} ml · 记录 ${report.summary.loggedDays} 天$delta",
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                                1 -> CalendarView(allTotals.orEmpty(), selectedDate, goal, today, { tab = 0 }) {
                                    select(LocalDate.parse(it))
                                }
                                else -> YearHeatmap(year, today, allTotals.orEmpty(), goal, LocalDate.parse(selectedDate),
                                    { year = it }, ::select, { select(it); tab = 1 })
                            }
                            Text("按当前目标 $goal ml 回算 · 连续达标 $streak 天", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            val records: @Composable (Modifier) -> Unit = { modifier ->
                LazyColumn(modifier, contentPadding = PaddingValues(bottom = 32.dp)) {
                    if (!wide) item("chart") { chart() }
                    item("date") {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(formatDateDisplay(selectedDate, today), Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleLarge)
                                if (pinnedDate != null) TextButton(onClick = { select(today) }) { Text("回到今天") }
                            }
                            if (allTotals != null) Text("折算补水 $selectedTotal ml",
                                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    when {
                        selectedRecords == null -> item { LinearProgressIndicator() }
                        selectedRecords.isEmpty() -> item {
                            Surface(shape = MaterialTheme.shapes.large) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                                    Text("这一天还没有记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        else -> items(selectedRecords, key = { it.id }) { record ->
                            Surface(shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(bottom = 7.dp)) {
                                Box(Modifier.padding(horizontal = 10.dp)) {
                                    SwipeDismissRecordItem(record, { deleteRecord(record) }, { deleteRecord(record) })
                                }
                            }
                        }
                    }
                }
            }
            if (wide) Row(Modifier.widthIn(max = 1140.dp).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { chart() }
                records(Modifier.weight(1f))
            } else records(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp))
        }
    }

    clearTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { clearTarget = null },
            icon = {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("清空今日记录") },
            text = { Text("确定要清空 $target 的所有喝水记录吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        changeRecords {
                            if (!viewModel.clearToday(target)) snackbarHostState.showSnackbar("日期已变化，未清空记录")
                        }
                        clearTarget = null
                    }
                ) {
                    Text("确定", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { clearTarget = null }) {
                    Text("取消")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }
}

/** 导出文件名：water_records_20261007.csv */
private fun exportFileName(today: LocalDate): String =
    "water_records_" + today.format(DateTimeFormatter.ofPattern("yyyyMMdd")) + ".csv"
