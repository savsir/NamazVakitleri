package com.savsir.namazvakitleri.widget

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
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
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.savsir.namazvakitleri.MainActivity
import com.savsir.namazvakitleri.R
import com.savsir.namazvakitleri.data.PrayerData
import com.savsir.namazvakitleri.data.PrayerRepository
import com.savsir.namazvakitleri.data.PrayerTime
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.data.Schedule
import com.savsir.namazvakitleri.data.schedule
import com.savsir.namazvakitleri.ui.theme.DarkColors
import com.savsir.namazvakitleri.ui.theme.LightColors
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Android 11 ve altında uygulamanın kendi şeması; 12+ duvar kağıdı renkleri (Material You). */
private val FallbackColors = ColorProviders(light = LightColors, dark = DarkColors)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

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
        provideContent {
            GlanceTheme(colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) GlanceTheme.colors else FallbackColors) {
                // Her güncellemede yeniden okunur (veri ve saat)
                val data = PrayerRepository(LocalContext.current).primaryCached()
                WidgetContent(data, LocalDateTime.now())
            }
        }
    }
}

@Composable
private fun WidgetContent(data: PrayerData?, now: LocalDateTime) {
    val size = LocalSize.current
    val sched = data?.let { schedule(it, now) }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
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

        Header(data.locationName, sched, showNext = size.width >= 250.dp || size.height >= 200.dp)
        Spacer(GlanceModifier.height(8.dp))

        val times = sched.today.times
        when {
            size.height >= 200.dp -> ListLayout(times, sched)
            size.width >= 250.dp -> RowLayout(times, sched)
            else -> GridLayout(times, sched)
        }
    }
}

@Composable
private fun Header(location: String, sched: Schedule, showNext: Boolean) {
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
            Box(
                GlanceModifier
                    .background(GlanceTheme.colors.primaryContainer)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    "Sıradaki: ${sched.nextType.label} ${sched.nextAt.format(timeFormat)}",
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
    }
}

/** Hücre renkleri: şu anki vakit dolgun, sıradaki vurgulu, diğerleri sade. */
private data class CellColors(val container: ColorProvider, val label: ColorProvider, val time: ColorProvider)

@Composable
private fun cellColors(type: PrayerType, sched: Schedule): CellColors {
    val c = GlanceTheme.colors
    val isNextToday = sched.nextType == type && sched.nextAt.toLocalDate() == sched.today.date
    return when {
        type == sched.current -> CellColors(c.secondaryContainer, c.onSecondaryContainer, c.onSecondaryContainer)
        isNextToday -> CellColors(c.surfaceVariant, c.primary, c.primary)
        else -> CellColors(c.surfaceVariant, c.onSurfaceVariant, c.onSurface)
    }
}

@Composable
private fun Cell(prayer: PrayerTime, sched: Schedule, modifier: GlanceModifier, timeSize: Int = 16) {
    val colors = cellColors(prayer.type, sched)
    Column(
        modifier = modifier
            .background(colors.container)
            .cornerRadius(16.dp)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            prayer.type.label,
            maxLines = 1,
            style = TextStyle(color = colors.label, fontSize = 12.sp, textAlign = TextAlign.Center),
        )
        Text(
            prayer.time.format(timeFormat),
            maxLines = 1,
            style = TextStyle(
                color = colors.time,
                fontSize = timeSize.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
private fun RowLayout(times: List<PrayerTime>, sched: Schedule) {
    Row(GlanceModifier.fillMaxSize()) {
        times.forEachIndexed { i, prayer ->
            Cell(prayer, sched, GlanceModifier.defaultWeight().fillMaxHeight())
            if (i != times.lastIndex) Spacer(GlanceModifier.width(4.dp))
        }
    }
}

@Composable
private fun GridLayout(times: List<PrayerTime>, sched: Schedule) {
    Column(GlanceModifier.fillMaxSize()) {
        times.chunked(3).forEachIndexed { r, rowTimes ->
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                rowTimes.forEachIndexed { i, prayer ->
                    Cell(prayer, sched, GlanceModifier.defaultWeight().fillMaxHeight(), timeSize = 14)
                    if (i != rowTimes.lastIndex) Spacer(GlanceModifier.width(4.dp))
                }
            }
            if (r == 0) Spacer(GlanceModifier.height(4.dp))
        }
    }
}

@Composable
private fun ListLayout(times: List<PrayerTime>, sched: Schedule) {
    Column(GlanceModifier.fillMaxSize()) {
        times.forEachIndexed { i, prayer ->
            val colors = cellColors(prayer.type, sched)
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(colors.container)
                    .cornerRadius(if (prayer.type == sched.current) 16.dp else 10.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    prayer.type.label,
                    maxLines = 1,
                    style = TextStyle(color = colors.label, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.defaultWeight(),
                )
                Text(
                    prayer.time.format(timeFormat),
                    maxLines = 1,
                    style = TextStyle(color = colors.time, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                )
            }
            if (i != times.lastIndex) Spacer(GlanceModifier.height(3.dp))
        }
    }
}
