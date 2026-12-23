# PixFX

Editor desain vektor + foto untuk Android (Kotlin, Jetpack Compose), terinspirasi PixelLab.

## Fitur
- Layer: teks, persegi, elips, bintang, garis, pena bebas, foto
- Gestur: geser, cubit-zoom, putar layer terpilih; undo/redo
- Properti: warna isi/tepi, tebal tepi, sudut, transparansi, rotasi, bayangan, urutan layer
- Proyek: simpan/buka file `.vpx` (ZIP: project.json + gambar) lewat menu ⋮
- Crop foto (bebas, 1:1, 16:9, 4:5), stiker vektor & emoji
- Rotasi layar: tata letak portrait/landscape, state tetap terjaga
- Foto: kecerahan, kontras, saturasi, hitam-putih, sepia, putar, balik
- Font: unduh dari dafont.com (cari / populer), dipasang ke penyimpanan aplikasi
- Ekspor: PNG, JPG (Pictures/PixFX), SVG vektor (Download/PixFX)
- Bahasa: English, Indonesia, Español (tambah: folder `values-xx/strings.xml` + `res/xml/locales_config.xml` + daftar di `SettingsDialog.kt`)
- Tema: ikuti sistem / terang / gelap (Material You di Android 12+)

## Menjalankan
1. Buka folder ini di Android Studio (Koala atau lebih baru), tunggu Gradle sync (wrapper dibuat otomatis).
2. Jalankan di perangkat/emulator Android 10+ (minSdk 29).

## Catatan dafont
dafont.com tidak punya API resmi. `DafontRepository` membaca HTML halaman pencarian dan mengunduh ZIP dari `dl.dafont.com`.
Jika markup situs berubah, perbarui `LINK_REGEX`. Banyak font hanya gratis untuk penggunaan pribadi — cek lisensinya.

## Build otomatis (GitHub Actions)
Workflow `.github/workflows/android.yml` membangun APK debug setiap push ke `main`
dan menerbitkannya sebagai GitHub Release (pra-rilis `debug-<nomor>`; tag `v*` menjadi rilis biasa).
Buka tab **Releases** di repo untuk mengunduh `PixFX-debug.apk`.

## v1.1
- Layar awal profesional: daftar proyek (cari, urut, ganti nama, duplikat, hapus), tab Template, lembar "Proyek baru" dengan preset ukuran
- Proyek tersimpan otomatis di penyimpanan aplikasi (tombol kembali / ke latar belakang)
- Tema hitam-putih (terang/gelap) dan ikon baru: huruf P dengan FX kecil

## Update lewat HP
Unggah `update.zip` ke root repo -> workflow **Apply update** membongkarnya, lalu build APK berjalan otomatis.

## v1.2
- Engine efek non-destruktif: 50 efek (warna, blur, matte/key, stroke/bevel, grading) + 13 preset Effect+ (VHS, CRT, Glitch, Film...), urutan/aktif/nonaktif/parameter tersimpan di proyek
- Copy Background (membaca komposisi di bawah layer, dipotong sesuai bentuk layer, tanpa rekursi)
- Generator objek 3D (21 objek, raymarching CPU) dengan rotasi, warna, kilap, metalik, cahaya, bayangan
- Layer: kunci, rename, blend mode, copy/paste/duplikat, grup Normal / Mask On / Mask Off
- Border (siluet), Stroke, Shadow (warna, blur, jarak, sudut, spread); teks: rata, jarak huruf/baris, huruf besar/kecil, latar teks
- Impor galeri multi-pilih; Export: PNG/JPG/WebP/SVG, resolusi preset & custom, kualitas, Open/Share
- Pengaturan proyek (nama, ukuran, skala isi, latar transparan), zoom/pan kanvas dengan papan catur transparansi
- Animasi spring (tekan, pilih, tab, transisi layar) dengan dukungan reduced-motion

