package com.example.waterreminder.data.remote

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

/** logcat 统一 tag：用户报障时 `adb logcat -s WaterReminder` 即可取到本应用全部诊断日志 */
private const val TAG = "WaterReminder"

/** 一次检查的结果。手动检查要区分「确实最新」和「没查到」，所以不用 null 表示两者。 */
sealed interface UpdateCheckResult {
    /** 有可用更新 */
    data class Available(val info: UpdateInfo) : UpdateCheckResult

    /** 已是最新；被节流跳过时也返回这个（自动检查对两者都是「不提示」） */
    data object UpToDate : UpdateCheckResult

    /** 没查到：断网、HTTP 非 2xx、JSON 结构不符、字段非法 */
    data object Failed : UpdateCheckResult
}

/**
 * 更新检查与安装。
 *
 * 版本信息读的是 GitHub Pages 上的 `version.json` —— 一个由 CI 在发版时自动生成的静态
 * 发布 Manifest，**不是** GitHub Releases API。
 *
 * 为什么不用 API：
 *  - 未认证的 API 只有 60 次/小时，且配额**按出口 IP 共享**，公司 / 校园网 / 运营商 NAT
 *    下很容易被别人的请求用光，拿到 403 之后更新检查就静默失败了；
 *  - Release 的说明就是 `version.json` 里的 changelog（CI 建 Release 时灌进去的），
 *    绕道 API 拿不到任何 `version.json` 里没有的东西，还要多吃一次配额；
 *  - 静态文件在 CDN 上，没有配额，App 也不必猜 API 的响应结构。
 *
 * 解析对每个字段都显式校验，缺失或非法一律返回 [UpdateCheckResult.Failed] —— 不用 Gson
 * 直接反序列化，因为那样缺字段会被静默填成 0/null，表现为「永远没有更新」。
 */
class UpdateChecker(context: Context) {
    private val context = context.applicationContext

    @Volatile private var verifiedUpdate: UpdateInfo? = null

    companion object {
        private val client by lazy { OkHttpClient() }
        private const val VERSION_JSON_URL =
            "https://os233.github.io/WaterReminder/version.json"

        private const val PREFS = "update_prefs"
        private const val KEY_LAST_CHECK = "last_check_at"

        /** 自动检查的最小间隔。静态文件没有配额限制，但也没必要每次启动都打 */
        private const val CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L
    }

    /**
     * 检查是否有新版本。
     *
     * 距上次成功检查不足 [CHECK_INTERVAL_MS] 时直接返回 [UpdateCheckResult.UpToDate]；
     * [force] 为 true（手动检查）则忽略节流。
     * 任何失败都只返回 [UpdateCheckResult.Failed]，不抛异常 ——
     * 更新检查失败不等于 App 运行失败。
     */
    suspend fun checkForUpdate(force: Boolean = false): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val lastCheck = prefs.getLong(KEY_LAST_CHECK, 0L)
            if (!force && System.currentTimeMillis() - lastCheck < CHECK_INTERVAL_MS) {
                return@withContext UpdateCheckResult.UpToDate
            }

            verifiedUpdate = null
            val request = Request.Builder()
                .url(VERSION_JSON_URL)
                .header("User-Agent", "WaterReminder")
                .build()

            val body = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    // 不带响应体，只记状态码 —— 足以区分 404（清单没发布）和 403（代理拦截）
                    Log.w(TAG, "update check: HTTP ${response.code}")
                    return@withContext UpdateCheckResult.Failed
                }
                response.body?.string() ?: return@withContext UpdateCheckResult.Failed
            }

            // 只在真的得到检查结果（非 Failed）才记时间；2xx 但 JSON 坏掉也算失败，
            // 不能把它记成「已检查」，否则坏清单会压住后续重试 12 小时
            val result = parseVersionJson(body, currentVersionCode())
            verifiedUpdate = (result as? UpdateCheckResult.Available)?.info
            if (result != UpdateCheckResult.Failed) {
                prefs.edit { putLong(KEY_LAST_CHECK, System.currentTimeMillis()) }
            }
            result
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "update check failed", e)
            UpdateCheckResult.Failed
        }
    }

    /** 装机版本号；API 28+ 用 longVersionCode，更低版本回退到已废弃的 versionCode。 */
    private fun currentVersionCode(): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    fun checkInstallPermission(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun requestInstallPermission() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = "package:${context.packageName}".toUri()
            // 与 AlarmManagerHelper.openAlarmSettings 同款：本类也可能被非 Activity
            // context 构造（receiver / 将来收进 ViewModel），非 Activity context 启动
            // Activity 缺 NEW_TASK 会抛 AndroidRuntimeException
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // 部分 ROM 会拦这个 intent，不让点击回调跟着崩
        try {
            context.startActivity(intent)
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "请在系统设置中允许安装应用", Toast.LENGTH_LONG).show()
        } catch (e: SecurityException) {
            Toast.makeText(context, "系统阻止打开安装设置", Toast.LENGTH_LONG).show()
        }
    }

    /** 保留旧调用入口。只有当前已通过清单校验的包才能进入系统下载队列。 */
    fun downloadAndInstall(apkUrl: String, expectedSha256: String? = null) {
        val info = verifiedUpdate
        if (info == null || info.apkUrl != apkUrl || info.sha256 != expectedSha256) return
        UpdateDownloadCoordinator.start(context, info)
    }
}

