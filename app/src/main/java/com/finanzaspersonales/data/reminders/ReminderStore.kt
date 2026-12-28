package com.finanzaspersonales.data.reminders

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.finanzaspersonales.domain.model.ReminderSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.reminders by preferencesDataStore("payment_reminders")

class ReminderStore @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.reminders
    private val enabled = booleanPreferencesKey("enabled")
    private val custom = booleanPreferencesKey("custom")
    private val days = stringSetPreferencesKey("days")
    private val minutes = intPreferencesKey("minutes")
    private val delivered = stringSetPreferencesKey("delivered")

    val settings = store.data.map { prefs ->
        ReminderSettings(
            enabled = prefs[enabled] ?: false,
            custom = prefs[custom] ?: false,
            customDays = prefs[days]?.mapTo(mutableSetOf()) { it.toInt() } ?: setOf(3, 1),
            time = LocalTime.ofSecondOfDay((prefs[minutes] ?: 540) * 60L)
        )
    }.distinctUntilChanged()

    suspend fun save(value: ReminderSettings) {
        store.edit {
            it[enabled] = value.enabled
            it[custom] = value.custom
            it[days] = value.customDays.mapTo(mutableSetOf()) { day -> day.toString() }
            it[minutes] = value.time.toSecondOfDay() / 60
        }
    }

    suspend fun sent(): Set<String> = store.data.first()[delivered].orEmpty()

    suspend fun record(ids: Set<String>) {
        store.edit { it[delivered] = ids }
    }
}
