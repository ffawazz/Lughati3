package com.lughati3.spite.games.baloot

import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Deck
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.Suit
import kotlin.random.Random

enum class Contract(val label: String) { SUN("Sun"), HAKAM("Hakam") }

enum class BalootPhase { BIDDING, REDEAL, PLAYING, TRICK_DONE, ROUND_OVER, GAME_OVER }

sealed interface BalootBid {
    data object Pass : BalootBid
    data object Sun : BalootBid
    data class Hakam(val suit: Suit) : BalootBid
}

enum class ProjectKind(val label: String, val raw: Int) {
    SIRA("Sira", 20), FIFTY("Fifty", 50), HUNDRED("Hundred", 100), FOUR_KIND("Four of a kind", 100),
    FOUR_ACES_SUN("Four aces", 200), BALOOT("Baloot", 20),
}

/** [high] is the strength rank used to compare equal projects (index into [BalootRules.SEQUENCE]). */
data class Project(val seat: Int, val kind: ProjectKind, val high: Int, val label: String) {
    val team: Int get() = seat % 2
}

data class TrickPlay(val player: Int, val card: Card)

data class RoundResult(
    val contract: Contract,
    val bidderTeam: Int,
    val cardPoints: List<Int>,
    val lastTrickTeam: Int,
    val projectRaw: List<Int>,
    val balootTeam: Int?,
    val kaboot: Int?,
    val bidderWon: Boolean,
    val gamePoints: List<Int>,
)

data class BalootState(
    val dealer: Int,
    val hands: List<List<Card>>,
    val floor: Card,
    val rest: List<Card>,
    val phase: BalootPhase,
    val bidRound: Int = 1,
    val bidTurn: Int,
    val acted: Int = 0,
    val pending: Pair<Int, BalootBid>? = null,
    val bids: List<Pair<Int, BalootBid>> = emptyList(),
    val contract: Contract? = null,
    val trump: Suit? = null,
    val buyer: Int? = null,
    val turn: Int = 0,
    val trick: List<TrickPlay> = emptyList(),
    val tricksPlayed: Int = 0,
    val trickPoints: List<Int> = listOf(0, 0),
    val tricksWon: List<Int> = listOf(0, 0),
    val lastTrickTeam: Int = -1,
    val projects: List<Project> = emptyList(),
    val played: List<Card> = emptyList(),
    val scores: List<Int> = listOf(0, 0),
    val result: RoundResult? = null,
    val round: Int = 1,
) {
    val buyerTeam: Int? get() = buyer?.let { it % 2 }
}

class BalootRules(private val random: Random = Random.Default) {
    companion object {
        const val WIN_SCORE = 152
        /** Plain order, weakest to strongest. */
        val SEQUENCE = listOf(Rank.SEVEN, Rank.EIGHT, Rank.NINE, Rank.TEN, Rank.JACK, Rank.QUEEN, Rank.KING, Rank.ACE)
        private val PLAIN_STRENGTH = listOf(Rank.SEVEN, Rank.EIGHT, Rank.NINE, Rank.JACK, Rank.QUEEN, Rank.KING, Rank.TEN, Rank.ACE)
        private val TRUMP_STRENGTH = listOf(Rank.SEVEN, Rank.EIGHT, Rank.QUEEN, Rank.KING, Rank.TEN, Rank.ACE, Rank.NINE, Rank.JACK)

        fun deck(): List<Card> = Deck.standard52().filter { it.rank == Rank.ACE || it.rank!!.value >= 7 }

        fun points(card: Card, trump: Boolean): Int = when (card.rank!!) {
            Rank.ACE -> 11
            Rank.TEN -> 10
            Rank.KING -> 4
            Rank.QUEEN -> 3
            Rank.JACK -> if (trump) 20 else 2
            Rank.NINE -> if (trump) 14 else 0
            else -> 0
        }

        fun strength(card: Card, trump: Boolean): Int =
            (if (trump) TRUMP_STRENGTH else PLAIN_STRENGTH).indexOf(card.rank!!)

        fun partner(p: Int) = (p + 2) % 4
        fun next(p: Int) = (p + 1) % 4
        fun gameFromRaw(raw: Int, contract: Contract) = (raw * (if (contract == Contract.SUN) 2 else 1) + 4) / 10
    }

    fun newRound(dealer: Int, scores: List<Int> = listOf(0, 0), round: Int = 1): BalootState {
        val cards = deck().shuffled(random)
        val hands = List(4) { p -> cards.subList(p * 5, p * 5 + 5).sortedWith(handOrder()) }
        return BalootState(
            dealer = dealer, hands = hands, floor = cards[20], rest = cards.subList(21, 32),
            phase = BalootPhase.BIDDING, bidTurn = next(dealer), scores = scores, round = round,
        )
    }

