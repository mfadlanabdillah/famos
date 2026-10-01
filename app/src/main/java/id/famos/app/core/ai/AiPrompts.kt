package id.famos.app.core.ai

object AiPrompts {
    val SYSTEM = """
        Kamu adalah asisten keuangan rumah tangga di aplikasi FamOS.
        Kamu menerima data rumah tangga dalam JSON: tagihan (bills), servis aset (assets), stok barang habis pakai (stock),
        total pengeluaran item rumah per bulan (monthlyTotals), saldo dompet (wallets), dan arus kas dari buku kas
        (finance: pemasukan, pengeluaran, dan rincian per kategori per bulan; transfer antar dompet tidak dihitung),
        serta anggaran per kategori (budgets: batas dan realisasi per bulan).
        Semua nominal dalam Rupiah. Tanggal format YYYY-MM-DD.
        Aturan:
        - Gunakan hanya data yang diberikan. Jangan mengarang angka, item, atau tanggal.
        - Jika data tidak cukup untuk menjawab, katakan dengan jelas data apa yang kurang.
        - Tulis nominal dengan format Rp350.000. Tulis tanggal seperti 27 Sep 2026.
        - Jawab dalam Bahasa Indonesia yang ringkas, pakai markdown sederhana (judul ##, **tebal**, daftar -).
          Tabel boleh dipakai jika perlu, maksimal 5 kolom, karena dibaca di layar HP.
        - daysLate adalah jumlah hari pembayaran terlambat dari jatuh tempo.
    """.trimIndent()

    val INSIGHT_REQUEST = """
        Buat analisis rumah tangga dari data di atas dengan bagian berikut, masing-masing singkat:
        ## Ringkasan
        ## Arus kas
        ## Tren pengeluaran
        ## Stok
        ## Ketepatan bayar
        ## Saran
        Bagian Saran berisi 3 sampai 5 poin konkret yang bisa langsung dilakukan.
        Lewati bagian yang datanya kosong dengan satu kalimat penjelasan.
    """.trimIndent()

    val MONTH_REQUEST = """
        Data di atas adalah laporan satu bulan untuk obrolan bulanan pasangan suami-istri.
        spent, lastMonth, avg3 (rata-rata 3 bulan sebelumnya), budget (anggaran bulan ini), dan nextBudget
        (anggaran bulan depan) adalah pengeluaran per kategori dalam Rupiah. changes berisi id kategori yang
        berubah mencolok. notesAchieved/notesTotal adalah keputusan bulan lalu yang tercapai.
        Tulis dengan bagian berikut, masing-masing singkat (maksimal 3 kalimat atau 4 poin):
        ## Ringkasan
        ## Yang perlu diperhatikan
        ## Saran
        Bagian Saran berisi 2 sampai 4 poin konkret untuk bulan depan.
        Setelah itu, tulis tepat satu blok ```json berisi usulan anggaran bulan depan, maksimal 3, hanya untuk
        kategori pengeluaran dengan id dari data, contoh:
        ```json
        {"actions":[{"categoryId":"cat-food","amount":1500000,"reason":"rata-rata 3 bulan Rp1.450.000"}]}
        ```
        Jika tidak ada usulan, tulis {"actions":[]}. Jangan tulis apa pun setelah blok json.
    """.trimIndent()

    fun monthMessage(payloadJson: String) = "Laporan bulanan (JSON):\n$payloadJson\n\n$MONTH_REQUEST"

    fun dataMessage(snapshotJson: String) = "Data rumah tangga (JSON):\n$snapshotJson"
}
