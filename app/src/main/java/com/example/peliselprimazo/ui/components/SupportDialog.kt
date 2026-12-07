package com.cfilm.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    val sessionId: Long = 0L
)

data class SupportMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val timestamp: Long = 0L,
    val isAdmin: Boolean = false
)

@Composable
fun SupportDialog(
    onDismiss: () -> Unit
) {
    val auth = remember { FirebaseAuth.getInstance() }
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            try {
                auth.signInAnonymously().await()
                uid = auth.currentUser?.uid
            } catch (e: Exception) {
                authError = "No se pudo iniciar sesión de invitado: ${e.message}"
            }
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
            color = Color(0xFF141414),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.SupportAgent,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Soporte CFilm",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                when {
                    authError != null -> Text(authError!!, color = Color(0xFFFF5252), fontSize = 13.sp)
                    uid == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    AdminNotificationHelper.isUserAdmin(auth.currentUser?.email) -> AdminInboxView()
                    else -> ChatConversationView(ticketId = uid!!, isAdminView = false)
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
            .addSnapshotListener { snapshots, _ ->
                if (snapshots != null) {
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
                            sessionId = doc.getLong("sessionId") ?: 0L
                        )
                    }.sortedByDescending { it.updatedAt }
                }
            }
        onDispose { registration.remove() }
    }

    val current = selected
    if (current != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
        ChatConversationView(ticketId = current.ticketId, isAdminView = true)
    } else if (tickets.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No hay mensajes de soporte todavía.", color = Color.Gray)
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(tickets) { ticket ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selected = ticket }
                        .padding(vertical = 10.dp)
                ) {
                    Text(
                        text = ticket.userName.ifBlank { if (ticket.isGuest) "Invitado" else "Usuario" },
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = listOf(
                            ticket.userEmail.ifBlank { "Sin correo" },
                            ticket.authProvider.ifBlank { if (ticket.isGuest) "anonymous" else "email" },
                            "ID: ${ticket.userId.take(8)}"
                        ).joinToString(" · "),
                        color = Color.Gray,
                        fontSize = 11.sp
                    )
                    Text(
                        text = when {
                            ticket.status == "closed" -> "Cerrado por admin"
                            ticket.expiresAt in 1..System.currentTimeMillis() -> "Vencido (24 h)"
                            ticket.expiresAt > 0L -> "Abierto · vence en ${((ticket.expiresAt - System.currentTimeMillis()) / 3600000L).coerceAtLeast(0L)} h"
                            else -> "Abierto"
                        },
                        color = Color(0xFF1D91C1),
                        fontSize = 11.sp
                    )
                    if (ticket.lastMessage.isNotBlank()) {
                        Text(ticket.lastMessage, color = Color.LightGray, fontSize = 13.sp, maxLines = 2)
                    }
                }
                HorizontalDivider(color = Color(0xFF2A2A2A))
            }
        }
    }
}

