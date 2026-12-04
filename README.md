# FamOS

Aplikasi Android pribadi untuk mencatat servis aset (kendaraan, alat rumah), tagihan rutin, dan
stok barang habis pakai (gas, galon, beras). Pengingat pukul 08:00: tagihan dan servis H-7, H-3, H-1, H0;
stok H-3, H-1, dan saat diperkirakan habis (dihitung dari siklus isi ulang). Semua data lokal di HP,
tanpa server. Tampilan terang, gelap, atau ikut sistem.

**Keuangan:** dompet (bank, e-wallet, tunai) dengan saldo, catat pemasukan/pengeluaran/transfer
dalam ±5 detik lewat tombol **+**, split satu struk ke beberapa kategori, ringkasan bulanan
(masuk, keluar, sisa), dan pembayaran tagihan/servis/isi ulang stok otomatis tercatat sebagai pengeluaran.

**Anggaran:** batas bulanan per kategori pengeluaran (sekali atur berlaku tiap bulan, bisa dikecualikan
untuk satu bulan). Keuangan → Anggaran menampilkan sisa, laju belanja ("habis ±tgl 17"), dan warna
kuning/merah; notifikasi di 80% dan 100% (sekali per kategori per bulan, di kedua HP); kartu peringatan
di Beranda; catat cepat menampilkan "Makan: sisa RpX".

**Laporan bulanan:** satu halaman per bulan untuk ngobrol berdua — ringkasan dan perbandingan bulan lalu,
cek catatan bulan lalu (✓/✗), kategori yang berubah dibanding rata-rata 3 bulan (tap untuk detail dan
penyumbang terbesar), status anggaran, saran AI opsional dengan tombol "Terapkan" untuk anggaran bulan
depan, catatan keputusan bersama, dan tanda "Sudah dibahas". Tanggal 1 ada notifikasi dan kartu di Beranda.

**Impor notifikasi (0.10.0, diperluas di 0.10.1):** FamOS bisa membaca notifikasi pembayaran dari BRImo, GoPay, Livin', DANA, OVO,
ShopeePay, Jenius (SMBC), BCA mobile, myBCA, Bank Jago, SeaBank, OCTO, UOB TMRW, BNI Mobile, Flip, dan LinkAja (hanya yang kamu aktifkan di Atur → Impor notifikasi). Hasilnya masuk daftar
**Menunggu konfirmasi** (kartu di Beranda dan Keuangan, lencana di tab); kamu cek, pilih kategori, lalu Simpan.
Dua notifikasi berlawanan dengan nominal sama (misalnya top-up GoPay dari BRI) dipasangkan jadi satu Transfer.
Semua diproses di HP, tidak ada teks notifikasi yang dikirim ke server atau AI. Catatan: notifikasi yang
masuk saat layanan notifikasi mati (beberapa HP menghentikannya di latar belakang) tidak bisa dipulihkan;
Atur menampilkan tombol "Sambungkan ulang" saat itu terjadi.

Opsional: **Sinkron dengan pasangan** (household 2 orang) lewat Firebase — lihat
[`docs/firebase-setup.md`](docs/firebase-setup.md). Tanpa setup itu app tetap berjalan dalam mode lokal.

Opsional: **Analisis AI** (insight + chat) lewat API kompatibel OpenAI (default Sumopod,
model `glm-5.3-flash`). Hanya berjalan saat tombol ditekan dan setelah persetujuan; foto,
rekening, plat nomor, dan catatan tidak pernah dikirim.

- Spec MVP: `docs/superpowers/specs/2026-09-27-famos-android-mvp-design.md`
- Spec stok + design system: `docs/superpowers/specs/2026-09-27-famos-stock-and-design-system-design.md`
- Spec analisis AI: `docs/superpowers/specs/2026-09-27-famos-ai-analysis-design.md`
- Spec keuangan (buku kas): `docs/superpowers/specs/2026-10-01-famos-finance-ledger-design.md`
- Spec anggaran: `docs/superpowers/specs/2026-10-01-famos-budgets-design.md`
- Spec laporan bulanan: `docs/superpowers/specs/2026-10-01-famos-monthly-report-design.md`
- Spec impor notifikasi: `docs/superpowers/specs/2026-10-09-famos-notification-import-design.md`
- Spec poles UI v0.5: `docs/superpowers/specs/2026-09-27-famos-ui-polish-design.md`
- Spec sinkron household: `docs/superpowers/specs/2026-09-27-famos-household-sync-design.md`
- Plan: `docs/superpowers/plans/`
- PRD awal: `PRD.md` (v0.1; scope MVP direvisi di spec)

