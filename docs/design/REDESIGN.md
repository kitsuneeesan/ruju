# Brief: Redesign Ruju · "Kosmik yang tenang"

> Untuk agent yang mengerjakan kode Ruju (Kotlin + Jetpack Compose).
> Disusun berdasarkan Ruju 0.8.0 (commit `7a3d43c`).
> Mockup sumber ada di `docs/design/screens/*.dc.html`: file HTML berisi semua warna, ukuran, teks, dan animasi yang persis. Buka di browser sebagai referensi, tapi **jangan** salin HTML/JS-nya ke app.

---

## 1. Tujuan

Mengubah tampilan Ruju dari gaya "stock Material" menjadi **modern, minimalis, bertema langit malam**. Tema langit dipilih karena terkait dengan tadabbur ciptaan Allah, sekaligus dengan fungsi app: waktu sholat, kalender Hijriah, dan kiblat semuanya ditentukan oleh benda langit.

Prinsip:

- **Tenang, bukan sci-fi.** Tanpa roket, planet kartun, atau font futuristik.
- **Minimalis.** Garis tipis, banyak ruang kosong, satu warna aksen.
- **Tidak terlalu "islami" secara ornamen.** Tanpa kubah, kaligrafi dekoratif, atau pola geometris. Teks Arab hanya dipakai untuk konten (ayat, bacaan, nama surat).
- **Teks Arab dan harakat harus selalu nyaman dibaca.** Ini prioritas di atas efek visual.

## 2. Bukan bagian dari pekerjaan ini

- Logika, data, penyimpanan, notifikasi, dan audio **tidak diubah**. Ini murni pekerjaan UI.
- Widget home screen (`PrayerWidget`, `QuranWidget`, dll.) dikerjakan terpisah nanti.
- Tidak ada fitur baru, kecuali yang memang hanya visual (lintasan matahari, rasi bintang, dan sejenisnya, lihat bagian 6).

## 3. Design tokens

Buat file baru `Theme.kt` berisi palet, tipografi, dan bentuk berikut. Ganti `AppTheme` di `AppActivity.kt` agar memakainya.

### Warna (mode gelap, default)

| Token | Nilai | Dipakai untuk |
|---|---|---|
| `bg` | `#05070F` | latar semua layar |
| `surface` | putih 3% (`#FFFFFF08`) | kartu |
| `surfaceBorder` | putih 6–8% | garis tepi kartu (1 dp) |
| `onBg` | `#E9ECF5` | teks utama |
| `onBgMuted` | `#AEB6CC` | teks sekunder |
| `onBgFaint` | `#8C95AD` | label kecil, caption |
| `arabic` | `#F4F1EA` | teks Arab (sedikit hangat) |
| `accent` | `#A9C3F0` (biru pucat) | aksen utama, tombol primer, progres |
| `accentAlt` | `#F2D9A6` (emas pucat) | opsi aksen kedua (pengaturan) |
| `success` | `#B8E3D0` | jawaban benar |
| `error` | `#F2A7A7` | jawaban salah, sedang merekam |
| `inactive` | `#3A4258` / `#5D6680` | bintang/titik yang belum aktif |

- Teks di atas tombol aksen memakai `bg` (`#05070F`).
- Petakan ke `darkColorScheme(...)` supaya komponen Material yang masih dipakai ikut menyesuaikan: `primary = accent`, `background/surface = bg`, `onSurface = onBg`, `onSurfaceVariant = onBgMuted`, `outline = surfaceBorder`.
- **Material You (dynamic color) dimatikan** untuk tema ini, karena identitas visualnya bergantung pada palet tetap. Kalau ingin tetap disediakan, jadikan pilihan di Pengaturan, bukan default.
- Simpan pilihan aksen (biru/emas/mint) di SharedPreferences dan tampilkan pilihannya di Pengaturan.

### Mode terang

Fase 3 (lihat bagian 8). Untuk sementara app memakai mode gelap terus, apa pun pengaturan sistem.

### Tipografi

- **Latin:** Plus Jakarta Sans (300, 400, 500, 600)
- **Arab:** Amiri (400)
- Pakai Google Fonts provider (`androidx.compose.ui:ui-text-google-fonts`) dengan fallback ke font sistem, atau bundel di `res/font/`. Pilih yang lebih sederhana dan catat alasannya di PR.

