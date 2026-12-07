package com.savsir.namazvakitleri.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Brightness5
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.savsir.namazvakitleri.MainViewModel
import com.savsir.namazvakitleri.PageState
import com.savsir.namazvakitleri.data.LocationConfig
import com.savsir.namazvakitleri.data.PrayerData
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.data.Schedule
import com.savsir.namazvakitleri.data.schedule
import com.savsir.namazvakitleri.notify.BackgroundRefresh
import com.savsir.namazvakitleri.notify.BackgroundRestrictions
import com.savsir.namazvakitleri.notify.PrayerNotifier
import com.savsir.namazvakitleri.notify.PrayerScheduler
import com.savsir.namazvakitleri.widget.PrayerWidgetReceiver
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val trLocale: Locale = Locale.forLanguageTag("tr-TR")
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val shortDateFormat = DateTimeFormatter.ofPattern("d MMMM", trLocale)
private val miladiDateFormat = DateTimeFormatter.ofPattern("d MMMM EEEE", trLocale)
private val updatedFormat = DateTimeFormatter.ofPattern("d MMMM HH:mm", trLocale)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PrayerScreen(viewModel: MainViewModel) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val pages by viewModel.pages.collectAsStateWithLifecycle()
    val hasPermission by viewModel.hasPermission.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val qiblaLocation by viewModel.qiblaLocation.collectAsStateWithLifecycle()
    val qiblaLoading by viewModel.qiblaLoading.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showQibla by rememberSaveable { mutableStateOf(false) }
    var showMonthly by rememberSaveable { mutableStateOf(false) }
    var scrollToId by remember { mutableStateOf<String?>(null) }

    fun hasLocation() = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

    // İzin ekranlarından dönünce güncellenir
    var notificationsAllowed by remember { mutableStateOf(PrayerNotifier.canPost(context)) }
    var exactAlarmAllowed by remember { mutableStateOf(PrayerScheduler.canScheduleExact(context)) }
    var backgroundLocationAllowed by remember { mutableStateOf(BackgroundRefresh.hasBackgroundLocation(context)) }
    var hasWidgets by remember { mutableStateOf(PrayerWidgetReceiver.hasWidgets(context)) }
    var batteryUnrestricted by remember { mutableStateOf(BackgroundRestrictions.isIgnoringBatteryOptimizations(context)) }
    var vendorHintDismissed by remember { mutableStateOf(BackgroundRestrictions.isVendorHintDismissed(context)) }
    LifecycleResumeEffect(Unit) {
        backgroundLocationAllowed = BackgroundRefresh.hasBackgroundLocation(context)
        notificationsAllowed = PrayerNotifier.canPost(context)
        exactAlarmAllowed = PrayerScheduler.canScheduleExact(context)
        hasWidgets = PrayerWidgetReceiver.hasWidgets(context)
        batteryUnrestricted = BackgroundRestrictions.isIgnoringBatteryOptimizations(context)
        viewModel.syncLocationPermission(hasLocation())
        viewModel.rescheduleNotifications()
        onPauseOrDispose { }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        notificationsAllowed = PrayerNotifier.canPost(context)
        backgroundLocationAllowed = BackgroundRefresh.hasBackgroundLocation(context)
        viewModel.onPermissionResult(result[Manifest.permission.ACCESS_COARSE_LOCATION] ?: hasLocation())
    }

    fun requestExactAlarm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.startActivity(
                Intent(SystemSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
            )
        }
    }

    fun openNotificationSettings() {
        context.startActivity(
            Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsAllowed = PrayerNotifier.canPost(context)
        // Kalıcı olarak reddedildiyse sistem penceresi çıkmaz; ayarlara yönlendir
        if (!granted) openNotificationSettings()
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
        )
    }

    // Android 11+ arka plan konum isteği sistemi doğrudan uygulamanın konum izni sayfasına götürür.
    // Sonuç anında (sayfa açılmadan) dönerse izin kalıcı olarak reddedilmiştir; ayarlara yönlendir.
    var backgroundRequestedAt by remember { mutableStateOf(0L) }
    val backgroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        backgroundLocationAllowed = BackgroundRefresh.hasBackgroundLocation(context)
        if (!granted && System.currentTimeMillis() - backgroundRequestedAt < 500) openAppSettings()
    }

    fun requestBackgroundLocation() {
        when {
            // Zaten açıksa: kapatmak/değiştirmek için ayarlara git
            backgroundLocationAllowed -> openAppSettings()
            // Önce "uygulamayı kullanırken" izni gerekli
            !BackgroundRefresh.hasForegroundLocation(context) ->
                permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                backgroundRequestedAt = System.currentTimeMillis()
                backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
        }
    }

    /** Konum izni (GPS sayfası açıksa) ve bildirim izni (bildirimler açıksa) tek seferde istenir. */
    fun requestPermissions() {
        val missing = buildList {
            if (config.useGps && !hasLocation()) add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (settings.enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isEmpty()) viewModel.onPermissionResult(hasLocation())
        else permissionLauncher.launch(missing.toTypedArray())
    }

    LaunchedEffect(Unit) { requestPermissions() }

    // ---- Sayfalar (bottom sheet'ler) ----

    if (showNotifications) {
        NotificationSheet(
            settings = settings,
            notificationsAllowed = notificationsAllowed,
            exactAlarmAllowed = exactAlarmAllowed,
            onDismiss = { showNotifications = false },
            onEnabledChange = { on ->
                viewModel.setNotificationsEnabled(on)
                if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOngoingChange = { on ->
                viewModel.setOngoingNotification(on)
                if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onPrayerChange = viewModel::setPrayerNotification,
            onReminderChange = viewModel::setReminderMinutes,
            onFixNotificationPermission = {
                val permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                // İzin verili ama bildirimler ayarlardan kapatılmışsa doğrudan ayarlara git
                if (permissionGranted) openNotificationSettings()
                else notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onFixExactAlarm = ::requestExactAlarm,
        )
    }

    if (showQibla) {
        QiblaSheet(
            location = qiblaLocation,
            loading = qiblaLoading,
            hasPermission = hasPermission,
            onLocate = viewModel::locateForQibla,
            onRequestPermission = {
                permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            onDismiss = { showQibla = false },
        )
    }

    if (showSettings) {
        SettingsSheet(
            config = config,
            gpsName = pages[LocationConfig.GPS_ID]?.data?.locationName,
            backgroundLocationAllowed = backgroundLocationAllowed,
            onDismiss = { showSettings = false },
            onUseGpsChange = { on ->
                viewModel.setUseGps(on)
                if (on && !hasLocation()) {
                    permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            },
            onBackgroundLocation = ::requestBackgroundLocation,
            onPrimaryChange = viewModel::setPrimary,
            onRemoveCity = viewModel::removeCity,
            onAddCity = { showPicker = true },
        )
    }

    if (showPicker) {
        CityPickerSheet(
            loadUlkeler = viewModel::ulkeler,
            loadSehirler = viewModel::sehirler,
            loadIlceler = viewModel::ilceler,
            onDismiss = { showPicker = false },
            onPick = { city ->
                viewModel.addCity(city)
                showPicker = false
                showSettings = false
                scrollToId = city.ilceId
            },
        )
    }

    // Saniyede bir güncellenen saat
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }

    val pageIds = config.pageIds
    val currentIds by rememberUpdatedState(pageIds)
    val pagerState = rememberPagerState { currentIds.size }

    // Yeni eklenen şehrin sayfasına kaydır
    LaunchedEffect(scrollToId, pageIds) {
        val index = scrollToId?.let(pageIds::indexOf) ?: -1
        if (index >= 0) {
            pagerState.animateScrollToPage(index)
            scrollToId = null
        }
    }

    if (showMonthly) {
        val activeData = pages[pageIds.getOrNull(pagerState.currentPage)]?.data
        if (activeData != null) {
            MonthlyScheduleSheet(
                locationName = activeData.locationName,
                days = activeData.days,
                today = now.toLocalDate(),
                onDismiss = { showMonthly = false },
            )
        } else {
            LaunchedEffect(Unit) { showMonthly = false }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopRow(
                pageIds = pageIds,
                currentPage = pagerState.currentPage,
                notificationsOn = (settings.enabled || settings.ongoing) && notificationsAllowed,
                onAddCity = { showPicker = true },
                onQibla = { showQibla = true },
                onNotifications = { showNotifications = true },
                onSettings = { showSettings = true },
            )
        },
    ) { inner ->
        if (pageIds.isEmpty()) {
            CenteredMessage(
                inner = inner,
                icon = Icons.Rounded.AddLocationAlt,
                title = "Konum ekleyin",
                body = "Bulunduğunuz konumu kullanmayı açın ya da vakitlerini görmek istediğiniz bir şehir ekleyin.",
                action = "Şehir ekle",
                onAction = { showPicker = true },
            )
            return@Scaffold
        }

        // Widget ya da bildirim varsa uygulama arka planda alarmla uyanmak zorunda; pil optimizasyonu
        // ve üreticinin dondurması bu alarmları saatlerce bekletebiliyor
        val vendor = BackgroundRestrictions.vendor
        val vendorPending = vendor != null && !vendorHintDismissed
        val backgroundHint = if ((hasWidgets || settings.enabled || settings.ongoing) && (!batteryUnrestricted || vendorPending)) {
            BackgroundHint(
                vendorInstructions = vendor?.instructions?.takeIf { vendorPending },
                onBattery = if (batteryUnrestricted) null else {
                    { BackgroundRestrictions.requestIgnoreBatteryOptimizations(context) }
                },
                onVendor = if (vendorPending) {
                    { BackgroundRestrictions.openVendorSettings(context) }
                } else null,
                onDismiss = if (vendorPending) {
                    {
                        BackgroundRestrictions.dismissVendorHint(context)
                        vendorHintDismissed = true
                    }
                } else null,
            )
        } else null

        HorizontalPager(
            state = pagerState,
            key = { index -> currentIds.getOrElse(index) { "?$index" } },
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            val id = currentIds.getOrNull(index) ?: return@HorizontalPager
            val page = pages[id] ?: PageState(id)
            LocationPage(
                inner = inner,
                page = page,
                now = now,
                hasPermission = hasPermission,
                hasWidgets = hasWidgets,
                onRequestPermission = ::requestPermissions,
                onRefresh = {
                    if (page.isGps && !hasPermission) requestPermissions()
                    else viewModel.refresh(id, force = true)
                },
                onStale = { viewModel.refresh(id) },
                onShowMonthly = { showMonthly = true },
                // Widget ve kalıcı bildirim vakit geçişinde tam alarmla yenilenir; izin yoksa gecikebilir
                onFixWidgetAlarm = if ((hasWidgets || settings.ongoing) && !exactAlarmAllowed) ::requestExactAlarm else null,
                backgroundHint = backgroundHint,
            )
        }
    }
}

/** Üst satır: hava durumu uygulamalarındaki gibi sayfa göstergesi + bildirim ve ayarlar düğmeleri. */
@Composable
private fun TopRow(
    pageIds: List<String>,
    currentPage: Int,
    notificationsOn: Boolean,
    onAddCity: () -> Unit,
    onQibla: () -> Unit,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 24.dp, end = 16.dp, top = 8.dp),
    ) {
        if (pageIds.size > 1) {
            PageIndicator(pageIds, currentPage)
        }
        Spacer(Modifier.weight(1f))
        FilledTonalIconButton(onClick = onAddCity) {
            Icon(Icons.Rounded.Add, contentDescription = "Konum ekle")
        }
        FilledTonalIconButton(onClick = onQibla) {
            Icon(Icons.Rounded.Explore, contentDescription = "Kıble pusulası")
        }
        FilledTonalIconButton(onClick = onNotifications) {
            Icon(
                if (notificationsOn) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                contentDescription = "Bildirimler",
            )
        }
        FilledTonalIconButton(onClick = onSettings) {
            Icon(Icons.Rounded.Settings, contentDescription = "Ayarlar")
        }
    }
}

@Composable
private fun PageIndicator(pageIds: List<String>, currentPage: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        pageIds.forEachIndexed { index, id ->
            val selected = index == currentPage
            val color by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                label = "dot",
            )
            if (id == LocationConfig.GPS_ID) {
                // Bulunulan konum sayfası ok simgesiyle gösterilir
                Icon(
                    Icons.Rounded.NearMe,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(if (selected) 16.dp else 12.dp),
                )
            } else {
                val width by animateDpAsState(if (selected) 20.dp else 8.dp, label = "dotWidth")
                Box(
                    Modifier
                        .height(8.dp)
                        .width(width)
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LocationPage(
    inner: PaddingValues,
    page: PageState,
    now: LocalDateTime,
    hasPermission: Boolean,
    hasWidgets: Boolean,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onStale: () -> Unit,
    onShowMonthly: () -> Unit,
    onFixWidgetAlarm: (() -> Unit)?,
    backgroundHint: BackgroundHint?,
) {
    val data = page.data
    val sched = remember(data, now) { data?.let { schedule(it, now) } }

    // Gün değişti ve elde o güne ait veri yoksa yeniden çek
    LaunchedEffect(data != null && sched == null, hasPermission) {
        if (data != null && sched == null && (!page.isGps || hasPermission)) onStale()
    }

    when {
        data == null && page.loading -> CenteredLoading(inner)
        data == null && page.isGps && !hasPermission && page.error == null -> CenteredMessage(
            inner = inner,
            icon = Icons.Rounded.MyLocation,
            title = "Konum izni gerekli",
            body = "Bulunduğunuz yerin namaz vakitlerini gösterebilmek için yaklaşık konumunuza ihtiyaç var. " +
                "İsterseniz ayarlardan sabit bir şehir de ekleyebilirsiniz.",
            action = "İzin ver",
            onAction = onRequestPermission,
        )
        data == null -> CenteredMessage(
            inner = inner,
            icon = Icons.Rounded.CloudOff,
            title = "Vakitler alınamadı",
            body = page.error ?: "Bilinmeyen bir hata oluştu.",
            action = "Tekrar dene",
            onAction = onRefresh,
        )
        else -> PrayerContent(
            inner = inner,
            data = data,
            schedule = sched,
            now = now,
            loading = page.loading,
            error = page.error,
            isGps = page.isGps,
            hasWidgets = hasWidgets,
            onRefresh = onRefresh,
            onShowMonthly = onShowMonthly,
            onFixWidgetAlarm = onFixWidgetAlarm,
            backgroundHint = backgroundHint,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PrayerContent(
    inner: PaddingValues,
    data: PrayerData,
    schedule: Schedule?,
    now: LocalDateTime,
    loading: Boolean,
    error: String?,
    isGps: Boolean,
    hasWidgets: Boolean,
    onRefresh: () -> Unit,
    onShowMonthly: () -> Unit,
    onFixWidgetAlarm: (() -> Unit)?,
    backgroundHint: BackgroundHint?,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = inner.calculateTopPadding() + 4.dp,
            bottom = inner.calculateBottomPadding() + 24.dp,
        ),
    ) {
        item(key = "header") {
            LocationHeader(data, now.toLocalDate(), loading, isGps, onRefresh)
        }

        if (onFixWidgetAlarm != null) {
            item(key = "widgetAlarm") {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (hasWidgets) "Tam zamanlı alarm izni yok; widget vakit geçişlerinde geç güncellenebilir."
                            else "Tam zamanlı alarm izni yok; sayaç ve bildirimler vakit geçişlerinde gecikebilir.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onFixWidgetAlarm) { Text("İzin ver") }
                    }
                }
            }
        }

        if (backgroundHint != null) {
            item(key = "background") { BackgroundBanner(backgroundHint) }
        }

        if (error != null) {
            item(key = "error") {
                // Bugünün verisi elimizdeyse bu bir uyarıdır, değilse gerçek bir hata
                val offline = schedule != null
                Surface(
                    color = if (offline) MaterialTheme.colorScheme.tertiaryContainer
                    else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (offline) MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (offline) "Güncellenemedi, kayıtlı vakitler gösteriliyor."
                            else "Güncellenemedi: $error",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        if (schedule == null) {
            item(key = "stale") {
                Text(
                    if (loading) "Bugüne ait vakitler yükleniyor…"
                    else "Bugün için kayıtlı vakit yok. İnternete bağlanıp yenileyin.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
            return@LazyColumn
        }

        item(key = "next") {
            NextPrayerCard(schedule, now)
            Spacer(Modifier.height(28.dp))
        }

        item(key = "title") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp),
            ) {
                Text(
                    "Bugünün vakitleri",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (data.days.isNotEmpty()) {
                    TextButton(onClick = onShowMonthly) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Aylık")
                    }
                }
            }
        }

        val times = schedule.today.times
        itemsIndexed(times, key = { _, t -> t.type.name }) { index, prayer ->
            PrayerRow(
                type = prayer.type,
                time = prayer.time.format(timeFormat),
                state = when {
                    prayer.type == schedule.current -> RowState.Current
                    schedule.today.at(prayer.type).isBefore(now) -> RowState.Past
                    else -> RowState.Upcoming
                },
                shape = groupedShape(index, times.size),
            )
            if (index != times.lastIndex) Spacer(Modifier.height(3.dp))
        }

        item(key = "source") {
            val info = buildList {
                if (isGps && !data.matchedDistrict.isNullOrBlank()) {
                    add("Kaynak: ${data.source} (${data.matchedDistrict})")
                } else {
                    add("Kaynak: ${data.source}")
                }
                if (data.updatedAt > 0) {
                    val updated = Instant.ofEpochMilli(data.updatedAt).atZone(ZoneId.systemDefault())
                    add("Son güncelleme: ${updated.format(updatedFormat)}")
                }
                data.lastDate?.let { add("${it.format(shortDateFormat)} tarihine kadar internetsiz kullanılabilir") }
            }
            Text(
                info.joinToString("\n"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            )
        }
    }
}

// ---- Konum başlığı ----------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LocationHeader(
    data: PrayerData,
    today: LocalDate,
    loading: Boolean,
    isGps: Boolean,
    onRefresh: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 20.dp, top = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (isGps) Icons.Rounded.NearMe else Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    data.locationName,
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                today.format(miladiDateFormat),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 34.dp, top = 2.dp),
            )
        }
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (loading) {
                LoadingIndicator(Modifier.size(40.dp))
            } else {
                FilledTonalIconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Yenile")
                }
            }
        }
    }
}