## Pasang di HP (sideload)

1. Unduh `famos-0.11.0.apk` dari [Releases v0.11.0](https://github.com/mfadlanabdillah/famos/releases/tag/v0.11.0), lalu salin ke HP (Android 9 atau lebih baru).
2. Buka file APK, izinkan "Pasang dari sumber tidak dikenal" untuk aplikasi pembuka file.
3. Buka FamOS, ikuti onboarding: izinkan notifikasi, matikan optimasi baterai untuk FamOS.
4. Pengaturan → Folder backup otomatis → pilih folder (mis. Google Drive) agar data aman jika HP hilang.

Via kabel: `adb install -r famos-0.11.0.apk`. Update dari versi lama menjaga semua data (migrasi database otomatis).

## Sinkron dengan pasangan

Butuh proyek Firebase milikmu sendiri (paket Spark gratis) dan `app/google-services.json`.
Langkah lengkap: [`docs/firebase-setup.md`](docs/firebase-setup.md).

- Data (aset, tagihan, stok, riwayat) tetap di Room/HP dan disinkron ke Firestore saat online.
- Konflik diselesaikan per field: edit berbeda di dua HP sama-sama tersimpan.
- Foto bukti tetap di HP yang memotretnya.
- Rules: `firestore.rules`, dites di emulator (`cd firebase && npm install && npm test`).

## Analisis AI

1. Atur → AI → **API key**: tempel key (disimpan terenkripsi dengan Android Keystore, tidak pernah di kode/git).
2. Opsional: ubah **Base URL** (harus `https://`, API kompatibel OpenAI) dan pilih **Model** dari daftar server.
3. **Tes koneksi** untuk memastikan key dan model valid.
4. Beranda → **✨ Analisis AI** → setujui pengiriman data → **Buat insight** atau tanya di chat.

Data yang dikirim: nama item, nominal, jatuh tempo, riwayat bayar/servis/isi ulang 12 bulan, total per bulan.
Insight terakhir dan 50 pesan chat disimpan lokal (`files/ai/`), tidak ikut backup.

Uji live opsional (tidak jalan tanpa env var, key tidak disimpan di repo):

```bash
FAMOS_AI_KEY=sk-... ./gradlew testDebugUnitTest --tests '*LiveAiSmokeTest' -i
```

## Build

Butuh JDK 21 dan Android SDK (platform 37, build-tools 36.1). Buat `local.properties` berisi `sdk.dir=...`.

```bash
./gradlew testDebugUnitTest     # tes domain, Room + migrasi, backup, reminder, alur UI (Robolectric)
./gradlew assembleDebug         # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease       # butuh keystore.properties (lihat di bawah)
./gradlew testDebugUnitTest --tests '*ScreenshotTour' -Pscreenshots   # PNG semua layar (terang+gelap) → app/build/screenshots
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
  core/domain     DueCalculator, StockCalculator, LedgerRules, Keypad, Validation, RefType
  core/db         Room entities, DAO, database (schema: app/schemas)
  core/data       Repository aset, tagihan, riwayat
  core/reminder   ReminderSource, ReminderPlanner, ReminderRunner, alarm, notifikasi, receiver
  core/backup     Ekspor/impor zip, backup otomatis mingguan
  core/photo      Simpan foto bukti (maks 5 MB, dikompres)
  core/settings   DataStore (jam notifikasi, tema, backup)
  core/sync       Sinkron household: SyncManager, RemoteStore (Firestore), HouseholdService, rules di /firestore.rules
  core/auth       Login Google + email (Firebase Auth)
  core/ai         Klien OpenAI-compatible (streaming), snapshot data, prompt, key terenkripsi, repository
  core/ui/theme   Design system: token warna terang/gelap, FamosColors, tipografi, spacing, radius
  core/ui/components  HeroCard, StatusCard, CategoryChip, UsageBar, tombol, GradientFab
  feature/*       Layar Compose: dashboard, asset, bill, stock, finance, ai, account, record, settings, onboarding
```

Modul baru (mis. daftar belanja): tambah package `feature/<nama>`, entity + DAO + `Migration` baru, dan
satu implementasi `ReminderSource` (dengan `leads` sendiri) yang didaftarkan di `AppContainer`.
Palet sejak 0.9.0: primary teal (`#0F766E` terang / `#4FD1C5` gelap), secondary slate, accent amber
untuk aksi utama (tombol ➕ tengah dan FAB). Status (telat, hari ini, aman) punya warna sendiri dan tidak
memakai accent. `ThemeContrastTest` menjaga rasio kontras pasangan warna utama.
Reminder engine tidak perlu diubah. Layar hanya memakai warna dari `FamosTheme.colors`, tanpa hex langsung.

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
- [ ] Update dari 0.1.0 ke 0.2.0 di HP yang sudah berisi data: aset, tagihan, riwayat tetap ada.
- [ ] Stok dengan "biasanya habis dalam 3 hari": notifikasi H-3 muncul keesokan pagi; "Tunda 3 hr" menunda.
- [ ] Atur → Tampilan → Gelap/Terang/Ikuti sistem: semua layar terbaca di kedua mode.
- [ ] Atur → AI: isi key, Tes koneksi → "Terhubung · glm-5.3-flash"; key salah → "API key salah atau tidak berlaku".
- [ ] Sinkron: HP A buat household, HP B gabung lewat QR; tagihan baru di A muncul di B.
- [ ] Sinkron offline: kedua HP mode pesawat, A ubah nominal, B ubah nama tagihan yang sama; online → keduanya tersimpan.
- [ ] B tandai lunas → di A riwayat "oleh <nama B>" dan pengingat berhenti setelah sinkron.
- [ ] Login di HP baru dengan akun yang sama → "Kamu anggota …" → data household terunduh.
- [ ] Keuangan: + → Keluar → 45000 → Makan → Simpan; saldo dompet berkurang 45.000.
- [ ] Transfer BCA → Tunai: total saldo tetap, saldo masing-masing berubah.
- [ ] Tandai lunas tagihan dengan nominal + pilih dompet: muncul di Transaksi sebagai "otomatis"; hapus riwayatnya, transaksinya ikut hilang.
- [ ] Update dari 0.5.x: pembayaran lama bernominal muncul sebagai transaksi di dompet "Utama".
- [ ] Sinkron keuangan: **publish ulang `firestore.rules`** (ada koleksi baru `wallets`, `categories`, `transactions`), lalu transaksi dari HP A muncul di HP B.
- [ ] Anggaran: Keuangan → Anggaran → atur Makan Rp100.000; catat 85.000 Makan → hint "Makan: sisa Rp15.000", notifikasi "sudah 85%", kartu kuning di Beranda.
- [ ] Anggaran "Hanya bulan ini" tidak mengubah bulan depan (‹ › di kartu bulan).
- [ ] Sinkron anggaran: **publish ulang `firestore.rules`** (koleksi baru `budget_limits`); anggaran dari HP A muncul di HP B, dan pengeluaran dari A memicu notifikasi di B.
- [ ] Laporan: tanggal 1 jam notifikasi → "📊 Laporan … siap"; tap membuka laporan bulan lalu; kartu di Beranda.
- [ ] Laporan: tulis catatan di HP A → muncul di HP B; B tandai "Sudah dibahas" → kartu Beranda di A hilang.
- [ ] Laporan: "✨ Minta saran AI" → teks muncul bertahap; "Terapkan" mengubah anggaran bulan depan; tambah transaksi bulan itu → "Data berubah sejak saran dibuat".
- [ ] Sinkron laporan: **publish ulang `firestore.rules`** (koleksi baru `month_reviews`, `month_notes`).
- [ ] Analisis AI: dialog persetujuan muncul sekali; insight muncul bertahap; Stop menghentikan; mode pesawat → pesan "Tidak ada koneksi internet".
- [ ] Impor notifikasi: Atur → Impor notifikasi → "Buka pengaturan izin" → aktifkan FamOS; kembali ke app → "Izin aktif ✓". Aktifkan BRImo (atau e-wallet yang terpasang) dan pilih dompetnya.
- [ ] Impor notifikasi: lakukan pembayaran kecil nyata; dalam beberapa detik kartu "1 transaksi menunggu" muncul. Tinjau → ketuk item → pilih kategori → Simpan → muncul di Transaksi.
- [ ] Impor notifikasi: top-up e-wallet dari bank menghasilkan satu baris Transfer ("Pisahkan" mengembalikannya jadi dua).
- [ ] Impor notifikasi: notifikasi yang tidak terbaca muncul di Atur → Impor notifikasi → Contoh notifikasi (kirim teksnya untuk memperbaiki aturan).
- [ ] Impor notifikasi: HP A dan B punya antrean sendiri; hanya transaksi yang disimpan yang muncul di HP lain. Tidak perlu publish ulang `firestore.rules`.
