<div align="center">

# Fasıla

**Çevrimdışı, reklamsız, aboneliksiz aralıklı oruç ve sirkadiyen sayaç — Android için.**

[![CI](https://github.com/lyldz/fasila/actions/workflows/ci.yml/badge.svg)](https://github.com/lyldz/fasila/actions/workflows/ci.yml)
[![Sürüm](https://img.shields.io/github/v/release/lyldz/fasila?label=s%C3%BCr%C3%BCm)](https://github.com/lyldz/fasila/releases)
![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.21-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)

</div>

---

## Genel Bakış

**Fasıla**, aralıklı orucu takip etmek isteyenler için tasarlanmış sade bir Android uygulamasıdır. Diyet koçluğu, abonelik duvarı, reklam ve karmaşık analizler yerine tek bir işe odaklanır: oruç–yeme döngüsünü sakin, güvenilir ve estetik biçimde göstermek.

- **Kimin için?** Klasik protokollerle (16:8, OMAD vb.) ya da gün batımı–gün doğumu ritmine dayalı **sirkadiyen** orucla ilgilenen, verisini cihazında tutmak isteyen kullanıcılar.
- **Hangi sorunu çözer?** Zaman geçişlerini kaçırmadan (tam ekran uyarı, canlı bildirim, widget, Hızlı Ayarlar kutucuğu) oruç süresini, metabolik evreleri ve düzenliliği tek yerden izlemenizi sağlar.
- **Mahremiyet:** Oruç geçmişi cihazdaki Room veritabanında, ayarlar ve konum DataStore'da saklanır. Bu veriler Android'in otomatik yedeği ve cihaz aktarımı dışında tutulur. Yeni cihaza taşımak için Ayarlar'dan JSON yedeği alın (yedek konum, not ve ruh halini okunabilir JSON olarak içerir; güvenli bir klasör seçin). Uygulama çekirdeği çevrimdışıdır; yalnızca güncelleme denetimi/indirmesi GitHub'a, yerel ilçe listesi eşleşmezse (ör. yurt dışı) koordinat telefonun adres servisine (Geocoder) gider.

> **Uyarı:** Fasıla tıbbi tanı veya tedavi aracı değildir. Kronik rahatsızlığınız, gebeliğiniz veya düzenli ilacınız varsa aralıklı oruç öncesi hekiminize danışın.

### Kapsam Dışı (Asla Eklenmeyecekler)

- Kalori sayma, yemek/tarif günlüğü veya kilo takibi
- Sosyal akış, liderlik tablosu veya abonelik/reklam duvarı
- Yapay zeka koç veya dış sunucu bağımlılığı

---

## Özellikler

### Sayaç ve Metabolik Evreler
- Dairesel canlı sayaç; hedef dolduğunda artı süre (`+00:25` biçiminde) saymaya devam eder.
- Geçen süreye göre 6 metabolik evre: Sindirim (0–4 s), Kan Şekeri Dengesi (4–12 s), Yağ Yakımı (12–16 s), Hafif Ketozis (16–18 s), Otofaji Başlangıcı (18–24 s), Derin Yenilenme (24 s+).
- Oruç tamamlandığında otomatik yeme penceresi sayacına geçiş (ayarlardan kapatılabilir).

### Protokoller
- `12:12`, `14:10`, `16:8`, `18:6`, `20:4`, `OMAD (23:1)`, `36 Saat`, `5:2 (24s)` ve **özel** oruç/yeme süresi.
- **Sirkadiyen mod:** Gün batımında başlayıp gün doğumunda biten oruç. Güneş saatleri cihaz içinde astronomik hesapla bulunur; konum GPS ile (gömülü 974 ilçe merkezinden il/ilçe etiketi, çevrimdışı; GeoNames CC BY 4.0) ya da il seçimiyle (81 il) belirlenir, gün batımı/doğumu için ±120 dakikaya kadar kaydırma ofseti verilebilir.
- Faz çekmecesinde sirkadiyen **7 günlük pencere**: gün batımı, ertesi gün doğuşu ve gece orucu süresi.
- Aktif oruç sürerken protokol değiştirildiğinde mevcut hedefe mi yoksa sonraki oruca mı uygulanacağı sorulur (özel protokol dâhil).

### Gerçek Hayata Uyum
- Başlangıç saatini sonradan düzeltme ve geçmiş güne manuel kayıt ekleme; manuel kaydın hedefi girilen süreden değil seçilen protokolden hesaplanır. Geçmiş kaydı düzenlenirken başlangıç saati, süre (dakika hassasiyetinde), protokol, ruh hali ve not değiştirilebilir; gelecek tarihli kayıt oluşturulamaz.
- Seri kuralı seçimi: `%100`, `%80` veya `En az 12s`.
- Seriyi bozmayan **Mola Günü**.
- Oruç kaydına isteğe bağlı ruh hali ve not (ayarlardan gizlenebilir).

### Geçmiş ve İstatistik
- Aktif seri, en uzun seri, haftalık ortalama ve toplam tamamlanan oruç sayısı.
- Aylık ısı haritası takvimi (tamamlandı / kısmi / mola günü).
- Sirkadiyen erken bitirilen oruçta ana ekran "BUGÜN ATLANDI" durumunu ve devam saatini gösterir; mola günü işaretleme aktif orucu silecekse önce onay ister.

### Sistem Entegrasyonu
- Oruç/yeme geçişlerinde **tam ekran uyarı** (`FullScreenIntent`; kilit ekranında gösterilebilir) ve gecikmeli erteleme eylemi (varsayılan 30 dk, ayarlanabilir).
- Sabit canlı sayaç bildirimi (ilerleme çubuklu; geri sayım/ileri sayım modu) ve isteğe bağlı evre bildirimleri.
- Jetpack Glance ana ekran widget'ı ve Hızlı Ayarlar kutucuğu (*Quick Settings Tile*).
- İsteğe bağlı yeme penceresi kapanış hatırlatması (15 / 30 / 60 dk önce, sessiz; varsayılan kapalı).
- Uyarı sesi modu: sesli + titreşim, yalnızca titreşim veya sessiz görsel.
- Cihaz yeniden başlatma, saat/saat dilimi değişimi ve uygulama güncellemesi sonrası alarmların yeniden kurulması.

### Veri, Görünüm ve Güncelleme
- Yerel JSON yedekleme ve geri yükleme. JSON dosyası konum, geçmiş ve notları okunabilir biçimde içerebilir. Geri yükleme onaylandığında mevcut geçmiş, mola günleri ve ayarlar yedekteki verilerle değiştirilir.
- İsteğe bağlı otomatik yerel yedek: oruç bitince seçilen klasöre JSON yazar, son 3 dosyayı tutar.
- Sistem / Koyu / Açık tema seçeneği, ilk açılış kurulum ekranı.
- GitHub Releases üzerinden uygulama içi güncelleme. APK ile eşleşen SHA-256 dosyası zorunludur. Uygulama paket adını ve sürüm kodunu denetler, Android kurulum sırasında imzayı doğrular. Otomatik denetim ayarlardan kapatılabilir.

---

## Teknoloji Yığını ve Mimari

| Katman | Teknoloji |
|---|---|
| Dil / Arayüz | Kotlin 2.1.21 · Jetpack Compose (BOM 2025.06.01) · Material 3 |
| Veri | Room 2.8.5 (KSP) · Jetpack DataStore Preferences 1.1.1 |
| Sistem | `AlarmManager` · `FullScreenIntent` · Jetpack Glance AppWidget 1.1.1 · `TileService` |
| Derleme | Android Gradle Plugin 8.11.1 · Gradle 8.14.3 (wrapper) · JDK 17 |
| Test | JUnit 4 · Robolectric 4.15.1 · Compose UI Test |
| CI/CD | GitHub Actions (CI ve etiketle tetiklenen Release) |

```mermaid
flowchart TD
    UI["ui/ · Compose ekranları<br/>(Sayaç, Geçmiş, Ayarlar, Onboarding)"] --> VM[MainViewModel]
    VM --> Repo[FasilaRepository]
    Repo --> DB[("Room<br/>oturumlar · mola günleri")]
    VM --> Settings[("SettingsStore<br/>DataStore")]
    VM --> Core["core/<br/>FastingEngine · SolarCalculator<br/>MetabolicPhase · StatsCalculator"]
    Notify["notify/<br/>AlertScheduler · Notifier<br/>Receivers · TransitionAlertActivity"] --> Repo
    Widget["widget/ · Glance"] --> Repo
    Tile["tile/ · Hızlı Ayarlar"] --> Repo
    VM --> Data["data/<br/>Backup · LocationHelper · Updater"]
    Updater["Updater"] -.->|"GitHub Releases API"| GH[(GitHub)]
    Data --- Updater
```

```text
fasila/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/lyldz/fasila/
│       │   ├── core/     # Oruç motoru, protokoller, evreler, güneş hesabı, istatistik, il listesi
│       │   ├── data/     # Room, DataStore ayarları, yedek, konum, güncelleyici
│       │   ├── notify/   # Alarm zamanlayıcı, bildirimler, alıcılar, tam ekran uyarı
│       │   ├── ui/       # Compose ekranları ve tema
│       │   ├── widget/   # Glance widget
│       │   └── tile/     # Hızlı Ayarlar kutucuğu
│       ├── main/res/     # Vektör ikonlar, tema renkleri, metinler
│       └── test/         # Birim ve duman testleri
├── gradle/libs.versions.toml   # Sürüm kataloğu
└── .github/workflows/          # ci.yml, release.yml, copilot-ata.yml
```

---

## Kurulum

### Önkoşullar

| Gereksinim | Sürüm |
|---|---|
| JDK | 17 |
| Android SDK | `compileSdk` / `targetSdk` 36 |
| Çalışma ortamı | Android 8.0 (API 26) ve üzeri |
| Gradle | Wrapper ile gelir (8.14.3), ayrıca kurmanız gerekmez |

### Hazır APK ile

[Releases](https://github.com/lyldz/fasila/releases) sayfasından en son APK'yı (ve karşılık gelen `.sha256` dosyasını) indirip kurun. Uygulama içi güncelleyici için "bilinmeyen kaynaklardan yükleme" izni gerekir.

### Kaynaktan derleme

```bash
git clone https://github.com/lyldz/fasila.git
cd fasila

# Debug APK
./gradlew assembleDebug
# Çıktı: app/build/outputs/apk/debug/app-debug.apk

# Birim testleri ve lint (CI bu adımlara assembleDebug/assembleRelease'i de ekler)
./gradlew testDebugUnitTest lintDebug
```

Android SDK konumu `local.properties` içindeki `sdk.dir` ile veya `ANDROID_HOME` ortam değişkeniyle tanımlanır (`local.properties` git'e eklenmez).

Duman testleri (`*SmokeTest`) yerelde varsayılan olarak atlanır; çalıştırmak için `FASILA_SMOKE=1` (veya CI'daki gibi `CI=true`) tanımlayın:

```bash
FASILA_SMOKE=1 ./gradlew testDebugUnitTest
```

### Release derlemesi için ortam değişkenleri

Yerel `assembleRelease` komutu anahtar verilmeden imzasız APK üretebilir. GitHub'da etiketle çalışan Release iş akışı imzalı APK ister ve yayın öncesinde imzayı doğrular. Değerleri depoya yazmayın.

| Değişken | Zorunlu mu? | Açıklama | Örnek Değer |
|---|---|---|---|
| `KEYSTORE_FILE` | İmzalı release için evet | Keystore dosyasının yolu | `/path/to/release.jks` |
| `KEYSTORE_PASSWORD` | İmzalı release için evet | Keystore parolası | `your-keystore-password` |
| `KEY_ALIAS` | İmzalı release için evet | Anahtar takma adı | `your-key-alias` |
| `KEY_PASSWORD` | İmzalı release için evet | Anahtar parolası | `your-key-password` |
| `FASILA_SMOKE` | Hayır | Yerelde duman testlerini etkinleştirir | `1` |

```bash
./gradlew assembleRelease
```

Docker kurulumu yoktur; proje yalnızca bir Android uygulamasıdır.

---

## Kullanım ve Yapılandırma

1. İlk açılışta kurulum ekranını tamamlayın (bildirim, tam ekran uyarı, kesin alarm ve konum izinleri).
2. Ana ekrandan protokolünüzü seçip orucu başlatın; **Fazlar ve Geçmiş** çekmecesinden ya da **Ayarlar** simgesinden Geçmiş ve Ayarlar ekranlarına ulaşın (alt sekme çubuğu yoktur).

Başlıca ayarlar (varsayılanlar koddan alınmıştır):

| Ayar | Varsayılan | Aralık / Seçenekler |
|---|---|---|
| Protokol | `16:8` | Yukarıdaki protokol listesi |
| Özel oruç / yeme süresi | 16 / 8 saat | 1–72 / 1–24 saat (arayüz) |
| Otomatik yeme penceresi | Açık | Açık / Kapalı |
| Seri kuralı | `%100` | `%100`, `%80`, `En az 12s` |
| Gün batımı / doğumu ofseti | 0 dk | −120 … +120 dk |
| Erteleme süresi | 30 dk | 15 / 30 / 45 / 60 dk |
| Tam ekran ekranı açık kalma / otomatik kapanma | 60 sn / 5 dk | 15–300 sn / 1–30 dk |
| Tema | Sistem | Sistem, Koyu, Açık |
| Uyarı sesi | Sesli + Titreşim | Sesli + Titreşim, Yalnızca Titreşim, Sessiz Görsel |
| Otomatik güncelleme denetimi | Açık | Açık / Kapalı |

### İzinler

Kaynak `AndroidManifest.xml`'de tanımlıdır: `POST_NOTIFICATIONS`, `POST_PROMOTED_NOTIFICATIONS` (Android 16 canlı bildirim), `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` (yalnızca GPS ile konum için), `INTERNET` / `ACCESS_NETWORK_STATE` (yalnızca güncelleme denetimi/indirme) ve `REQUEST_INSTALL_PACKAGES` (uygulama içi güncelleme kurulumu).

Birleşik (merged) APK manifestinde Glance/WorkManager kaynaklı geçişli `WAKE_LOCK`, `FOREGROUND_SERVICE` ve `com.lyldz.fasila.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` izinleri de bulunur; bunlar uygulama kodu tarafından doğrudan istenmez.

---

## Yol Haritası

Açık/ileriye dönük bir yol haritası dosyası yoktur; yükseltme turlarının planı ve sonuçları kökteki [`UPGRADE_PLAN.md`](./UPGRADE_PLAN.md) dosyasında tutulur. `v0.6.0` (P0 bütünlük sürümü: evre/7 gün tutarlılığı, sirkadiyen durum makinesi, geçmiş bütçesi, uyarı oturum güvenliği, yedek güveni, kilit ekranı/açılış) bu dosyada izlenir. Yedek sağlığı/cihaz değişimi (F-01), çevrimdışı ilçe seçici (F-02) ve planlı mola günleri (F-03) `v0.7.0` planına bırakılmıştır. Geliştirme geçmişi için [etiketlere](https://github.com/lyldz/fasila/tags) (`v0.1.0`, `v0.2.0`, `v0.3.0`, `v0.4.0`, `v0.4.1`, `v0.5.0`, `v0.6.0`) ve commit geçmişine bakabilirsiniz.

## Lisans

Kod için lisans belirtilmemiş; depoda bir `LICENSE` dosyası bulunmamaktadır. Gömülü ilçe verisi GeoNames ADM2 kayıtlarından işlenmiştir ve **CC BY 4.0** lisansına tabidir; ayrıntı ve atıf için [`docs/NOTICE-districts.md`](./docs/NOTICE-districts.md) dosyasına bakın.
