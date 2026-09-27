package id.famos.app.feature.expense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.famos.app.core.db.RecordEntity
import id.famos.app.core.di.AppContainer
import id.famos.app.core.domain.ExpenseCalculator
import id.famos.app.core.domain.RefType
import id.famos.app.core.ui.SectionHeader
import id.famos.app.core.ui.components.CategoryChip
import id.famos.app.core.ui.components.ExpenseChart
import id.famos.app.core.ui.components.IllustratedEmpty
import id.famos.app.core.ui.components.IllustrationKind
import id.famos.app.core.ui.components.InfoCard
import id.famos.app.core.ui.components.StatusCard
import id.famos.app.core.ui.famosViewModel
import id.famos.app.core.ui.formatRupiah
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Spacing
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

class ExpenseViewModel(private val c: AppContainer) : ViewModel() {
    val records: StateFlow<List<RecordEntity>?> = c.db.recordDao().observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun today(): LocalDate = LocalDate.now(c.clock)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseScreen(onBack: () -> Unit) {
    val vm = famosViewModel { ExpenseViewModel(it) }
    val records by vm.records.collectAsStateWithLifecycle()
    var range by rememberSaveable { mutableIntStateOf(6) }
    val months = ExpenseCalculator.monthly(records.orEmpty(), range, vm.today())
    var selected by rememberSaveable(range) { mutableIntStateOf(range - 1) }
    val colors = FamosTheme.colors

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pengeluaran") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") } },
            )
        },
    ) { padding ->
        if (records == null) return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Row(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    listOf(6, 12).forEach { n ->
                        CategoryChip("$n bulan", colors.service.copy(fg = colors.primary), selected = range == n, onClick = { range = n })
                    }
                }
            }
            if (months.all { it.total == 0L }) {
                item {
                    IllustratedEmpty(
                        IllustrationKind.EMPTY_HISTORY, "Belum ada pengeluaran tercatat",
                        "Nominal dari tagihan yang dilunasi, servis, dan isi ulang stok akan muncul di sini.",
                    )
                }
                return@LazyColumn
            }
            val m = months[selected.coerceIn(0, months.lastIndex)]
            val prev = months.getOrNull(selected - 1)
            item {
                InfoCard {
                    Text("${monthName(m.month)} ${m.month.year}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(formatRupiah(m.total), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    val change = prev?.let { ExpenseCalculator.change(m.total, it.total) }
                    if (change != null) {
                        Text(
                            (if (change >= 0) "▲ " else "▼ ") + "${kotlin.math.abs(change)}% dari ${monthName(prev.month)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (change > 0) colors.statusOverdue else colors.statusOk,
                        )
                    }
                    Spacer(Modifier.padding(top = Spacing.m))
                    ExpenseChart(months, selected.coerceIn(0, months.lastIndex), onSelect = { selected = it })
                    Row(Modifier.padding(top = Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        Legend("Tagihan", colors.bill.fg)
                        Legend("Stok", colors.stock.fg)
                        Legend("Servis", colors.service.fg)
                    }
                }
            }
            item { SectionHeader("${monthName(m.month).uppercase()} PER KATEGORI") }
            val counts = records.orEmpty().filter { YearMonth.from(it.doneAt) == m.month }.groupingBy { it.refType }.eachCount()
            listOf(
                Triple(RefType.BILL, "Tagihan", m.bills),
                Triple(RefType.STOCK, "Stok", m.stock),
                Triple(RefType.ASSET, "Servis", m.services),
            ).forEach { (type, label, total) ->
                item {
                    StatusCard(stripe = colors.category(type).fg) {
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.titleMedium)
                            Text("${counts[type] ?: 0} catatan", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Text(formatRupiah(total), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            item {
                Text(
                    "Dihitung dari nominal yang dicatat saat menandai lunas, servis selesai, atau isi ulang.",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(Spacing.l),
                )
            }
        }
    }
}

@Composable
private fun Legend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(Spacing.xs))
        Text(label, style = MaterialTheme.typography.bodySmall, color = FamosTheme.colors.onSurfaceVariant)
    }
}

private val MONTHS = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
private fun monthName(m: YearMonth) = MONTHS[m.monthValue - 1]

