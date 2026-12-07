package com.savsir.namazvakitleri.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.material3.ColorProviders
import androidx.glance.unit.ColorProvider
import com.savsir.namazvakitleri.R
import com.savsir.namazvakitleri.data.LocationConfig
import com.savsir.namazvakitleri.data.LocationStore
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.data.Schedule
import com.savsir.namazvakitleri.ui.theme.DarkColors
import com.savsir.namazvakitleri.ui.theme.LightColors
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.glance.color.ColorProvider as DayNightColorProvider

/** Android 11 ve altında uygulamanın kendi şeması; 12+ duvar kağıdı renkleri (Material You). */
private val FallbackColors = ColorProviders(light = LightColors, dark = DarkColors)
internal val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Kutu köşeleri; çerçeve drawable'larındaki yarıçapla aynı olmalı. */
internal val CELL_RADIUS: Dp = 14.dp

@Composable
internal fun WidgetTheme(content: @Composable () -> Unit) {
    GlanceTheme(
        colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) GlanceTheme.colors else FallbackColors,
        content = content,
    )
}

/**
 * Açık bir Glance oturumunda `update()` içeriği kendiliğinden yeniden çizmez; composition
 * SharedPreferences okumalarını izlemediği için yeni değer oturum kapanana dek görünmez.
 * Widget içerikleri bu sayacı izler: artırınca açık oturumlar hemen yeniden çizilir.
 */
/**
 * Widget'ların "şimdi"si. Vakit geçişi alarmı vakitten [LEAD_MS] önce çalar ve saati o vakte
 * ilerletir; böylece yeni çizim vakit gelmeden hazır olur ve sayaç sıfırı geçip eksiye düşmez.
 */
internal object WidgetClock {
    const val LEAD_MS = 1_500L

    @Volatile
    private var floorMillis = 0L

    fun advanceTo(millis: Long) {
        floorMillis = millis
    }

    /** İleri alınan an yalnızca yakın gelecekteyse geçerli (saat geri alınırsa takılı kalmasın). */
    fun nowMillis(): Long {
        val real = System.currentTimeMillis()
        val floor = floorMillis
        return if (floor > real && floor - real <= LEAD_MS * 2) floor else real
    }

    fun now(): LocalDateTime =
        LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis()), java.time.ZoneId.systemDefault())
}

internal object WidgetSignal {
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    fun bump() {
        _version.update { it + 1 }
    }
}

/** Her widget örneğinin kendi ayarları (appWidgetId ile). */
internal object WidgetPrefs {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("widget_settings", Context.MODE_PRIVATE)

    /** Arka plan ve kutu dolgusunun opaklığı: 1 = tam dolu, 0 = yalnızca yazılar ve çerçeveler. */
    fun opacity(context: Context, appWidgetId: Int): Float {
        val stored = prefs(context).getFloat("opacity_$appWidgetId", 1f)
        // Yalnızca opak / yarı saydam / saydam; eski sürümden kalan ara değerler en yakınına oturur
        return OPACITY_LEVELS.minBy { kotlin.math.abs(it - stored) }
    }

    private val OPACITY_LEVELS = listOf(1f, 0.5f, 0f)

    fun setOpacity(context: Context, appWidgetId: Int, value: Float) {
        prefs(context).edit().putFloat("opacity_$appWidgetId", value.coerceIn(0f, 1f)).apply()
        WidgetSignal.bump()
    }

    /** Widget'a atanmış konum kimliği (null ise ana konum kullanılır). */
    fun locationId(context: Context, appWidgetId: Int): String? =
        prefs(context).getString("location_$appWidgetId", null)?.takeIf { it.isNotBlank() }

    fun setLocationId(context: Context, appWidgetId: Int, locationId: String?) {
        val editor = prefs(context).edit()
        if (locationId.isNullOrBlank()) editor.remove("location_$appWidgetId")
        else editor.putString("location_$appWidgetId", locationId)
        editor.apply()
        WidgetSignal.bump()
    }

    fun remove(context: Context, appWidgetIds: IntArray) {
        val editor = prefs(context).edit()
        appWidgetIds.forEach {
            editor.remove("opacity_$it")
            editor.remove("location_$it")
        }
        editor.apply()
    }

