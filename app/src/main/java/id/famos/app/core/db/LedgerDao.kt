package id.famos.app.core.db

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

private const val ROW_COLUMNS = """
    t.*,
    COALESCE((SELECT SUM(amount) FROM transaction_lines WHERE transactionId = t.id AND amount > 0), 0) AS inTotal,
    COALESCE((SELECT -SUM(amount) FROM transaction_lines WHERE transactionId = t.id AND amount < 0), 0) AS outTotal,
    (SELECT categoryId FROM transaction_lines WHERE transactionId = t.id ORDER BY ABS(amount) DESC LIMIT 1) AS categoryId,
    (SELECT walletId FROM transaction_lines WHERE transactionId = t.id AND amount < 0 LIMIT 1) AS fromWalletId,
    (SELECT walletId FROM transaction_lines WHERE transactionId = t.id AND amount > 0 LIMIT 1) AS toWalletId,
    (SELECT COUNT(*) FROM transaction_lines WHERE transactionId = t.id) AS lineCount
"""

@Dao
interface LedgerDao {
    // Wallets
    @Query(
        """SELECT w.*, w.openingBalance + COALESCE((SELECT SUM(l.amount) FROM transaction_lines l
           WHERE l.walletId = w.id AND l.deletedAt IS NULL AND l.date <= :today), 0) AS balance
           FROM wallets w WHERE w.deletedAt IS NULL ORDER BY w.archived, w.sortOrder, w.name COLLATE NOCASE""",
    )
    fun observeBalances(today: LocalDate): Flow<List<WalletBalance>>

    @Query("SELECT * FROM wallets WHERE deletedAt IS NULL AND archived = 0 ORDER BY sortOrder, name COLLATE NOCASE")
    fun observeActiveWallets(): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets WHERE id = :id") suspend fun wallet(id: String): WalletEntity?
    @Query("SELECT * FROM wallets") suspend fun allWallets(): List<WalletEntity>
    @Upsert suspend fun upsertWallet(wallet: WalletEntity)
    @Insert suspend fun insertWallets(items: List<WalletEntity>)
    @Query("DELETE FROM wallets") suspend fun clearWallets()

    @Query(
        """SELECT w.openingBalance + COALESCE((SELECT SUM(l.amount) FROM transaction_lines l
           WHERE l.walletId = w.id AND l.deletedAt IS NULL AND l.date <= :today), 0)
           FROM wallets w WHERE w.id = :walletId""",
    )
    suspend fun balance(walletId: String, today: LocalDate): Long

    @Query("SELECT COUNT(*) FROM transaction_lines WHERE walletId = :walletId AND deletedAt IS NULL")
    suspend fun lineCountForWallet(walletId: String): Int

    /** Wallet of the most recently created money-out line, for preselecting in forms. */
    @Query(
        """SELECT l.walletId FROM transaction_lines l JOIN transactions t ON t.id = l.transactionId
           JOIN wallets w ON w.id = l.walletId
           WHERE l.deletedAt IS NULL AND w.archived = 0 AND w.deletedAt IS NULL
           ORDER BY t.createdAt DESC LIMIT 1""",
    )
    suspend fun lastUsedWalletId(): String?

    /** Category of the newest line whose transaction note equals [note] (case-insensitive) and whose category is of [kind]. */
    @Query(
        """SELECT l.categoryId FROM transaction_lines l
           JOIN transactions t ON t.id = l.transactionId JOIN categories c ON c.id = l.categoryId
           WHERE t.deletedAt IS NULL AND l.deletedAt IS NULL AND t.note = :note COLLATE NOCASE AND c.kind = :kind
           ORDER BY t.date DESC, t.createdAt DESC LIMIT 1""",
    )
    suspend fun lastCategoryForNote(note: String, kind: String): String?

