package id.famos.app.core.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.famos.app.famosContainer
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Writes a backup zip to the user-chosen folder once a week and keeps the latest [KEEP]. */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = applicationContext.famosContainer
        val settings = container.settings
        val uri = settings.current().autoBackupTreeUri ?: return Result.success()
        return try {
            val tree = DocumentFile.fromTreeUri(applicationContext, Uri.parse(uri))
            if (tree == null || !tree.canWrite()) throw IllegalStateException("Folder backup tidak bisa diakses")
            val name = fileName(LocalDate.now(container.clock))
            tree.findFile(name)?.delete()
            val file = tree.createFile("application/zip", name) ?: throw IllegalStateException("Gagal membuat file backup")
            val out = applicationContext.contentResolver.openOutputStream(file.uri) ?: throw IllegalStateException("Gagal menulis file backup")
            out.use { container.backup.export(it) }
            tree.listFiles()
                .filter { it.name?.startsWith(PREFIX) == true }
                .sortedByDescending { it.name }
                .drop(KEEP)
                .forEach { it.delete() }
            settings.recordAutoBackup(Instant.now(container.clock), null)
            Result.success()
        } catch (e: Exception) {
            settings.recordAutoBackup(null, e.message ?: "Backup otomatis gagal")
            Result.success()
        }
    }

    companion object {
        private const val NAME = "auto-backup"
        private const val PREFIX = "famos-backup-"
        private const val KEEP = 4

        fun fileName(date: LocalDate) = "$PREFIX$date.zip"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runNow(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork("$NAME-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<AutoBackupWorker>().build())
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
