package id.famos.app.core.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.domain.TxSource
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

@Serializable
@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val type: WalletType,
    val icon: String,
    val openingBalance: Long = 0,
    @Contextual val openingDate: LocalDate,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
)

@Serializable
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val kind: CategoryKind,
    val icon: String,
    val systemKey: String? = null,
    val hidden: Boolean = false,
    val sortOrder: Int = 0,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
)

/** Journal header. Its lines live in [TransactionLineEntity]. */
@Serializable
@Entity(tableName = "transactions", indices = [Index("date")])
data class TransactionEntity(
    @PrimaryKey val id: String = newId(),
    val type: TxType,
    @Contextual val date: LocalDate,
    val note: String? = null,
    val source: TxSource = TxSource.MANUAL,
    @Contextual val createdAt: Instant,
    @Contextual val updatedAt: Instant,
    @Contextual val deletedAt: Instant? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
)

/** Journal line: signed rupiah (negative = money out). Date and deletedAt mirror the header for fast aggregates. */
@Serializable
@Entity(
    tableName = "transaction_lines",
    indices = [Index("walletId"), Index(value = ["categoryId", "date"]), Index("date"), Index("transactionId")],
)
data class TransactionLineEntity(
    @PrimaryKey val id: String = newId(),
    val transactionId: String,
    val walletId: String,
    val categoryId: String? = null,
    val amount: Long,
    val memo: String? = null,
    @Contextual val date: LocalDate,
    @Contextual val deletedAt: Instant? = null,
)

data class WalletBalance(@Embedded val wallet: WalletEntity, val balance: Long)

data class MonthKindTotal(val month: String, val kind: CategoryKind, val total: Long)

data class CategoryTotal(val categoryId: String, val total: Long)

data class MonthCategoryTotal(val month: String, val categoryId: String, val total: Long)

data class DayNet(val date: LocalDate, val net: Long)

/** One row in the transaction list, with totals computed by SQL. */
data class TransactionRow(
    @Embedded val tx: TransactionEntity,
    val inTotal: Long,
    val outTotal: Long,
    val categoryId: String?,
    val fromWalletId: String?,
    val toWalletId: String?,
    val lineCount: Int,
)