// ---- Sıradaki vakit kartı ---------------------------------------------------------------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NextPrayerCard(schedule: Schedule, now: LocalDateTime) {
    val remaining = Duration.between(now, schedule.nextAt).coerceAtLeast(Duration.ZERO)
    val total = Duration.between(schedule.previousAt, schedule.nextAt).seconds.coerceAtLeast(1)
    val progress = (1f - remaining.seconds.toFloat() / total).coerceIn(0f, 1f)

    val rotation by rememberInfiniteTransition(label = "spin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(40_000, easing = LinearEasing), RepeatMode.Restart),
        label = "rotation",
    )

    Card(
        shape = RoundedCornerShape(36.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box {
            // Dekoratif dönen şekil
            Box(
                Modifier
                    .size(200.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 56.dp, y = (-48).dp)
                    .rotate(rotation)
                    .clip(MaterialShapes.Cookie12Sided.toShape())
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            )

            Column(Modifier.padding(24.dp)) {
                Text(
                    "Sıradaki vakit",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedContent(
                        targetState = schedule.nextType,
                        transitionSpec = {
                            (slideInVertically { it / 2 } + fadeIn()) togetherWith fadeOut()
                        },
                        label = "nextName",
                    ) { type ->
                        Text(type.label, style = MaterialTheme.typography.displaySmallEmphasized)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        schedule.nextAt.format(timeFormat),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.alpha(0.8f).padding(bottom = 4.dp),
                    )
                }

                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        formatCountdown(remaining),
                        style = MaterialTheme.typography.displayLargeEmphasized.copy(
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "kaldı",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.alpha(0.8f).padding(bottom = 8.dp),
                    )
                }

                Spacer(Modifier.height(20.dp))
                LinearWavyProgressIndicator(
                    progress = { progress },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    modifier = Modifier.fillMaxWidth().height(14.dp),
                )
            }
        }
    }
}

