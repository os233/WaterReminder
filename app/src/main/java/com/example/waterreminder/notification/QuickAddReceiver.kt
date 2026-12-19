package com.example.waterreminder.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.example.waterreminder.R
import com.example.waterreminder.data.Receipt
import com.example.waterreminder.data.WaterRecordRepository
import com.example.waterreminder.data.defaultAmounts
import com.example.waterreminder.data.validAmount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 提醒通知 / 桌面小部件的「快捷记录」入口（阶段二接入小部件）。
 *
 * 走显式组件广播（exported=false）：第三方应用无法伪造触发，也不受 API 34
 * RECEIVER_EXPORTED 规则约束。写库语义与主页快速卡片一致——固定记「水」
 * （WaterRecord 默认 drinkType=water、hydration=1.0），只接受 1–5000 ml。
 *
 * 不触碰提醒链：下一次闹钟由 AlarmReceiver 在触发时自续，这里只补记录与反馈。
 */
class QuickAddReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "WaterReminder"

        const val ACTION_QUICK_ADD = "com.example.waterreminder.ACTION_QUICK_ADD"
        private const val FEEDBACK_ID = 1002
        private const val ACTION_UNDO = "com.example.waterreminder.UNDO"
        const val EXTRA_AMOUNT = "amount"

        /** 反馈用静默渠道：快捷记录是用户主动点击，不需要再震一次提醒他 */
        const val FEEDBACK_CHANNEL_ID = "water_quick_add_feedback"

        /** 与主页快速卡片一致的三档快捷量 */
        val QUICK_AMOUNTS = defaultAmounts.toIntArray()
    }

    override fun onReceive(context: Context, intent: Intent) {
        val undo = intent.action == ACTION_UNDO
        if (!undo && intent.action != ACTION_QUICK_ADD) return
        val amount = intent.getIntExtra(EXTRA_AMOUNT, 0)
        if (!undo && !validAmount(amount)) return
        val id = intent.getLongExtra("row", -1)
        if (undo && id <= 0) return
        val at = java.time.LocalDateTime.now()
        val token = intent.data?.takeIf { it.host == "reminder" }?.pathSegments?.firstOrNull()
        val prefs = context.getSharedPreferences(AlarmManagerHelper.PREFS_NAME, Context.MODE_PRIVATE)
        // onReceive 在主线程串行，三个提醒动作共用一次消费资格。组件每次点击均独立。
        if (!undo && token != null) {
            if (prefs.getString("active_reminder", null) != token) return
            prefs.edit { remove("active_reminder") }
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = WaterRecordRepository.from(context)
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (undo) {
                    repo.deleteById(id)
                    manager.cancel(FEEDBACK_ID)
                } else {
                    val receipt = repo.record(amount, at = at)
                    if (token != null && !prefs.contains("active_reminder")) {
                        manager.cancel(AlarmReceiver.REMINDER_NOTIFICATION_ID)
                    }
                    if (notificationBlock(context, FEEDBACK_CHANNEL_ID) == null) {
                        showFeedback(context, amount, receipt)
                    }
                }
            } catch (e: android.database.sqlite.SQLiteException) {
                Log.e(TAG, "quick record storage: " + e.javaClass.simpleName)
                withContext(Dispatchers.Main) {
                    if (token != null && !prefs.contains("active_reminder")) {
                        prefs.edit { putString("active_reminder", token) }
                    }
                    Toast.makeText(context, "无法修改记录，请检查可用存储空间", Toast.LENGTH_LONG).show()
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "quick feedback permission lost")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showFeedback(context: Context, amount: Int, receipt: Receipt) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // IMPORTANCE_LOW 无声音无震动：这是用户主动点击后的确认，不能再震一次
        // （minSdk 26 起渠道必然可用）
        notificationManager.createNotificationChannel(
            NotificationChannel(
                FEEDBACK_CHANNEL_ID,
                "快捷记录反馈",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "点按通知或小部件记录成功后的轻提示，静默且自动消失"
            }
        )
        val undo = PendingIntent.getBroadcast(context, 0,
            Intent(context, QuickAddReceiver::class.java).setAction(ACTION_UNDO)
                .setData(("waterreminder://undo/" + receipt.id).toUri())
                .putExtra("row", receipt.id),
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE)
        val notification =
            NotificationCompat.Builder(context, FEEDBACK_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_water_drop)
                .setContentTitle("已记录 $amount ml 水")
                .addAction(0, "撤销", undo)
                .setContentText("${receipt.date} · 折算补水 ${receipt.total} ml")
                .setAutoCancel(true)
                .setTimeoutAfter(8000)
                .build()
        notificationManager.notify(FEEDBACK_ID, notification)
    }
}
