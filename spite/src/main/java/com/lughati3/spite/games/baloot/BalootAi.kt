package com.lughati3.spite.games.baloot

import com.lughati3.spite.games.baloot.BalootRules.Companion.partner
import com.lughati3.spite.games.baloot.BalootRules.Companion.points
import com.lughati3.spite.games.baloot.BalootRules.Companion.strength
import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.Suit
import kotlin.random.Random

enum class BalootLevel(val label: String) { EASY("Easy"), HARD("Hard") }

interface BalootAi {
    fun bid(s: BalootState, seat: Int): BalootBid
    fun play(s: BalootState, seat: Int): Card

    companion object {
        fun create(level: BalootLevel, rules: BalootRules, random: Random = Random.Default): BalootAi =
            when (level) {
                BalootLevel.EASY -> EasyBalootAi(rules, random)
                BalootLevel.HARD -> HardBalootAi(rules, random)
            }
    }
}

/** Hand strength helpers shared by both levels. */
internal object BalootEval {
    fun hakamScore(hand: List<Card>, suit: Suit): Double {
        val trumps = hand.filter { it.suit == suit }
        var sc = 0.0
        for (c in trumps) sc += when (c.rank!!) {
            Rank.JACK -> 5.0; Rank.NINE -> 3.8; Rank.ACE -> 1.8; Rank.TEN -> 1.3; Rank.KING -> 0.8; Rank.QUEEN -> 0.5; else -> 0.3
        }
        if (trumps.size > 2) sc += (trumps.size - 2) * 1.1
        if (trumps.any { it.rank == Rank.JACK } && trumps.any { it.rank == Rank.NINE }) sc += 1.5
        for (c in hand) if (c.suit != suit && c.rank == Rank.ACE) {
            sc += 1.4
            if (hand.any { it.suit == c.suit && it.rank == Rank.TEN }) sc += 0.6
        }
        if (trumps.any { it.rank == Rank.KING } && trumps.any { it.rank == Rank.QUEEN }) sc += 0.8
        return sc
    }

    fun sunScore(hand: List<Card>): Double {
        var sc = 0.0
        for (c in hand) when (c.rank!!) {
            Rank.ACE -> sc += 2.6
            Rank.TEN -> sc += if (hand.any { it.suit == c.suit && it.rank == Rank.ACE }) 1.8 else 0.8
            Rank.KING -> sc += if (hand.any { it.suit == c.suit && it.rank == Rank.ACE }) 1.2 else 0.5
            Rank.QUEEN -> sc += 0.3
            else -> {}
        }
        for (suit in Suit.entries) if (hand.count { it.suit == suit } >= 4) sc += 0.8
        return sc
    }
}

/** Easy: bids on a rough feel for its hand and plays any legal card at random. */
class EasyBalootAi(private val rules: BalootRules, private val random: Random = Random.Default) : BalootAi {
    override fun bid(s: BalootState, seat: Int): BalootBid {
        val hand = s.hands[seat] + if (s.bidRound == 1) listOf(s.floor) else emptyList()
        val legal = rules.legalBids(s)
        val sun = BalootEval.sunScore(hand) + random.nextDouble(-1.5, 1.5)
        if (BalootBid.Sun in legal && sun >= 9.5) return BalootBid.Sun
        val hakams = legal.filterIsInstance<BalootBid.Hakam>()
        val best = hakams.maxByOrNull { BalootEval.hakamScore(hand, it.suit) }
        if (best != null && BalootEval.hakamScore(hand, best.suit) + random.nextDouble(-1.5, 1.5) >= 7.5) return best
        return BalootBid.Pass
    }

    override fun play(s: BalootState, seat: Int): Card = rules.legalPlays(s, seat).random(random)
}

/**
 * Hard: counts cards, knows which are master, plays with its partner:
 *  - bids from a calibrated hand score (and is more willing when it holds a partner-friendly hand),
 *  - leads master cards, draws trumps when its team bought Hakam, leads short suits when defending,
 *  - wins tricks with the cheapest winning card, feeds points to a winning partner, and sheds low cards otherwise.
 */
class HardBalootAi(private val rules: BalootRules, private val random: Random = Random.Default) : BalootAi {

    override fun bid(s: BalootState, seat: Int): BalootBid {
        val hand = s.hands[seat] + if (s.bidRound == 1) listOf(s.floor) else emptyList()
        val legal = rules.legalBids(s)
        val sun = BalootEval.sunScore(hand)
        val hakams = legal.filterIsInstance<BalootBid.Hakam>()
        val best = hakams.maxByOrNull { BalootEval.hakamScore(hand, it.suit) }
        val hs = best?.let { BalootEval.hakamScore(hand, it.suit) } ?: 0.0
        // the third and fourth bidders can still be overridden by Sun, so ask a little more of Hakam late on
        if (BalootBid.Sun in legal && sun >= 10.5 && sun >= hs + 1.0) return BalootBid.Sun
        if (best != null && hs >= 8.0) return best
        // round 2 is a last chance before a redeal: accept a slightly thinner hand
        if (best != null && s.bidRound == 2 && hs >= 7.0) return best
        return BalootBid.Pass
    }

