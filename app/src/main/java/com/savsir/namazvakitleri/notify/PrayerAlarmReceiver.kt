package com.savsir.namazvakitleri.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.widget.PrayerWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Zamanlanan vakit alarmı: bildirimi gösterir, gerekirse veriyi yeniler ve sıradaki alarmı kurar. */
class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PrayerScheduler.ACTION_FIRE) return

        val triggerAt = intent.getLongExtra(PrayerScheduler.EXTRA_TRIGGER_AT, 0L)
        val location = intent.getStringExtra(PrayerScheduler.EXTRA_LOCATION)
        val events = parseEvents(intent)

        // Cihaz kapalıyken kaçırılan eski bildirimleri sonradan gösterme
        val late = System.currentTimeMillis() - triggerAt > LATE_LIMIT_MS
        if (!late) {
            events.forEach { (type, prayerAt, reminder) ->
                if (PrayerScheduler.recordFiredIfNew(context, type, triggerAt, reminder)) {
                    PrayerNotifier.show(
                        context = context,
                        type = type,
                        prayerAt = prayerAt,
                        reminder = reminder,
                        location = location,
                    )
                }
            }
        }
        val after = triggerAt.takeIf { it > 0L }
        PrayerScheduler.reschedule(context, afterExclusive = after)

        // Arka planda yenile: konum değiştiyse yeni yer, uygulama uzun süre açılmadıysa yeni günler
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Bildirim vakti widget'ın vakit geçişiyle aynı an: önce eldeki veriyle çiz
                PrayerWidgetReceiver.updateAllWidgets(context)
                PrayerNotifier.updateOngoing(context)
                BackgroundRefresh.run(context)
                PrayerScheduler.reschedule(context, afterExclusive = after)
                // Arka planda veri yenilendiyse widget ve kalıcı bildirim de güncellensin
                PrayerWidgetReceiver.updateAllWidgets(context)
                PrayerNotifier.updateOngoing(context)
            } finally {
                pending.finish()
            }
        }
    }

    private fun parseEvents(intent: Intent): List<Triple<PrayerType, Long, Boolean>> {
        val raw = intent.getStringArrayListExtra(PrayerScheduler.EXTRA_EVENTS)
        if (!raw.isNullOrEmpty()) {
            return raw.mapNotNull { entry ->
                val parts = entry.split('|')
                val type = parts.getOrNull(0)?.let { name -> PrayerType.entries.firstOrNull { it.name == name } }
                    ?: return@mapNotNull null
                val prayerAt = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                val reminder = parts.getOrNull(2)?.toBooleanStrictOrNull() ?: return@mapNotNull null
                Triple(type, prayerAt, reminder)
            }
        }
        val type = intent.getStringExtra(PrayerScheduler.EXTRA_TYPE)
            ?.let { name -> PrayerType.entries.firstOrNull { it.name == name } }
            ?: return emptyList()
        val prayerAt = intent.getLongExtra(PrayerScheduler.EXTRA_PRAYER_AT, 0L)
        val reminder = intent.getBooleanExtra(PrayerScheduler.EXTRA_REMINDER, false)
        return listOf(Triple(type, prayerAt, reminder))
    }

    private companion object {
        const val LATE_LIMIT_MS = 10 * 60_000L
    }
}

/** Açılış, saat/saat dilimi değişimi, güncelleme ve tam alarm izni değişiminde alarmı yeniden kurar. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PrayerScheduler.reschedule(context)
        PrayerNotifier.updateOngoing(context)
        val pending = goAsync()
        PrayerWidgetReceiver.refresh(context) { pending.finish() }
    }
}
