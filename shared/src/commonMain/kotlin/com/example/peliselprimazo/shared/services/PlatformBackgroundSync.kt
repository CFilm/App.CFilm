package com.cfilm.app.shared.services

expect class PlatformBackgroundSync {
    fun scheduleVipStatusCheck()
    fun scheduleDailyNotification()
}
