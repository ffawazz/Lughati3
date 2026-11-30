package com.lughati3.spite.games.uno

import com.lughati3.spite.games.bedo.Seat
import kotlin.random.Random

data class UnoPlayer(val seat: Seat, val hand: List<UnoCard>) {
    val name: String get() = seat.name
    val isHuman: Boolean get() = seat.isHuman
}

enum class UnoPhase {
    /** The current player must play a card or, if they can't, draw. */
    PLAY,
    /** The current player drew a card they are allowed to play: play it, or keep it and pass. */
    DRAWN,
    OVER,
}

/**
 * The table. [direction] is +1 or -1; [color] is the colour that must be matched (it differs from the top card's colour
 * after a Wild). [missing] records, for each seat, the colours they were seen to be unable to match (they drew instead):
 * everyone at the table can see that, and the Hard AI uses it.
 */
data class UnoState(
    val players: List<UnoPlayer>,
    val drawPile: List<UnoCard>,
    val discard: List<UnoCard>,
    val turn: Int,
    val direction: Int,
    val color: UnoColor,
    val phase: UnoPhase,
    val drawn: UnoCard? = null,
    val winner: Int? = null,
    val missing: List<Set<UnoColor>>,
) {
    val current: UnoPlayer get() = players[turn]
    val top: UnoCard get() = discard.last()
    val isOver: Boolean get() = phase == UnoPhase.OVER
}

/**
 * Uno as pure functions (illegal moves return null).
 *
 * Play a card that matches the top card's colour (or the colour a Wild named), its number or its symbol, or a Wild. A Wild
 * Draw Four may only be played when you hold no card of the colour to match. Skip, Reverse (with two players it is a Skip),
 * Draw Two and Wild Draw Four act on the next player. If you can't play you draw one card, which you may play at once if it
 * fits. The first player to get rid of every card wins.
 */
class UnoRules(private val random: Random = Random.Default) {

    fun newGame(seats: List<Seat>): UnoState {
        require(seats.size in MIN_PLAYERS..MAX_PLAYERS) { "Uno needs $MIN_PLAYERS to $MAX_PLAYERS players" }
        var deck = UnoDeck.create().shuffled(random)
        var cursor = 0
        val players = seats.map { seat -> UnoPlayer(seat, deck.subList(cursor, cursor + HAND).toList().also { cursor += HAND }) }
        deck = deck.drop(cursor)
        // the starting card is never a Wild Draw Four: those go back into the deck
        var start = deck.first()
        deck = deck.drop(1)
        while (start.kind == UnoKind.WILD_FOUR) {
            deck = (deck + start).shuffled(random)
            start = deck.first(); deck = deck.drop(1)
        }
        var state = UnoState(
            players = players, drawPile = deck, discard = listOf(start), turn = random.nextInt(seats.size), direction = 1,
            color = start.color ?: UnoColor.entries.random(random), phase = UnoPhase.PLAY, missing = seats.map { emptySet() },
        )
        // the starting card acts on the first player
        state = when (start.kind) {
            UnoKind.SKIP -> state.copy(turn = next(state, 1))
            UnoKind.REVERSE -> if (seats.size == 2) state.copy(turn = next(state, 1)) else state.copy(direction = -1)
            UnoKind.DRAW_TWO -> penalty(state, state.turn, 2).let { it.copy(turn = next(it, 1)) }
            else -> state
        }
        return state
    }

    // ------------------------------------------------------------------ what can be played

    fun canPlay(s: UnoState, card: UnoCard, hand: List<UnoCard>): Boolean {
        if (card.kind == UnoKind.WILD) return true
        if (card.kind == UnoKind.WILD_FOUR) return hand.none { it.color == s.color }
        val top = s.top
        if (card.color == s.color) return true
        if (card.kind != UnoKind.NUMBER) return top.kind == card.kind                   // the same symbol on another colour
        return top.kind == UnoKind.NUMBER && top.number == card.number                  // the same number on another colour
    }

