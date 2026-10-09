package id.famos.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationParserTest {
    private fun ok(title: String, text: String): ImportCandidate {
        val r = NotificationParser.parse("id.co.bri.brimo", title, text)
        assertTrue("expected Ok but was $r", r is ParseResult.Ok)
        return (r as ParseResult.Ok).candidate
    }

    @Test fun outgoingPaymentWithMerchant() {
        val c = ok("BRImo", "Pembayaran Rp 250.000 ke Indomaret berhasil")
        assertEquals(ImportCandidate(250_000, Direction.OUT, "Indomaret"), c)
    }

    @Test fun incomingWithDecimalsAndSender() {
        val c = ok("Transaksi", "Anda menerima Rp1.500.000,00 dari Budi")
        assertEquals(ImportCandidate(1_500_000, Direction.IN, "Budi"), c)
    }

    @Test fun balanceAfterAmountIsIgnored() {
        val c = ok("BRImo", "Pembayaran Rp 25.000 ke Warung berhasil. Saldo Rp 5.000.000")
        assertEquals(25_000L, c.amount)
    }

    @Test fun amountOnlyAfterBalanceWordIsUnreadable() {
        val r = NotificationParser.parse("id.co.bri.brimo", "BRImo", "Pembayaran berhasil. Saldo Rp 5.000.000")
        assertTrue(r is ParseResult.Unreadable)
    }

    @Test fun incomingAndOutgoingWordsTogetherAreUnreadable() {
        val r = NotificationParser.parse("id.dana", "DANA", "Pembayaran Rp10.000 masuk ke merchant")
        assertEquals(ParseResult.Unreadable("ambiguous"), r)
    }

    @Test fun otpIsIgnored() {
        val r = NotificationParser.parse("id.dana", "DANA", "Kode OTP 123456 jangan berikan ke siapapun. Rp0")
        assertTrue(r is ParseResult.Ignored)
    }

    @Test fun promoIsIgnored() {
        val r = NotificationParser.parse("com.gojek.app", "Promo", "Promo cashback 50% pembayaran Rp10.000")
        assertTrue(r is ParseResult.Ignored)
    }

    @Test fun missingAmountIsUnreadable() {
        val r = NotificationParser.parse("ovo.id", "OVO", "Pembayaran berhasil")
        assertEquals(ParseResult.Unreadable("no-amount"), r)
    }

    @Test fun missingDirectionIsUnreadable() {
        val r = NotificationParser.parse("ovo.id", "OVO", "Info Rp10.000")
        assertEquals(ParseResult.Unreadable("no-direction"), r)
    }

    @Test fun counterpartyIsCutAtFortyCharacters() {
        val name = "A".repeat(60)
        val c = ok("BRImo", "Transfer ke $name berhasil Rp 10.000")
        assertEquals(40, c.counterparty!!.length)
    }

    @Test fun topUpHasNoCounterparty() {
        val c = ok("GoPay", "Top up berhasil Rp100.000")
        assertEquals(ImportCandidate(100_000, Direction.IN, null), c)
    }
}
