package id.famos.app.core.backup

import androidx.room.withTransaction
import id.famos.app.core.db.FamosDatabase
import id.famos.app.core.db.LedgerSeed
import id.famos.app.core.photo.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupManager(
    private val db: FamosDatabase,
    private val photos: PhotoStore,
    private val clock: Clock,
    private val appVersion: String,
    private val snapshotDir: File,
) {
    suspend fun export(out: OutputStream) = withContext(Dispatchers.IO) {
        val ledger = db.ledgerDao()
        val data = BackupData(
            db.assetDao().all(), db.billDao().all(), db.recordDao().all(), db.stockDao().all(),
            ledger.allWallets(), ledger.allCategories(), ledger.allTransactions(), ledger.allLines(),
            db.budgetDao().all(),
            db.reportDao().allReviews(),
            db.reportDao().allNotes(),
        )
        val manifest = BackupManifest(
            schemaVersion = SCHEMA_VERSION,
            appVersion = appVersion,
            exportedAt = Instant.now(clock).toString(),
            assets = data.assets.count { it.deletedAt == null },
            bills = data.bills.count { it.deletedAt == null },
            records = data.records.count { it.deletedAt == null },
            stockItems = data.stockItems.count { it.deletedAt == null },
            wallets = data.wallets.count { it.deletedAt == null },
            transactions = data.transactions.count { it.deletedAt == null },
        )
        ZipOutputStream(out).use { zip ->
            zip.putText(MANIFEST, BackupJson.encodeToString(BackupManifest.serializer(), manifest))
            zip.putText(DATA, BackupJson.encodeToString(BackupData.serializer(), data))
            data.records.mapNotNull { it.photoPath }.distinct().forEach { path ->
                val file = photos.file(path)
                if (file.exists()) {
                    zip.putNextEntry(ZipEntry(path))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    suspend fun inspect(input: InputStream): Result<BackupManifest> = withContext(Dispatchers.IO) {
        runCatching { read(input).manifest }
    }

    /** Replaces all data with the backup. On any failure the existing data is left untouched. */
    suspend fun import(input: InputStream): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val content = read(input)
            snapshot()
            val written = mutableListOf<File>()
            try {
                content.photos.forEach { (path, bytes) ->
                    val file = photos.file(path)
                    file.parentFile?.mkdirs()
                    file.writeBytes(bytes)
                    written += file
                }
                db.withTransaction {
                    db.recordDao().clear()
                    db.billDao().clear()
                    db.assetDao().clear()
                    db.stockDao().clear()
                    db.ledgerDao().clearLines()
                    db.ledgerDao().clearTransactions()
                    db.ledgerDao().clearCategories()
                    db.ledgerDao().clearWallets()
                    db.budgetDao().clear()
                    db.reportDao().clearReviews()
                    db.reportDao().clearNotes()
                    db.assetDao().insertAll(content.data.assets)
                    db.billDao().insertAll(content.data.bills)
                    db.recordDao().insertAll(content.data.records)
                    db.stockDao().insertAll(content.data.stockItems)
                    db.ledgerDao().insertWallets(content.data.wallets)
                    db.ledgerDao().insertCategories(content.data.categories)
                    db.ledgerDao().insertTransactions(content.data.transactions)
                    db.ledgerDao().insertLines(content.data.transactionLines)
                    db.budgetDao().insertAll(content.data.budgetLimits)
                    db.reportDao().insertReviews(content.data.monthReviews)
                    db.reportDao().insertNotes(content.data.monthNotes)
                    // Older backups have no ledger: add defaults and turn paid amounts into expenses.
                    val sql = db.openHelper.writableDatabase
                    LedgerSeed.apply(sql)
                    LedgerSeed.backfillRecords(sql)
                }
            } catch (e: Exception) {
                written.forEach { it.delete() }
                throw BackupException("Impor gagal, data lama tidak diubah")
            }
            val referenced = content.data.records.mapNotNull { it.photoPath }.toSet()
            photos.dir.listFiles().orEmpty().forEach { f -> if ("photos/${f.name}" !in referenced) f.delete() }
        }
    }

    private suspend fun snapshot() {
        snapshotDir.mkdirs()
        File(snapshotDir, "snapshot-${Instant.now(clock).toEpochMilli()}.zip").outputStream().use { out -> export(out) }
        snapshotDir.listFiles().orEmpty().sortedByDescending { it.name }.drop(SNAPSHOTS_KEPT).forEach { it.delete() }
    }

    private class Content(val manifest: BackupManifest, val data: BackupData, val photos: Map<String, ByteArray>)

    private fun read(input: InputStream): Content {
        val entries = mutableMapOf<String, ByteArray>()
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name
                    val allowed = name == MANIFEST || name == DATA || PHOTO_NAME.matches(name)
                    if (!allowed) throw BackupException(INVALID)
                    entries[name] = zip.readBytes()
                }
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(INVALID)
        }
        val manifestBytes = entries[MANIFEST] ?: throw BackupException(INVALID)
        val dataBytes = entries[DATA] ?: throw BackupException(INVALID)
        val manifest = runCatching { BackupJson.decodeFromString(BackupManifest.serializer(), manifestBytes.decodeToString()) }
            .getOrElse { throw BackupException(INVALID) }
        if (manifest.schemaVersion > SCHEMA_VERSION) throw BackupException("Backup dari versi aplikasi lebih baru")
        val data = runCatching { BackupJson.decodeFromString(BackupData.serializer(), dataBytes.decodeToString()) }
            .getOrElse { throw BackupException(INVALID) }
        return Content(manifest, data, entries.filterKeys { PHOTO_NAME.matches(it) })
    }

    private fun ZipOutputStream.putText(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray())
        closeEntry()
    }

    companion object {
        /** 2: stock items. 3: finance ledger. 4: budgets. 5: monthly reviews and notes. Older versions import with defaults for missing fields. */
        const val SCHEMA_VERSION = 5
        private const val MANIFEST = "manifest.json"
        private const val DATA = "data.json"
        private const val INVALID = "File backup tidak valid"
        private const val SNAPSHOTS_KEPT = 3
        private val PHOTO_NAME = Regex("photos/[A-Za-z0-9_-][A-Za-z0-9._-]*")
    }
}
