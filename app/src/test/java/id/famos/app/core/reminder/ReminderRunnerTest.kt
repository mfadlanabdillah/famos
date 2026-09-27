package id.famos.app.core.reminder

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import id.famos.app.core.data.BillRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.settings.SettingsStore
import id.famos.app.testutil.JAKARTA
import id.famos.app.testutil.bill
import id.famos.app.testutil.fixedClock
import id.famos.app.testutil.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class ReminderRunnerTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var db: FamosDatabase
    private val today = LocalDate.of(2026, 5, 1)
    private val posted = mutableListOf<DueItem>()
    private val notifier = Notifier { items, _ -> posted += items }

    @Before fun setUp() { db = inMemoryDb() }
    @After fun tearDown() = db.close()

    private fun TestScope.runner(clock: Clock): Pair<ReminderRunner, SettingsStore> {
        val store = SettingsStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.newFile("s.preferences_pb").also { it.delete() } })
        val bills = BillRepository(db, clock)
        return ReminderRunner(listOf(BillReminderSource(db, bills)), db, notifier, store, clock) to store
    }

    @Test fun beforeNotifyTimeDoesNothing() = runTest {
        val clock = fixedClock(today, hour = 7, minute = 59)
        BillRepository(db, clock).save(bill(firstDueDate = today.plusDays(3)))
        val (runner, store) = runner(clock)
        assertEquals(0, runner.runIfDue())
        assertEquals(null, store.settings.first().lastRunDate)
    }

    @Test fun afterNotifyTimePostsOnceADay() = runTest {
        val clock = fixedClock(today, hour = 8, minute = 1)
        BillRepository(db, clock).save(bill(firstDueDate = today.plusDays(3)))
        BillRepository(db, clock).save(bill(name = "IPL", firstDueDate = today.plusDays(2)))
        val (runner, store) = runner(clock)
        assertEquals(1, runner.runIfDue())
        assertEquals(today, store.settings.first().lastRunDate)
        assertEquals(0, runner.runIfDue())
        assertEquals(0, runner.runIfDue(force = true))
        assertEquals(listOf("Listrik"), posted.map { it.title })
    }

    @Test fun nextTriggerRollsToTomorrow() {
        val t = LocalTime.of(8, 0)
        val before = ZonedDateTime.of(today.atTime(7, 0), JAKARTA)
        val after = ZonedDateTime.of(today.atTime(8, 0), JAKARTA)
        assertEquals(ZonedDateTime.of(today.atTime(8, 0), JAKARTA), ReminderRunner.nextTrigger(before, t))
        assertEquals(ZonedDateTime.of(today.plusDays(1).atTime(8, 0), JAKARTA), ReminderRunner.nextTrigger(after, t))
    }
}
