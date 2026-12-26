package com.example.waterreminder.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.waterreminder.R
import com.example.waterreminder.data.*
import com.example.waterreminder.image
import com.example.waterreminder.ui.theme.LocalOptions
import kotlinx.coroutines.launch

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
    var preview by rememberSaveable { mutableStateOf<Visitor?>(null) }
    var locked by remember { mutableStateOf<Visitor?>(null) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.bay)) }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
        }, actions = {
            Text("相遇 ${bay.days} 天", Modifier.padding(end = 20.dp), color = colors.primary,
                style = MaterialTheme.typography.titleMedium)
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background))
    }) { insets ->
        if (unavailable) {
            TextButton(onClick = { retry++ }, modifier = Modifier.padding(insets)) { Text("记录读取失败，点按重试") }
            return@Scaffold
        }
        if (totals == null) {
            LinearProgressIndicator(Modifier.padding(insets).fillMaxWidth())
            return@Scaffold
        }
        val featured = bay.selected(options.visitor)
        val visitor = preview?.takeIf { it in bay.found } ?: featured
        Column(Modifier.padding(insets).fillMaxSize().verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)) {
                    TideProgress(visitor, 0L, Modifier.fillMaxWidth().height(if (isCompactViewport()) 196.dp else 262.dp),
                        gallery = true)
                    if (visitor != null) {
                        Text("左右滑动旋转", Modifier.align(Alignment.TopStart).padding(12.dp)
                            .background(Color(0xA800233B), MaterialTheme.shapes.medium)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.bodySmall, color = Color.White)
                    }
                }
                if (visitor != null) {
                    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(visitor.label, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        if (visitor == featured) {
                            Icon(Icons.Default.Check, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Text(" 正在陪伴", color = colors.primary, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Button(onClick = { model.save(options.copy(visitor = visitor)) }) { Text("在首页陪伴我") }
                        }
                    }
                    Text(visitor.story, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                } else {
                    Text("记录第一杯水，遇见第一位伙伴。", style = MaterialTheme.typography.titleMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("伙伴图鉴", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Text("${bay.found.size} / ${Visitor.entries.size}", style = MaterialTheme.typography.titleMedium,
                        color = colors.primary)
                }
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Visitor.entries.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { item ->
                                val unlocked = item in bay.found
                                val selected = visitor == item
                                val shape = MaterialTheme.shapes.large
                                Column(Modifier.weight(1f).clip(shape)
                                    .background(if (selected) colors.primaryContainer else colors.surface)
                                    .then(if (selected) Modifier.border(1.5.dp, colors.primary, shape) else Modifier)
                                    .selectable(selected, role = Role.RadioButton) {
                                        if (unlocked) {
                                            preview = item
                                            scope.launch {
                                                if (options.motion) scroll.animateScrollTo(0) else scroll.scrollTo(0)
                                            }
                                        } else locked = item
                                    }.padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Image(painterResource(item.image), null, Modifier.size(76.dp),
                                            colorFilter = if (unlocked) null else ColorFilter.tint(colors.outlineVariant))
                                        if (!unlocked) Icon(Icons.Default.Lock, null, Modifier.size(17.dp), tint = colors.outline)
                                    }
                                    Text(if (unlocked) item.label else "第 ${item.days} 天",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Text(bay.next?.let { "再记录 ${it.days - bay.days} 天，就能遇见新伙伴。" } ?: "海湾里的朋友都到齐了。",
                    style = MaterialTheme.typography.titleMedium)
                Text("每天只算一次，中断不会扣除。删除记录后按实际天数更新。", Modifier.padding(bottom = 26.dp),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
    locked?.let { item ->
        AlertDialog(onDismissRequest = { locked = null }, title = { Text("等待相遇") },
            text = { Text("累计记录 ${item.days} 天即可发现，不必连续。") },
            confirmButton = { TextButton(onClick = { locked = null }) { Text("知道了") } })
    }
}
