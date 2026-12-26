package com.example.waterreminder.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import com.example.waterreminder.data.observe

/** logcat 统一 tag：用户报障时 `adb logcat -s WaterReminder` 即可取到本应用全部诊断日志 */
private const val TAG = "WaterReminder"

class AlarmManagerHelper(private val context: Context) {
    private val alarmManager = context.getSystemService<AlarmManager>()!!

    companion object {
        const val PREFS_NAME = "water_reminder_prefs"
        const val KEY_INTERVAL = "reminder_interval_hours"
        const val KEY_ENABLED = "reminder_enabled"
        const val KEY_DND_ENABLED = "dnd_enabled"
        const val KEY_DND_START_HOUR = "dnd_start_hour"
        const val KEY_DND_END_HOUR = "dnd_end_hour"

        /** 提醒闹钟的 PendingIntent requestCode；查询与取消必须与排程时一致 */
        private const val ALARM_REQUEST_CODE = 1001

        /** 原定触发时刻（epoch ms）。补排时用它还原，而不是从「现在」重新起算 */
        const val KEY_NEXT_TRIGGER = "reminder_next_trigger_ms"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    internal val nextTrigger = prefs.observe { prefs.getLong(KEY_NEXT_TRIGGER, 0L) }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else true
    }

    fun openAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = "package:${context.packageName}".toUri()
            // 非 Activity context（BroadcastReceiver）启动 Activity 必须带 NEW_TASK，
            // 否则抛 AndroidRuntimeException，直接把 receiver 崩掉
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // 后台启动 Activity 可能被系统拦下，这里不能让调用方（receiver）跟着崩
        runCatching { context.startActivity(intent) }
    }

    /** @return 是否真的排上了。精确闹钟权限被拒时返回 false —— 调用方据此别改界面状态 */
    fun setRepeatingAlarm(intervalHours: Int): Boolean {
        if (intervalHours <= 0) {
            cancelAlarm()
            return true
        }

        // 保存用户的启用意愿，恢复授权后可重新排定。
        val next = System.currentTimeMillis() + intervalHours * 3_600_000L
        if (armAt(next, intervalHours)) return true
        prefs.edit {
            putInt(KEY_INTERVAL, intervalHours)
            putBoolean(KEY_ENABLED, true)
            putLong(KEY_NEXT_TRIGGER, next)
        }
        Toast.makeText(context, "请允许精确闹钟以启用提醒", Toast.LENGTH_LONG).show()
        openAlarmSettings()
        return false
    }

    /** 后台接收器仅消费当前计划，忽略取消、已续排或旧间隔的广播。 */
    internal fun consumeAlarm(interval: Int, trigger: Long): Boolean {
        val now = System.currentTimeMillis()
        val saved = getSavedInterval()
        val scheduled = prefs.getLong(KEY_NEXT_TRIGGER, 0L)
        when (alarmDecision(saved, scheduled, interval, trigger, now)) {
            AlarmDecision.IGNORE -> {
                Log.i(TAG, "ignored stale alarm: interval=$interval saved=$saved trigger=$trigger scheduled=$scheduled")
                return false
            }
            AlarmDecision.REARM -> {
                Log.w(TAG, "early alarm: now=$now scheduled=$scheduled, restoring original time")
                armAt(scheduled, interval)
                return false
            }
            AlarmDecision.DELIVER -> {
                val next = now + interval * 3_600_000L
                if (!armAt(next, interval)) {
                    // 授权恢复后补排下一次，避免重复消费本次提醒。
                    prefs.edit { putLong(KEY_NEXT_TRIGGER, next) }
                }
            }
        }
        return true
    }

    /**
     * 按指定时刻排闹钟，并把「原定触发时刻」记进 prefs —— 补排时靠它还原，不重新起算。
     *
     * 用 `setExactAndAllowWhileIdle`：它已经能穿过 Doze 投递。更「强」的 `setAlarmClock`
     * 经 2026-09-21 真机实测**同样挡不住国产 ROM 自己的省电策略** —— realme UI 会把后台应用的
     * 闹钟整体搬到 3 天后（`dumpsys alarm` 里 `whenElapsed` 被直接改写，换哪个 API 都一样），
     * 却要付出「状态栏常驻闹钟图标」的代价。**这个代价是实打实的，收益是零，别改回去。**
     *
     * 真正解决后台延后的是系统里的白名单（realme / OPPO：「应用耗电管理 → 允许完全后台行为」
     * +「自启动」，实测打开后延后立刻消失）。它没有公开 API、也探测不到，
     * 应用侧只能在界面上常驻引导 —— 见 `WaterReminderScreen.ReminderSection`。
     */
    private fun armAt(triggerTime: Long, intervalHours: Int): Boolean {
        if (!canScheduleExactAlarms()) {
            Log.w(TAG, "alarm blocked: exact alarm permission denied, target=$triggerTime")
            return false
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("interval_hours", intervalHours)
            putExtra(KEY_NEXT_TRIGGER, triggerTime)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context, ALARM_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
        } catch (e: SecurityException) {
            Log.w(TAG, "exact alarm permission lost")
            return false
        }
        Log.i(TAG, "alarm armed at $triggerTime (interval=${intervalHours}h)")

        prefs.edit {
            putInt(KEY_INTERVAL, intervalHours)
            putBoolean(KEY_ENABLED, true)
            putLong(KEY_NEXT_TRIGGER, triggerTime)
        }
        return true
    }

    fun cancelAlarm() {
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context, ALARM_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
        Log.i(TAG, "alarm cancelled")

        prefs.edit {
            putBoolean(KEY_ENABLED, false)
            putLong(KEY_NEXT_TRIGGER, 0L)
        }
    }

    /**
     * 补排闹钟：prefs 记着「已开启」时，每次启动都确认一次闹钟确实排上了。
     * force-stop（系统省电、一键清理）和重启设备都会清掉闹钟，而 prefs 里的开关仍是「开启」——
     * 界面看着正常，实际再也不会响，只能靠这里补。
     *
     * 判据不能用「PendingIntent 还在不在」：它的记录生命周期和闹钟不同步 —— Android 12 实测
     * force-stop 后闹钟已被清空、PendingIntent 记录却原样残留，那样会把补排永久拦死。
     * 改成按 prefs 里记的原定触发时刻重排：同一时刻重复排是幂等的，不会把提醒时间往后推。
     */
    fun restoreAlarmIfNeeded() {
        if (!prefs.getBoolean(KEY_ENABLED, false)) {
            Log.i(TAG, "restore: reminder disabled in prefs, skip")
            return
        }
        val interval = prefs.getInt(KEY_INTERVAL, 1)
        if (interval <= 0) {
            Log.w(TAG, "restore: reminder enabled but interval=$interval, skip")
            return
        }
        // 权限被拒时不能进 armAt：setExactAndAllowWhileIdle 同属精确闹钟 API，没有
        // SCHEDULE_EXACT_ALARM 时照样抛 SecurityException，而调用方之一是
        // BroadcastReceiver，抛出去就是崩溃
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Log.w(TAG, "restore: schedule exact alarm permission denied, skip")
            return
        }

        val scheduledAt = prefs.getLong(KEY_NEXT_TRIGGER, 0L)
        val now = System.currentTimeMillis()
        val target = restoreTrigger(scheduledAt, now, interval)
        Log.i(TAG, "restore: scheduled=$scheduledAt now=$now target=$target")
        armAt(target, interval)
    }

    /**
     * 当前「生效中」的提醒间隔；提醒未开启时返回 0。
     * KEY_INTERVAL 会保留用户上次选的值，所以不能只看它 —— 否则关闭提醒后重开 App，
     * 界面仍会显示「每 N 小时提醒一次」，而系统里一个闹钟都没有。
     */
    fun getSavedInterval(): Int {
        if (!prefs.getBoolean(KEY_ENABLED, false)) return 0
        return prefs.getInt(KEY_INTERVAL, 0)
    }

    fun isDndEnabled(): Boolean = prefs.getBoolean(KEY_DND_ENABLED, false)

    fun getDndStartHour(): Int = prefs.getInt(KEY_DND_START_HOUR, 22)

    fun getDndEndHour(): Int = prefs.getInt(KEY_DND_END_HOUR, 8)

    fun setDndSettings(enabled: Boolean, startHour: Int, endHour: Int) {
        prefs.edit {
            putBoolean(KEY_DND_ENABLED, enabled)
            putInt(KEY_DND_START_HOUR, startHour)
            putInt(KEY_DND_END_HOUR, endHour)
        }
    }

    /** 当前是否处于免打扰时段（支持跨午夜区间，如 22 点到次日 8 点） */
    fun isQuietHoursNow(): Boolean {
        if (!isDndEnabled()) return false
        return isQuietHour(java.time.LocalTime.now().hour, getDndStartHour(), getDndEndHour())
    }
}

