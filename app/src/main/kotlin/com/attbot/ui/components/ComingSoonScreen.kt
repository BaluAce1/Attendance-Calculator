package com.attbot.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.attbot.core.designsystem.component.SketchCard
import com.attbot.core.designsystem.component.SketchDivider
import com.attbot.core.designsystem.component.SparkleDoodle
import com.attbot.core.designsystem.component.SquiggleDoodle
import com.attbot.core.designsystem.component.StickerChip
import com.attbot.core.designsystem.icons.AttBotIcons
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType

/**
 * Shared placeholder used by the Calendar, Plan and Settings destinations during Phase 1.
 * Each real screen replaces its wrapper in Phases 3–5; this keeps the navigation shell
 * polished and on-brand in the meantime.
 */
@Composable
fun ComingSoonScreen(
    title: String,
    phaseLabel: String,
    icon: ImageVector,
    headline: String,
    message: String,
    accent: Color,
    accentSoft: Color,
    seed: Int,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 10.dp, bottom = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = title, style = type.headlineLarge, color = colors.ink, modifier = Modifier.weight(1f))
            SparkleDoodle(color = accent, size = 28.dp)
        }
        Text(
            text = "AttBot · $title",
            style = type.bodyMedium,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 1.dp),
        )

        SketchCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp),
            fill = colors.paperRaised,
            cornerRadius = 24.dp,
            seed = seed,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .sketchyBackground(
                            fill = accent,
                            outline = colors.ink,
                            shadow = colors.shadow,
                            cornerRadius = 28.dp,
                            outlineWidth = 2.2.dp,
                            shadowX = 4.dp,
                            shadowY = 5.dp,
                            jitter = 1.1.dp,
                            seed = seed + 3,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(46.dp),
                    )
                }
            }

            Text(
                text = "Coming soon",
                style = type.handNote,
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
            )
            Text(
                text = headline,
                style = type.headlineMedium,
                color = colors.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 6.dp, end = 6.dp),
            )
            Text(
                text = message,
                style = type.bodyMedium,
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, start = 4.dp, end = 4.dp),
            )

            SketchDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                seed = seed + 9,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StickerChip(
                    text = phaseLabel,
                    containerColor = accentSoft,
                    contentColor = colors.ink,
                    icon = AttBotIcons.Clock,
                    seed = seed + 11,
                    shadow = false,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Meanwhile, Home is ready for a look.",
                style = type.handNote,
                color = colors.inkMuted,
            )
            Spacer(Modifier.width(8.dp))
            SquiggleDoodle(
                modifier = Modifier.size(width = 40.dp, height = 10.dp),
                color = accent,
            )
        }
    }
}
