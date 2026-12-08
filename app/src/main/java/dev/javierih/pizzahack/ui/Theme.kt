package dev.javierih.pizzahack.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import dev.javierih.pizzahack.R

object Neon {
    val Void = Color(0xFF07040F)
    val Panel = Color(0xFF110A22)
    val PanelHi = Color(0xFF1B1036)
    val Grid = Color(0xFF2A1A52)
    val Magenta = Color(0xFFFF2BD6)
    val Cyan = Color(0xFF00F0FF)
    val Acid = Color(0xFF39FF14)
    val Yellow = Color(0xFFFFD500)
    val Red = Color(0xFFFF2E4D)
    val Orange = Color(0xFFFF8A00)
    val Dim = Color(0xFF8A7BB5)
    val Text = Color(0xFFE9E3FF)
}

val PixelFont = FontFamily(Font(R.font.press_start))
val TermFont = FontFamily(Font(R.font.vt323))

object Type {
    val Logo = TextStyle(fontFamily = PixelFont, fontSize = 20.sp, letterSpacing = 1.sp)
    val Pixel = TextStyle(fontFamily = PixelFont, fontSize = 9.sp, lineHeight = 13.sp)
    val PixelSmall = TextStyle(fontFamily = PixelFont, fontSize = 7.sp, lineHeight = 10.sp)
    val PixelBig = TextStyle(fontFamily = PixelFont, fontSize = 14.sp, lineHeight = 18.sp)
    val Term = TextStyle(fontFamily = TermFont, fontSize = 20.sp, lineHeight = 21.sp, color = Neon.Text)
    val TermSmall = TextStyle(fontFamily = TermFont, fontSize = 17.sp, lineHeight = 18.sp, color = Neon.Dim)
}

@Composable
fun PizzaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Neon.Void, surface = Neon.Panel, primary = Neon.Magenta,
            secondary = Neon.Cyan, onBackground = Neon.Text, onSurface = Neon.Text,
        ),
        content = content,
    )
}
