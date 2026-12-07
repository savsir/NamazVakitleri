package com.savsir.namazvakitleri.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.savsir.namazvakitleri.data.LocationStore
import com.savsir.namazvakitleri.data.PrayerRepository
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.widget.PrayerWidgetReceiver
import com.savsir.namazvakitleri.widget.WidgetClock
import com.savsir.namazvakitleri.widget.WidgetPrefs
import com.savsir.namazvakitleri.widget.WidgetTickReceiver
import java.time.Instant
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
    const val EXTRA_EVENTS = "events"
    const val EXTRA_TICK_TARGET = "tickTarget"
    const val EXTRA_TICK_FINAL = "tickFinal"

    private const val PREF_SCHEDULER = "prayer_scheduler"
    private const val KEY_FIRED_KEYS = "fired_keys"
    private val firedLock = Any()

    /** Tam alarm izni yokken widget alarmının en fazla bu kadar ileriye kurulması (ara adımlar). */
    private const val INEXACT_STEP_MS = 15 * 60_000L

    private data class Event(val type: PrayerType, val prayerAt: Long, val triggerAt: Long, val reminder: Boolean)

    /**
     * Aynı vakit/hatırlatma alarmının birden fazla kez bildirim üretmesini önlemek için kalıcı
     * tekilleştirme kaydı tutar; yeni ise kaydedip `true`, zaten işlendiyse `false` döner.
     */
    fun recordFiredIfNew(context: Context, type: PrayerType, triggerAt: Long, reminder: Boolean): Boolean =
        synchronized(firedLock) {
            val prefs = context.applicationContext.getSharedPreferences(PREF_SCHEDULER, Context.MODE_PRIVATE)
            val existing = prefs.getStringSet(KEY_FIRED_KEYS, null).orEmpty()
            val key = "${type.name}|$triggerAt|$reminder"
            if (key in existing) return@synchronized false

            val cutoff = System.currentTimeMillis() - 24 * 3600_000L
            val kept = existing
                .mapNotNull { entry ->
                    val ts = entry.split('|').getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                    if (ts >= cutoff) entry to ts else null
                }
                .sortedByDescending { it.second }
                .take(12)
                .mapTo(HashSet()) { it.first }
            kept.add(key)

            prefs.edit().putStringSet(KEY_FIRED_KEYS, kept).commit()
            true
        }

    fun reschedule(context: Context, afterExclusive: Long? = null) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java)
        val settings = SettingsStore(app).current
        val repository = PrayerRepository(app)
        val data = repository.primaryCached()
        scheduleWidgetTick(app, am, settings, repository)

        val candidates = if (settings.enabled && data != null) {
            val zone = ZoneId.systemDefault()
            val now = maxOf(System.currentTimeMillis(), afterExclusive ?: 0L)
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
                .toList()
        } else {
            emptyList()
        }

        val earliest = candidates.minOfOrNull { it.triggerAt }
        val intent = Intent(app, PrayerAlarmReceiver::class.java).setAction(ACTION_FIRE)
        if (earliest == null) {
            am.cancel(pendingIntent(app, intent))
            return
        }
        val due = candidates.filter { it.triggerAt == earliest }
        intent.putExtra(EXTRA_TRIGGER_AT, earliest)
            .putExtra(EXTRA_LOCATION, data?.locationName)
            .putStringArrayListExtra(EXTRA_EVENTS, ArrayList(due.map { "${it.type.name}|${it.prayerAt}|${it.reminder}" }))
        val pi = pendingIntent(app, intent)

        if (canScheduleExact(app)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, earliest, pi)
        } else {
            // İzin yoksa sistem birkaç dakika geciktirebilir
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, earliest, pi)
        }
    }

    /**
     * Widget ve kalıcı sayaç bildirimi için ayrı alarm: bildirim ayarlarından bağımsız olarak her
     * vakit geçişinde ve gece yarısında yeniler (vurgulanan vakit ve gün değişsin diye).
     *
     * Alarm vakitten [WidgetClock.LEAD_MS] önce çalar; widget yeni vakte göre o anda çizilir ve
     * sayaç sıfırı geçip eksiye düşmez. Tam alarm izni yoksa sistem alarmı kalan sürenin büyük bir
     * kısmı kadar (saatlerce) geciktirebildiği için alarm en fazla [INEXACT_STEP_MS] ileriye kurulur
     * ve hedefe ara adımlarla yaklaşılır.
     */
    private fun scheduleWidgetTick(
        context: Context,
        am: AlarmManager,
        settings: NotificationSettings,
        repository: PrayerRepository,
    ) {
        val intent = Intent(context, WidgetTickReceiver::class.java)
        if (!PrayerWidgetReceiver.hasWidgets(context) && !settings.ongoing) {
            am.cancel(widgetTickIntent(context, intent))
            return
        }
        val zone = ZoneId.systemDefault()
        // Vakitten önce çalan alarmdan kurulurken o vakit geçmiş sayılır
        val now = WidgetClock.nowMillis()
        val tomorrowStart = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            .plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val locIds = buildSet {
            if (settings.ongoing) LocationStore(context).current.effectivePrimaryId?.let(::add)
            addAll(WidgetPrefs.allActiveLocationIds(context))
        }
        val earliestPrayer = locIds
            .mapNotNull { repository.cachedFor(it) }
            .asSequence()
            .flatMap { it.days.asSequence() }
            .flatMap { day -> day.times.asSequence().map { day.date.atTime(it.time).atZone(zone).toInstant().toEpochMilli() } }
            .filter { it > now }
            .minOrNull()
        val target = minOf(earliestPrayer ?: Long.MAX_VALUE, tomorrowStart)
        val exact = canScheduleExact(context)
        val finalAt = target - WidgetClock.LEAD_MS
        val at = if (exact) finalAt else minOf(finalAt, System.currentTimeMillis() + INEXACT_STEP_MS)

        intent.putExtra(EXTRA_TICK_TARGET, target).putExtra(EXTRA_TICK_FINAL, at == finalAt)
        val pi = widgetTickIntent(context, intent)
        if (exact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun widgetTickIntent(context: Context, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            context, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pendingIntent(context: Context, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
