package com.attbot.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * AttBot's original icon set: 24×24 hand-drawn line icons (slightly imperfect curves, round
 * caps and joins) so the UI never falls back to generic Material glyphs. Everything is drawn
 * with `Color.Black` and tinted by the caller through `Icon(tint = ...)`.
 */
object AttBotIcons {

    val Home: ImageVector by lazy {
        icon("Home") {
            stroke("M3.4,11.6 L8.2,6.4 M8.2,6.4 L12,3.4 L20.6,11.5", 2.1f)
            stroke("M5.4,10.4 C5.5,13.6 5.3,16.8 5.6,20.1 L18.5,20 C18.8,16.8 18.5,13.6 18.7,10.3", 2.1f)
            stroke("M9.8,20.1 L9.9,14.4 C11.8,14.2 13.4,14.3 14.3,14.5 L14.3,20", 2f)
            stroke("M15.8,5.8 L15.9,3.4 L18.2,3.4 L18.2,8.2", 1.8f)
        }
    }

    val Calendar: ImageVector by lazy {
        icon("Calendar") {
            stroke("M5.2,4.6 C9,4.3 14.8,4.4 18.8,4.6 C19.4,4.6 19.9,5.1 19.9,5.8 L19.8,18.8 C19.8,19.5 19.3,20 18.6,20 L5.4,20.1 C4.7,20.1 4.2,19.5 4.2,18.9 L4.1,5.8 C4.1,5.1 4.5,4.6 5.2,4.6 Z", 2.1f)
            stroke("M8.2,2.6 C8.1,3.8 8.2,5.1 8.3,6.4 M15.8,2.6 C15.9,3.9 15.7,5.2 15.8,6.4", 2.1f)
            stroke("M4.3,9.3 C9.4,9.0 14.8,9.2 19.8,9.1", 2f)
            stroke("M8.1,13.1 L8.15,13.1 M12,13.1 L12.05,13.1 M15.9,13.1 L15.95,13.1 M8.1,16.6 L8.15,16.6 M12,16.6 L12.05,16.6", 2.6f)
        }
    }

    val Flag: ImageVector by lazy {
        icon("Flag") {
            stroke("M6.1,3.2 C5.9,9.2 6.2,15.2 6,20.9", 2.2f)
            stroke("M6.1,4.4 C7.6,3.8 8.6,4.2 10.1,4.8 C11.9,5.4 13.2,5.3 14.6,4.8 C16.2,4.2 17.6,4.2 19.2,4.9 C19.3,7.6 19.2,10.4 19.1,12.8 C17.4,12.0 15.8,11.8 14.2,12.4 C12.4,13.0 10.9,13.2 9.4,12.6 C8.2,12.1 7.2,12.0 6.1,12.3", 2.1f)
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            stroke("M12,7.2 C14.65,7.1 16.9,9.35 16.8,12.05 C16.75,14.7 14.6,16.85 12.05,16.8 C9.45,16.8 7.2,14.6 7.2,12 C7.15,9.45 9.35,7.25 12,7.2 Z", 2.1f)
            stroke("M12,2.7 L12,4.3 M12,19.7 L12,21.3 M2.7,12 L4.3,12 M19.7,12 L21.3,12", 2f)
            stroke("M5.4,5.4 L6.6,6.6 M17.4,17.4 L18.6,18.6 M18.6,5.4 L17.4,6.6 M6.6,17.4 L5.4,18.6", 2f)
            stroke("M9.9,9.9 C11.1,8.8 12.9,8.8 14.1,9.9 C15.2,11.1 15.2,12.9 14.1,14.1 C12.9,15.2 11.1,15.2 9.9,14.1 C8.8,12.9 8.8,11.1 9.9,9.9 Z", 1.9f)
        }
    }

