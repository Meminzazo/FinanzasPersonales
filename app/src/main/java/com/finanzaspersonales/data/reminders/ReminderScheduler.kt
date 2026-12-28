package com.finanzaspersonales.data.reminders

import android.content.Context
import androidx.work.*
import com.finanzaspersonales.domain.model.*
import com.finanzaspersonales.domain.repository.FinanceRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext context: Context,
    private val repo: FinanceRepository,
    private val store: ReminderStore,
    val notifications: PaymentNotifications
) {
    private val work = WorkManager.getInstance(context)
    private val name = "payment-reminders"
    private val lock = Mutex()
    val settings = store.settings

    // Serialize foreground edits with the background check, including delivery history.
    suspend fun refresh(change: ReminderSettings? = null, reschedule: Boolean = true) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (change != null) store.save(change)
            val config = change ?: settings.first()
            val now = ZonedDateTime.now()
            val today = now.toLocalDate()
            if (!config.enabled) {
                if (reschedule) {
                    work.cancelUniqueWork(name).result.get()
                    notifications.reconcile(emptyMap(), today)
                }
                return@withLock
            }

            if (reschedule) {
                // Re-anchor each run to the local clock, including after delayed execution.
                val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
                    .setNextScheduleTimeOverride(config.nextRun(now).toInstant().toEpochMilli())
                    .build()
                work.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.UPDATE, request).result.get()
            }
            notifications.createChannel()
            if (!notifications.allowed()) return@withLock

            val payments = repo.snapshot().pendingReminders()
            val valid = payments.filter { it.daysUntil(today) in config.days }.associateBy { it.deliveryId(today) }
            notifications.reconcile(valid, today)
            val previous = store.sent()
            val sent = previous.filterTo(mutableSetOf()) { it.startsWith("$today:") }
            try {
                for (payment in payments.dueForDelivery(config, now, sent)) {
                    notifications.send(payment, today)
                    sent.add(payment.deliveryId(today))
                }
            } finally {
                if (sent != previous) store.record(sent)
            }
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ReminderEntryPoint {
    fun reminders(): ReminderScheduler
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            EntryPointAccessors.fromApplication(applicationContext, ReminderEntryPoint::class.java)
                .reminders().refresh()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
