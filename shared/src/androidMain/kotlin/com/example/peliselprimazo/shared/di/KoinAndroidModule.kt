package com.cfilm.app.shared.di

import com.cfilm.app.shared.db.DatabaseDriverFactory
import com.cfilm.app.shared.services.PlatformAdManager
import com.cfilm.app.shared.services.PlatformBackgroundSync
import com.cfilm.app.shared.services.PlatformPushNotification
import org.koin.dsl.module

val androidModule = module {
    single { DatabaseDriverFactory(context = get()) }
    single { PlatformAdManager(context = get()) }
    single { PlatformPushNotification(context = get()) }
    single { PlatformBackgroundSync(context = get()) }
}
