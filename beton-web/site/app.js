/* Hitung Beton — antarmuka web. Mesin perhitungan: betoncore.js (dikompilasi dari beton-core Kotlin). */
(function () {
  "use strict";
  const mod = window.betoncore || window["HitungPondasi:beton-web"];
  const core = (mod && mod.id && mod.id.beton.web) || null;

  const SYS = [["SRPMB", "SRPMB"], ["SRPMM", "SRPMM"], ["SRPMK", "SRPMK"]];
  const project = [
    { g: "Identitas laporan" },
    { k: "project", l: "Nama proyek", t: "text", v: "", w: 2 },
    { k: "element", l: "Elemen", t: "text", v: "" },
    { k: "engineer", l: "Perencana", t: "text", v: "" },
  ];

  const TUTORIAL = `
<header class="rh"><div><p class="eyebrow">Panduan pemakaian</p><h2>Cara memakai Hitung Beton</h2>
<p class="tl">Aplikasi ini menghitung beban gedung, lalu memeriksa balok, kolom, pelat, pondasi telapak dan panjang penyaluran tulangan, dan menghasilkan laporan perhitungan langkah demi langkah.</p></div></header>

<section class="rs"><h3>1. Alur kerja yang disarankan</h3>
<ol class="steps">
<li><b>Pembebanan</b>: isi denah (jumlah as dan jarak kolom), jumlah dan tinggi lantai, beban mati dan hidup, angin, serta data gempa. Tekan <b>Hitung</b>.</li>
<li>Di laporan Pembebanan tekan <b>Pakai di tab Balok →</b>. Gaya dalam balok (Mu, Vu, wu, ln) dan ukuran balok terisi otomatis dan tulangan balok langsung dihitung.</li>
<li>Kembali ke tab Pembebanan, tekan <b>Pakai di tab Kolom →</b>. Semua kombinasi beban (Pu, Mux, Muy, Vux, Vuy) pindah ke tab Kolom.</li>
<li>Kembali lagi, tekan <b>Pakai di tab Pondasi Telapak →</b>. Pu terbesar dan momennya terisi. Isi data tanah SPT, lalu centang <i>Cari ukuran minimum otomatis</i> bila ukuran pondasi belum ditentukan.</li>
<li><b>Pelat</b> dan <b>Penyaluran</b> diisi tersendiri (bentang pelat, tebal, beban; diameter tulangan dan selimut).</li>
<li>Simpan setiap laporan sebagai PDF (lihat bagian 4).</li>
</ol>
<p class="tip">Semua isian tersimpan otomatis di perangkat ini. Tombol <b>Contoh awal</b> mengembalikan isian tab yang sedang dibuka ke contoh bawaan.</p></section>

<section class="rs"><h3>2. Dari mana data masukan didapat</h3>
<div class="tw"><table class="rt tut"><thead><tr><th>Data</th><th>Sumber</th></tr></thead><tbody>
<tr><td>Ss, S1 (gempa)</td><td>Aplikasi <i>Desain Spektra Indonesia</i> (rsa.ciptakarya.pu.go.id) atau Peta Gempa 2017, dengan memasukkan koordinat lokasi proyek.</td></tr>
<tr><td>N-SPT, data tanah</td><td>Laporan penyelidikan tanah (boring log / SPT). N rata-rata 30 m dipakai untuk kelas situs; lapisan tanah dipakai untuk daya dukung pondasi.</td></tr>
<tr><td>Kecepatan angin V</td><td>Data BMKG setempat; 25–35 m/s umum dipakai di Indonesia bila belum ada data.</td></tr>
<tr><td>Beban hidup</td><td>Pilih fungsi ruang (SNI 1727:2020 Tabel 4.3-1). Nilainya sudah tercantum di pilihan.</td></tr>
<tr><td>SIDL, dinding</td><td>Finishing ± 0.5–1.0, plafon + ME ± 0.3–0.5 kN/m²; dinding bata ringan ± 1.0 kN/m² merata ekivalen.</td></tr>
<tr><td>Mu, Vu balok; Pu, Mu kolom</td><td>Dari tab Pembebanan (perkiraan metode koefisien dan portal), <b>atau</b> dari hasil analisis ETABS / SAP2000 / MIDAS: ambil gaya dalam terbesar dari kombinasi beban untuk elemen yang ditinjau.</td></tr>
<tr><td>Ukuran elemen awal</td><td>Perkiraan: tinggi balok ≈ L/12, lebar ≈ ½h; kolom ≥ 300 mm (SRPMK); pelat ≈ L/30–L/36.</td></tr>
<tr><td>fc', fy</td><td>Spesifikasi teknis proyek (mis. fc' 25–30 MPa, BJTS 420).</td></tr>
</tbody></table></div></section>

<section class="rs"><h3>3. Membaca laporan</h3>
<ul class="steps">
<li>Kotak kanan atas menunjukkan kesimpulan: <span class="pill ok">SEMUA KONTROL AMAN</span> atau <span class="pill ng">n KONTROL TIDAK MEMENUHI</span>. Kontrol yang gagal juga didaftar di bawah judul.</li>
<li>Tiap baris berisi <b>uraian</b>, <b>rumus</b> dan <b>nilai</b>. Baris kontrol berwarna hijau (aman) atau merah (tidak aman) dan menampilkan perbandingan, misalnya <code>Mu ≤ φMn</code>.</li>
<li>Bila ada yang merah: perbesar penampang, tambah jumlah atau diameter tulangan, atau perkecil jarak sengkang, lalu tekan Hitung lagi. Kosongkan isian jumlah tulangan / jarak sengkang agar dihitung otomatis.</li>
<li>Tab Kolom menampilkan diagram interaksi P–M; titik beban harus berada di dalam garis biru (φPn, φMn).</li>
<li>Bagian <b>Ringkasan</b> / <b>Gambar penulangan</b> memuat gambar berskala: penampang balok (tumpuan dan lapangan), penampang kolom, denah tulangan pelat, serta denah dan potongan pondasi telapak. Gambar ikut tercetak ke PDF dan ikut tersalin (sebagai gambar) dengan tombol Salin laporan.</li>
</ul></section>

<section class="rs"><h3>4. Mendapatkan output (laporan PDF)</h3>
<p><b>Cara utama:</b> buka aplikasi dari berkas ZIP offline atau alamat GitHub Pages, hitung elemen yang diinginkan, lalu tekan <b>Cetak / simpan PDF</b>.</p>
<ol class="steps">
<li>Di jendela cetak pilih tujuan (<i>Destination</i>) <b>Simpan sebagai PDF</b> / <i>Save as PDF</i>.</li>
<li>Ukuran kertas A4. Aktifkan <i>Background graphics</i> agar warna kontrol ikut tercetak.</li>
<li>Tekan <b>Simpan</b>. Form isian tidak ikut tercetak, hanya laporannya.</li>
<li>Di HP Android: menu ⋮ Chrome → <b>Bagikan</b> → <b>Cetak</b> → Simpan sebagai PDF.</li>
</ol>
<p><b>Bila tombol cetak tidak muncul</b> (misalnya saat dibuka di dalam halaman claude.ai yang memblokir jendela cetak): tekan <b>Salin laporan</b>, lalu tempel (Ctrl+V) ke Word atau Google Docs dan simpan sebagai PDF dari sana. Tabel dan warnanya ikut tersalin.</p>
<p><b>Versi offline:</b> ekstrak <code>HitungBeton-web.zip</code>, buka <code>index.html</code> dengan Chrome/Edge. Aplikasi berjalan tanpa internet dan tombol cetak selalu tersedia.</p></section>

<section class="rs"><h3>5. Batasan</h3>
<p>Tab Pembebanan memberi perkiraan pra-desain untuk gedung beraturan (statik ekivalen, metode koefisien, metode portal). Untuk desain akhir gunakan analisis struktur 3D, periksa ketidakberaturan, simpangan antar lantai dan efek P-Δ. Semua hasil wajib diperiksa oleh perencana yang berwenang.</p></section>`;

  const MODULES = {
    tutorial: { name: "Tutorial", static: true, fields: [] },
    beban: {
      name: "Pembebanan", fn: "hitungBeban",
      desc: "Beban mati, hidup, angin (SNI 1727:2020) dan gempa statik ekivalen (SNI 1726:2019) untuk gedung beraturan, lalu gaya aksial, geser lateral dan momen arah x & y pada kolom beserta kombinasi bebannya.",
      fields: project.concat([
        { g: "Denah & tinggi gedung" },
        { k: "ncx", l: "Jumlah as kolom arah x", u: "as", v: "5" }, { k: "ncy", l: "Jumlah as kolom arah y", u: "as", v: "4" },
        { k: "sx", l: "Jarak as arah x", u: "m", v: "6" }, { k: "sy", l: "Jarak as arah y", u: "m", v: "6" },
        { k: "stories", l: "Jumlah lantai", u: "", v: "4" }, { k: "h1", l: "Tinggi lantai dasar", u: "m", v: "4" },
        { k: "h", l: "Tinggi lantai tipikal", u: "m", v: "3.6" },
        { g: "Beban mati" },
        { k: "slab", l: "Tebal pelat", u: "mm", v: "120" }, { k: "sidl", l: "SIDL lantai", u: "kN/m²", v: "1.5" },
        { k: "wall", l: "Dinding (merata)", u: "kN/m²", v: "1.0" }, { k: "sidlRoof", l: "SIDL atap", u: "kN/m²", v: "1.0" },
        { k: "beamB", l: "Balok b", u: "mm", v: "300" }, { k: "beamH", l: "Balok h", u: "mm", v: "500" },
        { k: "colB", l: "Kolom b", u: "mm", v: "500" }, { k: "colH", l: "Kolom h", u: "mm", v: "500" },
        { g: "Beban hidup (SNI 1727:2020 Tabel 4.3-1)" },
        { k: "occupancy", l: "Fungsi ruang", t: "sel", v: "OFFICE", w: 2, o: [["RESIDENTIAL", "Hunian / rumah tinggal – 1.92"], ["OFFICE", "Kantor – 2.40"], ["CLASSROOM", "Ruang kelas – 1.92"], ["CORRIDOR", "Koridor lantai atas – 3.83"], ["HOSPITAL", "Rumah sakit, ruang pasien – 1.92"], ["ASSEMBLY_FIXED", "Ruang pertemuan, kursi tetap – 2.87"], ["ASSEMBLY", "Ruang pertemuan, lobi – 4.79"], ["RETAIL", "Toko eceran lantai 1 – 4.79"], ["PARKING", "Garasi mobil penumpang – 1.92"], ["STORAGE_LIGHT", "Gudang ringan – 6.00"]] },
        { k: "roofLive", l: "Beban hidup atap", u: "kN/m²", v: "0.96" }, { k: "liveInW", l: "Fraksi L dalam W gempa", u: "", v: "0" },
        { g: "Angin" },
        { k: "windV", l: "Kecepatan angin dasar V", u: "m/s", v: "30" },
        { k: "exposure", l: "Eksposur", t: "sel", v: "B", o: [["B", "B – perkotaan"], ["C", "C – terbuka"], ["D", "D – pantai"]] },
        { g: "Gempa (lihat rsa.ciptakarya.pu.go.id untuk Ss, S1)" },
        { k: "ss", l: "Ss", u: "g", v: "0.8" }, { k: "s1", l: "S1", u: "g", v: "0.35" },
        { k: "nBar", l: "N-SPT rata-rata 30 m", u: "", v: "25" },
        { k: "site", l: "Kelas situs", t: "sel", v: "AUTO", o: [["AUTO", "Otomatis dari N-SPT"], ["SA", "SA"], ["SB", "SB"], ["SC", "SC"], ["SD", "SD"], ["SE", "SE"]] },
        { k: "risk", l: "Kategori risiko", t: "sel", v: "2", o: [["1", "I"], ["2", "II (umum)"], ["3", "III (sekolah, dll.)"], ["4", "IV (rumah sakit, dll.)"]] },
        { k: "system", l: "Sistem rangka", t: "sel", o: SYS, v: "SRPMK" },
        { g: "Kolom yang ditinjau" },
        { k: "position", l: "Posisi kolom", t: "sel", v: "INTERIOR", w: 2, o: [["INTERIOR", "Kolom dalam"], ["EDGE_X", "Kolom tepi (ujung portal arah x)"], ["EDGE_Y", "Kolom tepi (ujung portal arah y)"], ["CORNER", "Kolom sudut"]] },
        { g: "Balok yang ditinjau (lantai 2)" },
        { k: "beamDir", l: "Arah balok", t: "sel", v: "X", o: [["X", "Arah x (bentang sx)"], ["Y", "Arah y (bentang sy)"]] },
        { k: "beamLine", l: "Letak", t: "sel", v: "IN", o: [["IN", "Balok dalam"], ["EDGE", "Balok tepi"]] },
        { k: "beamSpan", l: "Bentang", t: "sel", v: "END", w: 2, o: [["END", "Bentang ujung"], ["INT", "Bentang dalam"]] },
      ]),
    },
    balok: {
      name: "Balok", fn: "hitungBalok",
      desc: "Balok persegi SRPMB / SRPMM / SRPMK: lentur, syarat tulangan, geser desain kapasitas, torsi.",
      fields: project.concat([
        { g: "Sistem & bahan" },
        { k: "system", l: "Sistem struktur", t: "sel", o: SYS, v: "SRPMK" },
        { k: "fc", l: "fc'", u: "MPa", v: "25" }, { k: "fy", l: "fy", u: "MPa", v: "420" }, { k: "fyt", l: "fyt", u: "MPa", v: "280" },
        { g: "Penampang" },
        { k: "b", l: "Lebar b", u: "mm", v: "300" }, { k: "h", l: "Tinggi h", u: "mm", v: "500" },
        { k: "cover", l: "Selimut", u: "mm", v: "40" }, { k: "ds", l: "Ø sengkang", u: "mm", v: "10" },
        { k: "db", l: "D tulangan", u: "mm", v: "16" }, { k: "legs", l: "Kaki sengkang", u: "", v: "2" },
        { k: "ln", l: "Bentang bersih ln", u: "m", v: "5" },
        { k: "support", l: "Kondisi tumpuan", t: "sel", v: "BOTH_ENDS", o: [["SIMPLE", "Tertumpu sederhana"], ["ONE_END", "Satu ujung menerus"], ["BOTH_ENDS", "Kedua ujung menerus"], ["CANTILEVER", "Kantilever"]] },
        { g: "Gaya dalam terfaktor" },
        { k: "muNegS", l: "Mu⁻ tumpuan", u: "kNm", v: "120" }, { k: "muPosS", l: "Mu⁺ tumpuan", u: "kNm", v: "60" },
        { k: "muPosF", l: "Mu⁺ lapangan", u: "kNm", v: "80" }, { k: "muNegF", l: "Mu⁻ lapangan", u: "kNm", v: "0" },
        { k: "vuS", l: "Vu tumpuan", u: "kN", v: "120" }, { k: "vuF", l: "Vu lapangan", u: "kN", v: "70" },
        { k: "wu", l: "wu (1.2D + 1.0L)", u: "kN/m", v: "20" }, { k: "tu", l: "Torsi Tu", u: "kNm", v: "0" },
        { g: "Tulangan (kosongkan = otomatis)" },
        { k: "nTopS", l: "Atas tumpuan", u: "btg", v: "" }, { k: "nBotS", l: "Bawah tumpuan", u: "btg", v: "" },
        { k: "nTopF", l: "Atas lapangan", u: "btg", v: "" }, { k: "nBotF", l: "Bawah lapangan", u: "btg", v: "" },
        { k: "sS", l: "s sengkang tumpuan", u: "mm", v: "" }, { k: "sF", l: "s sengkang lapangan", u: "mm", v: "" },
      ]),
    },
    kolom: {
      name: "Kolom", fn: "hitungKolom",
      table: { key: "loads", legend: "Kombinasi beban terfaktor", add: "+ Tambah kombinasi",
        cols: [["name", "Nama", ""], ["pu", "Pu", "kN"], ["mux", "Mux", "kNm"], ["muy", "Muy", "kNm"], ["vux", "Vux", "kN"], ["vuy", "Vuy", "kN"]],
        rows: () => DEFAULT_LOADS, blank: (n) => ({ name: "Komb. " + n, pu: "", mux: "0", muy: "0", vux: "0", vuy: "0" }) },
      desc: "Kolom persegi & lingkaran: diagram interaksi P–M, lentur dua arah, kelangsingan, geser, pengekangan.",
      fields: project.concat([
        { g: "Sistem & bahan" },
        { k: "system", l: "Sistem struktur", t: "sel", o: SYS, v: "SRPMK" },
        { k: "fc", l: "fc'", u: "MPa", v: "30" }, { k: "fy", l: "fy", u: "MPa", v: "420" }, { k: "fyt", l: "fyt", u: "MPa", v: "420" },
        { g: "Penampang" },
        { k: "shape", l: "Bentuk", t: "sel", v: "RECT", o: [["RECT", "Persegi / persegi panjang"], ["TIED", "Lingkaran (sengkang)"], ["SPIRAL", "Lingkaran (spiral)"]] },
        { k: "b", l: "Lebar b (x) / diameter D", u: "mm", v: "500" }, { k: "h", l: "Tinggi h (y)", u: "mm", v: "500", rect: true },
        { k: "nb", l: "Batang sisi b", u: "btg", v: "4", rect: true }, { k: "nh", l: "Batang sisi h", u: "btg", v: "4", rect: true },
        { k: "nc", l: "Jumlah tulangan", u: "btg", v: "8", circ: true },
        { k: "legsX", l: "Kaki sengkang x", u: "", v: "4", rect: true }, { k: "legsY", l: "Kaki sengkang y", u: "", v: "4", rect: true },
        { k: "cover", l: "Selimut", u: "mm", v: "40" }, { k: "dt", l: "Ø sengkang", u: "mm", v: "10" }, { k: "db", l: "D tulangan", u: "mm", v: "19" },
        { k: "lu", l: "Tinggi bersih lu", u: "m", v: "3.5" }, { k: "k", l: "Faktor panjang efektif k", u: "", v: "1.0" },
        { k: "sumMnb", l: "ΣMnb balok (kolom kuat–balok lemah)", u: "kNm", v: "" }, { k: "s", l: "s sengkang lo (kosong = otomatis)", u: "mm", v: "" },
      ]),
    },
    pelat: {
      name: "Pelat", fn: "hitungPelat",
      desc: "Pelat satu & dua arah: tebal minimum, pembebanan, momen, tulangan lentur & susut, geser.",
      fields: project.concat([
        { g: "Bahan & geometri" },
        { k: "fc", l: "fc'", u: "MPa", v: "25" }, { k: "fy", l: "fy", u: "MPa", v: "420" },
        { k: "lx", l: "lx (bentang pendek)", u: "m", v: "3" }, { k: "ly", l: "ly (bentang panjang)", u: "m", v: "4" },
        { k: "h", l: "Tebal h", u: "mm", v: "120" }, { k: "cover", l: "Selimut", u: "mm", v: "20" }, { k: "db", l: "D tulangan", u: "mm", v: "10" },
        { k: "endsX", l: "Tumpuan jalur x", t: "sel", v: "FIX_FIX", o: [["PIN_PIN", "Sendi – sendi"], ["FIX_PIN", "Jepit – sendi"], ["FIX_FIX", "Jepit – jepit"]] },
        { k: "endsY", l: "Tumpuan jalur y", t: "sel", v: "FIX_FIX", o: [["PIN_PIN", "Sendi – sendi"], ["FIX_PIN", "Jepit – sendi"], ["FIX_FIX", "Jepit – jepit"]] },
        { g: "Beban" },
        { k: "sdl", l: "Beban mati tambahan", u: "kN/m²", v: "1.5" }, { k: "ll", l: "Beban hidup", u: "kN/m²", v: "2.5" },
        { g: "Momen manual (opsional, kosong = metode jalur)" },
        { k: "mlx", l: "Mlx", u: "kNm/m", v: "" }, { k: "mly", l: "Mly", u: "kNm/m", v: "" },
        { k: "mtx", l: "Mtx", u: "kNm/m", v: "" }, { k: "mty", l: "Mty", u: "kNm/m", v: "" },
        { k: "sx", l: "s arah x", u: "mm", v: "" }, { k: "sy", l: "s arah y", u: "mm", v: "" },
      ]),
    },
    telapak: {
      name: "Pondasi Telapak", fn: "hitungTelapak",
      desc: "Pondasi telapak (footplate): daya dukung tanah dari N-SPT, tegangan tanah, geser satu arah, geser pons (opsional dengan sengkang), tulangan lentur.",
      table: { key: "layers", legend: "Data tanah SPT", add: "+ Tambah lapisan", when: (s) => s.bearing === "SPT",
        cols: [["z1", "z1", "m"], ["z2", "z2", "m"], ["desc", "Jenis tanah", ""], ["cu", "cu", "kN/m²"], ["n", "N-SPT", ""]],
        rows: () => DEFAULT_LAYERS,
        blank: (n, rows) => { const last = rows[rows.length - 1] || {}; const top = last.z2 || "0"; const t = parseFloat(String(top).replace(",", ".")); return { z1: top, z2: isNaN(t) ? "" : String(t + 2), desc: last.desc || "Lempung", cu: "0", n: "" }; } },
      fields: project.concat([
        { g: "Beban terfaktor" },
        { k: "pu", l: "Gaya aksial Pu", u: "kN", v: "1000", w: 2 },
        { k: "mux", l: "Mux", u: "kNm", v: "50" }, { k: "muy", l: "Muy", u: "kNm", v: "0" },
        { g: "Dimensi" },
        { k: "bx", l: "Kolom bx", u: "m", v: "0.4" }, { k: "by", l: "Kolom by", u: "m", v: "0.4" },
        { k: "lx", l: "Pondasi Lx", u: "m", v: "2.4" }, { k: "ly", l: "Pondasi Ly", u: "m", v: "2.4" },
        { k: "h", l: "Tebal h", u: "m", v: "0.5" }, { k: "df", l: "Kedalaman Df", u: "m", v: "1.5" },
        { k: "ws", l: "γ tanah", u: "kN/m³", v: "17" },
        { k: "alphaS", l: "Posisi kolom αs", t: "sel", v: "40", o: [["40", "Dalam (40)"], ["30", "Tepi (30)"], ["20", "Sudut (20)"]] },
        { k: "auto", l: "Cari ukuran minimum otomatis (Lx = Ly, h)", t: "chk", v: false, w: 2 },
        { g: "Daya dukung tanah" },
        { k: "bearing", l: "Sumber", t: "sel", v: "SPT", o: [["SPT", "Dari data SPT (Meyerhof)"], ["MANUAL", "qa manual"]], w: 2 },
        { k: "nOverride", l: "N rata-rata (kosong = otomatis)", u: "", v: "", spt: true, w: 2 },
        { k: "qa", l: "Daya dukung izin qa", u: "kN/m²", v: "200", man: true, w: 2 },
        { g: "Bahan & tulangan" },
        { k: "fc", l: "fc'", u: "MPa", v: "25" }, { k: "fy", l: "fy", u: "MPa", v: "420" },
        { k: "wc", l: "wc", u: "kN/m³", v: "24" }, { k: "dPrime", l: "d'", u: "m", v: "0.075" },
        { k: "barDia", l: "Diameter tulangan", u: "mm", v: "16" }, { k: "sMax", l: "smax", u: "mm", v: "200" },
        { k: "phiFlex", l: "φ lentur", u: "", v: "0.9" }, { k: "beta1", l: "β1", u: "", v: "0.85" },
        { k: "rhoMin", l: "ρmin", u: "", v: "0.0018" },
        { g: "Tulangan geser (opsional)" },
        { k: "shear", l: "Pasang sengkang bila beton saja tidak cukup (pondasi bisa lebih tipis)", t: "chk", v: false, w: 2 },
        { k: "shearDia", l: "Ø sengkang", u: "mm", v: "10" }, { k: "shearFyt", l: "fyt", u: "MPa", v: "420" },
        { k: "shearS", l: "Jarak sengkang (kosong = otomatis)", u: "mm", v: "", w: 2 },
      ]),
    },
    penyaluran: {
      name: "Penyaluran", fn: "hitungPenyaluran",
      desc: "Panjang penyaluran tarik, kait standar, tekan, dan sambungan lewatan.",
      fields: project.concat([
        { g: "Bahan & tulangan" },
        { k: "fc", l: "fc'", u: "MPa", v: "25" }, { k: "fy", l: "fy", u: "MPa", v: "420" },
        { k: "db", l: "Diameter db", u: "mm", v: "16" }, { k: "cover", l: "Selimut bersih", u: "mm", v: "40" },
        { k: "spacing", l: "Spasi pusat ke pusat", u: "mm", v: "100" }, { k: "ktr", l: "Ktr", u: "mm", v: "0" },
        { k: "coating", l: "Pelapis", t: "sel", v: "NONE", o: [["NONE", "Tanpa pelapis"], ["EPOXY_SMALL_COVER", "Epoksi, selimut < 3db / spasi < 6db"], ["EPOXY", "Epoksi lainnya"]] },
        { k: "top", l: "Tulangan atas (beton segar > 300 mm di bawahnya)", t: "chk", v: false, w: 2 },
        { k: "sideCover", l: "Kait: selimut samping ≥ 65 mm, ekor ≥ 50 mm", t: "chk", v: false, w: 2 },
        { k: "confined", l: "Kait dikekang sengkang", t: "chk", v: false, w: 2 },
        { g: "Sambungan lewatan" },
        { k: "asRatio", l: "As pasang / As perlu", u: "", v: "1.0" }, { k: "frac", l: "Fraksi tulangan disambung", u: "", v: "1.0" },
      ]),
    },
  };

  const DEFAULT_LOADS = [
    { name: "Komb. 1", pu: "1800", mux: "120", muy: "60", vux: "80", vuy: "60" },
    { name: "Komb. 2", pu: "900", mux: "180", muy: "40", vux: "110", vuy: "50" },
  ];

  const DEFAULT_LAYERS = [
    { z1: "0", z2: "2", desc: "Lempung", cu: "30", n: "8" },
    { z1: "2", z2: "4", desc: "Lempung", cu: "50", n: "12" },
    { z1: "4", z2: "6", desc: "Pasir", cu: "0", n: "20" },
  ];

  const $ = (s, el) => (el || document).querySelector(s);
  const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
  const store = {
    get(k) { try { return JSON.parse(localStorage.getItem("hb:" + k)); } catch (e) { return null; } },
    set(k, v) { try { localStorage.setItem("hb:" + k, JSON.stringify(v)); } catch (e) { /* abaikan */ } },
  };

  let current = "beban";
  let last = null;
  const state = {};
  for (const id in MODULES) {
    const saved = store.get("form:" + id) || {};
    const s = {};
    MODULES[id].fields.forEach((f) => { if (f.k) s[f.k] = saved[f.k] !== undefined ? saved[f.k] : f.v; });
    const tb = MODULES[id].table;
    if (tb) s[tb.key] = saved[tb.key] || tb.rows().map((x) => Object.assign({}, x));
    state[id] = s;
  }
  // identitas proyek dipakai bersama
  function shareProject(from) { ["project", "engineer"].forEach((k) => { for (const id in state) state[id][k] = state[from][k]; }); }

  function renderTabs() {
    const nav = $("#tabs");
    nav.innerHTML = Object.keys(MODULES).map((id) =>
      `<button type="button" role="tab" id="tab-${id}" aria-selected="${id === current}" data-id="${id}">${MODULES[id].name}</button>`).join("");
    nav.querySelectorAll("button").forEach((b) => b.addEventListener("click", () => { current = b.dataset.id; try { location.hash = current; } catch (e) {} renderAll(); }));
  }

  function fieldHtml(id, f) {
    const s = state[id];
    const fid = `f-${id}-${f.k}`;
    const shape = s.shape || "RECT";
    if ((f.rect && shape !== "RECT") || (f.circ && shape === "RECT")) return "";
    if ((f.spt && s.bearing !== "SPT") || (f.man && s.bearing === "SPT")) return "";
    const wide = f.w === 2 ? " wide" : "";
    if (f.t === "sel") {
      return `<label class="fld${wide}" for="${fid}"><span>${f.l}</span><select id="${fid}" data-k="${f.k}">${f.o.map(([v, t]) => `<option value="${v}"${s[f.k] === v ? " selected" : ""}>${t}</option>`).join("")}</select></label>`;
    }
    if (f.t === "chk") {
      return `<label class="chk${wide}" for="${fid}"><input type="checkbox" id="${fid}" data-k="${f.k}"${s[f.k] ? " checked" : ""}><span>${f.l}</span></label>`;
    }
    const mode = f.t === "text" ? "text" : "decimal";
    return `<label class="fld${wide}" for="${fid}"><span>${f.l}${f.u ? ` <em>${f.u}</em>` : ""}</span><input id="${fid}" data-k="${f.k}" inputmode="${mode}" autocomplete="off" value="${esc(s[f.k] ?? "")}"></label>`;
  }

  function renderForm() {
    const m = MODULES[current];
    let html = `<p class="lead">${m.desc}</p>`;
    let open = false;
    m.fields.forEach((f) => {
      if (f.g) { if (open) html += "</div></fieldset>"; html += `<fieldset><legend>${f.g}</legend><div class="grid">`; open = true; }
      else html += fieldHtml(current, f);
    });
    if (open) html += "</div></fieldset>";
    const tb = m.table;
    if (tb && (!tb.when || tb.when(state[current]))) {
      html += `<fieldset><legend>${tb.legend}</legend><div class="loads"><table><thead><tr>${tb.cols.map(([, l, u]) => `<th>${l}${u ? ` <em>${u}</em>` : ""}</th>`).join("")}<th></th></tr></thead><tbody>`;
      state[current][tb.key].forEach((l, i) => {
        html += `<tr>${tb.cols.map(([k]) =>
          `<td><input id="ld-${i}-${k}" data-l="${i}" data-lk="${k}" inputmode="${k === "name" || k === "desc" ? "text" : "decimal"}" value="${esc(l[k] ?? "")}" aria-label="${k} ${i + 1}"></td>`).join("")}<td><button type="button" class="x" data-del="${i}" aria-label="Hapus baris ${i + 1}">×</button></td></tr>`;
      });
      html += `</tbody></table></div><button type="button" class="ghost" id="add-load">${tb.add}</button></fieldset>`;
    }
    const form = $("#form");
    form.innerHTML = html;
    form.querySelectorAll("[data-k]").forEach((el) => {
      const ev = el.tagName === "SELECT" || el.type === "checkbox" ? "change" : "input";
      el.addEventListener(ev, () => {
        state[current][el.dataset.k] = el.type === "checkbox" ? el.checked : el.value;
        if (el.dataset.k === "project" || el.dataset.k === "engineer") shareProject(current);
        save();
        if (el.dataset.k === "shape" || el.dataset.k === "bearing") renderForm();
      });
    });
    form.querySelectorAll("[data-l]").forEach((el) => el.addEventListener("input", () => {
      state[current][tb.key][+el.dataset.l][el.dataset.lk] = el.value; save();
    }));
    form.querySelectorAll("[data-del]").forEach((el) => el.addEventListener("click", () => {
      state[current][tb.key].splice(+el.dataset.del, 1); save(); renderForm();
    }));
    const add = $("#add-load");
    if (add) add.addEventListener("click", () => {
      const rows = state[current][tb.key];
      rows.push(tb.blank(rows.length + 1, rows)); save(); renderForm();
    });
  }

  function save() { for (const id in state) store.set("form:" + id, state[id]); }

  // ---------- Laporan ----------
  function chartSvg(g) {
    const W = 640, H = 460, L = 64, R = 16, T = 34, B = 44;
    const xs = [0], ys = [0];
    g.series.forEach((s) => s.xy.forEach(([x, y]) => { xs.push(x); ys.push(y); }));
    g.points.forEach((p) => { xs.push(p.x); ys.push(p.y); });
    const nice = (r) => { const raw = r / 5, mag = Math.pow(10, Math.floor(Math.log10(raw))), n = raw / mag; return mag * (n < 1.5 ? 1 : n < 3.5 ? 2 : n < 7.5 ? 5 : 10); };
    const xst = nice(Math.max(1e-6, Math.max(...xs) - Math.min(0, ...xs))), yst = nice(Math.max(1e-6, Math.max(...ys) - Math.min(...ys)));
    const x0 = Math.floor(Math.min(0, ...xs) / xst) * xst, x1 = Math.ceil(Math.max(...xs) * 1.05 / xst) * xst;
    const y0 = Math.floor(Math.min(...ys) / yst) * yst, y1 = Math.ceil(Math.max(...ys) * 1.05 / yst) * yst;
    const px = (x) => L + (x - x0) / (x1 - x0) * (W - L - R), py = (y) => H - B - (y - y0) / (y1 - y0) * (H - T - B);
    let s = `<svg viewBox="0 0 ${W} ${H}" class="chart" role="img" aria-label="${esc(g.title)}">`;
    s += `<text x="${L}" y="18" class="ct">${esc(g.title)}</text>`;
    for (let v = x0; v <= x1 + 1e-9; v += xst) s += `<line x1="${px(v)}" x2="${px(v)}" y1="${T}" y2="${H - B}" class="gr"/><text x="${px(v)}" y="${H - B + 16}" class="tk" text-anchor="middle">${Math.round(v)}</text>`;
    for (let v = y0; v <= y1 + 1e-9; v += yst) s += `<line x1="${L}" x2="${W - R}" y1="${py(v)}" y2="${py(v)}" class="gr"/><text x="${L - 6}" y="${py(v) + 4}" class="tk" text-anchor="end">${Math.round(v)}</text>`;
    s += `<rect x="${L}" y="${T}" width="${W - L - R}" height="${H - T - B}" class="fr"/>`;
    s += `<line x1="${L}" x2="${W - R}" y1="${py(0)}" y2="${py(0)}" class="ax"/>`;
    s += `<text x="${(L + W - R) / 2}" y="${H - 8}" class="tk" text-anchor="middle">${esc(g.xLabel)}</text>`;
    s += `<text x="14" y="${(T + H - B) / 2}" class="tk" text-anchor="middle" transform="rotate(-90 14 ${(T + H - B) / 2})">${esc(g.yLabel)}</text>`;
    g.series.forEach((se, k) => {
      s += `<polyline class="${se.dashed ? "s-nom" : "s-des"}" points="${se.xy.map(([x, y]) => px(x).toFixed(1) + "," + py(y).toFixed(1)).join(" ")}"/>`;
      const ly = T + 16 + k * 16;
      s += `<line x1="${W - R - 170}" x2="${W - R - 146}" y1="${ly - 4}" y2="${ly - 4}" class="${se.dashed ? "s-nom" : "s-des"}"/><text x="${W - R - 140}" y="${ly}" class="tk">${esc(se.name)}</text>`;
    });
    g.points.forEach((p) => {
      s += `<circle cx="${px(p.x)}" cy="${py(p.y)}" r="4.5" class="${p.ok ? "p-ok" : "p-ng"}"/><text x="${px(p.x) + 7}" y="${py(p.y) - 6}" class="pl ${p.ok ? "t-ok" : "t-ng"}">${esc(p.name)}</text>`;
    });
    return s + "</svg>";
  }

  function drawSvg(d) {
    const u = d.w / 640, f = (v) => +v.toFixed(1);
    const px = (n) => `stroke-width="${f(n * u)}"`;
    const sw = (tk, def) => tk > 0 ? `stroke-width="${f(tk)}"` : px(def);
    let s = `<svg viewBox="0 0 ${f(d.w)} ${f(d.h)}" class="drw" style="max-width:${Math.round(Math.min(680, 460 * d.w / d.h))}px" role="img" aria-label="${esc(d.title)}">`;
    for (const it of d.items) {
      const k = it[0];
      if (k === "t") {
        const [, anchor, x, y, size, bold, text] = it;
        s += `<text x="${f(x)}" y="${f(y)}" font-size="${f(size)}" text-anchor="${anchor}" class="dt${bold ? " b" : ""}">${esc(text)}</text>`;
        continue;
      }
      const pen = it[1];
      if (k === "r") {
        const [, , x, y, w, h, tk, r] = it;
        const st = pen === "CONCRETE" ? `class="d-conc" ${px(1.4)}` : pen === "DARK" ? `class="d-dark" ${px(1.4)}` : pen === "STIRRUP" ? `class="d-stir" ${sw(tk, 2)}` : `class="d-thin" ${px(1)}`;
        s += `<rect x="${f(x)}" y="${f(y)}" width="${f(w)}" height="${f(h)}" rx="${f(r)}" ${st}/>`;
      } else if (k === "c") {
        const [, , cx, cy, r, tk] = it;
        const st = pen === "BAR" ? `class="d-bar"` : pen === "CONCRETE" ? `class="d-conc" ${px(1.4)}` : pen === "STIRRUP" ? `class="d-stir" ${sw(tk, 2)}` : `class="d-thin" ${px(1)}`;
        s += `<circle cx="${f(cx)}" cy="${f(cy)}" r="${f(r)}" ${st}/>`;
      } else if (k === "l") {
        const [, , x1, y1, x2, y2, tk] = it;
        const cls = { STIRRUP: "d-stir", BAR: "d-ink", DARK: "d-ink", SOIL: "d-ink", HIDDEN: "d-ink", THIN: "d-thin" }[pen] || "d-thin";
        let st = `class="${cls}" ${sw(tk, pen === "THIN" ? 0.8 : 1.2)}`;
        if (pen === "HIDDEN") st += ` stroke-dasharray="${f(7 * u)} ${f(4 * u)}"`;
        if (pen === "SOIL") st += ` stroke-dasharray="${f(14 * u)} ${f(3 * u)}"`;
        s += `<line x1="${f(x1)}" y1="${f(y1)}" x2="${f(x2)}" y2="${f(y2)}" ${st} stroke-linecap="round"/>`;
      }
    }
    return s + "</svg>";
  }

  // Gambar SVG diubah ke PNG agar ikut tertempel di Word / Google Docs.
  const SVG_CSS = ".dt{fill:#000;font-family:Arial,sans-serif}.dt.b{font-weight:700}.d-conc{fill:#ececec;stroke:#000}.d-dark{fill:#bbb;stroke:#000}" +
    ".d-stir{fill:none;stroke:#1f4e5f}.d-bar{fill:#000}.d-ink{stroke:#000;fill:none}.d-thin{stroke:#555;fill:none}" +
    ".ct{font:600 14px Arial;fill:#000}.tk{font:11px Arial;fill:#444}.gr{stroke:#e6e6e6}.fr{fill:none;stroke:#bbb}.ax{stroke:#444}" +
    ".s-nom{fill:none;stroke:#666;stroke-width:1.5;stroke-dasharray:5 4}.s-des{fill:none;stroke:#1f4e5f;stroke-width:2.2}.p-ok{fill:#2e7d32}.p-ng{fill:#c62828}.pl{font:500 11px Arial}.t-ok{fill:#2e7d32}.t-ng{fill:#c62828}";
  function svgToPng(svg) {
    return new Promise((resolve) => {
      const vb = svg.viewBox.baseVal, w = 640, h = Math.round(640 * vb.height / vb.width);
      const c = svg.cloneNode(true);
      c.setAttribute("xmlns", "http://www.w3.org/2000/svg"); c.setAttribute("width", w); c.setAttribute("height", h);
      const st = document.createElementNS("http://www.w3.org/2000/svg", "style"); st.textContent = SVG_CSS; c.insertBefore(st, c.firstChild);
      const img = new Image();
      img.onload = () => {
        try {
          const cv = document.createElement("canvas"); cv.width = w * 2; cv.height = h * 2;
          const g = cv.getContext("2d"); g.fillStyle = "#fff"; g.fillRect(0, 0, cv.width, cv.height); g.drawImage(img, 0, 0, cv.width, cv.height);
          resolve(`<img src="${cv.toDataURL("image/png")}" width="${w}" height="${h}" alt="">`);
        } catch (e) { resolve(""); }
      };
      img.onerror = () => resolve("");
      img.src = "data:image/svg+xml;charset=utf-8," + encodeURIComponent(new XMLSerializer().serializeToString(c));
    });
  }
  async function reportHtmlWithImages(el) {
    const clone = el.cloneNode(true);
    const orig = el.querySelectorAll("svg.drw, svg.chart"), copies = clone.querySelectorAll("svg.drw, svg.chart");
    const imgs = await Promise.all([...orig].map(svgToPng));
    copies.forEach((s, k) => { const span = document.createElement("span"); span.innerHTML = imgs[k]; s.replaceWith(span.firstChild || span); });
    return clone.innerHTML;
  }

  function lineHtml(l) {
    switch (l.t) {
      case "v": return `<div class="lv"><span class="lab">${esc(l.label)}</span><span class="fml">${l.formula ? esc(l.formula) + " =" : ""}</span><span class="val">${esc(l.value)}${l.unit ? ` <em>${esc(l.unit)}</em>` : ""}</span></div>`;
      case "n": return `<p class="ln">${esc(l.text)}</p>`;
      case "c": return `<div class="lc ${l.ok ? "ok" : "ng"}"><span class="lab">${esc(l.label)}</span><span class="cmp">${esc(l.demand)} ${esc(l.op)} ${esc(l.capacity)}</span><span class="st">${esc(l.status)}</span></div>`;
      case "t": return `<div class="tw"><table class="rt"><thead><tr>${l.header.map((h) => `<th>${esc(h)}</th>`).join("")}</tr></thead><tbody>${l.rows.map((r) => `<tr>${r.map((c) => `<td>${esc(c)}</td>`).join("")}</tr>`).join("")}</tbody></table></div>`;
      case "g": return `<figure>${chartSvg(l)}</figure>`;
      case "d": return `<figure class="fd"><figcaption>${esc(l.title)}</figcaption>${drawSvg(l)}</figure>`;
    }
    return "";
  }

  function renderReport(r) {
    const out = $("#report");
    if (r.error) { out.innerHTML = `<div class="err" role="alert">Perhitungan gagal: ${esc(r.error)}. Periksa isian lalu tekan Hitung lagi.</div>`; return; }
    const checks = [];
    r.sections.forEach((s) => s.lines.forEach((l) => { if (l.t === "c") checks.push(l); }));
    const ng = checks.filter((c) => !c.ok);
    const date = new Date().toLocaleDateString("id-ID", { day: "numeric", month: "long", year: "numeric" });
    let h = `<header class="rh"><div><p class="eyebrow">Laporan perhitungan</p><h2>${esc(r.title)}</h2>
      <dl class="meta">${r.project ? `<div><dt>Proyek</dt><dd>${esc(r.project)}</dd></div>` : ""}${r.element ? `<div><dt>Elemen</dt><dd>${esc(r.element)}</dd></div>` : ""}${r.engineer ? `<div><dt>Perencana</dt><dd>${esc(r.engineer)}</dd></div>` : ""}<div><dt>Tanggal</dt><dd>${date}</dd></div></dl></div>
      <div class="verdict ${!checks.length ? "info" : r.allOk ? "ok" : "ng"}"><strong>${!checks.length ? "Hasil perhitungan" : r.allOk ? "Semua kontrol aman" : ng.length + " kontrol tidak memenuhi"}</strong><span>${checks.length ? checks.length + " kontrol diperiksa" : "tanpa kontrol kapasitas"}</span></div></header>`;
    if (ng.length) h += `<ul class="nglist">${ng.map((c) => `<li><b>${esc(c.label)}</b>: ${esc(c.demand)} ${esc(c.op)} ${esc(c.capacity)} → ${esc(c.status)}</li>`).join("")}</ul>`;
    r.sections.forEach((s) => { h += `<section class="rs"><h3>${esc(s.title)}</h3>${s.lines.map(lineHtml).join("")}</section>`; });
    h += `<p class="foot">Hasil perhitungan wajib diperiksa oleh perencana yang berwenang. Dibuat dengan Hitung Beton.</p>`;
    out.innerHTML = h;
  }

  function calc() {
    const m = MODULES[current];
    document.body.classList.toggle("is-static", !!m.static);
    if (m.static) { $("#report").innerHTML = TUTORIAL; $("#actions").hidden = true; last = null; return; }
    if (!core) { renderReport({ error: "mesin perhitungan belum termuat" }); return; }
    const res = JSON.parse(core[m.fn](JSON.stringify(state[current])));
    last = res;
    renderReport(res);
    $("#send-col").hidden = $("#send-foot").hidden = $("#send-beam").hidden = !(current === "beban" && !res.error);
    $("#actions").hidden = !!res.error;
    if (window.matchMedia("(max-width: 900px)").matches) $("#report").scrollIntoView({ behavior: "smooth", block: "start" });
  }

  function renderAll() {
    renderTabs(); renderForm(); calc();
  }

  document.addEventListener("DOMContentLoaded", () => {
    const h = (location.hash || "").replace("#", "");
    if (MODULES[h]) current = h;
    $("#calc").addEventListener("click", calc);
    $("#reset").addEventListener("click", () => {
      const s = {};
      MODULES[current].fields.forEach((f) => { if (f.k) s[f.k] = f.v; });
      const tb = MODULES[current].table;
      if (tb) s[tb.key] = tb.rows().map((x) => Object.assign({}, x));
      state[current] = s; save(); renderForm(); calc();
    });
    const inFrame = (() => { try { return window.self !== window.top; } catch (e) { return true; } })();
    const f2 = (x) => (Math.round(x * 100) / 100).toString();
    $("#send-col").addEventListener("click", () => {
      if (!last || !last.combos) return;
      const b = state.beban, k = state.kolom;
      k.loads = last.combos.filter((c) => c.mux > 0 || c.muy > 0 || c.vux > 0 || c.vuy > 0 || /1\.4D|1\.6L/.test(c.name))
        .map((c) => ({ name: c.name, pu: f2(c.pu), mux: f2(c.mux), muy: f2(c.muy), vux: f2(c.vux), vuy: f2(c.vuy) }));
      k.b = b.colB; k.h = b.colH; k.system = b.system; k.shape = "RECT";
      k.lu = f2(parseFloat(b.h1) - parseFloat(b.beamH) / 1000);
      ["project", "engineer"].forEach((x) => (k[x] = b[x]));
      save(); current = "kolom"; try { location.hash = "kolom"; } catch (e) {} renderAll();
    });
    $("#send-beam").addEventListener("click", () => {
      if (!last || !last.beam) return;
      const b = state.beban, t = state.balok, m = last.beam;
      t.muNegS = f2(m.muNegS); t.muPosS = f2(m.muPosS); t.muPosF = f2(m.muPosF); t.muNegF = f2(m.muNegF);
      t.vuS = f2(m.vuS); t.vuF = f2(m.vuF); t.wu = f2(m.wu); t.ln = f2(m.ln); t.tu = "0";
      t.b = b.beamB; t.h = b.beamH; t.system = b.system; t.support = "BOTH_ENDS";
      ["project", "engineer"].forEach((x) => (t[x] = b[x]));
      save(); current = "balok"; try { location.hash = "balok"; } catch (e) {} renderAll();
    });
    $("#send-foot").addEventListener("click", () => {
      if (!last || !last.footing) return;
      const b = state.beban, t = state.telapak, c = last.footing;
      t.pu = f2(c.pu); t.mux = f2(c.mux); t.muy = f2(c.muy);
      t.bx = f2(parseFloat(b.colB) / 1000); t.by = f2(parseFloat(b.colH) / 1000);
      t.alphaS = b.position === "INTERIOR" ? "40" : b.position === "CORNER" ? "20" : "30";
      save(); current = "telapak"; try { location.hash = "telapak"; } catch (e) {} renderAll();
    });
    $("#copy").addEventListener("click", async () => {
      const el = $("#report"), btn = $("#copy");
      const css = "body{font-family:Arial,sans-serif;font-size:10pt}table{border-collapse:collapse}td,th{border:1px solid #999;padding:2px 6px}h3{background:#dbe7ea;color:#1f4e5f;padding:2px 6px}.ok{background:#e4f2ea}.ng{background:#f8e3e1}";
      const htmlP = reportHtmlWithImages(el).then((body) => new Blob([`<html><head><meta charset="utf-8"><style>${css}</style></head><body>${body}</body></html>`], { type: "text/html" }));
      try {
        if (window.ClipboardItem && navigator.clipboard.write) {
          await navigator.clipboard.write([new ClipboardItem({ "text/html": htmlP, "text/plain": new Blob([el.innerText], { type: "text/plain" }) })]);
        } else await navigator.clipboard.writeText(el.innerText);
        btn.textContent = "Tersalin ✓ tempel ke Word / Google Docs";
      } catch (e) {
        const r = document.createRange(); r.selectNodeContents(el); const sel = getSelection(); sel.removeAllRanges(); sel.addRange(r);
        btn.textContent = "Teks laporan dipilih, tekan Ctrl+C";
      }
      setTimeout(() => (btn.textContent = "Salin laporan"), 4000);
    });
    const pr = $("#print");
    if (inFrame) pr.hidden = true; else pr.addEventListener("click", () => window.print());
    window.addEventListener("hashchange", () => { const k = location.hash.replace("#", ""); if (MODULES[k] && k !== current) { current = k; renderAll(); } });
    renderAll();
    if ("serviceWorker" in navigator && !inFrame && (location.protocol === "https:" || location.hostname === "localhost")) {
      navigator.serviceWorker.register("sw.js").then(() => { $("#offline").hidden = false; }).catch(() => {});
    }
  });
})();
