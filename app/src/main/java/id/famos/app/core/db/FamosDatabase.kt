package id.famos.app.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [AssetEntity::class, BillEntity::class, RecordEntity::class, NotificationLogEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class FamosDatabase : RoomDatabase() {
    abstract fun assetDao(): AssetDao
    abstract fun billDao(): BillDao
    abstract fun recordDao(): RecordDao
    abstract fun notificationLogDao(): NotificationLogDao

    companion object {
        const val NAME = "famos.db"

        // Add explicit Migration objects here when the schema version increases.
        // Never use fallbackToDestructiveMigration: it deletes user data.
        fun build(context: Context): FamosDatabase =
            Room.databaseBuilder(context, FamosDatabase::class.java, NAME).build()
    }
}
