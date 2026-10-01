package id.famos.app.core.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import id.famos.app.core.domain.AssetType
import id.famos.app.core.domain.RefType
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Serializable
@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val type: AssetType,
    val plate: String? = null,
    @Contextual val lastServiceDate: LocalDate,
    val intervalMonths: Int,
    val currentKm: Int? = null,
    val lastServiceKm: Int? = null,
    val intervalKm: Int? = null,
    val note: String? = null,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
)

@Serializable
@Entity(tableName = "bills")
data class BillEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val amount: Long,
    @Contextual val firstDueDate: LocalDate,
    val intervalMonths: Int,
    val accountRef: String? = null,
    val penaltyNote: String? = null,
    val note: String? = null,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
)

@Serializable
@Entity(tableName = "records", indices = [Index("refId"), Index("transactionId")])
data class RecordEntity(
    @PrimaryKey val id: String = newId(),
    val refType: RefType,
    val refId: String,
    @Contextual val periodDueDate: LocalDate,
    @Contextual val doneAt: LocalDate,
    val amount: Long? = null,
    val km: Int? = null,
    val note: String? = null,
    val photoPath: String? = null,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
    @ColumnInfo(defaultValue = "0") val hasPhoto: Boolean = false,
    val photoOwnerName: String? = null,
    val transactionId: String? = null,
)

@Serializable
@Entity(tableName = "stock_items")
data class StockItemEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val icon: String,
    val estimateDays: Int,
    @Contextual val lastRefillDate: LocalDate,
    @Contextual val snoozedUntil: LocalDate? = null,
    val note: String? = null,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
)

@Entity(
    tableName = "notification_log",
    primaryKeys = ["refId", "dueDate", "firedOn"],
)
data class NotificationLogEntity(
    val refId: String,
    val dueDate: LocalDate,
    val firedOn: LocalDate,
)