    /** Yedekleme/geri yükleme sonrası yenilenen widget kimliklerine ayarları taşır. */
    fun migrate(context: Context, oldIds: IntArray, newIds: IntArray) {
        val p = prefs(context)
        val count = minOf(oldIds.size, newIds.size)
        val moves = (0 until count).mapNotNull { i ->
            val oldId = oldIds[i]
            val newId = newIds[i]
            if (oldId == newId) null
            else Triple(
                newId,
                if (p.contains("opacity_$oldId")) p.getFloat("opacity_$oldId", 1f) else null,
                if (p.contains("location_$oldId")) p.getString("location_$oldId", null) else null,
            )
        }
        if (moves.isEmpty()) return

        val editor = p.edit()
        val keptIds = newIds.toSet()
        for (i in 0 until count) {
            val oldId = oldIds[i]
            if (oldId != newIds[i] && oldId !in keptIds) {
                editor.remove("opacity_$oldId").remove("location_$oldId")
            }
        }
        moves.forEach { (newId, opacity, location) ->
            if (opacity != null) editor.putFloat("opacity_$newId", opacity)
            if (location != null) editor.putString("location_$newId", location)
        }
        editor.apply()
    }

    /** Widget'ın geçerli konum kimliğini çözer; seçili konum silindiyse ana konuma düşer. */
    fun resolveLocationId(
        context: Context,
        appWidgetId: Int,
        config: LocationConfig = LocationStore(context).current,
    ): String? {
        val stored = locationId(context, appWidgetId)
        return when {
            stored == null -> config.effectivePrimaryId
            stored == LocationConfig.GPS_ID -> if (config.useGps) LocationConfig.GPS_ID else config.effectivePrimaryId
            config.cities.any { it.ilceId == stored } -> stored
            else -> config.effectivePrimaryId
        }
    }

    /** Ekrandaki tüm widget'ların aktif olarak kullandığı konum kimlikleri. */
    fun allActiveLocationIds(context: Context): Set<String> {
        val manager = AppWidgetManager.getInstance(context)
        val config = LocationStore(context).current
        val ids = manager.getAppWidgetIds(ComponentName(context, PrayerWidgetReceiver::class.java)) +
            manager.getAppWidgetIds(ComponentName(context, NextPrayerWidgetReceiver::class.java))
        return buildSet {
            ids.forEach { id -> resolveLocationId(context, id, config)?.let(::add) }
        }
    }
}

/**
 * Opaklığa göre renkleri hazırlar. Tema renkleri (Material You dahil) gündüz ve gece için ayrı
 * çözülüp saydamlaştırılır; böylece sistem teması değişince widget yine doğru renge geçer.
 */
internal class WidgetPalette(private val context: Context, val opacity: Float) {

    /**
     * Dolgu yeterince belirginse (opak, yarı saydam) yazılar dolgu üzerindeki renkleri kullanır;
     * saydamda ana renge geçer. Yarı saydamda ana renk yazı, yarı saydam ana renk dolgu üstünde okunmaz.
     */
    val solid: Boolean get() = opacity >= 0.5f

    /** Dolgu tam değilse kutular çerçeveyle belirginleşir. */
    val outlined: Boolean get() = opacity < 0.99f

    private val dayContext by lazy { context.withNightMode(false) }
    private val nightContext by lazy { context.withNightMode(true) }

    fun fill(color: ColorProvider): ColorProvider {
        if (opacity >= 0.99f) return color
        val day = color.getColor(dayContext)
        val night = color.getColor(nightContext)
        return DayNightColorProvider(
            day = day.copy(alpha = day.alpha * opacity),
            night = night.copy(alpha = night.alpha * opacity),
        )
    }

    fun dayArgb(color: ColorProvider): Int = color.getColor(dayContext).toArgb()
    fun nightArgb(color: ColorProvider): Int = color.getColor(nightContext).toArgb()
    fun currentArgb(color: ColorProvider): Int = color.getColor(context).toArgb()
}

private fun Context.withNightMode(night: Boolean): Context {
    val config = Configuration(resources.configuration)
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
    return createConfigurationContext(config)
}

internal enum class CellRole { CURRENT, NEXT, OTHER }