    private fun handOrder() = compareBy<Card>({ it.suit!!.ordinal }, { -PLAIN_STRENGTH.indexOf(it.rank!!) })

    // ---- bidding ----

    fun legalBids(s: BalootState): List<BalootBid> {
        if (s.phase != BalootPhase.BIDDING) return emptyList()
        val out = mutableListOf<BalootBid>(BalootBid.Pass, BalootBid.Sun)
        if (s.pending == null || s.pending.second is BalootBid.Sun) {
            if (s.pending == null) {
                if (s.bidRound == 1) out += BalootBid.Hakam(s.floor.suit!!)
                else Suit.entries.filter { it != s.floor.suit }.forEach { out += BalootBid.Hakam(it) }
            }
        }
        return out
    }

    fun bid(s: BalootState, action: BalootBid): BalootState? {
        if (action !in legalBids(s)) return null
        val p = s.bidTurn
        val pending = when (action) {
            BalootBid.Pass -> s.pending
            else -> p to action
        }
        val acted = s.acted + 1
        val base = s.copy(pending = pending, acted = acted, bids = s.bids + (p to action), bidTurn = next(p))
        return when {
            action == BalootBid.Sun || acted == 4 -> when {
                pending != null -> finishBidding(base, pending.first, pending.second)
                s.bidRound == 1 -> base.copy(bidRound = 2, acted = 0, bids = emptyList())
                else -> base.copy(phase = BalootPhase.REDEAL)
            }
            else -> base
        }
    }

    private fun finishBidding(s: BalootState, buyer: Int, bid: BalootBid): BalootState {
        val contract = if (bid is BalootBid.Hakam) Contract.HAKAM else Contract.SUN
        val trump = (bid as? BalootBid.Hakam)?.suit
        val hands = s.hands.toMutableList()
        var idx = 0
        var p = next(s.dealer)
        repeat(4) {
            val take = if (p == buyer) 2 else 3
            val extra = s.rest.subList(idx, idx + take) + if (p == buyer) listOf(s.floor) else emptyList()
            idx += take
            hands[p] = (hands[p] + extra).sortedWith(handOrder())
            p = next(p)
        }
        val base = s.copy(
            hands = hands, rest = emptyList(), contract = contract, trump = trump, buyer = buyer,
            phase = BalootPhase.PLAYING, turn = next(s.dealer), pending = null,
        )
        return base.copy(projects = findProjects(base))
    }

    // ---- projects ----

    fun findProjects(s: BalootState): List<Project> {
        val out = mutableListOf<Project>()
        for (p in 0..3) {
            val hand = s.hands[p]
            for (suit in Suit.entries) {
                val idxs = hand.filter { it.suit == suit }.map { SEQUENCE.indexOf(it.rank!!) }.sorted()
                var i = 0
                while (i < idxs.size) {
                    var j = i
                    while (j + 1 < idxs.size && idxs[j + 1] == idxs[j] + 1) j++
                    val len = j - i + 1
                    if (len >= 3) {
                        val kind = when { len >= 5 -> ProjectKind.HUNDRED; len == 4 -> ProjectKind.FIFTY; else -> ProjectKind.SIRA }
                        out += Project(p, kind, idxs[j], "${kind.label} ${suit.symbol}")
                    }
                    i = j + 1
                }
            }
            for (rank in listOf(Rank.TEN, Rank.JACK, Rank.QUEEN, Rank.KING, Rank.ACE)) {
                if (hand.count { it.rank == rank } == 4) {
                    val kind = if (rank == Rank.ACE && s.contract == Contract.SUN) ProjectKind.FOUR_ACES_SUN else ProjectKind.FOUR_KIND
                    out += Project(p, kind, SEQUENCE.indexOf(rank) + 10, "Four ${rank.label}s")
                }
            }
            if (s.contract == Contract.HAKAM && s.trump != null &&
                hand.any { it.suit == s.trump && it.rank == Rank.KING } && hand.any { it.suit == s.trump && it.rank == Rank.QUEEN }
            ) out += Project(p, ProjectKind.BALOOT, 0, "Baloot")
        }
        return out
    }

    /** Only the team holding the strongest project counts its projects (Baloot always counts). */
    fun countedProjects(s: BalootState): List<Project> {
        val real = s.projects.filter { it.kind != ProjectKind.BALOOT }
        val best = real.maxWithOrNull(compareBy<Project>({ it.kind.raw }, { it.high }).thenBy { -((it.seat - s.dealer + 3) % 4) })
        val winTeam = best?.team
        return real.filter { it.team == winTeam } + s.projects.filter { it.kind == ProjectKind.BALOOT }
    }

    // ---- play ----

