package id.famos.app.core.reminder

import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.NotificationLogEntity
import id.famos.app.core.settings.SettingsStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Work done once per daily run besides due items, e.g. the day-1 report reminder. */
fun interface DailyTask {
    suspend fun run(today: LocalDate)
}

fun interface Notifier {
    fun post(items: List<DueItem>, today: LocalDate)
}

class ReminderRunner(
    private val sources: List<ReminderSource>,
    private val db: FamosDatabase,
    private val notifier: Notifier,
    private val settings: SettingsStore,
    private val clock: Clock,
    private val tasks: List<DailyTask> = emptyList(),
) {
    /**
     * Posts today's reminders. Without [force] it only runs when today's run has not happened
     * yet and the notify time has passed (catch-up). The notification log prevents duplicates.
     * Returns the number of notifications posted.
     */
    suspend fun runIfDue(force: Boolean = false): Int = lock.withLock {
        val now = ZonedDateTime.now(clock)
        val today = now.toLocalDate()
        val s = settings.current()
        if (!force) {
            val alreadyRan = s.lastRunDate != null && s.lastRunDate >= today
            if (alreadyRan || now.toLocalTime() < s.notifyTime) return@withLock 0
        }
        val items = sources.flatMap { it.dueItems() }
        val logDao = db.notificationLogDao()
        val fired = logDao.firedOn(today).map { it.refId to it.dueDate }.toSet()
        val selected = ReminderPlanner.select(items, today, fired)
        if (selected.isNotEmpty()) notifier.post(selected, today)
        selected.forEach { logDao.insert(NotificationLogEntity(it.refId, it.dueDate, today)) }
        tasks.forEach { task -> runCatching { task.run(today) } }
        logDao.prune(today.minusDays(60))
        settings.markRun(today, Instant.now(clock))
        selected.size
    }

    suspend fun dashboardItems(): List<DueItem> = sources.flatMap { it.dueItems() }

    companion object {
        /** Process-wide: the alarm receiver, boot receiver and app start may run concurrently. */
        private val lock = Mutex()

        fun nextTrigger(now: ZonedDateTime, notifyTime: LocalTime): ZonedDateTime {
            val candidate = now.toLocalDate().atTime(notifyTime).atZone(now.zone)
            return if (candidate.isAfter(now)) candidate else candidate.plusDays(1)
        }
    }
}
