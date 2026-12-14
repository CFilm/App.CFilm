package com.cfilm.app.ui.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import coil.ImageLoader
import coil.request.ImageRequest
import com.cfilm.app.MainActivity
import com.cfilm.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class DailyNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.getStringExtra("NOTIFICATION_TYPE") ?: "SHARE"
        Log.d("DailyNotification", "Ejecutando notificación tipo: $type")

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel(context, notificationManager)

        if (type == "SHARE") {
            showShareNotification(context, notificationManager)
        } else {
            showRecommendationNotification(context, notificationManager, intent)
        }

        // Re-programar la siguiente notificación con hora aleatoria para mantener el ciclo
        DailyNotificationScheduler.scheduleDailyNotifications(context)
    }

    private fun createNotificationChannel(context: Context, manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "daily_recommendations",
                "Notificaciones CFilm",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificaciones de recomendación personalizada y compartir la app"
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun showShareNotification(context: Context, manager: NotificationManager) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "¡Disfruta de tus películas y series favoritas gratis en CFilm! Descárgala aquí: https://cfilm.github.io/App.CFilm/")
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 101, Intent.createChooser(shareIntent, "Comparte CFilm"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val appLogo = android.graphics.BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)

        val notification = NotificationCompat.Builder(context, "daily_recommendations")
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF1D91C1.toInt())
            .setLargeIcon(appLogo)
            .setContentTitle("🍿 ¡Comparte CFilm con tus amigos!")
            .setContentText("Disfruta del mejor contenido con tus conocidos. ¡Toca aquí para compartir la app!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(2001, notification)
    }

    private fun showRecommendationNotification(context: Context, manager: NotificationManager, intent: Intent) {
        val movieId = intent.getIntExtra("MOVIE_ID", 1)
        val movieTitle = intent.getStringExtra("MOVIE_TITLE") ?: "Contenido Especial CFilm"
        val posterUrl = intent.getStringExtra("POSTER_URL") ?: ""

        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("MOVIE_ID", movieId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 102, mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Variaciones personalizadas para que cada notificación se sienta única y adaptada al usuario
        val personalizedTitles = listOf(
            "🍿 Hola de nuevo, ¿listo para una función? Te recomendamos:",
            "✨ Pensando en tus gustos, hoy te sugerimos ver:",
            "🔥 Esta joya está imperdible hoy en CFilm:",
            "🎬 ¿Continuamos la maratón? Échale un vistazo a:",
            "⭐ Nuestra recomendación especial para ti:"
        )
        val randomTitle = personalizedTitles.random()

        CoroutineScope(Dispatchers.IO).launch {
            var bitmap: Bitmap? = null
            if (posterUrl.isNotBlank()) {
                try {
                    val loader = ImageLoader(context)
                    val req = ImageRequest.Builder(context)
                        .data(posterUrl)
                        .allowHardware(false)
                        .build()
                    val result = loader.execute(req)
                    val raw = (result.drawable as? BitmapDrawable)?.bitmap
                    if (raw != null) {
                        bitmap = createAdaptiveNotificationBitmap(raw, 720, 405)
                    }
                } catch (e: Exception) {
                    Log.e("DailyNotification", "Error cargando portada: ${e.message}")
                }
            }

            val appLogo = android.graphics.BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)

            val builder = NotificationCompat.Builder(context, "daily_recommendations")
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF1D91C1.toInt())
                .setLargeIcon(bitmap ?: appLogo)
                .setContentTitle(randomTitle)
                .setContentText("$movieTitle - ¡Toca para ver ahora en CFilm!")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            if (bitmap != null) {
                builder.setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(bitmap)
                        .bigLargeIcon(null as Bitmap?)
                        .setBigContentTitle(randomTitle)
                        .setSummaryText("$movieTitle - ¡Toca para ver ahora en CFilm!")
                )
            }

            manager.notify(2002, builder.build())
        }
    }

    private fun createAdaptiveNotificationBitmap(source: Bitmap, targetWidth: Int = 720, targetHeight: Int = 405): Bitmap {
        val sourceWidth = source.width
        val sourceHeight = source.height
        val targetAspect = targetWidth.toFloat() / targetHeight.toFloat()
        val sourceAspect = sourceWidth.toFloat() / sourceHeight.toFloat()

        val cropWidth: Int
        val cropHeight: Int
        if (sourceAspect > targetAspect) {
            cropHeight = sourceHeight
            cropWidth = (sourceHeight * targetAspect).toInt()
        } else {
            cropWidth = sourceWidth
            cropHeight = (sourceWidth / targetAspect).toInt()
        }

        val cropX = (sourceWidth - cropWidth) / 2
        val cropY = (sourceHeight - cropHeight) / 2

        val cropped = Bitmap.createBitmap(source, cropX, cropY, cropWidth, cropHeight)
        return Bitmap.createScaledBitmap(cropped, targetWidth, targetHeight, true)
    }
}
