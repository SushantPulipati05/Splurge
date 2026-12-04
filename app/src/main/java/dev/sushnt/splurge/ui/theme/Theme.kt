package dev.sushnt.splurge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.sushnt.splurge.R

/** Colours taken straight from the design canvas. */
object G {
    val Ground = Color(0xFF111319)
    val Card = Color(0xFF191B22)
    val Raised = Color(0xFF282A30)
    val Hairline = Color(0xFF424752)
    val Outline = Color(0xFF6B7080)
    val Text = Color(0xFFE1E2EA)
    val TextSecondary = Color(0xFFC3C6D4)
    val TextTertiary = Color(0xFF8D909E)
    val Accent = Color(0xFFAEC6FF)
    val AccentInk = Color(0xFF0B2A5C)
    val AccentWash = Color(0x29AEC6FF)
    val Positive = Color(0xFF6EE7B7)
    val PositiveWash = Color(0x246EE7B7)
    val Negative = Color(0xFFFFB4AB)
    val NegativeWash = Color(0x1AFFB4AB)
    val Scrim = Color(0x99050609)
    val BubbleBlue = Color(0xFF2A3A5C)
}

val Geist = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_bold, FontWeight.Bold),
)

val GeistMono = FontFamily(Font(R.font.geist_mono_regular, FontWeight.Normal))

/** Text styles that match the spacing system from the first Stitch screen. */
object T {
    val Caption = TextStyle(fontFamily = Geist, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)
    val CaptionStrong = Caption.copy(fontWeight = FontWeight.SemiBold)
    val Tab = TextStyle(fontFamily = Geist, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)
    val Body = TextStyle(fontFamily = Geist, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val BodyMedium = Body.copy(fontWeight = FontWeight.Medium)
    val BodyStrong = Body.copy(fontWeight = FontWeight.SemiBold)
    val Row = TextStyle(fontFamily = Geist, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val Title = TextStyle(fontFamily = Geist, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val Heading = TextStyle(fontFamily = Geist, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    val Large = TextStyle(fontFamily = Geist, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
    val Hero = TextStyle(fontFamily = Geist, fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1.5).sp)
    val HeroSmall = TextStyle(fontFamily = Geist, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    val Mono = TextStyle(fontFamily = GeistMono, fontSize = 12.sp, lineHeight = 18.sp)
}

private val scheme = darkColorScheme(
    primary = G.Accent,
    onPrimary = G.AccentInk,
    secondary = G.Accent,
    background = G.Ground,
    onBackground = G.Text,
    surface = G.Card,
    onSurface = G.Text,
    surfaceVariant = G.Raised,
    onSurfaceVariant = G.TextSecondary,
    surfaceContainerHigh = G.Card,
    surfaceContainerHighest = G.Raised,
    outline = G.Hairline,
    error = G.Negative,
)

@Composable
fun SplurgeTheme(content: @Composable () -> Unit) {
    val base = Typography()
    val typography = Typography(
        bodyLarge = base.bodyLarge.copy(fontFamily = Geist),
        bodyMedium = base.bodyMedium.copy(fontFamily = Geist),
        bodySmall = base.bodySmall.copy(fontFamily = Geist),
        labelLarge = base.labelLarge.copy(fontFamily = Geist),
        labelMedium = base.labelMedium.copy(fontFamily = Geist),
        titleLarge = base.titleLarge.copy(fontFamily = Geist),
        titleMedium = base.titleMedium.copy(fontFamily = Geist),
        headlineSmall = base.headlineSmall.copy(fontFamily = Geist),
    )
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
