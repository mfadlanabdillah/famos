package id.famos.app.core.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.famos.app.famosContainer
import java.util.concurrent.TimeUnit

/** Safety net: if the alarm was lost, catch up and reschedule once a day. */
class ReminderSafetyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = applicationContext.famosContainer
        container.reminderRunner.runIfDue()
        container.alarmScheduler.scheduleNext()
        return Result.success()
    }

    companion object {
        private const val NAME = "reminder-safety"

        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderSafetyWorker>(24, TimeUnit.HOURS, 6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
