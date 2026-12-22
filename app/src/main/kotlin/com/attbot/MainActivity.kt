package com.attbot

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.ui.AttBotApp
import com.attbot.widget.WidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Single-Activity entry point.
 *
 * - Installs the branded splash screen (paper background, original ring-gauge sticker) and
 *   hands off to `Theme.AttBot` via `postSplashScreenTheme`.
 * - Draws edge-to-edge; the Compose tree handles system-bar insets itself.
 * - No blocking work happens here; onResume refreshes any placed home-screen widget from the
 *   current Room data (best effort, off the main thread).
 * - A widget pencil tap starts this activity with [ACTION_OPEN_TODAY_EDIT], which asks the
 *   Compose tree to open today's edit dialog as soon as Home is visible.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var widgetUpdater: WidgetUpdater

    private val openTodayEditRequest = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeOpenTodayEditIntent(intent)
        setContent {
            AttBotTheme {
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
        lifecycleScope.launch {
            runCatching { widgetUpdater.updateAll() }
        }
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
