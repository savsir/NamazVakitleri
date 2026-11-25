package com.savsir.namazvakitleri.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val json = Json { ignoreUnknownKeys = true }

private suspend fun httpGet(url: String): String = withContext(Dispatchers.IO) {
    val conn = URL(url).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("Accept", "application/json")
        if (conn.responseCode !in 200..299) error("Sunucu hatası (${conn.responseCode})")
        conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}

// ---------------------------------------------------------------------------------------------
// Diyanet İşleri Başkanlığı verisi (ezanvakti.emushaf.net, namazvakti.diyanet.gov.tr aynası)
// ---------------------------------------------------------------------------------------------

@Serializable
data class Ulke(
    @SerialName("UlkeAdi") val ad: String,
    @SerialName("UlkeAdiEn") val adEn: String = "",
    @SerialName("UlkeID") val id: String,
)

@Serializable
data class Sehir(
    @SerialName("SehirAdi") val ad: String,
    @SerialName("SehirAdiEn") val adEn: String = "",
    @SerialName("SehirID") val id: String,
)

@Serializable
data class Ilce(
    @SerialName("IlceAdi") val ad: String,
    @SerialName("IlceAdiEn") val adEn: String = "",
    @SerialName("IlceID") val id: String,
)

@Serializable
data class DiyanetVakit(
    @SerialName("MiladiTarihKisa") val miladi: String,
    @SerialName("HicriTarihUzun") val hicri: String? = null,
    @SerialName("Imsak") val imsak: String,
    @SerialName("Gunes") val gunes: String,
    @SerialName("Ogle") val ogle: String,
    @SerialName("Ikindi") val ikindi: String,
    @SerialName("Aksam") val aksam: String,
    @SerialName("Yatsi") val yatsi: String,
)

object DiyanetApi {
    private const val BASE = "https://ezanvakti.emushaf.net"
    private val dateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    suspend fun ulkeler(): List<Ulke> = json.decodeFromString(httpGet("$BASE/ulkeler"))
    suspend fun sehirler(ulkeId: String): List<Sehir> = json.decodeFromString(httpGet("$BASE/sehirler/$ulkeId"))
    suspend fun ilceler(sehirId: String): List<Ilce> = json.decodeFromString(httpGet("$BASE/ilceler/$sehirId"))

    /** İlçenin yaklaşık bir aylık vakitleri. */
    suspend fun vakitler(ilceId: String): List<PrayerDay> =
        json.decodeFromString<List<DiyanetVakit>>(httpGet("$BASE/vakitler/$ilceId")).map { v ->
            PrayerDay(
                date = LocalDate.parse(v.miladi, dateFormat),
                hijri = v.hicri,
                times = listOf(v.imsak, v.gunes, v.ogle, v.ikindi, v.aksam, v.yatsi)
                    .zip(PrayerType.entries)
                    .map { (t, type) -> PrayerTime(type, LocalTime.parse(t)) },
            )
        }
}

// ---------------------------------------------------------------------------------------------
// Yedek: Diyanet bölgeyi tanımıyorsa koordinata göre Aladhan, Diyanet hesap yöntemi (method=13)
// ---------------------------------------------------------------------------------------------

@Serializable
private data class AladhanResponse(val data: AladhanDay)

@Serializable
private data class AladhanDay(val timings: Map<String, String>, val date: AladhanDate)

@Serializable
private data class AladhanDate(val hijri: AladhanHijri? = null)

@Serializable
private data class AladhanHijri(val day: String, val year: String, val month: AladhanMonth)

@Serializable
private data class AladhanMonth(val en: String)

object AladhanApi {
    private val dateFormat = DateTimeFormatter.ofPattern("dd-MM-yyyy")

    suspend fun day(date: LocalDate, lat: Double, lon: Double): PrayerDay {
        // Gizlilik: koordinat ~1 km hassasiyete yuvarlanır; vakitler için fazlası gerekmez
        val url = String.format(
            Locale.US,
            "https://api.aladhan.com/v1/timings/%s?latitude=%.2f&longitude=%.2f&method=13",
            date.format(dateFormat), lat, lon,
        )
        val d = json.decodeFromString<AladhanResponse>(httpGet(url)).data
        fun t(key: String) = LocalTime.parse(d.timings.getValue(key).take(5))
        return PrayerDay(
            date = date,
            hijri = d.date.hijri?.let { "${it.day.trimStart('0')} ${it.month.en} ${it.year}" },
            times = listOf(
                PrayerTime(PrayerType.IMSAK, t("Fajr")),
                PrayerTime(PrayerType.GUNES, t("Sunrise")),
                PrayerTime(PrayerType.OGLE, t("Dhuhr")),
                PrayerTime(PrayerType.IKINDI, t("Asr")),
                PrayerTime(PrayerType.AKSAM, t("Maghrib")),
                PrayerTime(PrayerType.YATSI, t("Isha")),
            ),
        )
    }
}
