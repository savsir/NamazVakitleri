package com.savsir.namazvakitleri.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class PrayerRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("prayer_cache", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    /** Bulunulan yerin (GPS) son kaydedilen verileri; uygulama açılırken ağ beklemeden gösterilir. */
    fun cached(): PrayerData? = readCache()?.toDomain()

    /** Bulunulan yerin son kaydedilen koordinatları (kıble için, canlı konum alınamazsa). */
    fun cachedCoordinates(): Pair<Double, Double>? {
        val cache = readCache() ?: return null
        return (cache.latitude ?: return null) to (cache.longitude ?: return null)
    }

    /** Sabit şehrin kayıtlı verileri. */
    fun cachedCity(ilceId: String): PrayerData? = readCache(cityKey(ilceId))?.toDomain()

    /** Bildirim ve widget'ın kullandığı ana konumun kayıtlı verileri. */
    fun primaryCached(): PrayerData? = when (val id = LocationStore(appContext).current.effectivePrimaryId) {
        null -> null
        LocationConfig.GPS_ID -> cached()
        else -> cachedCity(id)
    }

    /** Belirli bir konum kimliğinin kayıtlı verileri; bulunamazsa ana konuma düşer. */
    fun cachedFor(locationId: String?): PrayerData? {
        if (locationId == null) return primaryCached()
        val config = LocationStore(appContext).current
        return when {
            locationId == LocationConfig.GPS_ID -> if (config.useGps) cached() ?: primaryCached() else primaryCached()
            config.cities.any { it.ilceId == locationId } -> cachedCity(locationId) ?: primaryCached()
            else -> primaryCached()
        }
    }

    /**
     * Sabit şehrin vakitleri: kayıtlı veri [MIN_DAYS_AHEAD] günü kapsıyorsa ağa çıkılmaz;
     * bağlantı yoksa kayıtlı veri bugünü kapsadığı sürece o kullanılır.
     */
    suspend fun loadCity(city: SavedCity, force: Boolean = false): PrayerData {
        val today = LocalDate.now()
        val key = cityKey(city.ilceId)
        val cache = readCache(key)
        if (!force && cache != null && cache.covers(today, MIN_DAYS_AHEAD)) return cache.toDomain()

        val days = try {
            DiyanetApi.vakitler(city.ilceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!force && cache != null && cache.covers(today, 1)) return cache.toDomain()
            throw e
        }
        val data = PrayerData(city.displayName, SOURCE_DIYANET, days, System.currentTimeMillis())
        save(key, data, null, null, today, prefKey = key)
        return data
    }

    fun deleteCity(ilceId: String) {
        prefs.edit().remove(cityKey(ilceId)).apply()
    }

    private fun cityKey(ilceId: String) = "city_$ilceId"

    /**
     * Konuma ait vakitleri döndürür. İnternete yalnızca şu durumlarda çıkılır:
     * - konum değiştiyse,
     * - kayıtlı veri bugünden itibaren [MIN_DAYS_AHEAD] günü kapsamıyorsa,
     * - kullanıcı elle yenilediyse ([force]).
     * İnternet yoksa ve kayıtlı veri bugünü kapsıyorsa hata yerine kayıtlı veri döner.
     */
    suspend fun load(location: UserLocation, force: Boolean = false): PrayerData {
        val today = LocalDate.now()
        val cache = readCache()

        // İnternetsiz ortamda adres çözülemez; koordinat son kayıtlı konuma yakınsa aynı yer sayılır
        val key = if (!location.hasAddress && cache != null && cache.isNear(location)) {
            cache.locationKey
        } else {
            locationKey(location)
        }
        val sameLocation = cache != null && cache.locationKey == key

        if (!force && sameLocation && cache.covers(today, MIN_DAYS_AHEAD)) {
            return cache.toDomain()
        }

        val data = try {
            fetch(location, key, today)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Bağlantı yok: aynı yerdeysek kayıtlı veriyle sessizce devam et.
            // Elle yenilemede ise hatayı ilet ki kullanıcı çevrimdışı olduğunu görsün.
            if (!force && sameLocation && cache.covers(today, 1)) return cache.toDomain()
            throw e
        }

        save(key, data, location.latitude, location.longitude, today)
        return data
    }

    /**
     * Konum almadan, kayıtlı bölge için vakitleri yeniler (arka planda, bildirim alarmından çağrılır).
     * Kayıtlı veri zaten [MIN_DAYS_AHEAD] günü kapsıyorsa hiçbir şey yapmaz.
     */
    suspend fun refreshStoredLocation() {
        val cache = readCache() ?: return
        val today = LocalDate.now()
        if (cache.covers(today, MIN_DAYS_AHEAD)) return
        val now = System.currentTimeMillis()

        val ilceId = prefs.getString("ilce_${cache.locationKey}", null)
        val diyanet = ilceId?.let { runCatching { DiyanetApi.vakitler(it) }.getOrNull() }
        val data = if (!diyanet.isNullOrEmpty()) {
            val matchedDistrict = prefs.getString("ilce_name_${cache.locationKey}", null) ?: cache.matchedDistrict
            PrayerData(cache.locationName, SOURCE_DIYANET, diyanet, now, matchedDistrict)
        } else {
            val lat = cache.latitude ?: return
            val lon = cache.longitude ?: return
            val days = fetchAladhanDays(today, lat, lon)
            PrayerData(cache.locationName, SOURCE_FALLBACK, days, now)
        }
        save(cache.locationKey, data, cache.latitude, cache.longitude, today)
    }

    private fun save(
        key: String,
        data: PrayerData,
        lat: Double?,
        lon: Double?,
        today: LocalDate,
        prefKey: String = GPS_PREF_KEY,
    ) {
        writeCache(
            prefKey,
            CachedData(
                locationKey = key,
                locationName = data.locationName,
                source = data.source,
                // Dünü de tut: imsaktan önce ilerleme çubuğu dünkü yatsıyı kullanıyor
                days = data.days.filter { !it.date.isBefore(today.minusDays(1)) }.map { it.toCached() },
                latitude = lat,
                longitude = lon,
                updatedAt = data.updatedAt,
                matchedDistrict = data.matchedDistrict,
            ),
        )
    }

    private suspend fun fetch(location: UserLocation, key: String, today: LocalDate): PrayerData {
        val now = System.currentTimeMillis()
        val diyanet = runCatching { loadDiyanet(location, key) }.getOrNull()
        if (diyanet != null && diyanet.first.isNotEmpty()) {
            return PrayerData(location.displayName, SOURCE_DIYANET, diyanet.first, now, diyanet.second)
        }
        val days = fetchAladhanDays(today, location.latitude, location.longitude)
        return PrayerData(location.displayName, SOURCE_FALLBACK, days, now)
    }

    private suspend fun fetchAladhanDays(today: LocalDate, lat: Double, lon: Double): List<PrayerDay> {
        val currentYm = YearMonth.from(today)
        val first = AladhanApi.month(currentYm, lat, lon)
        val combined = if (first.count { !it.date.isBefore(today) } < MIN_DAYS_AHEAD) {
            first + AladhanApi.month(currentYm.plusMonths(1), lat, lon)
        } else {
            first
        }
        return combined
            .filter { !it.date.isBefore(today.minusDays(1)) }
            .distinctBy { it.date }
            .sortedBy { it.date }
    }

    private fun CachedData.toDomain() =
        PrayerData(locationName, source, days.map { it.toDomain() }, updatedAt, matchedDistrict)

    /** Bugünden başlayarak [count] günün tamamı kayıtlı mı? */
    private fun CachedData.covers(today: LocalDate, count: Int): Boolean {
        val dates = days.mapTo(HashSet()) { it.date }
        return (0 until count).all { today.plusDays(it.toLong()).toString() in dates }
    }

    private fun CachedData.isNear(loc: UserLocation): Boolean {
        val lat = latitude ?: return false
        val lon = longitude ?: return false
        val result = FloatArray(1)
        android.location.Location.distanceBetween(lat, lon, loc.latitude, loc.longitude, result)
        return result[0] < NEAR_METERS
    }

    // ---- Diyanet bölge eşleştirme -----------------------------------------------------------

    private suspend fun loadDiyanet(location: UserLocation, key: String): Pair<List<PrayerDay>, String?>? {
        var ilceId = prefs.getString("ilce_$key", null)
        var matchedName = prefs.getString("ilce_name_$key", null)
        if (ilceId == null) {
            val resolved = resolveIlce(location) ?: return null
            ilceId = resolved.first
            matchedName = resolved.second
            prefs.edit()
                .putString("ilce_$key", ilceId)
                .putString("ilce_name_$key", matchedName)
                .apply()
        }
        return DiyanetApi.vakitler(ilceId) to matchedName
    }

    private suspend fun resolveIlce(loc: UserLocation): Pair<String, String>? {
        if (loc.countryCode == null && loc.countryName == null) return null

        val countryNames = buildSet {
            loc.countryName?.let { add(it.norm()) }
            loc.countryCode?.let { code ->
                val l = runCatching { Locale.Builder().setRegion(code).build() }.getOrDefault(Locale.ROOT)
                add(l.getDisplayCountry(Locale.forLanguageTag("tr")).norm())
                add(l.getDisplayCountry(Locale.ENGLISH).norm())
                if (code.equals("TR", ignoreCase = true)) add("TURKIYE")
            }
        }
        val ulke = DiyanetApi.ulkeler().firstOrNull { it.ad.norm() in countryNames || it.adEn.norm() in countryNames }
            ?: return null

        val sehirler = DiyanetApi.sehirler(ulke.id)
        val sehir = bestMatch(sehirler, { listOf(it.ad, it.adEn) }, listOf(loc.adminArea, loc.subAdminArea, loc.locality))
            ?: sehirler.singleOrNull()
            ?: return null

        val ilceler = DiyanetApi.ilceler(sehir.id)
        val ilce = bestMatch(ilceler, { listOf(it.ad, it.adEn) }, listOf(loc.subAdminArea, loc.locality, loc.subLocality))
            ?: bestMatch(ilceler, { listOf(it.ad, it.adEn) }, listOf(sehir.ad, loc.adminArea))
            ?: ilceler.firstOrNull()
            ?: return null
        val matchedName = if (ilce.ad.toTitleTr() == sehir.ad.toTitleTr()) {
            sehir.ad.toTitleTr()
        } else {
            "${ilce.ad.toTitleTr()}, ${sehir.ad.toTitleTr()}"
        }
        return ilce.id to matchedName
    }

    private fun <T> bestMatch(items: List<T>, names: (T) -> List<String>, candidates: List<String?>): T? {
        val wanted = candidates.mapNotNull { it?.norm()?.takeIf(String::isNotEmpty) }
        if (wanted.isEmpty()) return null
        for (c in wanted) {
            items.firstOrNull { item -> names(item).any { it.norm() == c } }?.let { return it }
        }
        for (c in wanted) {
            items.firstOrNull { item ->
                names(item).map { it.norm() }.any { n ->
                    n.length >= 4 && c.length >= 4 && (n.startsWith(c) || c.startsWith(n))
                }
            }?.let { return it }
        }
        return null
    }

    // ---- Önbellek ---------------------------------------------------------------------------

    private fun locationKey(loc: UserLocation): String =
        if (loc.countryCode != null || loc.adminArea != null) {
            listOf(loc.countryCode, loc.adminArea, loc.subAdminArea ?: loc.locality)
                .joinToString("|") { it?.norm().orEmpty() }
        } else {
            String.format(Locale.US, "%.2f|%.2f", loc.latitude, loc.longitude)
        }

    private fun readCache(prefKey: String = GPS_PREF_KEY): CachedData? =
        prefs.getString(prefKey, null)?.let { runCatching { json.decodeFromString<CachedData>(it) }.getOrNull() }

    private fun writeCache(prefKey: String, data: CachedData) {
        prefs.edit().putString(prefKey, json.encodeToString(CachedData.serializer(), data)).apply()
    }

    companion object {
        const val SOURCE_DIYANET = "Diyanet İşleri Başkanlığı"
        const val SOURCE_FALLBACK = "Diyanet hesap yöntemi"
        private const val GPS_PREF_KEY = "data"

        /** Önbellekte bugünden itibaren en az bu kadar gün bulunmalı; azalınca yenilenir. */
        const val MIN_DAYS_AHEAD = 7
        /** İnternetsiz konumun kayıtlı konumla "aynı yer" sayılacağı mesafe. */
        private const val NEAR_METERS = 15_000f

        private val dropWords = setOf("ILI", "ILCESI", "PROVINCE", "STATE", "DISTRICT", "REGION")

        /** Türkçe karakterleri sadeleştirip büyük harfe çevirerek eşleştirmeye hazırlar. */
        fun String.norm(): String {
            val upper = uppercase(Locale.forLanguageTag("tr")).map {
                when (it) {
                    'İ', 'I' -> 'I'
                    'Ş' -> 'S'
                    'Ğ' -> 'G'
                    'Ü' -> 'U'
                    'Ö' -> 'O'
                    'Ç' -> 'C'
                    else -> it
                }
            }.joinToString("")
            val ascii = Normalizer.normalize(upper, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            return ascii.split(Regex("[^A-Z0-9]+"))
                .filter { it.isNotEmpty() && it !in dropWords }
                .joinToString("")
        }
    }
}