/**
 * 免打扰时段判断（纯函数）：start == end 视为未设区间，一律不拦；
 * start > end 为跨午夜区间（如 22 点到次日 8 点）；end 小时本身不包含在内。
 */
internal fun isQuietHour(hour: Int, start: Int, end: Int): Boolean = when {
    start == end -> false
    start < end -> hour in start until end
    else -> hour >= start || hour < end
}

internal enum class AlarmDecision { IGNORE, REARM, DELIVER }

internal fun alarmDecision(savedInterval: Int, scheduled: Long, interval: Int, trigger: Long, now: Long) = when {
    savedInterval <= 0 || interval != savedInterval || scheduled <= 0 -> AlarmDecision.IGNORE
    // 升级前的广播不带触发时间，同样要等到计划时刻。
    trigger != scheduled && trigger != 0L -> AlarmDecision.IGNORE
    // 提前几秒也可能跨越免打扰边界，不能提前消费或推进下一次计划。
    now < scheduled -> AlarmDecision.REARM
    else -> AlarmDecision.DELIVER
}

// 恢复时重排过去的时间会立即补发。只保留未过期计划，过期或缺失时从现在起算。
internal fun restoreTrigger(scheduled: Long, now: Long, interval: Int): Long =
    if (scheduled > 0 && scheduled >= now) scheduled
    else now + interval * 3_600_000L
