package com.savsir.namazvakitleri.data

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Kıble hesabı için kullanılan konum. */
data class QiblaLocation(
    val latitude: Double,
    val longitude: Double,
    /** Canlı konum alınamadı, son kayıtlı konum kullanılıyor. */
    val fromCache: Boolean = false,
)

object Qibla {
    private const val KAABA_LAT = 21.422487
    private const val KAABA_LON = 39.826206
    private const val EARTH_RADIUS_KM = 6371.0

    /** Coğrafi kuzeyden saat yönünde Kâbe'nin yönü (0..360°, büyük daire başlangıç açısı). */
    fun bearing(lat: Double, lon: Double): Double {
        val phi1 = Math.toRadians(lat)
        val phi2 = Math.toRadians(KAABA_LAT)
        val dLon = Math.toRadians(KAABA_LON - lon)
        val y = sin(dLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    /** Kâbe'ye kuş uçuşu uzaklık (km). */
    fun distanceKm(lat: Double, lon: Double): Double {
        val dLat = Math.toRadians(KAABA_LAT - lat)
        val dLon = Math.toRadians(KAABA_LON - lon)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat)) * cos(Math.toRadians(KAABA_LAT)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a))
    }
}
