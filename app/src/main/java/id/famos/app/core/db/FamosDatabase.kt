package id.famos.app.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AssetEntity::class, BillEntity::class, RecordEntity::class, NotificationLogEntity::class, StockItemEntity::class,
        WalletEntity::class, CategoryEntity::class, TransactionEntity::class, TransactionLineEntity::class,
        BudgetLimitEntity::class, BudgetAlertEntity::class,
        MonthReviewEntity::class, MonthNoteEntity::class,
        ImportItemEntity::class, UnparsedSampleEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class FamosDatabase : RoomDatabase() {
    abstract fun assetDao(): AssetDao
    abstract fun billDao(): BillDao
    abstract fun recordDao(): RecordDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun stockDao(): StockDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun budgetDao(): BudgetDao
    abstract fun reportDao(): ReportDao
    abstract fun importDao(): ImportDao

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

        /** v4: finance ledger (wallets, categories, transactions, lines) + record links, seed and backfill. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `records` ADD COLUMN `transactionId` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_records_transactionId` ON `records` (`transactionId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `wallets` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                        "`icon` TEXT NOT NULL, `openingBalance` INTEGER NOT NULL, `openingDate` TEXT NOT NULL, `archived` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, " +
                        "`updatedBy` TEXT, `updatedByName` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `categories` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`icon` TEXT NOT NULL, `systemKey` TEXT, `hidden` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, `updatedBy` TEXT, " +
                        "`updatedByName` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `transactions` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                        "`note` TEXT, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`deletedAt` INTEGER, `updatedBy` TEXT, `updatedByName` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_date` ON `transactions` (`date`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `transaction_lines` (`id` TEXT NOT NULL, `transactionId` TEXT NOT NULL, " +
                        "`walletId` TEXT NOT NULL, `categoryId` TEXT, `amount` INTEGER NOT NULL, `memo` TEXT, `date` TEXT NOT NULL, " +
                        "`deletedAt` INTEGER, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_lines_walletId` ON `transaction_lines` (`walletId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_lines_categoryId_date` ON `transaction_lines` (`categoryId`, `date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_lines_date` ON `transaction_lines` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_lines_transactionId` ON `transaction_lines` (`transactionId`)")
                LedgerSeed.apply(db)
                LedgerSeed.backfillRecords(db)
            }
        }

        /** v5: budget versions (synced) and device-local alert marks. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `budget_limits` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `amount` INTEGER NOT NULL, " +
                        "`fromMonth` TEXT NOT NULL, `onlyThisMonth` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`deletedAt` INTEGER, `updatedBy` TEXT, `updatedByName` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budget_limits_categoryId_fromMonth` ON `budget_limits` (`categoryId`, `fromMonth`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `budget_alerts` (`month` TEXT NOT NULL, `categoryId` TEXT NOT NULL, " +
                        "`threshold` INTEGER NOT NULL, PRIMARY KEY(`month`, `categoryId`, `threshold`))",
                )
            }
        }

        /** v6: monthly report reviews and notes (synced). */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `month_reviews` (`id` TEXT NOT NULL, `discussedAt` INTEGER, `discussedBy` TEXT, `ai` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, `updatedBy` TEXT, `updatedByName` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `month_notes` (`id` TEXT NOT NULL, `month` TEXT NOT NULL, `text` TEXT NOT NULL, `achieved` INTEGER, " +
                        "`authorName` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, `updatedBy` TEXT, " +
                        "`updatedByName` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_month_notes_month` ON `month_notes` (`month`)")
            }
        }

        /** v7: device-local notification import queue and unreadable-notification samples. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `import_queue` (`id` TEXT NOT NULL, `fingerprint` TEXT NOT NULL, `packageName` TEXT NOT NULL, " +
                        "`postedAt` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `direction` TEXT NOT NULL, `counterparty` TEXT, `walletId` TEXT, " +
                        "`categoryId` TEXT, `pairId` TEXT, `status` TEXT NOT NULL, `rawText` TEXT, `transactionId` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_import_queue_fingerprint` ON `import_queue` (`fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_queue_status` ON `import_queue` (`status`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `unparsed_samples` (`id` TEXT NOT NULL, `packageName` TEXT NOT NULL, `postedAt` INTEGER NOT NULL, " +
                        "`rawText` TEXT NOT NULL, `reason` TEXT NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        /** Seeds the default wallet and categories on a fresh install. */
        val SEED_CALLBACK = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = LedgerSeed.apply(db)
        }

        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)

        // Add an explicit Migration for every schema version increase.
        // Never use fallbackToDestructiveMigration: it deletes user data.
        fun build(context: Context): FamosDatabase =
            Room.databaseBuilder(context, FamosDatabase::class.java, NAME).addMigrations(*MIGRATIONS).addCallback(SEED_CALLBACK).build()
    }
}
