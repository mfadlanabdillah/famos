package id.famos.app.core.reminder

import id.famos.app.core.data.ReportRepository
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.NotificationLogEntity
import java.time.LocalDate
import java.time.YearMonth

/**
 * Tells on the 1st that last month's report is ready. Missed runs catch up within the first
 * [CATCH_UP_DAYS] days; the notification log keeps it to once per month per phone.
 */
class MonthlyReportReminder(
    private val db: FamosDatabase,
    private val reports: ReportRepository,
    private val post: (YearMonth) -> Unit,
) : DailyTask {
    override suspend fun run(today: LocalDate) {
        if (today.dayOfMonth > CATCH_UP_DAYS) return
        val month = YearMonth.from(today).minusMonths(1)
        val refId = "report-$month"
        val due = today.withDayOfMonth(1)
        val log = db.notificationLogDao()
        if (log.count(refId, due) > 0 || !reports.hasTransactions(month)) return
        post(month)
        log.insert(NotificationLogEntity(refId, due, today))
    }

    companion object {
        const val CATCH_UP_DAYS = 7
    }
}
