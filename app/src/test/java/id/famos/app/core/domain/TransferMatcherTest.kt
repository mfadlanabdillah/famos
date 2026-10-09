package id.famos.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TransferMatcherTest {
    private val t0 = Instant.parse("2026-10-09T10:00:00Z")
    private fun item(id: String, dir: Direction, amount: Long, minutes: Long, wallet: String?) =
        MatchItem(id, dir, amount, t0.plusSeconds(minutes * 60), wallet)

    @Test fun validPair() {
        val pairs = TransferMatcher.pairs(listOf(item("o", Direction.OUT, 100_000, 0, "A"), item("i", Direction.IN, 100_000, 3, "B")))
        assertEquals(listOf("o" to "i"), pairs.map { it.first.id to it.second.id })
    }

    @Test fun gapOverWindowIsNotPaired() {
        assertTrue(TransferMatcher.pairs(listOf(item("o", Direction.OUT, 100_000, 0, "A"), item("i", Direction.IN, 100_000, 6, "B"))).isEmpty())
    }

    @Test fun differentAmountsAreNotPaired() {
        assertTrue(TransferMatcher.pairs(listOf(item("o", Direction.OUT, 100_000, 0, "A"), item("i", Direction.IN, 99_000, 1, "B"))).isEmpty())
    }

    @Test fun sameWalletIsNotPaired() {
        assertTrue(TransferMatcher.pairs(listOf(item("o", Direction.OUT, 100_000, 0, "A"), item("i", Direction.IN, 100_000, 1, "A"))).isEmpty())
    }

    @Test fun nullWalletsCountAsDifferent() {
        assertEquals(1, TransferMatcher.pairs(listOf(item("o", Direction.OUT, 5_000, 0, null), item("i", Direction.IN, 5_000, 0, null))).size)
    }

    @Test fun anIncomingItemIsUsedOnlyOnce() {
        val pairs = TransferMatcher.pairs(
            listOf(
                item("far", Direction.OUT, 100_000, 0, "A"),
                item("near", Direction.OUT, 100_000, 3, "A"),
                item("in", Direction.IN, 100_000, 4, "B"),
            ),
        )
        assertEquals(1, pairs.size)
        assertEquals("in", pairs.single().second.id)
    }
}
