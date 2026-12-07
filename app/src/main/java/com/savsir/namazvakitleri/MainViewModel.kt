package com.savsir.namazvakitleri

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.savsir.namazvakitleri.data.DiyanetApi
import com.savsir.namazvakitleri.data.Ilce
import com.savsir.namazvakitleri.data.LocationConfig
import com.savsir.namazvakitleri.data.LocationProvider
import com.savsir.namazvakitleri.data.LocationStore
import com.savsir.namazvakitleri.data.PrayerData
import com.savsir.namazvakitleri.data.PrayerRepository
import com.savsir.namazvakitleri.data.PrayerType
import com.savsir.namazvakitleri.data.QiblaLocation
import com.savsir.namazvakitleri.data.SavedCity
import com.savsir.namazvakitleri.data.Sehir
import com.savsir.namazvakitleri.data.Ulke
import com.savsir.namazvakitleri.notify.NotificationSettings
import com.savsir.namazvakitleri.notify.PrayerNotifier
import com.savsir.namazvakitleri.notify.PrayerScheduler
import com.savsir.namazvakitleri.notify.SettingsStore
import com.savsir.namazvakitleri.widget.PrayerWidgetReceiver
import com.savsir.namazvakitleri.widget.WidgetPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Yana kaydırılan sayfalardan birinin durumu (GPS ya da sabit şehir). */
data class PageState(
    val id: String,
    val data: PrayerData? = null,
    val loading: Boolean = false,
    val error: String? = null,
) {
    val isGps: Boolean get() = id == LocationConfig.GPS_ID
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = PrayerRepository(app)
    private val locationProvider = LocationProvider(app)

    private val locationStore = LocationStore(app)
    val config: StateFlow<LocationConfig> = locationStore.state

    private val settingsStore = SettingsStore(app)
    val settings: StateFlow<NotificationSettings> = settingsStore.state

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private val _pages = MutableStateFlow(
        buildMap {
            put(LocationConfig.GPS_ID, PageState(LocationConfig.GPS_ID, repository.cached()))
            locationStore.current.cities.forEach { put(it.ilceId, PageState(it.ilceId, repository.cachedCity(it.ilceId))) }
        },
    )
    val pages: StateFlow<Map<String, PageState>> = _pages.asStateFlow()

    private val jobs = mutableMapOf<String, Job>()

    init {
        PrayerNotifier.ensureChannels(app)
        PrayerScheduler.reschedule(app)
        PrayerNotifier.updateOngoing(app)
        // Sabit şehirler konum izni beklemeden yüklenir (gerekmedikçe ağa çıkılmaz)
        locationStore.current.cities.forEach { refreshCity(it) }
    }

    // ---- Bildirim ayarları ------------------------------------------------------------------

    fun setNotificationsEnabled(enabled: Boolean) = updateSettings { it.copy(enabled = enabled) }

    fun setOngoingNotification(enabled: Boolean) {
        settingsStore.update { it.copy(ongoing = enabled) }
        PrayerScheduler.reschedule(getApplication())
        PrayerNotifier.updateOngoing(getApplication())
    }

    fun setPrayerNotification(type: PrayerType, on: Boolean) =
        updateSettings { it.copy(prayers = if (on) it.prayers + type else it.prayers - type) }

    fun setReminderMinutes(minutes: Int) = updateSettings { it.copy(reminderMinutes = minutes) }

    /** İzin ekranından dönüldüğünde alarmı yeni izin durumuna göre yeniden kur. */
    fun rescheduleNotifications() {
        PrayerScheduler.reschedule(getApplication())
        PrayerNotifier.updateOngoing(getApplication())
    }

    private fun updateSettings(transform: (NotificationSettings) -> NotificationSettings) {
        settingsStore.update(transform)
        PrayerScheduler.reschedule(getApplication())
    }

    // ---- Konumlar ---------------------------------------------------------------------------

    fun setUseGps(on: Boolean) {
        locationStore.update { it.copy(useGps = on) }
        if (on && _hasPermission.value) refreshGps()
        onPrimaryChanged()
    }

    fun setPrimary(id: String) {
        locationStore.update { it.copy(primaryId = id) }
        onPrimaryChanged()
    }

    fun addCity(city: SavedCity) {
        if (locationStore.current.cities.none { it.ilceId == city.ilceId }) {
            locationStore.update { it.copy(cities = it.cities + city) }
            _pages.update { it + (city.ilceId to PageState(city.ilceId)) }
        }
        refreshCity(city)
        onPrimaryChanged()
    }

    fun removeCity(ilceId: String) {
        jobs.remove(ilceId)?.cancel()
        locationStore.update { c -> c.copy(cities = c.cities.filterNot { it.ilceId == ilceId }) }
        repository.deleteCity(ilceId)
        _pages.update { it - ilceId }
        onPrimaryChanged()
    }

    // Diyanet ülke/şehir/ilçe listeleri (şehir seçici için, oturum boyunca bellekte)
    private var ulkeCache: List<Ulke>? = null
    private val sehirCache = mutableMapOf<String, List<Sehir>>()
    private val ilceCache = mutableMapOf<String, List<Ilce>>()

    suspend fun ulkeler(): List<Ulke> = ulkeCache ?: DiyanetApi.ulkeler().also { ulkeCache = it }
    suspend fun sehirler(ulkeId: String): List<Sehir> =
        sehirCache[ulkeId] ?: DiyanetApi.sehirler(ulkeId).also { sehirCache[ulkeId] = it }
    suspend fun ilceler(sehirId: String): List<Ilce> =
        ilceCache[sehirId] ?: DiyanetApi.ilceler(sehirId).also { ilceCache[sehirId] = it }

    // ---- Kıble -------------------------------------------------------------------------------

    private val _qiblaLocation = MutableStateFlow<QiblaLocation?>(null)
    val qiblaLocation: StateFlow<QiblaLocation?> = _qiblaLocation.asStateFlow()

    private val _qiblaLoading = MutableStateFlow(false)
    val qiblaLoading: StateFlow<Boolean> = _qiblaLoading.asStateFlow()

    private var qiblaJob: Job? = null

    /** Kıble için canlı konum alınır; alınamazsa son kayıtlı GPS konumu kullanılır. */
    fun locateForQibla() {
        if (qiblaJob?.isActive == true) return
        val fallback = repository.cachedCoordinates()?.let { (lat, lon) -> QiblaLocation(lat, lon, fromCache = true) }
        if (!_hasPermission.value) {
            if (_qiblaLocation.value == null) _qiblaLocation.value = fallback
            return
        }
        qiblaJob = viewModelScope.launch {
            _qiblaLoading.value = true
            try {
                val loc = locationProvider.coordinates()
                _qiblaLocation.value = QiblaLocation(loc.latitude, loc.longitude)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_qiblaLocation.value == null) _qiblaLocation.value = fallback
            } finally {
                _qiblaLoading.value = false
            }
        }
    }

    // ---- Vakit verisi -----------------------------------------------------------------------

    fun onPermissionResult(granted: Boolean) {
        _hasPermission.value = granted
        if (granted && locationStore.current.useGps) refreshGps()
    }

    fun syncLocationPermission(granted: Boolean) {
        val newlyGranted = granted && !_hasPermission.value
        _hasPermission.value = granted
        if (newlyGranted && locationStore.current.useGps) refreshGps()
    }

    fun refresh(id: String, force: Boolean = false) {
        if (id == LocationConfig.GPS_ID) {
            refreshGps(force)
        } else {
            locationStore.current.cities.firstOrNull { it.ilceId == id }?.let { refreshCity(it, force) }
        }
    }

    private fun refreshGps(force: Boolean = false) =
        launchLoad(LocationConfig.GPS_ID) { repository.load(locationProvider.current(), force) }

    private fun refreshCity(city: SavedCity, force: Boolean = false) =
        launchLoad(city.ilceId) { repository.loadCity(city, force) }

    private fun launchLoad(id: String, block: suspend () -> PrayerData) {
        if (jobs[id]?.isActive == true) return
        jobs[id] = viewModelScope.launch {
            setPage(id) { it.copy(loading = true, error = null) }
            try {
                val data = block()
                setPage(id) { it.copy(loading = false, data = data) }
                if (id == locationStore.current.effectivePrimaryId) {
                    onPrimaryChanged()
                } else if (id in WidgetPrefs.allActiveLocationIds(getApplication())) {
                    PrayerScheduler.reschedule(getApplication())
                    PrayerWidgetReceiver.refresh(getApplication())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setPage(id) {
                    it.copy(loading = false, error = e.message ?: "Vakitler alınamadı. İnternet bağlantınızı kontrol edin.")
                }
            }
        }
    }

    private fun setPage(id: String, transform: (PageState) -> PageState) {
        _pages.update { pages -> pages + (id to transform(pages[id] ?: PageState(id))) }
    }

    /** Bildirimler ve widget ana konumu kullandığından, ana konum ya da verisi değişince yenilenir. */
    private fun onPrimaryChanged() {
        PrayerScheduler.reschedule(getApplication())
        PrayerNotifier.updateOngoing(getApplication())
        PrayerWidgetReceiver.refresh(getApplication())
    }
}
