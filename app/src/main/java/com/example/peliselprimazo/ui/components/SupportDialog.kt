package com.cfilm.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.cfilm.app.ui.utils.AdminNotificationHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class SupportTicket(
    val ticketId: String = "",
    val userId: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val isGuest: Boolean = false,
    val authProvider: String = "",
    val lastMessage: String = "",
    val updatedAt: Long = 0L,
    val status: String = "open",
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L,
    val sessionId: Long = 0L,
    val reportedContentTitle: String = "",
    val reportedServerName: String = ""
)

data class SupportMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val imageUrl: String = "",
    val timestamp: Long = 0L,
    val isAdmin: Boolean = false,
    val isBot: Boolean = false,
    val read: Boolean = false
)

private fun uriToBase64(context: Context, uri: android.net.Uri, maxDimension: Int = 1024): String? {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        val originalBitmap = BitmapFactory.decodeStream(inputStream) ?: return null
        inputStream.close()

        val width = originalBitmap.width
        val height = originalBitmap.height
        val maxSide = Math.max(width, height)
        val scaledBitmap = if (maxSide > maxDimension) {
            val ratio = maxDimension.toFloat() / maxSide.toFloat()
            Bitmap.createScaledBitmap(originalBitmap, (width * ratio).toInt(), (height * ratio).toInt(), true)
        } else {
            originalBitmap
        }

        val outputStream = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 75, outputStream)
        val byteArray = outputStream.toByteArray()
        "data:image/jpeg;base64," + Base64.encodeToString(byteArray, Base64.NO_WRAP)
    } catch (e: Exception) {
        Log.e("SupportDialog", "Error converting image to base64: ${e.message}")
        null
    }
}

