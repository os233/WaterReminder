package com.example.waterreminder.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * 饮料类型。hydration 为"水合系数"：100ml 咖啡按 80ml 水计入每日总量。
 * 参考常见营养学口径：咖啡约 0.8、茶约 0.95、果汁约 0.85，白水/气泡水为 1.0。
 */
enum class DrinkType(
    val id: String,
    val label: String,
    val hydration: Double,
    val color: Color,
    val icon: ImageVector
) {
    WATER("water", "水", 1.0, Color(0xFF29B6F6), DrinkIcons.Water),
    TEA("tea", "茶", 0.95, Color(0xFF66BB6A), DrinkIcons.Tea),
    COFFEE("coffee", "咖啡", 0.8, Color(0xFF8D6E63), DrinkIcons.Coffee),
    JUICE("juice", "果汁", 0.85, Color(0xFFFFA726), DrinkIcons.Juice),
    SODA("soda", "气泡水", 1.0, Color(0xFFAB47BC), DrinkIcons.Soda);

    companion object {
        fun byId(id: String): DrinkType = entries.firstOrNull { it.id == id } ?: WATER
    }
}


/** 5 个原创线条图标。使用现有 ImageVector 接口，无需加载整个扩展图标库。 */
private object DrinkIcons {
    val Water = outline("Water", "M12,2 C9,7 5,10 5,14 A7,7 0,1 0,19 14 C19,10 15,7 12,2 Z M9,15 Q9,17 12,18")
    val Tea = outline("Tea", "M3,10 H18 V13 Q18,19 11,19 H10 Q3,19 3,13 Z M18,11 H20 Q24,14 18,16 M10,10 Q8,3 16,3 Q17,8 10,10 Z M4,22 H17")
    val Coffee = outline("Coffee", "M4,8 H17 V16 Q17,20 13,20 H8 Q4,20 4,16 Z M17,10 H20 Q24,14 17,16 M8,2 Q6,3 8,5 M13,2 Q11,3 13,5")
    val Juice = outline("Juice", "M4,6 H20 L17,21 H7 Z M6,12 Q9,10 12,12 T18,12 M13,16 L16,2 H21")
    val Soda = outline("Soda", "M5,3 H19 L17,21 H7 Z M6,9 H18 M9,13 H9.3 M14,12 H14.3 M12,17 H12.3")

    private fun outline(name: String, path: String) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes(path), stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .build()
}
