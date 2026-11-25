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
import com.savsir.namazvakitleri.data.PrayerType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object PrayerNotifier {

    private const val CHANNEL_TIME = "prayer_time"
    private const val CHANNEL_REMINDER = "prayer_reminder"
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

        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, if (reminder) CHANNEL_REMINDER else CHANNEL_TIME)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (reminder) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setWhen(prayerAt)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(open)
            .apply { if (reminder) setTimeoutAfter((prayerAt - System.currentTimeMillis()).coerceAtLeast(60_000)) }
            .build()

        try {
            // Aynı vaktin hatırlatması, vakit girince yerini vakit bildirimine bırakır
            NotificationManagerCompat.from(context).notify(type.ordinal + 1, notification)
        } catch (_: SecurityException) {
            // İzin tam bu sırada geri alındıysa
        }
    }
}
