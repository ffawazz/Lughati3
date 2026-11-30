package com.lughati3.spite.games.bedo

import com.lughati3.spite.model.Card

/** A computer player for Bedo. It only sees what a person at the table sees. */
interface BedoAi {
    /** In the take phase: true = take the card on the ground, false = take one from the side pile. */
    fun wantsGround(s: BedoState): Boolean

    /** In the discard phase: which card to throw on the ground. */
    fun chooseDiscard(s: BedoState): Card

    companion object {
        fun create(level: BedoLevel): BedoAi = when (level) {
            BedoLevel.EASY -> EasyBedoAi()
            BedoLevel.HARD -> HardBedoAi()
        }
    }
}

/** How well a card goes with another: same rank in another suit, or the same suit within two ranks. */
internal fun relation(a: Card, b: Card): Boolean {
    if (a.isJoker || b.isJoker) return true
    if (a.rank == b.rank) return a.suit != b.suit
    if (a.suit != b.suit) return false
    val d = rankGap(a.rank!!.value, b.rank!!.value)
    return d in 1..2
}

/** Distance between two ranks, treating the Ace as either end (A is 1 and 14). */
private fun rankGap(x: Int, y: Int): Int {
    var best = Math.abs(x - y)
    if (x == 1) best = minOf(best, Math.abs(14 - y))
    if (y == 1) best = minOf(best, Math.abs(x - 14))
    return best
}

/** How many of the other cards in [hand] this card could team up with. */
internal fun friends(card: Card, hand: List<Card>): Int = hand.count { it.id != card.id && relation(card, it) }

// ====================================================================================== Easy

/**
 * Easy: takes the ground card only when it lets it cover more cards with sets, otherwise draws; throws the card
 * whose loss hurts its arrangement least. No planning beyond the next move.
 */
class EasyBedoAi : BedoAi {

    override fun wantsGround(s: BedoState): Boolean {
        val hand = s.current.hand
        val ground = s.discard.lastOrNull() ?: return false
        val withGround = hand + ground
        if (BedoSets.canWin(withGround)) return true
        val now = BedoSets.maxMelded(hand)
        val after = withGround.filter { it.id != ground.id }.maxOf { d -> BedoSets.maxMelded(withGround - d) }
        return after > now
    }

    override fun chooseDiscard(s: BedoState): Card {
        val hand = s.current.hand
        val allowed = hand.filter { it.id != s.justTaken?.id }
        return allowed.maxWith(
            compareBy<Card>(
                { BedoSets.maxMelded(hand - it) },      // keep as many cards in sets as possible
                { -friends(it, hand) },                  // then throw the card that goes with the fewest others
                { if (it.isJoker) -99 else it.rank!!.value }, // then the highest card
            ),
        )
    }
}

// ====================================================================================== Hard

/**
 * Hard: everything Easy does, but it reasons about probabilities.
 *
 *  - **Card counting.** It knows which cards are still hidden (not in its hand, not on the ground, not visibly in
 *    an opponent's hand), so it can work out the chance that the next card from the side pile finishes its hand.
 *  - **Takes by expected value.** It compares the certain value of the ground card with the average value of an
 *    unknown card from the side, over every card that could come.
 *  - **Throws to keep winning chances high**, and avoids feeding opponents: the cards an opponent took from the
 *    ground are public, so it will not throw a card that finishes a set with them.
 */
class HardBedoAi : BedoAi {
    private val unseen = IntArray(TYPES)
    private var unseenTotal = 1
    private val valueCache = HashMap<Long, Double>()

    private fun prepare(s: BedoState) {
        for (t in 0 until TYPES) unseen[t] = if (t == JOKER) 4 else 2
        fun seen(c: Card) { val t = BedoSets.typeOf(c); if (unseen[t] > 0) unseen[t]-- }
        s.current.hand.forEach(::seen)
        s.discard.forEach(::seen)
        s.known.forEachIndexed { i, k -> if (i != s.turn) k.forEach(::seen) } // opponents' visible cards
        unseenTotal = maxOf(1, unseen.sum())
        valueCache.clear()
    }

    // ------------------------------------------------------------------ how good is a 10-card hand?

