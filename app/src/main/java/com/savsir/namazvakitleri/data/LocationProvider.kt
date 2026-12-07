package com.savsir.namazvakitleri.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class UserLocation(
    val latitude: Double,
    val longitude: Double,
    val countryCode: String?,
    val countryName: String?,
    /** İl / eyalet */
    val adminArea: String?,
    /** İlçe */
    val subAdminArea: String?,
    val locality: String?,
    val subLocality: String?,
) {
    /** Adres çözümlenebildi mi? (İnternet yokken Geocoder genelde boş döner.) */
    val hasAddress: Boolean get() = countryCode != null || adminArea != null

    val displayName: String
        get() {
            val district = subAdminArea ?: locality
            val city = adminArea
            return listOfNotNull(district, city?.takeIf { it != district })
                .ifEmpty { listOfNotNull(countryName) }
                .joinToString(", ")
                .ifEmpty { String.format(Locale.US, "%.3f, %.3f", latitude, longitude) }
        }
}

class LocationProvider(private val context: Context) {

    private val fused = LocationServices.getFusedLocationProviderClient(context)

    /** Adres çözümlemeden yalnızca koordinatlar (ör. kıble pusulası için). */
    @SuppressLint("MissingPermission")
    suspend fun coordinates(): Location {
        val cts = CancellationTokenSource()
        val current = try {
            fused.getCurrentLocation(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                cts.token,
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            cts.cancel()
        }
        return current ?: fused.lastLocation.await()
            ?: error("Konum alınamadı. Konum servislerinin açık olduğundan emin olun.")
    }

    suspend fun current(): UserLocation {
        val location = coordinates()

        val address = reverseGeocode(location.latitude, location.longitude)
        return UserLocation(
            latitude = location.latitude,
            longitude = location.longitude,
            countryCode = address?.countryCode,
            countryName = address?.countryName,
            adminArea = address?.adminArea,
            subAdminArea = address?.subAdminArea,
            locality = address?.locality,
            subLocality = address?.subLocality,
        )
    }

    private suspend fun reverseGeocode(lat: Double, lon: Double): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.forLanguageTag("tr-TR"))
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            cont.resume(addresses.firstOrNull())
                        }

                        override fun onError(errorMessage: String?) {
                            cont.resume(null)
                        }
                    })
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                }
            }
        }.getOrNull()
    }
}
