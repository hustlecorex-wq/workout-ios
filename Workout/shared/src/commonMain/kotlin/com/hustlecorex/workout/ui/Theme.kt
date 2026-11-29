package com.hustlecorex.workout.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.resources.Res
import com.hustlecorex.workout.resources.inter_bold
import com.hustlecorex.workout.resources.inter_regular
import com.hustlecorex.workout.resources.inter_semibold
import org.jetbrains.compose.resources.Font

/**
 * THE v12 LOOK: near-black glass, one lime accent, three ring colours.
 *
 * Taken from the reference he picked (dark analytics app, lime highlights,
 * pink / lime / cyan activity rings), not from the dashboard any more. The
 * phone is its own product now, and the dashboard's orange read as a web page
 * squeezed onto a phone.
 *
 * The token NAMES are unchanged on purpose. Every screen reads Hcx.*, so a
 * screen that was not rebuilt still picks up the new palette instead of
 * keeping the old orange next to a lime one.
 *
 * Lime is the one action colour: the next thing to press, a set done, a ring
 * filling. Pink, cyan and violet only ever mark a CATEGORY (a ring, a muscle,
 * an activity), never an action, so the eye learns that lime means "do this".
 *
 * DARK ONLY, on purpose: used in a gym at 6am or late evening, often the only
 * lit thing in view.
 */
object Hcx {
    val Background = Color(0xFF07080A)
    val Surface = Color(0xFF111316)
    val SurfaceRaised = Color(0xFF181B1F)
    val SurfaceHigh = Color(0xFF21252A)
    val Border = Color(0xFF23272D)
    val BorderSoft = Color(0x14FFFFFF)
    val Foreground = Color(0xFFF4F5F6)
    val Muted = Color(0xFF8B919A)
    val Faint = Color(0xFF5B616B)

    /** The action colour. Next step, done, filling. */
    val Primary = Color(0xFFD2F65A)
    val PrimaryBright = Color(0xFFE6FF96)
    val PrimaryDeep = Color(0xFF8FB31F)
    val OnPrimary = Color(0xFF0B0D06)

    /** Category colours. Rings, muscles, activity kinds. Never an action. */
    val Pink = Color(0xFFFF4F8B)
    val Cyan = Color(0xFF3FE0D0)
    val Violet = Color(0xFFA28BFF)
    val Amber = Color(0xFFFFB547)
    val Blue = Color(0xFF5AA9FF)

    /** Reserved for real state, never decoration. Done is the action colour. */
    val Success = Primary
    val Warning = Color(0xFFFFB547)
    val Danger = Color(0xFFFF5C6C)

    /** v28: the music icon. Green = music allowed, red = no music, Spotify blocked. */
    val MusicOn = Color(0xFF34D399)
    val MusicOff = Danger

    /** Card fill: a hair lighter at the top, like light falling on glass. */
    val CardBrush: Brush = Brush.verticalGradient(listOf(Color(0xFF15181C), Color(0xFF0F1114)))

    /** Page fill: a faint lime glow behind the header, black below. */
    val PageBrush: Brush = Brush.verticalGradient(
        0f to Color(0xFF12160A),
        0.22f to Color(0xFF0A0B0C),
        1f to Color(0xFF07080A),
    )
}

/**
 * Inter, bundled (OFL). Regular, SemiBold and Bold are the only weights used.
 *
 * A Compose Multiplatform resource (composeResources/font), loaded in composition,
 * hence the @Composable getter where Android had a plain val over R.font.
 */
val Inter: FontFamily
    @Composable get() = FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal),
        Font(Res.font.inter_regular, FontWeight.Medium),
        Font(Res.font.inter_semibold, FontWeight.SemiBold),
        Font(Res.font.inter_bold, FontWeight.Bold),
        Font(Res.font.inter_bold, FontWeight.ExtraBold),
        Font(Res.font.inter_bold, FontWeight.Black),
    )

private val HcxDark = darkColorScheme(
    primary = Hcx.Primary,
    onPrimary = Hcx.OnPrimary,
    primaryContainer = Color(0xFF1E2608),
    onPrimaryContainer = Hcx.PrimaryBright,
    secondary = Hcx.Cyan,
    onSecondary = Hcx.OnPrimary,
    tertiary = Hcx.Pink,
    background = Hcx.Background,
    onBackground = Hcx.Foreground,
    surface = Hcx.Surface,
    onSurface = Hcx.Foreground,
    surfaceVariant = Hcx.SurfaceRaised,
    onSurfaceVariant = Hcx.Muted,
    // Neutral, not the lime: Material tints raised surfaces (dialogs, menus)
    // with this, and a lime tint turned every dialog olive.
    surfaceTint = Hcx.SurfaceHigh,
    surfaceContainer = Hcx.Surface,
    surfaceContainerHigh = Hcx.SurfaceRaised,
    surfaceContainerHighest = Hcx.SurfaceHigh,
    outline = Hcx.Border,
    outlineVariant = Hcx.Border,
    error = Hcx.Danger,
    onError = Hcx.OnPrimary,
)

/**
 * Numbers are the content of this app - a weight, a rep count, a time left.
 * Tight, heavy and tabular so they read at arm's length and do not jitter
 * while a clock runs.
 */
val NumberLarge: TextStyle
    @Composable get() = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Bold,
        fontSize = 46.sp,
        letterSpacing = (-1.8).sp,
        fontFeatureSettings = "tnum",
    )
val NumberMedium: TextStyle
    @Composable get() = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum",
    )

/**
 * No line height on the theme styles. Most Text calls pass their own fontSize,
 * and a theme line height sized for 15sp body text would then sit under a
 * 44sp number and clip it.
 */
private fun base(family: FontFamily, size: Int, weight: FontWeight, track: Double = 0.0) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    letterSpacing = track.sp,
)

@Composable
private fun hcxTypography(): Typography {
    val f = Inter
    return Typography(
        displayLarge = base(f, 48, FontWeight.Bold, -1.8),
        displayMedium = base(f, 40, FontWeight.Bold, -1.4),
        displaySmall = base(f, 32, FontWeight.Bold, -1.0),
        headlineLarge = base(f, 28, FontWeight.Bold, -0.8),
        headlineMedium = base(f, 24, FontWeight.Bold, -0.6),
        headlineSmall = base(f, 20, FontWeight.Bold, -0.4),
        titleLarge = base(f, 18, FontWeight.SemiBold, -0.3),
        titleMedium = base(f, 16, FontWeight.SemiBold, -0.2),
        titleSmall = base(f, 14, FontWeight.SemiBold, -0.1),
        bodyLarge = base(f, 15, FontWeight.Normal, -0.1),
        bodyMedium = base(f, 14, FontWeight.Normal, -0.1),
        bodySmall = base(f, 12, FontWeight.Normal, 0.0),
        labelLarge = base(f, 14, FontWeight.SemiBold, 0.0),
        labelMedium = base(f, 12, FontWeight.SemiBold, 0.2),
        labelSmall = base(f, 10, FontWeight.SemiBold, 0.6),
    )
}

@Composable
fun WorkoutTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = HcxDark,
        typography = hcxTypography(),
        content = content,
    )
}
