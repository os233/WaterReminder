package com.example.waterreminder.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import kotlinx.coroutines.*

class WaterWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context)

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { WidgetPreferences.remove(context, it) }
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        val restored = oldIds.map { WidgetPreferences.read(context, it) }
        onDeleted(context, oldIds)
        newIds.forEachIndexed { i, id -> restored[i].save(context, id) }
        // AppWidgetProvider 在此回调后接着调用 onUpdate。
    }

    private fun refresh(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WaterWidgetUpdater.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }
}
