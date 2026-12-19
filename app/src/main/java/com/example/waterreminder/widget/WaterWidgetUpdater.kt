package com.example.waterreminder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.util.Log
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.net.toUri
import com.example.waterreminder.MainActivity
import com.example.waterreminder.R
import com.example.waterreminder.chineseDate
import com.example.waterreminder.data.*
import com.example.waterreminder.image
import com.example.waterreminder.notification.QuickAddReceiver
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicLong

/** 只有此处构造 RemoteViews。序列化读库与推送，已合并的写入无需再次读取。 */
object WaterWidgetUpdater {
    private val mutex = Mutex()
    private val requests = AtomicLong()
    private var rendered = 0L
    private val buttons = intArrayOf(R.id.widget_add_200, R.id.widget_add_350, R.id.widget_add_500)
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private data class Snapshot(val date: LocalDate, val total: Int, val goal: Int,
        val amounts: List<Int>, val visitor: Visitor?)

    suspend fun refresh(context: Context) {
        val app = context.applicationContext
        val ticket = requests.incrementAndGet()
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (ticket <= rendered) return@withLock
                val version = requests.get()
                try {
                    val manager = AppWidgetManager.getInstance(app)
                    val component = ComponentName(app, WaterWidgetProvider::class.java)
                    val ids = manager.getAppWidgetIds(component)
                    if (ids.isEmpty()) return@withLock
                    val snapshot = try {
                        readSnapshot(app)
                    } catch (e: android.database.sqlite.SQLiteException) {
                        Log.w("WaterReminder", "widget storage unavailable")
                        null
                    }
                    val scale = app.resources.configuration.fontScale
                    for (id in ids) {
                        val prefs = WidgetPreferences.read(app, id)
                        fun views(size: WidgetSize) = render(app, id, size, snapshot, prefs)
                        val remote = if (Build.VERSION.SDK_INT >= 31) {
                            RemoteViews(widgetSizes(scale).entries.associate { (kind, dims) ->
                                SizeF(dims.first.toFloat(), dims.second.toFloat()) to views(kind)
                            })
                        } else {
                            val bounds = manager.getAppWidgetOptions(id)
                            val width = bounds.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                            val height = bounds.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
                            views(widgetSize(width, height, scale))
                        }
                        manager.updateAppWidget(id, remote)
                    }
                    rendered = version
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RuntimeException) {
                    // 独立系统边界。不能让 Launcher 的失败把已提交的记录变成「写入失败」。
                    Log.w("WaterReminder", "widget refresh: " + e.javaClass.simpleName)
                }
            }
        }
    }

    private suspend fun readSnapshot(app: Context): Snapshot {
        val dao = WaterDatabase.getDatabase(app).waterRecordDao()
        val settings = UserPrefs.options(app)
        suspend fun read(date: LocalDate): Snapshot {
            val total = dao.dailyTotalOnce(date.toString())
            val visitor = if (settings.bay) {
                BayProgress(dao.countLoggedDays(date.toString())).selected(settings.visitor)
            } else null
            return Snapshot(date, total, UserPrefs.getDailyGoal(app), settings.amounts, visitor)
        }
        val initial = read(LocalDate.now())
        val latest = LocalDate.now()
        return if (latest == initial.date) initial else read(latest)
    }

    private fun render(app: Context, id: Int, kind: WidgetSize, data: Snapshot?, prefs: WidgetPreferences): RemoteViews {
        val compact = kind == WidgetSize.COMPACT
        val isNight = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        val dark = prefs.theme == 2 || (prefs.theme == 0 && isNight)
        val ink = Color.rgb(16, 47, 58)
        val text = if (dark) Color.WHITE else ink
        val layout = when {
            data == null || kind == WidgetSize.DETAILS -> R.layout.widget_water_details
            compact -> R.layout.widget_water_2x2
            else -> R.layout.widget_water_4x2
        }
        val views = RemoteViews(app.packageName, layout)
        views.setInt(R.id.widget_root, "setBackgroundResource",
            if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(app, 0,
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), FLAGS))
        if (data == null || kind == WidgetSize.DETAILS) {
            views.setTextColor(R.id.widget_root, text)
            views.setTextViewText(R.id.widget_root,
                if (data == null) app.getString(R.string.widget_error) else "${data.total} ml\n打开应用")
            return views
        }

        val showPet = prefs.companionVisible && data.visitor != null
        val percentage = WaterStats.percent(data.total, data.goal)
        val amount = when {
            compact && (showPet || data.total > 9999) -> "$percentage%"
            compact -> "${data.total} ml"
            else -> "${data.total} / ${data.goal} ml"
        }
        views.setTextColor(R.id.widget_amount_text, text)
        views.setTextViewText(R.id.widget_amount_text, amount)
        views.setTextViewTextSize(R.id.widget_amount_text, TypedValue.COMPLEX_UNIT_SP, if (compact) 16f else 18f)
        views.setContentDescription(R.id.widget_amount_text,
            "${chineseDate(data.date)}，折算补水 ${data.total} 毫升，目标 ${data.goal} 毫升，$percentage%")
        views.setViewVisibility(R.id.widget_date_text, if (kind == WidgetSize.FULL) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_date_text, chineseDate(data.date) + " · 折算补水")
        views.setTextColor(R.id.widget_date_text, text)
        views.setProgressBar(R.id.widget_progress_bar, data.goal, data.total.coerceIn(0, data.goal), false)
        views.setViewVisibility(R.id.widget_pet, if (showPet) View.VISIBLE else View.GONE)
        if (showPet) {
            val inset = (app.resources.displayMetrics.density * if (compact) 28 else 38).toInt()
            val rtl = app.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            views.setViewPadding(R.id.widget_amount_text, if (rtl) inset else 0, 0, if (rtl) 0 else inset, 0)
            views.setImageViewResource(R.id.widget_pet, checkNotNull(data.visitor).image)
        } else {
            views.setViewPadding(R.id.widget_amount_text, 0, 0, 0, 0)
        }
        val amounts = if (compact) listOf(prefs.cup) else data.amounts
        amounts.forEachIndexed { slot, ml ->
            val button = buttons[slot]
            views.setTextViewText(button, if (compact && ml < 1000) app.getString(R.string.widget_add, ml) else "+$ml")
            views.setContentDescription(button, app.getString(R.string.widget_content, ml))
            views.setInt(button, "setBackgroundResource",
                if (dark) R.drawable.widget_button_dark else R.drawable.widget_button_light)
            views.setTextColor(button, if (dark) ink else Color.WHITE)
            val action = Intent(app, QuickAddReceiver::class.java)
                .setAction(QuickAddReceiver.ACTION_QUICK_ADD)
                .setData("waterreminder://widget/$id/$slot/$ml".toUri())
                .putExtra(QuickAddReceiver.EXTRA_AMOUNT, ml)
            views.setOnClickPendingIntent(button, PendingIntent.getBroadcast(app, 0, action, FLAGS))
        }
        return views
    }
}
