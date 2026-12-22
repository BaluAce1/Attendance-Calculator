package com.attbot.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.attbot.MainActivity
import com.attbot.R
import com.attbot.actions.TodayMarkKind
import com.attbot.core.designsystem.theme.DarkAttBotColors
import com.attbot.core.designsystem.theme.LightAttBotColors
import com.attbot.di.AttBotEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlin.math.roundToInt

/** Action-parameter keys shared by the widget buttons and [WidgetActionCallback]. */
object WidgetActionKeys {
    val MARK_KIND = ActionParameters.Key<String>("com.attbot.widget.MARK_KIND")
    val SEMESTER_ID = ActionParameters.Key<Long>("com.attbot.widget.SEMESTER_ID")
    val DATE_EPOCH_DAY = ActionParameters.Key<Long>("com.attbot.widget.DATE_EPOCH_DAY")
}

/**
 * AttBot's home-screen widget (Glance), drawn in the same paper + pencil notebook style as the
 * app: a ruled notebook page with a red margin rule, a centred hand-drawn 270° gauge with target
 * pin, and, on an unmarked conducted day, two sketch-sticker buttons — a little robot raising its
 * hand for Present and an empty dotted-outline bench for Absent. Tapping either marks today in
 * place; afterwards the widget locks: the chosen mark becomes a static stamp, the percentage delta
 * appears under the gauge, and a pencil chip opens the app directly on today's edit dialog. The
 * rest of the widget opens the app. There is deliberately no "No class" action on the widget.
 */
class AttBotWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val loader = EntryPointAccessors.fromApplication(
            context.applicationContext,
            AttBotEntryPoint::class.java,
        ).widgetStateLoader()
        val state = loader.load()
        // Persist the fresh snapshot before composing. An already-running session is refreshed by
        // update() via a state-change event, so the content reads the live state through
        // currentState<Preferences>() and recomposes as soon as the data changes.
        updateAppWidgetState(context, id) { preferences ->
            WidgetStateCodec.write(preferences, state)
        }
        provideContent {
            val preferences = currentState<Preferences>()
            val current = WidgetStateCodec.read(preferences) ?: state
            AttBotWidgetContent(current)
        }
    }
}

/** Pure layout for [WidgetUiState]; all text and numbers are pre-computed by the factory. */
@Composable
internal fun AttBotWidgetContent(state: WidgetUiState) {
    val context = LocalContext.current
    val dark = isDark(context)
    val density = context.resources.displayMetrics.density
    val size = LocalSize.current
    val widthPx = widgetDimensionPx(size.width.value, fallbackDp = 280f, density = density)
    val heightPx = widgetDimensionPx(size.height.value, fallbackDp = 124f, density = density)
    val paper = remember(dark, widthPx, heightPx, density) {
        WidgetArtRenderer.renderNotebookBackground(dark, widthPx, heightPx, density)
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(imageProvider = ImageProvider(paper), contentScale = ContentScale.FillBounds)
            .cornerRadius(22.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(8.dp),
    ) {
        if (state.emptyMessage != null) {
            Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.emptyMessage,
                    style = TextStyle(
                        color = InkColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = HandFont,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 3,
                )
            }
            return@Box
        }

        when (state.todayState) {
            WidgetTodayState.NONE -> Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                GaugeCenter(state)
            }

            WidgetTodayState.QUICK_ACTIONS -> Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                widgetIdOrNull(state)?.let { (semesterId, dateEpochDay) ->
                    WidgetMarkButton(
                        label = "Present",
                        markKind = TodayMarkKind.PRESENT,
                        semesterId = semesterId,
                        dateEpochDay = dateEpochDay,
                        fill = LightAttBotColors.greenSoft to DarkAttBotColors.greenSoft,
                        seed = 41,
                        modifier = GlanceModifier.defaultWeight(),
                    ) {
                        RobotIllustration(size = 40.dp)
                    }
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    GaugeCenter(state)
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    WidgetMarkButton(
                        label = "Absent",
                        markKind = TodayMarkKind.ABSENT,
                        semesterId = semesterId,
                        dateEpochDay = dateEpochDay,
                        fill = LightAttBotColors.coralSoft to DarkAttBotColors.coralSoft,
                        seed = 42,
                        modifier = GlanceModifier.defaultWeight(),
                    ) {
                        BenchIllustration(size = 40.dp)
                    }
                } ?: GaugeCenter(state)
            }

            WidgetTodayState.LOCKED_PRESENT -> LockedRow(state, present = true)
            WidgetTodayState.LOCKED_ABSENT -> LockedRow(state, present = false)
        }
    }
}

