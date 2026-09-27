package id.famos.app.core.reminder

/** Anything that can become due. New modules (shopping, stock) add an implementation. */
fun interface ReminderSource {
    suspend fun dueItems(): List<DueItem>
}