| Gaya | Ukuran / berat | Contoh |
|---|---|---|
| Display | 44–56 sp / 300 | "Ashar", "295°" |
| Judul layar | 28 sp / 500 | "Belajar" |
| Judul kartu | 15–16 sp / 500 | "Paket 1 · Sangat pendek" |
| Body | 13–14 sp / 400 | |
| Caption | 11–12 sp / 400 | |
| Overline | 11–12 sp / 400, huruf kapital, letter-spacing 0.14–0.18em, warna `onBgFaint` | "BERIKUTNYA", "BACAAN" |
| Arab (ayat di kartu) | 19–21 sp, line-height 1.8 | |
| Arab (fokus: soal kuis, bacaan sholat) | 26–34 sp, line-height 1.6–1.7 | |

### Bentuk dan jarak

- Padding horizontal layar: 24 dp
- Radius sudut: chip/tombol kecil 16 dp, kartu 18–22 dp, tombol pill 26 dp (tinggi 52 dp)
- Kartu: latar `surface` dan garis tepi 1 dp `surfaceBorder`, **tanpa elevation atau shadow**
- Jarak antar blok: 12–18 dp

### Ikon

- Gaya outline, stroke 1.5, ujung membulat, satu warna
- Ukuran 20 dp (navigasi, mini player) dan 22–24 dp (header, kontrol pemutar)
- Area sentuh tetap minimal 44–48 dp
- Ikon yang belum ada dibuat sebagai vector drawable baru, misalnya kompas, bulan, kalender, bintang, rasi (tab Belajar), mic, equalizer, dan ikon pose sholat. Bentuknya bisa disalin dari `<svg>` di file mockup.

## 4. Komponen bersama (`Ui.kt` atau `Cosmic.kt` baru)

1. **`StarField`:** latar bintang di belakang setiap layar.
   - `Canvas` dengan sekitar 15–20 titik (radius 0.7–1.2 dp, opacity 0.25–0.7) dari seed tetap, supaya posisinya sama setiap kali dibuka.
   - 3–4 titik berkelip pelan (opacity 0.35–1, 4 detik).
   - Digambar sekali per layar, bukan per item list.
