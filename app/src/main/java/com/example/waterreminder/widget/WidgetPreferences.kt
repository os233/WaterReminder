package com.example.waterreminder.widget

import android.content.Context
import androidx.core.content.edit
import com.example.waterreminder.data.validAmount

internal data class WidgetPreferences(val theme: Int = 0, val companionVisible: Boolean = true, val cup: Int = 200) {
    fun save(context: Context, id: Int) {
        require(validAmount(cup))
        store(context).edit {
            putInt("theme_$id", theme)
            putBoolean("bay_$id", companionVisible)
            putInt("cup_$id", cup)
        }
    }

    companion object {
        private fun store(context: Context) = context.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE)
        fun read(context: Context, id: Int) = with(store(context)) {
            WidgetPreferences(getInt("theme_$id", 0), getBoolean("bay_$id", true), getInt("cup_$id", 200))
        }

        fun remove(context: Context, id: Int) {
            store(context).edit { remove("theme_$id").remove("bay_$id").remove("cup_$id") }
        }
    }
}

internal enum class WidgetSize { DETAILS, COMPACT, WIDE, FULL }

/** 单位 dp。字号越大，需要的空间越多，动作仍保持 48dp。 */
internal fun widgetSizes(fontScale: Float): Map<WidgetSize, Pair<Int, Int>> {
    val extra = (fontScale - 1f).coerceAtLeast(0f)
    return linkedMapOf(
        WidgetSize.DETAILS to (1 to 1),
        WidgetSize.COMPACT to ((110 + 80 * extra).toInt() to (105 + 28 * extra).toInt()),
        WidgetSize.WIDE to ((240 + 184 * extra).toInt() to (108 + 30 * extra).toInt()),
        WidgetSize.FULL to ((260 + 205 * extra).toInt() to (144 + 52 * extra).toInt())
    )
}

internal fun widgetSize(width: Int, height: Int, fontScale: Float) =
    widgetSizes(fontScale).entries.lastOrNull { (_, min) -> width >= min.first && height >= min.second }
        ?.key ?: WidgetSize.DETAILS
