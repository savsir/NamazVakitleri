package com.savsir.namazvakitleri.data

import java.time.LocalDateTime

/** Belirli bir andaki vakit durumu. */
data class Schedule(
    val today: PrayerDay,
    /** Şu an içinde bulunulan vakit; imsaktan önceyse null. */
    val current: PrayerType?,
    val nextType: PrayerType,
    val nextAt: LocalDateTime,
    val previousAt: LocalDateTime,
)

fun schedule(data: PrayerData, now: LocalDateTime): Schedule? {
    val today = data.day(now.toLocalDate()) ?: return null
    val current = today.times.lastOrNull { !today.date.atTime(it.time).isAfter(now) }?.type
    val upcoming = today.times.firstOrNull { today.date.atTime(it.time).isAfter(now) }

    val (nextType, nextAt) = when {
        upcoming != null -> upcoming.type to today.date.atTime(upcoming.time)
        else -> {
            val tomorrow = data.day(today.date.plusDays(1))
            PrayerType.IMSAK to (tomorrow?.at(PrayerType.IMSAK) ?: today.at(PrayerType.IMSAK).plusDays(1))
        }
    }
    val previousAt = when (current) {
        null -> data.day(today.date.minusDays(1))?.at(PrayerType.YATSI)
            ?: today.at(PrayerType.YATSI).minusDays(1)
        else -> today.at(current)
    }
    return Schedule(today, current, nextType, nextAt, previousAt)
}
