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
import com.savsir.namazvakitleri.data.PrayerTime
import com.savsir.namazvakitleri.data.Schedule
import com.savsir.namazvakitleri.data.schedule
import java.time.LocalDateTime

/** "Günün Vakitleri": bugünün altı vakti, şu anki ve sıradaki vakit vurgulu. */
class PrayerWidget : GlanceAppWidget() {

    companion object {
        /** 3×1 / 2×2 gibi dar ve kısa: 3×2 ızgara */
        private val COMPACT = DpSize(110.dp, 80.dp)
        /** 4×1 / 4×2 gibi geniş ve kısa: tek satırda altı vakit */
        private val WIDE = DpSize(250.dp, 80.dp)
        /** 2×3 ve üzeri gibi uzun: alt alta liste */
        private val TALL = DpSize(150.dp, 200.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(COMPACT, WIDE, TALL))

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
                    WidgetContent(data, WidgetClock.now(), palette)
                }
            }
        }
    }
}

@Composable
private fun WidgetContent(data: PrayerData?, now: LocalDateTime, palette: WidgetPalette) {
    val size = LocalSize.current
    val sched = data?.let { schedule(it, now) }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(palette.fill(GlanceTheme.colors.widgetBackground))
            .cornerRadius(28.dp)
            .padding(12.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        if (data == null || sched == null) {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Vakitleri görmek için uygulamayı açın",
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, textAlign = TextAlign.Center),
                )
            }
            return@Column
        }

        Header(data.locationName, sched, palette, showNext = size.width >= 250.dp || size.height >= 200.dp)
        Spacer(GlanceModifier.height(8.dp))

        val times = sched.today.times
        when {
            size.height >= 200.dp -> ListLayout(times, sched, palette)
            size.width >= 250.dp -> RowLayout(times, sched, palette)
            else -> GridLayout(times, sched, palette)
        }
    }
}

@Composable
private fun Header(location: String, sched: Schedule, palette: WidgetPalette, showNext: Boolean) {
    Row(GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_location),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            modifier = GlanceModifier.size(16.dp),
        )
        Spacer(GlanceModifier.width(4.dp))
        Text(
            location,
            maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold),
            modifier = GlanceModifier.defaultWeight(),
        )
        if (showNext) {
            Spacer(GlanceModifier.width(8.dp))
            val style = cellStyle(CellRole.NEXT, palette)
            StyledBox(style, palette, fillContent = false) {
                Text(
                    "Sıradaki: ${sched.nextType.label} ${sched.nextAt.format(timeFormat)}",
                    maxLines = 1,
                    style = TextStyle(color = style.value, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun Cell(prayer: PrayerTime, sched: Schedule, palette: WidgetPalette, modifier: GlanceModifier, timeSize: Int = 16) {
    val role = roleOf(prayer.type, sched)
    val style = cellStyle(role, palette)
    val emphasized = role != CellRole.OTHER
    StyledBox(style, palette, modifier) {
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(vertical = 6.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                prayer.type.label,
                maxLines = 1,
                style = TextStyle(
                    color = style.label,
                    fontSize = 12.sp,
                    fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                ),
            )
            Text(
                prayer.time.format(timeFormat),
                maxLines = 1,
                style = TextStyle(
                    color = style.value,
                    fontSize = timeSize.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

@Composable
private fun RowLayout(times: List<PrayerTime>, sched: Schedule, palette: WidgetPalette) {
    // Glance bir Row/Column'da en fazla 10 öğe çizer: araları Spacer yerine kapsayıcı boşluğuyla açılır
    Row(GlanceModifier.fillMaxSize()) {
        times.forEachIndexed { i, prayer ->
            Box(GlanceModifier.defaultWeight().fillMaxHeight().padding(start = if (i == 0) 0.dp else 4.dp)) {
                Cell(prayer, sched, palette, GlanceModifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun GridLayout(times: List<PrayerTime>, sched: Schedule, palette: WidgetPalette) {
    Column(GlanceModifier.fillMaxSize()) {
        times.chunked(3).forEachIndexed { r, rowTimes ->
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                rowTimes.forEachIndexed { i, prayer ->
                    Cell(prayer, sched, palette, GlanceModifier.defaultWeight().fillMaxHeight(), timeSize = 14)
                    if (i != rowTimes.lastIndex) Spacer(GlanceModifier.width(4.dp))
                }
            }
            if (r == 0) Spacer(GlanceModifier.height(4.dp))
        }
    }
}

@Composable
private fun ListLayout(times: List<PrayerTime>, sched: Schedule, palette: WidgetPalette) {
    Column(GlanceModifier.fillMaxSize()) {
        times.forEachIndexed { i, prayer ->
            val role = roleOf(prayer.type, sched)
            val style = cellStyle(role, palette)
            Box(GlanceModifier.fillMaxWidth().defaultWeight().padding(top = if (i == 0) 0.dp else 3.dp)) {
                StyledBox(style, palette, GlanceModifier.fillMaxSize()) {
                    Row(
                        modifier = GlanceModifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            prayer.type.label,
                            maxLines = 1,
                            style = TextStyle(
                                color = style.label,
                                fontSize = 14.sp,
                                fontWeight = if (role != CellRole.OTHER) FontWeight.Bold else FontWeight.Medium,
                            ),
                            modifier = GlanceModifier.defaultWeight(),
                        )
                        Text(
                            prayer.time.format(timeFormat),
                            maxLines = 1,
                            style = TextStyle(color = style.value, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
    }
}