    fun legalPlays(s: BalootState, player: Int = s.turn): List<Card> {
        if (s.phase != BalootPhase.PLAYING) return emptyList()
        val hand = s.hands[player]
        if (s.trick.isEmpty()) return hand
        val lead = s.trick.first().card.suit!!
        val trump = s.trump
        val follow = hand.filter { it.suit == lead }
        val hakam = s.contract == Contract.HAKAM
        if (hakam && lead == trump) {
            if (follow.isEmpty()) return hand
            val top = s.trick.filter { it.card.suit == trump }.maxOf { strength(it.card, true) }
            val over = follow.filter { strength(it, true) > top }
            return over.ifEmpty { follow }
        }
        if (follow.isNotEmpty()) return follow
        if (!hakam) return hand
        val trumps = hand.filter { it.suit == trump }
        if (trumps.isEmpty()) return hand
        if (currentWinner(s) == partner(player)) return hand
        val trickTrumps = s.trick.filter { it.card.suit == trump }
        if (trickTrumps.isEmpty()) return trumps
        val top = trickTrumps.maxOf { strength(it.card, true) }
        val over = trumps.filter { strength(it, true) > top }
        return over.ifEmpty { trumps }
    }

    fun currentWinner(s: BalootState): Int = winnerOf(s.trick, s.contract!!, s.trump)

    fun winnerOf(trick: List<TrickPlay>, contract: Contract, trump: Suit?): Int {
        val lead = trick.first().card.suit!!
        val cut = contract == Contract.HAKAM && trick.any { it.card.suit == trump }
        val suit = if (cut) trump else lead
        return trick.filter { it.card.suit == suit }.maxBy { strength(it.card, cut) }.player
    }

    fun play(s: BalootState, card: Card): BalootState? {
        if (card !in legalPlays(s)) return null
        val hands = s.hands.toMutableList()
        hands[s.turn] = hands[s.turn] - card
        val trick = s.trick + TrickPlay(s.turn, card)
        val base = s.copy(hands = hands, trick = trick, played = s.played + card)
        return if (trick.size == 4) base.copy(phase = BalootPhase.TRICK_DONE) else base.copy(turn = next(s.turn))
    }

    fun resolveTrick(s: BalootState): BalootState? {
        if (s.phase != BalootPhase.TRICK_DONE) return null
        val winner = winnerOf(s.trick, s.contract!!, s.trump)
        val team = winner % 2
        val pts = s.trick.sumOf { points(it.card, s.contract == Contract.HAKAM && it.card.suit == s.trump) }
        val trickPoints = s.trickPoints.toMutableList().also { it[team] += pts }
        val won = s.tricksWon.toMutableList().also { it[team]++ }
        val played = s.tricksPlayed + 1
        val base = s.copy(
            trick = emptyList(), tricksPlayed = played, trickPoints = trickPoints, tricksWon = won,
            turn = winner, phase = BalootPhase.PLAYING,
            lastTrickTeam = if (played == 8) team else s.lastTrickTeam,
        )
        return if (played == 8) score(base) else base
    }

    private fun score(s: BalootState): BalootState {
        val contract = s.contract!!
        val bidderTeam = s.buyerTeam!!
        val counted = countedProjects(s)
        val projectRaw = MutableList(2) { t -> counted.filter { it.team == t }.sumOf { it.kind.raw } }
        val balootTeam = counted.firstOrNull { it.kind == ProjectKind.BALOOT }?.team
        val raw = MutableList(2) { t -> s.trickPoints[t] + (if (s.lastTrickTeam == t) 10 else 0) + projectRaw[t] }
        val kaboot = (0..1).firstOrNull { s.tricksWon[it] == 8 }
        val bidderWon = raw[bidderTeam] > raw[1 - bidderTeam]
        val game: List<Int> = if (kaboot != null) {
            val fixed = if (contract == Contract.SUN) 44 else 25
            List(2) { t -> if (t == kaboot) fixed + gameFromRaw(projectRaw[t], contract) else 0 }
        } else if (bidderWon) {
            List(2) { gameFromRaw(raw[it], contract) }
        } else {
            val total = gameFromRaw(raw[0] + raw[1], contract)
            List(2) { if (it == bidderTeam) 0 else total }
        }
        val scores = List(2) { s.scores[it] + game[it] }
        val over = scores.any { it >= WIN_SCORE } && scores[0] != scores[1]
        val result = RoundResult(contract, bidderTeam, s.trickPoints, s.lastTrickTeam, projectRaw, balootTeam, kaboot, bidderWon, game)
        return s.copy(
            scores = scores, result = result,
            phase = if (over) BalootPhase.GAME_OVER else BalootPhase.ROUND_OVER,
        )
    }

    fun nextRound(s: BalootState): BalootState = newRound(next(s.dealer), s.scores, s.round + 1)
    fun redeal(s: BalootState): BalootState = newRound(next(s.dealer), s.scores, s.round)
}
