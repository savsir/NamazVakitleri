package com.savsir.namazvakitleri.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.Locale

/** Kullanıcının eklediği sabit konum (Diyanet ilçesi). */
@Serializable
data class SavedCity(
    val ilceId: String,
    val ilce: String,
    val sehir: String,
    val ulke: String,
) {
    /** "Kadıköy, İstanbul" — il merkezi ise yalnızca "İstanbul"; yurt dışında ülke eklenir. */
    val displayName: String
        get() {
            val i = ilce.toTitleTr()
            val s = sehir.toTitleTr()
            val first = if (i == s) s else "$i, $s"
            return if (ulke.equals("TÜRKİYE", ignoreCase = true) || ulke.equals("TURKIYE", ignoreCase = true)) first
            else "$first, ${ulke.toTitleTr()}"
        }
}

data class LocationConfig(
    /** Bulunulan yeri (GPS) ilk sayfa olarak göster. */
    val useGps: Boolean = true,
    val cities: List<SavedCity> = emptyList(),
    /** Bildirim ve widget'ın kullandığı konum: [GPS_ID] ya da bir ilçe kimliği. */
    val primaryId: String = GPS_ID,
) {
    /** Geçerli ana konum (seçilen silinmiş ya da GPS kapatılmışsa ilk uygun olana düşer). */
    val effectivePrimaryId: String?
        get() = when {
            primaryId == GPS_ID && useGps -> GPS_ID
            cities.any { it.ilceId == primaryId } -> primaryId
            useGps -> GPS_ID
            else -> cities.firstOrNull()?.ilceId
        }

    /** Sayfa sırası: önce GPS (açıksa), sonra eklenme sırasıyla şehirler. */
    val pageIds: List<String>
        get() = buildList {
            if (useGps) add(GPS_ID)
            cities.forEach { add(it.ilceId) }
        }

    companion object {
        const val GPS_ID = "gps"
    }
}

class LocationStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("locations", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(SavedCity.serializer())

    private val _state = MutableStateFlow(read())
    val state: StateFlow<LocationConfig> = _state.asStateFlow()
    val current: LocationConfig get() = _state.value

    fun update(transform: (LocationConfig) -> LocationConfig) {
        val next = transform(_state.value)
        prefs.edit()
            .putBoolean("useGps", next.useGps)
            .putString("cities", json.encodeToString(listSerializer, next.cities))
            .putString("primary", next.primaryId)
            .apply()
        _state.value = next
    }

    private fun read() = LocationConfig(
        useGps = prefs.getBoolean("useGps", true),
        cities = prefs.getString("cities", null)
            ?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() }
            .orEmpty(),
        primaryId = prefs.getString("primary", null) ?: LocationConfig.GPS_ID,
    )
}

private val trLocale = Locale.forLanguageTag("tr-TR")

/** Diyanet'in BÜYÜK HARF adlarını Türkçe kurallarla "Kadıköy" biçimine çevirir. */
fun String.toTitleTr(): String =
    lowercase(trLocale).split(' ', '-').joinToString(" ") { w ->
        w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(trLocale) else it.toString() }
    }