// Duration.toMinutesPart() vb. API 31 gerektirdiği için elle hesaplanıyor
private fun formatCountdown(d: Duration): String {
    val s = d.seconds
    return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60)
}

// ---- Vakit satırları --------------------------------------------------------------------------

private enum class RowState { Past, Current, Upcoming }

/** Expressive gruplu liste: dış köşeler büyük, iç köşeler küçük. */
internal fun groupedShape(index: Int, count: Int): Shape {
    val big = 28.dp
    val small = 6.dp
    return RoundedCornerShape(
        topStart = if (index == 0) big else small,
        topEnd = if (index == 0) big else small,
        bottomStart = if (index == count - 1) big else small,
        bottomEnd = if (index == count - 1) big else small,
    )
}

internal fun PrayerType.icon(): ImageVector = when (this) {
    PrayerType.IMSAK -> Icons.Rounded.Bedtime
    PrayerType.GUNES -> Icons.Rounded.WbTwilight
    PrayerType.OGLE -> Icons.Rounded.WbSunny
    PrayerType.IKINDI -> Icons.Rounded.Brightness5
    PrayerType.AKSAM -> Icons.Rounded.NightsStay
    PrayerType.YATSI -> Icons.Rounded.DarkMode
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun PrayerType.polygon(): RoundedPolygon = when (this) {
    PrayerType.IMSAK -> MaterialShapes.Cookie4Sided
    PrayerType.GUNES -> MaterialShapes.Sunny
    PrayerType.OGLE -> MaterialShapes.Cookie9Sided
    PrayerType.IKINDI -> MaterialShapes.Flower
    PrayerType.AKSAM -> MaterialShapes.Clover4Leaf
    PrayerType.YATSI -> MaterialShapes.Cookie6Sided
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PrayerRow(type: PrayerType, time: String, state: RowState, shape: Shape) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (state == RowState.Current) colors.secondaryContainer else colors.surfaceContainerHigh,
        label = "container",
    )
    val iconContainer by animateColorAsState(
        if (state == RowState.Current) colors.secondary else colors.surfaceContainerHighest,
        label = "iconContainer",
    )
    val iconTint = if (state == RowState.Current) colors.onSecondary else colors.onSurfaceVariant
    val content = if (state == RowState.Current) colors.onSecondaryContainer else colors.onSurface

    Surface(
        color = container,
        contentColor = content,
        shape = shape,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .alpha(if (state == RowState.Past) 0.6f else 1f)
                .padding(horizontal = 16.dp, vertical = if (state == RowState.Current) 20.dp else 14.dp),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(type.polygon().toShape())
                    .background(iconContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(type.icon(), contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    type.label,
                    style = if (state == RowState.Current) MaterialTheme.typography.titleLargeEmphasized
                    else MaterialTheme.typography.titleMedium,
                )
                AnimatedVisibility(state == RowState.Current) {
                    Text(
                        "Şu anki vakit",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondary,
                    )
                }
            }
            Text(
                time,
                style = if (state == RowState.Current) MaterialTheme.typography.headlineMediumEmphasized
                else MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
            )
        }
    }
}