    // Categories
    @Query("SELECT * FROM categories WHERE deletedAt IS NULL ORDER BY kind, sortOrder, name COLLATE NOCASE")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id") suspend fun category(id: String): CategoryEntity?
    @Query("SELECT * FROM categories WHERE systemKey = :key AND deletedAt IS NULL LIMIT 1") suspend fun categoryBySystemKey(key: String): CategoryEntity?
    @Query("SELECT * FROM categories") suspend fun allCategories(): List<CategoryEntity>
    @Upsert suspend fun upsertCategory(category: CategoryEntity)
    @Insert suspend fun insertCategories(items: List<CategoryEntity>)
    @Query("DELETE FROM categories") suspend fun clearCategories()

    /** Most used categories of a kind in the last 90 days, for the quick-add grid. */
    @Query(
        """SELECT c.id FROM categories c LEFT JOIN transaction_lines l
           ON l.categoryId = c.id AND l.deletedAt IS NULL AND l.date >= :since
           WHERE c.deletedAt IS NULL AND c.hidden = 0 AND c.kind = :kind
           GROUP BY c.id ORDER BY COUNT(l.id) DESC, c.sortOrder, c.name""",
    )
    suspend fun categoryIdsByUse(kind: String, since: LocalDate): List<String>

    // Transactions
    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun transaction(id: String): TransactionEntity?
    @Query("SELECT * FROM transactions WHERE id = :id AND deletedAt IS NULL") fun observeTransaction(id: String): Flow<TransactionEntity?>
    @Query("SELECT * FROM transaction_lines WHERE transactionId = :id ORDER BY amount") suspend fun lines(id: String): List<TransactionLineEntity>
    @Query("SELECT * FROM transaction_lines WHERE transactionId = :id ORDER BY amount") fun observeLines(id: String): Flow<List<TransactionLineEntity>>
    @Upsert suspend fun upsertTransaction(tx: TransactionEntity)
    @Insert suspend fun insertLines(lines: List<TransactionLineEntity>)
    @Query("DELETE FROM transaction_lines WHERE transactionId = :id") suspend fun deleteLines(id: String)
    @Query("SELECT * FROM transactions") suspend fun allTransactions(): List<TransactionEntity>
    @Query("SELECT * FROM transaction_lines") suspend fun allLines(): List<TransactionLineEntity>
    @Insert suspend fun insertTransactions(items: List<TransactionEntity>)
    @Query("DELETE FROM transactions") suspend fun clearTransactions()
    @Query("DELETE FROM transaction_lines") suspend fun clearLines()

    @Query("SELECT $ROW_COLUMNS FROM transactions t WHERE t.deletedAt IS NULL AND t.date BETWEEN :from AND :to ORDER BY t.date DESC, t.createdAt DESC")
    fun pagedRows(from: LocalDate, to: LocalDate): PagingSource<Int, TransactionRow>

    @Query(
        """SELECT $ROW_COLUMNS FROM transactions t WHERE t.deletedAt IS NULL
           AND t.id IN (SELECT transactionId FROM transaction_lines WHERE walletId = :walletId)
           ORDER BY t.date DESC, t.createdAt DESC""",
    )
    fun pagedRowsForWallet(walletId: String): PagingSource<Int, TransactionRow>

    @Query(
        """SELECT $ROW_COLUMNS FROM transactions t WHERE t.deletedAt IS NULL AND t.date BETWEEN :from AND :to
           AND t.id IN (SELECT transactionId FROM transaction_lines WHERE categoryId = :categoryId)
           ORDER BY t.date DESC, t.createdAt DESC""",
    )
    fun pagedRowsForCategory(categoryId: String, from: LocalDate, to: LocalDate): PagingSource<Int, TransactionRow>

    @Query("SELECT $ROW_COLUMNS FROM transactions t WHERE t.deletedAt IS NULL AND t.date BETWEEN :from AND :to ORDER BY t.date DESC, t.createdAt DESC LIMIT :limit")
    suspend fun rows(from: LocalDate, to: LocalDate, limit: Int): List<TransactionRow>

