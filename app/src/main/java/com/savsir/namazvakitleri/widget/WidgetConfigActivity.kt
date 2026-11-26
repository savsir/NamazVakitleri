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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.savsir.namazvakitleri.notify.PrayerScheduler
import com.savsir.namazvakitleri.ui.theme.NamazVakitleriTheme
import kotlinx.coroutines.launch

/** Widget'ı basılı tutup "Düzenle / Ayarlar" ile açılır; her widget'ın opaklığı ayrı tutulur. */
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

        val initial = WidgetPrefs.opacity(this, appWidgetId)
        setContent {
            NamazVakitleriTheme {
                ConfigScreen(
                    initialOpacity = initial,
                    onCancel = { finish() },
                    onSave = { opacity ->
                        WidgetPrefs.setOpacity(this, appWidgetId, opacity)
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
private fun ConfigScreen(initialOpacity: Float, onCancel: () -> Unit, onSave: (Float) -> Unit) {
    var selected by remember { mutableStateOf(OpacityOption.closest(initialOpacity)) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
        ) {
            Text("Widget görünümü", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(24.dp))

            Preview(selected.value)
            Spacer(Modifier.height(24.dp))

            Text("Arka plan", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.selectableGroup()) {
                OpacityOption.entries.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .selectable(
                                selected = option == selected,
                                onClick = { selected = option },
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(option.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                option.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCancel) { Text("Vazgeç") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onSave(selected.value) }) { Text("Kaydet") }
            }
        }
    }
}

/** Duvar kağıdını andıran bir zemin üzerinde widget'ın kabaca görünümü. */
@Composable
private fun Preview(opacity: Float) {
    val c = MaterialTheme.colorScheme
    val outlined = opacity < 0.99f
    val solid = opacity >= 0.5f
    val wallpaper = Brush.linearGradient(listOf(c.tertiaryContainer, c.primary, c.secondaryContainer))

    Box(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .background(wallpaper, RoundedCornerShape(20.dp))
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(c.surfaceContainer.copy(alpha = c.surfaceContainer.alpha * opacity), RoundedCornerShape(22.dp))
                .padding(8.dp),
        ) {
            val cells = listOf(
                PreviewCell("Şu an", "Öğle", c.primary, if (solid) c.onPrimary else c.primary, c.primary, true),
                PreviewCell("İkindi", "2:13:45", c.primaryContainer, if (solid) c.onPrimaryContainer else c.primary, c.primary, false),
            )
            cells.forEachIndexed { i, cell ->
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .background(cell.fill.copy(alpha = cell.fill.alpha * opacity), shape)
                        .then(if (outlined) Modifier.border(if (cell.strong) 2.dp else 1.dp, cell.border, shape) else Modifier)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(cell.title, style = MaterialTheme.typography.labelMedium, color = cell.text)
                    Text(cell.value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = cell.text)
                }
                if (i != cells.lastIndex) Spacer(Modifier.width(6.dp))
            }
        }
    }
}

private data class PreviewCell(val title: String, val value: String, val fill: Color, val text: Color, val border: Color, val strong: Boolean)
