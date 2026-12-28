package one.srz.finwatch.mobile

import android.app.Application

class FinwatchApplication : Application() {
    override fun onCreate() {
        // Keeps the SDK's per-request INFO logging (server address, browsing
        // activity) out of logcat in release builds. Has to happen before the
        // first logger exists, same as in the watch app.
        if (!BuildConfig.DEBUG) {
            System.setProperty("org.slf4j.simpleLogger.defaultLogLevel", "warn")
        }
        super.onCreate()
    }
}
