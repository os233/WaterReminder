package com.example.waterreminder.data.remote

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.util.UUID

/** 所有系统下载操作在同一个锁内串行化。进程重启只信系统队列和私有会话。 */
internal object UpdateDownloadCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val current = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state = current.asStateFlow()
    private var registered = false
    private const val TAG = "WaterReminder"
    private const val MIME = "application/vnd.android.package-archive"

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
            if (id < 0) return
            val pending = goAsync()
            scope.launch {
                try {
                    // 广播只触发短查询，不能等待文件校验或后台启动安装器。
                    withTimeoutOrNull(5000) {
                        operate(context) { if (session?.id == id) reconcile() }
                    }
                } finally {
                    pending.finish()
                }
            }
        }
    }

    fun resume(context: Context) = submit(context) { reconcile() }
    fun cancel(context: Context) = submit(context) { clear() }
    fun start(context: Context, info: UpdateInfo) = submit(context) {
        val digest = info.sha256
        if (digest == null || !validDigest(digest) || !isOfficialApk(info.versionName, info.apkUrl)) {
            current.value = DownloadState.Problem("更新信息不完整，无法下载")
            return@submit
        }
        if (session != null) {
            reconcile()
            return@submit
        }
        val next = UpdateDownloadSession(-1, "water-" + UUID.randomUUID() + ".apk",
            info.versionCode, info.versionName, digest, System.currentTimeMillis())
        // 先落盘再入队。中间被杀可按唯一目标文件恢复系统 ID。
        save(next)
        listen()
        val request = DownloadManager.Request(next.url.toUri())
            .setTitle("喝水提醒更新")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, next.file)
            .setMimeType(MIME)
        save(next.copy(id = manager.enqueue(request)))
        reconcile()
    }

    private fun submit(context: Context, block: Queue.() -> Unit) {
        val app = context.applicationContext
        scope.launch { operate(app, block) }
    }

    private suspend fun operate(context: Context, block: Queue.() -> Unit) {
        mutex.withLock {
            try {
                Queue(context.applicationContext).block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // DownloadManager 在被禁用、存储卸载或 Binder 异常时可能抛不同异常。
                Log.w(TAG, "download service: " + e.javaClass.simpleName)
                current.value = DownloadState.Problem("无法访问下载或存储，请检查系统后重试")
            }
        }
    }

    suspend fun install(activity: ComponentActivity) {
        if (!current.compareAndSet(DownloadState.Ready, DownloadState.Verifying)) return
        var uri: Uri? = null
        try {
            withContext(Dispatchers.IO) {
                operate(activity) {
                    val file = reconcile(verifying = true) ?: return@operate
                    val saved = checkNotNull(session)
                    if (!saved.digest.equals(sha256Of(file), ignoreCase = true)) {
                        clear("安装包校验失败，请重新下载")
                        return@operate
                    }
                    val pm = app.packageManager
                    val archive = pm.getPackageArchiveInfo(file.path, 0)
                    if (!packageMatches(saved, app.packageName, archive?.packageName, archive?.code,
                            pm.getPackageInfo(app.packageName, 0).code, archive?.versionName)) {
                        clear("安装包名称或版本不匹配，请重新检查更新")
                        return@operate
                    }
                    uri = FileProvider.getUriForFile(app, app.packageName + ".fileprovider", file)
                }
            }
            val target = uri ?: return
            if (current.value != DownloadState.Verifying ||
                !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
            if (!activity.packageManager.canRequestPackageInstalls()) {
                UpdateChecker(activity).requestInstallPermission()
                return
            }
            activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(target, MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: android.content.ActivityNotFoundException) {
            current.value = DownloadState.Problem("找不到系统安装器")
        } catch (e: SecurityException) {
            current.value = DownloadState.Problem("系统拒绝安装，请检查安装权限")
        } finally {
            current.compareAndSet(DownloadState.Verifying, DownloadState.Ready)
        }
    }

    @Suppress("DEPRECATION")
    private val PackageInfo.code: Long
        get() = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

    private class Queue(val app: Context) {
        val manager by lazy { requireNotNull(app.getSystemService(DownloadManager::class.java)) }
        private val prefs = app.getSharedPreferences("update_session", Context.MODE_PRIVATE)
        var session = UpdateDownloadSession.load(prefs)
            private set

        fun save(value: UpdateDownloadSession) {
            if (!value.save(prefs)) throw IOException("session")
            session = value
        }

        fun listen() {
            if (registered) return
            ContextCompat.registerReceiver(app, receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_EXPORTED)
            registered = true
        }

        private fun stopListening() {
            if (registered) {
                app.unregisterReceiver(receiver)
                registered = false
            }
        }

        private fun file(s: UpdateDownloadSession) = File(
            app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: throw IOException("storage"), s.file
        )

        fun clear(message: String? = null) {
            stopListening()
            session?.let { s ->
                // 系统队列可能被清空后重建。不能只凭旧 ID 删除其他下载。
                if (lookup(s, target = file(s)) != null) manager.remove(checkNotNull(session).id)
                val target = file(s)
                if (target.exists() && !target.delete()) {
                    current.value = DownloadState.Problem("无法删除临时安装包，请检查存储后重试")
                    return
                }
            }
            if (!prefs.edit().clear().commit()) throw IOException("session")
            session = null
            current.value = if (message == null) DownloadState.Idle else DownloadState.Problem(message)
        }

        private fun lookup(s: UpdateDownloadSession, target: File): Int? {
            val query = DownloadManager.Query()
            if (s.id >= 0) query.setFilterById(s.id)
            val cursor = manager.query(query) ?: throw IOException("query")
            var status: Int? = null
            cursor.use {
                while (it.moveToNext()) {
                    val id = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_ID))
                    val local = it.getString(it.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
                    val source = it.getString(it.getColumnIndexOrThrow(DownloadManager.COLUMN_URI))
                    val result = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val pending = result == DownloadManager.STATUS_PENDING || result == DownloadManager.STATUS_RUNNING ||
                        result == DownloadManager.STATUS_PAUSED
                    val uri = local?.toUri()
                    if (uri != null && (uri.scheme != "file" || !uri.authority.isNullOrEmpty())) continue
                    if (!s.owns(id, source, uri?.path, target.path, pending)) continue
                    if (s.id < 0) save(s.copy(id = id))
                    status = result
                    break
                }
            }
            return status
        }

        fun reconcile(verifying: Boolean = false): File? {
            if (!verifying && current.value == DownloadState.Verifying) return null
            val s = session ?: return null
            if (s.code <= app.packageManager.getPackageInfo(app.packageName, 0).code) {
                clear()
                return null
            }
            val target = file(s)
            when (lookup(s, target)) {
                DownloadManager.STATUS_PAUSED, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING -> {
                    listen()
                    current.value = DownloadState.Downloading
                }
                DownloadManager.STATUS_SUCCESSFUL -> {
                    stopListening()
                    if (!target.isFile) clear("找不到安装包，请重新下载")
                    else {
                        if (!verifying) current.value = DownloadState.Ready
                        return target
                    }
                }
                else -> clear("下载失败或已取消，请重试")
            }
            return null
        }
    }
}
