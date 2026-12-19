package com.example.waterreminder

import com.example.waterreminder.data.Visitor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val chineseDateFormat = DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.SIMPLIFIED_CHINESE)

internal fun chineseDate(date: LocalDate): String = date.format(chineseDateFormat)

internal val Visitor.image get() = when (this) {
    Visitor.RAY -> R.drawable.bay_ray
    Visitor.SHELL -> R.drawable.bay_shell
    Visitor.FISH -> R.drawable.bay_fish
    Visitor.STAR -> R.drawable.bay_star
    Visitor.CORAL -> R.drawable.bay_coral
    Visitor.URCHIN -> R.drawable.bay_urchin
}
