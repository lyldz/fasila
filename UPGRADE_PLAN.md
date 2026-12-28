# Fasıla: Yükseltme Planı (keşif ve planlama)

Taban: `origin/main` @ `f14334f` (2026-12-24). Kurallar: `STANDARDS.md`. Bu turda uygulama kodu değişmedi.

## Onaylanan Sahip Kararları (2026-12-27)

1. **Palet:** her yerde sıcak Kor ve sakin yeşil; vurgu `#E8845A` (koyu) / `#A9441F` (açık), yeme durumu `#9DBFA4` / `#3F6B4F`.
2. **Simge ve logo:** şekil korunur, yeni renklere uyarlanır.
3. **Ana sayaç:** parlayan halka ve nabız kaldırılır, ilerleme düz tek renk olur.
4. **Yeni özellikler:** üçü de onaylandı (yeme penceresi kapanış hatırlatması, otomatik yerel yedek / son 3 dosya, sirkadiyen 7 günlük pencere).
5. **Eski ana ekran:** silinir (Dalga 1'de silindi).

## 1. Mevcut durum

| Ölçüm | Değer |
|---|---|
| Sürüm | `0.4.1`, `versionCode 401`, etiket ve release `v0.4.1` (2026-12-24) |
| SDK ve araçlar | min 26, target/compile 36, AGP 8.11.1, Kotlin 2.1.21, Compose BOM 2025.06.01 |
| Kod | Kotlin 13.185 satır (ana ~11.370, test ~1.815); izlenen dosyalar 0,68 MB, 106 dosya |
| İmzalı APK | 2.477.464 bayt (v0.4.0: 2.476.464). Yerel imzasız release: 2.469.272 bayt |
| APK içi (sıkıştırılmış) | dex 1,50 MB, `resources.arsc` 355 KB, res 323 KB, lib 60 KB, assets 20 KB |
| Yerel doğrulama | `testDebugUnitTest lintDebug assembleRelease` başarılı (12 dk 25 sn, `CI=true`), 96 test geçti |
| Lint | 50 uyarı; 12 kullanılmayan kaynak, 10+4 eski bağımlılık, 6 çoğul adayı, 3 `DefaultLocale` |
| R8 | minify ve shrink açık |

**İmza ve CI.** İmza yalnızca GitHub Secrets ile (`KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`); yerel derleme imzasız. `ci.yml`: push (main, `feat/**`) ve PR'da test, lint, debug ve release derlemesi. `release.yml`: `v*` etiketinde test, imzalı APK, `apksigner verify`, SHA-256, GitHub Release. `copilot-ata.yml`: etiketli issue'yu Copilot'a atar.

**Dikkat: `main` üzerindeki son CI kırmızı** (run `51504932810`). Neden Maven Central'ın Robolectric jar'ı için HTTP 429 dönmesi; aynı commit'in release akışı 96/96 geçti. Kod hatası değil, ama önbellek olmadığı için tekrarlayabilir.

**Testler.** 20 dosya, 96 `@Test`; JUnit 4 ve Robolectric. `*SmokeTest` yalnızca `CI=true` veya `FASILA_SMOKE` ile çalışır. Cihaz/emülatör testi yok.

**Bağımlılıklar.** 12 `implementation` + Compose BOM, 1 `ksp`, 5 test. Ağır olanlar: Compose UI ve Material 3 (dex'in büyük kısmı olmalı; paket bazında ölçülmedi), Room, Glance (WorkManager'ı geçişli getirir; `WAKE_LOCK` ve `FOREGROUND_SERVICE` izinlerinin kaynağı büyük olasılıkla bu), DataStore. Animasyon veya görsel yükleme kütüphanesi yok. Büyük görsel yok; en büyük asset `districts_tr.tsv` (34 KB).

## 2. STANDARDS.md denetimi

Koddan okuyarak yapıldı; ekran görüntüsü veya cihaz denemesi yok.

### 2.1 En önemli bulgular

1. **İki ayrı görsel dil.** Ana ekran ve faz çekmecesi sıcak `CircadianTokens` (siyah, kor, kehribar); Geçmiş, Ayarlar, Kurulum, geçiş uyarısı, widget ve bildirim soğuk lacivert/indigo (`FasilaExtraColors`). Kullanıcı ana ekrandan Ayarlar'a geçince uygulama değişmiş gibi görünür.
2. **Açılışta yükleme durumu yok.** `FasilaUiState()` başlangıç değeri `onboarded = false`, `MainActivity` de buna bakıp `OnboardingScreen` çiziyor. DataStore okunana kadar kurulum ekranı her soğuk açılışta bir an görünebilir (cihazda doğrulanmadı).
3. **Ölü ekran.** `FeatureFlags.LEGACY_HOME = false`; `HomeScreenLegacy.kt` (714 satır), `BottomBar.kt` çubuğu (205) kullanılmıyor. R8 attığı için APK kazancı küçük, bakım kazancı büyük.

### 2.2 Renk, gradyan, simge

- **Mor/indigo:** `#4F46E5` 4 yerde (`Theme.kt` x2, `colors.xml`, widget), `#818CF8` koyu karşılığı; `indigo` sözcüğü ana kaynakta 56 satırda, `notif_indigo` 7 kez geçiyor. Ön taramadaki "62 `notif_indigo`" sayısı tüm indigo anımlarına karşılık geliyor; iki bildirim layout'unda yalnızca yeme penceresi çubuğu var. Ayrıca legacy ekranda `#6366F1`, `#A5B4FC`; ikon ve logoda indigo hilal; uyarı ekranında `0x20818CF8`. Pembe/violet yok.
- **Gradyan/parıltı:** `HomeScreen` radyal zemin; `CircadianDial` nabız atan güneş parıltısı, iki sweep gradyanı ve halo yayı; `PhasesHistorySheet` yatay ve dikey gradyan; `TransitionAlertActivity` kor+indigo radyal zemin; logo drawable'larında 3 gradyan. STANDARDS glow ve indigo gradyanı yasaklıyor.
- **Emoji:** resimsel emoji yok. İkon yerine karakter kullanılıyor: `✓` (Ayarlar, Kurulum, çekmece), `●` (çekmece), `▾▸` (Ayarlar), `‹ ›` (takvim, geri).
- **İç içe kart:** Ayarlar'da güncelleme notları `Surface`'i `SettingsCard` içinde. Belirgin başka örnek görülmedi.

### 2.3 Kontrast ve erişilebilirlik

- AA altı: açık temada Material `onSurfaceVariant #64748B` (zeminde 4,45; `surfaceVariant` üzerinde 4,17) ve `#C2573C` üstünde beyaz (4,45). Diğer ölçülen metin çiftleri geçiyor (4,66 ile 8,33 arası).
- Takvim günleri 360 dp ekranda yaklaşık 40 dp (48 dp altı).
- Seri/ruh hali/tema gibi etiketlerin bir kısmı enum içinde sabit; `strings.xml` karşılıkları kullanılmıyor. Uyarı ekranı ve `Format.kt` içinde sabit Türkçe metin var (yalnız Türkçe sürümde sorun değil).

### 2.4 Boş ve hata durumları

- Yükleniyor: yok (2.1, madde 2).
- Boş: Geçmiş ve çekmecede metin var; Geçmiş boş kartında aksiyon yok ("Geçmişe Ekle" yalnız üstte).
- Hata: güncelleme hatası metni var, "Tekrar dene" yerine genel "Güncellemeleri denetle" düğmesi.
- Geçmiş kaydı silme onaysız ve geri alınamıyor (veri kaybı riski).

### 2.5 Animasyon

- Tek özel animasyon güneş parıltısı: 3200 ms sonsuz döngü (OLED ekranda sürekli çizim). `ANIMATOR_DURATION_SCALE == 0` ise duruyor; uyumlu.
- Sheet/snackbar Material varsayılanı. Sekme geçişi anlık, basma tepkisi yalnız ripple. 300 ms üstü arayüz geçişi yazılmamış.

### 2.6 Tipografi ve sayılar

`tnum` yalnızca ana sayaçta (ve legacy'de). Eksik: Geçmiş istatistik kartları, faz çekmecesi süre ve saatleri, güneş saatleri satırı, geçiş uyarısındaki 52 sp saat. En basit çözüm `Theme.kt` tipografi stillerine `fontFeatureSettings = "tnum"`. Font tek aile (sistem). Glance widget bu özelliği desteklemiyor olabilir (bakılmadı).

### 2.7 Temizlik ve hız

- Debug logu yok; 9 `Log.w/e` çağrısının hepsi hata yolunda. `TODO/FIXME` yok.
- **Recomposition:** `state` her saniye yeni örnek; Geçmiş ve Ayarlar tüm state'i aldığı için saniyede bir yeniden kompoze oluyor (koddan çıkarım, ölçülmedi). Ana ekranda dial değerleri zaten 1/720'ye yuvarlanıyor. Listelerde `key` var.
- **Kaynaklar:** `localeFilters` yok, `resources.arsc` içinde kütüphanelerin tüm dilleri duruyor. 12 kullanılmayan string.
- Room `exportSchema = false`: ileride migrasyon testi yapılamaz.
- `MainActivity.readAppVersionName()` içinde elle güncellenen `"0.4.1"` yedeği.
- Doküman eskimiş: `.github/copilot-instructions.md` eski Kotlin/AGP/BOM sürümlerini yazıyor.

## 3. Önerilen özellikler (en fazla 3)

1. **Yeme penceresi kapanış hatırlatması.** Pencere bitmeden 15/30/60 dk önce tek, sessiz bildirim ("son öğün"). Mevcut `AlarmScheduler` üzerine; varsayılan kapalı.
2. **Otomatik yerel yedek.** Android yedeği 0.4.1'de kapatıldı; telefon kaybında geçmiş gider. Kullanıcının seçtiği klasöre (SAF) oruç bitince JSON yazılır, son 3 dosya tutulur. Yeni izin ve bağımlılık yok.
3. **Sirkadiyen haftalık pencere.** Faz çekmecesinde önümüzdeki 7 günün gün batımı, gün doğumu ve oruç süresi. Tamamen çevrimdışı, `SolarCalculator` hazır; yalnız sirkadiyen modda.

Yeni bağımlılık gerekmiyor.

## 4. İş bölümü

Sıra: **Dalga 1: C tek başına. Dalga 2: A ve B paralel** (en fazla 2 alt ajan). Dalga 2'de A ve B'nin dosya listeleri kesişmez. C ile A'nın ortak dosyaları (`MainActivity.kt`, `MainViewModel.kt`) yalnızca sırayla değişir: C birleşmeden A başlamaz.

Dal: `upgrade/polish-v2`; dalga 2'de iki alt dal. Kısaltma: `K = app/src/main/java/com/lyldz/fasila`, `R = app/src/main/res`.

### Paket C: Hız, temizlik, test, doküman (Claude), dalga 1

İşler:
- Legacy ekranı ve bayrağı sil; `MainTab` enum'unu `K/ui/MainTab.kt`'ye taşı.
- `isLoaded` alanı ekle; DataStore gelene kadar boş zemin göster (kurulum ekranı yanıp sönmesin), testiyle.
- Geçmiş/Ayarlar'a saniyelik alanları sabitlenmiş state ver (`MainActivity` içinde).
- `localeFilters += "tr"`, sürüm yedeğini `BuildConfig`'e bağla, Room `exportSchema`.
- CI: Robolectric jar önbelleği (429 için).
- Dalga 2 için boş slot composable'ları oluştur: `K/ui/feature/ReminderSettings.kt`, `AutoBackupSettings.kt`, `CircadianWeek.kt` (yalnızca onaylanan özellikler).

Dosyalar: `build.gradle.kts`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `gradle/**`, `gradle.properties`, `.github/**`, `.gitignore`, `README.md`, `docs/**`, `K/MainActivity.kt`, `K/ui/{HomeScreenLegacy,BottomBar,FeatureFlags}.kt` (sil), `K/ui/SubScreen.kt`, `K/ui/MainTab.kt` (yeni), `K/ui/MainViewModel.kt` (yalnız `isLoaded`), `K/data/Db.kt` (yalnız `exportSchema`), `app/schemas/**`, `app/src/test/**/LoadingGateTest.kt` (yeni).

Kapanış ölçümü (dalga 2 birleşince): APK boyutu, test sayısı, lint sayısı, `fasila.md` güncellemesi.

### Paket A: Özellik ve mantık (Pi veya Claude), dalga 2

İşler: 3 özelliğin mantığı ve slot composable içerikleri (klasör seçici composable içinde `rememberLauncherForActivityResult` ile, `MainActivity`'ye gerek yok); kullanılmayan stringlerin silinmesi.

Dosyalar: `K/core/**`, `K/data/**`, `K/notify/{AlertScheduler,Notifier,Receivers,LiveProgressNotification}.kt`, `K/FasilaApp.kt`, `K/tile/**`, `K/ui/MainViewModel.kt`, `K/MainActivity.kt`, `K/ui/feature/**`, `R/values/strings.xml`, `R/xml/**`, `app/src/main/AndroidManifest.xml`, mevcut `core/data/notify` testleri ve yeni `feature` testleri.

### Paket B: Tasarım, animasyon, anti-slop (Pi veya Claude), dalga 2

İşler: tek palete geçiş (sahip kararı); glow ve süs gradyanlarını kaldır; AA altı renkleri düzelt; tipografiye `tnum`; karakter simgeleri yerine vektör ikon; iç içe kartı düzleştir; takvim dokunma alanı; boş durumda tek aksiyon; geçmiş kaydı silmede onay diyaloğu; basma ve sekme geçişi (100 ile 250 ms, reduced-motion uyumlu); slot composable çağrılarını Ayarlar ve çekmeceye yerleştir.

Dosyalar: `K/ui/theme/**`, `K/ui/{HomeScreen,CircadianDial,PhasesHistorySheet,HomeOverlays,HistoryScreen,SettingsScreen,OnboardingScreen,LocationSheet,SystemPermissions,ReducedMotion,Format,HomeIntents}.kt`, `K/notify/TransitionAlertActivity.kt`, `K/widget/**`, `R/{layout,drawable,mipmap-anydpi-v26,values-night}/**`, `R/values/{colors,themes}.xml`, `R/values/strings_ui.xml` (yeni), yeni UI testleri ve `*SmokeTest.kt`.

`Notifier` renkleri kaynak adıyla okuduğu için B yalnız `colors.xml` değerlerini değiştirir; kanal ışık rengi (`Notifier.kt:132`) A'da.

### Teslim kontrolü

Temiz build, testler yeşil, öncesi/sonrası APK boyutu, gradyan/indigo araması, cihazda 3 senaryo: soğuk açılış; oruç başlat/bitir ve canlı bildirim; Ayarlar ile ana ekranın açık/koyu görünümü.

## Dalga 1 sonucu ve Dalga 2 sözleşmeleri

Paket C tamamlandı: 99 test geçti, imzasız release APK 2.262.816 bayt (önce 2.469.272). Lint 62 uyarı; artışın nedeni legacy ile birlikte boşa çıkan stringler (`UnusedResources` 25, Paket A siler).

Slot composable'ları `K/ui/feature/` altında (paket `com.lyldz.fasila.ui.feature`). İmzalar sabit; **A içlerini doldurur, B yalnız çağırır.**

- `ReminderSettings(settings: FasilaSettings, onUpdateSettings: ((FasilaSettings) -> FasilaSettings) -> Unit, modifier: Modifier = Modifier)`: Ayarlar'da "Tam Ekran ve Bildirimler" kartının içine; kart ve başlık çizmez.
- `AutoBackupSettings(...)`: aynı parametreler; yedek dışa/içe aktarma kartının içine; kart ve başlık çizmez; klasör seçici kendi içinde.
- `CircadianWeek(settings: FasilaSettings, nowEpochMs: Long, modifier: Modifier = Modifier)`: faz çekmecesine; sirkadiyen değilse hiçbir şey çizmez, başlığını kendisi çizer.

Dalga 2 notları:
- A, slot içlerinde `LocalFasilaColors` / `LocalCircadian` belirteçlerini okur; B belirteç adlarını değiştirmez, yalnız değerlerini.
- Geçmiş ve Ayarlar'a `pinnedForSlowScreens()` ile sabitlenmiş state gelir: `nowEpochMs` gün başıdır, `timerSnapshot` ve `circadianSchedule` boştur. Bu ekranlarda canlı saat gerekiyorsa slot içinde ayrıca okunmalı.
- `MainTab.labelRes` kaldırıldı; `nav_*` stringleri boşta.
- `FasilaSettings`'e yeni alan ekleyen A, `Backup` dışa/içe aktarmayı da güncellemeyi değerlendirmeli.

## 5. Sahip kararı gereken noktalar (karara bağlandı, yukarıya bakın)

1. **Palet.** `fasila.md` "Palet 3: Gece İndigosu ve Bakır" kararını kesin olarak yazıyor, STANDARDS ise indigoyu yasaklıyor; ana ekran da zaten sıcak palete geçmiş.
   - **a (öneri):** Her yerde sıcak "Kor" paleti; vurgu `#E8845A` / `#A9441F`, yeme durumu için sakin yeşil `#9DBFA4` / `#3F6B4F` (zeminde 10,07 ve 5,62).
   - b: Lacivert zemin ve bakır kalsın, yalnız indigo yeşil/turkuazla değişsin.
   - c: Palet 3 aynen kalsın, STANDARDS için Fasıla istisnası.
2. **İkon ve logo.** Palet değişirse indigo hilal ve lacivert zemin de yenilensin mi? (Öneri: evet, şekil aynı, yalnız renk.)
3. **Dial efektleri.** "Parlayan halka" önceki bir ürün kararıydı. Öneri: nabız ve halo kalksın, ilerleme düz tek renk olsun. Alternatif: yalnız halka gradyanı kalsın.
4. **Özellikler.** Üçünden hangileri yapılsın? (Öneri: 1 ve 2; 3 isteğe bağlı.)
5. **Legacy ana ekran** silinsin mi? (Öneri: evet; git geçmişinde ve `yedek-2026-12-19-oled-ui` etiketinde geri dönüş mümkün.)

## Uygulama ve Entegrasyon Özeti (2026-12-27)

Bu tur **v0.5.0** (`versionCode 500`) olarak yayınlanır.

- **Dalga 1 (Paket C):** legacy ekran silindi, açılışta yükleme kapısı, `tr` kaynak filtresi, Room şeması, CI Robolectric önbelleği, özellik slotları.
- **Dalga 2 (A ve B):** yeme penceresi hatırlatması, otomatik yerel yedek (son 3 dosya), sirkadiyen 7 günlük pencere; Kor/yeşil tek palet, yeni renklerde simge/logo, düz dial, AA kontrast, `tnum`, vektör ikonlar, silme onayı, kısa animasyonlar.
- **Dalga 3 (entegrasyon):** merge'ler çakışmasız. Bildirim büyük simgesinin lacivert zemini düzeltildi, boşta kalan 3 string silindi, Ayarlar slot ayırıcıları ve 7 gün başlığının stili hizalandı.

| Ölçüm | Önce (`f14334f`) | Sonra |
|---|---|---|
| Test | 96 | 117, 0 hata |
| Lint | 50 uyarı, 12 `UnusedResources` | 0 hata, 38 uyarı, 0 `UnusedResources` |
| İmzasız release APK | 2.469.272 bayt | 2.279.607 bayt (-189.665) |
| Bağımlılık | 12 `implementation` + BOM | aynı |

Cihazda veya emülatörde görsel doğrulama yapılmadı.

---

## v0.6.0 — P0 bütünlük dalgası (2026-12-28, dal: `upgrade/v0.6.0`)

Taban: `main` @ `57d31b2` (`v0.5.0`). Bu dalga yalnızca denetim raporundaki **P0** maddelerini kapatır; F-01/F-02/F-03 özellikleri ve P1/P2 arayüz işleri `v0.7.0` dalgasına bırakılmıştır. Sürüm: **`v0.6.0`** (`versionCode 600`). Orijinal repo (`/root/repolar/fasila`) salt-okunur olduğu için çalışma `/root/dsh-workspace/fasila-v0.6.0` kopyasında yapılmış, değişiklikler GitHub'da `upgrade/v0.6.0` dalı → PR → `main` → `v0.6.0` etiketiyle yayınlanmıştır.

### Yapılanlar
- **Evre tutarlılığı:** 3'lü görsel gruplar `Sindirim / Kan Şekeri Dengesi / Derinleşen Açlık`; ana ekran durum etiketi artık 6 evreli `MetabolicPhase` başlığını kullanır (bildirim/widget/tile ile aynı). 7 günlük sirkadiyen tabloda "Doğuş" = ertesi gün doğuşu (`fastEndSunriseEpochMs`); `SunRow` offset'leri uygular. Sirkadiyen hedef hesapları `scheduleAt` tabanlı tek kaynağa indirildi (8s/6s yapay tabanları kaldırıldı).
- **Sirkadiyen durum makinesi:** Gecikmiş/atlanmış geçişlerde aradaki tamamlanmış gece oruçları backfill edilir (rest/skip/tekrar kurallarıyla, son 7 gün); yeni oturum `latestEndedAtMs` ile çakışmasız başlar; faz uyuşmazlığı onarılır. `switchProtocol` "Şimdi uygula"da eski oturum `now`'da kapanır, yeni oturum geçmişe tarihlenmez; "Sonraki oruca uygula"da oturum kilitlenmez (eylemler aktif protokole göre). Sirkadiyen semantiği `settings.protocol.isCircadian` iken aktif protokol ne olursa olsun uygulanır (gece ~23 saatlik yeme açılmaz; erken bitirme gerçek gün doğuşuna kadar atlanır). `undoLastFastEnd` otomatik yeme oturumunu siler; normal tamamlanmış oruçta undo sonrası sync'in yeniden kapatmaması için `circadianReopenedSessionId` kalıcı işareti tutulur (cihaza özel, yedeğe yazılmaz).
- **Geçmiş bütünlüğü:** Manuel ekleme/düzenleme hedefi girilen süreden değil seçilen protokolden hesaplanır (`CUSTOM`/`CIRCADIAN`/diğer); `updatePastFast` yeni imzasıyla başlangıç, süre (dakika hassasiyetinde 1–168 sa), protokol, ruh hali ve notu günceller; `end <= now`, çakışma ve süre sınırları repo düzeyinde doğrulanır. Ekleme/düzenleme saat adımlayıcıları toplam dakika ile taşma/ödünçleme yapar; düzenlemede gelecekte başlangıç engellenir, bitiş `now`'a kırpılır.
- **Uyarı güvenliği:** Geçiş alarmı ve bildirim aksiyonları `sessionId` (+ `startMs`/`targetMs`) taşır; `AlarmReceiver` sync öncesi oturum+hedef doğrular; `NotificationActionReceiver` bayat END/START/EXTEND/MARK_REST aksiyonlarını yok sayar; aktif sirkadiyen-dışı oturumda START/EXTEND izinlidir (Y-02). `TransitionAlertActivity` yalnız ilgili oturumda işlem yapar. `FasilaApp.maybeShowMissedAlert` son 12 saatte kaçırılan hedef için (aktif oturum veya sirkadiyen tamamlanan oruç) tek seferlik telafi uyarısı gösterir; `CIRCADIAN_SUNSET` marker'ı ezmez. Ayarlar'da kesin alarm izni yoksa "uyarılar gecikebilir" notu görünür.
- **Yedek güveni:** İçe aktarma cihaza özel alanları sıfırlar (`autoBackupEnabled=false`, `autoBackupTreeUri=""`, son yedek/uyarı işaretleri, skip); `Backup.importJson` `start/end > now`, kayıt sayısı (50k/20k), `completedTarget` yeniden hesabı ve skip sınırlaması ekler. Otomatik yedek kalıcı SAF iznini ve 15 dk backoff'u kontrol eder; `lastAutoBackupOkMs/AttemptMs/Error` kalıcıdır ve `AutoBackupSettings`'te gösterilir. Budama dosya adı zaman damgasına göre yapılır, yeni doküman id'si korunur, budama hatası yazım hatası sayılmaz.
- **Kilit ekranı / açılış:** `TransitionAlertActivity` kaydırılabilir gövde + sabit aksiyonlar, 52 sp `tnum` + fontScale clamp/ellipsis, `EAT_DONE`/`CIRCADIAN_SUNSET` metin tekrarları temizlendi, `action_ok_close` "Tamam". `app_window_bg` gündüz/gece ayrıldı (`Theme.Fasila` gündüz `Material.Light`, `values-night/themes.xml`); `LoadingGate` statik "fasıla" markası gösterir. Mola günü aktif sirkadiyen orucu silecekse onay diyaloğu açılır; erken bitirme sonrası `BUGÜN ATLANDI` durumu ve devam saati gösterilir.
- **Doküman:** README izin listesi (birleşik manifest dâhil), 974 ilçe/CC BY 4.0 atfı, ekran adları, etiketler, `UPGRADE_PLAN` bağlantısı, CI komutu, workflow listesi, özel oruç/erteleme aralıkları güncellendi; `docs/live-notification.md` ve `.github/copilot-instructions.md` düzeltildi.

### Doğrulama
- `CI=true ./gradlew testDebugUnitTest`: **173/173 test** (30 sınıf), 0 hata/0 atlama; `HistoryScreenStepperTest` saat/etiket adımlayıcı ve hedef saf mantığını, `HomeSkippedAndActionsTest` atlandı durumu/aktif protokol/onay diyaloğunu, `FastingWindowsTest` boşluk pencerelerini, `CircadianSyncTest` Y-01/Y-07/Y-08/O-02/O-03/manuel/backup senaryolarını, `AlertSessionSecurityTest` bayat aksiyon/kaçırılan uyarıyı, `AutoBackupFlowTest` izin/backoff/prune akışını kapsar.
- **Robolectric notu:** `HistoryScreen` diyalog UI testleri Robolectric'te odaklanan `OutlinedTextField` cursor-blink yüzünden idle olmadığı için (tanılama: `textFieldOnly` fail, slider/chip/scroll pass) saat/hedef mantığı saf yardımcı testlere indirildi; diyaloğun gerçek cihazda dokunarak doğrulanması gerekir.
- **Build/APK (izole Gradle ortamı, `--offline`):** `CI=true ./gradlew testDebugUnitTest lintDebug assembleRelease` → **BUILD SUCCESSFUL** (35m39s; izole `GRADLE_USER_HOME` kopyası; paylaşılan daemon başka oturumla çakışmasın diye). Test **173/173** (30 sınıf, 0 hata/0 atlama). Lint: **0 hata / 37 uyarı**, `UnusedResources 0` (GradleDependency 13, UseKtx 10, PluralsCandidate 5, DefaultLocale 4, RtlSymmetry 2, ObsoleteSdkInt 1, Typos 1, UnusedAttribute 1; offline olduğu için NewerVersionAvailable/AGP güncelleme uyarıları çıkmadı). Debug APK **12.459.451 B**; imzasız release APK **2.298.319 B** (v0.5.0: 2.279.607 B → **+18.712 B / +%0.82**; R8+shrink açık). İmzalı APK ve GitHub Release, `v0.6.0` etiketiyle `.github/workflows/release.yml` akışında üretilir; yayınlanan APK/SHA ve sürüm notları release sayfasında doğrulanır.

### Bu dalgada yapılmayanlar (sonraki dalgalar)
- **F-01** tam yedek önizleme/geri yükleme özeti ve güvenlik yedeği; **F-02** çevrimdışı ilçe seçici; **F-03** planlı mola günleri/seri görünürlüğü — `v0.7.0` dalgasına bırakıldı.
- P1/P2 arayüz: seçili `FilterChip`'lerin Kor'a bağlanması, ısı haritası Kısmi/Mola görünürlüğü, 3:1 sınır/iz/güneş, `FasilaTokens` birleşimi, Ayarlar IA, takvim erişilebilirliği, mikro-etkileşim seti, `CircadianWeek` sıralaması vb.
- Güvenlik/sağlamlaştırma: KGP/`org.json` CVE yükseltmeleri, birleşik manifest izinlerinin `tools:node="remove"` ile ayıklanması, CI action SHA pinleme, release etiket doğrulaması, `LICENSE`, `fasila.md`/`PORTFOLIO_BOARD` güncellemesi (salt-okunur hafıza), cihaz/emülatör doğrulaması.
