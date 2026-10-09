package id.famos.app.core.domain

import java.time.Duration
import java.time.Instant

data class MatchItem(val id: String, val direction: Direction, val amount: Long, val postedAt: Instant, val walletId: String?)

/** Pairs an outgoing and an incoming notification of the same amount as one transfer between two wallets. */
object TransferMatcher {
    const val WINDOW_MINUTES = 5L

    /** Each pair is (outgoing, incoming); an item is used at most once. Admin fees (different amounts) never match. */
    fun pairs(items: List<MatchItem>): List<Pair<MatchItem, MatchItem>> {
        val ins = items.filter { it.direction == Direction.IN }.toMutableList()
        val result = mutableListOf<Pair<MatchItem, MatchItem>>()
        for (out in items.filter { it.direction == Direction.OUT }.sortedBy { it.postedAt }) {
            val match = ins.filter {
                it.amount == out.amount &&
                    (it.walletId == null || out.walletId == null || it.walletId != out.walletId) &&
                    Duration.between(out.postedAt, it.postedAt).abs().toMinutes() <= WINDOW_MINUTES
            }.minByOrNull { Duration.between(out.postedAt, it.postedAt).abs() } ?: continue
            ins.remove(match)
            result += out to match
        }
        return result
    }
}