@Composable
private fun ChatConversationView(ticketId: String, isAdminView: Boolean) {
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    val scope = rememberCoroutineScope()
    var messages by remember(ticketId) { mutableStateOf<List<SupportMessage>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var ticketStatus by remember(ticketId) { mutableStateOf("open") }
    var ticketExpiresAt by remember(ticketId) { mutableStateOf(0L) }
    var ticketSessionId by remember(ticketId) { mutableStateOf(0L) }
    val chatClosed = ticketStatus == "closed" ||
        (ticketExpiresAt in 1..System.currentTimeMillis())

    DisposableEffect(ticketId) {
        val registration = firestore.collection("support_tickets").document(ticketId)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null && snapshot.exists()) {
                    ticketStatus = snapshot.getString("status") ?: "open"
                    ticketExpiresAt = snapshot.getLong("expiresAt") ?: 0L
                    ticketSessionId = snapshot.getLong("sessionId") ?: 0L
                }
            }
        onDispose { registration.remove() }
    }

    DisposableEffect(ticketId) {
        val registration = firestore.collection("support_tickets")
            .document(ticketId)
            .collection("messages")
            .addSnapshotListener { snapshots, _ ->
                if (snapshots != null) {
                    messages = snapshots.documents.map { doc ->
                        SupportMessage(
                            id = doc.id,
                            senderId = doc.getString("senderId") ?: "",
                            senderName = doc.getString("senderName") ?: "",
                            text = doc.getString("text") ?: doc.getString("message") ?: "",
                            timestamp = doc.getLong("timestamp") ?: 0L,
                            isAdmin = doc.getBoolean("isAdmin") ?: false
                        )
                    }.sortedBy { it.timestamp }
                }
                if (ticketSessionId > 0L) {
                    messages = messages.filter { it.timestamp >= ticketSessionId }
                }
            }
        onDispose { registration.remove() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (chatClosed) {
            Text(
                text = if (ticketStatus == "closed") {
                    if (isAdminView) "Chat cerrado." else "Este chat fue cerrado. Escribe para abrir uno nuevo."
                } else {
                    if (isAdminView) "Chat vencido (24 horas)." else "Este chat venció a las 24 horas. Escribe para abrir uno nuevo."
                },
                color = Color(0xFFFFB74D),
                fontSize = 12.sp
            )
        } else if (ticketExpiresAt > 0L) {
            Text(
                text = "Chat abierto · vence en ${((ticketExpiresAt - System.currentTimeMillis()) / 3600000L).coerceAtLeast(0L)} h",
                color = Color.Gray,
                fontSize = 12.sp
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
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(messages) { message ->
                val mine = message.isAdmin == isAdminView
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.82f)
                            .background(
                                if (mine) Color(0xFF1D91C1) else Color(0xFF262626),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(10.dp)
                    ) {
                        Text(message.text, color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }

        if (error != null) {
            Text(error!!, color = Color(0xFFFF5252), fontSize = 12.sp)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Escribe tu mensaje...", color = Color.Gray) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color(0xFF333333)
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                enabled = input.isNotBlank() && !sending && !(isAdminView && chatClosed),
                onClick = {
                    val text = input.trim()
                    scope.launch {
                        sending = true
                        error = null
                        try {
                            if (auth.currentUser == null) {
                                auth.signInAnonymously().await()
                            }
                            val user = auth.currentUser
                                ?: throw IllegalStateException("Sin sesión de Firebase")
                            val now = System.currentTimeMillis()
                            val senderName = when {
                                isAdminView -> "Soporte CFilm"
                                user.isAnonymous -> user.displayName ?: "Invitado"
                                else -> user.displayName ?: "Usuario"
                            }
                            val ticketRef = firestore.collection("support_tickets").document(ticketId)
                            val existingBefore = if (isAdminView) null else ticketRef.get().await()
                            val previousStatus = existingBefore?.getString("status") ?: "open"
                            val previousExpiresAt = existingBefore?.getLong("expiresAt") ?: 0L
                            val startNewSession = !isAdminView && (
                                existingBefore?.exists() != true ||
                                    previousStatus == "closed" ||
                                    previousExpiresAt in 1..now
                                )
                            val sessionId = if (startNewSession) now
                                else existingBefore?.getLong("sessionId") ?: existingBefore?.getLong("createdAt") ?: now

                            ticketRef.collection("messages").add(
                                mapOf(
                                    "senderId" to user.uid,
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
                                val existing = existingBefore ?: ticketRef.get().await()
                                val ticketData = mutableMapOf<String, Any>(
                                    "ticketId" to ticketId,
                                    "userId" to user.uid,
                                    "userName" to senderName,
                                    "isGuest" to user.isAnonymous,
                                    "authProvider" to if (user.isAnonymous) "anonymous" else "email",
                                    "lastMessage" to text,
                                    "updatedAt" to now,
                                    "status" to "open",
                                    "read" to false
                                )
                                val email = user.email?.trim().orEmpty()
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
                                } else if ((existing.getLong("expiresAt") ?: 0L) == 0L) {
                                    val created = existing.getLong("createdAt") ?: now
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
                            }
                            input = ""
                        } catch (e: Exception) {
                            error = "No se pudo enviar: ${e.message}"
                        } finally {
                            sending = false
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Send, contentDescription = "Enviar", tint = Color.White)
            }
        }
    }
}
