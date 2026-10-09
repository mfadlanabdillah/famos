package id.famos.app.core.importing

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import id.famos.app.core.domain.ImportApp
import id.famos.app.core.domain.ImportApps

data class InstalledImportApp(val app: ImportApp, val packageName: String)

/** Permission, connection state and installed-app lookup for notification import. */
object ImportAccess {
    /** True while Android keeps the listener service bound; some phones stop it in the background. */
    @Volatile var connected: Boolean = false

    fun isGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun requestReconnect(context: Context) {
        NotificationListenerService.requestRebind(ComponentName(context, PaymentNotificationService::class.java))
    }

    /** Known payment apps that are installed, one entry per installed package. */
    fun installedApps(pm: PackageManager): List<InstalledImportApp> =
        ImportApps.all.flatMap { app ->
            app.packages.filter { pkg -> runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess }.map { InstalledImportApp(app, it) }
        }
}
