package com.secondmemory.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.secondmemory.MainActivity
import com.secondmemory.R
import com.secondmemory.RecordThoughtActivity
import com.secondmemory.domain.model.AppSettings

/**
 * Helper class to manage notification channels and sending notifications.
 */
class NotificationHelper(private val context: Context) {

    // TODO Switch to a non hacky approach later
    private val settingsRepository: com.secondmemory.domain.repository.SettingsRepository by lazy {
        // This is a bit of a hack to get the repository without dependency injection in this utility
        com.secondmemory.data.repository.DataStoreSettingsRepository(
            context,
            com.secondmemory.data.repository.DataStoreSyncRepository(
                context,
                com.secondmemory.data.drive.GoogleDriveSyncClient(context)
            )
        )
    }

    companion object {
        const val CHANNEL_SYNC_ALERTS = "sync_alerts"
        const val CHANNEL_REMINDERS = "reminders"
        const val CHANNEL_SUMMARY = "summary"

        const val NOTIFICATION_ID_DAILY_REMINDER = 1002
        const val EXTRA_DISMISS_NOTIFICATION_ID = "extra_dismiss_notification_id"
        const val EXTRA_OPEN_HOME = "extra_open_home"

        private const val NOTIFICATION_ID_SYNC_CONFLICT = 1001
        private const val REQUEST_CODE_SYNC_CONFLICT = 1001
        private const val REQUEST_CODE_DAILY_REMINDER_CONTENT = 2001
        private const val REQUEST_CODE_DAILY_REMINDER_RECORD = 2002
        private const val REQUEST_CODE_DAILY_REMINDER_REFLECT = 2003

        /**
         * Returns true when both the master notifications switch and sync conflict alerts
         * are enabled in [settings].
         */
        internal fun shouldShowSyncConflictNotification(settings: AppSettings): Boolean {
            return settings.notificationsEnabled && settings.syncConflictNotificationsEnabled
        }

        /**
         * Returns true when both the master notifications switch and daily reminders
         * are enabled in [settings].
         */
        internal fun shouldShowDailyReminderNotification(settings: AppSettings): Boolean {
            return settings.notificationsEnabled && settings.dailyReminderEnabled
        }
    }

    /**
     * Creates the notification channels required by the app.
     * Should be called on app startup or before showing any notification.
     */
    fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_SYNC_ALERTS,
                    "Sync Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts about Google Drive sync issues or conflicts"
                },
                NotificationChannel(
                    CHANNEL_REMINDERS,
                    "Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Daily reminders to record your thoughts"
                },
                NotificationChannel(
                    CHANNEL_SUMMARY,
                    "Daily Summaries",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Notifications when your daily summary is ready"
                }
            )

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannels(channels)
        }
    }

    /**
     * Shows a notification when a Google Drive sync conflict is detected, if both the
     * master notifications switch and sync conflict alerts are enabled.
     */
    suspend fun showSyncConflictNotification() {
        val settings = settingsRepository.currentSettings()
        if (!shouldShowSyncConflictNotification(settings) || !hasNotificationPermission()) {
            return
        }
        createNotificationChannels()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_SYNC_CONFLICT,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_SYNC_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground) // Using foreground as a placeholder
            .setContentTitle("Sync Conflict Detected")
            .setContentText("Conflict in Google Drive. Please check the 'conflicts' folder in your Drive.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_SYNC_CONFLICT, builder.build())
        } catch (_: SecurityException) {
            // Handle missing notification permission on Android 13+
        }
    }

    /**
     * Posts the daily evening reminder notification with Record and Reflect actions.
     *
     * Returns true when the notification was posted, or false when disabled in app settings
     * or blocked by missing system notification permission.
     */
    suspend fun showDailyReminderNotification(): Boolean {
        val settings = settingsRepository.currentSettings()
        if (!shouldShowDailyReminderNotification(settings)) {
            return false
        }
        if (!hasNotificationPermission()) {
            return false
        }

        // Defensively register channels in case this runs in a freshly started background process.
        createNotificationChannels()

        val contentIntent = Intent(context, RecordThoughtActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DISMISS_NOTIFICATION_ID, NOTIFICATION_ID_DAILY_REMINDER)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_DAILY_REMINDER_CONTENT,
            contentIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Action buttons launch target activities directly and pass EXTRA_DISMISS_NOTIFICATION_ID
        // to comply with Android 12+ notification trampoline restrictions.
        val recordIntent = Intent(context, RecordThoughtActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DISMISS_NOTIFICATION_ID, NOTIFICATION_ID_DAILY_REMINDER)
        }
        val recordPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_DAILY_REMINDER_RECORD,
            recordIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val reflectIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_DISMISS_NOTIFICATION_ID, NOTIFICATION_ID_DAILY_REMINDER)
            putExtra(EXTRA_OPEN_HOME, true)
        }
        val reflectPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_DAILY_REMINDER_REFLECT,
            reflectIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = context.getString(R.string.daily_reminder_notification_title)
        val body = context.getString(R.string.daily_reminder_notification_body)

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_psychology)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .addAction(
                R.drawable.ic_quick_record,
                context.getString(R.string.daily_reminder_action_record),
                recordPendingIntent,
            )
            .addAction(
                R.drawable.ic_home,
                context.getString(R.string.daily_reminder_action_reflect),
                reflectPendingIntent,
            )
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_DAILY_REMINDER, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Dismisses a notification whose ID was attached to an activity launch intent via
     * [EXTRA_DISMISS_NOTIFICATION_ID].
     */
    fun dismissNotificationFromIntent(intent: Intent?) {
        val notificationId = intent?.getIntExtra(EXTRA_DISMISS_NOTIFICATION_ID, -1) ?: -1
        if (notificationId >= 0) {
            NotificationManagerCompat.from(context).cancel(notificationId)
            intent?.removeExtra(EXTRA_DISMISS_NOTIFICATION_ID)
        }
    }

    /**
     * Checks whether the app currently has OS permission and user opt-in to post notifications.
     */
    private fun hasNotificationPermission(): Boolean {
        val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!notificationsEnabled) {
            return false
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