internal const val RELEASES_PAGE = "https://github.com/os233/WaterReminder/releases"

internal fun officialApkUrl(version: String): String =
    "$RELEASES_PAGE/download/v$version/WaterReminder_v${version}_release.apk"

internal fun isOfficialApk(version: String, url: String): Boolean =
    version.matches(Regex("[0-9]+([.][0-9]+){2}")) && url == officialApkUrl(version)

internal fun validDigest(value: String?) =
    value != null && value.length == SHA256_HEX_LENGTH && value.all { it.isHexDigit() }

/** SHA-256 十六进制摘要的长度 */
private const val SHA256_HEX_LENGTH = 64

/**
 * 解析 `version.json`。字段缺失或非法一律判为失败，宁可说「没查到」也不猜。
 * 做成注入本机版本号的纯函数，逐字段校验规则可以在 JVM 单元测试里直接验证。
 */
internal fun parseVersionJson(json: String, currentVersionCode: Long): UpdateCheckResult {
    val root = JsonParser.parseString(json).asJsonObject

    val versionCode = root.intOrNull("versionCode") ?: return UpdateCheckResult.Failed
    if (versionCode <= 0) return UpdateCheckResult.Failed

    val versionName = root.stringOrNull("versionName")?.takeIf { it.isNotBlank() }
        ?: return UpdateCheckResult.Failed

    val apkUrl = root.stringOrNull("apkUrl") ?: return UpdateCheckResult.Failed
    // 更新包只允许走 HTTPS，拒绝任何明文下载
    if (!isOfficialApk(versionName, apkUrl)) return UpdateCheckResult.Failed
    val sha256 = root.stringOrNull("sha256")?.takeIf(::validDigest)
        ?: return UpdateCheckResult.Failed

    if (versionCode <= currentVersionCode) return UpdateCheckResult.UpToDate

    return UpdateCheckResult.Available(
        UpdateInfo(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = apkUrl,
            changelog = root.stringOrNull("changelog").orEmpty(),
            sha256 = sha256,
            forceUpdate = root.booleanOrNull("forceUpdate") ?: false
        )
    )
}

/**
 * 计算文件的 SHA-256（小写十六进制）；读失败返回 null，由调用方记日志并删包。
 * 保持纯函数、不打日志：JVM 单元测试直接调用本函数，android.util.Log 在测试 JVM 上未 mock。
 */
internal fun sha256Of(file: File): String? = try {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { stream ->
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }
} catch (_: Exception) {
    null
}

/** 取 JSON 字段的字符串值；字段缺失或是 null 时返回 null（而不是抛异常）。 */
private fun JsonObject.stringOrNull(key: String): String? {
    val element = get(key) ?: return null
    return if (element.isJsonPrimitive && element.asJsonPrimitive.isString) element.asString else null
}

/** 取 JSON 字段的整数值；字段缺失、是 null 或不是数字时返回 null（而不是当成 0）。 */
private fun JsonObject.intOrNull(key: String): Int? {
    val element = get(key) ?: return null
    if (!element.isJsonPrimitive) return null
    val primitive = element.asJsonPrimitive
    return if (primitive.isNumber) primitive.asString.toIntOrNull() else null
}

/** 取 JSON 字段的布尔值；字段缺失、是 null 或不是布尔时返回 null。 */
private fun JsonObject.booleanOrNull(key: String): Boolean? {
    val element = get(key) ?: return null
    if (!element.isJsonPrimitive) return null
    val primitive = element.asJsonPrimitive
    return if (primitive.isBoolean) primitive.asBoolean else null
}

/** `Char.isDigit()` 只认 0-9 和 Unicode 数字，摘要得限定 ASCII 十六进制字符。 */
private fun Char.isHexDigit(): Boolean =
    this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
