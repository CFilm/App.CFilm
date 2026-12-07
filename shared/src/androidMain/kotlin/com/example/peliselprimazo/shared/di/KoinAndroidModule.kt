package com.example.peliselprimazo.shared.di

import com.example.peliselprimazo.shared.db.DatabaseDriverFactory
import com.example.peliselprimazo.shared.services.PlatformAdManager
import com.example.peliselprimazo.shared.services.PlatformBackgroundSync
import com.example.peliselprimazo.shared.services.PlatformPushNotification
import org.koin.dsl.module

val androidModule = module {
    single { DatabaseDriverFactory(context = get()) }
    single { PlatformAdManager(context = get()) }
    single { PlatformPushNotification(context = get()) }
    single { PlatformBackgroundSync(context = get()) }
}
