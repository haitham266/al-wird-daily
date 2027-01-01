package org.alwird.daily.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The app's own icon set: 24-unit grid, 1.7 stroke, round joins. */
object Ico {
    private fun icon(name: String, line: String, fill: String = "", mirror: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply {
            if (line.isNotEmpty()) addPath(addPathNodes(line), stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            if (fill.isNotEmpty()) addPath(addPathNodes(fill), fill = SolidColor(Color.Black))
        }.build()

    private fun dot(x: Double, y: Double, r: Double) = "M${x - r},${y}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0Z"
    private fun beads(n: Int, radius: Double, r: Double) = (0 until n).joinToString("") { val a = 2 * PI * it / n; dot(12 + radius * sin(a), 12 - radius * cos(a), r) }
    private fun star(big: Double, small: Double) = (0 until 16).joinToString("L", "M", "Z") { val a = PI * it / 8; val q = if (it % 2 == 0) big else small; "${12 + q * sin(a)},${12 - q * cos(a)}" }

    val Home = icon("home", "M4,11L12,4L20,11M6,9.5V19.5H18V9.5M10,19.5V14.5a2,2 0 0,1 4,0V19.5")
    val Book = icon("book", "M12,6.5C9.5,4.7 6.5,4.5 3.5,5V18.5C6.5,18 9.5,18.3 12,20C14.5,18.3 17.5,18 20.5,18.5V5C17.5,4.5 14.5,4.7 12,6.5ZM12,6.5V20")
    val Beads = icon("beads", "", beads(10, 8.2, 1.9) + dot(12.0, 12.0, 2.0))
    val Star = icon("khatam", star(9.0, 6.3) + dot(12.0, 12.0, 2.6))
    val More = icon("more", "M4.5,7H19.5M4.5,12H19.5M4.5,17H13")
    val Mic = icon("mic", "M12,3.5a3,3 0 0,0 -3,3V11.5a3,3 0 0,0 6,0V6.5a3,3 0 0,0 -3,-3ZM5.5,11.5a6.5,6.5 0 0,0 13,0M12,18V21")
    val Pause = icon("pause", "", "M7,5H10V19H7ZM14,5H17V19H14Z")
    val Play = icon("play", "", "M8,5L19,12L8,19Z")
    val Stop = icon("stop", "", "M6.5,6.5H17.5V17.5H6.5Z")
    val Next = icon("next", "M18,5.5V18.5", "M6,5.5L15.5,12L6,18.5Z", mirror = true)
    val Previous = icon("previous", "M6,5.5V18.5", "M18,5.5L8.5,12L18,18.5Z", mirror = true)
    val Close = icon("close", "M6.5,6.5L17.5,17.5M17.5,6.5L6.5,17.5")
    val Download = icon("download", "M12,4V15M8,11.2L12,15.2L16,11.2M5,19.5H19")
    val Sound = icon("sound", "M4.5,9.5H8L12.5,5.5V18.5L8,14.5H4.5ZM15.5,9.2a4,4 0 0,1 0,5.6M17.9,6.8a7.4,7.4 0 0,1 0,10.4")
    val Undo = icon("undo", "M8.5,5L4.5,9L8.5,13M4.5,9H14a5,5 0 0,1 0,10H9")
    val Plus = icon("plus", "M12,5V19M5,12H19")
    val Minus = icon("minus", "M5,12H19")
    val Reset = icon("reset", "M19,12a7,7 0 1,1 -2.2,-5.1M19.2,4V8.2H15")
    val Focus = icon("focus", "M4,8.5V4H8.5M15.5,4H20V8.5M20,15.5V20H15.5M8.5,20H4V15.5")
    val Search = icon("search", "M10.5,4a6.5,6.5 0 1,0 0,13a6.5,6.5 0 1,0 0,-13ZM15.3,15.3L20,20")
    val Bookmark = icon("bookmark", "M7,4H17V20L12,16L7,20Z")
    val BookmarkOn = icon("bookmark_on", "M7,4H17V20L12,16L7,20Z", "M7,4H17V20L12,16L7,20Z")
    val Favorite = icon("favorite", "M12,4L14.4,9.2L20,9.9L15.9,13.8L16.9,19.4L12,16.7L7.1,19.4L8.1,13.8L4,9.9L9.6,9.2Z")
    val FavoriteOn = icon("favorite_on", "", "M12,4L14.4,9.2L20,9.9L15.9,13.8L16.9,19.4L12,16.7L7.1,19.4L8.1,13.8L4,9.9L9.6,9.2Z")
    val Edit = icon("edit", "M5,19L5.8,15.2L16,5L19,8L8.8,18.2ZM14,7L17,10")
    val Delete = icon("delete", "M5,7H19M9,7V4.5H15V7M7,7L7.8,19.5H16.2L17,7M10.5,10.5V16M13.5,10.5V16")
    val Up = icon("up", "M6,14.5L12,8.5L18,14.5")
    val Down = icon("down", "M6,9.5L12,15.5L18,9.5")
    val Bell = icon("bell", "M6,16.5V11a6,6 0 0,1 12,0V16.5L19.5,18.5H4.5ZM10,20.8a2.2,2.2 0 0,0 4,0")
    val Sun = icon("sun", "M12,8a4,4 0 1,0 0,8a4,4 0 1,0 0,-8ZM12,2.8V4.8M12,19.2V21.2M2.8,12H4.8M19.2,12H21.2M5.5,5.5L6.9,6.9M17.1,17.1L18.5,18.5M5.5,18.5L6.9,17.1M17.1,6.9L18.5,5.5")
    val Moon = icon("moon", "M19.5,14.2A8,8 0 1,1 9.8,4.5A6.4,6.4 0 0,0 19.5,14.2Z")
    val Palette = icon("display", "M4,6H20M4,12H20M4,18H20M8,4V8M15,10V14M10,16V20")
    val Chart = icon("chart", "M4.5,19.5H19.5M7,16V11M12,16V6M17,16V13")
    val Heart = icon("heart", "M12,19.5C5,15 3.8,11.6 4,9.2a4.1,4.1 0 0,1 8,-1a4.1,4.1 0 0,1 8,1C20.2,11.6 19,15 12,19.5Z")
    val Copy = icon("copy", "M9,9H19V20H9ZM15,9V4.5H5V15.5H9")
    val Share = icon("share", "M12,15V4M8,7.5L12,3.8L16,7.5M6,11.5V20H18V11.5")
    val Back = icon("back", "M14.5,5.5L8,12L14.5,18.5", mirror = true)
    val Go = icon("go", "M9.5,5.5L16,12L9.5,18.5", mirror = true)
    val Check = icon("check", "M5,12.5L10,17.5L19.5,7")
    val Pin = icon("pin", "M12,21C7.5,16 5.5,12.8 5.5,10a6.5,6.5 0 0,1 13,0C18.5,12.8 16.5,16 12,21ZM12,7.8a2.2,2.2 0 1,0 0,4.4a2.2,2.2 0 1,0 0,-4.4Z")
    val Chat = icon("chat", "M4,20L5.3,16A8,8 0 1,1 8.3,18.8ZM8.8,11.5H15.2M8.8,14.2H13")
    val List = icon("list", "M9,6.5H20M9,12H20M9,17.5H20", dot(5.0, 6.5, 1.2) + dot(5.0, 12.0, 1.2) + dot(5.0, 17.5, 1.2))
    val Info = icon("info", "M12,3.5a8.5,8.5 0 1,0 0,17a8.5,8.5 0 1,0 0,-17ZM12,11V16.2", dot(12.0, 7.9, 1.0))
    val Drop = icon("drop", "M12,3.5C15.5,8 18,11 18,14a6,6 0 0,1 -12,0C6,11 8.5,8 12,3.5Z")
    val Leaf = icon("leaf", "M5,19C5,10 10,5 19.5,4.5C19.5,14 14,19 5,19ZM5,19L13,11")

    val Headphones = icon("headphones", "M4,15V12a8,8 0 0,1 16,0V15M4,15a2.2,2.2 0 0,1 4.4,0V18a2.2,2.2 0 0,1 -4.4,0ZM15.6,15a2.2,2.2 0 0,1 4.4,0V18a2.2,2.2 0 0,1 -4.4,0Z")
    val Library = icon("library", "M4,4.5H8.5V19.5H4ZM8.5,4.5H13V19.5H8.5ZM14.2,6L18.2,5L21,18.5L17,19.5ZM4,8H8.5M8.5,16H13")
    val Font = icon("font", "M3.5,18.5L9,5.5L14.5,18.5M5.5,14H12.5M15.5,18.5L18,11.5L20.5,18.5M16.4,16.2H19.6")
    val Note = icon("note", "M5,4H19V14.5L14,20H5ZM14,20V14.5H19M8.5,8.5H15.5M8.5,12H12")
    val Marker = icon("marker", "M8,14L16.5,4.5L20,8L10.5,16.5ZM8,14L6.5,18H9L10.5,16.5M4,20.5H20")
    val Timer = icon("timer", "M12,6a7,7 0 1,0 0,14a7,7 0 1,0 0,-14ZM12,9.5V13L14.5,14.8M9.5,3H14.5")
    val Globe = icon("globe", "M12,3.5a8.5,8.5 0 1,0 0,17a8.5,8.5 0 1,0 0,-17ZM3.5,12H20.5M12,3.5C8,8 8,16 12,20.5C16,16 16,8 12,3.5Z")

    val dhikr = listOf(Beads, Star, Leaf, Heart, Drop, Moon)
}
