package com.yapevoz.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Face3
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yapevoz.app.cloud.CloudSyncManager
import com.yapevoz.app.cloud.DeviceRole
import com.yapevoz.app.data.PaymentSource
import com.yapevoz.app.data.YapePayment
import com.yapevoz.app.data.YapeRepository
import com.yapevoz.app.service.YapeKeepAliveService
import com.yapevoz.app.tts.VoiceGender
import com.yapevoz.app.tts.VoicePreset
import com.yapevoz.app.tts.YapeVoiceAnnouncer
import com.yapevoz.app.update.AppUpdateChecker
import com.yapevoz.app.update.AppUpdateInfo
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

private enum class SummaryPeriod(val tabLabel: String, val heading: String, val suffix: String) {
    TODAY("Hoy", "Total recaudado hoy", "hoy"),
    MONTH("Mes", "Total recaudado este mes", "este mes"),
    YEAR("Año", "Total recaudado este año", "este año")
}

private enum class HistoryFilter(val label: String) {
    TODAY("Hoy"),
    MONTH("Mes"),
    YEAR("Año"),
    ALL("Todos")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YapeVozScreen(
    repository: YapeRepository,
    voiceAnnouncer: YapeVoiceAnnouncer,
    cloudSyncManager: CloudSyncManager
) {
    val context = LocalContext.current
    val payments by repository.payments.collectAsStateWithLifecycle()
    val isVoiceEnabled by repository.isVoiceEnabled.collectAsStateWithLifecycle()
    val isPlinEnabled by repository.isPlinEnabled.collectAsStateWithLifecycle()
    val isBackgroundModeEnabled by repository.isBackgroundModeEnabled.collectAsStateWithLifecycle()
    val selectedVoicePreset by repository.selectedVoicePreset.collectAsStateWithLifecycle()
    val cloudState by cloudSyncManager.state.collectAsStateWithLifecycle()
    val isListenerConnected by repository.isListenerConnected.collectAsStateWithLifecycle()
    val lastNotificationDiagnostic by repository.lastNotificationDiagnostic.collectAsStateWithLifecycle()
    val selectedGoogleAccount by repository.googleBackupAccount.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember {
        mutableStateOf(NotificationPermissionUtils.isNotificationListenerEnabled(context))
    }
    var selectedSummaryPeriod by remember { mutableStateOf(SummaryPeriod.TODAY) }
    var selectedFilter by remember { mutableStateOf(HistoryFilter.TODAY) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showDisclosureDialog by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showPostUpdateReminder by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            repository.setBackgroundModeEnabled(true)
            YapeKeepAliveService.start(context)
        }
    }

