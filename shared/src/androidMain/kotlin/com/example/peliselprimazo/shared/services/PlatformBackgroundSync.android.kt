package com.example.peliselprimazo.shared.services

import android.content.Context

actual class PlatformBackgroundSync(private val context: Context) {
    actual fun scheduleVipStatusCheck() {
        // En Android, programa el WorkManager VipStatusCheckWorker
    }

    actual fun scheduleDailyNotification() {
        // En Android, programa el WorkManager DailyNotificationWorker
    }
}
