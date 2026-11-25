package com.savsir.namazvakitleri.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.savsir.namazvakitleri.data.PrayerData
import com.savsir.namazvakitleri.data.PrayerRepository
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.widget.PrayerWidgetReceiver
import com.savsir.namazvakitleri.widget.WidgetTickReceiver
import java.time.LocalDate
import java.time.ZoneId

/**
 * Tek bir alarm kurar: sıradaki bildirim anı. Alarm çalınca [PrayerAlarmReceiver] bildirimi gösterir
 * ve bir sonrakini kurar. Veri, ayar, saat dilimi değişince ve açılışta yeniden çağrılır.
 */
object PrayerScheduler {

    const val ACTION_FIRE = "com.savsir.namazvakitleri.PRAYER_ALARM"
    const val EXTRA_TYPE = "type"
    const val EXTRA_PRAYER_AT = "prayerAt"
    const val EXTRA_TRIGGER_AT = "triggerAt"
    const val EXTRA_REMINDER = "reminder"
    const val EXTRA_LOCATION = "location"

    private data class Event(val type: PrayerType, val prayerAt: Long, val triggerAt: Long, val reminder: Boolean)

    fun reschedule(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java)
        val settings = SettingsStore(app).current
        val data = PrayerRepository(app).primaryCached()
        scheduleWidgetTick(app, am, data)

        val next = if (settings.enabled && data != null) {
            val zone = ZoneId.systemDefault()
            val now = System.currentTimeMillis()
            data.days.asSequence()
                .flatMap { day -> day.times.asSequence().map { day to it } }
                .filter { (_, t) -> t.type in settings.prayers }
                .flatMap { (day, t) ->
                    val at = day.date.atTime(t.time).atZone(zone).toInstant().toEpochMilli()
                    sequenceOf(
                        Event(t.type, at, at, reminder = false),
                        Event(t.type, at, at - settings.reminderMinutes * 60_000L, reminder = true)
                            .takeIf { settings.reminderMinutes > 0 },
                    ).filterNotNull()
                }
                .filter { it.triggerAt > now }
                .minByOrNull { it.triggerAt }
        } else {
            null
        }

        val intent = Intent(app, PrayerAlarmReceiver::class.java).setAction(ACTION_FIRE)
        if (next == null) {
            am.cancel(pendingIntent(app, intent))
            return
        }
        intent.putExtra(EXTRA_TYPE, next.type.name)
            .putExtra(EXTRA_PRAYER_AT, next.prayerAt)
            .putExtra(EXTRA_TRIGGER_AT, next.triggerAt)
            .putExtra(EXTRA_REMINDER, next.reminder)
            .putExtra(EXTRA_LOCATION, data?.locationName)
        val pi = pendingIntent(app, intent)

        if (canScheduleExact(app)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.triggerAt, pi)
        } else {
            // İzin yoksa sistem birkaç dakika geciktirebilir
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.triggerAt, pi)
        }
    }

    /**
     * Widget için ayrı alarm: bildirim ayarlarından bağımsız olarak her vakit geçişinde ve
     * gece yarısında widget'ı yeniler (vurgulanan vakit ve gün değişsin diye).
     */
    private fun scheduleWidgetTick(context: Context, am: AlarmManager, data: PrayerData?) {
        val pi = PendingIntent.getBroadcast(
            context, 1, Intent(context, WidgetTickReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!PrayerWidgetReceiver.hasWidgets(context)) {
            am.cancel(pi)
            return
        }
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val tomorrowStart = LocalDate.now().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val nextPrayer = data?.days.orEmpty().asSequence()
            .flatMap { day -> day.times.asSequence().map { day.date.atTime(it.time).atZone(zone).toInstant().toEpochMilli() } }
            .filter { it > now }
            .minOrNull()
        val at = minOf(nextPrayer ?: Long.MAX_VALUE, tomorrowStart) + 1_000L

        if (canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pendingIntent(context: Context, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
