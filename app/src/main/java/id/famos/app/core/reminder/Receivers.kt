package id.famos.app.core.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.famos.app.famosContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

/** Fired by the daily alarm. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = context.famosContainer
        runAsync {
            try {
                container.reminderRunner.runIfDue(force = true)
            } finally {
                container.alarmScheduler.scheduleNext()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "id.famos.app.action.REMINDER_FIRE"
    }
}

/** Boot, app update, clock/timezone change, exact-alarm permission change: catch up and reschedule. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = context.famosContainer
        runAsync {
            try {
                container.reminderRunner.runIfDue()
            } finally {
                container.alarmScheduler.scheduleNext()
            }
        }
    }
}
