package com.example.peliselprimazo.shared.di

import com.example.peliselprimazo.shared.db.DatabaseDriverFactory
import com.example.peliselprimazo.shared.services.PlatformAdManager
import com.example.peliselprimazo.shared.services.PlatformBackgroundSync
import com.example.peliselprimazo.shared.services.PlatformPushNotification
import org.koin.dsl.module

val desktopModule = module {
    single { DatabaseDriverFactory() }
    single { PlatformAdManager() }
    single { PlatformPushNotification() }
    single { PlatformBackgroundSync() }
}
