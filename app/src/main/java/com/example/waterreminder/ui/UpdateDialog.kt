package com.example.waterreminder.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.waterreminder.data.remote.*
import kotlinx.coroutines.launch

@Composable
fun UpdateDialog(info: UpdateInfo, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("发现新版本 " + info.versionName) },
        text = { Text(info.changelog, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { Button(onClick = onConfirm) { Text("下载更新") } },
        dismissButton = { if (!info.forceUpdate) TextButton(onClick = onDismiss) { Text("稍后") } }
    )
}

@Composable
internal fun UpdateHost(activity: ComponentActivity, content: @Composable (() -> Unit) -> Unit) {
    val checker = remember(activity) { UpdateChecker(activity) }
    val coordinator = UpdateDownloadCoordinator
    val state by coordinator.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var offer by remember { mutableStateOf<UpdateInfo?>(null) }
    var showStatus by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }

    suspend fun check(manual: Boolean) {
        if (checking) return
        if (state != DownloadState.Idle) {
            showStatus = true
            return
        }
        checking = true
        try {
            when (val result = checker.checkForUpdate(manual)) {
                is UpdateCheckResult.Available -> offer = result.info
                UpdateCheckResult.UpToDate -> if (manual) Toast.makeText(activity, "已是最新版本", Toast.LENGTH_SHORT).show()
                UpdateCheckResult.Failed -> failed = manual
            }
        } finally {
            checking = false
        }
    }

    LaunchedEffect(Unit) { check(false) }
    LaunchedEffect(state) {
        if (state is DownloadState.Problem || state == DownloadState.Ready) showStatus = true
    }
    content { scope.launch { check(true) } }

    if (failed) {
        AlertDialog(
            onDismissRequest = { failed = false },
            title = { Text("无法确认更新") },
            text = { Text("网络不可用或发布信息未通过完整性检查。已停止应用内下载。") },
            confirmButton = {
                TextButton(onClick = {
                    failed = false
                    try {
                        activity.startActivity(Intent(Intent.ACTION_VIEW, (RELEASES_PAGE + "/latest").toUri()))
                    } catch (e: android.content.ActivityNotFoundException) {
                        Toast.makeText(activity, "找不到浏览器", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("查看正式发布页") }
            },
            dismissButton = { TextButton(onClick = { failed = false }) { Text("关闭") } }
        )
    } else if (state == DownloadState.Idle) {
        offer?.let { info ->
            UpdateDialog(info, { if (!info.forceUpdate) offer = null }) {
                checker.downloadAndInstall(info.apkUrl, info.sha256)
                offer = null
                showStatus = true
            }
        }
    } else if (showStatus) {
        val busy = state == DownloadState.Verifying
        val ready = state == DownloadState.Ready
        val error = state as? DownloadState.Problem
        AlertDialog(
            onDismissRequest = { showStatus = false },
            title = { Text(when {
                busy -> "正在校验安装包"
                ready -> "更新已下载"
                error != null -> "更新未完成"
                else -> "正在下载更新"
            }) },
            text = {
                Column {
                    if (busy || state == DownloadState.Downloading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(error?.message ?: if (ready) "将核对文件摘要、包名及版本，再打开系统安装器。"
                        else "可稍后从设置中的检查更新继续。")
                }
            },
            confirmButton = {
                if (ready) Button(onClick = {
                    if (!checker.checkInstallPermission()) checker.requestInstallPermission()
                    else {
                        scope.launch { coordinator.install(activity) }
                    }
                }) { Text("校验并安装") }
                else TextButton(onClick = { showStatus = false }) { Text("稍后") }
            },
            dismissButton = {
                if (!busy) TextButton(onClick = { coordinator.cancel(activity) }) {
                    Text(if (error != null) "清除并关闭" else "取消更新")
                }
            }
        )
    }
}
