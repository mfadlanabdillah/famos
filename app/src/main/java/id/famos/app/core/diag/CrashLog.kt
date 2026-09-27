package id.famos.app.core.diag

import java.io.File
import java.time.Instant

/** Stores the last uncaught exception locally so it can be shown in diagnostics. */
class CrashLog(dir: File) {
    private val file = File(dir, "last_crash.txt")

    fun write(error: Throwable) {
        file.writeText("${Instant.now()}\n${error.stackTraceToString()}")
    }

    fun read(): String? = file.takeIf { it.exists() }?.readText()

    fun clear() {
        file.delete()
    }

    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(error) }
            previous?.uncaughtException(thread, error)
        }
    }
}
