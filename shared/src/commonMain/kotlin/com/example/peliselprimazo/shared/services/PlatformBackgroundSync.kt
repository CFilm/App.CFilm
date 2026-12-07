package com.example.peliselprimazo.shared.services

expect class PlatformBackgroundSync {
    fun scheduleVipStatusCheck()
    fun scheduleDailyNotification()
}
