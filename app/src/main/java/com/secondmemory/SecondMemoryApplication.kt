package com.secondmemory

import android.app.Application
import com.google.mlkit.common.sdkinternal.MlKitContext

/**
 * Custom application class for SecondMemory.
 * Responsible for global initialization tasks, including explicit ML Kit context initialization.
 */
class SecondMemoryApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize ML Kit context if needed at startup.
        // This ensures ML Kit is ready for activities, widgets, and background tasks.
        MlKitContext.initializeIfNeeded(this)
    }
}