## v1.3
- Desain baru: tema biru navy + aksen biru elektrik (gelap/terang), ikon & logo PixFX resmi
- Workspace: Batal / menu Kanvas / Selesai, baris undo-redo-zoom, tab Transformasi, Teks & Grafis, Sesuaikan, Hapus BG, Lapisan, Efek, 3D, toolbar bawah (Foto, Teks, Bentuk, Potong, Filter, Template, Lainnya), mode landscape
- Handle seleksi (8 titik) yang bisa ditarik untuk mengubah skala; balik horizontal/vertikal non-destruktif
- Layar Ekspor baru: pratinjau, format, kualitas, resolusi, watermark, bagikan setelah ekspor
- Hapus BG: chroma key, luma key, haluskan/susutkan tepi (belum ada penghapusan otomatis berbasis AI)

## v1.3.1
- Font: tab DaFont menampilkan dafont.com di dalam aplikasi (hanya domain dafont.com), unduhan hanya setelah persetujuan pengguna, ZIP diekstrak & font TTF/OTF divalidasi lalu dipasang
- Impor font sendiri dari berkas (.ttf, .otf, atau .zip); tab "Font saya": pratinjau, Pakai, Hapus
- Nomor versi ditampilkan di aplikasi, APK & rilis diberi nama versi (PixFX-v1.3.1.apk)

## v1.4
- Kanvas lebih luas: panel alat di tengah dihapus. Strip alat (Transformasi, Teks & Grafis, Sesuaikan, Hapus BG, Efek, 3D, Layer) muncul hanya saat sebuah layer dipilih, dan panelnya terbuka saat salah satu alat diketuk
- Daftar layer pindah ke ikon Layer di bar atas (turun dari atas, ketuk di luar untuk menutup)
- Alat menyesuaikan jenis layer (foto, teks, bentuk, objek 3D, grup)

## v1.5
- Setiap efek dan preset punya gambar pratinjau di pemilih efek (tab Preset Effect+ dan semua kategori), dibuat dari mesin efek yang sama dengan hasil sebenarnya
- Preset baru "Visual Buffer" (setara Copy Background di Alight Motion): menyalin latar di bawah layer ke dalam bentuk layer lalu memburamkannya -> kaca buram; semua parameter bisa diedit

## v1.6
- Stretch: tarik handle sisi untuk meregangkan lebar/tinggi (sisi seberang tetap), handle sudut untuk skala proporsional; slider Regang L/T di tab Transformasi
- Pemilih warna memakai roda warna penuh (hue + saturasi) dengan slider kecerahan dan kode hex
- Perbaikan bug ukuran layer meloncat saat dibesarkan (raster sementara kini digambar dengan skalanya sendiri)
- Urutan layer: tahan 0,7 detik lalu geser di daftar layer; tombol maju/mundur dihapus
- Sistem layer selalu tampak di bawah workspace; ikon layer di bar atas memperbesar/mengecilkan daftar
- Tombol hapus layer di bar atas (muncul hanya saat layer dipilih)
- Batas workspace sesuai resolusi proyek + label ukuran
- Tentang: versi APK, developer (Tiut), donasi https://sociabuzz.com/nowra

## v1.7
- Workspace bergaya dark glassmorphism: panel translusen, gradasi halus, garis glow biru tipis, latar navy dengan pendar biru
- Landscape: sidebar alat vertikal di kiri (mode ramping = ikon saja, mode lebar = ikon + nama, tombol ciutkan/perluas); portrait tetap memakai toolbar bawah
- Sistem kanvas tetap: area preview gelap berbingkai, kanvas di tengah dengan batas jelas, Fit to Screen saat dibuka dan saat ukuran proyek berubah, kanvas dipotong di dalam area preview, geser/zoom dibatasi agar kanvas tidak hilang

## v1.7.1
- Landscape: panel kanan (layer + alat kontekstual + panel alat) bisa diciutkan menjadi rel ikon kecil (jumlah layer) dan dibuka kembali; kanvas melebar otomatis. Ikon Layer di bar atas juga menciutkan/membuka panel ini

## v1.7.2
- Strip alat kontekstual menjadi deretan ikon minimalis yang bisa ditekan (label tetap tersedia sebagai deskripsi aksesibilitas)
