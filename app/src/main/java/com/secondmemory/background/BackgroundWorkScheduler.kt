package com.secondmemory.background

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.secondmemory.data.repository.DataStoreOperationLogRepository
import com.secondmemory.domain.model.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Registers recurring background jobs used for sync, summaries, and daily reminder notifications.
 */
object BackgroundWorkScheduler {
    /**
     * Enqueues or cancels recurring background jobs based on current settings.
     */
    fun scheduleRecurringWork(context: Context) {
        val operationLogRepository = DataStoreOperationLogRepository(context)
        val workManager = WorkManager.getInstance(context)
        CoroutineScope(Dispatchers.IO).launch {
            // Read current settings
            val settingsRepository = com.secondmemory.data.repository.DataStoreSettingsRepository(
                context = context,
                syncRepository = com.secondmemory.data.repository.DataStoreSyncRepository(
                    context = context,
                    driveSyncClient = com.secondmemory.data.drive.GoogleDriveSyncClient(context),
                ),
            )
            val settings = settingsRepository.currentSettings()

            // Drive sync job
            if (settings.driveSyncEnabled) {
                workManager.enqueueUniquePeriodicWork(
                    DriveSyncWork.UNIQUE_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    createDriveSyncRequest(),
                )
            } else {
                workManager.cancelUniqueWork(DriveSyncWork.UNIQUE_NAME)
            }

            // Daily summary job
            if (settings.cloudSummaryEnabled) {
                workManager.enqueueUniquePeriodicWork(
                    DailySummaryWork.UNIQUE_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    createDailySummaryRequest(),
                )

                // Weekly summary job (Sunday 18:00)
                workManager.enqueueUniquePeriodicWork(
                    WeeklySummaryWorkJob.UNIQUE_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    createWeeklySummaryRequest(),
                )
            } else {
                workManager.cancelUniqueWork(DailySummaryWork.UNIQUE_NAME)
                workManager.cancelUniqueWork(WeeklySummaryWorkJob.UNIQUE_NAME)
            }

            // Daily evening reminder notification job (offline-capable).
            // CANCEL_AND_REENQUEUE resets lastEnqueueTime/periodCount so updated reminder times take effect immediately.
            val reminderScheduled = settings.notificationsEnabled && settings.dailyReminderEnabled
            if (reminderScheduled) {
                workManager.enqueueUniquePeriodicWork(
                    DailyReminderWork.UNIQUE_NAME,
                    ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                    createDailyReminderRequest(
                        hour = settings.dailyReminderHour,
                        minute = settings.dailyReminderMinute,
                    ),
                )
            } else {
                workManager.cancelUniqueWork(DailyReminderWork.UNIQUE_NAME)
            }

            val formattedReminderTime = String.format(
                Locale.US,
                "%02d:%02d",
                settings.dailyReminderHour,
                settings.dailyReminderMinute,
            )
            operationLogRepository.appendLog(
                category = "WORK",
                action = "Recurring work scheduled",
                status = "SUCCESS",
                details = "drive=${settings.driveSyncEnabled}, dailySummary=${settings.cloudSummaryEnabled}, notifications=${settings.notificationsEnabled}, dailyReminder=$reminderScheduled ($formattedReminderTime)",
                source = "BackgroundWorkScheduler",
            )
        }
    }

    /**
     * Creates the periodic request used for Drive mirror sync.
     */
    private fun createDriveSyncRequest() = PeriodicWorkRequestBuilder<DriveSyncWorker>(
        DriveSyncWork.REPEAT_HOURS,
        TimeUnit.HOURS,
    )
        .setConstraints(networkConstraint())
        .setBackoffCriteria(
            BackoffPolicy.EXPONENTIAL,
            COMMON_BACKOFF_SECONDS,
            TimeUnit.SECONDS,
        )
        .build()

    /**
     * Creates the nightly request that generates previous-day summaries.
     */
    private fun createDailySummaryRequest() = PeriodicWorkRequestBuilder<DailySummaryWorker>(
        DailySummaryWork.REPEAT_HOURS,
        TimeUnit.HOURS,
    )
        .setInitialDelay(nextDailyDelayMillis(), TimeUnit.MILLISECONDS)
        .setConstraints(networkConstraint())
        .setBackoffCriteria(
            BackoffPolicy.EXPONENTIAL,
            COMMON_BACKOFF_SECONDS,
            TimeUnit.SECONDS,
        )
        .build()

    /**
     * Creates the weekly request that generates summaries every Sunday evening.
     */
    private fun createWeeklySummaryRequest() = PeriodicWorkRequestBuilder<WeeklySummaryWorker>(
        WeeklySummaryWorkJob.REPEAT_DAYS,
        TimeUnit.DAYS,
    )
        .setInitialDelay(nextWeeklyDelayMillis(), TimeUnit.MILLISECONDS)
        .setConstraints(networkConstraint())
        .setBackoffCriteria(
            BackoffPolicy.EXPONENTIAL,
            COMMON_BACKOFF_SECONDS,
            TimeUnit.SECONDS,
        )
        .build()

