package com.savsir.namazvakitleri.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.savsir.namazvakitleri.data.PrayerDay
import com.savsir.namazvakitleri.data.PrayerType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val trLocale: Locale = Locale.forLanguageTag("tr-TR")
private val shortFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", trLocale)
private val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM EEEE", trLocale)
private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MonthlyScheduleSheet(
    locationName: String,
    days: List<PrayerDay>,
    today: LocalDate,
    onDismiss: () -> Unit,
) {
    val upcoming = remember(days, today) {
        days.filter { !it.date.isBefore(today) }.sortedBy { it.date }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxHeight(0.92f).padding(horizontal = 20.dp)) {
            Text(
                "Aylık vakitler",
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.padding(start = 4.dp),
            )
            val subtitle = if (upcoming.isNotEmpty()) {
                val first = upcoming.first().date
                val last = upcoming.last().date
                "$locationName · ${first.format(shortFmt)} – ${last.format(shortFmt)}"
            } else {
                locationName
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 16.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                PrayerType.entries.forEach { type ->
                    Text(
                        type.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(upcoming, key = { _, d -> d.date.toString() }) { index, day ->
                    val isToday = day.date == today
                    Surface(
                        shape = groupedShape(index, upcoming.size),
                        color = if (isToday) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    day.date.format(dayFmt),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                                )
                                if (isToday) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Text(
                                            "Bugün",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth()) {
                                val timeByType = remember(day) { day.times.associate { it.type to it.time } }
                                PrayerType.entries.forEach { type ->
                                    Text(
                                        timeByType[type]?.format(timeFmt) ?: "--:--",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum",
                                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
