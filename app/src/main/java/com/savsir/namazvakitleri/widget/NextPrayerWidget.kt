package com.savsir.namazvakitleri.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.savsir.namazvakitleri.MainActivity
import com.savsir.namazvakitleri.R
import com.savsir.namazvakitleri.data.PrayerData
import com.savsir.namazvakitleri.data.PrayerRepository
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.data.Schedule
import com.savsir.namazvakitleri.data.schedule
import java.time.LocalDateTime

/** "Vakit Sayacı": yalnızca şu anki vakit, sıradaki vakit ve ona kalan süre. */
class NextPrayerWidget : GlanceAppWidget() {

    companion object {
        /** 1×1 (ve 1×N): yalnızca geri sayım kutusu */
        private val TINY = DpSize(40.dp, 40.dp)
        /** 2×1: yan yana iki dar kutu, bilgiler alt alta satırlarda */
        private val SMALL = DpSize(110.dp, 40.dp)
        /** 3×1 / 4×1: yan yana iki kısa kutu, bilgiler "ad · saat" olarak tek satırda */
        private val SMALL_WIDE = DpSize(220.dp, 40.dp)
        /** 2×2 / 3×2: konum başlığı, alt alta iki kutu */
        private val STACKED = DpSize(110.dp, 110.dp)
        /** 4×2 ve üzeri: konum başlığı, yan yana iki büyük kutu */
        private val WIDE = DpSize(250.dp, 110.dp)

        /**
         * Her biri ayrı çizilip boyut eşlemeli tek görünümde birleştirilir
         * (bkz. [PrayerWidgetReceiver.pushNow]); başlatıcı sürüklerken uygun olanı kendisi seçer.
         */
        val BREAKPOINTS = listOf(TINY, SMALL, SMALL_WIDE, STACKED, WIDE)
    }

    /**
     * Glance'in Responsive modu kullanılmıyor: o modda tüm boyutlar aynı kök düzeni paylaşıyor ve
     * Honor başlatıcısı boyut değişince yeni düzeni eski görünümün üzerine uygulayıp widget'ı boş
     * bırakıyordu. Boyutlar [BREAKPOINTS] ile ayrı ayrı çiziliyor; bu değer yalnızca bir boyut
     * verilmeden çizilirse (ör. ileride Glance'in kendi yolu) geçerli olur.
     */
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            WidgetTheme {
                // Sinyal değişince (opaklık, veri, vakit geçişi) açık oturumda da hemen yeniden çizilir
                val version by WidgetSignal.version.collectAsState()
                key(version) {
                    val ctx = LocalContext.current
                    val data = PrayerRepository(ctx).cachedFor(WidgetPrefs.locationId(ctx, appWidgetId))
                    val palette = WidgetPalette(ctx, WidgetPrefs.opacity(ctx, appWidgetId))
                    NextPrayerContent(data, WidgetClock.now(), palette)
                }
            }
        }
    }
}

@Composable
private fun NextPrayerContent(data: PrayerData?, now: LocalDateTime, palette: WidgetPalette) {
    val size = LocalSize.current
    val sched = data?.let { schedule(it, now) }
    val tiny = size.width < 110.dp
    val tall = !tiny && size.height >= 110.dp
    // 2×1: kutular "Şu an · 05:30" gibi birleşik satırlar için fazla dar, satırlar bölünür
    val narrow = !tiny && !tall && size.width < 220.dp

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(palette.fill(GlanceTheme.colors.widgetBackground))
            // 1×1'de dış yarıçap = kutu yarıçapı (CELL_RADIUS) + iç boşluk: iki köşe eş merkezli olur
            .cornerRadius(
                when {
                    tall -> 28.dp
                    tiny -> CELL_RADIUS + 4.dp
                    else -> 22.dp
                },
            )
            .padding(
                when {
                    tall -> 12.dp
                    tiny -> 4.dp
                    else -> 6.dp
                },
            )
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        if (data == null || sched == null) {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (tiny) "Uygulamayı açın" else "Vakitleri görmek için uygulamayı açın",
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp, textAlign = TextAlign.Center),
                )
            }
            return@Column
        }

        when {
            tiny -> CountdownOnlyBox(sched, palette, GlanceModifier.fillMaxSize())
            narrow -> Row(GlanceModifier.fillMaxSize()) {
                NarrowCurrentBox(sched, palette, GlanceModifier.defaultWeight().fillMaxHeight())
                Spacer(GlanceModifier.width(4.dp))
                CountdownOnlyBox(sched, palette, GlanceModifier.defaultWeight().fillMaxHeight())
            }
            !tall -> Row(GlanceModifier.fillMaxSize()) {
                CurrentBox(sched, palette, compact = true, GlanceModifier.defaultWeight().fillMaxHeight())
                Spacer(GlanceModifier.width(6.dp))
                NextBox(sched, palette, compact = true, GlanceModifier.defaultWeight().fillMaxHeight())
            }
            size.width >= 250.dp -> {
                LocationHeader(data.locationName)
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    CurrentBox(sched, palette, compact = false, GlanceModifier.defaultWeight().fillMaxHeight())
                    Spacer(GlanceModifier.width(8.dp))
                    NextBox(sched, palette, compact = false, GlanceModifier.defaultWeight().fillMaxHeight())
                }
            }
            else -> {
                LocationHeader(data.locationName)
                Spacer(GlanceModifier.height(6.dp))
                Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    CurrentBox(sched, palette, compact = true, GlanceModifier.fillMaxWidth().defaultWeight())
                    Spacer(GlanceModifier.height(6.dp))
                    NextBox(sched, palette, compact = true, GlanceModifier.fillMaxWidth().defaultWeight())
                }
            }
        }
    }
}

