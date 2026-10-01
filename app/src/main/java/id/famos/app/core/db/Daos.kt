package id.famos.app.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface AssetDao {
    @Query("SELECT * FROM assets WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<AssetEntity>>

    @Query("SELECT * FROM assets WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    suspend fun active(): List<AssetEntity>

    @Query("SELECT * FROM assets WHERE id = :id AND deletedAt IS NULL")
    fun observe(id: String): Flow<AssetEntity?>

    @Query("SELECT * FROM assets WHERE id = :id")
    suspend fun get(id: String): AssetEntity?

    @Upsert suspend fun upsert(asset: AssetEntity)

    @Query("SELECT * FROM assets") suspend fun all(): List<AssetEntity>
    @Insert suspend fun insertAll(items: List<AssetEntity>)
    @Query("DELETE FROM assets") suspend fun clear()
}

@Dao
interface BillDao {
    @Query("SELECT * FROM bills WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    suspend fun active(): List<BillEntity>

    @Query("SELECT * FROM bills WHERE id = :id AND deletedAt IS NULL")
    fun observe(id: String): Flow<BillEntity?>

    @Query("SELECT * FROM bills WHERE id = :id")
    suspend fun get(id: String): BillEntity?

    @Upsert suspend fun upsert(bill: BillEntity)

    @Query("SELECT * FROM bills") suspend fun all(): List<BillEntity>
    @Insert suspend fun insertAll(items: List<BillEntity>)
    @Query("DELETE FROM bills") suspend fun clear()
}

@Dao
interface RecordDao {
    @Query("SELECT * FROM records WHERE refId = :refId AND deletedAt IS NULL ORDER BY doneAt DESC, createdAt DESC")
    fun observeFor(refId: String): Flow<List<RecordEntity>>

    @Query("SELECT periodDueDate FROM records WHERE refId = :refId AND deletedAt IS NULL")
    suspend fun paidPeriods(refId: String): List<LocalDate>

    @Query("SELECT * FROM records WHERE deletedAt IS NULL")
    fun observeActive(): Flow<List<RecordEntity>>

    @Query("SELECT doneAt FROM records WHERE refId = :refId AND deletedAt IS NULL")
    suspend fun doneDates(refId: String): List<LocalDate>

    @Query("SELECT * FROM records WHERE refId = :refId AND deletedAt IS NULL")
    suspend fun activeFor(refId: String): List<RecordEntity>

    @Query("SELECT * FROM records WHERE transactionId = :transactionId AND deletedAt IS NULL LIMIT 1")
    suspend fun byTransaction(transactionId: String): RecordEntity?

    @Query("SELECT * FROM records WHERE id = :id")
    suspend fun get(id: String): RecordEntity?

    @Upsert suspend fun upsert(record: RecordEntity)

    @Query("SELECT * FROM records") suspend fun all(): List<RecordEntity>
    @Insert suspend fun insertAll(items: List<RecordEntity>)
    @Query("DELETE FROM records") suspend fun clear()
}

@Dao
interface StockDao {
    @Query("SELECT * FROM stock_items WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<StockItemEntity>>

    @Query("SELECT * FROM stock_items WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    suspend fun active(): List<StockItemEntity>

    @Query("SELECT * FROM stock_items WHERE id = :id AND deletedAt IS NULL")
    fun observe(id: String): Flow<StockItemEntity?>

    @Query("SELECT * FROM stock_items WHERE id = :id")
    suspend fun get(id: String): StockItemEntity?

    @Upsert suspend fun upsert(item: StockItemEntity)

    @Query("SELECT * FROM stock_items") suspend fun all(): List<StockItemEntity>
    @Insert suspend fun insertAll(items: List<StockItemEntity>)
    @Query("DELETE FROM stock_items") suspend fun clear()
}

@Dao
interface NotificationLogDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entry: NotificationLogEntity)

    @Query("SELECT * FROM notification_log WHERE firedOn = :day")
    suspend fun firedOn(day: LocalDate): List<NotificationLogEntity>

    @Query("SELECT COUNT(*) FROM notification_log WHERE refId = :refId AND dueDate = :dueDate")
    suspend fun count(refId: String, dueDate: LocalDate): Int

    @Query("DELETE FROM notification_log WHERE firedOn < :before")
    suspend fun prune(before: LocalDate)
}