    /** The cards the current player may play right now. */
    fun playable(s: UnoState): List<UnoCard> {
        if (s.isOver) return emptyList()
        val hand = s.current.hand
        if (s.phase == UnoPhase.DRAWN) return listOfNotNull(s.drawn?.takeIf { it in hand && canPlay(s, it, hand) })
        return hand.filter { canPlay(s, it, hand) }
    }

    // ------------------------------------------------------------------ moves

    /** Play [card]; a Wild needs [chosenColor]. */
    fun play(s: UnoState, card: UnoCard, chosenColor: UnoColor? = null): UnoState? {
        if (s.isOver || card !in playable(s)) return null
        if (card.isWild && chosenColor == null) return null
        val me = s.current
        val hand = me.hand - card
        var next = s.copy(
            players = s.players.mapIndexed { i, p -> if (i == s.turn) p.copy(hand = hand) else p },
            discard = s.discard + card,
            color = chosenColor ?: card.color!!,
            phase = UnoPhase.PLAY, drawn = null,
            missing = s.missing.mapIndexed { i, m -> if (i == s.turn && card.color != null) m - card.color else m },
        )
        if (hand.isEmpty()) return next.copy(phase = UnoPhase.OVER, winner = s.turn)
        val n = s.players.size
        return when (card.kind) {
            UnoKind.NUMBER, UnoKind.WILD -> next.copy(turn = next(next, 1))
            UnoKind.SKIP -> next.copy(turn = next(next, 2))
            UnoKind.REVERSE ->
                if (n == 2) next.copy(direction = -next.direction, turn = next(next, 2))    // with two players a Reverse is a Skip
                else next.copy(direction = -next.direction).let { it.copy(turn = next(it, 1)) }
            UnoKind.DRAW_TWO -> penalty(next, next(next, 1), 2).let { it.copy(turn = next(it, 2)) }
            UnoKind.WILD_FOUR -> penalty(next, next(next, 1), 4).let { it.copy(turn = next(it, 2)) }
        }
    }

    /** Draw a card (only when nothing can be played). If it fits it may be played; otherwise the turn passes. */
    fun draw(s: UnoState): UnoState? {
        if (s.phase != UnoPhase.PLAY || playable(s).isNotEmpty()) return null
        val (after, card) = take(s, s.turn)
        val missing = after.missing.mapIndexed { i, m -> if (i == s.turn) m + s.color else m }
        val withMissing = after.copy(missing = missing)
        if (card == null) return withMissing.copy(turn = next(withMissing, 1))          // nothing left to draw
        return if (canPlay(withMissing, card, withMissing.current.hand)) withMissing.copy(phase = UnoPhase.DRAWN, drawn = card)
        else withMissing.copy(turn = next(withMissing, 1))
    }

    /** Keep the card you just drew and pass the turn. */
    fun pass(s: UnoState): UnoState? =
        if (s.phase == UnoPhase.DRAWN) s.copy(phase = UnoPhase.PLAY, drawn = null, turn = next(s, 1)) else null

    /** Seat [seat] draws [n] cards (a Draw Two/Four, or a penalty for forgetting to say Uno). */
    fun penalty(s: UnoState, seat: Int, n: Int): UnoState {
        var state = s
        repeat(n) { state = take(state, seat).first }
        return state
    }

    // ------------------------------------------------------------------ helpers

    fun next(s: UnoState, steps: Int): Int = Math.floorMod(s.turn + s.direction * steps, s.players.size)

    /** Takes one card for [seat], rebuilding the draw pile from the discard when it runs out. */
    private fun take(s: UnoState, seat: Int): Pair<UnoState, UnoCard?> {
        var pile = s.drawPile
        var discard = s.discard
        if (pile.isEmpty() && discard.size > 1) {
            pile = discard.dropLast(1).shuffled(random)
            discard = discard.takeLast(1)
        }
        if (pile.isEmpty()) return s to null
        val card = pile.last()
        val state = s.copy(
            drawPile = pile.dropLast(1), discard = discard,
            players = s.players.mapIndexed { i, p -> if (i == seat) p.copy(hand = p.hand + card) else p },
        )
        return state to card
    }

    companion object {
        const val MIN_PLAYERS = 2
        const val MAX_PLAYERS = 6
        const val HAND = 7
    }
}
