package com.attbot

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.UserSettings
import com.attbot.domain.repository.SettingsRepository
import com.attbot.ui.AttBotApp
import com.attbot.widget.WidgetRefreshObserver
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Single-Activity entry point.
 *
 * - Installs the branded splash screen (paper background, original ring-gauge sticker) and
 *   hands off to `Theme.AttBot` via `postSplashScreenTheme`.
 * - Draws edge-to-edge; the Compose tree handles system-bar insets itself.
 * - Observes [SettingsRepository] for the user's System / Light / Dark theme override.
 * - No blocking work happens here. The widget is kept in sync by [WidgetRefreshObserver] (data
 *   changes while the process is alive) plus a refresh request on every resume (external changes
 *   made while the process was dead). Both are best effort and off the main thread.
 * - A widget pencil tap starts this activity with [ACTION_OPEN_TODAY_EDIT], which asks the
 *   Compose tree to open today's edit dialog as soon as Home is visible.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var widgetRefreshObserver: WidgetRefreshObserver

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val openTodayEditRequest = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Starts watching Room/settings for widget-relevant changes (idempotent, app lifetime).
        widgetRefreshObserver.start()
        consumeOpenTodayEditIntent(intent)
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = UserSettings(),
            )
            val darkTheme = when (settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            AttBotTheme(darkTheme = darkTheme) {
                AttBotApp(
                    openTodayEditRequest = openTodayEditRequest.value,
                    onOpenTodayEditConsumed = { openTodayEditRequest.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenTodayEditIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // Covers changes made while the process was not running; coalesced with data triggers.
        widgetRefreshObserver.requestRefresh()
    }

    private fun consumeOpenTodayEditIntent(intent: Intent?) {
        if (intent?.action == ACTION_OPEN_TODAY_EDIT) {
            openTodayEditRequest.value = true
            // Clear the action so a configuration change / recreation doesn't reopen the dialog.
            intent.action = null
        }
    }

    companion object {
        const val ACTION_OPEN_TODAY_EDIT = "com.attbot.action.OPEN_TODAY_EDIT"
    }
}
