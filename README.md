# Namaz Vakitleri

Diyanet İşleri Başkanlığı verileriyle namaz vakitlerini gösteren, reklamsız ve sade bir Android uygulaması.

## Özellikler

- **Günlük ve aylık vakitler:** İmsak, Güneş, Öğle, İkindi, Akşam ve Yatsı; sıradaki vakte kalan süre ve aylık imsakiye
- **Konum seçimi:** Ülke / şehir / ilçe listesinden seçim ya da cihaz konumuyla otomatik bulma
- **Bildirimler:** Her vakit için ayrı ayrı açılıp kapatılabilen vakit bildirimleri ve isteğe bağlı kalıcı vakit sayacı bildirimi
- **Kıble pusulası**
- **Widget'lar:**
  - *Günün Vakitleri* — bugünün tüm vakitleri; şu anki ve sıradaki vakit vurgulu
  - *Vakit Sayacı* — şu anki vakit, sıradaki vakit ve kalan süre (1x1'den büyük boyutlara kadar)
  - Widget başına konum seçimi ve ayarlanabilir opaklık
- **Arka planda güncelleme:** Vakitler düzenli olarak yenilenir; pil optimizasyonu ve üretici kısıtlamaları için uyarı verilir

## Veri kaynakları

- **[ezanvakti.emushaf.net](https://ezanvakti.emushaf.net):** Diyanet'in ilçe bazlı vakitleri (birincil kaynak)
- **[Aladhan API](https://aladhan.com/prayer-times-api):** Diyanet bölgeyi tanımadığında yedek kaynak olarak kullanılır; koordinata göre Diyanet hesap yöntemiyle (`method=13`) hesaplar

Uygulama hesap, analiz veya reklam servisi kullanmaz. Konum yalnızca vakitleri bulmak için kullanılır ve yedek API'ye gönderilirken yaklaşık 1 km hassasiyete yuvarlanır.

## İzinler

| İzin | Neden |
| --- | --- |
| İnternet | Vakitleri indirmek |
| Yaklaşık konum (isteğe bağlı) | Bulunduğunuz yerin vakitlerini otomatik bulmak |
| Bildirim | Vakit bildirimleri |
| Tam zamanlı alarm | Bildirimlerin vaktinde gelmesi |
| Açılışta başlatma | Cihaz yeniden başlayınca bildirimleri yeniden kurmak |
| Pil optimizasyonundan muafiyet (isteğe bağlı) | Arka plan güncellemelerinin kesilmemesi |

## Teknolojiler

Kotlin, Jetpack Compose (Material 3), Jetpack Glance (widget'lar), WorkManager, kotlinx.serialization, Coroutines.

- Minimum Android sürümü: 8.0 (API 26)

## Derleme

Android Studio ile projeyi açıp çalıştırmanız yeterli. Komut satırından:

```bash
./gradlew assembleDebug
```

### İmzalı sürüm (release)

İmzalama bilgileri depoda tutulmaz. Proje kök dizininde bir `keystore.properties` dosyası oluşturun (bu dosya `.gitignore` içindedir):

```properties
storeFile=yol/anahtar.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Alternatif olarak `SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` ve `SIGNING_KEY_PASSWORD` ortam değişkenleri de kullanılabilir. Ardından:

```bash
./gradlew assembleRelease
```

## Lisans

[MIT](LICENSE)
