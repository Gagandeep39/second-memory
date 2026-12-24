package com.secondmemory

import android.app.Application
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.secondmemory.util.NotificationHelper

/**
 * Custom application class for SecondMemory.
 * Responsible for global initialization tasks, including explicit ML Kit context
 * initialization and notification channel registration.
 */
class SecondMemoryApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize ML Kit context if needed at startup.
        // This ensures ML Kit is ready for activities, widgets, and background tasks.
        MlKitContext.initializeIfNeeded(this)
        // Ensure notification channels exist even after a cold background worker start.
        NotificationHelper(this).createNotificationChannels()
    }
}
