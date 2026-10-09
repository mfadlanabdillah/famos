package id.famos.app.core.importing

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import id.famos.app.famosContainer
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Receives every posted notification but reads the text only for apps the user enabled.
 * It only extracts strings; all logic lives in [ImportProcessor].
 */
class PaymentNotificationService : NotificationListenerService() {
    override fun onListenerConnected() {
        ImportAccess.connected = true
    }

    override fun onListenerDisconnected() {
        ImportAccess.connected = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val container = applicationContext.famosContainer
        val pkg = sbn.packageName
        if (pkg == packageName || pkg !in container.enabledImportPackages.value) return
        val notification = sbn.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val postedAt = Instant.ofEpochMilli(sbn.postTime)
        container.appScope.launch { container.importProcessor.process(pkg, title, text, postedAt) }
    }
}
