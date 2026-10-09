package id.famos.app.core.importing

import id.famos.app.core.data.ImportSink
import id.famos.app.core.domain.NotificationParser
import id.famos.app.core.domain.ParseResult
import id.famos.app.core.settings.ImportSettingsStore
import kotlinx.coroutines.CancellationException
import java.time.Instant

/** All import logic behind the notification service: filter by enabled app, parse, queue. Never throws. */
class ImportProcessor(private val settings: ImportSettingsStore, private val sink: ImportSink) {
    suspend fun process(packageName: String, title: String, text: String, postedAt: Instant) {
        val app = settings.current()[packageName]
        if (app?.enabled != true) return
        val raw = listOf(title, text).filter { it.isNotBlank() }.joinToString(" — ")
        try {
            when (val result = NotificationParser.parse(packageName, title, text)) {
                is ParseResult.Ok -> sink.add(packageName, postedAt, raw, result.candidate, app.walletId)
                is ParseResult.Ignored -> Unit
                is ParseResult.Unreadable -> sink.addSample(packageName, postedAt, raw, result.reason)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { sink.addSample(packageName, postedAt, raw, "error") }
        }
    }
}
