package com.cfilm.app.ui.utils

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import androidx.core.app.NotificationCompat
import coil.ImageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.cfilm.app.MainActivity
import com.cfilm.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun showNewEpisodeNotification(movieTitle: String, season: Int?, episode: Int?, movieId: Int, imageUrl: String? = null) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("MOVIE_ID", movieId)
        }
        
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (season != null && episode != null) {
            "¡Nuevo episodio disponible! T$season E$episode"
        } else {
            "¡Nuevo contenido disponible!"
        }

        val appLogo = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)

        fun buildAndNotify(imageBitmap: Bitmap?) {
            val builder = NotificationCompat.Builder(context, "content_updates")
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF1D91C1.toInt())
                .setLargeIcon(imageBitmap ?: appLogo)
                .setContentTitle(movieTitle)
                .setContentText(contentText)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
            if (imageBitmap != null) {
                builder.setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(imageBitmap)
                        .bigLargeIcon(null as Bitmap?)
                        .setBigContentTitle(movieTitle)
                        .setSummaryText(contentText)
                )
            }
            notificationManager.notify(movieId, builder.build())
        }

        if (imageUrl.isNullOrBlank()) {
            buildAndNotify(null)
        } else {
            CoroutineScope(Dispatchers.IO).launch {
                var bitmap: Bitmap? = null
                try {
                    val result = ImageLoader(context).execute(
                        ImageRequest.Builder(context).data(imageUrl).allowHardware(false).build()
                    )
                    val raw = (result.drawable as? BitmapDrawable)?.bitmap
                    if (raw != null) {
                        bitmap = createAdaptiveNotificationBitmap(raw, 720, 405)
                    }
                } catch (e: Exception) {
                    bitmap = null
                }
                buildAndNotify(bitmap)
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

    fun showUpdateAvailableNotification(versionName: String, updateUrl: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("UPDATE_URL", updateUrl)
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 1001, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, "content_updates")
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF1D91C1.toInt())
            .setContentTitle("Actualización disponible (v$versionName)")
            .setContentText("Hay una nueva versión de CFilm disponible. Toca para actualizar.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        notificationManager.notify(9999, builder.build())
    }

    fun showChatMessageNotification(senderName: String, messageText: String, isFromAdmin: Boolean) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("OPEN_SUPPORT", true)
        }
        
        val pendingIntent = PendingIntent.getActivity(
            context, 2002, intent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = "support_messages"
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                "Mensajes de Soporte y Chat",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificaciones de respuestas de soporte y mensajes de usuarios"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val appLogo = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
        val title = if (isFromAdmin) "💬 Respuesta de Soporte CFilm" else "💬 Mensaje de $senderName"
        val bodyText = if (isFromAdmin) "$senderName: $messageText" else messageText

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF1D91C1.toInt())
            .setLargeIcon(appLogo)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)

        builder.setStyle(
            NotificationCompat.BigTextStyle()
                .setBigContentTitle(title)
                .bigText(bodyText)
        )

        notificationManager.notify((System.currentTimeMillis() % 100000).toInt(), builder.build())
    }

    private var userSupportListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var isFirstUserListen = true

    fun startUserSupportListener() {
        val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
        val currentUser = auth.currentUser ?: return
        val uid = currentUser.uid

        if (userSupportListener != null) return

        isFirstUserListen = true
        userSupportListener = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            .collection("support_tickets")
            .document(uid)
            .collection("messages")
            .addSnapshotListener { snapshots, error ->
                if (error != null || snapshots == null) return@addSnapshotListener

                if (isFirstUserListen) {
                    isFirstUserListen = false
                    return@addSnapshotListener
                }

                for (dc in snapshots.documentChanges) {
                    if (dc.type == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
                        val doc = dc.document
                        val isAdmin = doc.getBoolean("isAdmin") ?: false
                        if (isAdmin) {
                            val senderName = doc.getString("senderName") ?: "Soporte CFilm"
                            val text = doc.getString("text") ?: doc.getString("message") ?: "Nuevo mensaje de soporte"
                            showChatMessageNotification(senderName, text, isFromAdmin = true)
                        }
                    }
                }
            }
    }

    fun stopUserSupportListener() {
        userSupportListener?.remove()
        userSupportListener = null
    }
}