    override fun play(s: BalootState, seat: Int): Card {
        val legal = rules.legalPlays(s, seat)
        if (legal.size == 1) return legal[0]
        return if (s.trick.isEmpty()) lead(s, seat, legal) else follow(s, seat, legal)
    }

    private fun isTrump(s: BalootState, c: Card) = s.contract == Contract.HAKAM && c.suit == s.trump
    private fun pts(s: BalootState, c: Card) = points(c, isTrump(s, c))
    private fun str(s: BalootState, c: Card) = strength(c, isTrump(s, c))

    /** Cards of [suit] nobody has played yet and I do not hold. */
    private fun unseen(s: BalootState, seat: Int, suit: Suit): List<Card> {
        val gone = (s.played + s.hands[seat] + s.trick.map { it.card }).toSet()
        return BalootRules.deck().filter { it.suit == suit && it !in gone }
    }

    private fun isMaster(s: BalootState, seat: Int, c: Card): Boolean =
        unseen(s, seat, c.suit!!).none { str(s, it) > str(s, c) }

    private fun lead(s: BalootState, seat: Int, legal: List<Card>): Card {
        val hakam = s.contract == Contract.HAKAM
        val myTeamBought = s.buyerTeam == seat % 2
        val trumps = legal.filter { isTrump(s, it) }
        if (hakam && myTeamBought && trumps.isNotEmpty()) {
            val oppTrumps = unseen(s, seat, s.trump!!)
            if (oppTrumps.isNotEmpty() && (isMaster(s, seat, trumps.maxBy { str(s, it) }) || trumps.size >= 3))
                return trumps.maxBy { str(s, it) }
        }
        // safe winners: master cards of a plain suit that cannot be cut
        val masters = legal.filter { !isTrump(s, it) && isMaster(s, seat, it) }
        if (masters.isNotEmpty()) return masters.maxBy { pts(s, it) }
        if (!myTeamBought || !hakam) {
            // defend: lead low from the longest suit I do not rule, or the lowest card
            val plain = legal.filter { !isTrump(s, it) }.ifEmpty { legal }
            val longest = plain.groupBy { it.suit }.maxBy { it.value.size }.value
            return longest.minBy { str(s, it) * 2 + pts(s, it) }
        }
        val plain = legal.filter { !isTrump(s, it) }.ifEmpty { legal }
        return plain.minBy { pts(s, it) * 3 + str(s, it) }
    }

    private fun follow(s: BalootState, seat: Int, legal: List<Card>): Card {
        val winner = rules.currentWinner(s)
        val partnerWinning = winner == partner(seat)
        val hakam = s.contract == Contract.HAKAM
        val lastToPlay = s.trick.size == 3
        val contract = s.contract!!
        fun wins(c: Card): Boolean {
            val t = s.trick + TrickPlay(seat, c)
            return rules.winnerOf(t, contract, s.trump) == seat
        }
        if (partnerWinning) {
            val sure = lastToPlay || isMasterWinner(s, seat, winner)
            // smear points on a safe partner trick, otherwise stay cheap
            return if (sure) legal.maxBy { pts(s, it) * 3 - str(s, it) } else legal.minBy { pts(s, it) * 3 + str(s, it) }
        }
        val winners = legal.filter { wins(it) }
        if (winners.isNotEmpty()) {
            val trickPts = s.trick.sumOf { pts(s, it.card) }
            val cheapest = winners.minBy { pts(s, it) * 2 + str(s, it) }
            // do not burn a big trump on an empty trick when not last to speak
            if (hakam && isTrump(s, cheapest) && trickPts == 0 && !lastToPlay && pts(s, cheapest) >= 14) {
                val others = legal.filter { it != cheapest }
                if (others.isNotEmpty() && s.tricksPlayed < 6) return others.minBy { pts(s, it) * 3 + str(s, it) }
            }
            return cheapest
        }
        return legal.minBy { pts(s, it) * 3 + str(s, it) }
    }

    private fun isMasterWinner(s: BalootState, seat: Int, winner: Int): Boolean {
        val c = s.trick.first { it.player == winner }.card
        val cut = s.contract == Contract.HAKAM && s.trick.any { it.card.suit == s.trump }
        if (cut && c.suit != s.trump) return false
        val remaining = (0..3).filter { it != seat && it != winner && s.trick.none { t -> t.player == it } }
        if (remaining.isEmpty()) return true
        val higherSameSuit = unseen(s, seat, c.suit!!).any { str(s, it) > str(s, c) }
        val trumpThreat = s.contract == Contract.HAKAM && c.suit != s.trump && unseen(s, seat, s.trump!!).isNotEmpty()
        return !higherSameSuit && !trumpThreat
    }
}
