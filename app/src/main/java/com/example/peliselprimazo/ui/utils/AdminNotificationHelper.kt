package com.cfilm.app.ui.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.cfilm.app.MainActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

object AdminNotificationHelper {
    private const val TAG = "AdminNotification"
    private const val ADMIN_CHANNEL_ID = "admin_reports_channel"
    private var firestoreListener: ListenerRegistration? = null
    private var isFirstListen = true

    fun isUserAdmin(email: String?): Boolean {
        if (email.isNullOrBlank()) return false
        val clean = email.trim().lowercase()
        return clean == "alejandropalma058@gmail.com" || clean == "soporte.cfilm@gmail.com"
    }

    fun sendAdminPush(userName: String, messageText: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val url = URL("https://ntfy.sh/cfilm_soporte_admin")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Title", "🚨 Nuevo Reporte CFilm: $userName")
                conn.setRequestProperty("Priority", "high")
                conn.setRequestProperty("Tags", "warning,bell")
                
                val bytes = messageText.toByteArray(Charsets.UTF_8)
                conn.outputStream.write(bytes)
                conn.outputStream.flush()
                conn.inputStream.close()
                Log.d(TAG, "Notificación admin enviada exitosamente vía ntfy")
            } catch (e: Exception) {
                Log.e(TAG, "Error enviando notificación admin: ${e.message}")
            }
        }
    }

    fun sendUserPush(ticketId: String, messageText: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val topic = "cfilm_user_$ticketId"
                val url = URL("https://ntfy.sh/$topic")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Title", "💬 Respuesta de Soporte CFilm")
                conn.setRequestProperty("Priority", "high")
                conn.setRequestProperty("Tags", "speech_balloon,bell")

                val bytes = messageText.toByteArray(Charsets.UTF_8)
                conn.outputStream.write(bytes)
                conn.outputStream.flush()
                conn.inputStream.close()
                Log.d(TAG, "Notificación push enviada al usuario vía ntfy")
            } catch (e: Exception) {
                Log.e(TAG, "Error enviando notificación push al usuario: ${e.message}")
            }
        }
    }

    fun startAdminRealtimeListener(context: Context) {
        val auth = FirebaseAuth.getInstance()
        val email = auth.currentUser?.email?.trim()?.lowercase() ?: ""
        if (!isUserAdmin(email)) return

        if (firestoreListener != null) return

        isFirstListen = true
        firestoreListener = FirebaseFirestore.getInstance()
            .collection("support_tickets")
            .addSnapshotListener { snapshots, error ->
                if (error != null || snapshots == null) return@addSnapshotListener

                if (isFirstListen) {
                    isFirstListen = false
                    return@addSnapshotListener
                }

                for (dc in snapshots.documentChanges) {
                    if (dc.type == DocumentChange.Type.ADDED || dc.type == DocumentChange.Type.MODIFIED) {
                        val doc = dc.document
                        val ticketId = doc.id
                        
                        // Verificar que el último mensaje haya sido enviado por el USUARIO (isAdmin == false)
                        // para evitar que al admin le llegue una notificación de su propia respuesta.
                        FirebaseFirestore.getInstance()
                            .collection("support_tickets")
                            .document(ticketId)
                            .collection("messages")
                            .orderBy("timestamp", Query.Direction.DESCENDING)
                            .limit(1)
                            .get()
                            .addOnSuccessListener { msgSnapshots ->
                                val latestMsg = msgSnapshots.documents.firstOrNull()
                                val isAdminMsg = latestMsg?.getBoolean("isAdmin") ?: false

                                if (!isAdminMsg) {
                                    val userName = doc.getString("userName") ?: "Usuario"
                                    val lastMessage = doc.getString("lastMessage") ?: "Nuevo mensaje recibido"

                                    showLocalAdminNotification(
                                        context = context,
                                        title = "🚨 Mensaje de: $userName",
                                        message = lastMessage
                                    )
                                }
                            }
                    }
                }
            }
    }

    fun stopAdminRealtimeListener() {
        firestoreListener?.remove()
        firestoreListener = null
    }

    private fun showLocalAdminNotification(context: Context, title: String, message: String) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    ADMIN_CHANNEL_ID,
                    "Reportes de Soporte Admin",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notificaciones en tiempo real para reportes de usuarios"
                    enableVibration(true)
                }
                notificationManager.createNotificationChannel(channel)
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                8888,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val appLogo = android.graphics.BitmapFactory.decodeResource(context.resources, com.cfilm.app.R.mipmap.ic_launcher)

            val builder = NotificationCompat.Builder(context, ADMIN_CHANNEL_ID)
                .setSmallIcon(com.cfilm.app.R.drawable.ic_notification)
                .setColor(0xFF1D91C1.toInt())
                .setLargeIcon(appLogo)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setDefaults(NotificationCompat.DEFAULT_ALL)

            notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
        } catch (e: Exception) {
            Log.e(TAG, "Error mostrando notificación local admin: ${e.message}")
        }
    }
}