private fun widgetIdOrNull(state: WidgetUiState): Pair<Long, Long>? {
    val semesterId = state.actionSemesterId ?: return null
    val epochDay = state.actionDateEpochDay ?: return null
    return semesterId to epochDay
}

/** Centred gauge with either the pre-mark counts or the post-mark percentage delta below it. */
@Composable
private fun GaugeCenter(state: WidgetUiState) {
    Column(
        modifier = GlanceModifier.width(82.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetGauge(
            fraction = state.gaugeFraction,
            targetFraction = state.targetFraction,
            percentText = state.percentText,
            description = state.gaugeDescription,
            level = state.level,
            size = 72.dp,
        )
        Spacer(modifier = GlanceModifier.height(1.dp))
        val deltaText = state.deltaText
        val deltaTone = state.deltaTone
        if (deltaText != null && deltaTone != null) {
            Text(
                text = deltaText,
                style = TextStyle(
                    color = deltaColor(deltaTone),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = HandFont,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        } else {
            Text(
                text = state.countsText,
                style = TextStyle(
                    color = MutedColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = HandFont,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

/** Two sketch-sticker buttons: robot raising its hand (Present) and empty bench (Absent). */
@Composable
private fun WidgetMarkButton(
    label: String,
    markKind: TodayMarkKind,
    semesterId: Long,
    dateEpochDay: Long,
    fill: Pair<Color, Color>,
    seed: Int,
    modifier: GlanceModifier,
    illustration: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dark = isDark(context)
    val density = context.resources.displayMetrics.density
    val widthPx = (76f * density).roundToInt().coerceAtLeast(48)
    val heightPx = (84f * density).roundToInt().coerceAtLeast(48)
    val background = remember(dark, fill, seed, widthPx, heightPx, density) {
        WidgetArtRenderer.renderSketchCard(
            dark = dark,
            fill = if (dark) fill.second else fill.first,
            widthPx = widthPx,
            heightPx = heightPx,
            density = density,
            seed = seed,
            cornerRadiusDp = 16f,
            outlineDp = 1.8f,
        )
    }
    val action = actionRunCallback<WidgetActionCallback>(
        actionParametersOf(
            WidgetActionKeys.MARK_KIND to markKind.name,
            WidgetActionKeys.SEMESTER_ID to semesterId,
            WidgetActionKeys.DATE_EPOCH_DAY to dateEpochDay,
        ),
    )
    Box(
        modifier = modifier
            .height(84.dp)
            .background(imageProvider = ImageProvider(background), contentScale = ContentScale.FillBounds)
            .clickable(action)
            .semantics { contentDescription = "Mark today $label" }
            .padding(start = 5.dp, end = 7.dp, top = 5.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            illustration()
            Spacer(modifier = GlanceModifier.height(1.dp))
            Text(
                text = label,
                style = TextStyle(
                    color = InkColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = HandFont,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * Locked state after marking: the chosen mark stays as a static stamped sticker and a small
 * pencil chip opens the app directly on today's edit dialog. The rest still opens the app.
 */
@Composable
private fun LockedRow(state: WidgetUiState, present: Boolean) {
    Row(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetLockedStamp(
            present = present,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(modifier = GlanceModifier.width(4.dp))
        GaugeCenter(state)
        Spacer(modifier = GlanceModifier.width(4.dp))
        Box(
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            WidgetPencilButton()
        }
    }
}

@Composable
private fun WidgetLockedStamp(present: Boolean, modifier: GlanceModifier) {
    val context = LocalContext.current
    val dark = isDark(context)
    val density = context.resources.displayMetrics.density
    val fill = if (present) {
        LightAttBotColors.greenSoft to DarkAttBotColors.greenSoft
    } else {
        LightAttBotColors.coralSoft to DarkAttBotColors.coralSoft
    }
    val widthPx = (76f * density).roundToInt().coerceAtLeast(48)
    val heightPx = (84f * density).roundToInt().coerceAtLeast(48)
    val background = remember(dark, present, widthPx, heightPx, density) {
        WidgetArtRenderer.renderSketchCard(
            dark = dark,
            fill = if (dark) fill.second else fill.first,
            widthPx = widthPx,
            heightPx = heightPx,
            density = density,
            seed = if (present) 61 else 62,
            cornerRadiusDp = 16f,
            outlineDp = 1.8f,
        )
    }
    val label = if (present) "Present" else "Absent"
    Box(
        modifier = modifier
            .height(84.dp)
            .background(imageProvider = ImageProvider(background), contentScale = ContentScale.FillBounds)
            .semantics {
                contentDescription = if (present) "Today marked present" else "Today marked absent"
            }
            .padding(start = 5.dp, end = 7.dp, top = 5.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (present) {
                RobotIllustration(size = 38.dp)
            } else {
                BenchIllustration(size = 38.dp)
            }
            Spacer(modifier = GlanceModifier.height(1.dp))
            Text(
                text = label,
                style = TextStyle(
                    color = InkColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = HandFont,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WidgetPencilButton() {
    val context = LocalContext.current
    val dark = isDark(context)
    val density = context.resources.displayMetrics.density
    val editAction = androidx.glance.appwidget.action.actionStartActivity(
        Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_TODAY_EDIT),
        actionParametersOf(),
    )
    val sizePx = (58f * density).roundToInt().coerceAtLeast(40)
    val background = remember(dark, sizePx, density) {
        WidgetArtRenderer.renderSketchCard(
            dark = dark,
            fill = if (dark) DarkAttBotColors.yellow else LightAttBotColors.yellow,
            widthPx = sizePx,
            heightPx = sizePx,
            density = density,
            seed = 53,
            cornerRadiusDp = 16f,
            outlineDp = 1.8f,
        )
    }
    Box(
        modifier = GlanceModifier
            .size(58.dp)
            .background(imageProvider = ImageProvider(background), contentScale = ContentScale.FillBounds)
            .clickable(editAction)
            .semantics { contentDescription = "Edit today" },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_pencil),
            contentDescription = null,
            colorFilter = ColorFilter.tint(OnAccentColor),
            modifier = GlanceModifier.size(22.dp),
        )
    }
}

@Composable
private fun RobotIllustration(size: Dp) {
    val context = LocalContext.current
    val dark = isDark(context)
    val density = context.resources.displayMetrics.density
    val sizePx = (size.value * density).roundToInt().coerceAtLeast(32)
    val bitmap = remember(dark, sizePx, density) {
        WidgetArtRenderer.renderRobotRaisingHand(dark, sizePx, density)
    }
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = null,
        modifier = GlanceModifier.size(size),
    )
}

@Composable
private fun BenchIllustration(size: Dp) {
    val context = LocalContext.current
    val dark = isDark(context)
    val density = context.resources.displayMetrics.density
    val sizePx = (size.value * density).roundToInt().coerceAtLeast(32)
    val bitmap = remember(dark, sizePx, density) {
        WidgetArtRenderer.renderEmptyBench(dark, sizePx, density)
    }
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = null,
        modifier = GlanceModifier.size(size),
    )
}

private fun isDark(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

private fun widgetDimensionPx(dp: Float, fallbackDp: Float, density: Float): Int {
    val safeDp = if (dp.isFinite() && dp > 0f) dp else fallbackDp
    return (safeDp * density).roundToInt().coerceIn(64, 2400)
}

private val HandFont = FontFamily("casual")

private fun DayNight(day: Color, night: Color): ColorProvider =
    androidx.glance.color.ColorProvider(day = day, night = night)

private val InkColor = DayNight(LightAttBotColors.ink, DarkAttBotColors.ink)
private val MutedColor = DayNight(LightAttBotColors.inkMuted, DarkAttBotColors.inkMuted)
private val OnAccentColor = DayNight(LightAttBotColors.onAccent, DarkAttBotColors.onAccent)

private fun deltaColor(tone: WidgetDeltaTone): ColorProvider = when (tone) {
    WidgetDeltaTone.GAIN -> DayNight(
        LightAttBotColors.statusGreenText,
        DarkAttBotColors.statusGreenText,
    )
    WidgetDeltaTone.LOSS -> DayNight(
        LightAttBotColors.statusRedText,
        DarkAttBotColors.statusRedText,
    )
    WidgetDeltaTone.NEUTRAL -> MutedColor
}