@Composable
private fun LocationHeader(location: String) {
    Row(GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_location),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            modifier = GlanceModifier.size(14.dp),
        )
        Spacer(GlanceModifier.width(4.dp))
        Text(
            location,
            maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold),
        )
    }
}

/** Şu anki vakit; imsaktan önce dünkü yatsı sürüyor demektir. */
@Composable
private fun CurrentBox(sched: Schedule, palette: WidgetPalette, compact: Boolean, modifier: GlanceModifier) {
    val style = cellStyle(CellRole.CURRENT, palette)
    val type = sched.current ?: PrayerType.YATSI
    StyledBox(style, palette, modifier) {
        Column(
            GlanceModifier.fillMaxSize().padding(horizontal = 6.dp, vertical = if (compact) 2.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (compact) {
                SmallLine("Şu an · ${sched.previousAt.format(timeFormat)}", style)
                BigLine(type.label, style, 16)
            } else {
                SmallLine("Şu an", style)
                BigLine(type.label, style, 22)
                SmallLine(sched.previousAt.format(timeFormat), style, 14)
            }
        }
    }
}

@Composable
private fun NextBox(sched: Schedule, palette: WidgetPalette, compact: Boolean, modifier: GlanceModifier) {
    val style = cellStyle(CellRole.NEXT, palette)
    StyledBox(style, palette, modifier) {
        Column(
            GlanceModifier.fillMaxSize().padding(horizontal = 6.dp, vertical = if (compact) 2.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (compact) {
                SmallLine("${sched.nextType.label} · ${sched.nextAt.format(timeFormat)}", style)
                Countdown(sched.nextAt, style.value, palette, textSizeSp = 16f)
            } else {
                SmallLine("Sıradaki · ${sched.nextAt.format(timeFormat)}", style)
                BigLine(sched.nextType.label, style, 22)
                Countdown(sched.nextAt, style.value, palette, textSizeSp = 14f, format = "%s kaldı")
            }
        }
    }
}

/** 2×1 için: şu anki vakit; etiket, ad ve saat ayrı satırlarda ki dar kutuya sığsın. */
@Composable
private fun NarrowCurrentBox(sched: Schedule, palette: WidgetPalette, modifier: GlanceModifier) {
    val style = cellStyle(CellRole.CURRENT, palette)
    val type = sched.current ?: PrayerType.YATSI
    StyledBox(style, palette, modifier) {
        Column(
            GlanceModifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallLine("Şu an", style, size = 10)
            BigLine(type.label, style, 13)
            SmallLine(sched.previousAt.format(timeFormat), style, size = 10)
        }
    }
}

/** 1×1 ve 2×1 için: sıradaki vaktin adı, saati ve ona kalan süre, başka bir şey yok. */
@Composable
private fun CountdownOnlyBox(sched: Schedule, palette: WidgetPalette, modifier: GlanceModifier) {
    val style = cellStyle(CellRole.NEXT, palette)
    StyledBox(style, palette, modifier) {
        Column(
            GlanceModifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallLine(sched.nextType.label, style, size = 11)
            SmallLine(sched.nextAt.format(timeFormat), style, size = 10)
            Countdown(sched.nextAt, style.value, palette, textSizeSp = 13f)
        }
    }
}

@Composable
private fun SmallLine(text: String, style: CellStyle, size: Int = 12) {
    Text(
        text,
        maxLines = 1,
        style = TextStyle(color = style.label, fontSize = size.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
    )
}

@Composable
private fun BigLine(text: String, style: CellStyle, size: Int) {
    Text(
        text,
        maxLines = 1,
        style = TextStyle(color = style.value, fontSize = size.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
    )
}
