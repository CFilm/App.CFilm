package com.cfilm.app.ui.screens.detail.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cfilm.app.domain.model.Movie

@Composable
fun HeaderSection(movie: Movie, isServerOnline: Boolean, onPlayClick: () -> Unit) {
    val isUpcoming = movie.serverLinks.isEmpty()
    var isFocused by remember { mutableStateOf(false) }

    Box(modifier = Modifier.height(300.dp).fillMaxWidth()) {
        AsyncImage(
            model = movie.backdropUrl ?: movie.posterUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black), startY = 300f)))
        
        if (isUpcoming) {
            Surface(
                onClick = onPlayClick,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .onFocusChanged { isFocused = it.isFocused },
                shape = RoundedCornerShape(20.dp),
                color = if (isFocused) MaterialTheme.colorScheme.primary else Color(0xFF222222).copy(alpha = 0.95f),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "⏳ PRÓXIMAMENTE",
                        color = if (isFocused) Color.Black else Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                }
            }
        } else {
            Surface(
                onClick = onPlayClick,
                modifier = Modifier
                    .size(if (isFocused) 76.dp else 64.dp)
                    .align(Alignment.Center)
                    .onFocusChanged { isFocused = it.isFocused },
                shape = CircleShape,
                color = if (isFocused) Color.White else MaterialTheme.colorScheme.primary,
                border = if (isFocused) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
                tonalElevation = 12.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Reproducir",
                        modifier = Modifier.size(if (isFocused) 48.dp else 40.dp),
                        tint = if (isFocused) MaterialTheme.colorScheme.primary else Color.Black
                    )
                }
            }
        }
    }
}

@Composable
fun UserActionRow(
    isFavorito: Boolean,
    isViendo: Boolean,
    isTerminado: Boolean,
    isVerDespues: Boolean,
    onFavoritoToggle: () -> Unit,
    onViendoToggle: () -> Unit,
    onTerminadoToggle: () -> Unit,
    onVerDespuesToggle: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        DetailActionButton(
            icon = if (isFavorito) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, 
            label = "Favoritos", 
            selected = isFavorito, 
            selectedColor = Color(0xFFE50914),
            onClick = onFavoritoToggle
        )
        DetailActionButton(
            icon = Icons.Rounded.PlayCircle, 
            label = "Viendo", 
            selected = isViendo, 
            selectedColor = Color(0xFF2196F3),
            onClick = onViendoToggle
        )
        DetailActionButton(
            icon = Icons.Rounded.CheckCircle, 
            label = "Terminados", 
            selected = isTerminado, 
            selectedColor = Color(0xFF4CAF50),
            onClick = onTerminadoToggle
        )
        DetailActionButton(
            icon = if (isVerDespues) Icons.Rounded.WatchLater else Icons.Outlined.WatchLater, 
            label = "Ver Después", 
            selected = isVerDespues, 
            selectedColor = Color(0xFFFF9800),
            onClick = onVerDespuesToggle
        )
    }
}

@Composable
fun DetailActionButton(
    icon: ImageVector, 
    label: String, 
    selected: Boolean, 
    selectedColor: Color = Color.White,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(12.dp)),
        color = if (isFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Transparent,
        border = if (isFocused) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) selectedColor else Color.White,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(text = label, color = if (selected) Color.White else Color.Gray, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        }
    }
}