// ---- Boş / hata durumları ---------------------------------------------------------------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CenteredLoading(inner: PaddingValues) {
    Column(
        Modifier.fillMaxSize().padding(inner),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ContainedLoadingIndicator(Modifier.size(72.dp))
        Spacer(Modifier.height(20.dp))
        Text("Konum ve vakitler alınıyor…", style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CenteredMessage(
    inner: PaddingValues,
    icon: ImageVector,
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(inner).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(96.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAction) { Text(action) }
    }
}

/** Arka plan kısıtlaması uyarısı; null olan eylemin düğmesi gösterilmez. */
private class BackgroundHint(
    val vendorInstructions: String?,
    val onBattery: (() -> Unit)?,
    val onVendor: (() -> Unit)?,
    val onDismiss: (() -> Unit)?,
)

@Composable
private fun BackgroundBanner(hint: BackgroundHint) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                Icon(Icons.Rounded.BatteryAlert, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    "Arka planda çalışma kısıtlı olabilir",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    append("Telefon uygulamayı arka planda durdurursa widget vakit geçişlerinde güncellenmez ")
                    append("ve bildirimler gecikir.")
                    if (hint.onBattery != null) append(" Pil optimizasyonunu yoksayın.")
                    hint.vendorInstructions?.let { append(" Ayrıca üretici ayarlarında: ").append(it) }
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(end = 8.dp),
            )
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                hint.onDismiss?.let { TextButton(onClick = it) { Text("Yaptım") } }
                hint.onVendor?.let { TextButton(onClick = it) { Text("Üretici ayarı") } }
                hint.onBattery?.let { TextButton(onClick = it) { Text("Pil optimizasyonu") } }
            }
        }
    }
}
