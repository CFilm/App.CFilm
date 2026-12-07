package com.example.peliselprimazo.shared.services

import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging

actual class PlatformPushNotification(private val context: Context) {
    actual fun initialize() {
        // Inicialización de FCM en Android
    }

    actual fun subscribeToTopic(topic: String) {
        try {
            FirebaseMessaging.getInstance().subscribeToTopic(topic)
        } catch (e: Exception) {
            // Ignorar si Firebase no está presente
        }
    }
}
