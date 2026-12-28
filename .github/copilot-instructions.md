# GitHub Copilot Çalışma ve Kodlama Kuralları

Bu repodaki tüm issue çözümleri ve Pull Request (PR) değişiklikleri aşağıdaki kurallara kesin olarak uymalıdır.

## 1. Proje Özeti ve Mimari (Repoya Özel)
- **Proje Amacı:** Çevrimdışı, reklamsız ve aboneliksiz; klasik protokoller ve sirkadiyen (gün batımı–gün doğumu) ritim için metabolik evre, geçmiş, bildirim ve widget destekli Android aralıklı oruç uygulaması.
- **Teknoloji Yığını:** Kotlin 2.1.21 + Jetpack Compose (BOM 2025.06.01, Material 3) + Room 2.8.5 (KSP) + Jetpack DataStore Preferences 1.1.1 + Jetpack Glance 1.1.1 + `AlarmManager`/`FullScreenIntent`/`TileService` + Gradle 8.14.3 / AGP 8.11.1 (JUnit 4, Robolectric 4.15.1, Compose UI Test).
- **Mimari Desen:** Tek `app` modüllü MVVM + Repository mimarisi (`MainViewModel` + `FasilaRepository` + Room/DataStore + saf Kotlin `core/` hesap motorları + `notify/`, `widget/`, `tile/` sistem entegrasyonları).
- **Kritik Dizinler:**
  - `app/src/main/java/com/lyldz/fasila/` — Ana kaynak kodlar (`core/`, `data/`, `notify/`, `tile/`, `ui/`, `widget/`)
  - `app/src/main/res/` — Android kaynakları, metinler (`values/`), gece teması (`values-night/`) ve widget düzenleri
  - `app/src/test/java/com/lyldz/fasila/` — JUnit 4, Robolectric ve Compose UI test dosyaları
  - `.github/workflows/` — GitHub Actions CI (`ci.yml`), sürüm yayınlama (`release.yml`) ve Copilot atama (`copilot-ata.yml`) iş akışları

## 2. Issue Sözleşmesi ve Kapsam Kuralları
Bu repodaki issue'lar standart bir teknik reçete formatıyla açılır. Kodlamaya başlamadan önce issue'nun tamamını oku ve şu kurallara uy:
1. **Planı Takip Et:** Issue içindeki **"Uygulama Planı"** adımlarını belirtilen dosya yolları üzerinde sırayla uygula.
2. **Sınırları İhlal Etme:** **"Dokunulmaması Gereken Alanlar"** bölümünde listelenen dosya, modül ve davranışlara kesinlikle dokunma.
3. **Gereksiz Refactor Yasağı:** İlgili issue kapsamı dışındaki dosyalarda kod temizliği, yeniden adlandırma, import sıralama veya formatlama değişikliği yapma; `git diff` yalnızca istenen değişikliği içermelidir.
4. **Belirsizlik Durumu:** Issue'daki bir dosya yolu veya sembol mevcut kod tabanıyla uyuşmuyorsa tahmini bir çözüm uydurma; PR veya issue yorumunda uyumsuzluğu açıkça raporla.

## 3. Kod Stili ve Dil Kuralları
- **Kod Dili:** Değişken, fonksiyon, sınıf ve dosya adları **İngilizce**; kod içi yorumlar mevcut kod tabanındaki gibi **Türkçe** yazılır.
- **Kullanıcı Arayüzü (UI) Dili:** Uygulama içi metinler, hata mesajları ve kullanıcıya görünen etiketler **Türkçe** yazılır (aksi issue'da belirtilmedikçe). Mevcut metin kaynakları (`strings.xml`, `i18n` vb.) varsa sabit metin (hardcoded string) yazmak yerine bunları kullan.
- **Mevcut Desene Uyum:** Yeni bir mimari yaklaşım getirmek yerine dosyanın ve projenin mevcut adlandırma, durum yönetimi (state management) ve stil alışkanlıklarını koru.
- **Hata ve Uç Durum Yönetimi:** Boş veri, `null`, ağ kopması ve geçersiz kullanıcı girdisi gibi uç durumları sessizce yutma; güvenli varsayılanlarla veya anlamlı hata yakalama ile yönet.
- **Ölü Kod Bırakma:** Kullanılmayan import, yorum satırına alınmış eski kod bloğu veya geçici debug logları bırakma.

## 4. Bağımlılık ve Güvenlik Kuralları
- **Yeni Paket Yasağı:** Issue metninde açıkça onaylanmadıkça yeni harici kütüphane, SDK veya bağımlılık ekleme.
- **Gizli Bilgi Koruması:** API anahtarı, token, şifre, sunucu IP'si veya `.env` içeriğini asla koda gömme ve repoya ekleme.
- **Derleme Çıktıları:** Build artifaktlarını (`.apk`, `dist/`, `node_modules/`, `__pycache__/`, `.gradle/` vb.) commit etme.

## 5. Derleme, Lint ve Test Komutları
PR açmadan önce ilgili komutları çalıştır ve hatasız tamamlandığını doğrula (issue içinde özel bir **"Doğrulama Komutları"** bölümü varsa öncelik onundur):

```bash
# Android / Gradle:
./gradlew testDebugUnitTest lintDebug assembleDebug
# CI ayrıca assembleRelease (R8/shrink) çalıştırır; sürüm öncesi onu da doğrula.
```

## 6. Pull Request ve Raporlama Kuralları
- Değişiklikleri doğrudan `main` dalına değil, yeni bir branch üzerinden Pull Request olarak gönder.
- PR açıklamasını **Türkçe** yaz ve aşağıdaki şablonu kullan:
  - **Özet:** Yapılan değişikliğin 2-3 maddelik net özeti ve ilgili issue bağlantısı (`Closes #ISSUE_NO`).
  - **Değişen Dosyalar:** Dokunulan her dosyanın ve yapılan işlemin tek satırlık listesi.
  - **Kabul Kriterleri Kontrolü:** Issue'daki her kabul kriterinin karşılandığına dair kısa teyit.
  - **Doğrulama Çıktısı:** Çalıştırılan build/lint/test komutları ve sonuçları (ortam kısıtı nedeniyle çalıştırılamayan komut varsa açıkça belirt).
