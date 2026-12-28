package com.finanzaspersonales.presentation

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finanzaspersonales.data.reminders.PaymentNotifications
import com.finanzaspersonales.domain.model.ReminderSettings
import java.time.LocalTime
import java.time.format.DateTimeFormatter

internal enum class NotificationAction { PROCEED, REQUEST, EXPLAIN, SETTINGS }

internal fun notificationAction(
    allowed: Boolean, needsPermission: Boolean, explain: Boolean, denied: Boolean
) = when {
    allowed -> NotificationAction.PROCEED
    !needsPermission -> NotificationAction.SETTINGS
    explain -> NotificationAction.EXPLAIN
    denied -> NotificationAction.SETTINGS
    else -> NotificationAction.REQUEST
}

@Composable
internal fun ReminderSection(vm: FinanceViewModel) {
    val state by vm.reminderSettings.collectAsStateWithLifecycle()
    val config = state ?: return
    val context = LocalContext.current
    val notifications = vm.notifications
    var allowed by remember { mutableStateOf(notifications.allowed()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var rationale by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var testOnly by rememberSaveable { mutableStateOf(false) }
    val permission = Manifest.permission.POST_NOTIFICATIONS

    LifecycleResumeEffect(Unit) {
        allowed = notifications.allowed()
        if (allowed) denied = false
        onPauseOrDispose { }
    }

    fun proceed() {
        if (testOnly) vm.testReminder() else vm.refreshReminders(config.copy(enabled = true))
    }

    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted && notifications.allowed()
        denied = !allowed
        if (allowed) proceed()
    }

    fun start(test: Boolean) {
        testOnly = test
        notifications.createChannel()
        allowed = notifications.allowed()
        val needsPermission = Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(permission) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val explain = needsPermission && context is Activity &&
            ActivityCompat.shouldShowRequestPermissionRationale(context, permission)
        when (notificationAction(allowed, needsPermission, explain, denied)) {
            NotificationAction.PROCEED -> proceed()
            NotificationAction.EXPLAIN -> rationale = true
            NotificationAction.REQUEST -> request.launch(permission)
            NotificationAction.SETTINGS -> denied = true
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Recordatorios de pagos", style = MaterialTheme.typography.titleLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Activar recordatorios", style = MaterialTheme.typography.titleMedium)
                Text("Gastos fijos, préstamos y mensualidades MSI. No incluye ingresos.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = config.enabled, onCheckedChange = {
                if (it) start(false) else vm.refreshReminders(config.copy(enabled = false))
            })
        }
        if (!allowed && (config.enabled || denied || Build.VERSION.SDK_INT < 33)) {
            Text("Android tiene bloqueados los avisos. Permite las notificaciones de Mis finanzas y del canal Recordatorios de pagos.",
                color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = {
                val channel = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, PaymentNotifications.CHANNEL)
                val app = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                val manager = context.getSystemService(android.app.NotificationManager::class.java)
                context.startActivity(if (manager?.areNotificationsEnabled() == true &&
                    manager.getNotificationChannel(PaymentNotifications.CHANNEL) != null &&
                    channel.resolveActivity(context.packageManager) != null) channel else app)
            }) { Text("Abrir ajustes de Android") }
        }
        Text("Anticipación para todos los pagos", style = MaterialTheme.typography.titleMedium)
        Select("Modo", listOf("default" to "Predeterminado", "custom" to "Personalizado"),
            if (config.custom) "custom" else "default") {
            if (it == "custom") editing = true else vm.refreshReminders(config.copy(custom = false))
        }
        Text(if (!config.custom) "3 días antes y el día anterior." else
            config.days.sortedDescending().joinToString(" · ") {
                when (it) {
                    0 -> "El día del pago"
                    1 -> "1 día antes"
                    else -> "$it días antes"
                }
            })
        if (config.custom) TextButton(onClick = { editing = true }) { Text("Cambiar días") }
        val format = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        OutlinedButton(onClick = {
            TimePickerDialog(context, { _, h, m ->
                vm.refreshReminders(config.copy(time = LocalTime.of(h, m)))
            }, config.time.hour, config.time.minute, DateFormat.is24HourFormat(context)).show()
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Hora del aviso · " + config.time.format(DateTimeFormatter.ofPattern(format)))
        }
        Text("La hora es aproximada. Android puede retrasar los avisos para ahorrar batería.",
            style = MaterialTheme.typography.bodySmall)
        Button(onClick = { start(true) }, modifier = Modifier.fillMaxWidth()) {
            Text("Enviar notificación de prueba")
        }
    }

    if (rationale) AlertDialog(
        onDismissRequest = { rationale = false },
        title = { Text("Permitir notificaciones") },
        text = { Text("Necesitamos tu permiso para mostrar avisos de pago y la notificación de prueba.") },
        confirmButton = { TextButton(onClick = { rationale = false; request.launch(permission) }) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = { rationale = false }) { Text("Cancelar") } }
    )
    if (editing) ReminderDays(config, { editing = false }) {
        editing = false
        vm.refreshReminders(config.copy(custom = true, customDays = it))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderDays(config: ReminderSettings, dismiss: () -> Unit, save: (Set<Int>) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(config.customDays.toIntArray()) }
    fun toggle(day: Int) {
        selected = if (day in selected) selected.filterNot { it == day }.toIntArray() else selected + day
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Personalizar avisos") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Elige con cuántos días de anticipación quieres recibir avisos.")
                FilterChip(selected = 0 in selected, onClick = { toggle(0) }, label = { Text("El día del pago") })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (day in 1..30) {
                        FilterChip(selected = day in selected, onClick = { toggle(day) },
                            label = { Text(day.toString()) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = { save(selected.toSet()) }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancelar") } }
    )
}
