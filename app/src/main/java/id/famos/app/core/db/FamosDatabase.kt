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
    version = 2,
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

        val MIGRATIONS = arrayOf(MIGRATION_1_2)

        // Add an explicit Migration for every schema version increase.
        // Never use fallbackToDestructiveMigration: it deletes user data.
        fun build(context: Context): FamosDatabase =
            Room.databaseBuilder(context, FamosDatabase::class.java, NAME).addMigrations(*MIGRATIONS).build()
    }
}
