package id.famos.app.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * A budget version: from [fromMonth] ("YYYY-MM") on (or only that month when [onlyThisMonth]).
 * [amount] 0 removes the budget from that month.
 */
@Serializable
@Entity(tableName = "budget_limits", indices = [Index(value = ["categoryId", "fromMonth"])])
data class BudgetLimitEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val amount: Long,
    val fromMonth: String,
    val onlyThisMonth: Boolean = false,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
) {
    companion object {
        fun idFor(categoryId: String, month: String, onlyThisMonth: Boolean) = "bl-$categoryId-$month-" + if (onlyThisMonth) "o" else "d"
    }
}

/** Device-local record that a threshold notification was shown, so it is not repeated. */
@Entity(tableName = "budget_alerts", primaryKeys = ["month", "categoryId", "threshold"])
data class BudgetAlertEntity(val month: String, val categoryId: String, val threshold: Int)

data class CategoryLimit(val categoryId: String, val amount: Long)

private const val ACTIVE_LIMITS = """
    SELECT c.id AS categoryId, COALESCE(
        (SELECT b.amount FROM budget_limits b WHERE b.categoryId = c.id AND b.onlyThisMonth = 1
            AND b.fromMonth = :month AND b.deletedAt IS NULL LIMIT 1),
        (SELECT b.amount FROM budget_limits b WHERE b.categoryId = c.id AND b.onlyThisMonth = 0
            AND b.fromMonth <= :month AND b.deletedAt IS NULL ORDER BY b.fromMonth DESC LIMIT 1),
        0) AS amount
    FROM categories c WHERE c.kind = 'EXPENSE' AND c.deletedAt IS NULL AND amount > 0
"""

@Dao
interface BudgetDao {
    @Query(ACTIVE_LIMITS) fun observeLimits(month: String): Flow<List<CategoryLimit>>
    @Query(ACTIVE_LIMITS) suspend fun limits(month: String): List<CategoryLimit>

    @Query("SELECT * FROM budget_limits WHERE id = :id") suspend fun get(id: String): BudgetLimitEntity?
    @Upsert suspend fun upsert(limit: BudgetLimitEntity)
    @Query("SELECT * FROM budget_limits") suspend fun all(): List<BudgetLimitEntity>
    @Insert suspend fun insertAll(items: List<BudgetLimitEntity>)
    @Query("DELETE FROM budget_limits") suspend fun clear()

    @Query("SELECT * FROM budget_alerts WHERE month = :month") suspend fun alerts(month: String): List<BudgetAlertEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAlert(alert: BudgetAlertEntity)
    @Query("DELETE FROM budget_alerts WHERE month = :month AND categoryId = :categoryId AND threshold = :threshold")
    suspend fun deleteAlert(month: String, categoryId: String, threshold: Int)
}
