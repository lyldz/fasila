# Kilit ekranı canlı bildirimi (Android 16 / API 36)

`SDK_INT >= 36` olan cihazlarda sürekli bildirim `Notification.ProgressStyle` + "promoted ongoing" olarak gösterilir
(`notify/LiveProgressNotification.kt`). Daha eski cihazlarda mevcut Chronometer + RemoteViews yolu (`Notifier.updateOngoingNotification`)
olduğu gibi çalışır; ProgressStyle üretilemezse (istisna) yine o yola düşülür.

## Ne gösterir
- Başlık/metin: mevcut oruç/yeme metinleri.
- İlerleme: 3 parça (oruç: sindirim 0-4 sa, kan şekeri dengesi 4-12 sa, derinleşen açlık 12 sa-hedef; hedef kısaysa boş parça atılır;
  yeme penceresi: hedef üç eşit parça). Birim dakika, hesap `core/LiveProgress.kt`.
- Eylemler: "Orucu Erken Bitir" (sirkadiyen oruçta), "Orucu Bitir" (diğer oruçlarda), "Orucu Başlat" (yeme penceresinde, sirkadiyen dışı), "Faz Detayı"
  (`fasila://phases` derin bağlantısı + `EXTRA_OPEN_PHASES`; `MainActivity.onNewIntent` → `HomeIntents` → Fazlar ve Geçmiş çekmecesi açılır).
- Durum çubuğu çipi: canlı chronometer (`setWhen` + `setUsesChronometer`). `setShortCriticalText` bilinçli kullanılmadı:
  statik metindir, bildirim ~15 dk'da bir yenilendiği için bayatlar.
- `canPostPromotedNotifications()` false ise (kullanıcı Ayarlar > Bildirimler > Canlı bildirimler'i kapattıysa) bildirim
  normal ProgressStyle olarak görünür, promoted extra'sı false yazılır (`setRequestPromotedOngoing` bu SDK'da yok;
  platformun okuduğu `android.requestPromotedOngoing` anahtarı kullanılır). Manifestte `POST_PROMOTED_NOTIFICATIONS` var.
  API 36 yolu bu depodaki Robolectric testlerinde çalıştırılmıyor (testler `sdk=34`); cihaz/emülatör doğrulaması gerekir.

## Kart içi özel çizim sınırları
- Promoted/canlı bildirim özel `RemoteViews` (custom content view) KABUL ETMEZ; eski yoldaki özel düzen, Kor/yeşil çubuk ve
  Chronometer görünümü bu kolda kullanılamaz.
- ProgressStyle yalnızca: parça uzunlukları/renkleri, nokta (Point) işaretleri, izleyici (tracker) / başlangıç / bitiş simgesi ve
  `styledByProgress` sağlar. Serbest çizim, gradyan, özel yazı tipi, kart içi saat yoktur; ilerlemeyi sistem çizer.
- Çip metni sistem tarafından kısaltılır (~7 karakter); chronometer çipi biçimini sistem belirler ("+" öneki verilemez),
  hedef aşıldığında sayaç hedeften itibaren yukarı sayar.
- Promoted bildirim için gereksinimler: ongoing, başlık var, renklendirilmiş (colorized) değil, kanal MIN önemde değil.
- Sistem, uygulama başına promoted bildirimi kullanıcı ayarıyla kapatabilir; kod buna saygı duyar.
