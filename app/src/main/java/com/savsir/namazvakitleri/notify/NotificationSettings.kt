package com.savsir.namazvakitleri.notify

import android.content.Context
import com.savsir.namazvakitleri.data.PrayerType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationSettings(
    val enabled: Boolean = true,
    /** Vakit girişinde bildirim gönderilecek vakitler. Güneş bir namaz vakti olmadığı için varsayılan kapalı. */
    val prayers: Set<PrayerType> = PrayerType.entries.toSet() - PrayerType.GUNES,
    /** Vakitten kaç dakika önce hatırlatılacağı; 0 = kapalı. */
    val reminderMinutes: Int = 0,
    /** Sıradaki vakti ve kalan süreyi bildirim çekmecesinde sürekli göster. */
    val ongoing: Boolean = false,
) {
    companion object {
        val reminderOptions = listOf(0, 10, 15, 30, 45)
    }
}

class SettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("notification_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<NotificationSettings> = _state.asStateFlow()

    val current: NotificationSettings get() = _state.value

    fun update(transform: (NotificationSettings) -> NotificationSettings) {
        val next = transform(_state.value)
        prefs.edit()
            .putBoolean("enabled", next.enabled)
            .putStringSet("prayers", next.prayers.map { it.name }.toSet())
            .putInt("reminder", next.reminderMinutes)
            .putBoolean("ongoing", next.ongoing)
            .apply()
        _state.value = next
    }

    private fun read(): NotificationSettings {
        val defaults = NotificationSettings()
        return NotificationSettings(
            enabled = prefs.getBoolean("enabled", defaults.enabled),
            prayers = prefs.getStringSet("prayers", null)
                ?.mapNotNull { name -> PrayerType.entries.firstOrNull { it.name == name } }
                ?.toSet()
                ?: defaults.prayers,
            reminderMinutes = prefs.getInt("reminder", defaults.reminderMinutes),
            ongoing = prefs.getBoolean("ongoing", defaults.ongoing),
        )
    }
}
