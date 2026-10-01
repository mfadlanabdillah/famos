package id.famos.app.core.db

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Default wallet and categories. Fixed ids (and createdAt = 0) so every phone seeds the same rows
 * and household sync never duplicates them.
 */
object LedgerSeed {
    const val MAIN_WALLET = "wallet-main"
    const val CAT_BILLS = "cat-bills"
    const val CAT_SERVICE = "cat-service"
    const val CAT_STOCK = "cat-stock"
    const val CAT_ADJUSTMENT = "cat-adjustment"

    data class SeedCategory(val id: String, val name: String, val kind: String, val icon: String, val systemKey: String?, val order: Int)

    val categories = listOf(
        SeedCategory("cat-food", "Makan", "EXPENSE", "🍜", null, 1),
        SeedCategory("cat-groceries", "Belanja harian", "EXPENSE", "🛒", null, 2),
        SeedCategory("cat-transport", "Transport", "EXPENSE", "🛵", null, 3),
        SeedCategory(CAT_BILLS, "Tagihan", "EXPENSE", "🧾", "BILLS", 4),
        SeedCategory(CAT_SERVICE, "Servis", "EXPENSE", "🔧", "SERVICE", 5),
        SeedCategory(CAT_STOCK, "Stok rumah", "EXPENSE", "📦", "STOCK", 6),
        SeedCategory("cat-health", "Kesehatan", "EXPENSE", "💊", null, 7),
        SeedCategory("cat-fun", "Hiburan", "EXPENSE", "🎬", null, 8),
        SeedCategory("cat-other-expense", "Lainnya", "EXPENSE", "🧩", null, 9),
        SeedCategory("cat-salary", "Gaji", "INCOME", "💼", null, 1),
        SeedCategory("cat-other-income", "Pemasukan lain", "INCOME", "💰", null, 2),
        SeedCategory(CAT_ADJUSTMENT, "Penyesuaian saldo", "ADJUSTMENT", "⚖️", "ADJUSTMENT", 1),
    )

    fun apply(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT OR IGNORE INTO wallets (id, name, type, icon, openingBalance, openingDate, archived, sortOrder, createdAt, updatedAt) " +
                "VALUES (?, 'Utama', 'CASH', '💵', 0, date('now', 'localtime'), 0, 0, 0, 0)",
            arrayOf<Any?>(MAIN_WALLET),
        )
        categories.forEach { c ->
            db.execSQL(
                "INSERT OR IGNORE INTO categories (id, name, kind, icon, systemKey, hidden, sortOrder, createdAt, updatedAt) " +
                    "VALUES (?, ?, ?, ?, ?, 0, ?, 0, 0)",
                arrayOf<Any?>(c.id, c.name, c.kind, c.icon, c.systemKey, c.order),
            )
        }
    }

    /**
     * Creates an expense for every active record with an amount, in the main wallet. Ids derive from
     * the record id so two phones backfilling the same synced records produce the same transactions.
     */
    fun backfillRecords(db: SupportSQLiteDatabase) {
        val where = "FROM records r WHERE r.amount > 0 AND r.deletedAt IS NULL AND r.transactionId IS NULL"
        db.execSQL(
            "INSERT OR IGNORE INTO transactions (id, type, date, note, source, createdAt, updatedAt, deletedAt, updatedBy, updatedByName) " +
                "SELECT 'tx-' || r.id, 'EXPENSE', r.doneAt, NULL, " +
                "CASE r.refType WHEN 'BILL' THEN 'BILL' WHEN 'ASSET' THEN 'SERVICE' ELSE 'STOCK' END, " +
                "r.createdAt, r.updatedAt, NULL, r.updatedBy, r.updatedByName $where",
        )
        db.execSQL(
            "INSERT OR IGNORE INTO transaction_lines (id, transactionId, walletId, categoryId, amount, memo, date, deletedAt) " +
                "SELECT 'txl-' || r.id, 'tx-' || r.id, '$MAIN_WALLET', " +
                "CASE r.refType WHEN 'BILL' THEN '$CAT_BILLS' WHEN 'ASSET' THEN '$CAT_SERVICE' ELSE '$CAT_STOCK' END, " +
                "-r.amount, NULL, r.doneAt, NULL $where",
        )
        db.execSQL("UPDATE records SET transactionId = 'tx-' || id WHERE amount > 0 AND deletedAt IS NULL AND transactionId IS NULL")
    }
}