    /**
     * Creates the periodic offline-capable request for the daily reminder notification.
     * No flex interval is set because WorkManager adds (repeatInterval - flexInterval) to the
     * first run's initialDelay; no network constraint is attached so reminders work offline.
     */
    private fun createDailyReminderRequest(hour: Int, minute: Int) =
        PeriodicWorkRequestBuilder<DailyReminderWorker>(
            DailyReminderWork.REPEAT_HOURS,
            TimeUnit.HOURS,
        )
            .setInitialDelay(
                nextDailyReminderDelayMillis(hour = hour, minute = minute),
                TimeUnit.MILLISECONDS,
            )
            .build()

    /**
     * Shared network requirements for network-dependent recurring background jobs.
     */
    private fun networkConstraint(): Constraints {
        return Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    }

    /**
     * Computes delay until the next local nightly trigger time.
     */
    private fun nextDailyDelayMillis(now: LocalDateTime = LocalDateTime.now()): Long {
        val nextTrigger = now.withHour(1).withMinute(15).withSecond(0).withNano(0)
        val target = if (nextTrigger.isAfter(now)) nextTrigger else nextTrigger.plusDays(1)
        return Duration.between(now, target).toMillis().coerceAtLeast(0L)
    }

    /**
     * Computes delay until the next Sunday at 18:00.
     */
    private fun nextWeeklyDelayMillis(now: LocalDateTime = LocalDateTime.now()): Long {
        var nextTrigger = now.withHour(18).withMinute(0).withSecond(0).withNano(0)
        // Find next Sunday
        while (nextTrigger.dayOfWeek != java.time.DayOfWeek.SUNDAY) {
            nextTrigger = nextTrigger.plusDays(1)
        }

        val target = if (nextTrigger.isAfter(now)) nextTrigger else nextTrigger.plusWeeks(1)
        return Duration.between(now, target).toMillis().coerceAtLeast(0L)
    }

    /**
     * Computes the millisecond delay from [now] until the next occurrence of local [hour]:[minute].
     * When [now] is at or past today's target time, schedules for the following calendar day.
     */
    internal fun nextDailyReminderDelayMillis(
        now: LocalDateTime = LocalDateTime.now(),
        hour: Int = AppSettings.DEFAULT_DAILY_REMINDER_HOUR,
        minute: Int = AppSettings.DEFAULT_DAILY_REMINDER_MINUTE,
    ): Long {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val nextTrigger = now.withHour(safeHour).withMinute(safeMinute).withSecond(0).withNano(0)
        val target = if (nextTrigger.isAfter(now)) nextTrigger else nextTrigger.plusDays(1)
        return Duration.between(now, target).toMillis().coerceAtLeast(0L)
    }

    /**
     * Returns true if [latestThoughtTimestampMillis] falls strictly within [windowMillis]
     * prior to [nowMillis].
     *
     * Future timestamps (negative elapsed time caused by clock skew or bad data) return false
     * so reminders cannot be suppressed indefinitely.
     */
    internal fun hasRecordedRecently(
        latestThoughtTimestampMillis: Long?,
        nowMillis: Long,
        windowMillis: Long = TimeUnit.HOURS.toMillis(DailyReminderWork.RECENCY_WINDOW_HOURS),
    ): Boolean {
        if (latestThoughtTimestampMillis == null || windowMillis <= 0L) {
            return false
        }
        val elapsedMillis = nowMillis - latestThoughtTimestampMillis
        return elapsedMillis in 0L until windowMillis
    }

    /**
     * Constants that belong specifically to periodic Drive sync scheduling.
     */
    private object DriveSyncWork {
        const val UNIQUE_NAME = "periodic_drive_sync"
        const val REPEAT_HOURS = 6L
    }

    /**
     * Constants that belong specifically to nightly summary scheduling.
     */
    private object DailySummaryWork {
        const val UNIQUE_NAME = "nightly_daily_summary"
        const val REPEAT_HOURS = 24L
    }

    /**
     * Constants that belong specifically to weekly summary scheduling.
     */
    private object WeeklySummaryWorkJob {
        const val UNIQUE_NAME = "weekly_summary_job"
        const val REPEAT_DAYS = 7L
    }

    /**
     * Constants that belong specifically to daily reminder notification scheduling.
     */
    internal object DailyReminderWork {
        const val UNIQUE_NAME = "daily_evening_reminder"
        const val REPEAT_HOURS = 24L
        const val RECENCY_WINDOW_HOURS = 3L
    }

    private const val COMMON_BACKOFF_SECONDS = 30L
}
