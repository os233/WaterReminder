package com.example.waterreminder.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.example.waterreminder.MainActivity
import com.example.waterreminder.R
import com.example.waterreminder.data.UserPrefs

/** logcat 统一 tag：用户报障时 `adb logcat -s WaterReminder` 即可取到本应用全部诊断日志 */
private const val TAG = "WaterReminder"

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        // 固定 ID：新提醒覆盖上一条，避免通知栏越积越多。
        // internal：点击本通知后由 QuickAddReceiver 取消
        internal const val REMINDER_NOTIFICATION_ID = 1001

        /**
         * 渠道 ID 带 `_v2`：v1 创建时没开震动，而 `createNotificationChannel()` 只更新名称与描述，
         * **不会改动已有渠道的震动 / 重要级别**（2026-09-18 真机实测 `mVibrationEnabled=false`）。
         * 所以要让震动生效只能换 ID 重建，否则已经装过的用户永远拿不到震动。
         */
        internal const val CHANNEL_ID = "water_reminder_channel_v2"
        private const val LEGACY_CHANNEL_ID = "water_reminder_channel"

        /** 已移除的常驻前台服务用过的渠道；留着会在通知设置里留一个永远不会响的死渠道 */
        private const val KEEP_ALIVE_CHANNEL_ID = "keep_alive_channel"

        /** 震动节奏：立即、震 500ms、停 200ms、再震 500ms */
        private val VIBRATION_PATTERN = longArrayOf(0, 500, 200, 500)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val helper = AlarmManagerHelper(context)
        val intervalHours = intent.getIntExtra("interval_hours", 0)
        Log.i(TAG, "alarm fired (interval=${intervalHours}h)")
        // 无论是否免打扰都先排下一次，保证提醒链不断
        if (!helper.consumeAlarm(intervalHours, intent.getLongExtra(AlarmManagerHelper.KEY_NEXT_TRIGGER, 0))) return
        // 夜间免打扰时段内静默跳过本次通知
        if (helper.isQuietHoursNow()) {
            Log.i(TAG, "quiet hours, notification skipped")
        } else {
            val block = notificationBlock(context, CHANNEL_ID)
            if (block != null) Log.w(TAG, "notification blocked: $block")
            else try {
                showNotification(context)
            } catch (e: SecurityException) {
                Log.w(TAG, "notification permission lost")
            }
        }
    }

    private fun showNotification(context: Context) {
        val channelId = CHANNEL_ID
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // minSdk 26 起渠道必然可用；渠道 ID 迁移（v1/keep_alive → v2）对老升级用户执行
        if (notificationManager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
            notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        }
        // 常驻前台服务已移除，它用过的渠道一并清掉
        if (notificationManager.getNotificationChannel(KEEP_ALIVE_CHANNEL_ID) != null) {
            notificationManager.deleteNotificationChannel(KEEP_ALIVE_CHANNEL_ID)
        }

        val channel = NotificationChannel(
            channelId,
            "喝水提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "定时提醒你喝水"
            // 震动必须设在渠道上：Android 8+ 会忽略 NotificationCompat.setVibrate()，
            // 而新建渠道默认 mVibrationEnabled=false，不写这两行就永远不会震
            enableVibration(true)
            vibrationPattern = VIBRATION_PATTERN
            // 这里刻意不调 setBypassDnd(true)：2026-09-18 实测（Android 17、且
            // ACCESS_NOTIFICATION_POLICY 已 granted）渠道的 mBypassDnd 仍是 false，
            // 拿不到任何落地效果；而且夜间本就不该绕开用户自己开的系统免打扰 ——
            // 这个需求已由本应用内置的「夜间免打扰时段」覆盖
        }
        notificationManager.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val options = UserPrefs.options(context)
        val prefs = context.getSharedPreferences(AlarmManagerHelper.PREFS_NAME, Context.MODE_PRIVATE)
        val token = java.util.UUID.randomUUID().toString()
        val index = prefs.getInt("message_index", 0)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_water_drop)
            .setContentTitle(if (options.gentle) "休息一下" else "喝水提醒")
            .setContentText(reminderMessage(options.gentle, index))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            // 快捷记录动作：点一下直接记一杯，不必解锁进应用（写库与反馈见 QuickAddReceiver）。
            // 显式组件广播，exported=false 即可送达；三个动作各用独立 requestCode——
            // PendingIntent.filterEquals 不比较 extras，同码会互相覆盖
            .apply {
                options.amounts.forEachIndexed { index, volume ->
                    val quickAddIntent = PendingIntent.getBroadcast(
                        context,
                        2001 + index,
                        Intent(context, QuickAddReceiver::class.java)
                            .setAction(QuickAddReceiver.ACTION_QUICK_ADD)
                            .setData("waterreminder://reminder/$token/$index".toUri())
                            .putExtra(QuickAddReceiver.EXTRA_AMOUNT, volume),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    addAction(0, "+$volume ml", quickAddIntent)
                }
            }
            // 不调 setVibrate()：Android 8+ 的震动由渠道决定，在这里设了会被静默忽略（见上面渠道配置）
            .build()

        prefs.edit { putString("active_reminder", token).putInt("message_index", (index + 1) % 3) }
        notificationManager.notify(REMINDER_NOTIFICATION_ID, notification)
        val importance = notificationManager.getNotificationChannel(channelId)?.importance
        Log.i(TAG, "notification submitted: channel=$channelId importance=$importance")
    }
}

internal fun notificationBlock(context: Context, channel: String): String? {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return when {
        android.os.Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED -> "缺少通知权限"
        !manager.areNotificationsEnabled() -> "应用通知已关闭"
        manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE ->
            "通知渠道已关闭"
        else -> null
    }
}
