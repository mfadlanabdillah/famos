package id.famos.app.core.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import id.famos.app.core.settings.SettingsStore
import java.time.Clock
import java.time.ZonedDateTime

class DailyAlarmScheduler(
    private val context: Context,
    private val settings: SettingsStore,
    private val clock: Clock,
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    suspend fun scheduleNext() {
        val trigger = ReminderRunner.nextTrigger(ZonedDateTime.now(clock), settings.current().notifyTime)
        val millis = trigger.toInstant().toEpochMilli()
        val pending = PendingIntent.getBroadcast(
            context, REQUEST_CODE,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (canExact()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        }
        settings.setNextRun(trigger.toInstant())
    }

    private companion object {
        const val REQUEST_CODE = 1001
    }
}
