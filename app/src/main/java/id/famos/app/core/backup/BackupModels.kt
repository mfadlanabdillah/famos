package id.famos.app.core.backup

import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.BillEntity
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.db.StockItemEntity
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.BudgetLimitEntity
import id.famos.app.core.db.TransactionEntity
import id.famos.app.core.db.TransactionLineEntity
import id.famos.app.core.db.WalletEntity
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.contextual
import java.time.Instant
import java.time.LocalDate

@Serializable
data class BackupManifest(
    val schemaVersion: Int,
    val appVersion: String,
    val exportedAt: String,
    val assets: Int,
    val bills: Int,
    val records: Int,
    val stockItems: Int = 0,
    val wallets: Int = 0,
    val transactions: Int = 0,
)

@Serializable
data class BackupData(
    val assets: List<AssetEntity>,
    val bills: List<BillEntity>,
    val records: List<RecordEntity>,
    val stockItems: List<StockItemEntity> = emptyList(),
    val wallets: List<WalletEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val transactionLines: List<TransactionLineEntity> = emptyList(),
    val budgetLimits: List<BudgetLimitEntity> = emptyList(),
    val monthReviews: List<id.famos.app.core.db.MonthReviewEntity> = emptyList(),
    val monthNotes: List<id.famos.app.core.db.MonthNoteEntity> = emptyList(),
)

private object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

private object InstantSerializer : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("Instant", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): Instant = Instant.parse(decoder.decodeString())
}

val BackupJson = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
    serializersModule = SerializersModule {
        contextual(LocalDateSerializer)
        contextual(InstantSerializer)
    }
}

class BackupException(message: String) : Exception(message)
