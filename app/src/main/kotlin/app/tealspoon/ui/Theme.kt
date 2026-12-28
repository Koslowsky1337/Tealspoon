package app.tealspoon.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tealspoon.R
import java.util.Locale
import kotlin.math.roundToInt

object C {
    val Ground = Color(0xFF08292B)
    val Surface = Color(0xFF0F3A3B)
    val Raised = Color(0xFF1A4A4A)
    val Active = Color(0xFF1F5352)
    val Line = Color(0xFF1F5352)
    val LineStrong = Color(0xFF2A5F5D)
    val Outline = Color(0xFF5E9C93)
    val Teal = Color(0xFF35D6C1)
    val Leaf = Color(0xFF9BE564)
    val Text = Color(0xFFE9F7F2)
    val Body = Color(0xFFC6E2DB)
    val Soft = Color(0xFFA3C9C1)
    val Warn = Color(0xFFFFC861)
    val WarnTint = Color(0xFFFFE0A3)

    // Helles Etikett auf dunklem Grund
    val Label = Color(0xFFDDF4EA)
    val LabelTint = Color(0xFFBFE3D7)
    val LabelLine = Color(0xFFA9CFC4)
    val LabelEmpty = Color(0xFFB4DCCF)
    val Planned = Color(0xFF6FAA9C)
    val Ink = Color(0xFF06302F)
    val InkSoft = Color(0xFF2F5A57)

    // Abgedunkelte Seite im Rundgang
    val Shade = Color(0xD9021516)
}

val Barlow = FontFamily(
    Font(R.font.barlow_400, FontWeight.Normal),
    Font(R.font.barlow_500, FontWeight.Medium),
    Font(R.font.barlow_600, FontWeight.SemiBold),
    Font(R.font.barlow_700, FontWeight.Bold),
)
val BarlowNum = FontFamily(
    Font(R.font.barlow_semi_condensed_500, FontWeight.Medium),
    Font(R.font.barlow_semi_condensed_600, FontWeight.SemiBold),
    Font(R.font.barlow_semi_condensed_700, FontWeight.Bold),
)

object T {
    val h1 = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 29.sp, lineHeight = 34.sp)
    val h2 = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 23.sp)
    val body = TextStyle(fontFamily = Barlow, fontSize = 16.sp, lineHeight = 22.sp)
    val strong = body.copy(fontWeight = FontWeight.SemiBold)
    val medium = body.copy(fontWeight = FontWeight.Medium)
    val small = TextStyle(fontFamily = Barlow, fontSize = 14.sp, lineHeight = 19.sp)
    val button = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)
    val num = TextStyle(fontFamily = BarlowNum, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 22.sp, fontFeatureSettings = "tnum")
    val big = TextStyle(fontFamily = BarlowNum, fontWeight = FontWeight.Bold, fontSize = 42.sp, lineHeight = 44.sp)
    val mid = TextStyle(fontFamily = BarlowNum, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp)
}

val Corner = RoundedCornerShape(6.dp)

@Composable
fun TealspoonTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = C.Teal, onPrimary = C.Ink, primaryContainer = C.Teal, onPrimaryContainer = C.Ink,
        secondary = C.Leaf, onSecondary = C.Ink, secondaryContainer = C.Active, onSecondaryContainer = C.Text,
        tertiary = C.Warn, onTertiary = C.Ink,
        background = C.Ground, onBackground = C.Text,
        surface = C.Surface, onSurface = C.Text, surfaceVariant = C.Raised, onSurfaceVariant = C.Soft,
        surfaceContainer = C.Surface, surfaceContainerHigh = C.Surface, surfaceContainerHighest = C.Raised,
        surfaceContainerLow = C.Surface, surfaceContainerLowest = C.Ground,
        outline = C.Outline, outlineVariant = C.LineStrong, error = C.Warn, onError = C.Ink,
    )
    val type = Typography().let {
        it.copy(
            headlineLarge = T.h1, headlineSmall = T.h2.copy(fontSize = 21.sp, lineHeight = 26.sp), titleLarge = T.h2, titleMedium = T.strong, titleSmall = T.strong,
            bodyLarge = T.body.copy(fontSize = 17.sp), bodyMedium = T.body, bodySmall = T.small,
            labelLarge = T.button, labelMedium = T.small, labelSmall = T.small,
        )
    }
    MaterialTheme(colorScheme = colors, typography = type, shapes = Shapes(small = Corner, medium = Corner, large = Corner, extraLarge = RoundedCornerShape(10.dp)), content = content)
}

// ---------- Zahlen ----------

fun fmt(v: Double, digits: Int = 0): String {
    val s = String.format(Locale.GERMANY, "%,.${digits}f", v)
    return if (s.startsWith("-")) if (s.drop(1).all { it == '0' || it == ',' }) s.drop(1) else "−" + s.drop(1) else s
}

/** Mengen ohne unnötige Nachkommastellen: 150, 12,5. */
fun fmtAmount(v: Double): String = if (kotlin.math.abs(v - v.roundToInt()) < 0.005) fmt(v) else fmt(v, 1)

/** Für Eingabefelder: ohne Tausenderpunkt. */
fun plain(v: Double?): String = if (v == null) "" else
    String.format(Locale.GERMANY, "%.2f", v).trimEnd('0').trimEnd(',')

fun parseNumber(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

fun amountText(amount: Double, unit: String): String = when {
    unit != "Portion" -> "${fmtAmount(amount)} $unit"
    amount == 1.0 -> "1 Portion"
    else -> "${fmtAmount(amount)} Portionen"
}
