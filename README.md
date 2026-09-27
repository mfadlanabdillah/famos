# FamOS

Aplikasi Android pribadi untuk mencatat servis aset (kendaraan, alat rumah) dan tagihan rutin,
dengan pengingat H-7, H-3, H-1, H0 pukul 08:00. Semua data lokal di HP, tanpa server.

- Spec: `docs/superpowers/specs/2026-09-27-famos-android-mvp-design.md`
- Plan: `docs/superpowers/plans/2026-09-27-famos-android-mvp.md`
- PRD awal: `PRD.md` (v0.1; scope MVP direvisi di spec)

## Pasang di HP (sideload)

1. Salin `dist/famos-0.1.0.apk` ke HP (Android 9 atau lebih baru).
2. Buka file APK, izinkan "Pasang dari sumber tidak dikenal" untuk aplikasi pembuka file.
3. Buka FamOS, ikuti onboarding: izinkan notifikasi, matikan optimasi baterai untuk FamOS.
4. Pengaturan → Folder backup otomatis → pilih folder (mis. Google Drive) agar data aman jika HP hilang.

Via kabel: `adb install -r dist/famos-0.1.0.apk`.

## Build

Butuh JDK 21 dan Android SDK (platform 37, build-tools 36.1). Buat `local.properties` berisi `sdk.dir=...`.

```bash
./gradlew testDebugUnitTest     # 38 tes: domain, Room, backup, reminder, alur UI (Robolectric)
./gradlew assembleDebug         # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease       # butuh keystore.properties (lihat di bawah)
```

### Kunci rilis

`famos-release.keystore` dan `keystore.properties` ada di root proyek dan **tidak** masuk git.
Simpan cadangan keduanya di tempat aman. Tanpa keystore yang sama, update APK tidak bisa dipasang
di atas versi lama (harus uninstall, dan data hilang kecuali sudah di-backup).

Format `keystore.properties`:

```
storeFile=famos-release.keystore
storePassword=...
keyAlias=famos
keyPassword=...
```

## Struktur

```
app/src/main/java/id/famos/app/
  core/domain     DueCalculator, Validation, RefType
  core/db         Room entities, DAO, database (schema: app/schemas)
  core/data       Repository aset, tagihan, riwayat
  core/reminder   ReminderSource, ReminderPlanner, ReminderRunner, alarm, notifikasi, receiver
  core/backup     Ekspor/impor zip, backup otomatis mingguan
  core/photo      Simpan foto bukti (maks 5 MB, dikompres)
  core/settings   DataStore
  feature/*       Layar Compose: dashboard, asset, bill, record, settings, onboarding
```

Modul baru (daftar belanja, stok): tambah package `feature/<nama>`, entity + DAO baru, dan satu
implementasi `ReminderSource` yang didaftarkan di `AppContainer`. Reminder engine tidak perlu diubah.

## Checklist uji manual di HP asli

- [ ] Tambah tagihan jatuh tempo 3 hari lagi; ubah jam notifikasi ke 2 menit dari sekarang; notifikasi muncul.
- [ ] Mode pesawat: notifikasi tetap muncul.
- [ ] Reboot HP: Pengaturan → Diagnostik "Run berikutnya" masih terisi; notifikasi tetap muncul.
- [ ] Ubah jam/zona waktu sistem: "Run berikutnya" ikut berubah.
- [ ] `adb shell dumpsys deviceidle force-idle` lalu tunggu jam notifikasi: notifikasi muncul.
- [ ] Matikan HP saat jam notifikasi, nyalakan setelahnya: notifikasi susulan muncul.
- [ ] Cabut izin notifikasi: banner merah muncul di Beranda.
- [ ] Lampirkan foto > 5 MB: ditolak dengan pesan "Foto maksimal 5 MB".
- [ ] Ekspor backup, hapus data aplikasi, impor: semua data dan foto kembali.
- [ ] Pilih folder backup otomatis: file `famos-backup-YYYY-MM-DD.zip` muncul di folder.
