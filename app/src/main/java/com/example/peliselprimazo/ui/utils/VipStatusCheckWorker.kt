package com.cfilm.app.ui.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cfilm.app.MainActivity
import com.cfilm.app.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class VipStatusCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val tag = "VipStatusCheckWorker"

    override suspend fun doWork(): Result {
        return try {
            val context = applicationContext
            val auth = FirebaseAuth.getInstance()
            val prefs1 = context.getSharedPreferences("cfilm_local_user_storage", Context.MODE_PRIVATE)
            val prefs2 = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

            val cachedEmail = prefs1.getString("cached_vip_email", "")?.trim() ?: ""
            val userEmail = (auth.currentUser?.email?.trim() ?: "").ifBlank { cachedEmail }.lowercase()

            if (userEmail.isBlank()) {
                return Result.success()
            }

            val isAdmin = userEmail == "alejandropalma058@gmail.com" || userEmail == "soporte.cfilm@gmail.com"
            if (isAdmin) {
                prefs1.edit().putString("cached_vip_email", userEmail).putBoolean("is_user_vip", true).putLong("vip_expires_at", System.currentTimeMillis() + 315360000000L).apply()
                prefs2.edit().putString("cached_vip_email", userEmail).putBoolean("is_user_vip", true).putLong("vip_expires_at", System.currentTimeMillis() + 315360000000L).apply()
                return Result.success()
            }

            val db = FirebaseFirestore.getInstance()
            var snapshotDoc = try {
                db.collection("vip_users").document(userEmail).get().await()
            } catch (_: Exception) { null }

            if (snapshotDoc == null || !snapshotDoc.exists()) {
                val querySnap = try {
                    db.collection("vip_users").whereEqualTo("email", userEmail).get().await()
                } catch (_: Exception) { null }
                if (querySnap != null && !querySnap.isEmpty) {
                    snapshotDoc = querySnap.documents.firstOrNull()
                }
            }

            val wasVip = prefs1.getBoolean("is_user_vip", false)
            val now = System.currentTimeMillis()
            val twoDaysMs = 2 * 24 * 60 * 60 * 1000L

            if (snapshotDoc != null && snapshotDoc.exists()) {
                val rawExpires = snapshotDoc.get("expiresAt")
                    ?: snapshotDoc.get("expires")
                    ?: snapshotDoc.get("expirationDate")
                    ?: snapshotDoc.get("fechaExpiracion")

                val expiresAt = when (rawExpires) {
                    is com.google.firebase.Timestamp -> rawExpires.toDate().time
                    is Number -> rawExpires.toLong()
                    is String -> {
                        try { rawExpires.toLong() } catch (_: Exception) { 0L }
                    }
                    else -> 0L
                }

                val active = if (expiresAt > 0L) expiresAt > now else true

                prefs1.edit()
                    .putString("cached_vip_email", userEmail)
                    .putBoolean("is_user_vip", active)
                    .putLong("vip_expires_at", if (active && expiresAt > 0L) expiresAt else if (active) now + 315360000000L else 0L)
                    .apply()

                prefs2.edit()
                    .putString("cached_vip_email", userEmail)
                    .putBoolean("is_user_vip", active)
                    .putLong("vip_expires_at", if (active && expiresAt > 0L) expiresAt else if (active) now + 315360000000L else 0L)
                    .apply()

                if (!wasVip && active) {
                    showVipNotification(
                        context = context,
                        title = "🎉 ¡Tu Suscripción VIP ha sido activada!",
                        message = "Disfruta de todo el contenido sin anuncios, descargas directas y solicita cualquier película, serie o anime que quieras en el chat.",
                        notificationId = 777
                    )
                } else if (active && expiresAt > 0L && (expiresAt - now) in 1..twoDaysMs) {
                    val lastWarn = prefs1.getLong("vip_warned_at", 0L)
                    if (now - lastWarn > 24 * 60 * 60 * 1000L) {
                        prefs1.edit().putLong("vip_warned_at", now).apply()
                        showVipNotification(
                            context = context,
                            title = "⚠️ Tu suscripción VIP está a punto de vencer",
                            message = "Renueva hoy mismo tu plan en el chat de soporte para seguir disfrutando sin anuncios y con descargas directas.",
                            notificationId = 778
                        )
                    }
                } else if (wasVip && !active) {
                    showVipNotification(
                        context = context,
                        title = "⌛ Tu suscripción VIP ha caducado",
                        message = "Tu cuenta ha vuelto al plan gratuito. Contacta a soporte en el chat para renovar tu acceso VIP.",
                        notificationId = 779
                    )
                }
            } else {
                if (wasVip) {
                    prefs1.edit().putBoolean("is_user_vip", false).putLong("vip_expires_at", 0L).apply()
                    prefs2.edit().putBoolean("is_user_vip", false).putLong("vip_expires_at", 0L).apply()

                    showVipNotification(
                        context = context,
                        title = "⌛ Tu suscripción VIP ha finalizado",
                        message = "Tu cuenta ha vuelto al plan gratuito. Contacta a soporte en el chat para renovar tu acceso VIP.",
                        notificationId = 779
                    )
                }
            }

            Result.success()
        } catch (e: Exception) {
            Log.e(tag, "Error en VipStatusCheckWorker: ${e.message}")
            Result.retry()
        }
    }

    private fun showVipNotification(context: Context, title: String, message: String, notificationId: Int) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "vip_activation_channel"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    channelId,
                    "Suscripción CFilm VIP",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notificaciones del ciclo de vida VIP"
                    enableVibration(true)
                }
                notificationManager.createNotificationChannel(channel)
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val appLogo = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF1D91C1.toInt())
                .setLargeIcon(appLogo)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setDefaults(NotificationCompat.DEFAULT_ALL)

            notificationManager.notify(notificationId, builder.build())
        } catch (e: Exception) {
            Log.e(tag, "Error showing VIP notification in worker: ${e.message}")
        }
    }
}

object VipWorkScheduler {
    fun scheduleVipCheck(context: Context) {
        val workRequest = PeriodicWorkRequestBuilder<VipStatusCheckWorker>(15, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "CFilmVipStatusCheckWorker",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }
}
