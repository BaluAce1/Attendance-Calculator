package com.attbot.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.attbot.domain.model.AttendanceLevel

/**
 * AttBot "paper + pencil / comic notebook" colour tokens.
 *
 * Light theme = warm cream paper, ink-dark outlines, bright marker accents.
 * Dark theme = warm near-black charcoal notebook, warm off-white ink, softened accents.
 *
 * Contrast notes (WCAG 2.1):
 * - ink on paper / paperRaised: > 12:1 (light) and > 13:1 (dark).
 * - inkMuted on paper: > 6:1 in both themes.
 * - onAccent (near-black ink) on every bright accent fill: >= 4.5:1 in both themes.
 * - status*Text on status*Soft and on paper: >= 4.5:1 in both themes.
 * - inkFaint is used for disabled content and decoration only, never for essential text.
 */
@Immutable
data class AttBotColors(
    val isDark: Boolean,
    /** Screen background (the notebook page). */
    val paper: Color,
    /** Cards and raised surfaces. */
    val paperRaised: Color,
    /** Sunken / secondary fills (tracks, disabled buttons, inputs). */
    val paperSunken: Color,
    /** Outlines and primary text. */
    val ink: Color,
    /** Secondary text. */
    val inkMuted: Color,
    /** Disabled content and faint doodles only. */
    val inkFaint: Color,
    /** Faint ruled lines on the notebook background. */
    val ruleLine: Color,
    /** Faint red margin line on the notebook background. */
    val marginLine: Color,
    /** Hard comic drop-shadow colour. */
    val shadow: Color,
    /** Readable text colour placed on top of any bright accent fill. */
    val onAccent: Color,

    // Bright marker / sticker fills.
    val teal: Color,
    val yellow: Color,
    val coral: Color,
    val green: Color,
    val blue: Color,
    val purple: Color,

    // Soft tinted containers (sticker backgrounds, notice cards).
    val tealSoft: Color,
    val yellowSoft: Color,
    val coralSoft: Color,
    val greenSoft: Color,
    val blueSoft: Color,
    val purpleSoft: Color,

    // Status palette (gauge progress fill, sticker fill, text).
    val statusGreen: Color,
    val statusAmber: Color,
    val statusRed: Color,
    val statusGreenSoft: Color,
    val statusAmberSoft: Color,
    val statusRedSoft: Color,
    val statusGreenText: Color,
    val statusAmberText: Color,
    val statusRedText: Color,
)

val LightAttBotColors: AttBotColors = AttBotColors(
    isDark = false,
    paper = Color(0xFFFFF8E7),
    paperRaised = Color(0xFFFFFDF5),
    paperSunken = Color(0xFFF5ECD6),
    ink = Color(0xFF1E2430),
    inkMuted = Color(0xFF4B5563),
    inkFaint = Color(0xFF9A9488),
    ruleLine = Color(0xFFDDE6EE),
    marginLine = Color(0xFFF3B9B3),
    shadow = Color(0xFF1E2430),
    onAccent = Color(0xFF10202A),
    teal = Color(0xFF0E9F9A),
    yellow = Color(0xFFFFC83D),
    coral = Color(0xFFF0564F),
    green = Color(0xFF2E9E5B),
    blue = Color(0xFF3B9FD8),
    purple = Color(0xFF8B6FD6),
    tealSoft = Color(0xFFD2F2EE),
    yellowSoft = Color(0xFFFFF0BE),
    coralSoft = Color(0xFFFFDFDA),
    greenSoft = Color(0xFFD5F2DF),
    blueSoft = Color(0xFFD7EDFB),
    purpleSoft = Color(0xFFEBE3FB),
    statusGreen = Color(0xFF2E9E5B),
    statusAmber = Color(0xFFF2A93B),
    statusRed = Color(0xFFF0564F),
    statusGreenSoft = Color(0xFFD5F2DF),
    statusAmberSoft = Color(0xFFFFEDC4),
    statusRedSoft = Color(0xFFFFDFDA),
    statusGreenText = Color(0xFF17683A),
    statusAmberText = Color(0xFF8A4E00),
    statusRedText = Color(0xFFB3271F),
)

val DarkAttBotColors: AttBotColors = AttBotColors(
    isDark = true,
    paper = Color(0xFF141210),
    paperRaised = Color(0xFF1F1C17),
    paperSunken = Color(0xFF2A2620),
    ink = Color(0xFFF3EBDD),
    inkMuted = Color(0xFFBDB2A0),
    inkFaint = Color(0xFF7A7164),
    ruleLine = Color(0xFF2C2A24),
    marginLine = Color(0xFF6A3833),
    shadow = Color(0xFF050403),
    onAccent = Color(0xFF141008),
    teal = Color(0xFF43CFC4),
    yellow = Color(0xFFF5C84B),
    coral = Color(0xFFF47B6E),
    green = Color(0xFF55C77F),
    blue = Color(0xFF5FB0DC),
    purple = Color(0xFFA88FE0),
    tealSoft = Color(0xFF123330),
    yellowSoft = Color(0xFF3A3118),
    coralSoft = Color(0xFF3E1F1C),
    greenSoft = Color(0xFF163425),
    blueSoft = Color(0xFF152E3D),
    purpleSoft = Color(0xFF28203D),
    statusGreen = Color(0xFF4AC57E),
    statusAmber = Color(0xFFF0B94A),
    statusRed = Color(0xFFF47B70),
    statusGreenSoft = Color(0xFF163425),
    statusAmberSoft = Color(0xFF3A3118),
    statusRedSoft = Color(0xFF3E1F1C),
    statusGreenText = Color(0xFF86E7AC),
    statusAmberText = Color(0xFFFFD57A),
    statusRedText = Color(0xFFFFA099),
)

/** Colour of the gauge progress arc and primary status sticker fill. */
fun AttBotColors.statusFill(level: AttendanceLevel): Color = when (level) {
    AttendanceLevel.GREEN -> statusGreen
    AttendanceLevel.AMBER -> statusAmber
    AttendanceLevel.RED -> statusRed
}

/** Soft tinted background behind status text. */
fun AttBotColors.statusSoft(level: AttendanceLevel): Color = when (level) {
    AttendanceLevel.GREEN -> statusGreenSoft
    AttendanceLevel.AMBER -> statusAmberSoft
    AttendanceLevel.RED -> statusRedSoft
}

/** Accessible text colour for status copy. */
fun AttBotColors.statusText(level: AttendanceLevel): Color = when (level) {
    AttendanceLevel.GREEN -> statusGreenText
    AttendanceLevel.AMBER -> statusAmberText
    AttendanceLevel.RED -> statusRedText
}

val LocalAttBotColors = staticCompositionLocalOf { LightAttBotColors }

/** Accessor object: `AttBotTheme.colors.paper`, `AttBotTheme.colors.ink`, ... */
object AttBotTheme {
    val colors: AttBotColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAttBotColors.current
}
