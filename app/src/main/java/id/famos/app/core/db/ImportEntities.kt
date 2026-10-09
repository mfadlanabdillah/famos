package id.famos.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import id.famos.app.core.domain.Direction
import kotlinx.coroutines.flow.Flow
import java.time.Instant

enum class ImportStatus { PENDING, SAVED, DISCARDED, EXPIRED }

/**
 * A payment notification waiting for review. Device-local: never synced and never part of a backup.
 * [rawText] is kept only while the item is pending.
 */
@Entity(
    tableName = "import_queue",
    indices = [Index(value = ["fingerprint"], unique = true), Index(value = ["status"])],
)
data class ImportItemEntity(
    @PrimaryKey val id: String,
    val fingerprint: String,
    val packageName: String,
    val postedAt: Instant,
    val amount: Long,
    val direction: Direction,
    val counterparty: String? = null,
    val walletId: String? = null,
    val categoryId: String? = null,
    /** Shared by the outgoing and incoming item of one transfer. */
    val pairId: String? = null,
    val status: ImportStatus = ImportStatus.PENDING,
    val rawText: String? = null,
    val transactionId: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** Raw text of a notification from an enabled app that could not be read; at most [KEEP] newest rows. */
@Entity(tableName = "unparsed_samples")
data class UnparsedSampleEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val postedAt: Instant,
    val rawText: String,
    val reason: String,
) {
    companion object {
        const val KEEP = 50
    }
}

@Dao
interface ImportDao {
    /** Returns -1 when an item with the same fingerprint already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(item: ImportItemEntity): Long
    @Update suspend fun update(item: ImportItemEntity)

    @Query("SELECT * FROM import_queue WHERE status = 'PENDING' ORDER BY postedAt DESC") fun observePending(): Flow<List<ImportItemEntity>>
    @Query("SELECT COUNT(*) FROM import_queue WHERE status = 'PENDING'") fun observePendingCount(): Flow<Int>
    @Query("SELECT * FROM import_queue WHERE status = 'PENDING' ORDER BY postedAt") suspend fun pending(): List<ImportItemEntity>
    @Query("SELECT * FROM import_queue WHERE id = :id") suspend fun item(id: String): ImportItemEntity?
    @Query("SELECT * FROM import_queue WHERE pairId = :pairId AND status = 'PENDING'") suspend fun byPair(pairId: String): List<ImportItemEntity>

    /** Marks pending items finished and drops their raw text. */
    @Query("UPDATE import_queue SET status = :status, transactionId = :txId, rawText = NULL, updatedAt = :now WHERE id IN (:ids) AND status = 'PENDING'")
    suspend fun finish(ids: List<String>, status: ImportStatus, txId: String?, now: Instant): Int

    @Query("DELETE FROM import_queue WHERE status != 'PENDING' AND updatedAt < :cutoff") suspend fun deleteFinishedBefore(cutoff: Instant): Int
    @Query("UPDATE import_queue SET status = 'EXPIRED', rawText = NULL, updatedAt = :now WHERE status = 'PENDING' AND postedAt < :cutoff")
    suspend fun expirePendingBefore(cutoff: Instant, now: Instant): Int

    @Insert suspend fun insertSample(sample: UnparsedSampleEntity)
    @Query("DELETE FROM unparsed_samples WHERE id NOT IN (SELECT id FROM unparsed_samples ORDER BY postedAt DESC LIMIT :keep)")
    suspend fun trimSamples(keep: Int)
    @Query("SELECT * FROM unparsed_samples ORDER BY postedAt DESC") fun observeSamples(): Flow<List<UnparsedSampleEntity>>
    @Query("DELETE FROM unparsed_samples") suspend fun clearSamples()
}
