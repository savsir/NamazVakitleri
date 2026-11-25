package com.savsir.namazvakitleri.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import com.savsir.namazvakitleri.notify.BackgroundRefresh
import com.savsir.namazvakitleri.notify.PrayerScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PrayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PrayerWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // İlk eklemede vakit geçişi alarmını kur
        PrayerScheduler.reschedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        PrayerScheduler.reschedule(context)
    }

    companion object {
        fun hasWidgets(context: Context): Boolean =
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, PrayerWidgetReceiver::class.java))
                .isNotEmpty()

        /** Tüm widget'ları yeniden çizer (veri değişince, vakit geçişinde, gün dönümünde). */
        fun refresh(context: Context, onDone: () -> Unit = {}) {
            val app = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                try {
                    if (hasWidgets(app)) PrayerWidget().updateAll(app)
                } finally {
                    onDone()
                }
            }
        }
    }
}

/** Vakit geçişi / gece yarısı alarmı: widget'ı günceller ve bir sonrakini kurar. */
class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // "Her zaman izin ver" açıksa seyahatte widget yeni yerin vakitlerine geçer
                BackgroundRefresh.run(app)
                PrayerScheduler.reschedule(app)
                if (PrayerWidgetReceiver.hasWidgets(app)) PrayerWidget().updateAll(app)
            } finally {
                pending.finish()
            }
        }
    }
}
