package com.lughati3.spite.games.bedo

import com.lughati3.spite.model.Card
import java.util.concurrent.ConcurrentHashMap

/**
 * What counts as a set in Bedo, and how to find the best way to arrange a hand into sets.
 *
 *  - A **run** is 3+ cards of the same suit in sequence: A 2 3 … K, or 2 3 … K A. The Ace is low or high but a
 *    run never wraps round (K A 2 is not a run).
 *  - A **group** is 3 or 4 cards of the same rank in different suits.
 *  - A **Joker** is wild: it stands in for any card, and a set may contain any number of Jokers.
 *  - Every card belongs to exactly one set. To win, all the cards in your hand must be in sets.
 */
object BedoSets {
    private const val JOKER = 52
    private const val TYPES = 53

    /** 0..51 = suit * 13 + (rank - 1), 52 = Joker. Equal cards from the two decks share a type. */
    fun typeOf(c: Card): Int = if (c.isJoker) JOKER else c.suit!!.ordinal * 13 + (c.rank!!.value - 1)
    private fun rankOf(t: Int) = t % 13 + 1
    private fun suitOf(t: Int) = t / 13

    // ------------------------------------------------------------------ is this one set valid?

    fun isValidSet(cards: List<Card>): Boolean = isValidTypes(IntArray(cards.size) { typeOf(cards[it]) }, cards.size)

    internal fun isValidTypes(types: IntArray, n: Int): Boolean {
        if (n < 3) return false
        var jokers = 0
        var rank0 = -1
        var sameRank = true
        var sameSuit = true
        var suit0 = -1
        var suitMask = 0
        var duplicateSuit = false
        for (i in 0 until n) {
            val t = types[i]
            if (t == JOKER) { jokers++; continue }
            val r = rankOf(t); val s = suitOf(t)
            if (rank0 < 0) { rank0 = r; suit0 = s }
            if (r != rank0) sameRank = false
            if (s != suit0) sameSuit = false
            val bit = 1 shl s
            if (suitMask and bit != 0) duplicateSuit = true else suitMask = suitMask or bit
        }
        val naturals = n - jokers
        // group: same rank, all different suits (so at most 4 cards)
        if (n <= 4 && (naturals == 0 || (sameRank && !duplicateSuit))) return true
        // run: same suit, consecutive
        if (n > 13) return false
        if (naturals == 0) return true
        if (!sameSuit) return false
        for (aceHigh in booleanArrayOf(false, true)) {
            var lo = 99; var hi = -1; var seen = 0; var duplicate = false
            for (i in 0 until n) {
                val t = types[i]
                if (t == JOKER) continue
                var r = rankOf(t)
                if (r == 1 && aceHigh) r = 14
                if (seen and (1 shl r) != 0) { duplicate = true; break }
                seen = seen or (1 shl r)
                if (r < lo) lo = r
                if (r > hi) hi = r
            }
            if (duplicate) continue
            // there must be a window of n consecutive ranks inside 1..14 that covers lo..hi
            val start = maxOf(1, hi - n + 1)
            val end = minOf(lo, 15 - n)
            if (start <= end) return true
        }
        return false
    }

    // ------------------------------------------------------------------ analysing a whole hand

    /** Random-looking but fixed 64-bit value per card type: a multiset of cards hashes to the sum of these. */
    private val zobrist = LongArray(TYPES).also {
        var x = 0x9E3779B97F4A7C15uL.toLong()
        for (i in it.indices) {
            x += -0x61c8864680b583ebL
            var z = x
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            it[i] = z xor (z ushr 31)
        }
    }

    /** Validity of a multiset of cards is cached by its hash: the AI asks about the same subsets over and over. */
    private val cache = ConcurrentHashMap<Long, Boolean>()

    internal fun hashOf(type: Int) = zobrist[type]

    internal fun cachedValid(key: Long, types: IntArray, n: Int): Boolean {
        cache[key]?.let { return it }
        val v = isValidTypes(types, n)
        if (cache.size > 400_000) cache.clear()
        cache[key] = v
        return v
    }

    /**
     * All the subsets of one hand (at most 11 cards) that form a valid set, plus the dynamic programming over
     * them: can the cards be split into sets, and how many cards can be covered at best?
     */
    class Analysis(val types: IntArray) {
        val n = types.size
        private val full = (1 shl n) - 1
        val keys = LongArray(1 shl n)
        private val validSet = BooleanArray(1 shl n)
        private val byLowBit: Array<IntArray>
        private val partitionMemo = ByteArray(1 shl n)           // 0 = unknown, 1 = yes, 2 = no
        private val bestMemo = IntArray(1 shl n) { -1 }

        init {
            val buf = IntArray(n)
            for (mask in 1..full) {
                val low = Integer.numberOfTrailingZeros(mask)
                keys[mask] = keys[mask and (mask - 1)] + zobrist[types[low]]
                if (Integer.bitCount(mask) >= 3) {
                    var k = 0
                    for (i in 0 until n) if (mask and (1 shl i) != 0) buf[k++] = types[i]
                    validSet[mask] = cachedValid(keys[mask], buf, k)
                }
            }
            val lists = Array(n) { ArrayList<Int>() }
            for (mask in 1..full) if (validSet[mask]) lists[Integer.numberOfTrailingZeros(mask)].add(mask)
            byLowBit = Array(n) { lists[it].toIntArray() }
        }

