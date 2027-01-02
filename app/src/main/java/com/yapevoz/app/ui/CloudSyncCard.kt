package com.yapevoz.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yapevoz.app.cloud.CloudSyncState
import com.yapevoz.app.cloud.DeviceRole
import com.yapevoz.app.ui.theme.CardWhite
import com.yapevoz.app.ui.theme.SurfaceLight
import com.yapevoz.app.ui.theme.TextPrimary
import com.yapevoz.app.ui.theme.TextSecondary
import com.yapevoz.app.ui.theme.YapeMint
import com.yapevoz.app.ui.theme.YapeMintSoft
import com.yapevoz.app.ui.theme.YapePurple

@Composable
fun CloudSyncCard(
    cloudState: CloudSyncState,
    onActivateOwner: (String) -> Unit,
    onJoinEmployee: (String) -> Unit,
    onBackupNow: () -> Unit,
    onRestoreNow: () -> Unit,
    onSendTestToEmployees: () -> Unit,
    onDisconnect: () -> Unit
) {
    val context = LocalContext.current
    var showOwnerDialog by remember { mutableStateOf(false) }
    var showEmployeeDialog by remember { mutableStateOf(false) }
    var businessNameInput by remember { mutableStateOf(cloudState.businessName) }
    var businessCodeInput by remember { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Devices,
                        contentDescription = null,
                        tint = YapePurple,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Modo Empleados y Nube",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                val pillBg = when (cloudState.role) {
                    DeviceRole.SOLO -> SurfaceLight
                    DeviceRole.OWNER -> Color(0xFFF3E5F5)
                    DeviceRole.EMPLOYEE -> YapeMintSoft
                }
                val pillText = when (cloudState.role) {
                    DeviceRole.SOLO -> "Local"
                    DeviceRole.OWNER -> "Dueño"
                    DeviceRole.EMPLOYEE -> "Empleado"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pillBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = pillText,
                        color = if (cloudState.role == DeviceRole.EMPLOYEE) YapeMint else YapePurple,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            when (cloudState.role) {
                DeviceRole.SOLO -> {
                    Text(
                        text = "Respalda tus pagos en la nube o haz que el celular de tu cajero anuncie en vivo los Yapes/Plins que llegan a tu cuenta.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showOwnerDialog = true },
                            enabled = !cloudState.isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = YapePurple),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Soy Dueño", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showEmployeeDialog = true },
                            enabled = !cloudState.isBusy,
                            border = BorderStroke(1.dp, YapePurple),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Soy Empleado",
                                color = YapePurple,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                DeviceRole.OWNER -> {
                    Text(
                        text = "${cloudState.businessName} · ${cloudState.connectedDevices} celular(es) vinculados",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = YapeMint
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceLight)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Código para tus empleados",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                            Text(
                                text = cloudState.businessCode,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = YapePurple,
                                letterSpacing = 1.5.sp
                            )
                        }
                        IconButton(
                            onClick = {
                                copyCodeToClipboard(context, cloudState.businessCode)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copiar código",
                                tint = YapePurple
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onBackupNow,
                            enabled = !cloudState.isBusy,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = YapePurple,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Respaldar", color = YapePurple, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onRestoreNow,
                            enabled = !cloudState.isBusy,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = YapePurple,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restaurar", color = YapePurple, fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onSendTestToEmployees,
                        enabled = !cloudState.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = YapeMint),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Probar envío a empleados (S/ 10.00)",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = onDisconnect,
                        enabled = !cloudState.isBusy
                    ) {
                        Icon(
                            imageVector = Icons.Default.LinkOff,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Desconectar modo nube", color = TextSecondary, fontSize = 12.sp)
                    }
                }

                DeviceRole.EMPLOYEE -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = YapeMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Escuchando en vivo: ${cloudState.businessName} (${cloudState.businessCode})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = YapeMint
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Cada Yape o Plin que llegue al celular del dueño se anunciará aquí en voz alta al instante.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onDisconnect,
                        enabled = !cloudState.isBusy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.LinkOff,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Salir del Modo Empleado", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }

            if (cloudState.isBusy) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = YapePurple
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sincronizando con Google Cloud...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            cloudState.statusMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = YapeMint,
                    fontWeight = FontWeight.Medium
                )
            }

            cloudState.errorMessage?.let { err ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    if (showOwnerDialog) {
        AlertDialog(
            onDismissRequest = { showOwnerDialog = false },
            title = { Text("Activar Modo Dueño") },
            text = {
                Column {
                    Text(
                        "Crearemos un código único para tu negocio. Tus pagos se respaldarán en la nube y podrás compartir el código con tus empleados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = businessNameInput,
                        onValueChange = { businessNameInput = it },
                        label = { Text("Nombre de tu negocio") },
                        placeholder = { Text("Ej. Bodega San Martín") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOwnerDialog = false
                        onActivateOwner(businessNameInput)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YapePurple)
                ) {
                    Text("Activar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOwnerDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showEmployeeDialog) {
        AlertDialog(
            onDismissRequest = { showEmployeeDialog = false },
            title = { Text("Conectar como Empleado") },
            text = {
                Column {
                    Text(
                        "Ingresa el código que te compartió el dueño del negocio para escuchar sus pagos en tiempo real.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = businessCodeInput,
                        onValueChange = { businessCodeInput = it.uppercase() },
                        label = { Text("Código del negocio") },
                        placeholder = { Text("Ej. YC7K9M2P") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEmployeeDialog = false
                        onJoinEmployee(businessCodeInput)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YapePurple)
                ) {
                    Text("Conectar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmployeeDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

private fun copyCodeToClipboard(context: Context, code: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Código Ya Cobré", code))
    Toast.makeText(context, "Código $code copiado", Toast.LENGTH_SHORT).show()
}
