package id.famos.app.feature.finance

import androidx.compose.ui.graphics.Color
import id.famos.app.core.db.CategoryEntity
import id.famos.app.core.db.TransactionRow
import id.famos.app.core.db.WalletEntity
import id.famos.app.core.domain.TxSource
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import id.famos.app.core.ui.formatThousands
import id.famos.app.core.ui.theme.FamosColors
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Item in the transaction list: a day header or a transaction row. */
sealed interface TxListItem {
    data class Day(val date: LocalDate) : TxListItem
    data class Tx(val row: TransactionRow) : TxListItem
}

fun WalletType.label() = when (this) {
    WalletType.BANK -> "Bank"
    WalletType.EWALLET -> "E-wallet"
    WalletType.CASH -> "Tunai"
    WalletType.OTHER -> "Lainnya"
}

fun WalletType.defaultIcon() = when (this) {
    WalletType.BANK -> "🏦"
    WalletType.EWALLET -> "📱"
    WalletType.CASH -> "💵"
    WalletType.OTHER -> "💳"
}

/** Display pieces of one transaction row. */
data class RowText(val icon: String, val title: String, val subtitle: String, val amount: String, val color: Color)

fun describe(row: TransactionRow, categories: Map<String, CategoryEntity>, wallets: Map<String, WalletEntity>, colors: FamosColors): RowText {
    val tx = row.tx
    val category = row.categoryId?.let { categories[it] }
    val from = row.fromWalletId?.let { wallets[it]?.name } ?: ""
    val to = row.toWalletId?.let { wallets[it]?.name } ?: ""
    val who = tx.updatedByName?.let { " · $it" } ?: ""
    val auto = if (tx.source != TxSource.MANUAL) " · otomatis" else ""
    val split = if (row.lineCount > 1 && tx.type != TxType.TRANSFER) " · split ${row.lineCount}" else ""
    return when (tx.type) {
        TxType.TRANSFER -> RowText("🔁", tx.note ?: "Transfer", "$from → $to$who", formatThousands(row.inTotal), colors.onSurface)
        TxType.INCOME -> RowText(category?.icon ?: "💰", tx.note ?: category?.name ?: "Pemasukan", "${category?.name ?: "-"} · $to$who$split", "+" + formatThousands(row.inTotal), colors.statusOk)
        TxType.EXPENSE -> RowText(category?.icon ?: "🧾", tx.note ?: category?.name ?: "Pengeluaran", "${category?.name ?: "-"} · $from$who$auto$split", "−" + formatThousands(row.outTotal), colors.statusOverdue)
        TxType.ADJUSTMENT -> {
            val up = row.inTotal > 0
            RowText("⚖️", tx.note ?: "Penyesuaian saldo", (if (up) to else from) + who, (if (up) "+" else "−") + formatThousands(if (up) row.inTotal else row.outTotal), colors.onSurfaceVariant)
        }
    }
}

/** Wallet choices for forms that create a linked expense; preselects the last-used wallet. */
class WalletPickerViewModel(c: id.famos.app.core.di.AppContainer) : androidx.lifecycle.ViewModel() {
    val wallets: kotlinx.coroutines.flow.StateFlow<List<WalletEntity>> = c.ledger.observeActiveWallets()
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())
    var selected by androidx.compose.runtime.mutableStateOf<String?>(null)

    init {
        viewModelScope.launch { if (selected == null) selected = c.ledger.lastUsedWalletId() }
    }
}
