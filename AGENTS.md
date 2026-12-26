# AGENTS.md — MB Account

Panduan untuk AI agent / developer yang mengerjakan repo ini.

## Identitas proyek

- Nama app: **MB Account**
- Package / applicationId / namespace: `app.mb.account`
- About / author: **Xbibz Official Technology ID**
- Bahasa UI: Indonesia, teks seperlunya. Jangan tambah kalimat hiasan di UI.
- README wajib 3 bahasa: `README.md` (English, default), `README.id.md`, `README.zh-CN.md`.
  Ubah satu, ubah ketiganya.

## Stack (pin di `gradle/libs.versions.toml`)

- Kotlin native, Jetpack Compose, Material 3 **Expressive**
  (`MaterialExpressiveTheme` + `MotionScheme.expressive()`)
- Gradle 9.9.4 (wrapper + SHA-256), AGP 9.5.3, Kotlin 2.5.0,
  Compose BOM 2026.12.00, compileSdk 37.1, targetSdk 37, minSdk 26
- AGP 9 = built-in Kotlin. **Jangan** apply `org.jetbrains.kotlin.android`.
  Compose compiler plugin tetap dipakai dan versinya menyelaraskan KGP.
- Dependensi sengaja sedikit: core-ktx, activity-compose, Compose UI/M3/icons,
  AndroidX WebKit, DataStore Preferences. Jangan tambah library berat
  (Navigation, Room, Coil, Hilt) tanpa alasan kuat — app harus ringan.

## Aturan inti

1. **Isolasi per akun tidak boleh bocor.** Setiap akun = satu profil WebView
   (`mb_<uuid>`) lewat `ProfileStore.getOrCreateProfile` +
   `WebViewCompat.setProfile` **sebelum** `loadUrl` pertama.
   Cookie/storage/cache/service worker/geolocation mengikuti profil itu.
   Jangan pakai `CookieManager.getInstance()` / `WebStorage.getInstance()`
   global untuk data akun — pakai `profile.cookieManager` / `profile.webStorage`.
2. Hapus akun = hapus profilnya juga (`ProfileStore.deleteProfile`),
   setelah WebView akun itu dihancurkan. Batch delete wajib jalan untuk
   semua akun terpilih, termasuk select-all.
3. Akun **tanpa limit**. Jangan hardcode batas jumlah akun/tab.
4. Omnibox harus me-resolve input seperti browser: domain/IP/localhost/URL
   dibuka langsung, sisanya jadi pencarian di mesin pencari terpilih.
   Default akun baru: `https://www.google.com`.
5. Tema dari ikon: hitam pekat + merah + putih. Elegan, kontras cukup,
   tidak norak, tidak ada gradasi pelangi. Dynamic color hanya opt-in.
6. Animasi smooth tapi ringan: spring Expressive, `animateItem`,
   `AnimatedContent`. Hindari animasi yang membuat WebView jank.
7. Teks UI pendek. Label satu-dua kata lebih baik daripada kalimat penjelasan.

## Build & rilis

- Build resmi hanya lewat GitHub Actions (`.github/workflows/release.yml`).
- Release wajib: `isMinifyEnabled`, `isShrinkResources`, R8 full mode,
  `proguard-android-optimize.txt`. APK release ter-signing, bukan debug.
- Signing dari GitHub Secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`,
  `KEY_ALIAS`, `KEY_PASSWORD`. **Jangan pernah** commit keystore/password/token,
  jangan print secret di log.
- Versi di `gradle.properties` (`appVersion`, `appVersionCode`) atau tag `vX.Y.Z`.
  Push ke `main` / tag → build sukses → otomatis GitHub Release
  (APK + AAB + SHA-256 + changelog dari `CHANGELOG.md`).
- Naikkan versi + tambah entri `CHANGELOG.md` untuk setiap rilis.

## Checklist sebelum push

- [ ] `./gradlew :app:assembleRelease` (atau tunggu Actions hijau)
- [ ] Tidak ada secret di diff (`git diff` diperiksa)
- [ ] README 3 bahasa + `CHANGELOG.md` + `TASK.md` sinkron
- [ ] Fitur baru tidak menambah teks UI yang tidak penting
