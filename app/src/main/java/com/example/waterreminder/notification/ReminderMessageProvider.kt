package com.example.waterreminder.notification

private val standard = listOf("按需喝水，喝过再记。", "喝过水了吗？可以在这里记录。", "休息片刻，按需要补充水分。")
private val gentle = listOf("忙了一会儿，给自己一点休息时间吧。", "让眼睛离开屏幕，照顾一下自己。", "慢慢来，按自己的节奏喝水。")

internal fun reminderMessage(soft: Boolean, index: Int): String {
    val messages = if (soft) gentle else standard
    return messages[Math.floorMod(index, messages.size)]
}
