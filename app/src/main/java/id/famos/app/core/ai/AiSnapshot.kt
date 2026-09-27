package id.famos.app.core.ai

import kotlinx.serialization.Serializable

/** Data sent to the AI. Deliberately excludes photos, account numbers, plates and notes. */
@Serializable
data class AiSnapshot(
    val today: String,
    val bills: List<BillSnap>,
    val assets: List<AssetSnap>,
    val stock: List<StockSnap>,
    val monthlyTotals: List<MonthTotal>,
)

@Serializable
data class BillSnap(
    val name: String,
    val amount: Long,
    val intervalMonths: Int,
    val nextDue: String,
    val payments: List<PaymentSnap>,
)

@Serializable
data class PaymentSnap(val date: String, val periodDue: String, val amount: Long?, val daysLate: Long)

@Serializable
data class AssetSnap(
    val name: String,
    val type: String,
    val intervalMonths: Int,
    val intervalKm: Int?,
    val currentKm: Int?,
    val nextService: String,
    val services: List<ServiceSnap>,
)

@Serializable
data class ServiceSnap(val date: String, val amount: Long?, val km: Int?)

@Serializable
data class StockSnap(
    val name: String,
    val estimateDays: Int,
    val intervalDays: Int,
    val intervalFromHistory: Boolean,
    val estimatedEmpty: String,
    val refills: List<RefillSnap>,
)

@Serializable
data class RefillSnap(val date: String, val amount: Long?)

@Serializable
data class MonthTotal(val month: String, val bills: Long, val services: Long, val stock: Long)
