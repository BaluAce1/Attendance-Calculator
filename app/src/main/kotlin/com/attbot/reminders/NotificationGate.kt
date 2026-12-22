package com.attbot.reminders

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single check for "may AttBot post a notification right now?".
 *
 * On Android 13+ this requires the runtime [Manifest.permission.POST_NOTIFICATIONS] grant; on
 * every version the user can still disable notifications for the app in system settings, which
 * `areNotificationsEnabled()` reports. Abstracted so screens, workers and tests share one rule.
 */
interface NotificationGate {
    fun canPostNotifications(): Boolean
}

@Singleton
class AndroidNotificationGate @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificationGate {
    override fun canPostNotifications(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return true
    }
}
