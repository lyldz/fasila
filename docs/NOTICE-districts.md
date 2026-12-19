# İlçe verisi bildirimi

`app/src/main/assets/districts_tr.tsv`: Türkiye ilçe merkezleri (974 ilçe, 81 il).

- Kaynak: GeoNames (https://www.geonames.org), `TR.zip` dökümündeki `ADM2` kayıtları; il adları `admin1CodesASCII.txt` ile eşlendi
  ve uygulamadaki `TurkeyCities` yazımına çevrildi. İndirme tarihi 2026-12-19.
- Lisans: Creative Commons Attribution 4.0 (CC BY 4.0), https://creativecommons.org/licenses/by/4.0/ . Atıf: uygulamada
  Ayarlar > Uygulama ve Güncelleme altında.
- Değişiklik açıklaması: GeoNames verisi işlendi. Yalnızca `ADM2` (ilçe) kayıtları alındı, ad/il/enlem/boylam sütunlarına
  indirgendi, "İlçesi/District" ekleri atıldı, il adları `TurkeyCities` yazımına çevrildi. Veri başka bir değişiklik içermez.
- Kullanım: GPS koordinatına en yakın ilçe MERKEZİ cihazda haversine ile bulunur (`core/DistrictIndex.kt`); sonuç "yaklaşık"tır.
  Cihazda yapılan bu yerel eşleşmede koordinat ağa gönderilmez.
- Eşleşme yoksa (en yakın ilçe merkezi 100 km'den uzak, ör. yurt dışı; ya da liste okunamadı) platformun Geocoder servisi
  koordinatı alır (cihaz üreticisinin/Google'ın adres servisine gidebilir). O da sonuç vermezse yalnızca koordinat yazılır.
- Sınır: ilçe sınırı poligonu değil, yalnızca en yakın ilçe merkezi esastır; sınır boylarında komşu ilçe çıkabilir.
