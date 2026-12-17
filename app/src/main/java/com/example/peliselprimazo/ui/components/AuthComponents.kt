package com.cfilm.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun AuthDialog(
    isLoading: Boolean,
    error: String?,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit,
    onGuestLogin: (String) -> Unit,
    onResetPassword: ((String, (Boolean, String) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var isRegisterMode by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var guestAlias by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isResetSuccess by remember { mutableStateOf<Boolean?>(null) }
    var resetFeedback by remember { mutableStateOf<String?>(null) }

    val focusManager = LocalFocusManager.current
    val primaryRed = Color(0xFFE50914)

    val actionTrigger = {
        focusManager.clearFocus()
        resetFeedback = null
        isResetSuccess = null
        if (isRegisterMode) {
            if (username.isNotBlank() && email.isNotBlank() && password.isNotBlank()) {
                onRegister(username, email, password)
            }
        } else {
            if (email.isNotBlank() && password.isNotBlank()) {
                onLogin(email, password)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF141414),
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(Color.White.copy(0.15f), Color.Transparent)))
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Selector de Pestañas (Iniciar Sesión / Registrarse)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF222222))
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val loginBg by animateColorAsState(if (!isRegisterMode) primaryRed else Color.Transparent, label = "loginBg")
                    val registerBg by animateColorAsState(if (isRegisterMode) primaryRed else Color.Transparent, label = "registerBg")

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .background(loginBg)
                            .clickable {
                                isRegisterMode = false
                                resetFeedback = null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Iniciar Sesión",
                            color = Color.White,
                            fontWeight = if (!isRegisterMode) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 14.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .background(registerBg)
                            .clickable {
                                isRegisterMode = true
                                resetFeedback = null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Registrarse",
                            color = Color.White,
                            fontWeight = if (isRegisterMode) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 14.sp
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Título y Subtítulo dinámico
                Text(
                    text = if (isRegisterMode) "Crea tu cuenta CFilm" else "¡Hola de nuevo!",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (isRegisterMode)
                        "Regístrate con tu correo para guardar todo tu progreso"
                    else
                        "Inicia sesión con tu correo para continuar viendo",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp, bottom = 24.dp)
                )

                // Campos del Formulario
                if (isRegisterMode) {
                    AuthTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = "Nombre de usuario",
                        icon = Icons.Default.Person,
                        onImeAction = actionTrigger
                    )
                    Spacer(Modifier.height(14.dp))
                }

                AuthTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = "Correo electrónico",
                    icon = Icons.Default.Email,
                    keyboardType = KeyboardType.Email,
                    onImeAction = actionTrigger
                )

                Spacer(Modifier.height(14.dp))

                AuthTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = "Contraseña",
                    icon = Icons.Default.Lock,
                    isPassword = true,
                    passwordVisible = passwordVisible,
                    onPasswordToggle = { passwordVisible = !passwordVisible },
                    onImeAction = actionTrigger
                )

                if (!isRegisterMode) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            text = "¿Olvidaste tu contraseña?",
                            color = primaryRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(enabled = !isLoading) {
                                val cleanEmail = email.trim()
                                if (cleanEmail.isNotBlank()) {
                                    if (onResetPassword != null) {
                                        resetFeedback = "Enviando enlace..."
                                        isResetSuccess = null
                                        onResetPassword.invoke(cleanEmail) { success, msg ->
                                            resetFeedback = msg
                                            isResetSuccess = success
                                        }
                                    } else {
                                        resetFeedback = "No se puede restablecer la contraseña en esta vista."
                                        isResetSuccess = false
                                    }
                                } else {
                                    resetFeedback = "Escribe tu correo arriba para restablecer la contraseña."
                                    isResetSuccess = false
                                }
                            }
                        )
                    }
                }

                if (resetFeedback != null) {
                    val textColor = when (isResetSuccess) {
                        true -> Color(0xFF4CAF50)
                        false -> MaterialTheme.colorScheme.error
                        null -> primaryRed
                    }
                    Text(
                        text = resetFeedback!!,
                        color = textColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 8.dp),
                        textAlign = TextAlign.Center
                    )
                }

                if (error != null) {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 12.dp),
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(20.dp))

                // Botón Principal de Inicio de Sesión / Registro
                val isFormValid = email.isNotBlank() && password.isNotBlank() && (!isRegisterMode || username.isNotBlank())
                Button(
                    onClick = actionTrigger,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFormValid) primaryRed else Color(0xFF333333),
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFF262626),
                        disabledContentColor = Color.Gray
                    ),
                    enabled = !isLoading && isFormValid
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 3.dp)
                    } else {
                        Text(
                            text = if (isRegisterMode) "REGISTRARSE AHORA" else "INICIAR SESIÓN",
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                            fontSize = 14.sp
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Sección o entra sin cuenta
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFF333333))
                    Text(
                        text = " o entra sin cuenta ",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFF333333))
                }

                Spacer(Modifier.height(16.dp))

                // Campo de Alias de invitado
                OutlinedTextField(
                    value = guestAlias,
                    onValueChange = { guestAlias = it },
                    label = { Text("Alias de invitado...", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = primaryRed,
                        unfocusedBorderColor = Color(0xFF333333),
                        focusedLabelColor = primaryRed,
                        unfocusedLabelColor = Color.Gray
                    )
                )

                Spacer(Modifier.height(16.dp))

                // Botón CONTINUAR COMO INVITADO (Requiere escribir un alias explícito)
                val isAliasValid = guestAlias.trim().isNotBlank()
                Button(
                    onClick = { 
                        if (isAliasValid) {
                            onGuestLogin(guestAlias.trim())
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAliasValid) primaryRed else Color(0xFF333333),
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFF262626),
                        disabledContentColor = Color.Gray
                    ),
                    enabled = !isLoading && isAliasValid
                ) {
                    Text(
                        text = "CONTINUAR COMO INVITADO",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        letterSpacing = 1.sp
                    )
                }

                if (!isAliasValid) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Escribe un alias arriba para continuar",
                        color = Color.Gray,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onPasswordToggle: (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    onImeAction: () -> Unit = {}
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 14.sp) },
        modifier = Modifier.fillMaxWidth(),
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (isPassword) {
            {
                IconButton(onClick = onPasswordToggle!!) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else null,
        visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = { onImeAction() }
        ),
        shape = RoundedCornerShape(16.dp),
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Color(0xFFE50914),
            unfocusedBorderColor = Color(0xFF333333),
            focusedLabelColor = Color(0xFFE50914),
            unfocusedLabelColor = Color.Gray,
            focusedLeadingIconColor = Color(0xFFE50914),
            unfocusedLeadingIconColor = Color.Gray
        )
    )
}
