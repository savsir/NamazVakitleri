package com.savsir.namazvakitleri.notify

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Pil optimizasyonu ve üreticilerin kendi arka plan kısıtlamaları.
 *
 * Honor/Huawei, Xiaomi, Oppo/Realme/OnePlus (ColorOS), Vivo gibi üreticiler arka plandaki
 * uygulamayı dondurur ve tam (exact) alarmlarını bile uygulama çözülene dek bekletir; widget vakit
 * geçişinde yenilenmez, sayaç eksiye düşer, bildirim gecikir. Bu kısıtlamanın durumu okunamıyor;
 * kullanıcı yalnızca üreticinin ayar ekranına yönlendirilebiliyor.
 */
object BackgroundRestrictions {

    private const val PREFS = "background_restrictions"
    private const val KEY_DISMISSED = "vendor_hint_dismissed"

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)

    /** Sistemin "pil optimizasyonunu yoksay" penceresini açar; açılamazsa genel listeye gider. */
    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(context: Context) {
        val direct = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        )
        if (!tryStart(context, direct)) {
            tryStart(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) ||
                tryStart(context, appDetails(context))
        }
    }

    /** Bu cihazın üreticisi arka plandaki uygulamaları kendi kurallarıyla durduruyor mu. */
    val vendor: Vendor? by lazy {
        val maker = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        Vendor.entries.firstOrNull { v -> v.names.any { it in maker } }
    }

    /** Üreticinin uygulama başlatma / arka plan ekranını açar; hiçbiri açılmazsa uygulama bilgisine gider. */
    fun openVendorSettings(context: Context) {
        val opened = vendor?.components.orEmpty().any { (pkg, cls) ->
            tryStart(context, Intent().setComponent(ComponentName(pkg, cls)))
        }
        if (!opened) tryStart(context, appDetails(context))
    }

    fun isVendorHintDismissed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DISMISSED, false)

    fun dismissVendorHint(context: Context) {
        prefs(context).edit().putBoolean(KEY_DISMISSED, true).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun appDetails(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    /** Bileşen yoksa ya da dışa açık değilse (sürümden sürüme değişiyor) false döner. */
    private fun tryStart(context: Context, intent: Intent): Boolean = runCatching {
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess

    enum class Vendor(
        val names: List<String>,
        /** Kullanıcının o ekranda yapması gereken. */
        val instructions: String,
        /** Sırayla denenen ekranlar: (paket, sınıf). */
        val components: List<Pair<String, String>>,
    ) {
        HONOR(
            listOf("honor"),
            "Uygulama başlatma ekranında Namaz Vakitleri'ni \"Elle yönet\"e alın ve üç anahtarı da açın.",
            listOf(
                "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                "com.hihonor.systemmanager" to "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity",
            ),
        ),
        HUAWEI(
            listOf("huawei"),
            "Uygulama başlatma ekranında Namaz Vakitleri'ni \"Elle yönet\"e alın ve üç anahtarı da açın.",
            listOf(
                "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                "com.huawei.systemmanager" to "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity",
                "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity",
            ),
        ),
        XIAOMI(
            listOf("xiaomi", "redmi", "poco"),
            "Otomatik başlatmayı açın; uygulama bilgisinde pil tasarrufunu \"Kısıtlama yok\" yapın.",
            listOf(
                "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
            ),
        ),
        COLOROS(
            listOf("oppo", "realme", "oneplus"),
            "Otomatik başlatmaya izin verin; pil kullanımında arka plan etkinliğine izin verin.",
            listOf(
                "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
                "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
                "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
            ),
        ),
        VIVO(
            listOf("vivo", "iqoo"),
            "Arka planda çalışmaya ve otomatik başlatmaya izin verin.",
            listOf(
                "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
                "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
            ),
        ),
        SAMSUNG(
            listOf("samsung"),
            "Pil ayarlarında uygulamayı \"Kısıtlanmamış\" yapın ve uyku modundaki uygulamalardan çıkarın.",
            listOf(
                "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
            ),
        ),
        ASUS(
            listOf("asus"),
            "Otomatik başlatma yöneticisinde uygulamaya izin verin.",
            listOf(
                "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity",
                "com.asus.mobilemanager" to "com.asus.mobilemanager.MainActivity",
            ),
        ),
    }
}
