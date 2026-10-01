package id.famos.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * Outcome of a month's talk, one per month ([id] = "YYYY-MM"). [ai] holds the whole saved AI
 * suggestion as JSON so concurrent requests on two phones resolve to one complete result.
 */
@Serializable
@Entity(tableName = "month_reviews")
data class MonthReviewEntity(
    @PrimaryKey val id: String,
    @Contextual val discussedAt: Instant? = null,
    val discussedBy: String? = null,
    val ai: String? = null,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
)

/** A decision written in the report of [month]; checked ([achieved]) in the next month's report. */
@Serializable
@Entity(tableName = "month_notes", indices = [Index(value = ["month"])])
data class MonthNoteEntity(
    @PrimaryKey val id: String,
    val month: String,
    val text: String,
    val achieved: Boolean? = null,
    val authorName: String? = null,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
)

@Dao
interface ReportDao {
    @Query("SELECT * FROM month_reviews WHERE id = :id AND deletedAt IS NULL") fun observeReview(id: String): Flow<MonthReviewEntity?>
    @Query("SELECT * FROM month_reviews WHERE id = :id") suspend fun review(id: String): MonthReviewEntity?
    @Upsert suspend fun upsertReview(review: MonthReviewEntity)
    @Query("SELECT * FROM month_reviews") suspend fun allReviews(): List<MonthReviewEntity>
    @Insert suspend fun insertReviews(items: List<MonthReviewEntity>)
    @Query("DELETE FROM month_reviews") suspend fun clearReviews()

    @Query("SELECT * FROM month_notes WHERE month = :month AND deletedAt IS NULL ORDER BY createdAt")
    fun observeNotes(month: String): Flow<List<MonthNoteEntity>>
    @Query("SELECT * FROM month_notes WHERE id = :id") suspend fun note(id: String): MonthNoteEntity?
    @Upsert suspend fun upsertNote(note: MonthNoteEntity)
    @Query("SELECT * FROM month_notes") suspend fun allNotes(): List<MonthNoteEntity>
    @Insert suspend fun insertNotes(items: List<MonthNoteEntity>)
    @Query("DELETE FROM month_notes") suspend fun clearNotes()
}
