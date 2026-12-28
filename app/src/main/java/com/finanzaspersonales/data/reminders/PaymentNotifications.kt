package com.finanzaspersonales.data.reminders

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.finanzaspersonales.MainActivity
import com.finanzaspersonales.R
import com.finanzaspersonales.domain.model.PaymentReminder
import com.finanzaspersonales.presentation.money
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

class PaymentNotifications @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)!!
    private val date = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-MX"))

    companion object {
        const val CHANNEL = "payment_reminders"
        const val OPEN_PAYMENTS = "com.finanzaspersonales.OPEN_PAYMENTS"
        private const val PAYMENT = 701
        private const val TEST = 702
    }

    fun createChannel() {
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, "Recordatorios de pagos", NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Gastos fijos, préstamos y mensualidades MSI" })
    }

    fun allowed(): Boolean =
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    private fun notification(title: String, text: String, onlyOnce: Boolean = true): Notification {
        val open = Intent(context, MainActivity::class.java).apply {
            action = OPEN_PAYMENTS
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val generic = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_payment_reminder)
            .setContentTitle("Recordatorio de pago")
            .setContentText("Abre Mis finanzas para ver los detalles.")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_payment_reminder)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(generic)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(onlyOnce)
            .build()
    }

    fun test() {
        createChannel()
        check(allowed()) { "Activa las notificaciones de pagos en Ajustes." }
        manager.notify(TEST, notification("Prueba de recordatorios", "Toca para abrir tus pagos programados.", onlyOnce = false))
    }

    private fun detail(payment: PaymentReminder) =
        "${payment.title} · ${money(payment.cents)}\nVencimiento el ${payment.due.format(date)}"

    fun send(payment: PaymentReminder, today: LocalDate) {
        val title = when (val days = payment.daysUntil(today)) {
            0 -> "Tu pago vence hoy"
            1 -> "Tu pago vence mañana"
            else -> "Tu pago vence en $days días"
        }
        manager.notify(payment.deliveryId(today), PAYMENT, notification(title, detail(payment)))
    }

    // Update visible reminders after edits without bringing back dismissed notifications.
    fun reconcile(valid: Map<String, PaymentReminder>, today: LocalDate) {
        for (active in manager.activeNotifications) {
            if (active.id != PAYMENT) continue
            val payment = valid[active.tag]
            if (payment == null) manager.cancel(active.tag, PAYMENT)
            else if (active.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() != detail(payment)) {
                send(payment, today)
            }
        }
    }
}
