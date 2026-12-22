package com.softyfy.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Palette mirrored exactly from the PWA's CSS custom properties (frontend/src/index.css). */
object SoftyFyColors {
    // Core palette from PWA --color-* and --sn-* variables
    val Base = Color(0xFF030303)           // --color-base / --sn-ink
    val Surface = Color(0xFF101516)        // --color-surface / --sn-panel
    val SurfaceAlt = Color(0xFF1A1A1A)     // --sn-panel-raised / --metro-surface
    val Elevated = Color(0xFF192021)       // --color-elevated
    val ElevatedHover = Color(0xFF222C2C)  // --color-elevated-hover
    val MiniStart = Color(0xFF29272D)      // --color-mini-start
    val MiniMid = Color(0xFF1C1B20)        // --color-mini-mid
    val MiniEnd = Color(0xFF211C22)        // --color-mini-end
    val Line = Color(0xFFFFFFFF).copy(alpha = 0.065f)  // --color-line / --sn-rule
    val LineStrong = Color(0xFF444444)     // darker border
    val Fg = Color(0xFFF1F1E9)             // --color-fg
    val Muted = Color(0xFFAAAAAA)          // --color-muted / --sn-copy
    val Dim = Color(0xFF777777)            // --color-dim
    val Accent = Color(0xFFFF4E45)         // --color-accent / --sn-chartreuse / --metro-accent
    val AccentStrong = Color(0xFFFF6A62)   // --color-accent-strong
    val AccentSoft = Color(0xFFFF8A84)     // --color-accent-soft
    val Liked = Color(0xFFFF3B68)          // --color-danger / liked pink
    val PlaySurface = Color(0xFFF5F3EC)    // --sn-chartreuse light bg for play button
    val OnPlaySurface = Color(0xFF111111)
    val Live = Color(0xFFA6F0C8)           // live green

    // Metro mobile palette (from @media max-width: 767px)
    val MetroSurface = Color(0xFF1A1A1A)
    val MetroSurface2 = Color(0xFF242424)
    val MetroMuted = Color(0xFFAAAAAA)
    val MetroCardBg = Color(0xFF272727)    // metro-chip background
}

private val DarkColors = darkColorScheme(
    primary = SoftyFyColors.Accent,
    onPrimary = Color(0xFF0F0F0F),
    secondary = SoftyFyColors.Fg,
    secondaryContainer = SoftyFyColors.Elevated,
    onSecondaryContainer = SoftyFyColors.Fg,
    background = SoftyFyColors.Base,
    onBackground = SoftyFyColors.Fg,
    surface = SoftyFyColors.Surface,
    onSurface = SoftyFyColors.Fg,
    surfaceVariant = SoftyFyColors.SurfaceAlt,
    onSurfaceVariant = SoftyFyColors.Muted,
    surfaceContainer = SoftyFyColors.SurfaceAlt,
    surfaceContainerHigh = SoftyFyColors.Elevated,
    surfaceContainerHighest = SoftyFyColors.Elevated,
    outline = SoftyFyColors.LineStrong,
    error = Color(0xFFFF8C91),
)

private val LightColors = darkColorScheme(
    primary = SoftyFyColors.Accent,
    onPrimary = Color(0xFF0F0F0F),
    background = SoftyFyColors.Base,
    onBackground = SoftyFyColors.Fg,
    surface = SoftyFyColors.Surface,
    onSurface = SoftyFyColors.Fg,
)

// Typography matching PWA's sonic-serif and font sizes
private val SoftyFyTypography = Typography(
    // Display styles (using serif-like sizing)
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.04).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.035).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.03).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.02).sp,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodySmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelMedium = TextStyle(
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.12.sp,
    ),
    // Custom: eyebrow text (uppercase, tracking wide)
    labelSmall = TextStyle(
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.8.sp,
    ),
)

private val SoftyFyShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun SoftyFyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = SoftyFyTypography,
        shapes = SoftyFyShapes,
        content = content,
    )
}
