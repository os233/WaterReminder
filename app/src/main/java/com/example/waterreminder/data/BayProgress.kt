package com.example.waterreminder.data

import java.time.LocalDate

internal enum class Visitor(val days: Int, val label: String, val story: String) {
    RAY(1, "小蝠鲼", "胸前一粒小太阳，喜欢在浪尖滑行。"),
    SHELL(3, "塔螺", "潮水退去后，在沙地留下一串小脚印。"),
    FISH(7, "金色小鱼", "从远处游来，鳍尖带着阳光。"),
    STAR(14, "海星", "五只小手，慢悠悠地拥抱海床。"),
    CORAL(30, "珊瑚", "把许多日子，织成一片可以歇脚的树荫。"),
    URCHIN(60, "海胆", "一团小小的夜空，藏在海湾最安静的角落。")
}

internal fun visitorFromName(name: String?) = Visitor.entries.firstOrNull { it.name == name } ?: Visitor.RAY

/** 只有记录事实参与解锁。既有记录算在内，不为缺席、目标变化或超额另记奖惩。 */
internal data class BayProgress(val days: Int) {
    val found = Visitor.entries.takeWhile { it.days <= days }
    val next = Visitor.entries.getOrNull(found.size)
    fun selected(preferred: Visitor) = preferred.takeIf { it in found } ?: found.firstOrNull()

    companion object {
        fun from(totals: List<DailyTotal>, today: LocalDate): BayProgress {
            val end = today.toString()
            return BayProgress(totals.asSequence().map { it.recordDate }
                .filter { it <= end }.distinct().count())
        }
    }
}
