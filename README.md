# Hitung Pondasi

Aplikasi Android (Kotlin + Jetpack Compose, offline) untuk perhitungan:

- **Pondasi telapak (footplate)**: daya dukung tanah dari N-SPT (Meyerhof, revisi Bowles) atau qa manual,
  kontrol eksentrisitas & tegangan tanah, geser satu arah, geser pons, tulangan lentur, pencarian ukuran minimum otomatis.
- **Tiang pancang & pilecap**: tiang bulat, persegi, spun pile, dan bore pile.
  Tahanan aksial dari kekuatan bahan dan SPT (Meyerhof), tahanan lateral (Brinch Hansen),
  gaya aksial/lateral tiap tiang, geser satu arah, geser pons, tulangan lentur & susut pilecap.
- **Laporan PDF** berisi seluruh langkah perhitungan.

Acuan: SNI 2847 (beton) dan SNI 8460 (geoteknik). Hasil perhitungan wajib diperiksa oleh perencana yang berwenang.

## Struktur

- `core/` — mesin perhitungan Kotlin murni + uji (dicocokkan dengan contoh Excel pondasi tower crane Cipete).
- `app/` — aplikasi Android.

## Build

```
./gradlew :core:test          # uji perhitungan (tidak perlu Android SDK)
./gradlew :app:assembleDebug  # APK, perlu Android SDK
```

GitHub Actions membangun APK otomatis pada setiap push (lihat tab *Actions* → artifact `HitungPondasi-apk`).

---

# Hitung Beton

Aplikasi Android kedua di repo ini (`beton-core/` + `beton-app/`) untuk perhitungan beton bertulang
menurut SNI 2847:2019, dengan laporan PDF langkah demi langkah seperti Hitung Pondasi.

- **Balok persegi** (SRPMB / SRPMM / SRPMK): lentur tumpuan & lapangan dengan kompatibilitas regangan
  (tulangan rangkap, dua lapis), φ dari regangan εt, As,min, syarat rasio momen ujung, geser desain kapasitas
  (Mpr / Mn), Vc = 0 di sendi plastis SRPMK, jarak sengkang per sistem, torsi (ambang, kecukupan penampang, At/s, Al),
  tinggi minimum. Jumlah tulangan & jarak sengkang otomatis atau input.
- **Kolom persegi & lingkaran** (sengkang/spiral): diagram interaksi P–M (digambar di laporan), lentur dua arah
  Bresler / kontur beban, pembesaran momen rangka tak bergoyang, kolom kuat–balok lemah, geser desain kapasitas,
  tulangan pengekang Ash / ρs, lo, hx, so.
- **Pelat satu & dua arah**: tebal minimum, pembebanan, momen metode jalur (Grashof) atau input manual,
  tulangan lentur & susut, kontrol geser.
- **Pondasi telapak** (versi web, memakai mesin `core/` Hitung Pondasi): daya dukung SPT, tegangan tanah, geser, pons, tulangan, ukuran otomatis.
- **Panjang penyaluran & sambungan lewatan**: ld tarik (Ps. 25.4.2.3), kait standar, tekan, lewatan kelas A/B & tekan.

```
./gradlew :beton-core:test          # uji perhitungan
./gradlew :beton-app:assembleDebug  # APK, perlu Android SDK
```

APK tersedia di GitHub Actions sebagai artifact `HitungBeton-apk`.

## Versi web (tanpa unduh, bisa offline)

Tab pertama **Pembebanan** menghitung beban mati, hidup, angin (SNI 1727:2020) dan gempa statik ekivalen (SNI 1726:2019)
untuk gedung beraturan, lalu gaya aksial, geser dan momen arah x & y pada kolom (metode portal) beserta kombinasi beban;
hasilnya bisa langsung dipakai di tab Kolom dan Pondasi Telapak.

`beton-web/` mengompilasi mesin perhitungan `beton-core` yang sama ke JavaScript dan menyajikannya sebagai
aplikasi web progresif (PWA). Setelah dibuka sekali, aplikasi tersimpan di peramban dan tetap berjalan tanpa internet;
di HP bisa dipasang ke layar utama ("Tambahkan ke layar utama"). Laporan dicetak / disimpan PDF dari tombol
*Cetak / simpan PDF*.

```
./gradlew :beton-web:site     # hasil di beton-web/build/site
```

Workflow `pages.yml` menerbitkan situs ke GitHub Pages pada setiap push ke `main`
(aktifkan sekali di Settings → Pages → Source: **GitHub Actions**). Alamatnya:
https://dinaagustina817-pixel.github.io/HitungPondasi/