/** Kutu renkleri: şu anki vakit en dolgun, sıradaki vurgulu, diğerleri sade. */
internal data class CellStyle(
    val fill: ColorProvider,
    val label: ColorProvider,
    val value: ColorProvider,
    val border: ColorProvider,
    val strongBorder: Boolean,
)

internal fun roleOf(type: PrayerType, sched: Schedule): CellRole = when {
    type == sched.current -> CellRole.CURRENT
    // Yatsıdan sonra sıradaki yarının imsakıdır; bugünkü İmsak kutusu yine de vurgulanır
    sched.nextType == type -> CellRole.NEXT
    else -> CellRole.OTHER
}

@Composable
internal fun cellStyle(role: CellRole, palette: WidgetPalette): CellStyle {
    val c = GlanceTheme.colors
    return when (role) {
        CellRole.CURRENT -> CellStyle(
            fill = palette.fill(c.primary),
            label = if (palette.solid) c.onPrimary else c.primary,
            value = if (palette.solid) c.onPrimary else c.primary,
            border = c.primary,
            strongBorder = true,
        )
        CellRole.NEXT -> CellStyle(
            fill = palette.fill(c.primaryContainer),
            label = if (palette.solid) c.onPrimaryContainer else c.primary,
            value = if (palette.solid) c.onPrimaryContainer else c.primary,
            border = c.primary,
            strongBorder = false,
        )
        CellRole.OTHER -> CellStyle(
            fill = palette.fill(c.surfaceVariant),
            label = c.onSurfaceVariant,
            value = c.onSurface,
            border = c.outline,
            strongBorder = false,
        )
    }
}

/**
 * Dolgulu kutu; opaklık düşükse kenarına çerçeve çizilir. Çerçeve içeriği saran kabın arka
 * planıdır: [fillContent] false ise (ör. başlıktaki etiket) kutu yalnızca içerik kadar yer kaplar.
 */
@Composable
internal fun StyledBox(
    style: CellStyle,
    palette: WidgetPalette,
    modifier: GlanceModifier = GlanceModifier,
    contentAlignment: Alignment = Alignment.Center,
    fillContent: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(modifier.background(style.fill).cornerRadius(CELL_RADIUS), contentAlignment = contentAlignment) {
        var inner = if (fillContent) GlanceModifier.fillMaxSize() else GlanceModifier
        if (palette.outlined) {
            inner = inner.background(
                ImageProvider(if (style.strongBorder) R.drawable.widget_outline_strong else R.drawable.widget_outline),
                colorFilter = ColorFilter.tint(style.border),
            )
        }
        Box(inner, contentAlignment = contentAlignment) { content() }
    }
}

/**
 * Sıradaki vakte kalan süre. Chronometer sistem tarafından işletilir; widget yalnızca vakit
 * geçişlerinde yenilenir. [format] içindeki %s süreyle değiştirilir (ör. "%s kaldı").
 */
@Composable
internal fun Countdown(
    target: LocalDateTime,
    color: ColorProvider,
    palette: WidgetPalette,
    textSizeSp: Float,
    format: String? = null,
    modifier: GlanceModifier = GlanceModifier,
) {
    val context = LocalContext.current
    // Gerçek saatten hesaplanır: widget vakitten biraz önce yeni vakte göre çizildiğinde de
    // ([WidgetClock]) sayaç doğru saniyede sıfırlanır
    val remainingMs = Duration.between(LocalDateTime.now(), target).toMillis().coerceAtLeast(0L)
    val views = RemoteViews(context.packageName, R.layout.widget_countdown).apply {
        setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + remainingMs, format, true)
        setChronometerCountDown(R.id.countdown, true)
        setTextViewTextSize(R.id.countdown, TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setColorInt(R.id.countdown, "setTextColor", palette.dayArgb(color), palette.nightArgb(color))
        } else {
            setTextColor(R.id.countdown, palette.currentArgb(color))
        }
    }
    // Glance bu görünümü boyutu belirsiz bir kaba koyar; genişlik dolu, yükseklik sabit verilip
    // metin Chronometer'ın kendi gravity'siyle ortalanır
    AndroidRemoteViews(views, modifier.fillMaxWidth().height((textSizeSp * 1.4f).dp))
}
