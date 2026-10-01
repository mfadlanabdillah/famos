package id.famos.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LedgerRulesTest {
    private val kinds = mapOf("food" to CategoryKind.EXPENSE, "salary" to CategoryKind.INCOME, "adj" to CategoryKind.ADJUSTMENT)
    private fun v(type: TxType, vararg lines: LineDraft) = LedgerRules.validate(type, lines.toList(), kinds)

    @Test fun expense() {
        assertNull(v(TxType.EXPENSE, LineDraft("bca", "food", -45_000)))
        assertNull(v(TxType.EXPENSE, LineDraft("bca", "food", -200_000), LineDraft("bca", "food", -100_000)))
        assertEquals("Pengeluaran harus bernilai negatif", v(TxType.EXPENSE, LineDraft("bca", "food", 45_000)))
        assertEquals("Kategori tidak cocok dengan jenis transaksi", v(TxType.EXPENSE, LineDraft("bca", "salary", -1)))
        assertEquals("Pilih kategori", v(TxType.EXPENSE, LineDraft("bca", null, -1)))
        assertEquals("Nominal tidak boleh 0", v(TxType.EXPENSE, LineDraft("bca", "food", 0)))
        assertEquals("Transaksi kosong", v(TxType.EXPENSE))
    }

    @Test fun income() {
        assertNull(v(TxType.INCOME, LineDraft("bca", "salary", 12_500_000)))
        assertEquals("Pemasukan harus bernilai positif", v(TxType.INCOME, LineDraft("bca", "salary", -1)))
        assertEquals("Kategori tidak cocok dengan jenis transaksi", v(TxType.INCOME, LineDraft("bca", "food", 1)))
    }

    @Test fun transfer() {
        assertNull(v(TxType.TRANSFER, LineDraft("bca", null, -500_000), LineDraft("cash", null, 500_000)))
        assertEquals("Dompet asal dan tujuan harus berbeda", v(TxType.TRANSFER, LineDraft("bca", null, -5), LineDraft("bca", null, 5)))
        assertEquals("Transfer harus seimbang", v(TxType.TRANSFER, LineDraft("bca", null, -5), LineDraft("cash", null, 4)))
        assertEquals("Transfer harus punya dompet asal dan tujuan", v(TxType.TRANSFER, LineDraft("bca", null, -5)))
        assertEquals("Transfer tidak memakai kategori", v(TxType.TRANSFER, LineDraft("bca", "food", -5), LineDraft("cash", null, 5)))
    }

    @Test fun adjustment() {
        assertNull(v(TxType.ADJUSTMENT, LineDraft("bca", "adj", -12_000)))
        assertNull(v(TxType.ADJUSTMENT, LineDraft("bca", "adj", 12_000)))
        assertEquals("Kategori tidak cocok dengan jenis transaksi", v(TxType.ADJUSTMENT, LineDraft("bca", "food", 1)))
    }

    @Test fun unknownCategory() {
        assertEquals("Kategori tidak ditemukan", v(TxType.EXPENSE, LineDraft("bca", "nope", -1)))
    }
}
