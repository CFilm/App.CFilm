package com.cfilm.app.ui.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.room.Room
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil.ImageLoader
import coil.request.ImageRequest
import com.cfilm.app.MainActivity
import com.cfilm.app.R
import com.cfilm.app.data.local.PelisDatabase
import java.util.concurrent.TimeUnit

class DailyNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val tag = "DailyNotificationWorker"

    override suspend fun doWork(): Result {
        return try {
            val context = applicationContext
            val db = Room.databaseBuilder(
                context,
                PelisDatabase::class.java,
                PelisDatabase.DATABASE_NAME
            ).fallbackToDestructiveMigration().build()

            val movies = db.movieDao.getAllMoviesSync()
            db.close()

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            createNotificationChannel(context, notificationManager)

            val prefs = context.getSharedPreferences("cfilm_notifications_prefs", Context.MODE_PRIVATE)

            // Pool amplio de contenido reciente: antes solo eran 2 películas + 2 series
            // y la rotación repetía siempre los mismos 4 títulos.
            val sorted = movies.sortedByDescending { it.lastUpdated }
            val latestMovies = sorted.filter { it.contentType.equals("movie", ignoreCase = true) || it.contentType.isBlank() }.take(40)
            val latestSeries = sorted.filter { it.contentType.equals("series", ignoreCase = true) || it.contentType.equals("anime", ignoreCase = true) }.take(40)

            val targetList = (latestMovies + latestSeries).distinctBy { item -> item.id }

            if (targetList.isNotEmpty()) {
                // No repetir contenido ya notificado recientemente.
                val recentIds = prefs.getString("recent_notified_ids", "")
                    ?.split(",")?.mapNotNull { it.toIntOrNull() } ?: emptyList()
                val candidates = targetList.filter { it.id !in recentIds }
                val item = (candidates.ifEmpty { targetList }).random()
                prefs.edit()
                    .putString("recent_notified_ids", (recentIds + item.id).takeLast(30).joinToString(","))
                    .apply()

                val isSeries = item.contentType.equals("series", ignoreCase = true) || item.contentType.equals("anime", ignoreCase = true)
                val title = if (isSeries) {
                    listOf(
                        "📺 Sugerencia de serie/anime para ti:",
                        "⭐ No te pierdas esta increíble serie:",
                        "🍿 Basado en tus gustos, te recomendamos ver:"
                    ).random()
                } else {
                    listOf(
                        "🔥 Estreno reciente añadido en CFilm:",
                        "🎬 Película recién llegada que debes ver:",
                        "✨ Añadido recientemente para ti:"
                    ).random()
                }

                val contentTitle = title
                val contentText = "${item.title} - ¡Toca para ver ahora en CFilm!"
                // Imagen ancha del contenido (backdrop) para la notificación grande;
                // si no hay, se usa la portada.
                val posterUrl = item.backdropUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl ?: ""

                val mainIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    putExtra("MOVIE_ID", item.id)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context, item.id, mainIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                var resizedBitmap: Bitmap? = null
                if (posterUrl.isNotBlank()) {
                    try {
                        val loader = ImageLoader(context)
                        val req = ImageRequest.Builder(context)
                            .data(posterUrl)
                            .allowHardware(false)
                            .build()
                        val result = loader.execute(req)
                        val originalBitmap = (result.drawable as? BitmapDrawable)?.bitmap
                        if (originalBitmap != null) {
                            resizedBitmap = centerCropBitmap(originalBitmap, 1024, 512)
                        }
                    } catch (e: Exception) {
                        Log.e(tag, "Error cargando portada: ${e.message}")
                    }
                }

                val appLogo = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)

                val builder = NotificationCompat.Builder(context, "daily_recommendations")
                    .setSmallIcon(R.drawable.ic_notification)
                    .setColor(0xFF1D91C1.toInt())
                    // Miniatura del contenido cuando la notificación está cerrada.
                    .setLargeIcon(resizedBitmap ?: appLogo)
                    .setContentTitle(contentTitle)
                    .setContentText(contentText)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)

                if (resizedBitmap != null) {
                    builder.setStyle(
                        NotificationCompat.BigPictureStyle()
                            .bigPicture(resizedBitmap)
                            .bigLargeIcon(null as Bitmap?)
                            .setBigContentTitle(contentTitle)
                            .setSummaryText(contentText)
                    )
                }

                notificationManager.notify(3000 + (item.id % 100), builder.build())
            }

            Result.success()
        } catch (e: Exception) {
            Log.e(tag, "Error in DailyNotificationWorker: ${e.message}")
            Result.retry()
        }
    }

    private fun centerCropBitmap(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        val scale = maxOf(targetWidth.toFloat() / source.width, targetHeight.toFloat() / source.height)
        val scaledWidth = (source.width * scale).toInt().coerceAtLeast(targetWidth)
        val scaledHeight = (source.height * scale).toInt().coerceAtLeast(targetHeight)
        val scaled = Bitmap.createScaledBitmap(source, scaledWidth, scaledHeight, true)
        val x = (scaledWidth - targetWidth) / 2
        val y = (scaledHeight - targetHeight) / 2
        return Bitmap.createBitmap(scaled, x, y, targetWidth, targetHeight)
    }

    private fun createNotificationChannel(context: Context, manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "daily_recommendations",
                "Notificaciones CFilm",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificaciones de recomendaciones y estrenos recientes"
            }
            manager.createNotificationChannel(channel)
        }
    }
}

object DailyNotificationScheduler {
    fun scheduleDailyNotifications(context: Context) {
        // Programar cada 6 horas para enviar de 2 a 4 notificaciones distribuidas al día
        val workRequest = PeriodicWorkRequestBuilder<DailyNotificationWorker>(6, TimeUnit.HOURS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "CFilmDailyNotifications",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    fun scheduleDynamicRecommendation(context: Context, movieId: Int, title: String, posterUrl: String?) {
        scheduleDailyNotifications(context)
    }
}
