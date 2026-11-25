package com.savsir.namazvakitleri.data

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class PrayerType(val label: String) {
    IMSAK("İmsak"),
    GUNES("Güneş"),
    OGLE("Öğle"),
    IKINDI("İkindi"),
    AKSAM("Akşam"),
    YATSI("Yatsı"),
}

data class PrayerTime(val type: PrayerType, val time: LocalTime)

data class PrayerDay(
    val date: LocalDate,
    val hijri: String?,
    val times: List<PrayerTime>,
) {
    fun at(type: PrayerType): LocalDateTime = date.atTime(times.first { it.type == type }.time)
}

data class PrayerData(
    val locationName: String,
    val source: String,
    val days: List<PrayerDay>,
    /** Verinin internetten en son çekildiği an (epoch ms). */
    val updatedAt: Long = 0L,
) {
    fun day(date: LocalDate): PrayerDay? = days.firstOrNull { it.date == date }

    /** Kayıtlı verinin kapsadığı son gün. */
    val lastDate: LocalDate? get() = days.maxOfOrNull { it.date }
}

/** Cihazda saklanan biçim. Vakitler [PrayerType] sırasıyla "HH:mm" olarak tutulur. */
@Serializable
data class CachedDay(val date: String, val hijri: String? = null, val times: List<String>)

@Serializable
data class CachedData(
    val locationKey: String,
    val locationName: String,
    val source: String,
    val days: List<CachedDay>,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val updatedAt: Long = 0L,
)

fun CachedDay.toDomain() = PrayerDay(
    date = LocalDate.parse(date),
    hijri = hijri,
    times = PrayerType.entries.zip(times).map { (type, t) -> PrayerTime(type, LocalTime.parse(t)) },
)

fun PrayerDay.toCached() = CachedDay(
    date = date.toString(),
    hijri = hijri,
    times = times.map { it.time.toString() },
)
