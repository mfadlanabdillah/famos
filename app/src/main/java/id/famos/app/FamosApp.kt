package id.famos.app

import android.app.Application
import android.content.Context
import id.famos.app.core.di.AppContainer
import id.famos.app.core.reminder.ReminderSafetyWorker
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

open class FamosApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.crashLog.install()
        // Household membership must be known before the first write so changes are not missed.
        runBlocking { container.sync.load() }
        container.sync.start(container.appScope)
        container.notifier.ensureChannel()
        ReminderSafetyWorker.enqueue(this)
        container.appScope.launch {
            container.reminderRunner.runIfDue()
            container.alarmScheduler.scheduleNext()
        }
    }
}

val Context.famosContainer: AppContainer get() = (applicationContext as FamosApp).container
