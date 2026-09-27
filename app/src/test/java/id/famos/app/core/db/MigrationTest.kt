package id.famos.app.core.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FamosDatabase::class.java)

    @Test fun migrate1To2KeepsData() = runTest {
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO bills (id, name, amount, firstDueDate, intervalMonths, createdAt, updatedAt) " +
                    "VALUES ('b1', 'Listrik', 350000, '2026-01-10', 1, 0, 0)",
            )
            close()
        }
        helper.runMigrationsAndValidate(dbName, 2, true, FamosDatabase.MIGRATION_1_2).close()

        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), FamosDatabase::class.java, dbName)
            .addMigrations(*FamosDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        assertEquals(listOf("Listrik"), db.billDao().all().map { it.name })
        assertEquals(0, db.stockDao().all().size)
        db.close()
    }
}
