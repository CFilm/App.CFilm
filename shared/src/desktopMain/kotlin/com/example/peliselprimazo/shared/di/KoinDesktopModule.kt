package com.cfilm.app.shared.di

import com.cfilm.app.shared.db.DatabaseDriverFactory
import com.cfilm.app.shared.services.PlatformAdManager
import com.cfilm.app.shared.services.PlatformBackgroundSync
import com.cfilm.app.shared.services.PlatformPushNotification
import org.koin.dsl.module

val desktopModule = module {
    single { DatabaseDriverFactory() }
    single { PlatformAdManager() }
    single { PlatformPushNotification() }
    single { PlatformBackgroundSync() }
}