    LaunchedEffect(Unit) {
        val currentVersionCode = AppUpdateChecker.getCurrentVersionCode(context)
        val lastSeenVersionCode = repository.getLastSeenVersionCode()
        if (lastSeenVersionCode == 0L && currentVersionCode > 0L) {
            if (hasNotificationPermission || payments.isNotEmpty()) {
                showPostUpdateReminder = true
            } else {
                repository.setLastSeenVersionCode(currentVersionCode)
            }
        } else if (lastSeenVersionCode > 0L && currentVersionCode > lastSeenVersionCode) {
            showPostUpdateReminder = true
        }
        availableUpdate = AppUpdateChecker.checkForUpdate(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasNotificationPermission = NotificationPermissionUtils.isNotificationListenerEnabled(context)
        if (hasNotificationPermission) {
            NotificationPermissionUtils.requestListenerRebind(context)
        }
        repository.refresh()
        if (repository.isBackgroundModeEnabled.value) {
            YapeKeepAliveService.start(context)
        }
    }

    val startOfTodayMillis = remember(payments.size) { getStartOfTodayMillis() }
    val startOfMonthMillis = remember(payments.size) { getStartOfMonthMillis() }
    val startOfYearMillis = remember(payments.size) { getStartOfYearMillis() }

    val todayPayments = remember(payments, startOfTodayMillis) {
        payments.filter { it.timestampMillis >= startOfTodayMillis }
    }
    val monthPayments = remember(payments, startOfMonthMillis) {
        payments.filter { it.timestampMillis >= startOfMonthMillis }
    }
    val yearPayments = remember(payments, startOfYearMillis) {
        payments.filter { it.timestampMillis >= startOfYearMillis }
    }

    val summaryPayments = when (selectedSummaryPeriod) {
        SummaryPeriod.TODAY -> todayPayments
        SummaryPeriod.MONTH -> monthPayments
        SummaryPeriod.YEAR -> yearPayments
    }
    val summaryTotalCents = remember(summaryPayments) {
        summaryPayments.sumOf { it.amountCents }
    }
    val summaryYapeCount = remember(summaryPayments) {
        summaryPayments.count { it.source == PaymentSource.YAPE }
    }
    val summaryPlinCount = remember(summaryPayments) {
        summaryPayments.count { it.source == PaymentSource.PLIN }
    }

    val displayedPayments = when (selectedFilter) {
        HistoryFilter.TODAY -> todayPayments
        HistoryFilter.MONTH -> monthPayments
        HistoryFilter.YEAR -> yearPayments
        HistoryFilter.ALL -> payments
    }

    Scaffold(
        containerColor = SurfaceLight,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Ya Cobré",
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
            if (!hasNotificationPermission && cloudState.role != DeviceRole.EMPLOYEE) {
                item(key = "permission_banner") {
                    PermissionRequiredCard(
                        onRequestPermission = { showDisclosureDialog = true }
                    )
                }
            }

            item(key = "summary_card") {
                PeriodSummaryCard(
                    selectedPeriod = selectedSummaryPeriod,
                    onSelectPeriod = { period ->
                        selectedSummaryPeriod = period
                        selectedFilter = when (period) {
                            SummaryPeriod.TODAY -> HistoryFilter.TODAY
                            SummaryPeriod.MONTH -> HistoryFilter.MONTH
                            SummaryPeriod.YEAR -> HistoryFilter.YEAR
                        }
                    },
                    totalCents = summaryTotalCents,
                    totalCount = summaryPayments.size,
                    yapeCount = summaryYapeCount,
                    plinCount = summaryPlinCount,
                    isVoiceEnabled = isVoiceEnabled,
                    selectedVoicePreset = selectedVoicePreset,
                    onToggleVoice = { repository.setVoiceEnabled(it) },
                    onTestVoice = {
                        voiceAnnouncer.previewPreset(selectedVoicePreset)
                    }
                )
            }

            item(key = "cloud_sync_card") {
                CloudSyncCard(
                    cloudState = cloudState,
                    onActivateOwner = { name -> cloudSyncManager.activateOwnerMode(name) },
                    onJoinEmployee = { code -> cloudSyncManager.joinAsEmployee(code) },
                    onBackupNow = { cloudSyncManager.backupNow() },
                    onRestoreNow = { cloudSyncManager.restoreFromCloud() },
                    onSendTestToEmployees = { cloudSyncManager.sendTestPaymentToEmployees() },
                    onDisconnect = { cloudSyncManager.disconnect() }
                )
            }

            item(key = "google_backup_card") {
                GoogleBackupCard(
                    repository = repository,
                    selectedGoogleAccount = selectedGoogleAccount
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

            item(key = "cobro_options_card") {
                CobroOptionsCard(
                    isPlinEnabled = isPlinEnabled,
                    onTogglePlin = { repository.setPlinEnabled(it) },
                    isBackgroundModeEnabled = isBackgroundModeEnabled,
                    onToggleBackgroundMode = { enable ->
                        if (enable) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                repository.setBackgroundModeEnabled(true)
                                YapeKeepAliveService.start(context)
                            }
                        } else {
                            repository.setBackgroundModeEnabled(false)
                            YapeKeepAliveService.stop(context)
                        }
                    },
                    onOpenBatterySettings = {
                        NotificationPermissionUtils.openBatteryOptimizationSettings(context)
                    },
                    isListenerConnected = isListenerConnected,
                    lastNotificationDiagnostic = lastNotificationDiagnostic,
                    onOpenNotificationSettings = {
                        NotificationPermissionUtils.openNotificationListenerSettings(context)
                    }
                )
            }

            item(key = "history_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Historial de pagos",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val counts = mapOf(
                            HistoryFilter.TODAY to todayPayments.size,
                            HistoryFilter.MONTH to monthPayments.size,
                            HistoryFilter.YEAR to yearPayments.size,
                            HistoryFilter.ALL to payments.size
                        )
                        HistoryFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text("${filter.label} (${counts[filter] ?: 0})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = YapePurple,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }

            if (displayedPayments.isEmpty()) {
                item(key = "empty_state") {
                    EmptyHistoryCard(filter = selectedFilter)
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
                                preset = selectedVoicePreset,
                                source = payment.source
                            )
                        }
                    )
                }
            }

            item(key = "legal_footer") {
                LegalPrivacyFooter(
                    onOpenPrivacyPolicy = {
                        NotificationPermissionUtils.openPrivacyPolicy(context)
                    }
                )
            }
        }
    }

    // Prominent Disclosure required by Google Play before opening Notification Listener Settings
    if (showDisclosureDialog) {
        AlertDialog(
            onDismissRequest = { showDisclosureDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = YapePurple
                )
            },
            title = { Text("Permiso de Acceso a Notificaciones") },
            text = {
                Text(
                    "Para anunciar tus pagos en voz alta, Ya Cobré necesita permiso de Acceso a Notificaciones.\n\n" +
                        "• Solo lee notificaciones de pagos recibidos de Yape y Plin.\n" +
                        "• Todos los datos permanecen 100% locales en tu dispositivo (no se envían a internet).\n" +
                        "• Ya Cobré es una app independiente, no afiliada a Yape/BCP ni a Plin."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisclosureDialog = false
                        NotificationPermissionUtils.openNotificationListenerSettings(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YapePurple)
                ) {
                    Text("Continuar a Ajustes")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisclosureDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Limpiar historial") },
            text = { Text("¿Seguro que deseas borrar todos los pagos registrados en la app? Esto no afecta tu cuenta de Yape ni de Plin.") },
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

    availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = YapePurple
                )
            },
            title = { Text("Nueva actualización disponible (v${update.versionName})") },
            text = {
                val notesBlock = if (update.notes.isNotBlank()) "${update.notes}\n\n" else ""
                Text(
                    "${notesBlock}Recuerda: después de actualizar la app, revisa en \"Opciones de cobro y segundo plano\" que Lector de notificaciones diga \"Conectado ✓\"."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val url = update.apkUrl
                        availableUpdate = null
                        AppUpdateChecker.openUpdateUrl(context, url)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YapePurple)
                ) {
                    Text("Actualizar ahora")
                }
            },
            dismissButton = {
                TextButton(onClick = { availableUpdate = null }) {
                    Text("Ahora no")
                }
            }
        )
    }

    if (showPostUpdateReminder) {
        val markVersionSeen = {
            repository.setLastSeenVersionCode(AppUpdateChecker.getCurrentVersionCode(context))
            showPostUpdateReminder = false
        }
        AlertDialog(
            onDismissRequest = { markVersionSeen() },
            icon = {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = if (isListenerConnected) YapeMint else WarningAmberText
                )
            },
            title = { Text("App actualizada — Revisa notificaciones") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Cada vez que actualices Ya Cobré, verifica que el lector de notificaciones siga conectado para que los pagos de Yape y Plin se sigan anunciando por voz."
                    )
                    Text(
                        text = if (isListenerConnected) {
                            "Estado actual: Lector de notificaciones Conectado ✓"
                        } else {
                            "Estado actual: Lector de notificaciones Desconectado. Toca \"Ir a Acceso a notificaciones\", apaga y vuelve a encender Ya Cobré."
                        },
                        fontWeight = FontWeight.Bold,
                        color = if (isListenerConnected) YapeMint else WarningAmberText
                    )
                }
            },
            confirmButton = {
                if (!isListenerConnected) {
                    Button(
                        onClick = {
                            NotificationPermissionUtils.openNotificationListenerSettings(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = YapePurple)
                    ) {
                        Text("Ir a Acceso a notificaciones")
                    }
                } else {
                    Button(
                        onClick = { markVersionSeen() },
                        colors = ButtonDefaults.buttonColors(containerColor = YapePurple)
                    ) {
                        Text("Entendido")
                    }
                }
            },
            dismissButton = {
                if (!isListenerConnected) {
                    TextButton(onClick = { markVersionSeen() }) {
                        Text("Entendido")
                    }
                }
            }
        )
    }
}

