package id.famos.app.testutil

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.famos.app.core.db.AssetEntity
import id.famos.app.core.db.BillEntity
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.domain.AssetType
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

val JAKARTA: ZoneId = ZoneId.of("Asia/Jakarta")

fun fixedClock(date: LocalDate, hour: Int = 9, minute: Int = 0): Clock =
    Clock.fixed(ZonedDateTime.of(date.atTime(hour, minute), JAKARTA).toInstant(), JAKARTA)

fun inMemoryDb(): FamosDatabase = Room.inMemoryDatabaseBuilder(
    ApplicationProvider.getApplicationContext(),
    FamosDatabase::class.java,
).allowMainThreadQueries().addCallback(FamosDatabase.SEED_CALLBACK).build()

private val T0: Instant = Instant.parse("2026-01-01T00:00:00Z")

fun bill(
    name: String = "Listrik",
    amount: Long = 350_000,
    firstDueDate: LocalDate = LocalDate.of(2026, 1, 10),
    intervalMonths: Int = 1,
) = BillEntity(name = name, amount = amount, firstDueDate = firstDueDate, intervalMonths = intervalMonths, createdAt = T0, updatedAt = T0)

fun asset(
    name: String = "Motor",
    type: AssetType = AssetType.VEHICLE,
    lastServiceDate: LocalDate = LocalDate.of(2026, 3, 1),
    intervalMonths: Int = 6,
    currentKm: Int? = null,
    lastServiceKm: Int? = null,
    intervalKm: Int? = null,
) = AssetEntity(
    name = name, type = type, lastServiceDate = lastServiceDate, intervalMonths = intervalMonths,
    currentKm = currentKm, lastServiceKm = lastServiceKm, intervalKm = intervalKm, createdAt = T0, updatedAt = T0,
)

fun stockItem(
    name: String = "Gas 3 kg",
    estimateDays: Int = 14,
    lastRefillDate: LocalDate = LocalDate.of(2026, 4, 20),
) = id.famos.app.core.db.StockItemEntity(
    name = name, icon = "🔥", estimateDays = estimateDays, lastRefillDate = lastRefillDate, createdAt = T0, updatedAt = T0,
)
