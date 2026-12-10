package app.vukho.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.vukho.R

object Ios {
    val bg = Color(0xFF000000)
    val card = Color(0xFF1C1C1E)
    val cardRaised = Color(0xFF2C2C2E)
    val fill = Color(0xFF3A3A3C)
    val separator = Color(0xFF38383A)
    val label = Color(0xFFFFFFFF)
    val secondary = Color(0xFF8E8E93)
    val tertiary = Color(0xFF636366)
    val blue = Color(0xFF0A84FF)
    val green = Color(0xFF30D158)
    val red = Color(0xFFFF453A)
    val orange = Color(0xFFFF9F0A)
    val purple = Color(0xFFBF5AF2)
    val teal = Color(0xFF64D2FF)
}

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

object Type {
    val largeTitle = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        letterSpacing = (-0.6).sp,
        color = Ios.label,
    )
    val body = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        letterSpacing = (-0.3).sp,
        color = Ios.label,
    )
    val bodyMedium = body.copy(fontWeight = FontWeight.Medium)
    val value = body.copy(color = Ios.secondary)
    val section = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = Ios.secondary,
    )
    val footer = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = Ios.secondary,
    )
    val caption = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        letterSpacing = (-0.1).sp,
        color = Ios.label,
    )
}

private val Colors = darkColorScheme(
    primary = Ios.blue,
    onPrimary = Color.White,
    background = Ios.bg,
    onBackground = Ios.label,
    surface = Ios.card,
    onSurface = Ios.label,
    surfaceVariant = Ios.cardRaised,
    outline = Ios.separator,
)

@Composable
fun VukhoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
