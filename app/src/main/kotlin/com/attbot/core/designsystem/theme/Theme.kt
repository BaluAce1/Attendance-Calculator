package com.attbot.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

/** Slightly soft, hand-cut corner shapes. Cards use 22.dp, buttons 16.dp, chips are pill-like. */
object AttBotShapes {
    val card = RoundedCornerShape(22.dp)
    val cardSmall = RoundedCornerShape(16.dp)
    val button = RoundedCornerShape(16.dp)
    val chip = RoundedCornerShape(50)
    val field = RoundedCornerShape(14.dp)
}

/** Accessor: `AttBotTheme.type.titleLarge`, `AttBotTheme.type.gaugeValue`, ... */
object AttBotType {
    val current: AttBotTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalAttBotTypography.current
}

val LocalAttBotMotion = staticCompositionLocalOf { Motion }

/**
 * Timing tokens. Every animated value in the app is driven by Compose animations
 * (`animate*AsState`, `AnimatedContent`, ...) which honour the system animator duration scale
 * (Settings > Accessibility > Remove animations / Developer options): when the scale is 0,
 * Compose snaps to the end value instead of animating. Infinite decorative animations are
 * avoided for the same reason (battery + reduced motion).
 */
object Motion {
    /** Slow, deliberate sweep so a mark visibly counts the gauge up/down instead of snapping. */
    const val gaugeSweepMillis = 2_000
    const val quickMillis = 180
    const val standardMillis = 320
    const val emphasizedMillis = 480
}

private fun lightColorSchemeFrom(c: AttBotColors) = lightColorScheme(
    primary = c.teal,
    onPrimary = c.onAccent,
    primaryContainer = c.tealSoft,
    onPrimaryContainer = c.ink,
    secondary = c.yellow,
    onSecondary = c.onAccent,
    secondaryContainer = c.yellowSoft,
    onSecondaryContainer = c.ink,
    tertiary = c.coral,
    onTertiary = c.onAccent,
    tertiaryContainer = c.coralSoft,
    onTertiaryContainer = c.ink,
    background = c.paper,
    onBackground = c.ink,
    surface = c.paperRaised,
    onSurface = c.ink,
    surfaceVariant = c.paperSunken,
    onSurfaceVariant = c.inkMuted,
    surfaceContainer = c.paperRaised,
    surfaceContainerHigh = c.paperRaised,
    surfaceContainerLow = c.paper,
    outline = c.ink,
    outlineVariant = c.inkFaint,
    error = c.statusRed,
    onError = c.onAccent,
    errorContainer = c.statusRedSoft,
    onErrorContainer = c.statusRedText,
    scrim = Color(0xFF000000),
)

private fun darkColorSchemeFrom(c: AttBotColors) = darkColorScheme(
    primary = c.teal,
    onPrimary = c.onAccent,
    primaryContainer = c.tealSoft,
    onPrimaryContainer = c.ink,
    secondary = c.yellow,
    onSecondary = c.onAccent,
    secondaryContainer = c.yellowSoft,
    onSecondaryContainer = c.ink,
    tertiary = c.coral,
    onTertiary = c.onAccent,
    tertiaryContainer = c.coralSoft,
    onTertiaryContainer = c.ink,
    background = c.paper,
    onBackground = c.ink,
    surface = c.paperRaised,
    onSurface = c.ink,
    surfaceVariant = c.paperSunken,
    onSurfaceVariant = c.inkMuted,
    surfaceContainer = c.paperRaised,
    surfaceContainerHigh = c.paperRaised,
    surfaceContainerLow = c.paper,
    outline = c.ink,
    outlineVariant = c.inkFaint,
    error = c.statusRed,
    onError = c.onAccent,
    errorContainer = c.statusRedSoft,
    onErrorContainer = c.statusRedText,
    scrim = Color(0xFF000000),
)

private val AttBotM3Shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Root theme for AttBot.
 *
 * @param darkTheme follows the system by default; explicit values are used by previews and tests.
 */
@Composable
fun AttBotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkAttBotColors else LightAttBotColors
    val typography = AttBotTypography()
    val colorScheme = if (darkTheme) darkColorSchemeFrom(colors) else lightColorSchemeFrom(colors)

    CompositionLocalProvider(
        LocalAttBotColors provides colors,
        LocalAttBotTypography provides typography,
        LocalAttBotMotion provides Motion,
        LocalContentColor provides colors.ink,
        LocalTextStyle provides typography.bodyMedium,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = materialTypographyFrom(typography),
            shapes = AttBotM3Shapes,
            content = content,
        )
    }
}
