package com.cfilm.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class VipPlan(
    val name: String,
    val description: String,
    val price: String
)

@Composable
fun PremiumBenefitsDialog(
    onDismiss: () -> Unit,
    onRequestPaymentMethods: (() -> Unit)? = null
) {
    val goldColor = Color(0xFFFFD700)
    val goldOrange = Color(0xFFFFA000)
    var selectedPlanIndex by remember { mutableIntStateOf(0) }

    val plans = listOf(
        VipPlan("Plan Mensual", "1 mes de acceso completo VIP", "$20 MXN"),
        VipPlan("Plan Bimestral", "2 meses de acceso completo VIP", "$40 MXN"),
        VipPlan("Plan Trimestral", "3 meses de acceso completo VIP", "$60 MXN")
    )

    val benefits = listOf(
        "Cero anuncios ni pausas publicitarias",
        "Descargas ilimitadas de películas y series",
        "Soporte prioritario 24/7 en el chat"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight()
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF141414),
            border = BorderStroke(
                1.5.dp,
                Brush.linearGradient(listOf(goldColor, goldOrange, Color.Red))
            )
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // Botón Cerrar (X) arriba a la derecha
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cerrar",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Icono de estrella superior compacto
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        color = goldColor.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, goldColor.copy(alpha = 0.3f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                modifier = Modifier.size(26.dp),
                                tint = goldColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "CFilm VIP / Premium",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Elige tu plan y solicita los métodos de pago en el chat",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                    )

                    // Lista de Beneficios compacta
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        benefits.forEach { benefit ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                  imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = goldColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = benefit,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Tarjetas de Planes compactas
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        plans.forEachIndexed { index, plan ->
                            val isSelected = index == selectedPlanIndex
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { selectedPlanIndex = index },
                                color = if (isSelected) Color(0xFF1E1E1E) else Color(0xFF181818),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    if (isSelected) 1.5.dp else 1.dp,
                                    if (isSelected) goldColor else Color(0xFF333333)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = plan.name,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = plan.description,
                                            color = Color.Gray,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(top = 1.dp)
                                        )
                                    }
                                    Text(
                                        text = plan.price,
                                        color = goldColor,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Botón "SOLICITAR MÉTODOS DE PAGO EN EL CHAT"
                    Button(
                        onClick = {
                            onDismiss()
                            onRequestPaymentMethods?.invoke()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = goldColor,
                            contentColor = Color.Black
                        )
                    ) {
                        Text(
                            text = "SOLICITAR MÉTODOS DE PAGO EN EL CHAT",
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            letterSpacing = 0.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
