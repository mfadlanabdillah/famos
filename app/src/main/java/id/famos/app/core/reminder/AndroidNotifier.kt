package id.famos.app.core.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.famos.app.MainActivity
import id.famos.app.R
import id.famos.app.core.domain.RefType
import id.famos.app.core.time.daysBetween
import id.famos.app.core.ui.formatRupiah
import java.time.LocalDate

class AndroidNotifier(private val context: Context) : Notifier {

    fun ensureChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "Pengingat", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Pengingat servis aset dan tagihan"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    override fun post(items: List<DueItem>, today: LocalDate) {
        if (!canPost()) return
        ensureChannel()
        val manager = NotificationManagerCompat.from(context)
        items.forEach { item ->
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(item.title)
                .setContentText(message(item, today))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setGroup(GROUP)
                .setAutoCancel(true)
                .setContentIntent(openIntent(item))
                .build()
            notify(manager, item.refId.hashCode(), notification)
        }
        if (items.size > 1) {
            val summary = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("${items.size} pengingat hari ini")
                .setStyle(NotificationCompat.InboxStyle().also { s -> items.forEach { s.addLine("${it.title}: ${message(it, today)}") } })
                .setGroup(GROUP)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(openIntent(null))
                .build()
            notify(manager, SUMMARY_ID, summary)
        }
    }

    @Suppress("MissingPermission")
    private fun notify(manager: NotificationManagerCompat, id: Int, notification: android.app.Notification) {
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call; the dashboard banner explains it.
        }
    }

    private fun openIntent(item: DueItem?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (item != null) {
                putExtra(MainActivity.EXTRA_REF_TYPE, item.refType.name)
                putExtra(MainActivity.EXTRA_REF_ID, item.refId)
            }
        }
        return PendingIntent.getActivity(
            context, item?.refId.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Budget threshold notification on its own channel, so it can be muted separately. */
    fun postBudget(row: id.famos.app.core.data.BudgetRow, threshold: Int, daysLeft: Int) {
        if (!canPost()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(BUDGET_CHANNEL_ID, "Anggaran", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Peringatan saat anggaran kategori hampir habis atau terlewati"
            },
        )
        val s = row.status
        val title = if (threshold >= 100) "${row.category.icon} Anggaran ${row.category.name} ${if (s.remaining == 0L) "habis" else "terlewati"}" else "${row.category.icon} ${row.category.name} sudah ${s.percent}%"
        val text = if (threshold >= 100) {
            if (s.remaining == 0L) "Terpakai penuh ${formatRupiah(s.limit)}" else "Lewat ${formatRupiah(-s.remaining)} dari anggaran ${formatRupiah(s.limit)}"
        } else {
            "Sisa ${formatRupiah(s.remaining)} untuk $daysLeft hari"
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_BUDGET)
        }
        val pending = PendingIntent.getActivity(context, ("budget-" + row.category.id).hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, BUDGET_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        notify(NotificationManagerCompat.from(context), ("budget-" + row.category.id).hashCode(), notification)
    }

    /** Day-1 notification that last month's report is ready. */
    fun postReport(month: java.time.YearMonth) {
        if (!canPost()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(REPORT_CHANNEL_ID, "Laporan bulanan", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Pengingat tanggal 1 bahwa laporan bulan lalu siap dibahas"
            },
        )
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_REPORT)
            putExtra(MainActivity.EXTRA_MONTH, month.toString())
        }
        val notificationId = "report-$month".hashCode()
        val pending = PendingIntent.getActivity(context, notificationId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, REPORT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("📊 Laporan ${id.famos.app.feature.finance.monthLabel(month)} siap")
            .setContentText("Waktunya ngobrol bulanan: lihat ringkasan, catatan, dan saran.")
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        notify(NotificationManagerCompat.from(context), notificationId, notification)
    }

    companion object {
        const val REPORT_CHANNEL_ID = "report"
        const val BUDGET_CHANNEL_ID = "budget"
        const val CHANNEL_ID = "reminders"
        private const val GROUP = "famos_reminders"
        private const val SUMMARY_ID = 0

        fun message(item: DueItem, today: LocalDate): String {
            val days = daysBetween(today, item.dueDate)
            val status = if (item.refType == RefType.STOCK) {
                when {
                    days == 0L -> "diperkirakan habis hari ini"
                    days < 0 -> "diperkirakan sudah habis ${-days} hari"
                    else -> "diperkirakan habis $days hari lagi"
                }
            } else {
                when {
                    days == 0L -> "jatuh tempo hari ini"
                    days < 0 -> "telat ${-days} hari"
                    else -> "jatuh tempo $days hari lagi"
                }
            }
            return status + (item.amount?.let { " — ${formatRupiah(it)}" } ?: "")
        }
    }
}
