package com.secondmemory.domain.model

/**
 * User-configurable app settings persisted in DataStore.
 */
data class AppSettings(
    val driveSyncEnabled: Boolean,
    val connectedGoogleAccountEmail: String?,
    val cloudSummaryEnabled: Boolean,
    val geminiApiKey: String, // Keep for backward compatibility or migration
    val aiProvider: AIProvider,
    val aiBaseUrl: String,
    val aiApiKey: String,
    val aiModel: String,
    val customPrompt: String,
    val notificationsEnabled: Boolean,
    val syncConflictNotificationsEnabled: Boolean = DEFAULT_SYNC_CONFLICT_NOTIFICATIONS_ENABLED,
    val dailyReminderEnabled: Boolean = DEFAULT_DAILY_REMINDER_ENABLED,
    val dailyReminderHour: Int = DEFAULT_DAILY_REMINDER_HOUR,
    val dailyReminderMinute: Int = DEFAULT_DAILY_REMINDER_MINUTE,
    val syncState: SyncState,
    val lastSyncAtMillis: Long?,
    val lastSyncMessage: String?,
    val driveFolderId: String?,
) {
    /**
     * Default preference values used when no persisted value exists yet.
     */
    companion object {
        const val DEFAULT_SYNC_CONFLICT_NOTIFICATIONS_ENABLED = true
        const val DEFAULT_DAILY_REMINDER_ENABLED = true
        const val DEFAULT_DAILY_REMINDER_HOUR = 21
        const val DEFAULT_DAILY_REMINDER_MINUTE = 0
    }
}
