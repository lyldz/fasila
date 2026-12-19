# İlçe verisi bildirimi

`app/src/main/assets/districts_tr.tsv`: Türkiye ilçe merkezleri (974 ilçe, 81 il).

- Kaynak: GeoNames (https://www.geonames.org), `TR.zip` dökümündeki `ADM2` kayıtları; il adları `admin1CodesASCII.txt` ile eşlendi
  ve uygulamadaki `TurkeyCities` yazımına çevrildi. İndirme tarihi 2026-12-19.
- Lisans: Creative Commons Attribution 4.0 (CC BY 4.0). Atıf: uygulamada Ayarlar > Uygulama ve Güncelleme altında.
- Kullanım: GPS koordinatına en yakın ilçe merkezi cihazda haversine ile bulunur (`core/DistrictIndex.kt`); koordinat ağa gönderilmez.
  100 km'den uzaksa (ör. yurt dışı) liste kullanılmaz, Google Geocoder yedek denenir, o da yoksa yalnızca koordinat yazılır.
- Sınır: ilçe MERKEZİNE en yakınlık esastır; ilçe sınırı poligonu değildir, sınır boylarında komşu ilçe çıkabilir.
