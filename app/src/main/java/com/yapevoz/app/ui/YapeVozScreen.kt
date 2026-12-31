package com.yapevoz.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Face3
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yapevoz.app.data.YapePayment
import com.yapevoz.app.data.YapeRepository
import com.yapevoz.app.tts.VoiceGender
import com.yapevoz.app.tts.VoicePreset
import com.yapevoz.app.tts.YapeVoiceAnnouncer
import com.yapevoz.app.ui.theme.CardWhite
import com.yapevoz.app.ui.theme.SurfaceLight
import com.yapevoz.app.ui.theme.TextPrimary
import com.yapevoz.app.ui.theme.TextSecondary
import com.yapevoz.app.ui.theme.WarningAmberBg
import com.yapevoz.app.ui.theme.WarningAmberText
import com.yapevoz.app.ui.theme.YapeMint
import com.yapevoz.app.ui.theme.YapeMintSoft
import com.yapevoz.app.ui.theme.YapePurple
import com.yapevoz.app.ui.theme.YapePurpleDark
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class HistoryFilter {
    TODAY,
    ALL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YapeVozScreen(
    repository: YapeRepository,
    voiceAnnouncer: YapeVoiceAnnouncer
) {
    val context = LocalContext.current
    val payments by repository.payments.collectAsStateWithLifecycle()
    val isVoiceEnabled by repository.isVoiceEnabled.collectAsStateWithLifecycle()
    val selectedVoicePreset by repository.selectedVoicePreset.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember {
        mutableStateOf(NotificationPermissionUtils.isNotificationListenerEnabled(context))
    }
    var selectedFilter by remember { mutableStateOf(HistoryFilter.TODAY) }
    var showClearDialog by remember { mutableStateOf(false) }

    // Re-check permission automatically whenever the user returns from Android Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasNotificationPermission = NotificationPermissionUtils.isNotificationListenerEnabled(context)
        repository.refresh()
    }

    val startOfTodayMillis = remember(payments.size) { getStartOfTodayMillis() }
    val todayPayments = remember(payments, startOfTodayMillis) {
        payments.filter { it.timestampMillis >= startOfTodayMillis }
    }
    val todayTotalCents = remember(todayPayments) {
        todayPayments.sumOf { it.amountCents }
    }
    val displayedPayments = when (selectedFilter) {
        HistoryFilter.TODAY -> todayPayments
        HistoryFilter.ALL -> payments
    }

    Scaffold(
        containerColor = SurfaceLight,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "YapeVoz",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(
                            active = hasNotificationPermission && isVoiceEnabled
                        )
                    }
                },
                actions = {
                    if (payments.isNotEmpty()) {
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Limpiar historial",
                                tint = Color.White
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = YapePurple
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!hasNotificationPermission) {
                item(key = "permission_banner") {
                    PermissionRequiredCard(
                        onOpenSettings = {
                            NotificationPermissionUtils.openNotificationListenerSettings(context)
                        }
                    )
                }
            }

            item(key = "summary_card") {
                DailySummaryCard(
                    todayTotalCents = todayTotalCents,
                    todayCount = todayPayments.size,
                    isVoiceEnabled = isVoiceEnabled,
                    selectedVoicePreset = selectedVoicePreset,
                    onToggleVoice = { repository.setVoiceEnabled(it) },
                    onTestVoice = {
                        voiceAnnouncer.previewPreset(selectedVoicePreset)
                    }
                )
            }

            item(key = "voice_selector_card") {
                VoiceSelectorCard(
                    selectedPreset = selectedVoicePreset,
                    onSelectPreset = { preset ->
                        repository.setVoicePreset(preset)
                        voiceAnnouncer.previewPreset(preset)
                    }
                )
            }

            item(key = "history_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Historial de Yapes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedFilter == HistoryFilter.TODAY,
                            onClick = { selectedFilter = HistoryFilter.TODAY },
                            label = { Text("Hoy (${todayPayments.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = YapePurple,
                                selectedLabelColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = selectedFilter == HistoryFilter.ALL,
                            onClick = { selectedFilter = HistoryFilter.ALL },
                            label = { Text("Todos (${payments.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = YapePurple,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }

            if (displayedPayments.isEmpty()) {
                item(key = "empty_state") {
                    EmptyHistoryCard(isTodayFilter = selectedFilter == HistoryFilter.TODAY)
                }
            } else {
                items(
                    items = displayedPayments,
                    key = { it.id }
                ) { payment ->
                    YapePaymentRow(
                        payment = payment,
                        isToday = payment.timestampMillis >= startOfTodayMillis,
                        onReplay = {
                            voiceAnnouncer.announceYape(
                                senderName = payment.senderName,
                                amountCents = payment.amountCents,
                                preset = selectedVoicePreset
                            )
                        }
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Limpiar historial") },
            text = { Text("¿Seguro que deseas borrar todos los Yapes registrados en la app? Esto no afecta tu cuenta de Yape.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        repository.clearHistory()
                        showClearDialog = false
                    }
                ) {
                    Text("Borrar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun VoiceSelectorCard(
    selectedPreset: VoicePreset,
    onSelectPreset: (VoicePreset) -> Unit
) {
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
                Text(
                    text = "Tipo de voz",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(YapeMintSoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = selectedPreset.displayName,
                        color = YapePurple,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Toca una opción para elegirla y escuchar una muestra",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            VoiceGenderSection(
                gender = VoiceGender.FEMALE,
                presets = VoicePreset.byGender(VoiceGender.FEMALE),
                selectedPreset = selectedPreset,
                onSelectPreset = onSelectPreset
            )

            Spacer(modifier = Modifier.height(12.dp))

            VoiceGenderSection(
                gender = VoiceGender.MALE,
                presets = VoicePreset.byGender(VoiceGender.MALE),
                selectedPreset = selectedPreset,
                onSelectPreset = onSelectPreset
            )
        }
    }
}

@Composable
private fun VoiceGenderSection(
    gender: VoiceGender,
    presets: List<VoicePreset>,
    selectedPreset: VoicePreset,
    onSelectPreset: (VoicePreset) -> Unit
) {
    val icon = if (gender == VoiceGender.FEMALE) Icons.Default.Face3 else Icons.Default.Face

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = YapePurple,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = gender.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            presets.forEach { preset ->
                val isSelected = preset == selectedPreset
                val bgColor = if (isSelected) Color(0xFFF5EBF7) else SurfaceLight
                val borderColor = if (isSelected) YapePurple else Color(0xFFE2DCE6)

                Surface(
                    onClick = { onSelectPreset(preset) },
                    shape = RoundedCornerShape(14.dp),
                    color = bgColor,
                    border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) YapePurple else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Seleccionada",
                                tint = YapePurple,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(active: Boolean) {
    val bgColor = if (active) YapeMint else Color(0x44FFFFFF)
    val label = if (active) "Activo" else "Pausado"
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun PermissionRequiredCard(onOpenSettings: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = WarningAmberBg),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.NotificationsOff,
                    contentDescription = null,
                    tint = WarningAmberText
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Falta permiso de notificaciones",
                    fontWeight = FontWeight.Bold,
                    color = WarningAmberText,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Para leer automáticamente cuando te yapean, activa \"YapeVoz\" en Acceso a notificaciones.",
                color = WarningAmberText,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(containerColor = YapePurple),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Activar permiso")
            }
        }
    }
}

@Composable
private fun DailySummaryCard(
    todayTotalCents: Long,
    todayCount: Int,
    isVoiceEnabled: Boolean,
    selectedVoicePreset: VoicePreset,
    onToggleVoice: (Boolean) -> Unit,
    onTestVoice: () -> Unit
) {
    val formattedTotal = String.format(Locale.US, "S/ %.2f", todayTotalCents / 100.0)
    val countLabel = when (todayCount) {
        0 -> "Sin yapeos registrados hoy"
        1 -> "1 yapeo recibido hoy"
        else -> "$todayCount yapeos recibidos hoy"
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(YapePurple, YapePurpleDark)
                    )
                )
                .padding(20.dp)
        ) {
            Column {
                Text(
                    text = "Total recaudado hoy",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formattedTotal,
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = countLabel,
                    color = YapeMint,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.RecordVoiceOver,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isVoiceEnabled) "Aviso por voz activado" else "Aviso por voz pausado",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Switch(
                        checked = isVoiceEnabled,
                        onCheckedChange = onToggleVoice,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = YapeMint,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.3f)
                        )
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onTestVoice,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White
                    ),
                    border = BorderStroke(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Probar voz (${selectedVoicePreset.displayName})")
                }
            }
        }
    }
}

@Composable
private fun YapePaymentRow(
    payment: YapePayment,
    isToday: Boolean,
    onReplay: () -> Unit
) {
    val initials = remember(payment.senderName) {
        payment.senderName
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "Y" }
    }
    val formattedTime = remember(payment.timestampMillis, isToday) {
        val pattern = if (isToday) "HH:mm" else "dd MMM, HH:mm"
        SimpleDateFormat(pattern, Locale("es", "PE")).format(Date(payment.timestampMillis))
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(YapeMintSoft),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    color = YapePurple,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = payment.senderName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Text(
                text = "+ ${payment.formattedCurrency()}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = YapeMint
            )

            IconButton(onClick = onReplay) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Repetir aviso por voz",
                    tint = YapePurple
                )
            }
        }
    }
}

@Composable
private fun EmptyHistoryCard(isTodayFilter: Boolean) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = YapePurple.copy(alpha = 0.4f),
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (isTodayFilter) "Aún no recibes Yapes hoy" else "Todavía no hay Yapes registrados",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Cuando alguien te yapee, la app lo anunciará en voz alta y aparecerá aquí automáticamente.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

private fun getStartOfTodayMillis(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}
