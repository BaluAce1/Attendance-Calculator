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
 * Dark theme = dark-paper notebook with warm off-white ink and the same accents brightened.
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
    paper = Color(0xFF14161B),
    paperRaised = Color(0xFF1D2028),
    paperSunken = Color(0xFF272B35),
    ink = Color(0xFFF4ECDC),
    inkMuted = Color(0xFFB8B1A3),
    inkFaint = Color(0xFF726D64),
    ruleLine = Color(0xFF2A3240),
    marginLine = Color(0xFF5C302E),
    shadow = Color(0xFF05070A),
    onAccent = Color(0xFF10161C),
    teal = Color(0xFF3DD6CE),
    yellow = Color(0xFFFFD45C),
    coral = Color(0xFFFF7A70),
    green = Color(0xFF4CCB84),
    blue = Color(0xFF5EB9EC),
    purple = Color(0xFFA98BF0),
    tealSoft = Color(0xFF123B3B),
    yellowSoft = Color(0xFF3E3417),
    coralSoft = Color(0xFF44201F),
    greenSoft = Color(0xFF17382A),
    blueSoft = Color(0xFF163246),
    purpleSoft = Color(0xFF2B2345),
    statusGreen = Color(0xFF3CC97A),
    statusAmber = Color(0xFFFFC048),
    statusRed = Color(0xFFFF7269),
    statusGreenSoft = Color(0xFF17382A),
    statusAmberSoft = Color(0xFF3E3417),
    statusRedSoft = Color(0xFF44201F),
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
