package com.attbot.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.background
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.attbot.MainActivity
import com.attbot.R
import com.attbot.actions.TodayMarkKind
import com.attbot.di.AttBotEntryPoint
import com.attbot.domain.model.AttendanceLevel
import dagger.hilt.android.EntryPointAccessors

/** Action-parameter keys shared by the widget buttons and [WidgetActionCallback]. */
object WidgetActionKeys {
    val MARK_KIND = ActionParameters.Key<String>("com.attbot.widget.MARK_KIND")
    val SEMESTER_ID = ActionParameters.Key<Long>("com.attbot.widget.SEMESTER_ID")
    val DATE_EPOCH_DAY = ActionParameters.Key<Long>("com.attbot.widget.DATE_EPOCH_DAY")
}

/**
 * AttBot's home-screen widget (Glance), drawn in the same paper + ink notebook palette as the app.
 *
 * Pictorial layout: a small ring gauge on the left; on the right two big green ✓ / coral ✗
 * stickers on a conducted, still-unmarked day. Tapping one marks today in place, after which the
 * widget locks: the chosen mark stays as a stamped symbol, the delta from the old percentage
 * appears under the gauge, and a small pencil opens the app directly on today's edit dialog. The
 * rest of the widget always opens the app. Weekends, holidays and no-class days show the gauge
 * only (there is no "No class" action on the widget).
 */
class AttBotWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val loader = EntryPointAccessors.fromApplication(
            context.applicationContext,
            AttBotEntryPoint::class.java,
        ).widgetStateLoader()
        val state = loader.load()
        provideContent {
            AttBotWidgetContent(state)
        }
    }
}

/** Pure layout for [WidgetUiState]; all text and numbers are pre-computed by the factory. */
@Composable
internal fun AttBotWidgetContent(state: WidgetUiState) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(day = PaperDay, night = PaperNight)
            .cornerRadius(22.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(10.dp),
    ) {
        if (state.emptyMessage != null) {
            Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.emptyMessage,
                    style = TextStyle(
                        color = DayNight(InkDay, InkNight),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 3,
                )
            }
            return@Box
        }

        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GaugeColumn(state = state)
            Spacer(modifier = GlanceModifier.width(8.dp))
            Box(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                when (state.todayState) {
                    WidgetTodayState.QUICK_ACTIONS -> WidgetQuickActions(
                        semesterId = state.actionSemesterId,
                        dateEpochDay = state.actionDateEpochDay,
                    )

                    WidgetTodayState.LOCKED_PRESENT -> WidgetLockedToday(present = true)
                    WidgetTodayState.LOCKED_ABSENT -> WidgetLockedToday(present = false)
                    WidgetTodayState.NONE -> Box(modifier = GlanceModifier.fillMaxSize()) {}
                }
            }
        }
    }
}

