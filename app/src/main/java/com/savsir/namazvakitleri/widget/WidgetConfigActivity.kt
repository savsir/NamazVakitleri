package com.savsir.namazvakitleri.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.savsir.namazvakitleri.R
import com.savsir.namazvakitleri.data.LocationConfig
import com.savsir.namazvakitleri.data.LocationStore
import com.savsir.namazvakitleri.data.PrayerRepository
import com.savsir.namazvakitleri.notify.PrayerScheduler
import com.savsir.namazvakitleri.ui.theme.NamazVakitleriTheme
import kotlinx.coroutines.launch

/** Widget'ı basılı tutup "Düzenle / Ayarlar" ile açılır; her widget'ın opaklığı ve konumu ayrı tutulur. */
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        // Kaydetmeden çıkılırsa (Android 11 ve altında ilk eklemede) widget eklenmez
        setResult(RESULT_CANCELED, result)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val isNextPrayerWidget = AppWidgetManager.getInstance(this)
            .getAppWidgetInfo(appWidgetId)?.provider?.className == NextPrayerWidgetReceiver::class.java.name
        val config = LocationStore(this).current
        val gpsName = PrayerRepository(this).cached()?.locationName
        val initialOpacity = WidgetPrefs.opacity(this, appWidgetId)
        val initialLocationId = WidgetPrefs.locationId(this, appWidgetId)

        val locationChoices = buildList {
            add(LocationChoice(null, "Ana konum (otomatik)", "Uygulamadaki seçili konumu izler"))
            if (config.useGps) {
                add(LocationChoice(LocationConfig.GPS_ID, "Bulunduğum konum", gpsName))
            }
            config.cities.forEach { city ->
                add(LocationChoice(city.ilceId, city.displayName, null))
            }
        }

        fun locationLabelFor(id: String?): String {
            val resolvedId = when {
                id == null -> config.effectivePrimaryId
                id == LocationConfig.GPS_ID && config.useGps -> LocationConfig.GPS_ID
                config.cities.any { it.ilceId == id } -> id
                else -> config.effectivePrimaryId
            }
            return when (resolvedId) {
                null -> "Ana konum"
                LocationConfig.GPS_ID -> gpsName ?: "Bulunduğum konum"
                else -> config.cities.firstOrNull { it.ilceId == resolvedId }?.displayName ?: "Ana konum"
            }
        }

        setContent {
            NamazVakitleriTheme {
                ConfigScreen(
                    isNextPrayerWidget = isNextPrayerWidget,
                    initialOpacity = initialOpacity,
                    locationChoices = locationChoices,
                    initialLocationId = initialLocationId,
                    locationLabelFor = ::locationLabelFor,
                    onCancel = { finish() },
                    onSave = { opacity, locationId ->
                        WidgetPrefs.setOpacity(this, appWidgetId, opacity)
                        WidgetPrefs.setLocationId(this, appWidgetId, locationId)
                        lifecycleScope.launch {
                            runCatching { PrayerWidgetReceiver.updateWidget(applicationContext, appWidgetId) }
                            // Ayar ekranlı ilk eklemede onUpdate gelmeyebilir; geçiş alarmı kurulsun
                            PrayerScheduler.reschedule(applicationContext)
                            setResult(RESULT_OK, result)
                            finish()
                        }
                    },
                )
            }
        }
    }
}

private data class LocationChoice(val id: String?, val title: String, val subtitle: String?)

/** Ayar ekranındaki opaklık seçenekleri; değer olarak dolgu opaklığı saklanır. */
private enum class OpacityOption(val value: Float, val title: String, val description: String) {
    OPAQUE(1f, "Opak", "Arka plan ve kutular tam dolu"),
    TRANSLUCENT(0.5f, "Yarı saydam", "Duvar kağıdı arkadan hafifçe görünür; kutular çerçeveli"),
    TRANSPARENT(0f, "Saydam", "Yalnızca yazılar ve kutu çerçeveleri görünür"),
    ;

    companion object {
        /** Kayıtlı değere en yakın seçenek (eski sürümden kalan ara değerler için). */
        fun closest(value: Float): OpacityOption = entries.minBy { kotlin.math.abs(it.value - value) }
    }
}