2. **`CosmicCard`:** kartu dengan `surface` + border, radius 18–22 dp, padding 14–18 dp.
3. **`PillButton`:** tombol primer (latar `accent`, teks `bg`) dan sekunder (border 1 dp, teks `onBg`), tinggi 52 dp.
4. **`CircleIconButton`:** tombol ikon bulat bergaris tepi, 40–52 dp.
5. **`ProgressRing`:** lingkaran tipis 2 dp dengan busur progres `accent`.
6. **`SegmentBar`:** progres bersegmen (kuis 5 segmen, sholat 10 segmen), tinggi 3 dp.
7. **`Overline`:** teks label kapital kecil.
8. **`ArabicText`:** Amiri, RTL, warna `arabic`, dengan line-height yang cukup supaya harakat tidak terpotong.
9. **`BottomNav`:** 3 tab (Beranda, Qur'an, Belajar) dengan ikon 20 dp dan label 11 sp. Tab aktif berwarna `accent`, tanpa indikator pill Material.

## 5. Pemetaan layar

| Mockup | File Ruju | Catatan |
|---|---|---|
| `Main.dc.html` (Beranda) | `HomeScreen.kt` | Tanggal masehi + Hijriah dengan ikon fase bulan, **lintasan matahari** (bagian 6), baris 5 waktu sholat dengan ceklis `PrayerLog`, 4 tile kecil (Kiblat, Puasa, Hari Islam, hari besar terdekat), kartu ayat hari ini, mini player |
| `Belajar.dc.html` | `LearnScreen.kt` | 3 ring progres (Iqro, Juz Amma, Sholat), kartu murajaah, **rasi bintang paket hafalan** (bagian 6), tautan paket berikutnya |
| `Kuis.dc.html` | `QuizStep` di `LessonScreen.kt` (dipakai Hafalan & Iqro) | Segmen progres, overline jenis soal, tombol level latin, kartu soal dengan tombol dengar, pilihan jawaban sebagai kartu (benar ✓ mint, salah ✗ merah muda), tombol "Lanjut" setelah menjawab |
| `KuisSelesai.dc.html` | `Done` di `LessonScreen.kt` | Bintang baru masuk ke rasi, nama surat (Arab + latin), skor per jenis soal, info murajaah, tombol lanjut/kembali |
| `Iqro.dc.html` | Layar pelajaran Iqro di `LessonScreen.kt` | Kartu aturan, baris suku kata (latin kiri, Arab kanan), baris aktif disorot dengan equalizer, kontrol Dengar / Tirukan / Rekamanku |
| `Sholat.dc.html` | `PrayerGuideScreen.kt` | Segmen 10 langkah, pictogram pose di dalam lingkaran, nama gerakan, kartu bacaan (Arab, latin, arti, jumlah), navigasi ‹ Dengarkan › |
| `Kiblat.dc.html` | `QiblaScreen.kt` | Derajat besar, kota dan jarak, kompas dengan tick tipis dan huruf U/T/S/B, garis kiblat aksen dengan penanda kotak kecil, pil petunjuk "Putar X° ke kanan/kiri", kartu akurasi + Kalibrasi |
| `Murottal.dc.html` | `MurottalScreen.kt` + `MiniPlayer` | Cincin orbit di tengah, nama surat Arab/latin, kartu ayat berjalan, slider per ayat, 5 kontrol (play/pause 64 dp), timer & unduh, kredit audio |
| (tidak ada mockup) | `QuranScreen`, `ImsakiyahScreen`, `IslamicDaysScreen`, `PuasaScreen`, `MainActivity` (Pengaturan) | Terapkan token dan komponen yang sama: `StarField`, `CosmicCard`, overline, dan tipografi. Jangan ubah struktur informasinya |

Semua teks di mockup sudah ada padanannya di `strings.xml`. Kalau ada teks baru (misalnya "Bintang baru di petamu"), tambahkan di `values/strings.xml` (EN) **dan** `values-in/strings.xml` (ID).

## 6. Elemen visual khusus

### Lintasan matahari (Beranda)

- Busur setengah elips dari **Subuh (kiri) sampai Isya (kanan)**, dengan garis horizon tipis.
- Posisi di busur dihitung linear terhadap waktu: `f = (t − subuh) / (isya − subuh)`, `θ = π(1 − f)`, `x = cx + rx·cosθ`, `y = horizon − ry·sinθ`.
- Bagian yang sudah lewat digambar garis `accent` 1.5 dp, sisanya garis putus-putus 22% putih.
- Ada titik kecil untuk setiap waktu sholat, dan waktu berikutnya ditandai lingkaran aksen.
- Matahari berupa titik `accent` 6 dp dengan halo yang berdenyut.
- Data diambil dari `Prayer`/`Shalat` yang sudah ada.

### Fase bulan (Beranda)

- Ikon bulan 22 dp yang bentuknya mengikuti tanggal Hijriah (`Hijri.kt`): hari 1 sabit tipis, 14–15 purnama, lalu menyusut lagi.
- Dihitung sederhana dari hari ke-n, tidak perlu astronomi presisi.

### Rasi bintang (Belajar & Kuis selesai)

- Satu rasi per paket di `Hafalan.PACKS`, dengan satu bintang per surat.
- Posisi bintang dibuat **tetap per paket** (tabel offset dalam kotak 342×340 dp, lihat koordinat di `Belajar.dc.html`), tidak acak.
- Status:
  - sudah dihafal = titik `accent` 4 dp + halo 10 dp;
  - sedang dihafal = cincin 6 dp + cincin berdenyut;
  - belum = titik `inactive` 3 dp.
- Garis menghubungkan bintang berurutan: garis solid untuk surat yang sudah dihafal, putus-putus untuk yang belum.
- Label nama surat 11 sp di samping bintang. Atur posisinya supaya tidak tertimpa garis.

### Pictogram sholat

- Figur sederhana bergaya pictogram, stroke 7 dp dengan ujung bulat dan kepala berupa lingkaran penuh, berwarna `accent`. Path-nya ada di `Sholat.dc.html`.
- Untuk gerakan lain (duduk di antara dua sujud, tasyahud, salam), buat dengan gaya yang sama.

## 7. Animasi

Semua durasi dan easing mengacu ke CSS di file mockup. Terjemahkan ke Compose:

| Mockup | Compose |
|---|---|
| Konten muncul bergantian dari bawah (`rise`, 0.7 s, jeda 0.1 s per blok) | `Animatable` atau `AnimatedVisibility(fadeIn + slideInVertically)` dengan delay per indeks. Hanya diputar sekali saat layar dibuka |
| Garis tergambar (lintasan matahari, rasi) | `PathMeasure.getSegment` dengan progres `Animatable` 0→1 (2 s) |
| Bintang menyala satu per satu | `animateFloatAsState`/`Animatable` scale 0.2→1 dengan spring, delay bertahap 0.3 s |
| Ring progres terisi | `animateFloatAsState` pada sweep angle (1.4 s) |
| Halo berdenyut, bintang berkelip, orbit murottal/sholat | `rememberInfiniteTransition` |
| Jawaban benar (glow) dan salah (getar) | `Animatable` untuk shadow/alpha dan offset X |
| Pose sholat berganti | `AnimatedContent` (fade + scale 0.85→1) |
| Jarum kiblat | Saat layar dibuka, jarum berayun lalu diam (−38° → 6° → 0). Setelah itu jarum mengikuti sensor dengan `animateFloatAsState` (spring) supaya tidak bergetar |
| Equalizer Iqro, cincin rekam | `rememberInfiniteTransition`, tampil hanya saat audio diputar atau sedang merekam |

Aturan animasi:

- **Hormati pengaturan "kurangi animasi".** Kalau `Settings.Global.ANIMATOR_DURATION_SCALE == 0`, atau aksesibilitas meminta animasi dihapus, tampilkan langsung kondisi akhirnya dan jangan jalankan animasi berulang.
- Animasi berulang berhenti saat layar tidak terlihat atau app di latar belakang.
- Tidak ada animasi di dalam item list yang bisa di-scroll panjang (daftar surat, Imsakiyah).
- Semua elemen harus tetap terlihat lengkap tanpa animasi. Animasi tidak boleh menjadi satu-satunya cara konten muncul.

## 8. Fase pengerjaan

Kerjakan satu fase per PR. Setiap fase harus bisa di-build dan dirilis sendiri.

**Fase 1: Fondasi**

- `Theme.kt` (palet, tipografi, bentuk), `AppTheme` baru, dan pilihan aksen
- Komponen bersama di bagian 4
- `BottomNav` baru dan `StarField` di semua layar utama
- Belum ada perubahan tata letak layar

**Fase 2: Layar utama**

- Beranda (lintasan matahari, fase bulan) dan Belajar (ring, rasi bintang)
- Kuis (`QuizStep`) dan selesai (`Done`)
- Iqro, Sholat, Kiblat, dan Murottal + mini player

**Fase 3: Sisanya & mode terang**

- Qur'an, Imsakiyah, Hari Islam, Puasa, dan Pengaturan memakai token yang sama
- Mode terang "langit fajar": latar biru-abu sangat pucat, teks biru tua, dan aksen yang lebih gelap supaya kontras ≥ 4.5:1. Ikuti pengaturan sistem
- Animasi (bagian 7), kalau belum dikerjakan per layar

## 9. Aturan kerja

- Ikuti gaya kode yang ada: Kotlin ringkas, KDoc pendek dalam bahasa Inggris, dan tanpa library baru selain font jika perlu.
- **Jangan ubah logika** di `Hafalan.kt`, `Iqro.kt`, `Puasa.kt`, `Murottal.kt`, `Prayer*.kt`, `Qibla.kt`, `Hijri.kt`, atau `Audio.kt`. Kalau layar butuh data baru (misalnya fraksi waktu untuk lintasan matahari), tambahkan fungsi murni kecil beserta unit test-nya.
- Semua test lama tetap lulus (`./gradlew test`), dan `./gradlew assembleDebug` berhasil.
- **Aksesibilitas:** `contentDescription` di semua tombol ikon, area sentuh ≥ 48 dp, kontras teks ≥ 4.5:1 (termasuk caption `onBgFaint` di atas `bg`), dan elemen dekoratif (`StarField`, orbit) disembunyikan dari TalkBack.
- **RTL:** teks Arab selalu memakai `TextDirection.Rtl`, dan layout tidak boleh pecah saat bahasa sistem RTL.
- **Ukuran layar:** cek di 360×640 dp (HP kecil) dan 412×915 dp. Konten boleh di-scroll, tapi tidak boleh terpotong.
- **Performa:** latar bintang digambar sekali, tanpa recomposition berulang dari animasi infinite di level layar. Pakai `graphicsLayer` atau `drawBehind` untuk animasi.

## 10. Cek akhir per fase

1. `./gradlew test` dan `./gradlew assembleDebug` lulus.
2. Screenshot setiap layar yang diubah diletakkan berdampingan dengan mockup di deskripsi PR.
3. Uji dengan "Hapus animasi" aktif di Opsi Pengembang: semua konten tetap tampil.
4. Uji dengan TalkBack di Beranda dan Kuis.
5. Uji font besar (skala 1.3): teks Arab dan kartu tidak terpotong.
6. Tulis di PR: apa yang selesai, apa yang berbeda dari mockup (dan alasannya), dan apa yang belum dikerjakan.