/** Small gauge + either the subtle counts (unmarked) or the post-mark delta. */
@Composable
private fun GaugeColumn(state: WidgetUiState) {
    Column(
        modifier = GlanceModifier.width(66.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetGauge(
            fraction = state.gaugeFraction,
            percentText = state.percentText,
            description = state.gaugeDescription,
            level = state.level,
            size = 60.dp,
        )
        Spacer(modifier = GlanceModifier.height(2.dp))
        val deltaText = state.deltaText
        val deltaTone = state.deltaTone
        if (deltaText != null && deltaTone != null) {
            Text(
                text = deltaText,
                style = TextStyle(
                    color = deltaColor(deltaTone),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        } else {
            Text(
                text = state.countsText,
                style = TextStyle(
                    color = DayNight(MutedDay, MutedNight),
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

/** Two big pictorial stickers: green ✓ Present and coral ✗ Absent. No "No class" action. */
@Composable
private fun WidgetQuickActions(semesterId: Long?, dateEpochDay: Long?) {
    if (semesterId == null || dateEpochDay == null) return
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetMarkSticker(
            label = "Present",
            markKind = TodayMarkKind.PRESENT,
            iconRes = R.drawable.ic_widget_check,
            semesterId = semesterId,
            dateEpochDay = dateEpochDay,
            fillDay = GreenDay,
            fillNight = GreenNight,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        WidgetMarkSticker(
            label = "Absent",
            markKind = TodayMarkKind.ABSENT,
            iconRes = R.drawable.ic_widget_cross,
            semesterId = semesterId,
            dateEpochDay = dateEpochDay,
            fillDay = CoralDay,
            fillNight = CoralNight,
            modifier = GlanceModifier.defaultWeight(),
        )
    }
}

@Composable
private fun WidgetMarkSticker(
    label: String,
    markKind: TodayMarkKind,
    iconRes: Int,
    semesterId: Long,
    dateEpochDay: Long,
    fillDay: Color,
    fillNight: Color,
    modifier: GlanceModifier,
) {
    val action = actionRunCallback<WidgetActionCallback>(
        actionParametersOf(
            WidgetActionKeys.MARK_KIND to markKind.name,
            WidgetActionKeys.SEMESTER_ID to semesterId,
            WidgetActionKeys.DATE_EPOCH_DAY to dateEpochDay,
        ),
    )
    Box(
        modifier = modifier
            .height(52.dp)
            .background(day = fillDay, night = fillNight)
            .cornerRadius(14.dp)
            .clickable(action)
            .semantics { contentDescription = "Mark today $label" },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(DayNight(OnAccentDay, OnAccentNight)),
                modifier = GlanceModifier.width(20.dp).height(20.dp),
            )
            Spacer(modifier = GlanceModifier.height(1.dp))
            Text(
                text = label,
                style = TextStyle(
                    color = DayNight(OnAccentDay, OnAccentNight),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * Locked state after marking: the chosen sticker stays as a static stamped symbol and a small
 * pencil opens the app directly on today's edit dialog. The rest of the widget still opens the app.
 */
@Composable
private fun WidgetLockedToday(present: Boolean) {
    val context = LocalContext.current
    val editAction = androidx.glance.appwidget.action.actionStartActivity(
        Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_TODAY_EDIT),
        actionParametersOf(),
    )
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier
                .defaultWeight()
                .height(52.dp)
                .background(
                    day = if (present) GreenDay else CoralDay,
                    night = if (present) GreenNight else CoralNight,
                )
                .cornerRadius(14.dp)
                .semantics {
                    contentDescription = if (present) "Today marked present" else "Today marked absent"
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                provider = ImageProvider(if (present) R.drawable.ic_widget_check else R.drawable.ic_widget_cross),
                contentDescription = null,
                colorFilter = ColorFilter.tint(DayNight(OnAccentDay, OnAccentNight)),
                modifier = GlanceModifier.width(20.dp).height(20.dp),
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            Text(
                text = if (present) "Present" else "Absent",
                style = TextStyle(
                    color = DayNight(OnAccentDay, OnAccentNight),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
        Spacer(modifier = GlanceModifier.width(6.dp))
        Box(
            modifier = GlanceModifier
                .width(44.dp)
                .height(52.dp)
                .background(day = YellowDay, night = YellowNight)
                .cornerRadius(14.dp)
                .clickable(editAction)
                .semantics { contentDescription = "Edit today" },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_pencil),
                contentDescription = null,
                colorFilter = ColorFilter.tint(OnAccent),
                modifier = GlanceModifier.width(20.dp).height(20.dp),
            )
        }
    }
}

private fun DayNight(day: Color, night: Color): ColorProvider =
    androidx.glance.color.ColorProvider(day = day, night = night)

private fun deltaColor(tone: WidgetDeltaTone): ColorProvider = when (tone) {
    WidgetDeltaTone.GAIN -> DayNight(GreenTextDay, GreenTextNight)
    WidgetDeltaTone.LOSS -> DayNight(CoralTextDay, CoralTextNight)
    WidgetDeltaTone.NEUTRAL -> DayNight(MutedDay, MutedNight)
}

private val PaperDay = Color(0xFFFFFDF5)
private val PaperNight = Color(0xFF1D2028)
private val InkDay = Color(0xFF1E2430)
private val InkNight = Color(0xFFF4ECDC)
private val MutedDay = Color(0xFF4B5563)
private val MutedNight = Color(0xFFB8B1A3)
private val GreenDay = Color(0xFF2E9E5B)
private val GreenNight = Color(0xFF4CCB84)
private val CoralDay = Color(0xFFF0564F)
private val CoralNight = Color(0xFFFF7A70)
private val YellowDay = Color(0xFFF6C453)
private val YellowNight = Color(0xFFE0AE3F)
private val OnAccentDay = Color(0xFF10202A)
private val OnAccentNight = Color(0xFF10161C)
private val OnAccent: ColorProvider = androidx.glance.color.ColorProvider(
    day = OnAccentDay,
    night = OnAccentNight,
)

private val GreenTextDay = Color(0xFF17683A)
private val GreenTextNight = Color(0xFF86E7AC)
private val CoralTextDay = Color(0xFFB8342E)
private val CoralTextNight = Color(0xFFFFA79F)
