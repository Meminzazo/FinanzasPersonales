package com.finanzaspersonales.domain.model

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

data class ReminderSettings(
    val enabled: Boolean = false,
    val custom: Boolean = false,
    val customDays: Set<Int> = setOf(3, 1),
    val time: LocalTime = LocalTime.of(9, 0)
) {
    init {
        require(customDays.isNotEmpty() && customDays.all { it in 0..30 })
    }

    val days get() = if (custom) customDays else setOf(3, 1)

    fun nextRun(now: ZonedDateTime): ZonedDateTime {
        val today = now.toLocalDate()
        val target = today.atTime(time).atZone(now.zone)
        return if (target > now) target else today.plusDays(1).atTime(time).atZone(now.zone)
    }
}

data class PaymentReminder(val key: String, val title: String, val cents: Long, val due: LocalDate) {
    fun daysUntil(today: LocalDate) = ChronoUnit.DAYS.between(today, due).toInt()
    fun deliveryId(today: LocalDate) = "$today:$due:$key"
}

fun Ledger.pendingReminders(): List<PaymentReminder> = buildList {
    val expenses = categories.filter { it.kind == Kind.EXPENSE }.mapTo(hashSetOf()) { it.id }
    for (s in schedules) {
        if (s.categoryId in expenses) add(PaymentReminder("schedule:${s.id}", s.title, s.cents, s.due))
    }
    for (plan in plans) {
        val number = nextInstallment(plan) ?: continue
        add(PaymentReminder("msi:$number:${plan.id}", plan.title, plan.amount(number), plan.due(number)))
    }
}

fun List<PaymentReminder>.dueForDelivery(
    settings: ReminderSettings,
    now: ZonedDateTime,
    sent: Set<String>
): List<PaymentReminder> {
    if (!settings.enabled || now.toLocalTime() < settings.time) return emptyList()
    val today = now.toLocalDate()
    val days = settings.days
    return filter { it.daysUntil(today) in days && it.deliveryId(today) !in sent }
}
