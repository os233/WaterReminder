package com.example.waterreminder.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.waterreminder.R
import com.example.waterreminder.data.*
import com.example.waterreminder.image
import com.example.waterreminder.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BayScreen(onBack: () -> Unit) {
    val model: BayViewModel = viewModel(factory = BayViewModel.factory(LocalContext.current))
    var retry by remember { mutableIntStateOf(0) }
    var unavailable by remember(retry) { mutableStateOf(false) }
    val totals = model.totals.collectRecords(retry) { unavailable = true }
    val today = rememberToday()
    val options = LocalOptions.current
    val bay = remember(totals, today) { BayProgress.from(totals.orEmpty(), today) }
    var detail by remember { mutableStateOf<Visitor?>(null) }

    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.bay)) }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
        })
    }) { insets ->
        if (unavailable) {
            TextButton(onClick = { retry++ }, modifier = Modifier.padding(insets)) { Text("记录读取失败，点按重试") }
            return@Scaffold
        }
        if (totals == null) {
            LinearProgressIndicator(Modifier.padding(insets).fillMaxWidth())
            return@Scaffold
        }
        Column(Modifier.padding(insets).fillMaxSize().background(Ink).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            CompositionLocalProvider(LocalContentColor provides Foam) {
                Column(Modifier.widthIn(max = 660.dp).fillMaxWidth()) {
                    val featured = bay.selected(options.visitor)
                    Box(Modifier.fillMaxWidth().height(208.dp)) {
                        TideProgress(1f, featured, 0, Modifier.fillMaxSize(), scene = true)
                        val anchors = listOf(Alignment.TopStart, Alignment.BottomEnd, Alignment.TopEnd,
                            Alignment.BottomCenter, Alignment.BottomStart, Alignment.CenterEnd)
                        bay.found.filter { it != featured }.forEach { item ->
                            Image(painterResource(item.image), null, Modifier.align(anchors[item.ordinal])
                                .padding(horizontal = 28.dp, vertical = 18.dp).size(56.dp))
                        }
                    }
                    Column(Modifier.padding(start = 22.dp, top = 12.dp, end = 22.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("相遇 ${bay.days} 天", style = MaterialTheme.typography.headlineMedium)
                        Text("有记录的日子，每天只算一次。中断不会扣除，删除记录后按实际天数更新。", color = Shallows)
                        HorizontalDivider(color = NightBlue.copy(alpha = .3f))
                        Text("图鉴   ${bay.found.size} / ${Visitor.entries.size}", style = MaterialTheme.typography.titleLarge)
                        Visitor.entries.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth()) {
                                row.forEach { item ->
                                    val unlocked = item in bay.found
                                    Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                                        .clickable { detail = item }.padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally) {
                                        Image(painterResource(item.image), null, Modifier.size(72.dp),
                                            colorFilter = if (unlocked) null else ColorFilter.tint(NightBlue.copy(alpha = .42f)))
                                        Text(if (unlocked) item.label else "第 ${item.days} 天")
                                        if (item == featured) Text("正在陪伴", color = Sun, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = NightBlue.copy(alpha = .3f))
                        Text(bay.next?.let { "第 ${it.days} 天 · 新访客" } ?: "海湾里的朋友都到齐了。",
                            color = Shallows, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }

    detail?.let { item ->
        val unlocked = item in bay.found
        AlertDialog(onDismissRequest = { detail = null },
            title = { Text(if (unlocked) item.label else "等待相遇") },
            text = { Text(if (unlocked) item.story else "累计记录 ${item.days} 天即可发现，不必连续。") },
            confirmButton = {
                if (unlocked) TextButton(onClick = {
                    model.save(options.copy(visitor = item))
                    detail = null
                }) { Text("在首页陪伴我") }
            }, dismissButton = { TextButton(onClick = { detail = null }) { Text("关闭") } })
    }
}
