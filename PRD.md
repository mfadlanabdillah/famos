# PRD FamOS (Family OS) v0.1 MVP

## 1. Masalah
Keluarga telat servis berkala (mobil/motor, mesin cuci, AC) dan telat bayar rutin (IPL, cicilan, listrik). Tidak ada sistem terpadu satu keluarga.

## 2. Pengguna
- Household: satu keluarga inti. Peran: admin (atur aset/tagihan/anggota), anggota (lihat, tandai lunas, tambah km).
- MVP: 1 household = 2-6 anggota. Multi-household bukan prioritas.

## 3. Tujuan MVP
- Semua aset dan tagihan tercatat di satu aplikasi Android.
- Reminder H-7, H-3, H-1, H0 berjalan walau server homelab mati.
- Status lunas / sudah servis terlihat semua anggota.
- Full dibangun AI agents, stack umum, minim kustom.

Non-goals MVP: iOS, pembayaran otomatis / e-wallet, OCR struk, chatbot, analitik keuangan, multi-bahasa.

## 4. Scope Fungsional
1. Auth: register/login email + password, JWT access + refresh. Invite anggota via kode household.
2. Household + Member: buat household, invite, peran admin/anggota.
3. Asset: nama, tipe (kendaraan/alat rumah/lain), detail (plat, km terakhir, tanggal servis terakhir), interval servis (tiap X km atau Y bulan).
4. Bill: nama (IPL, cicilan, listrik), nominal, tanggal jatuh tempo bulanan, rekening tujuan opsional, denda opsional.
5. Reminder engine: aturan per asset/bill. Default H-7/H-3/H-1/H0. Push FCM saat online, fallback alarm lokal WorkManager/AlarmManager saat offline.
6. Payment/Service record: tandai lunas/servis selesai + tanggal + nominal aktual + foto bukti opsional (max 1 foto, max 5 MB). Riwayat per asset/bill.
7. Dashboard: daftar mendesak hari ini, lewat jatuh tempo, 7 hari ke depan. Badge count.
8. Sinkron: offline-first Room. Outbox queue, sync saat online. Resolusi konflik last-write-wins + tampilkan revisi. Server homelab mati = mode lokal penuh.

## 5. Non-Fungsional
- Android 9+ (API 28), Kotlin + Compose.
- Offline-first wajib. Alarm lokal tidak tergantung server.
- Backend di homelab via Docker Compose: Ktor + Postgres + Flyway. Akses via subdomain + cloudflared tunnel. Backup dump Postgres harian.
- Keamanan: bcrypt password, JWT expiry pendek, HTTPS via Cloudflare, validasi input di client + server.
- Performa MVP: cold start < 3 detik, list < 1000 item tanpa paging kompleks.

## 6. Data Model Inti
Household(id, name, inviteCode), Member(id, householdId, name, role), Asset(id, householdId, name, type, lastServiceDate, lastKm, intervalKm, intervalMonths), Bill(id, householdId, name, amount, dueDay, accountRef), Reminder(id, householdId, refType asset/bill, refId, triggerAt, lead H-7/H-3/H-1/H0, status), Record(id, refType, refId, doneAt, amountPaid, note, photoUrl).

## 7. API Garis Besar
POST /auth/register, /auth/login, /auth/refresh. CRUD /households, /members, /assets, /bills, /reminders, /records. GET /dashboard/urgent. POST /sync/push + GET /sync/pull dengan `updatedSince`. FCM token register di /devices.

## 8. Error Handling
Token expired -> refresh diam-diam. Konflik sync -> server menang + flag `conflicted`, tampilkan di UI. Foto gagal upload -> simpan lokal, retry. Tunnel mati -> banner offline, semua fungsi lokal tetap jalan.

## 9. Testing MVP
Unit: kalkulasi jatuh tempo + lead reminder. Integrasi: sync push/pull + konflik. Manual: matikan server, pastikan reminder lokal bunyi; foto 5 MB ditolak dengan pesan jelas.

## 10. Keputusan Terkunci
- Platform: native Kotlin Android dulu.
- Sync: multi user via backend sendiri.
- Infra: homelab + subdomain + cloudflared tunnel.
- Foto bukti: opsional. Denda otomatis: tidak (catat manual). Peran viewer: tidak.
