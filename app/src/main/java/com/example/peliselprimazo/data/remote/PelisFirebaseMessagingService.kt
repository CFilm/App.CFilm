package com.cfilm.app.data.remote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.core.app.NotificationCompat
import coil.ImageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.cfilm.app.MainActivity
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class PelisFirebaseMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val title = remoteMessage.notification?.title
            ?: remoteMessage.data["title"]
            ?: "🔔 ¡Nuevo episodio / estreno disponible!"

        val body = remoteMessage.notification?.body
            ?: remoteMessage.data["body"]
            ?: "¡Se ha añadido un nuevo episodio de tu serie o película favorita en CFilm!"

        val movieIdStr = remoteMessage.data["MOVIE_ID"] ?: remoteMessage.data["movieId"]
        val movieId = movieIdStr?.toIntOrNull()
        val imageUrl = remoteMessage.data["imageUrl"]
            ?: remoteMessage.data["backdropUrl"]
            ?: remoteMessage.data["posterUrl"]
            ?: remoteMessage.notification?.imageUrl?.toString()

        if (imageUrl.isNullOrBlank()) {
            sendNotification(title, body, movieId, null)
        } else {
            CoroutineScope(Dispatchers.IO).launch {
                var bitmap: Bitmap? = null
                try {
                    val result = ImageLoader(this@PelisFirebaseMessagingService).execute(
                        ImageRequest.Builder(this@PelisFirebaseMessagingService)
                            .data(imageUrl)
                            .allowHardware(false)
                            .build()
                    )
                    val raw = (result.drawable as? BitmapDrawable)?.bitmap
                    if (raw != null) {
                        bitmap = createAdaptiveNotificationBitmap(raw, 720, 405)
                    }
                } catch (e: Exception) {
                    bitmap = null
                }
                sendNotification(title, body, movieId, bitmap)
            }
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

    override fun onNewToken(token: String) {
        // Token listo para registro en servidor o Firebase Topic
    }

    private fun sendNotification(title: String, messageBody: String, movieId: Int?, imageBitmap: Bitmap?) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (movieId != null) {
                putExtra("MOVIE_ID", movieId)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            movieId ?: 0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val channelId = "content_updates"
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Actualizaciones de Contenido y Episodios",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificaciones de nuevos episodios y estrenos favoritos"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val appLogo = android.graphics.BitmapFactory.decodeResource(resources, com.cfilm.app.R.mipmap.ic_launcher)

        val notificationBuilder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(com.cfilm.app.R.drawable.ic_notification)
            .setColor(0xFF1D91C1.toInt())
            .setLargeIcon(imageBitmap ?: appLogo)
            .setContentTitle(title)
            .setContentText(messageBody)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)

        if (imageBitmap != null) {
            notificationBuilder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(imageBitmap)
                    .bigLargeIcon(null as Bitmap?)
                    .setBigContentTitle(title)
                    .setSummaryText(messageBody)
            )
        }

        notificationManager.notify(movieId ?: System.currentTimeMillis().toInt(), notificationBuilder.build())
    }
}
