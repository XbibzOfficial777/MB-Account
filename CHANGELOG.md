# Changelog

Semua perubahan penting MB Account dicatat di sini.
Format mengikuti [Keep a Changelog](https://keepachangelog.com/id/1.1.0/),
versi mengikuti [Semantic Versioning](https://semver.org/lang/id/).

## [1.0.0] - 2026-12-26

### Ditambahkan

- Akun tanpa limit: tambah satu / banyak sekaligus, edit, duplikat, pin, tag,
  cari, urut, tampilan list/grid.
- Isolasi sesi per akun (cookie, storage, cache, service worker terpisah)
  memakai AndroidX WebKit multi-profile.
- Browser per akun: omnibox yang me-resolve alamat vs pencarian seperti
  Chrome/Brave, default Google, tab, bookmark, riwayat, unduhan,
  cari di halaman, mode desktop, menu konteks tautan/gambar.
- Multi-select dengan pilih semua: hapus akun, bersihkan cache, dan hapus
  data secara batch.
- Pengaturan lengkap: tema terang/gelap/sistem, warna dinamis, mesin pencari,
  JavaScript, cookie, blokir pelacak, ukuran teks, kunci aplikasi,
  proteksi layar, ekspor/impor akun.
- Splash screen animasi, Material 3 Expressive, transisi spring yang smooth.
- Rilis otomatis via GitHub Actions: APK + AAB ter-signing, R8 full mode.