    /**
     * 10 000 x the chance that the next card from the side pile completes the hand, plus 100 per card already in
     * a set, plus a little for cards that are close to forming one.
     */
    private fun value(hand: List<Card>): Double {
        val types = IntArray(hand.size) { BedoSets.typeOf(hand[it]) }
        val an = BedoSets.Analysis(types)
        val full = an.fullMask()
        valueCache[an.keys[full]]?.let { return it }

        val melded = an.maxMelded()

        // Which single cards would complete the hand? A card t completes it when some set S of the hand plus t
        // forms a valid set and everything outside S is already arranged into sets.
        val ways = ArrayList<Int>()
        for (sub in 1..full) if (Integer.bitCount(sub) >= 2 && an.canPartition(full xor sub)) ways += sub
        var outs = 0
        if (ways.isNotEmpty()) {
            val buf = IntArray(hand.size + 1)
            for (t in 0 until TYPES) {
                if (unseen[t] == 0) continue
                val completes = ways.any { sub ->
                    var k = 0
                    for (i in types.indices) if (sub and (1 shl i) != 0) buf[k++] = types[i]
                    buf[k++] = t
                    BedoSets.cachedValid(an.keys[sub] + BedoSets.hashOf(t), buf, k)
                }
                if (completes) outs += unseen[t]
            }
        }
        val pWin = outs.toDouble() / unseenTotal

        val used = an.bestSets().fold(0) { acc, m -> acc or m }
        var closeness = 0.0
        for (i in hand.indices) if (used and (1 shl i) == 0) closeness += 3.0 * friends(hand[i], hand)

        val v = 10_000.0 * pWin + 100.0 * melded + closeness
        valueCache[an.keys[full]] = v
        return v
    }

    /** The best value reachable from an 11-card hand by throwing one of a few promising cards. */
    private fun bestDiscardValue(hand11: List<Card>, banned: Card?): Double {
        val candidates = hand11.filter { it.id != banned?.id }
            .sortedBy { if (it.isJoker) 99 else friends(it, hand11) }
            .take(CANDIDATES)
        return candidates.maxOf { value(hand11 - it) }
    }

    // ------------------------------------------------------------------ taking

    override fun wantsGround(s: BedoState): Boolean {
        val hand = s.current.hand
        val ground = s.discard.lastOrNull() ?: return false
        if (BedoSets.canWin(hand + ground)) return true
        prepare(s)

        val ground11 = hand + ground
        val valueGround = bestDiscardValue(ground11, banned = ground)

        // Average over everything the side pile could give us.
        val relevant = (0 until TYPES).filter { t -> unseen[t] > 0 && isRelevant(t, hand) }
        val irrelevantWeight = (0 until TYPES).filter { t -> unseen[t] > 0 && !isRelevant(t, hand) }.sumOf { unseen[it] }
        var expected = irrelevantWeight.toDouble() / unseenTotal * value(hand) // a useless card is thrown straight back
        for (t in relevant) {
            val card = syntheticCard(t)
            val withCard = hand + card
            val outcome = if (BedoSets.canWin(withCard)) WIN_VALUE else bestDiscardValue(withCard, banned = null)
            expected += unseen[t].toDouble() / unseenTotal * outcome
        }
        return valueGround > expected
    }

    /** Could a card of this type possibly team up with something in the hand? */
    private fun isRelevant(t: Int, hand: List<Card>): Boolean {
        if (t == JOKER) return true
        val c = syntheticCard(t)
        return hand.any { it.isJoker || relation(it, c) }
    }

    private fun syntheticCard(t: Int): Card =
        if (t == JOKER) Card(-1, null, null)
        else Card(-100 - t, com.lughati3.spite.model.Rank.fromValue(t % 13 + 1), com.lughati3.spite.model.Suit.entries[t / 13])

    // ------------------------------------------------------------------ throwing

    override fun chooseDiscard(s: BedoState): Card {
        prepare(s)
        val hand = s.current.hand
        val allowed = hand.filter { it.id != s.justTaken?.id }
        return allowed.maxBy { value(hand - it) - danger(it, s) }
    }

    /** How much throwing [card] would help an opponent, judging by the cards they visibly took from the ground. */
    private fun danger(card: Card, s: BedoState): Double {
        var total = 0.0
        val t = BedoSets.typeOf(card)
        for ((seat, known) in s.known.withIndex()) {
            if (seat == s.turn || known.isEmpty()) continue
            var completes = false
            for (a in known.indices) for (b in a + 1 until known.size) {
                if (!completes && BedoSets.isValidTypes(intArrayOf(BedoSets.typeOf(known[a]), BedoSets.typeOf(known[b]), t), 3)) completes = true
            }
            total += when {
                completes -> SET_DANGER
                known.any { relation(it, card) } -> HINT_DANGER
                else -> 0.0
            }
        }
        return total
    }

    companion object {
        private const val TYPES = 53
        private const val JOKER = 52
        private const val CANDIDATES = 5
        private const val WIN_VALUE = 20_000.0
        private const val SET_DANGER = 250.0
        private const val HINT_DANGER = 20.0
    }
}
