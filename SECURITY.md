# Security Policy

## Versi yang didukung

| Versi | Didukung |
|---|---|
| 1.0.x | ✅ |

## Lapor kerentanan

Jangan buka issue publik untuk celah keamanan. Gunakan
[GitHub Security Advisories](https://github.com/XbibzOfficial777/MB-Account/security/advisories/new)
agar laporan bersifat privat sampai perbaikan rilis.

## Catatan keamanan app

- Setiap akun memakai profil WebView terpisah; cookie dan storage tidak
  dibagikan antar akun.
- Backup cloud dan transfer perangkat dimatikan untuk data app, supaya
  sesi tidak keluar dari perangkat.
- Ekspor akun hanya berisi metadata (nama, URL awal, tag) — tidak pernah
  cookie atau kata sandi.
- Signing key hanya ada di GitHub Secrets, tidak di repo.
