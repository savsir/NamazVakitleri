package com.savsir.namazvakitleri.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.glance.GlanceId
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import com.savsir.namazvakitleri.notify.BackgroundRefresh
import com.savsir.namazvakitleri.notify.PrayerNotifier
import com.savsir.namazvakitleri.notify.PrayerScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        PrayerWidgetReceiver.redrawAfterResize(context, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetPrefs.remove(context, appWidgetIds)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        WidgetPrefs.migrate(context, oldWidgetIds, newWidgetIds)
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
            // Vakit Sayacı yalnızca pushNow ile çizilir: Glance'in oturumu kendi (tek kök düzenli)
            // görünümünü gönderip bunu ezerdi
            PrayerWidget().updateAll(app)
        }

        /** Tek bir widget örneğini yeniden çizer (ör. ayarları değişince). */
        suspend fun updateWidget(context: Context, appWidgetId: Int) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            WidgetSignal.bump()
            pushNow(app, manager, appWidgetId)
            val widget = widgetFor(manager, appWidgetId)
            if (widget !is NextPrayerWidget) {
                widget.update(app, GlanceAppWidgetManager(app).getGlanceIdBy(appWidgetId))
            }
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
                // Glance aynı widget için eş zamanlı compose'a izin vermiyor (ilki hatayla biter)
                pushLock.withLock {
                    val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
                    val widget = widgetFor(manager, appWidgetId)
                    val views = if (widget is NextPrayerWidget && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        composePerSize(context, widget, glanceId)
                    } else {
                        widget.compose(context, glanceId, options = manager.getAppWidgetOptions(appWidgetId))
                    }
                    manager.updateAppWidget(appWidgetId, views)
                }
            }
        }

        private val pushLock = Mutex()

        /**
         * Her boyutu ayrı bir compose ile çizip boyut eşlemeli tek görünümde birleştirir. Glance her
         * compose'ta yapısı farklı köke yeni bir kök düzen verir; böylece başlatıcı boyut değişince
         * eski görünümü yeniden kullanamaz, yeni boyutu sıfırdan kurar. Glance'in Responsive modunda
         * tüm boyutlar tek kök düzeni paylaşıyordu ve eski görünümün üzerine uygulanan yeni düzen
         * (ör. 2×1 → 3×1) Honor başlatıcısında boş kalıyordu.
         */
        @RequiresApi(Build.VERSION_CODES.S)
        @OptIn(ExperimentalGlanceApi::class)
        private suspend fun composePerSize(context: Context, widget: NextPrayerWidget, glanceId: GlanceId): RemoteViews {
            // options verilmez: verilirse içindeki gerçek boyutlar istenen boyutun yerine geçer
            val views = NextPrayerWidget.BREAKPOINTS.associate { size ->
                SizeF(size.width.value, size.height.value) to widget.compose(context, glanceId, size = size)
            }
            return RemoteViews(views)
        }

        /**
         * Boyut değişince widget'ı yeniden çizip verir. Responsive modda Glance Android 12+'da
         * yeniden çizmez (tüm boyutlar baştan verildi diye), ama bazı başlatıcılar (Honor vb.)
         * büyütülen widget'ı bir sonraki güncellemeye kadar boş gösteriyor.
         */
        fun redrawAfterResize(context: Context, appWidgetId: Int) {
            val app = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                pushNow(app, AppWidgetManager.getInstance(app), appWidgetId)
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

/**
 * "Vakit Sayacı" widget'ı. Bilerek [GlanceAppWidgetReceiver] değil: onun güncelleme ve boyut
 * değişikliği işleyicileri Glance oturumunu başlatıp tek kök düzenli görünümü gönderiyor, bu da
 * [PrayerWidgetReceiver.pushNow]'ın boyut başına ayrı çizdiği görünümü eziyordu. Widget yalnızca
 * pushNow ile çizilir; tüm boyutlar baştan verildiği için boyut değişince yeniden çizmek gerekmez.
 */
class NextPrayerWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        PrayerScheduler.reschedule(context)
        val pending = goAsync()
        PrayerWidgetReceiver.refresh(context) { pending.finish() }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        // Android 12 öncesinde boyut eşlemeli görünüm yok: widget o anki boyutuna göre çizilir
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            PrayerWidgetReceiver.redrawAfterResize(context, appWidgetId)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        WidgetPrefs.remove(context, appWidgetIds)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        WidgetPrefs.migrate(context, oldWidgetIds, newWidgetIds)
    }

    override fun onDisabled(context: Context) {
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
                PrayerNotifier.updateOngoing(app)
                // "Her zaman izin ver" açıksa seyahatte widget yeni yerin vakitlerine geçer
                BackgroundRefresh.run(app)
                PrayerScheduler.reschedule(app)
                PrayerWidgetReceiver.updateAllWidgets(app)
                PrayerNotifier.updateOngoing(app)
            } finally {
                pending.finish()
            }
        }
    }
}