@Composable
fun SupportDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    var uid by remember { mutableStateOf<String?>(null) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            uid = com.cfilm.app.ui.utils.SupportUserUtils.getSupportUserId(context)
        } catch (e: Exception) {
            authError = e.message
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF141416),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
            shadowElevation = 16.dp
        ) {
            Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.SupportAgent,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Chat de Soporte CFilm",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "Atención y soporte automatizado / administrador",
                                color = Color.Gray,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Surface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = Color(0xFFE50914),
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                when {
                    authError != null -> Text(authError!!, color = Color(0xFFFF5252), fontSize = 13.sp)
                    uid == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                    AdminNotificationHelper.isUserAdmin(auth.currentUser?.email) -> AdminInboxView()
                    else -> ChatConversationView(ticketId = uid!!, isAdminView = false, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun AdminInboxView() {
    var tickets by remember { mutableStateOf<List<SupportTicket>>(emptyList()) }
    var selected by remember { mutableStateOf<SupportTicket?>(null) }

    DisposableEffect(Unit) {
        val registration = FirebaseFirestore.getInstance()
            .collection("support_tickets")
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e("AdminInbox", "Error loading tickets: ${error.message}", error)
                }
                if (snapshots != null) {
                    val now = System.currentTimeMillis()
                    tickets = snapshots.documents.map { doc ->
                        SupportTicket(
                            ticketId = doc.id,
                            userId = doc.getString("userId") ?: doc.id,
                            userName = doc.getString("userName") ?: "",
                            userEmail = doc.getString("userEmail") ?: doc.getString("email") ?: "",
                            isGuest = doc.getBoolean("isGuest") ?: false,
                            authProvider = doc.getString("authProvider") ?: "",
                            lastMessage = doc.getString("lastMessage") ?: "",
                            updatedAt = doc.getLong("updatedAt") ?: 0L,
                            status = doc.getString("status") ?: "open",
                            createdAt = doc.getLong("createdAt") ?: 0L,
                            expiresAt = doc.getLong("expiresAt") ?: 0L,
                            sessionId = doc.getLong("sessionId") ?: 0L,
                            reportedContentTitle = doc.getString("reportedContentTitle") ?: doc.getString("contentTitle") ?: doc.getString("movieTitle") ?: "",
                            reportedServerName = doc.getString("reportedServerName") ?: doc.getString("serverName") ?: ""
                        )
                    }.filter { ticket ->
                        ticket.status != "closed" && (ticket.expiresAt == 0L || ticket.expiresAt > now)
                    }.sortedByDescending { it.updatedAt }
                }
            }
        onDispose { registration.remove() }
    }

    val current = selected
    if (current != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { selected = null }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = Color.White)
                }
                Column {
                    Text(
                        text = current.userName.ifBlank { if (current.isGuest) "Invitado" else "Usuario" },
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = listOf(
                            current.userEmail.ifBlank { "Sin correo" },
                            current.authProvider.ifBlank { if (current.isGuest) "anonymous" else "email" },
                            "ID: ${current.userId.take(8)}"
                        ).joinToString(" · "),
                        color = Color.Gray,
                        fontSize = 11.sp
                    )
                }
            }
            ChatConversationView(
                ticketId = current.ticketId,
                isAdminView = true,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    } else if (tickets.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No hay mensajes de soporte activos.", color = Color.Gray)
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(tickets) { ticket ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { selected = ticket },
                    color = Color(0xFF1E1E22),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ticket.userName.ifBlank { if (ticket.isGuest) "Invitado" else "Usuario" },
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = when {
                                    ticket.status == "closed" -> "Cerrado"
                                    ticket.expiresAt in 1..System.currentTimeMillis() -> "Vencido"
                                    else -> "Abierto"
                                },
                                color = if (ticket.status == "closed") Color.Gray else MaterialTheme.colorScheme.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = listOf(
                                ticket.userEmail.ifBlank { "Sin correo" },
                                "ID: ${ticket.userId.take(8)}"
                            ).joinToString(" · "),
                            color = Color.Gray,
                            fontSize = 11.sp
                        )

                        if (ticket.reportedContentTitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "🎬 ${ticket.reportedContentTitle} ${if (ticket.reportedServerName.isNotBlank()) "(${ticket.reportedServerName})" else ""}",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (ticket.lastMessage.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = ticket.lastMessage,
                                color = Color.LightGray,
                                fontSize = 12.sp,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatConversationView(ticketId: String, isAdminView: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    val scope = rememberCoroutineScope()
    var messages by remember(ticketId) { mutableStateOf<List<SupportMessage>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var listenerError by remember(ticketId) { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var ticketStatus by remember(ticketId) { mutableStateOf("open") }
    var ticketExpiresAt by remember(ticketId) { mutableStateOf(0L) }
    var reportedContentTitle by remember(ticketId) { mutableStateOf("") }
    var reportedServerName by remember(ticketId) { mutableStateOf("") }
    var selectedImagePreview by remember { mutableStateOf<String?>(null) }
    var botState by remember(ticketId) { mutableStateOf("MENU") }

    val chatClosed = ticketStatus == "closed" || (ticketExpiresAt in 1..System.currentTimeMillis())
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    // Marcar mensajes como leídos al abrir el chat (para usuarios)
    LaunchedEffect(ticketId, messages) {
        if (!isAdminView && messages.isNotEmpty()) {
            scope.launch {
                try {
                    val batch = firestore.batch()
                    var hasUnread = false
                    messages.filter { it.isAdmin && !it.read }.forEach { msg ->
                        val msgRef = firestore.collection("support_tickets").document(ticketId).collection("messages").document(msg.id)
                        batch.update(msgRef, "read", true)
                        hasUnread = true
                    }
                    if (hasUnread) {
                        batch.commit().await()
                    }
                } catch (_: Exception) {}
            }
        }
    }

    DisposableEffect(ticketId) {
        val registration = firestore.collection("support_tickets").document(ticketId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("ChatTicket", "Error listening to ticket: ${error.message}", error)
                    listenerError = "Error ticket: ${error.message}"
                }
                if (snapshot != null && snapshot.exists()) {
                    ticketStatus = snapshot.getString("status") ?: "open"
                    ticketExpiresAt = snapshot.getLong("expiresAt") ?: 0L
                    reportedContentTitle = snapshot.getString("reportedContentTitle") ?: snapshot.getString("contentTitle") ?: snapshot.getString("movieTitle") ?: ""
                    reportedServerName = snapshot.getString("reportedServerName") ?: snapshot.getString("serverName") ?: ""
                }
            }
        onDispose { registration.remove() }
    }

    DisposableEffect(ticketId) {
        val registration = firestore.collection("support_tickets")
            .document(ticketId)
            .collection("messages")
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e("ChatMessages", "Error listening to messages: ${error.message}", error)
                    listenerError = "Error mensajes: ${error.message}"
                }
                if (snapshots != null) {
                    messages = snapshots.documents.map { doc ->
                        SupportMessage(
                            id = doc.id,
                            senderId = doc.getString("senderId") ?: "",
                            senderName = doc.getString("senderName") ?: "",
                            text = doc.getString("text") ?: doc.getString("message") ?: "",
                            imageUrl = doc.getString("imageUrl") ?: "",
                            timestamp = doc.getLong("timestamp") ?: 0L,
                            isAdmin = doc.getBoolean("isAdmin") ?: false,
                            isBot = doc.getBoolean("isBot") ?: false,
                            read = doc.getBoolean("read") ?: false
                        )
                    }.sortedBy { it.timestamp }
                }
            }
        onDispose { registration.remove() }
    }

    val sendMessage: (String, String?) -> Unit = { textToSend, imageUrlToSend ->
        val text = textToSend.trim()
        val imgUrl = imageUrlToSend.orEmpty().trim()
        if ((text.isNotBlank() || imgUrl.isNotBlank()) && !sending && !(isAdminView && chatClosed)) {
            scope.launch {
                sending = true
                error = null
                try {
                    val user = auth.currentUser
                    if (user == null) {
                        try {
                            auth.signInAnonymously().await()
                        } catch (_: Exception) {}
                    }
                    val currentUser = auth.currentUser
                    val uidFinal = currentUser?.uid ?: ticketId
                    val senderName = when {
                        isAdminView -> "Soporte CFilm"
                        currentUser?.isAnonymous == true -> "Invitado"
                        else -> currentUser?.displayName ?: "Usuario"
                    }
                    val now = System.currentTimeMillis()
                    val ticketRef = firestore.collection("support_tickets").document(ticketId)
                    val existingBefore = ticketRef.get().await()
                    val previousStatus = existingBefore.getString("status") ?: "open"
                    val previousExpiresAt = existingBefore.getLong("expiresAt") ?: 0L
                    val startNewSession = !isAdminView && (
                        !existingBefore.exists() ||
                            previousStatus == "closed" ||
                            previousExpiresAt in 1..now
                        )
                    val sessionId = if (startNewSession) now
                        else existingBefore.getLong("sessionId") ?: existingBefore.getLong("createdAt") ?: now

                    val msgText = text.ifBlank { if (imgUrl.isNotBlank()) "📷 Imagen adjunta" else "" }
                    val msgMap = mutableMapOf<String, Any>(
                        "senderId" to uidFinal,
                        "senderName" to senderName,
                        "text" to msgText,
                        "message" to msgText,
                        "imageUrl" to imgUrl,
                        "timestamp" to now,
                        "sessionId" to sessionId,
                        "isAdmin" to isAdminView,
                        "isBot" to false,
                        "read" to false
                    )

                    ticketRef.collection("messages").add(msgMap).await()

                    val summaryText = if (imgUrl.isNotBlank()) "📷 Imagen adjunta" else msgText

                    if (!isAdminView) {
                        val ticketData = mutableMapOf<String, Any>(
                            "ticketId" to ticketId,
                            "userId" to uidFinal,
                            "userName" to senderName,
                            "isGuest" to (currentUser?.isAnonymous == true),
                            "authProvider" to if (currentUser?.isAnonymous == true) "anonymous" else "email",
                            "lastMessage" to summaryText,
                            "updatedAt" to now,
                            "status" to "open",
                            "read" to false
                        )
                        val email = currentUser?.email?.trim().orEmpty()
                        if (email.isNotBlank()) {
                            ticketData["email"] = email
                            ticketData["userEmail"] = email
                        }
                        if (startNewSession) {
                            ticketData["createdAt"] = now
                            ticketData["expiresAt"] = now + 24L * 60L * 60L * 1000L
                            ticketData["sessionId"] = sessionId
                            ticketData["closedAt"] = 0L
                            ticketData["closedBy"] = ""
                        } else if ((existingBefore.getLong("expiresAt") ?: 0L) == 0L) {
                            val created = existingBefore.getLong("createdAt") ?: now
                            ticketData["expiresAt"] = created + 24L * 60L * 60L * 1000L
                            ticketData["sessionId"] = sessionId
                        }
                        ticketRef.set(ticketData, SetOptions.merge()).await()
                        AdminNotificationHelper.sendAdminPush(senderName, summaryText)
                    } else {
                        ticketRef.set(
                            mapOf("lastMessage" to summaryText, "updatedAt" to now),
                            SetOptions.merge()
                        ).await()
                        AdminNotificationHelper.sendUserPush(ticketId, summaryText)
                    }
                    if (textToSend == input) {
                        input = ""
                    }
                } catch (e: Exception) {
                    error = "No se pudo enviar: ${e.message}"
                } finally {
                    sending = false
                }
            }
        }
    }

    val sendBotMessage: (String) -> Unit = { botText ->
        scope.launch {
            try {
                val now = System.currentTimeMillis()
                val ticketRef = firestore.collection("support_tickets").document(ticketId)
                ticketRef.collection("messages").add(
                    mapOf(
                        "senderId" to "cfilm_bot",
                        "senderName" to "🤖 Asistente CFilm",
                        "text" to botText,
                        "message" to botText,
                        "imageUrl" to "",
                        "timestamp" to now,
                        "isAdmin" to true,
                        "isBot" to true,
                        "read" to true
                    )
                ).await()
            } catch (e: Exception) {
                Log.e("SupportBot", "Error sending bot message: ${e.message}")
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val base64 = uriToBase64(context, uri)
                if (base64 != null) {
                    scope.launch(Dispatchers.Main) {
                        sendMessage("📷 Imagen adjunta", base64)
                    }
                } else {
                    scope.launch(Dispatchers.Main) {
                        Toast.makeText(context, "No se pudo procesar la imagen seleccionada.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (reportedContentTitle.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.OndemandVideo,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "🎬 CONTENIDO REPORTADO / CONSULTADO",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = reportedContentTitle,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (reportedServerName.isNotBlank()) {
                            Text(
                                text = "Servidor: $reportedServerName",
                                color = Color.LightGray,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            color = Color(0xFF1E1E22),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFFFFB74D).copy(alpha = 0.3f))
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color(0xFFFFB74D),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Las conversaciones se conservan durante 24 h para respuesta de administradores y luego se borran automáticamente.",
                    color = Color(0xFFFFB74D),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }

        if (listenerError != null) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                color = Color(0xFF2E1515),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = listenerError!!,
                    color = Color(0xFFFF5252),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        if (isAdminView) {
            val adminOptions = listOf(
                "💳 CLABE Nubank (Copiar cuenta)",
                "🎬 ¡Tu contenido solicitado ya está disponible en CFilm! Disfrútalo.",
                "⭐ ¡Pago VIP confirmado y activado!",
                "🛠️ Enlace reparado y actualizado",
                "⏳ Estamos revisando tu reporte"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                adminOptions.forEach { option ->
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                val textToSend = if (option.contains("CLABE")) {
                                    "💳 CLABE: 63818001012480192 (Banco: Nubank). Nota: Regístrate con correo electrónico y colócalo en el concepto para validar tu pago."
                                } else option
                                sendMessage(textToSend, null)
                            },
                        color = Color(0xFF222222),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = option,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        } else {
            // Interactive ChatBot Flow for Normal Users
            val botMenuOptions = listOf(
                "🍿 Problemas de reproducción (servidor no carga)",
                "📥 Enlace vencido o roto (reportar contenido)",
                "💳 Información VIP y comprobante de pago",
                "🎬 Solicitar película o serie",
                "🔊 Problemas de audio o idioma (cambiar doblaje)",
                "📱 Transmitir a TV (Chromecast / Smart TV)",
                "⚡ Carga lenta / buffering en videos",
                "🔒 Ayuda con mi cuenta o acceso",
                "🧑‍💻 Hablar directamente con Administrador"
            )

            val currentSubOptions = when (botState) {
                "REPRODUCTION" -> listOf(
                    "✅ Se solucionó mi problema",
                    "❌ Aún no funciona (Contactar Administrador)"
                )
                "EXPIRED" -> listOf(
                    "✍️ Escribir nombre del contenido",
                    "🧑‍💻 Hablar con Administrador"
                )
                "VIP" -> listOf(
                    "📷 Adjuntar Comprobante de Pago",
                    "🧑‍💻 Hablar con Administrador"
                )
                else -> emptyList()
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (botState == "MENU") {
                    Text("🤖 Selecciona una opción del Asistente CFilm:", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        botMenuOptions.forEach { option ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        sendMessage(option, null)
                                        when {
                                            option.contains("reproducción") -> {
                                                sendBotMessage("🔄 **Paso 1: Refrescar contenido y cambiar servidor**\n\nPrimero, en la pantalla principal o en el reproductor de vídeo, presiona el **botón de refrescar / actualizar** (o cambia entre Servidores 1, 2, 3 o 4) para actualizar la fuente del contenido.\n\nA continuación, indícanos si este paso resolvió tu problema:")
                                                botState = "REPRODUCTION"
                                            }
                                            option.contains("vencido") -> {
                                                sendBotMessage("🔗 **Reportar Enlace Inactivo:**\n\nLos administradores de CFilm monitorean los servidores diariamente. Escribe abajo el título del contenido o adjunta una captura de pantalla para reportarlo.")
                                                botState = "EXPIRED"
                                            }
                                            option.contains("VIP") -> {
                                                sendBotMessage("⭐ **Beneficios del Plan VIP CFilm:**\n\n1. 🚀 **Sin anuncios ni interrupciones:** Navegación y reproducción 100% limpia.\n2. ⚡ **Servidores Dedicados:** Carga ultra rápida HD / 4K sin buffer.\n3. 🎬 **Prioridad de contenido:** Tus solicitudes de películas y series se agregan primero.\n4. 👑 **Insignia VIP:** Distintivo exclusivo en tu perfil y soporte prioritario 24/7.")
                                                sendBotMessage("💳 **Datos de Transferencia Bancaria:**\n\n• **CLABE Interbancaria:** 63818001012480192\n• **Banco:** Nubank\n• **Beneficiario:** CFilm Soporte\n\nPara activar tu suscripción VIP al instante, haz clic en el botón **📷 Adjuntar Comprobante de Pago** de abajo o envía la foto con el botón 📷 del chat.")
                                                botState = "VIP"
                                            }
                                            option.contains("Solicitar") -> {
                                                sendBotMessage("🎬 **Solicitudes CFilm:**\n\nEscribe el título exacto de la película o serie que deseas ver en CFilm. Se notificará al Administrador para agregarla a la brevedad.")
                                                botState = "NONE"
                                            }
                                            option.contains("audio") || option.contains("idioma") -> {
                                                sendBotMessage("🔊 **Configuración de Audio y Doblaje:**\n\n1. En el reproductor de video de CFilm, toca el icono de **Ajustes / Pistas de Audio**.\n2. Selecciona entre las opciones disponibles: **Latino**, **Castellano**, **Inglés** o **Subtitulado**.\n3. Si el video no cuenta con el audio que buscas, escribe el título abajo para que el Administrador suba la versión dual.")
                                                botState = "NONE"
                                            }
                                            option.contains("Transmitir") || option.contains("TV") -> {
                                                sendBotMessage("📱 **Transmisión a TV (Chromecast / Smart TV):**\n\n1. Asegúrate de que tu celular y tu TV/Chromecast estén conectados a la **misma red Wi-Fi**.\n2. Toca el botón **Cast / Transmitir** (icono de pantalla con señal Wi-Fi) en la esquina superior del reproductor de video.\n3. Selecciona tu televisión de la lista.")
                                                botState = "NONE"
                                            }
                                            option.contains("Carga") || option.contains("buffering") -> {
                                                sendBotMessage("⚡ **Optimización de Velocidad y Buffering:**\n\n1. **Cambiar de Servidor:** En la parte inferior de la película/serie, prueba cambiar al **Servidor 2** o **Servidor 3** (tienen mejor velocidad en redes móviles).\n2. **Conexión:** Se recomienda Wi-Fi de 5 GHz o señal 4G/5G estable.\n3. **Plan VIP:** Los usuarios VIP disponen de ancho de banda sin restricciones.")
                                                botState = "NONE"
                                            }
                                            option.contains("Cuenta") || option.contains("acceso") -> {
                                                sendBotMessage("🔒 **Ayuda con tu Cuenta CFilm:**\n\n• **Restablecer Contraseña:** Ve a Login -> *¿Olvidaste tu contraseña?* e ingresa tu correo para recibir el enlace de recuperación.\n• **Modo Invitado:** Te recomendamos crear una cuenta gratuita para sincronizar tus listas y progreso en todos tus dispositivos.")
                                                botState = "NONE"
                                            }
                                            else -> {
                                                sendBotMessage("🧑‍💻 **Conectando con Soporte CFilm...**\n\nUn administrador revisará tu chat a la brevedad. Puedes detallar tu consulta o adjuntar imágenes con el botón 📷 de abajo.")
                                                botState = "NONE"
                                            }
                                        }
                                    },
                                color = Color(0xFF222226),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = option,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                } else {
                    if (currentSubOptions.isNotEmpty()) {
                        currentSubOptions.forEach { subOption ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (subOption.contains("Adjuntar Comprobante")) {
                                            imagePickerLauncher.launch("image/*")
                                        } else {
                                            sendMessage(subOption, null)
                                            if (subOption.contains("solucionó")) {
                                                sendBotMessage("¡Excelente! Disfruta de tu contenido en CFilm. 🎬")
                                                botState = "MENU"
                                            } else {
                                                sendBotMessage("🧑‍💻 Conectando con un Administrador... Escribe los detalles o adjunta imágenes con el botón 📷 de abajo.")
                                                botState = "NONE"
                                            }
                                        }
                                    },
                                color = Color(0xFF2B2636),
                                border = BorderStroke(1.dp, Color(0xFF9C27B0).copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = subOption,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { botState = "MENU" },
                        color = Color(0xFF1E2430),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "🔄 Volver al Menú de Opciones",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        if (chatClosed) {
            Text(
                text = if (ticketStatus == "closed") {
                    if (isAdminView) "Chat cerrado." else "Este chat fue cerrado. Escribe para abrir uno nuevo."
                } else {
                    if (isAdminView) "Chat vencido (24 horas)." else "Este chat venció a las 24 horas. Escribe para abrir uno nuevo."
                },
                color = Color(0xFFFFB74D),
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        if (isAdminView && !chatClosed) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        try {
                            firestore.collection("support_tickets").document(ticketId).set(
                                mapOf(
                                    "status" to "closed",
                                    "closedAt" to System.currentTimeMillis(),
                                    "closedBy" to (auth.currentUser?.email ?: auth.currentUser?.uid ?: "admin"),
                                    "updatedAt" to System.currentTimeMillis()
                                ),
                                SetOptions.merge()
                            ).await()
                        } catch (e: Exception) {
                            error = "No se pudo cerrar: ${e.message}"
                        }
                    }
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Cerrar chat", color = Color(0xFFFF5252))
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF0F0F12), RoundedCornerShape(20.dp))
                .padding(10.dp)
        ) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SupportAgent,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = if (isAdminView) "Selecciona un ticket arriba para ver la conversación." else "¡Hola! Selecciona una opción del Asistente o escribe un mensaje para comenzar tu reporte con Soporte CFilm.",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(messages) { message ->
                        val mine = message.isAdmin == isAdminView && !message.isBot
                        val timeFormatted = remember(message.timestamp) {
                            if (message.timestamp > 0) {
                                SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestamp))
                            } else ""
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("Mensaje CFilm", message.text)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "¡Mensaje copiado al portapapeles!", Toast.LENGTH_SHORT).show()
                                },
                            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (mine) 16.dp else 4.dp,
                                    bottomEnd = if (mine) 4.dp else 16.dp
                                ),
                                color = when {
                                    mine -> MaterialTheme.colorScheme.primary
                                    message.isBot -> Color(0xFF2A2038)
                                    else -> Color(0xFF26262E)
                                },
                                border = if (mine) null else BorderStroke(1.dp, if (message.isBot) Color(0xFF9C27B0).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.1f)),
                                modifier = Modifier.widthIn(max = 280.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    if (message.imageUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = message.imageUrl,
                                            contentDescription = "Imagen adjunta",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 200.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { selectedImagePreview = message.imageUrl },
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }

                                    if (message.text.isNotBlank() && message.text != "📷 Imagen adjunta") {
                                        Text(
                                            text = message.text,
                                            color = if (mine) Color.Black else Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }

                                    if (timeFormatted.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = timeFormatted,
                                            color = if (mine) Color.Black.copy(alpha = 0.6f) else Color.Gray,
                                            fontSize = 9.sp,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (error != null) {
            Text(error!!, color = Color(0xFFFF5252), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { imagePickerLauncher.launch("image/*") },
                enabled = !(isAdminView && chatClosed) && !sending,
                modifier = Modifier
                    .size(44.dp)
                    .background(Color(0xFF222226), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = "Adjuntar imagen",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Escribe un mensaje...", color = Color.Gray, fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedContainerColor = Color(0xFF1E1E22),
                    unfocusedContainerColor = Color(0xFF18181C),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                maxLines = 3,
                enabled = !(isAdminView && chatClosed)
            )

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = { sendMessage(input, null) },
                enabled = input.isNotBlank() && !sending && !(isAdminView && chatClosed),
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        if (input.isNotBlank() && !sending) MaterialTheme.colorScheme.primary else Color(0xFF2A2A2E),
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Enviar",
                    tint = if (input.isNotBlank() && !sending) Color.Black else Color.Gray,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    if (selectedImagePreview != null) {
        Dialog(onDismissRequest = { selectedImagePreview = null }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.9f))
                    .clickable { selectedImagePreview = null },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = selectedImagePreview,
                    contentDescription = "Vista previa de imagen",
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .fillMaxHeight(0.8f)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

@Composable
fun SupportIconWithBadge(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    var unreadCount by remember { mutableStateOf(0) }
    val email = auth.currentUser?.email
    val isAdmin = AdminNotificationHelper.isUserAdmin(email)
    val uid = remember(context) { com.cfilm.app.ui.utils.SupportUserUtils.getSupportUserId(context) }

    DisposableEffect(uid, isAdmin) {
        if (isAdmin) {
            val registration = firestore.collection("support_tickets")
                .addSnapshotListener { snapshots, _ ->
                    if (snapshots != null) {
                        var count = 0
                        for (doc in snapshots.documents) {
                            val status = doc.getString("status") ?: "open"
                            if (status != "closed") {
                                count++
                            }
                        }
                        unreadCount = count
                    }
                }
            onDispose { registration.remove() }
        } else {
            val registration = firestore.collection("support_tickets")
                .document(uid)
                .collection("messages")
                .whereEqualTo("isAdmin", true)
                .whereEqualTo("read", false)
                .addSnapshotListener { snapshots, _ ->
                    if (snapshots != null) {
                        unreadCount = snapshots.size()
                    }
                }
            onDispose { registration.remove() }
        }
    }

    Box(modifier = modifier) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = Icons.Default.SupportAgent,
                contentDescription = "Soporte",
                tint = tint,
                modifier = Modifier.size(26.dp)
            )
        }
        if (unreadCount > 0) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-2).dp, y = 2.dp),
                shape = CircleShape,
                color = Color(0xFFE50914),
                border = BorderStroke(1.dp, Color.Black)
            ) {
                Box(
                    modifier = Modifier.defaultMinSize(minWidth = 18.dp, minHeight = 18.dp).padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
