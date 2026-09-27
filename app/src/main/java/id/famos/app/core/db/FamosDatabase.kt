package id.famos.app.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [AssetEntity::class, BillEntity::class, RecordEntity::class, NotificationLogEntity::class, StockItemEntity::class],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class FamosDatabase : RoomDatabase() {
    abstract fun assetDao(): AssetDao
    abstract fun billDao(): BillDao
    abstract fun recordDao(): RecordDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun stockDao(): StockDao

    companion object {
        const val NAME = "famos.db"

        /** v2: consumable stock items. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `stock_items` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`icon` TEXT NOT NULL, `estimateDays` INTEGER NOT NULL, `lastRefillDate` TEXT NOT NULL, " +
                        "`snoozedUntil` TEXT, `note` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`deletedAt` INTEGER, PRIMARY KEY(`id`))",
                )
            }
        }

        /** v3: household sync metadata. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf("assets", "bills", "stock_items", "records").forEach { table ->
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `updatedBy` TEXT")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `updatedByName` TEXT")
                }
                db.execSQL("ALTER TABLE `records` ADD COLUMN `hasPhoto` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `records` ADD COLUMN `photoOwnerName` TEXT")
                db.execSQL("UPDATE `records` SET `hasPhoto` = 1 WHERE `photoPath` IS NOT NULL")
            }
        }

        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

        // Add an explicit Migration for every schema version increase.
        // Never use fallbackToDestructiveMigration: it deletes user data.
        fun build(context: Context): FamosDatabase =
            Room.databaseBuilder(context, FamosDatabase::class.java, NAME).addMigrations(*MIGRATIONS).build()
    }
}
