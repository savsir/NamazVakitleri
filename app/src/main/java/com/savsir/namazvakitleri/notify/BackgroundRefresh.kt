package com.savsir.namazvakitleri.notify

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.savsir.namazvakitleri.data.LocationConfig
import com.savsir.namazvakitleri.data.LocationProvider
import com.savsir.namazvakitleri.data.LocationStore
import com.savsir.namazvakitleri.data.PrayerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Alarm alıcılarından (vakit bildirimi, widget vakit geçişi) çağrılan arka plan yenilemesi.
 * - "Her zaman izin ver" verilmişse güncel konum alınır; yer değiştiyse yeni yerin vakitleri çekilir.
 * - Verilmemişse konum alınmadan kayıtlı bölgenin vakitleri gerektiğinde yenilenir.
 */
object BackgroundRefresh {

    fun hasForegroundLocation(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun hasBackgroundLocation(context: Context): Boolean =
        hasForegroundLocation(context) && (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            )

    /**
     * goAsync() süresini aşmamak için en fazla ~8 sn bekler; hatalar sessizce yutulur.
     * Ağ çağrıları (HttpURLConnection) iptale tepki vermediğinden iş ayrı bir kapsamda yürütülür ve
     * yalnızca beklemesi zaman aşımına uğrar; aksi halde withTimeoutOrNull 35 sn'ye kadar takılıyordu.
     */
    suspend fun run(context: Context) {
        val app = context.applicationContext
        val work = CoroutineScope(SupervisorJob() + Dispatchers.IO).async { refresh(app) }
        withTimeoutOrNull(8_000) { work.await() }
    }

    private suspend fun refresh(app: Context) {
        val repository = PrayerRepository(app)
        try {
            val config = LocationStore(app).current
            when (val primary = config.effectivePrimaryId) {
                null -> Unit
                // Ana konum sabit bir şehirse konum gerekmez
                LocationConfig.GPS_ID ->
                    if (hasBackgroundLocation(app)) repository.load(LocationProvider(app).current())
                    else repository.refreshStoredLocation()
                else -> config.cities.firstOrNull { it.ilceId == primary }?.let { repository.loadCity(it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // İnternet/konum yok: kayıtlı veriyle devam
        }
    }
}