    val Pencil: ImageVector by lazy {
        icon("Pencil") {
            stroke("M4.1,20.1 L5.5,15.1 C5.7,14.5 6,14.1 6.4,13.6 L15.9,4.1 L20,8.2 L10.4,17.8 C9.9,18.3 9.4,18.5 8.9,18.7 L4.1,20.1 Z", 2.1f)
            stroke("M14.2,5.9 L18.3,9.9 M5.6,15.2 L8.9,18.5", 1.9f)
            stroke("M15.9,4.1 L17.1,2.9 C17.5,2.5 18.1,2.5 18.5,2.9 L21.1,5.5 C21.5,5.9 21.5,6.5 21.1,6.9 L20,8.2", 2f)
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            stroke("M4.4,12.7 C6.1,14.5 7.9,16.3 9.7,18 C12.9,14 16.4,10.3 19.7,6.2", 2.6f)
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            stroke("M6.1,6.1 C10,10 14,14.1 17.9,18 M18,6 C14.1,10 10,14.1 6.1,18.1", 2.3f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            stroke("M9.4,5.2 C11.6,7.5 14,9.6 16.3,11.9 C14.1,14.3 11.7,16.6 9.5,18.8", 2.3f)
        }
    }

    val ChevronLeft: ImageVector by lazy {
        icon("ChevronLeft") {
            stroke("M14.6,5.2 C12.4,7.5 10,9.6 7.7,11.9 C9.9,14.3 12.3,16.6 14.5,18.8", 2.3f)
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack") {
            stroke("M19.5,12 C15,12 10,11.9 4.8,12.1 M10.9,5.8 C8.9,7.9 7,9.9 5.1,12 C7,14.1 8.9,16.2 10.8,18.2", 2.2f)
        }
    }

    val Sparkle: ImageVector by lazy {
        icon("Sparkle") {
            stroke("M11.5,3.2 C12.2,7.6 13.7,9.1 18.1,9.9 C13.7,10.7 12.2,12.2 11.5,16.6 C10.8,12.2 9.3,10.7 4.9,9.9 C9.3,9.1 10.8,7.6 11.5,3.2 Z", 1.9f)
            stroke("M18.4,15.2 C18.7,17 19.3,17.6 21,17.9 C19.3,18.2 18.7,18.9 18.4,20.6 C18.1,18.9 17.5,18.2 15.8,17.9 C17.5,17.6 18.1,17 18.4,15.2 Z", 1.6f)
        }
    }

    val Target: ImageVector by lazy {
        icon("Target") {
            stroke("M12,3.5 C16.7,3.4 20.6,7.3 20.5,12.1 C20.45,16.7 16.7,20.55 12.05,20.5 C7.4,20.5 3.5,16.6 3.5,12 C3.45,7.4 7.3,3.55 12,3.5 Z", 2.1f)
            stroke("M12,7.6 C14.5,7.55 16.45,9.5 16.4,12 C16.35,14.4 14.5,16.4 12.05,16.4 C9.6,16.4 7.6,14.4 7.6,12 C7.55,9.5 9.5,7.65 12,7.6 Z", 2f)
            fill("M12,10.4 C12.9,10.4 13.6,11.1 13.6,12 C13.6,12.9 12.9,13.6 12,13.6 C11.1,13.6 10.4,12.9 10.4,12 C10.4,11.1 11.1,10.4 12,10.4 Z")
        }
    }

    val Clock: ImageVector by lazy {
        icon("Clock") {
            stroke("M12,3.4 C16.8,3.3 20.6,7.2 20.6,12 C20.55,16.7 16.7,20.6 12,20.6 C7.3,20.6 3.4,16.7 3.4,12 C3.35,7.4 7.2,3.5 12,3.4 Z", 2.1f)
            stroke("M12,7.1 C11.95,8.7 12.05,10.4 12,12.1 C13.2,12.9 14.4,13.6 15.6,14.3", 2.1f)
        }
    }

    val TrendUp: ImageVector by lazy {
        icon("TrendUp") {
            stroke("M3.8,16.4 C5.8,14.4 7.7,12.5 9.6,10.5 C11,11.7 12.2,13 13.4,14.2 C15.6,12 17.9,9.8 20.2,7.5", 2.2f)
            stroke("M14.8,7.1 C16.6,7.1 18.4,7.0 20.2,7.2 C20.2,9 20.1,10.8 20.1,12.6", 2.2f)
        }
    }

    val TrendDown: ImageVector = icon("TrendDown") {
        stroke("M3.8,7.5 C5.8,9.5 7.7,11.5 9.6,13.5 C11,12.3 12.2,11 13.4,9.8 C15.6,12 17.9,14.3 20.2,16.6", 2.2f)
        stroke("M14.8,16.9 C16.6,16.9 18.4,16.9 20.2,16.7 C20.2,14.9 20.1,13.1 20.1,11.3", 2.2f)
    }

    val Shield: ImageVector by lazy {
        icon("Shield") {
            stroke("M12,3.1 C13.9,4.1 15.9,4.6 19.2,5.6 C19.3,8.8 19.4,11.8 18.4,14.6 C17.6,16.8 15.4,18.9 12.05,20.8 C8.7,18.9 6.5,16.8 5.7,14.6 C4.6,11.8 4.7,8.8 4.8,5.6 C8.1,4.6 10.1,4.1 12,3.1 Z", 2.1f)
            stroke("M8.5,11.9 C9.3,12.8 10,13.6 10.8,14.4 C12,12.6 13.2,10.9 14.6,9.3", 2.1f)
        }
    }

    val Bell: ImageVector by lazy {
        icon("Bell") {
            stroke("M12,3.5 C9.2,4.4 9.1,7.9 8.6,11.2 C8.3,13.4 7.4,15.2 5.4,16.5 C8.2,17.1 15.7,17.2 18.6,16.5 C16.6,15.2 15.7,13.4 15.4,11.2 C14.9,7.9 14.8,4.4 12,3.5 Z", 2.05f)
            stroke("M10.1,19.3 C11,20.4 13,20.4 13.9,19.3", 2.05f)
            stroke("M12,3.5 C11.9,2.9 12.1,2.5 12.4,2.1", 1.8f)
        }
    }

    val Widget: ImageVector by lazy {
        icon("Widget") {
            stroke("M4.7,4.9 C6.2,4.7 7.8,4.7 9.3,4.9 C9.5,6.4 9.5,8 9.3,9.5 C7.8,9.7 6.2,9.7 4.7,9.5 C4.5,8 4.5,6.4 4.7,4.9 Z", 1.9f)
            stroke("M14.7,4.9 C16.2,4.7 17.8,4.7 19.3,4.9 C19.5,6.4 19.5,8 19.3,9.5 C17.8,9.7 16.2,9.7 14.7,9.5 C14.5,8 14.5,6.4 14.7,4.9 Z", 1.9f)
            stroke("M4.7,14.5 C6.2,14.3 7.8,14.3 9.3,14.5 C9.5,16 9.5,17.6 9.3,19.1 C7.8,19.3 6.2,19.3 4.7,19.1 C4.5,17.6 4.5,16 4.7,14.5 Z", 1.9f)
            stroke("M14.7,14.5 C16.2,14.3 17.8,14.3 19.3,14.5 C19.5,16 19.5,17.6 19.3,19.1 C17.8,19.3 16.2,19.3 14.7,19.1 C14.5,17.6 14.5,16 14.7,14.5 Z", 1.9f)
        }
    }

    /** All icons, handy for previews / icon galleries. */
    val all: List<ImageVector> by lazy {
        listOf(Home, Calendar, Flag, Settings, Pencil, Check, Close, ChevronRight, ChevronLeft, ArrowBack, Sparkle, Target, Clock, TrendUp, TrendDown, Shield, Bell, Widget)
    }
}

private fun icon(name: String, content: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = "AttBotIcons.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(content).build()

private fun ImageVector.Builder.stroke(pathData: String, width: Float) {
    addPath(
        pathData = addPathNodes(pathData),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        fill = null,
    )
}

private fun ImageVector.Builder.fill(pathData: String) {
    addPath(
        pathData = addPathNodes(pathData),
        fill = SolidColor(Color.Black),
    )
}
