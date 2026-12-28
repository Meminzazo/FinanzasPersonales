package com.finanzaspersonales

import com.finanzaspersonales.domain.model.*
import com.finanzaspersonales.presentation.NotificationAction
import com.finanzaspersonales.presentation.notificationAction
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class PaymentRemindersTest {
    private val now = ZonedDateTime.parse("2026-12-29T09:00:00-06:00")
    private val today = now.toLocalDate()
    private val enabled = ReminderSettings(enabled = true)
    private val bill = Schedule("rent", "Renta", 500000, "out", today.plusDays(3), Frequency.MONTHLY)
    private val ledger = Ledger(
        categories = listOf(Category("out", "Casa", Kind.EXPENSE), Category("in", "Sueldo", Kind.INCOME)),
        schedules = listOf(bill, bill.copy(id = "salary", categoryId = "in"),
            bill.copy(id = "loan", paymentsTotal = 3, paymentsRemaining = 1, due = today.plusDays(1)))
    )
    private fun due(days: Long, config: ReminderSettings = enabled) =
        listOf(PaymentReminder("test", "Gas", 100, today.plusDays(days))).dueForDelivery(config, now, emptySet())

    @Test fun startupRequestsOnlyOnceOnAndroid13OrLater() {
        assertTrue(shouldRequestNotificationsAtStartup(33, checked = false, granted = false, needsRationale = false))
        assertFalse(shouldRequestNotificationsAtStartup(32, false, false, false))
        assertFalse(shouldRequestNotificationsAtStartup(35, true, false, false))
        assertFalse(shouldRequestNotificationsAtStartup(35, false, true, false))
        assertFalse(shouldRequestNotificationsAtStartup(35, false, false, true))
    }

    @Test fun blockedChannelOrDeniedPermissionNeverPublishesOrLoops() {
        assertEquals(NotificationAction.PROCEED, notificationAction(true, false, false, false))
        assertEquals(NotificationAction.REQUEST, notificationAction(false, true, false, false))
        assertEquals(NotificationAction.EXPLAIN, notificationAction(false, true, true, true))
        assertEquals(NotificationAction.SETTINGS, notificationAction(false, true, false, true))
        assertEquals(NotificationAction.SETTINGS, notificationAction(false, false, false, false))
    }

    @Test fun defaultsAreOptInAndExcludeIncome() {
        val payments = ledger.pendingReminders()
        assertTrue(payments.dueForDelivery(ReminderSettings(), now, emptySet()).isEmpty())
        assertEquals(listOf("schedule:rent", "schedule:loan"),
            payments.dueForDelivery(enabled, now, emptySet()).map { it.key })
        assertEquals(LocalDate.of(2027, 1, 1), payments.first().due)
    }

    @Test fun defaultAndCustomDaysAreExclusive() {
        val custom = enabled.copy(custom = true, customDays = setOf(30, 7, 0))
        assertEquals(listOf(1L, 3L), (-1L..31L).filter { due(it).isNotEmpty() })
        assertEquals(listOf(0L, 7L, 30L), (-1L..31L).filter { due(it, custom).isNotEmpty() })
        assertEquals(setOf(1, 3), custom.copy(custom = false).days)
    }

    @Test fun noEarlyOrDuplicateAlertsAfterEditsOrReopening() {
        val payments = ledger.pendingReminders()
        assertTrue(payments.dueForDelivery(enabled, now.minusMinutes(1), emptySet()).isEmpty())
        val sent = payments.map { it.deliveryId(today) }.toSet()
        val edited = payments.map { it.copy(cents = 900) }
        assertTrue(edited.dueForDelivery(enabled, now.plusHours(5), sent).isEmpty())
        assertEquals("schedule:rent", edited.dueForDelivery(enabled, now.plusDays(2), sent).single().key)
        assertEquals("schedule:rent", edited.take(1).map { it.copy(due = today.plusDays(1)) }
            .dueForDelivery(enabled, now, sent).single().key)
    }

    @Test fun confirmedAndRemovedPaymentsStopMatching() {
        val updated = ledger.copy(schedules = listOf(bill.copy(due = Rules.next(bill))))
        assertTrue(updated.pendingReminders().dueForDelivery(enabled, now, emptySet()).isEmpty())
        assertTrue(Ledger().pendingReminders().isEmpty())
    }

    @Test fun msiUsesNextActualAmountAndLeapYearThenStops() {
        val first = LocalDate.of(2028, 1, 31)
        val plan = InstallmentPlan("p", "Equipo", "card", 501, 2, paidBefore = 1,
            firstDue = first, purchaseDate = first, categoryId = "out", historical = true)
        val data = Ledger(plans = listOf(plan))
        val reminder = data.pendingReminders().single()
        assertEquals(251L, reminder.cents)
        assertEquals(LocalDate.of(2028, 2, 29), reminder.due)
        val paid = DebtPayment(accountId = "card", cents = 251, date = reminder.due, planId = "p", installment = 2)
        assertTrue(data.copy(payments = listOf(paid)).pendingReminders().isEmpty())
    }

    @Test fun clockStaysLocalAfterDelaysAndOffsetChanges() {
        assertEquals(now, enabled.nextRun(now.minusMinutes(1)))
        assertEquals(now.plusDays(1), enabled.nextRun(now.plusHours(4)))
        val before = ZonedDateTime.parse("2027-03-13T18:00:00-05:00[America/New_York]")
        val next = enabled.copy(time = LocalTime.of(8, 45)).nextRun(before)
        assertEquals("2027-03-14T08:45-04:00[America/New_York]", next.toString())
    }

    @Test(expected = IllegalArgumentException::class)
    fun cannotSaveEmptySelection() { enabled.copy(custom = true, customDays = emptySet()) }
}
