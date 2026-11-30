package com.lughati3.spite.games.bedo

import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Deck
import kotlin.random.Random

enum class BedoLevel(val label: String) { EASY("Easy"), HARD("Hard") }

/** One chair at the table: a person (level == null) or a computer player. */
data class Seat(val name: String, val level: BedoLevel?) {
    val isHuman: Boolean get() = level == null
}

data class BedoPlayer(val seat: Seat, val hand: List<Card>) {
    val name: String get() = seat.name
    val isHuman: Boolean get() = seat.isHuman
}

enum class BedoPhase {
    /** The current player must take a card: the last one thrown on the ground, or one from the side pile. */
    TAKE,
    /** The current player holds one card too many and must throw one on the ground. */
    DISCARD,
    OVER,
}

/**
 * The whole table.
 *  - [drawPile]: the "side" cards, face down; the last element is the top.
 *  - [discard]: the "ground"; the last element is the latest card thrown.
 *  - [justTaken]: the card taken from the ground this turn; it may not be thrown straight back.
 *  - [tookThisTurn]: a card has been taken this turn; only then can a win be declared.
 *  - [known]: per seat, the cards that player took from the ground and still holds (everybody saw them).
 */
data class BedoState(
    val players: List<BedoPlayer>,
    val drawPile: List<Card>,
    val discard: List<Card>,
    val turn: Int,
    val phase: BedoPhase,
    val justTaken: Card? = null,
    /** The current player has taken a card this turn (so they now hold 11 and may declare a win). */
    val tookThisTurn: Boolean = false,
    val known: List<List<Card>>,
    val winner: Int? = null,
    val reshuffles: Int = 0,
    val turnsPlayed: Int = 0,
) {
    val current: BedoPlayer get() = players[turn]
    val isOver: Boolean get() = phase == BedoPhase.OVER
    /** The game ended with nobody winning (the side pile ran out too many times). */
    val isDraw: Boolean get() = isOver && winner == null
}

/**
 * The rules of Bedo as pure functions. Illegal moves return null.
 *
 * Two decks plus 4 Jokers (108 cards). Everyone gets 10 cards, except the player who starts, who gets 11 and
 * begins by throwing one on the ground. After that a turn is: take the card the previous player threw OR the top of
 * the side pile, then either declare a win (all 11 cards in sets; a false declaration is rejected) or throw one card
 * on the ground.
 */
class BedoRules(private val random: Random = Random.Default) {

    fun newGame(seats: List<Seat>): BedoState {
        require(seats.size in MIN_PLAYERS..MAX_PLAYERS) { "Bedo needs $MIN_PLAYERS to $MAX_PLAYERS players" }
        val deck = Deck.create().shuffled(random)
        val first = random.nextInt(seats.size)
        var cursor = 0
        val players = seats.mapIndexed { i, seat ->
            val n = if (i == first) START_HAND + 1 else START_HAND
            BedoPlayer(seat, deck.subList(cursor, cursor + n).toList().also { cursor += n })
        }
        return BedoState(
            players = players,
            drawPile = deck.subList(cursor, deck.size).toList(),
            discard = emptyList(),
            turn = first,
            phase = BedoPhase.DISCARD, // the first player holds 11 and must throw a card before anything else
            known = seats.map { emptyList() },
        )
    }

    /** Take the card the previous player threw on the ground. */
    fun takeFromGround(s: BedoState): BedoState? {
        if (s.phase != BedoPhase.TAKE) return null
        val card = s.discard.lastOrNull() ?: return null
        val taken = s.copy(
            discard = s.discard.dropLast(1),
            justTaken = card,
            known = s.known.mapIndexed { i, k -> if (i == s.turn) k + card else k },
        ).withHand(s.turn, s.current.hand + card)
        return afterTaking(taken)
    }

    /** Take the top card of the side pile (reshuffling the ground into it if it has run out). */
    fun takeFromSide(s: BedoState): BedoState? {
        if (s.phase != BedoPhase.TAKE) return null
        var state = s
        if (state.drawPile.isEmpty()) {
            val pile = state.discard.dropLast(1)
            if (pile.isEmpty() || state.reshuffles >= MAX_RESHUFFLES) {
                return state.copy(phase = BedoPhase.OVER, winner = null) // nothing left to draw: a draw
            }
            state = state.copy(drawPile = pile.shuffled(random), discard = state.discard.takeLast(1), reshuffles = state.reshuffles + 1)
        }
        val card = state.drawPile.last()
        val taken = state.copy(drawPile = state.drawPile.dropLast(1), justTaken = null)
            .withHand(state.turn, state.current.hand + card)
        return afterTaking(taken)
    }

    /**
     * After taking a card the player holds 11. Nothing happens automatically: they may [declareWin] if all 11 are in
     * sets, otherwise they must throw one card.
     */
    private fun afterTaking(s: BedoState): BedoState = s.copy(phase = BedoPhase.DISCARD, tookThisTurn = true)

    /** Can the current player declare a win right now (after taking a card, before throwing)? */
    fun canDeclare(s: BedoState): Boolean = s.phase == BedoPhase.DISCARD && s.tookThisTurn

    /**
     * The current player declares that all 11 cards are arranged in sets. If they really are, the game is won; if not the
     * declaration is rejected (null) and nothing changes — the player still has to throw a card.
     */
    fun declareWin(s: BedoState): BedoState? {
        if (!canDeclare(s)) return null
        return if (BedoSets.canWin(s.current.hand)) s.copy(phase = BedoPhase.OVER, winner = s.turn) else null
    }

    /** Throw [card] on the ground; the turn passes to the next player. */
    fun discard(s: BedoState, card: Card): BedoState? {
        if (s.phase != BedoPhase.DISCARD) return null
        if (card !in s.current.hand) return null
        if (s.justTaken != null && card.id == s.justTaken.id) return null // no throwing back what you just took
        val next = (s.turn + 1) % s.players.size
        return s.copy(
            discard = s.discard + card,
            known = s.known.mapIndexed { i, k -> if (i == s.turn) k.filter { it.id != card.id } else k },
            turn = next,
            phase = BedoPhase.TAKE,
            justTaken = null,
            tookThisTurn = false,
            turnsPlayed = s.turnsPlayed + 1,
        ).withHand(s.turn, s.current.hand - card)
    }

    /** The cards the current player may throw (everything except a card just taken from the ground). */
    fun discardable(s: BedoState): List<Card> =
        if (s.phase != BedoPhase.DISCARD) emptyList() else s.current.hand.filter { it.id != s.justTaken?.id }

    private fun BedoState.withHand(seat: Int, hand: List<Card>): BedoState =
        copy(players = players.mapIndexed { i, p -> if (i == seat) p.copy(hand = hand) else p })

    companion object {
        const val MIN_PLAYERS = 2
        const val MAX_PLAYERS = 5
        const val START_HAND = 10
        /** The side pile may be rebuilt from the ground this many times; after that the game is a draw. */
        const val MAX_RESHUFFLES = 3
    }
}