@Composable
private fun PeriodSummaryCard(
    selectedPeriod: SummaryPeriod,
    onSelectPeriod: (SummaryPeriod) -> Unit,
    totalCents: Long,
    totalCount: Int,
    yapeCount: Int,
    plinCount: Int,
    isVoiceEnabled: Boolean,
    selectedVoicePreset: VoicePreset,
    onToggleVoice: (Boolean) -> Unit,
    onTestVoice: () -> Unit
) {
    val formattedTotal = String.format(Locale.US, "S/ %.2f", totalCents / 100.0)
    val countLabel = when {
        totalCount == 0 -> "Sin pagos registrados ${selectedPeriod.suffix}"
        yapeCount > 0 && plinCount > 0 -> "$totalCount pagos ${selectedPeriod.suffix} ($yapeCount Yape · $plinCount Plin)"
        totalCount == 1 -> "1 pago recibido ${selectedPeriod.suffix}"
        else -> "$totalCount pagos recibidos ${selectedPeriod.suffix}"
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
                // Daily / Monthly / Yearly selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SummaryPeriod.entries.forEach { period ->
                        val isSelected = period == selectedPeriod
                        Surface(
                            onClick = { onSelectPeriod(period) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (isSelected) Color.White else Color.Transparent,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 7.dp)
                            ) {
                                Text(
                                    text = period.tabLabel,
                                    color = if (isSelected) YapePurple else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = selectedPeriod.heading,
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
private fun CobroOptionsCard(
    isPlinEnabled: Boolean,
    onTogglePlin: (Boolean) -> Unit,
    isBackgroundModeEnabled: Boolean,
    onToggleBackgroundMode: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit,
    isListenerConnected: Boolean,
    lastNotificationDiagnostic: String,
    onOpenNotificationSettings: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Opciones de cobro y segundo plano",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Anunciar pagos de Plin",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Interbank, BBVA, Scotiabank y BanBif",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = isPlinEnabled,
                    onCheckedChange = onTogglePlin,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = YapeMint
                    )
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = Color(0xFFEEEAF2)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Modo siempre activo",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Evita que Android cierre la app con la pantalla apagada",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = isBackgroundModeEnabled,
                    onCheckedChange = onToggleBackgroundMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = YapePurple
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onOpenBatterySettings,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFDCD3E3)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.BatteryChargingFull,
                    contentDescription = null,
                    tint = YapePurple,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Configurar sin restricción de batería",
                    color = YapePurple,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = Color(0xFFEEEAF2))
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isListenerConnected) {
                        "Lector de notificaciones: Conectado ✓"
                    } else {
                        "Lector de notificaciones: Desconectado"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isListenerConnected) YapeMint else WarningAmberText
                )
                if (!isListenerConnected) {
                    TextButton(onClick = onOpenNotificationSettings) {
                        Text("Reactivar", color = YapePurple, fontSize = 12.sp)
                    }
                }
            }

            if (lastNotificationDiagnostic.isNotBlank()) {
                Text(
                    text = "Última notificación vista: $lastNotificationDiagnostic",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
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
private fun PermissionRequiredCard(onRequestPermission: () -> Unit) {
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
                text = "Para leer automáticamente cuando te yapean o plinean, activa \"Ya Cobré\" en Acceso a notificaciones.",
                color = WarningAmberText,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onRequestPermission,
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

    val isPlin = payment.source == PaymentSource.PLIN
    val badgeBg = if (isPlin) Color(0xFFE0F7FA) else Color(0xFFF3E5F5)
    val badgeText = if (isPlin) Color(0xFF007B8A) else YapePurple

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
                    .background(if (isPlin) Color(0xFFE0F7FA) else YapeMintSoft),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    color = if (isPlin) Color(0xFF007B8A) else YapePurple,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = payment.senderName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(badgeBg)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = payment.source.label,
                            color = badgeText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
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
private fun EmptyHistoryCard(filter: HistoryFilter) {
    val title = when (filter) {
        HistoryFilter.TODAY -> "Aún no recibes pagos hoy"
        HistoryFilter.MONTH -> "Aún no hay pagos registrados este mes"
        HistoryFilter.YEAR -> "Aún no hay pagos registrados este año"
        HistoryFilter.ALL -> "Todavía no hay pagos registrados"
    }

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
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Cuando recibas un Yape o Plin, la app lo anunciará en voz alta y aparecerá aquí automáticamente.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun LegalPrivacyFooter(onOpenPrivacyPolicy: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "App independiente · No afiliada a Yape/BCP ni a Plin",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            fontSize = 11.sp
        )
        TextButton(onClick = onOpenPrivacyPolicy) {
            Icon(
                imageVector = Icons.Default.Policy,
                contentDescription = null,
                tint = YapePurple,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Política de privacidad",
                color = YapePurple,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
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

private fun getStartOfMonthMillis(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private fun getStartOfYearMillis(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.MONTH, Calendar.JANUARY)
    cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}
