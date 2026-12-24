package com.secondmemory.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.secondmemory.data.drive.GoogleDriveSyncClient
import com.secondmemory.data.repository.DataStoreOperationLogRepository
import com.secondmemory.data.repository.DataStoreSettingsRepository
import com.secondmemory.data.repository.DataStoreSyncRepository
import com.secondmemory.data.repository.JsonThoughtRepository
import com.secondmemory.util.NotificationHelper
import com.secondmemory.util.ensureAppDataDirectories
import com.secondmemory.util.shiftDayKey
import com.secondmemory.util.todayDayKey
import java.time.LocalDateTime

/**
 * Periodic worker that posts the daily evening reminder notification unless notifications are
 * disabled or the user has already recorded a thought within the recency window.
 */
class DailyReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    private val operationLogRepository = DataStoreOperationLogRepository(appContext)
    private val settingsRepository = DataStoreSettingsRepository(
        context = appContext,
        syncRepository = DataStoreSyncRepository(
            context = appContext,
            driveSyncClient = GoogleDriveSyncClient(appContext),
        ),
    )
    private val thoughtRepository = JsonThoughtRepository(appContext)
    private val notificationHelper = NotificationHelper(appContext)

    override suspend fun doWork(): Result {
        ensureAppDataDirectories(applicationContext)

        val settings = settingsRepository.currentSettings()
        if (!settings.notificationsEnabled || !settings.dailyReminderEnabled) {
            operationLogRepository.appendLog(
                category = "WORK",
                action = "Daily reminder skipped",
                status = "SKIPPED",
                details = "Notifications or daily reminder disabled",
                source = "DailyReminderWorker",
            )
            return Result.success()
        }

        val latestThoughtTimestampMillis = findLatestRecentThoughtTimestampMillis()
        if (BackgroundWorkScheduler.hasRecordedRecently(
                latestThoughtTimestampMillis = latestThoughtTimestampMillis,
                nowMillis = System.currentTimeMillis(),
            )
        ) {
            operationLogRepository.appendLog(
                category = "WORK",
                action = "Daily reminder skipped",
                status = "SKIPPED",
                details = "Thought recorded within the last 3 hours",
                source = "DailyReminderWorker",
            )
            return Result.success()
        }

        val posted = notificationHelper.showDailyReminderNotification()
        if (posted) {
            operationLogRepository.appendLog(
                category = "WORK",
                action = "Daily reminder shown",
                status = "SUCCESS",
                details = "Evening check-in notification posted",
                source = "DailyReminderWorker",
            )
        } else {
            operationLogRepository.appendLog(
                category = "WORK",
                action = "Daily reminder skipped",
                status = "SKIPPED",
                details = "Notification permission missing or disabled by system",
                source = "DailyReminderWorker",
            )
        }

        return Result.success()
    }

    /**
     * Finds the newest thought timestamp across today's raw file and, during early-morning
     * hours before the 3-hour recency window clears midnight, yesterday's raw file.
     */
    private suspend fun findLatestRecentThoughtTimestampMillis(): Long? {
        val todayKey = todayDayKey()
        val thoughts = mutableListOf<com.secondmemory.domain.model.Thought>()
        thoughts.addAll(thoughtRepository.listForDay(todayKey))
        // Custom reminder times between 00:00 and 02:59 can fall within 3 hours of late-night thoughts.
        if (LocalDateTime.now().hour < BackgroundWorkScheduler.DailyReminderWork.RECENCY_WINDOW_HOURS) {
            thoughts.addAll(thoughtRepository.listForDay(shiftDayKey(todayKey, -1)))
        }
        return thoughts.maxOfOrNull { it.timestampMillis }
    }
}
