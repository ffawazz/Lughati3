package com.lughati3.spite.games.uno

import com.lughati3.spite.games.bedo.BedoLevel
import kotlin.random.Random

sealed interface UnoAction {
    data class Play(val card: UnoCard, val color: UnoColor?) : UnoAction
    data object Draw : UnoAction
    /** Keep the card just drawn and pass. */
    data object Pass : UnoAction
}

/** A computer player for Uno. It only uses what everyone at the table can see. */
interface UnoAi {
    fun decide(s: UnoState): UnoAction

    companion object {
        fun create(level: BedoLevel, rules: UnoRules, random: Random = Random.Default): UnoAi = when (level) {
            BedoLevel.EASY -> EasyUnoAi(rules, random)
            BedoLevel.HARD -> HardUnoAi(rules)
        }
    }
}

private fun colorCount(hand: List<UnoCard>, color: UnoColor) = hand.count { it.color == color }

/** Easy: a casual player. It plays any legal card at random (Wilds included) and names a random colour. */
class EasyUnoAi(private val rules: UnoRules, private val random: Random = Random.Default) : UnoAi {
    override fun decide(s: UnoState): UnoAction {
        val playable = rules.playable(s)
        if (playable.isEmpty()) return if (s.phase == UnoPhase.DRAWN) UnoAction.Pass else UnoAction.Draw
        val card = playable.random(random)
        return UnoAction.Play(card, if (card.isWild) UnoColor.entries.random(random) else null)
    }
}

/**
 * Hard: plays the way a careful person does.
 *  - It aims to leave the table on a colour the next player was seen unable to match, and sheds the colours it holds
 *    least of first (so it is not stuck with stray cards).
 *  - It hoards Wilds for when it is stuck, and saves Skip / Draw Two / Draw Four to hit the next player when they are
 *    close to going out.
 *  - It never wastes a Reverse when the player behind it is the dangerous one.
 */
/** The weights behind Hard's choices (the defaults were tuned by playing games against Easy). */
data class UnoWeights(
    val colorWeight: Double = -3.0,
    val missingBonus: Double = 4.0,
    val action: Double = 2.0,
    val dangerAction: Double = 14.0,
    val wildPenalty: Double = -20.0,
    val wildFourPenalty: Double = -20.0,
    val weightWeight: Double = 0.05,
    val number: Double = 1.0,
    /** Value per card left in hand that could be played next turn (matches the colour we leave, or this card's number/symbol). */
    val flex: Double = 0.0,
)

class HardUnoAi(private val rules: UnoRules, private val w: UnoWeights = UnoWeights()) : UnoAi {

    override fun decide(s: UnoState): UnoAction {
        val playable = rules.playable(s)
        if (playable.isEmpty()) return if (s.phase == UnoPhase.DRAWN) UnoAction.Pass else UnoAction.Draw
        val me = s.current.hand
        val best = playable.maxBy { score(s, it, me) }
        // a card just drawn: a Wild is kept for later unless it is useful right now
        if (s.phase == UnoPhase.DRAWN && best.isWild && me.size > 3 && opponentsClose(s) == null) return UnoAction.Pass
        val rest = me - best
        return UnoAction.Play(best, if (best.isWild) chooseColor(s, rest) else null)
    }

    /** The lowest hand size among the opponents, if somebody is at 2 cards or fewer (about to win). */
    private fun opponentsClose(s: UnoState): Int? =
        s.players.indices.filter { it != s.turn }.map { s.players[it].hand.size }.filter { it <= 2 }.minOrNull()

    private fun chooseColor(s: UnoState, rest: List<UnoCard>): UnoColor {
        val nextMissing = s.missing[rules.next(s, 1)]
        // name the colour we hold most of (so the cards we keep stay playable), and one the next player could not match
        return UnoColor.entries.maxBy { colorCount(rest, it) * 3.0 + if (it in nextMissing) 4.0 else 0.0 }
    }

    private fun score(s: UnoState, card: UnoCard, hand: List<UnoCard>): Double {
        val rest = hand - card
        val n = s.players.size
        val nextSeat = rules.next(s, 1)
        val nextCount = s.players[nextSeat].hand.size
        val nextMissing = s.missing[nextSeat]
        val prevCount = s.players[Math.floorMod(s.turn - s.direction, n)].hand.size

        val newColor = if (card.isWild) chooseColor(s, rest) else card.color!!
        var score = colorCount(rest, newColor) * w.colorWeight
        if (w.flex != 0.0) {
            val follow = rest.count { it.isWild || it.color == newColor || (it.kind == card.kind && (card.kind != UnoKind.NUMBER || it.number == card.number)) }
            score += follow * w.flex
        }
        if (newColor in nextMissing) score += w.missingBonus
        score += card.weight * w.weightWeight                     // slightly prefer getting rid of heavy cards

        when (card.kind) {
            UnoKind.NUMBER -> score += w.number
            UnoKind.SKIP, UnoKind.DRAW_TWO -> score += if (nextCount <= 2) w.dangerAction else w.action
            UnoKind.REVERSE -> score += when {
                n == 2 -> if (nextCount <= 2) w.dangerAction else w.action       // a Reverse is a Skip with two players
                prevCount < nextCount && prevCount <= 2 -> -6.0   // it would hand the turn to the dangerous player
                nextCount <= 2 -> 8.0                             // it moves the danger away from us
                else -> 1.0
            }
            UnoKind.WILD -> score += if (rest.isEmpty() || nextCount <= 2 || playableCount(s) == 1) 0.0 else w.wildPenalty
            UnoKind.WILD_FOUR -> score += if (rest.isEmpty() || nextCount <= 2) w.dangerAction + 2 else if (playableCount(s) == 1) 0.0 else w.wildFourPenalty
        }
        return score
    }

    private fun playableCount(s: UnoState) = rules.playable(s).size
}
