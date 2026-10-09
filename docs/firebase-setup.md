# Setup Firebase untuk sinkron household

FamOS tetap jalan tanpa Firebase (mode lokal). Ikuti langkah ini sekali untuk mengaktifkan
sinkron dengan pasangan. Paket **Spark (gratis)** cukup, tidak perlu kartu kredit.

## 1. Buat proyek

1. Buka <https://console.firebase.google.com> → **Add project** → nama bebas (mis. `famos`).
   Google Analytics tidak perlu.
2. Pastikan paket tetap **Spark**.

## 2. Tambah app Android

1. Project Overview → ikon Android → **Package name**: `id.famos.app`.
2. **Debug signing certificate SHA-1**: isi SHA-1 debug di bawah.
3. Setelah app dibuat: Project settings → app Android → **Add fingerprint**, tambahkan SHA-1
   rilis juga (dibutuhkan login Google di APK rilis).

| Keystore | SHA-1 |
|----------|-------|
| Debug (`~/.android/debug.keystore`, mesin build ini) | `29:A1:C7:27:8B:F0:69:31:05:15:EE:B2:BA:89:01:B8:28:57:57:D6` |
| Rilis (`famos-release.keystore`) | `2C:01:55:F6:97:AE:CE:09:5A:EC:19:7B:3F:82:7C:5C:36:3C:9A:49` |

Cek ulang kapan saja:

```bash
keytool -list -v -keystore ~/.android/debug.keystore -storepass android -alias androiddebugkey | grep SHA1
keytool -list -v -keystore famos-release.keystore -alias famos | grep SHA1
```

## 3. Aktifkan login

Build → **Authentication** → Get started → Sign-in method:
- **Google**: Enable, pilih support email, Save.
- **Email/Password**: Enable (tanpa "Email link"), Save.

## 4. Aktifkan Firestore

Build → **Firestore Database** → Create database → lokasi `asia-southeast2 (Jakarta)` →
mulai dalam **production mode**.

## 5. Pasang security rules

Salin isi `firestore.rules` ke Firestore → **Rules** → Publish. Atau lewat CLI:

```bash
cd firebase && npx firebase login && npx firebase deploy --only firestore:rules --project <project-id> --config ../firebase.json
```

Tes rules lokal (emulator, tanpa proyek asli):

```bash
cd firebase && npm install && npm test
```

## 6. Unduh `google-services.json`

Project settings → app Android → **google-services.json** → simpan ke `app/google-services.json`
(sudah di-gitignore). File ini harus diunduh **setelah** SHA-1 dan provider Google aktif, agar
berisi OAuth client untuk login Google.

## 7. Build dan pasang

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

Di kedua HP: Atur → **Akun & Household**.
1. HP pertama: Masuk → **Buat household**. Data HP ini jadi isi awal.
2. HP pertama: **Undang pasangan** → QR + kode.
3. HP kedua: Masuk → **Gabung** → Pindai QR (atau ketik kode) → pilih *Gabungkan* atau
   *Pakai data household* (backup dibuat otomatis).

## Catatan

- Foto bukti tidak disinkron; pasangan melihat "Foto bukti ada di HP <nama>".
- Maksimal 2 anggota per household. Undangan berlaku 7 hari, sekali pakai.
- HP baru / install ulang: cukup Masuk dengan akun yang sama → "Kamu anggota …" → sambungkan.
- Keluar household tidak menghapus data di HP; salinan lokal tetap ada.

## Update 0.6.0 (Keuangan)

`firestore.rules` menambah koleksi `wallets`, `categories`, dan `transactions`. Publish ulang rules
(console → Firestore → Rules, atau `npx firebase deploy --only firestore:rules`). Tanpa ini, sinkron
data keuangan ditolak (`PERMISSION_DENIED`) sementara data lain tetap tersinkron.

## Update 0.7.0 (Anggaran)

`firestore.rules` menambah koleksi `budget_limits`. Publish ulang rules seperti di atas. Tanpa ini,
anggaran tidak tersinkron antar HP (data lain tetap jalan). Catatan notifikasi anggaran (`budget_alerts`)
tetap lokal per HP, jadi tiap HP memberi tahu sekali sendiri.

## Update 0.8.0 (Laporan bulanan)

`firestore.rules` menambah koleksi `month_reviews` dan `month_notes`. Publish ulang rules. Tanpa ini,
catatan keputusan, tanda "Sudah dibahas", dan saran AI tersimpan tidak tersinkron ke pasangan.

## Update 0.8.1 (perbaikan sinkron)

Data yang dulu ditolak server karena rules belum dipublish (dompet, kategori, transaksi, anggaran,
catatan laporan) kini dikirim ulang otomatis saat sinkron. Setelah rules terbaru dipublish, pasang 0.8.2 (atau lebih baru)
di **kedua HP**, buka app, lalu tekan sinkron di Atur sekali. Kalau rules masih lama, Atur menampilkan
"Server menolak data … Rules Firestore perlu dipublish ulang" dan koleksi lain tetap tersinkron.

## Update 0.10.0 (Impor notifikasi)

Tidak ada koleksi baru dan `firestore.rules` tidak berubah. Antrean impor dan contoh notifikasi hanya
tersimpan di HP masing-masing; hanya transaksi yang sudah disimpan yang ikut sinkron seperti biasa.