    // Summaries (income/expense only; transfers have no category, adjustments are excluded)
    @Query(
        """SELECT substr(l.date, 1, 7) AS month, c.kind AS kind, SUM(l.amount) AS total
           FROM transaction_lines l JOIN categories c ON c.id = l.categoryId
           WHERE l.deletedAt IS NULL AND l.date BETWEEN :from AND :to AND c.kind IN ('EXPENSE', 'INCOME')
           GROUP BY month, c.kind""",
    )
    fun observeMonthTotals(from: LocalDate, to: LocalDate): Flow<List<MonthKindTotal>>

    @Query(
        """SELECT substr(l.date, 1, 7) AS month, c.kind AS kind, SUM(l.amount) AS total
           FROM transaction_lines l JOIN categories c ON c.id = l.categoryId
           WHERE l.deletedAt IS NULL AND l.date BETWEEN :from AND :to AND c.kind IN ('EXPENSE', 'INCOME')
           GROUP BY month, c.kind""",
    )
    suspend fun monthTotals(from: LocalDate, to: LocalDate): List<MonthKindTotal>

    @Query(
        """SELECT l.categoryId AS categoryId, SUM(l.amount) AS total FROM transaction_lines l
           JOIN categories c ON c.id = l.categoryId
           WHERE l.deletedAt IS NULL AND l.date BETWEEN :from AND :to AND c.kind IN ('EXPENSE', 'INCOME')
           GROUP BY l.categoryId""",
    )
    fun observeCategoryTotals(from: LocalDate, to: LocalDate): Flow<List<CategoryTotal>>

    @Query(
        """SELECT substr(l.date, 1, 7) AS month, l.categoryId AS categoryId, SUM(l.amount) AS total
           FROM transaction_lines l JOIN categories c ON c.id = l.categoryId
           WHERE l.deletedAt IS NULL AND l.date BETWEEN :from AND :to AND c.kind IN ('EXPENSE', 'INCOME')
           GROUP BY month, l.categoryId""",
    )
    suspend fun monthCategoryTotals(from: LocalDate, to: LocalDate): List<MonthCategoryTotal>

    @Query(
        """SELECT substr(l.date, 1, 7) AS month, l.categoryId AS categoryId, SUM(l.amount) AS total
           FROM transaction_lines l JOIN categories c ON c.id = l.categoryId
           WHERE l.deletedAt IS NULL AND l.date BETWEEN :from AND :to AND c.kind IN ('EXPENSE', 'INCOME')
           GROUP BY month, l.categoryId""",
    )
    fun observeMonthCategoryTotals(from: LocalDate, to: LocalDate): Flow<List<MonthCategoryTotal>>

    @Query("SELECT COUNT(*) FROM transactions WHERE deletedAt IS NULL AND date BETWEEN :from AND :to")
    suspend fun countInRange(from: LocalDate, to: LocalDate): Int

    /** Transactions with the largest spending in [categoryId] within the range (split lines summed per transaction). */
    @Query(
        """SELECT $ROW_COLUMNS FROM transactions t
           JOIN (SELECT transactionId, SUM(-amount) AS part FROM transaction_lines
                 WHERE categoryId = :categoryId AND deletedAt IS NULL AND date BETWEEN :from AND :to GROUP BY transactionId) x
             ON x.transactionId = t.id
           WHERE t.deletedAt IS NULL ORDER BY x.part DESC, t.date DESC LIMIT :limit""",
    )
    suspend fun topRowsForCategory(categoryId: String, from: LocalDate, to: LocalDate, limit: Int): List<TransactionRow>

    @Query(
        """SELECT l.date AS date, SUM(l.amount) AS net FROM transaction_lines l
           JOIN categories c ON c.id = l.categoryId
           WHERE l.deletedAt IS NULL AND l.date BETWEEN :from AND :to AND c.kind IN ('EXPENSE', 'INCOME')
           GROUP BY l.date""",
    )
    fun observeDayNets(from: LocalDate, to: LocalDate): Flow<List<DayNet>>
}
