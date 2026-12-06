# Fasıla

> Çevrimdışı, reklamsız, aboneliksiz ve sade **aralıklı oruç & sirkadiyen sayaç** Android uygulaması.

---

## Vizyon ve Yaklaşım

**Fasıla**, dikkat dağıtan diyet koçlukları, abonelik duvarları ve takip analizleri olmadan; yalnızca bilinçli açlık–beslenme döngüsünü sakin, güvenilir ve estetik biçimde takip etmeye odaklanır.

### Temel Özellikler (Planlanan v0.1)
- **Canlı Sayaç & Metabolik Evreler:** Tek ekrana sığan dairesel sayaç; hedef dolduğunda artı süre (`+00:25`) saymaya devam etme ve 6 temel metabolik evre *(Sindirim, Kan Şekeri Dengesi, Yağ Yakımı, Hafif Ketozis, Otofaji Başlangıcı, Derin Yenilenme)*.
- **Oruç ↔ Yeme Penceresi Döngüsü:** Oruç tamamlandığında otomatik yeme penceresi sayacına geçiş *(ayarlardan yalnızca oruç sayacına alınabilir)*.
- **Tüm Protokoller + Sirkadiyen Mod:** `12:12`, `14:10`, `16:8`, `18:6`, `20:4`, `OMAD (23:1)`, `36s`, `5:2`, özel saat penceresi ve tamamen **çevrimdışı astronomik hesapla Gün Batımı → Gün Doğumu Sirkadiyen Oruç** *(opsiyonel GPS veya il/ilçe seçimi + dakika kaydırma ofseti)*.
- **Gerçek Hayata Uyum:** Başlangıç/bitiş saatini sonradan düzeltme, geçmiş güne manuel kayıt, özelleştirilebilir seri eşiği ve seriyi bozmayan **Mola / Joker Günü**.
- **Şaşmayan Sistem Katmanı:** Zaman geçişlerinde **tam ekran uyarı ekranı** (`FullScreenIntent`, Android 14+ uyumlu; *Bitir / Başlat, +30 dk Uzat, Kapat*), sabit canlı sayaç bildirimi, Glance Ana Ekran Widget'ı ve Hızlı Ayarlar Kutucuğu (*Quick Settings Tile*).
- **Mahremiyet & Yedeklilik:** Google Play Services ve üçüncü taraf analitik içermez; merkezi ayar doğrulaması, yerel JSON yedekleme ve GitHub Releases üzerinden uygulama içi güncelleme içerir.

### Asla Eklenmeyecekler
- Kalori sayma, yemek/tarif günlüğü veya kilo takibi
- Sosyal akış, liderlik tablosu veya abonelik/reklam duvarı
- Yapay zeka koç veya dış sunucu bağımlılığı

---

## Teknoloji Yığını (Hedef)
- **Platform:** %100 Native Android (Kotlin · Jetpack Compose · Material 3)
- **Veri:** Room SQLite · Jetpack DataStore Preferences
- **Sistem:** `AlarmManager` (`setExactAndAllowWhileIdle`) · `FullScreenIntent` · Jetpack Glance AppWidget · Quick Settings `TileService`
- **Dağıtım:** GitHub Actions CI & İmzalı Release APK

---

## Durum ve Yol Haritası
1. [x] Kapsam ve ürün tasarımı (`/plan` & `/grill-me`)
2. [ ] Görsel kimlik seçimi (Logo, 24 dp bildirim simgesi, açık/koyu tema paleti)
3. [ ] Teknik uygulama mimarisi & `v0.1` çekirdek geliştirme
4. [ ] Testler, GitHub Actions CI & ilk Release APK
