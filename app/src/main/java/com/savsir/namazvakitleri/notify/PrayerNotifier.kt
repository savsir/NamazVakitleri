package com.savsir.namazvakitleri.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.savsir.namazvakitleri.MainActivity
import com.savsir.namazvakitleri.R
import com.savsir.namazvakitleri.data.PrayerRepository
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.data.schedule
import com.savsir.namazvakitleri.widget.WidgetClock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object PrayerNotifier {

    private const val CHANNEL_TIME = "prayer_time"
    private const val CHANNEL_REMINDER = "prayer_reminder"
    private const val CHANNEL_ONGOING = "prayer_ongoing"
    private const val ONGOING_NOTIFICATION_ID = 100
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_TIME, "Vakit girişi", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Namaz vakti girdiğinde gönderilir"
                },
                NotificationChannel(CHANNEL_REMINDER, "Vakit hatırlatması", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Vakit girmeden önce gönderilir"
                },
                NotificationChannel(CHANNEL_ONGOING, "Kalıcı vakit sayacı", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Sıradaki vakti ve kalan süreyi sürekli gösterir"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
            ),
        )
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun show(context: Context, type: PrayerType, prayerAt: Long, reminder: Boolean, location: String?) {
        if (!canPost(context)) return
        ensureChannels(context)

        val time = Instant.ofEpochMilli(prayerAt).atZone(ZoneId.systemDefault()).format(timeFormat)
        val minutesLeft = ((prayerAt - System.currentTimeMillis() + 30_000) / 60_000).coerceAtLeast(1)

        val title = when {
            reminder -> "${type.label} vaktine $minutesLeft dakika kaldı"
            type == PrayerType.GUNES -> "Güneş doğuyor"
            else -> "${type.label} vakti girdi"
        }
        val text = listOfNotNull(if (reminder) "Saat $time" else time, location).joinToString(" · ")

        val notification = NotificationCompat.Builder(context, if (reminder) CHANNEL_REMINDER else CHANNEL_TIME)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (reminder) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setWhen(prayerAt)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .apply { if (reminder) setTimeoutAfter((prayerAt - System.currentTimeMillis()).coerceAtLeast(60_000)) }
            .build()

        try {
            // Aynı vaktin hatırlatması, vakit girince yerini vakit bildirimine bırakır
            NotificationManagerCompat.from(context).notify(type.ordinal + 1, notification)
        } catch (_: SecurityException) {
            // İzin tam bu sırada geri alındıysa
        }
    }

    /** Ayar açıksa sıradaki vakti ve kalan süreyi gösteren kalıcı bildirimi günceller; kapalıysa kaldırır. */
    fun updateOngoing(context: Context) {
        val app = context.applicationContext
        val nm = NotificationManagerCompat.from(app)
        if (!SettingsStore(app).current.ongoing || !canPost(app)) {
            nm.cancel(ONGOING_NOTIFICATION_ID)
            return
        }
        ensureChannels(app)
        val data = PrayerRepository(app).primaryCached() ?: run {
            nm.cancel(ONGOING_NOTIFICATION_ID)
            return
        }
        val sched = schedule(data, WidgetClock.now()) ?: run {
            nm.cancel(ONGOING_NOTIFICATION_ID)
            return
        }
        val zone = ZoneId.systemDefault()
        val nextAtMillis = sched.nextAt.atZone(zone).toInstant().toEpochMilli()
        val currentLabel = (sched.current ?: PrayerType.YATSI).label
        // Alarm gecikirse sayacın eksiye düşüp eskimiş kalmasını önle
        val timeoutMs = (nextAtMillis - System.currentTimeMillis() + 60_000L).coerceAtLeast(60_000L)

        val notification = NotificationCompat.Builder(app, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${sched.nextType.label} · ${sched.nextAt.format(timeFormat)}")
            .setContentText("Şu an: $currentLabel · ${data.locationName}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(true)
            .setWhen(nextAtMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(timeoutMs)
            .setContentIntent(openAppIntent(app))
            .build()

        try {
            nm.notify(ONGOING_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // İzin tam bu sırada geri alındıysa
        }
    }

    private fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
