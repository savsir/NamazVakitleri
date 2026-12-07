package com.savsir.namazvakitleri.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.notify.NotificationSettings

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NotificationSheet(
    settings: NotificationSettings,
    notificationsAllowed: Boolean,
    exactAlarmAllowed: Boolean,
    onDismiss: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onOngoingChange: (Boolean) -> Unit,
    onPrayerChange: (PrayerType, Boolean) -> Unit,
    onReminderChange: (Int) -> Unit,
    onFixNotificationPermission: () -> Unit,
    onFixExactAlarm: () -> Unit,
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
                "Bildirimler",
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.padding(start = 4.dp, bottom = 16.dp),
            )

            MasterSwitch(settings.enabled, onEnabledChange)
            Spacer(Modifier.height(10.dp))
            OngoingSwitch(enabled = settings.ongoing, onChange = onOngoingChange)

            AnimatedVisibility((settings.enabled || settings.ongoing) && !notificationsAllowed) {
                Warning(
                    text = "Bildirim izni kapalı; bildirimler gösterilemiyor.",
                    action = "İzni aç",
                    onAction = onFixNotificationPermission,
                )
            }
            AnimatedVisibility((settings.enabled || settings.ongoing) && !exactAlarmAllowed) {
                Warning(
                    text = "Tam zamanlı alarm izni yok; bildirimler birkaç dakika gecikebilir.",
                    action = "İzin ver",
                    onAction = onFixExactAlarm,
                )
            }

            val sectionAlpha = if (settings.enabled) 1f else 0.45f

            SectionTitle("Bildirim gönderilecek vakitler", Modifier.alpha(sectionAlpha))
            Column(Modifier.alpha(sectionAlpha), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PrayerType.entries.forEachIndexed { index, type ->
                    PrayerSwitchRow(
                        type = type,
                        checked = type in settings.prayers,
                        enabled = settings.enabled,
                        index = index,
                        onChange = { onPrayerChange(type, it) },
                    )
                }
            }

            SectionTitle("Vakitten önce hatırlat", Modifier.alpha(sectionAlpha))
            ReminderSelector(
                selected = settings.reminderMinutes,
                enabled = settings.enabled,
                onSelect = onReminderChange,
                modifier = Modifier.alpha(sectionAlpha),
            )
            Text(
                if (settings.reminderMinutes == 0) "Yalnızca vakit girdiğinde bildirim gönderilir."
                else "Seçili her vakitten ${settings.reminderMinutes} dakika önce ayrıca hatırlatılır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 8.dp).alpha(sectionAlpha),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MasterSwitch(enabled: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (enabled) colors.primaryContainer else colors.surfaceContainerHighest,
        label = "master",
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
                icon = if (enabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                shape = MaterialShapes.Cookie9Sided.toShape(),
                container = if (enabled) colors.primary else colors.surfaceContainerLow,
                tint = if (enabled) colors.onPrimary else colors.onSurfaceVariant,
                size = 48,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Vakit bildirimleri", style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    if (enabled) "Açık" else "Kapalı",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OngoingSwitch(enabled: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (enabled) colors.secondaryContainer else colors.surfaceContainerHigh,
        label = "ongoing",
    )
    Surface(
        checked = enabled,
        onCheckedChange = onChange,
        shape = RoundedCornerShape(24.dp),
        color = container,
        contentColor = if (enabled) colors.onSecondaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            ShapedIcon(
                icon = Icons.Rounded.Schedule,
                shape = MaterialShapes.Cookie6Sided.toShape(),
                container = if (enabled) colors.secondary else colors.surfaceContainerHighest,
                tint = if (enabled) colors.onSecondary else colors.onSurfaceVariant,
                size = 44,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Kalıcı bildirim", style = MaterialTheme.typography.titleMediumEmphasized)
                Text(
                    "Bildirim panelinde sıradaki vakti ve kalan süreyi sessizce gösterir",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) colors.onSecondaryContainer else colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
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
private fun Warning(text: String, action: String, onAction: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onAction) { Text(action) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMediumEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 8.dp, top = 28.dp, bottom = 12.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PrayerSwitchRow(
    type: PrayerType,
    checked: Boolean,
    enabled: Boolean,
    index: Int,
    onChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        shape = groupedShape(index, PrayerType.entries.size),
        color = colors.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            ShapedIcon(
                icon = type.icon(),
                shape = type.polygon().toShape(),
                container = if (checked) colors.secondaryContainer else colors.surfaceContainerHighest,
                tint = if (checked) colors.onSecondaryContainer else colors.onSurfaceVariant,
                size = 40,
            )
            Spacer(Modifier.width(16.dp))
            Text(type.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent = if (checked) {
                    { Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReminderSelector(
    selected: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = NotificationSettings.reminderOptions
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, minutes ->
            ToggleButton(
                checked = selected == minutes,
                onCheckedChange = { onSelect(minutes) },
                enabled = enabled,
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text(if (minutes == 0) "Kapalı" else "$minutes dk", maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
internal fun ShapedIcon(
    icon: ImageVector,
    shape: androidx.compose.ui.graphics.Shape,
    container: androidx.compose.ui.graphics.Color,
    tint: androidx.compose.ui.graphics.Color,
    size: Int,
) {
    Box(
        Modifier.size(size.dp).clip(shape).background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.5f).dp))
    }
}