@Composable
private fun ConfigScreen(
    isNextPrayerWidget: Boolean,
    initialOpacity: Float,
    locationChoices: List<LocationChoice>,
    initialLocationId: String?,
    locationLabelFor: (String?) -> String,
    onCancel: () -> Unit,
    onSave: (Float, String?) -> Unit,
) {
    var selectedOpacity by rememberSaveable { mutableStateOf(OpacityOption.closest(initialOpacity)) }
    // Kayıtlı konum silindiyse otomatik ana konuma düş
    var selectedLocationId by rememberSaveable {
        mutableStateOf(initialLocationId.takeIf { id -> locationChoices.any { it.id == id } })
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
        ) {
            Text("Widget görünümü", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(20.dp))

            Preview(
                opacity = selectedOpacity.value,
                isNextPrayerWidget = isNextPrayerWidget,
                locationLabel = locationLabelFor(selectedLocationId),
            )
            Spacer(Modifier.height(20.dp))

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text("Arka plan", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.selectableGroup()) {
                    OpacityOption.entries.forEach { option ->
                        OptionRow(
                            selected = option == selectedOpacity,
                            title = option.title,
                            subtitle = option.description,
                            onClick = { selectedOpacity = option },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("Konum", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.selectableGroup()) {
                    locationChoices.forEach { choice ->
                        OptionRow(
                            selected = choice.id == selectedLocationId,
                            title = choice.title,
                            subtitle = choice.subtitle,
                            onClick = { selectedLocationId = choice.id },
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCancel) { Text("Vazgeç") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onSave(selectedOpacity.value, selectedLocationId) }) { Text("Kaydet") }
            }
        }
    }
}

@Composable
private fun OptionRow(selected: Boolean, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Duvar kağıdını andıran bir zemin üzerinde seçili widget türünün kabaca görünümü. */
@Composable
private fun Preview(opacity: Float, isNextPrayerWidget: Boolean, locationLabel: String) {
    val c = MaterialTheme.colorScheme
    val outlined = opacity < 0.99f
    val solid = opacity >= 0.5f
    val wallpaper = Brush.linearGradient(listOf(c.tertiaryContainer, c.primary, c.secondaryContainer))

    Box(
        Modifier
            .fillMaxWidth()
            .then(if (isNextPrayerWidget) Modifier.height(120.dp) else Modifier)
            .background(wallpaper, RoundedCornerShape(20.dp))
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isNextPrayerWidget) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(c.surfaceContainer.copy(alpha = c.surfaceContainer.alpha * opacity), RoundedCornerShape(22.dp))
                    .padding(8.dp),
            ) {
                val cells = listOf(
                    PreviewCell("Şu an", "Öğle", c.primary, if (solid) c.onPrimary else c.primary, if (solid) c.onPrimary else c.primary, c.primary, true),
                    PreviewCell("İkindi", "2:13:45", c.primaryContainer, if (solid) c.onPrimaryContainer else c.primary, if (solid) c.onPrimaryContainer else c.primary, c.primary, false),
                )
                cells.forEachIndexed { i, cell ->
                    PreviewCellBox(
                        cell = cell,
                        opacity = opacity,
                        outlined = outlined,
                        radius = 14.dp,
                        verticalPadding = 8.dp,
                        titleStyle = MaterialTheme.typography.labelMedium,
                        valueStyle = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (i != cells.lastIndex) Spacer(Modifier.width(6.dp))
                }
            }
        } else {
            val cells = listOf(
                PreviewCell("İmsak", "05:12", c.surfaceVariant, c.onSurfaceVariant, c.onSurface, c.outline, false),
                PreviewCell("Güneş", "06:45", c.surfaceVariant, c.onSurfaceVariant, c.onSurface, c.outline, false),
                PreviewCell("Öğle", "13:02", c.primary, if (solid) c.onPrimary else c.primary, if (solid) c.onPrimary else c.primary, c.primary, true),
                PreviewCell("İkindi", "16:18", c.primaryContainer, if (solid) c.onPrimaryContainer else c.primary, if (solid) c.onPrimaryContainer else c.primary, c.primary, false),
                PreviewCell("Akşam", "19:05", c.surfaceVariant, c.onSurfaceVariant, c.onSurface, c.outline, false),
                PreviewCell("Yatsı", "20:28", c.surfaceVariant, c.onSurfaceVariant, c.onSurface, c.outline, false),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(c.surfaceContainer.copy(alpha = c.surfaceContainer.alpha * opacity), RoundedCornerShape(24.dp))
                    .padding(10.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_widget_location),
                        contentDescription = null,
                        tint = c.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        locationLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = c.onSurface,
                    )
                }
                Spacer(Modifier.height(6.dp))
                cells.chunked(3).forEachIndexed { r, rowCells ->
                    Row(Modifier.fillMaxWidth()) {
                        rowCells.forEachIndexed { i, cell ->
                            PreviewCellBox(
                                cell = cell,
                                opacity = opacity,
                                outlined = outlined,
                                radius = 12.dp,
                                verticalPadding = 5.dp,
                                titleStyle = MaterialTheme.typography.labelSmall,
                                valueStyle = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (i != rowCells.lastIndex) Spacer(Modifier.width(4.dp))
                        }
                    }
                    if (r == 0) Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun PreviewCellBox(
    cell: PreviewCell,
    opacity: Float,
    outlined: Boolean,
    radius: Dp,
    verticalPadding: Dp,
    titleStyle: TextStyle,
    valueStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .background(cell.fill.copy(alpha = cell.fill.alpha * opacity), shape)
            .then(if (outlined) Modifier.border(if (cell.strong) 2.dp else 1.dp, cell.border, shape) else Modifier)
            .padding(vertical = verticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(cell.title, style = titleStyle, color = cell.labelColor)
        Text(cell.value, style = valueStyle, fontWeight = FontWeight.Bold, color = cell.valueColor)
    }
}

private data class PreviewCell(
    val title: String,
    val value: String,
    val fill: Color,
    val labelColor: Color,
    val valueColor: Color,
    val border: Color,
    val strong: Boolean,
)
