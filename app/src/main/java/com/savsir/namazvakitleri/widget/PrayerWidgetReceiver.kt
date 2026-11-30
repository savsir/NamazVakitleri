package com.savsir.namazvakitleri.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import com.savsir.namazvakitleri.notify.BackgroundRefresh
import com.savsir.namazvakitleri.notify.PrayerScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** "Günün Vakitleri" widget'ı. */
class PrayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PrayerWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // İlk eklemede vakit geçişi alarmını kur; saatlik sistem güncellemesinde de alarm kaybolduysa
        // yeniden kurulur ve widget doğrudan çizilir (Glance'in WorkManager yolu gecikebiliyor)
        PrayerScheduler.reschedule(context)
        // goAsync() Glance'in onUpdate'inde zaten alındı; ikinci çağrı null döner
        refresh(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetPrefs.remove(context, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        PrayerScheduler.reschedule(context)
    }

    companion object {
        private val receivers = listOf(PrayerWidgetReceiver::class.java, NextPrayerWidgetReceiver::class.java)

        /** Ana ekranda bu uygulamanın herhangi bir widget'ı var mı. */
        fun hasWidgets(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return receivers.any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
        }

        /** İki widget türünün de tüm örneklerini yeniden çizer. */
        suspend fun updateAllWidgets(context: Context) {
            val app = context.applicationContext
            if (!hasWidgets(app)) return
            WidgetSignal.bump()
            val manager = AppWidgetManager.getInstance(app)
            receivers.forEach { receiver ->
                manager.getAppWidgetIds(ComponentName(app, receiver)).forEach { pushNow(app, manager, it) }
            }
            PrayerWidget().updateAll(app)
            NextPrayerWidget().updateAll(app)
        }

        /** Tek bir widget örneğini yeniden çizer (ör. ayarları değişince). */
        suspend fun updateWidget(context: Context, appWidgetId: Int) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            WidgetSignal.bump()
            pushNow(app, manager, appWidgetId)
            widgetFor(manager, appWidgetId).update(app, GlanceAppWidgetManager(app).getGlanceIdBy(appWidgetId))
        }

        private fun widgetFor(manager: AppWidgetManager, appWidgetId: Int): GlanceAppWidget =
            if (manager.getAppWidgetInfo(appWidgetId)?.provider?.className == NextPrayerWidgetReceiver::class.java.name) {
                NextPrayerWidget()
            } else {
                PrayerWidget()
            }

        /**
         * Widget'ı burada çizip doğrudan ana ekrana verir. Glance'in kendi yolu (update/updateAll)
         * çizimi WorkManager'daki oturuma bırakır; bazı üreticilerde (MIUI/HyperOS vb.) uygulama arka
         * plandayken bu iş geciktirildiği için değişiklik ekrana geç yansıyordu.
         */
        @OptIn(ExperimentalGlanceApi::class)
        private suspend fun pushNow(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            runCatching {
                val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
                val views = widgetFor(manager, appWidgetId)
                    .compose(context, glanceId, options = manager.getAppWidgetOptions(appWidgetId))
                manager.updateAppWidget(appWidgetId, views)
            }
        }

        /** Tüm widget'ları yeniden çizer (veri değişince, vakit geçişinde, gün dönümünde). */
        fun refresh(context: Context, onDone: () -> Unit = {}) {
            val app = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                try {
                    updateAllWidgets(app)
                } finally {
                    onDone()
                }
            }
        }
    }
}

/** "Vakit Sayacı" widget'ı. */
class NextPrayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextPrayerWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        PrayerScheduler.reschedule(context)
        PrayerWidgetReceiver.refresh(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetPrefs.remove(context, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        PrayerScheduler.reschedule(context)
    }
}

/** Vakit geçişi / gece yarısı alarmı: widget'ları günceller ve bir sonrakini kurar. */
class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        // Tam alarm izni yokken hedefe yaklaşmak için kurulan ara adım: yalnızca sıradakini kur
        if (!intent.getBooleanExtra(PrayerScheduler.EXTRA_TICK_FINAL, true)) {
            PrayerScheduler.reschedule(app)
            return
        }
        // Alarm vakitten biraz önce çalar: widget'lar o vakte göre çizilsin
        val target = intent.getLongExtra(PrayerScheduler.EXTRA_TICK_TARGET, 0L)
        if (target > 0) WidgetClock.advanceTo(target)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Önce eldeki veriyle çiz ve sıradaki alarmı kur: arka plan yenilemesi (ağ/konum)
                // takılır ya da süreç öldürülürse widget eski vakitte kalmasın, alarm zinciri kopmasın
                PrayerScheduler.reschedule(app)
                PrayerWidgetReceiver.updateAllWidgets(app)
                // "Her zaman izin ver" açıksa seyahatte widget yeni yerin vakitlerine geçer
                BackgroundRefresh.run(app)
                PrayerScheduler.reschedule(app)
                PrayerWidgetReceiver.updateAllWidgets(app)
            } finally {
                pending.finish()
            }
        }
    }
}
