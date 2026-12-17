package com.cfilm.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cfilm.app.ui.utils.AdminNotificationHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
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
    val timestamp: Long = 0L,
    val isAdmin: Boolean = false,
    val read: Boolean = false
)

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
            if (auth.currentUser != null) {
                uid = auth.currentUser?.uid
            } else {
                try {
                    auth.signInAnonymously().await()
                    uid = auth.currentUser?.uid
                } catch (e: Exception) {
                    val prefs = context.getSharedPreferences("cfilm_support_prefs", Context.MODE_PRIVATE)
                    var localId = prefs.getString("local_guest_uid", null)
                    if (localId == null) {
                        localId = "guest_" + UUID.randomUUID().toString()
                        prefs.edit().putString("local_guest_uid", localId).apply()
                    }
                    uid = localId
                }
            }
        } catch (e: Exception) {
            val prefs = context.getSharedPreferences("cfilm_support_prefs", Context.MODE_PRIVATE)
            var localId = prefs.getString("local_guest_uid", null)
            if (localId == null) {
                localId = "guest_" + UUID.randomUUID().toString()
                prefs.edit().putString("local_guest_uid", localId).apply()
            }
            uid = localId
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
                                text = "Atención y soporte en tiempo real",
                                color = Color.Gray,
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp).background(Color.White.copy(alpha = 0.1f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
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

    var userQuickOptions by remember {
        mutableStateOf(
            listOf(
                "⚠️ Error de reproducción (servidor fuera de línea)",
                "🔗 El enlace venció o no carga",
                "🎬 Solicitar nueva película o serie",
                "⭐ Información sobre planes VIP y pagos"
            )
        )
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
                            timestamp = doc.getLong("timestamp") ?: 0L,
                            isAdmin = doc.getBoolean("isAdmin") ?: false,
                            read = doc.getBoolean("read") ?: false
                        )
                    }.sortedBy { it.timestamp }
                }
            }
        onDispose { registration.remove() }
    }

    val sendMessage = { textToSend: String ->
        val text = textToSend.trim()
        if (text.isNotBlank() && !sending && !(isAdminView && chatClosed)) {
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

                    ticketRef.collection("messages").add(
                        mapOf(
                            "senderId" to uidFinal,
                            "senderName" to senderName,
                            "text" to text,
                            "message" to text,
                            "timestamp" to now,
                            "sessionId" to sessionId,
                            "isAdmin" to isAdminView,
                            "read" to false
                        )
                    ).await()

                    if (!isAdminView) {
                        val ticketData = mutableMapOf<String, Any>(
                            "ticketId" to ticketId,
                            "userId" to uidFinal,
                            "userName" to senderName,
                            "isGuest" to (currentUser?.isAnonymous == true),
                            "authProvider" to if (currentUser?.isAnonymous == true) "anonymous" else "email",
                            "lastMessage" to text,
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
                        AdminNotificationHelper.sendAdminPush(senderName, text)
                    } else {
                        ticketRef.set(
                            mapOf("lastMessage" to text, "updatedAt" to now),
                            SetOptions.merge()
                        ).await()
                        AdminNotificationHelper.sendUserPush(ticketId, text)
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
                                    "💳 CLABE: 646180157404282199 (Banco: Nubank). Nota: Regístrate con correo electrónico y colócalo en el concepto para validar tu pago."
                                } else option
                                sendMessage(textToSend)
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
            if (userQuickOptions.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    userQuickOptions.forEach { option ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    sendMessage(option)
                                    userQuickOptions = emptyList()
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
                        text = if (isAdminView) "Selecciona un ticket arriba para ver la conversación." else "¡Hola! Escribe un mensaje o selecciona una opción rápida para comenzar tu reporte con Soporte CFilm.",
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
                        val mine = message.isAdmin == isAdminView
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
                                color = if (mine) MaterialTheme.colorScheme.primary else Color(0xFF26262E),
                                border = if (mine) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                                modifier = Modifier.widthIn(max = 280.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = message.text,
                                        color = if (mine) Color.Black else Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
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
                onClick = { sendMessage(input) },
                enabled = input.isNotBlank() && !sending && !(isAdminView && chatClosed),
                modifier = Modifier
                    .size(48.dp)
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
}

@Composable
fun SupportIconWithBadge(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    var unreadCount by remember { mutableStateOf(0) }
    val email = auth.currentUser?.email
    val isAdmin = AdminNotificationHelper.isUserAdmin(email)
    val uid = auth.currentUser?.uid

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
        } else if (uid != null) {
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
        } else {
            onDispose { }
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
