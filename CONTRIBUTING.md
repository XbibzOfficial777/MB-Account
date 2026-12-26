# Contributing

Terima kasih sudah mau membantu MB Account.

## Mulai

1. Fork repo ini, buat branch dari `main`.
2. Buka di Android Studio terbaru (JDK 21, SDK Platform 37.1).
3. Jalankan unit test: `./gradlew :app:testDebugUnitTest`
4. Build debug: `./gradlew :app:assembleDebug`

## Aturan

- Baca `AGENTS.md` dulu — isinya aturan inti proyek (isolasi per akun,
  stack, signing, rilis).
- Satu PR = satu perubahan fokus. Jelaskan **apa** dan **kenapa**.
- Teks UI pendek, bahasa Indonesia.
- Ubah README? Ubah juga `README.en.md` dan `README.zh-CN.md`.
- Fitur baru yang terlihat user → tambah entri `CHANGELOG.md` bagian
  `[Unreleased]` atau versi berikutnya.
- Jangan commit keystore, password, token, atau file `local.properties`.

## Lapor bug

Pakai template issue. Sertakan versi app, versi Android, versi WebView
(Pengaturan → Tentang), dan langkah reproduksi.