        fun isValid(mask: Int) = validSet[mask]

        /** Can the cards in [mask] all be split into valid sets? (The empty mask can.) */
        fun canPartition(mask: Int): Boolean {
            if (mask == 0) return true
            when (partitionMemo[mask].toInt()) { 1 -> return true; 2 -> return false }
            val low = Integer.numberOfTrailingZeros(mask)
            var ok = false
            for (m in byLowBit[low]) {
                if (m and mask == m && canPartition(mask xor m)) { ok = true; break }
            }
            partitionMemo[mask] = if (ok) 1 else 2
            return ok
        }

        /** The most cards of [mask] that can be covered by disjoint valid sets. */
        fun maxMelded(mask: Int = full): Int {
            if (mask == 0) return 0
            if (bestMemo[mask] >= 0) return bestMemo[mask]
            val low = Integer.numberOfTrailingZeros(mask)
            var best = maxMelded(mask and (1 shl low).inv()) // leave the lowest card loose
            for (m in byLowBit[low]) {
                if (m and mask == m) best = maxOf(best, Integer.bitCount(m) + maxMelded(mask xor m))
            }
            bestMemo[mask] = best
            return best
        }

        /** The masks of one best arrangement (sets covering [maxMelded] cards). */
        fun bestSets(mask: Int = full): List<Int> {
            val out = ArrayList<Int>()
            var cur = mask
            while (cur != 0) {
                val low = Integer.numberOfTrailingZeros(cur)
                val target = maxMelded(cur)
                if (maxMelded(cur and (1 shl low).inv()) == target) { cur = cur and (1 shl low).inv(); continue }
                var chosen = 0
                for (m in byLowBit[low]) {
                    if (m and cur == m && Integer.bitCount(m) + maxMelded(cur xor m) == target) { chosen = m; break }
                }
                out += chosen
                cur = cur xor chosen
            }
            return out
        }

        fun fullMask() = full
    }

    private fun analyse(cards: List<Card>) = Analysis(IntArray(cards.size) { typeOf(cards[it]) })

    /** Are all of these cards arranged into valid sets? This is the winning condition. */
    fun canWin(hand: List<Card>): Boolean {
        if (hand.size < 3) return false
        val a = analyse(hand)
        return a.canPartition(a.fullMask())
    }

    /** How many of these cards can be covered by sets at best. */
    fun maxMelded(hand: List<Card>): Int = if (hand.size < 3) 0 else analyse(hand).maxMelded()

    /** A hand shown the way a player wants to read it: the sets, then everything not in a set. */
    data class Arrangement(val sets: List<List<Card>>, val loose: List<Card>)

    fun arrange(hand: List<Card>): Arrangement {
        if (hand.isEmpty()) return Arrangement(emptyList(), emptyList())
        val a = analyse(hand)
        val masks = if (hand.size >= 3) a.bestSets() else emptyList()
        val used = masks.fold(0) { acc, m -> acc or m }
        val sets = masks.map { m -> orderSet(hand.filterIndexed { i, _ -> m and (1 shl i) != 0 }) }
            .sortedBy { s -> s.firstOrNull { !it.isJoker }?.let { it.suit!!.ordinal * 20 + it.rank!!.value } ?: 999 }
        val loose = hand.filterIndexed { i, _ -> used and (1 shl i) == 0 }
            .sortedWith(compareBy({ it.isJoker }, { it.suit?.ordinal ?: 9 }, { it.rank?.value ?: 0 }))
        return Arrangement(sets, loose)
    }

    /** The cards of one set in reading order: groups by suit, runs in sequence with Jokers in the gaps. */
    internal fun orderSet(cards: List<Card>): List<Card> {
        val naturals = cards.filter { !it.isJoker }
        val jokers = cards.filter { it.isJoker }.toMutableList()
        if (naturals.isEmpty()) return cards
        val sameRank = naturals.map { it.rank }.distinct().size == 1
        if (sameRank && cards.size <= 4) return naturals.sortedBy { it.suit!!.ordinal } + jokers
        // a run: try the Ace low, then the Ace high, and lay the cards out over a valid window
        for (aceHigh in booleanArrayOf(false, true)) {
            val mapped = naturals.map { c -> c to (if (c.rank!!.value == 1 && aceHigh) 14 else c.rank.value) }
            if (mapped.map { it.second }.distinct().size != mapped.size) continue
            val lo = mapped.minOf { it.second }; val hi = mapped.maxOf { it.second }
            val n = cards.size
            val start = maxOf(1, hi - n + 1); val end = minOf(lo, 15 - n)
            if (start > end) continue
            val byRank = mapped.associate { it.second to it.first }
            return (start until start + n).map { r -> byRank[r] ?: jokers.removeAt(0) }
        }
        return naturals + jokers
    }

    /** The winning arrangement of exactly these cards, or null if they can't all be placed in sets. */
    fun winningSets(hand: List<Card>): List<List<Card>>? {
        val arr = arrange(hand)
        return if (arr.loose.isEmpty() && arr.sets.isNotEmpty()) arr.sets else null
    }
}
