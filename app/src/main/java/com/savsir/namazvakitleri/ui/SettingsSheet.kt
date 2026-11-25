package com.savsir.namazvakitleri.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savsir.namazvakitleri.data.LocationConfig

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsSheet(
    config: LocationConfig,
    /** GPS sayfasının son bulunan yer adı (alt başlık için). */
    gpsName: String?,
    backgroundLocationAllowed: Boolean,
    onDismiss: () -> Unit,
    onUseGpsChange: (Boolean) -> Unit,
    onBackgroundLocation: () -> Unit,
    onPrimaryChange: (String) -> Unit,
    onRemoveCity: (String) -> Unit,
    onAddCity: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                "Ayarlar",
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.padding(start = 4.dp, bottom = 16.dp),
            )

            UseGpsSwitch(config.useGps, onUseGpsChange)

            AnimatedVisibility(config.useGps) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    BackgroundLocationCard(backgroundLocationAllowed, onBackgroundLocation)
                }
            }

            SectionTitle("Konumlar")
            Text(
                "Sayfalar arasında yana kaydırarak geçebilirsiniz. Bildirimler ve widget seçili konumu kullanır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, bottom = 12.dp),
            )

            val primary = config.effectivePrimaryId
            val count = config.pageIds.size
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                var index = 0
                if (config.useGps) {
                    LocationRow(
                        icon = Icons.Rounded.NearMe,
                        polygonShape = MaterialShapes.Pentagon.toShape(),
                        title = "Bulunduğum konum",
                        subtitle = gpsName,
                        selected = primary == LocationConfig.GPS_ID,
                        shape = groupedShape(index++, count),
                        onSelect = { onPrimaryChange(LocationConfig.GPS_ID) },
                        onRemove = null,
                    )
                }
                config.cities.forEach { city ->
                    LocationRow(
                        icon = Icons.Rounded.LocationCity,
                        polygonShape = MaterialShapes.Cookie6Sided.toShape(),
                        title = city.displayName,
                        subtitle = null,
                        selected = primary == city.ilceId,
                        shape = groupedShape(index++, count),
                        onSelect = { onPrimaryChange(city.ilceId) },
                        onRemove = { onRemoveCity(city.ilceId) },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAddCity,
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Şehir ekle", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UseGpsSwitch(enabled: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (enabled) colors.primaryContainer else colors.surfaceContainerHighest,
        label = "gps",
    )
    Surface(
        checked = enabled,
        onCheckedChange = onChange,
        shape = RoundedCornerShape(32.dp),
        color = container,
        contentColor = if (enabled) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(20.dp)) {
            ShapedIcon(
                icon = Icons.Rounded.NearMe,
                shape = MaterialShapes.Cookie9Sided.toShape(),
                container = if (enabled) colors.primary else colors.surfaceContainerLow,
                tint = if (enabled) colors.onPrimary else colors.onSurfaceVariant,
                size = 48,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Bulunduğum konumu kullan", style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    if (enabled) "İlk sayfada bulunduğunuz yerin vakitleri gösterilir"
                    else "Yalnızca eklediğiniz şehirler gösterilir",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = enabled,
                onCheckedChange = null,
                thumbContent = if (enabled) {
                    { Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null,
            )
        }
    }
}

@Composable
private fun LocationRow(
    icon: ImageVector,
    polygonShape: Shape,
    title: String,
    subtitle: String?,
    selected: Boolean,
    shape: Shape,
    onSelect: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (selected) colors.secondaryContainer else colors.surfaceContainerHigh,
        label = "row",
    )
    Surface(
        selected = selected,
        onClick = onSelect,
        shape = shape,
        color = container,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        ) {
            RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 8.dp))
            ShapedIcon(
                icon = icon,
                shape = polygonShape,
                container = if (selected) colors.secondary else colors.surfaceContainerHighest,
                tint = if (selected) colors.onSecondary else colors.onSurfaceVariant,
                size = 40,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(subtitle, "Bildirim ve widget".takeIf { selected }).joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Kaldır")
                }
            } else {
                Spacer(Modifier.width(48.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BackgroundLocationCard(allowed: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (allowed) colors.secondaryContainer else colors.surfaceContainerHigh,
        label = "bgLocation",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = container,
        contentColor = if (allowed) colors.onSecondaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShapedIcon(
                    icon = Icons.Rounded.MyLocation,
                    shape = MaterialShapes.Pentagon.toShape(),
                    container = if (allowed) colors.secondary else colors.surfaceContainerHighest,
                    tint = if (allowed) colors.onSecondary else colors.onSurfaceVariant,
                    size = 44,
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Konuma her zaman izin ver", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (allowed) "Açık · Değiştirmek için dokunun" else "Kapalı",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (allowed) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.secondary)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Uygulama kapalıyken de konumunuz vakit geçişlerinde kontrol edilir; başka bir şehre " +
                    "gittiğinizde vakitler, bildirimler ve widget kendiliğinden yeni yere göre güncellenir.",
                style = MaterialTheme.typography.bodySmall,
                color = if (allowed) colors.onSecondaryContainer else colors.onSurfaceVariant,
            )
            if (!allowed) {
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = onClick, modifier = Modifier.align(Alignment.End)) {
                    Text("İzin ver")
                }
            }
        }
    }
}

