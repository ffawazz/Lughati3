package com.lughati3.spite.games.bedo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lughati3.spite.history.History
import com.lughati3.spite.history.Outcome
import com.lughati3.spite.model.Card
import com.lughati3.spite.model.GameId
import com.lughati3.spite.model.SeatKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A card sliding from one place on the table to another (purely visual; the move has already happened). */
data class Flight(val id: Long, val card: Card, val faceDown: Boolean, val from: String, val to: String)

/** Names of the places a card can slide between (the screen registers where each one is). */
object Spot {
    const val SIDE = "side"
    const val GROUND = "ground"
    const val HAND = "hand"
    fun seat(i: Int) = "seat:$i"
}

data class BedoUiState(
    /** The chairs chosen on the setup screen. */
    val setup: List<SeatKind> = listOf(SeatKind.HUMAN, SeatKind.EASY),
    /** null while the setup screen is showing. */
    val game: BedoState? = null,
    /** The person whose hand is on screen (-1 until a person is about to play). */
    val viewer: Int = -1,
    /** Cover screen shown while the device is handed from one person to another. */
    val handoff: Boolean = false,
    /** A card lifted in the hand, ready to be thrown. */
    val selected: Card? = null,
    /** The card the viewer most recently took, highlighted in the hand. */
    val newCard: Card? = null,
    /**
     * How the viewer has arranged their own hand: groups of card ids, in the order they sit on screen. The game does not
     * help with this: the player decides what goes with what.
     */
    val layout: List<List<Int>> = emptyList(),
    val flight: Flight? = null,
    val message: String = "",
) {
    val isMyTurn: Boolean
        get() = game != null && !game.isOver && !handoff && game.current.isHuman && game.turn == viewer
}

class BedoViewModel(initial: BedoUiState? = null) : ViewModel() {
    private val rules = BedoRules()
    private var ais: Map<Int, BedoAi> = emptyMap()
    private var aiJob: Job? = null
    /** Each person's own arrangement, kept between turns (and between people sharing the device). */
    private val layouts = HashMap<Int, List<List<Int>>>()
    private var flightSeq = 0L

    private val _ui = MutableStateFlow(initial?.let(::withLayout) ?: BedoUiState())
    val uiState: StateFlow<BedoUiState> = _ui.asStateFlow()

    // ------------------------------------------------------------------ the hand layout

    /** Keeps the stored arrangement in step with the real hand: removes cards that left, adds new ones as their own group. */
    private fun withLayout(ui: BedoUiState): BedoUiState {
        val g = ui.game ?: return ui.copy(layout = emptyList())
        val hand = g.players.getOrNull(ui.viewer)?.hand ?: return ui.copy(layout = emptyList())
        val ids = hand.map { it.id }.toSet()
        val old = layouts[ui.viewer]
        val layout = if (old == null) {
            listOf(hand.sortedWith(compareBy({ it.isJoker }, { it.suit?.ordinal ?: 9 }, { it.rank?.value ?: 0 })).map { it.id })
        } else {
            val kept = old.map { grp -> grp.filter { it in ids } }.filter { it.isNotEmpty() }
            val known = kept.flatten().toSet()
            val fresh = hand.filter { it.id !in known }.map { listOf(it.id) }   // a card just taken: its own group
            kept + fresh
        }
        layouts[ui.viewer] = layout
        return ui.copy(layout = layout)
    }

    private fun publish(ui: BedoUiState) { _ui.value = withLayout(ui) }

    private fun relayout(change: (List<List<Int>>) -> List<List<Int>>) {
        val ui = _ui.value
        if (ui.viewer < 0) return
        val next = change(ui.layout).filter { it.isNotEmpty() }
        layouts[ui.viewer] = next
        _ui.value = ui.copy(layout = next)
    }

    /** Drop card [id] next to card [anchor], in the same group (before it, or after it). */
    fun moveCard(id: Int, anchor: Int, after: Boolean) = relayout { layout ->
        if (id == anchor) return@relayout layout
        val stripped = layout.map { grp -> grp.filter { it != id } }
        val gi = stripped.indexOfFirst { anchor in it }
        if (gi < 0) return@relayout layout
        val at = stripped[gi].indexOf(anchor) + if (after) 1 else 0
        stripped.mapIndexed { i, grp -> if (i == gi) grp.toMutableList().also { it.add(at, id) } else grp }
    }

    /** Take card [id] out of its group and start a new group of its own at group position [index]. */
    fun moveToNewGroup(id: Int, index: Int) = relayout { layout ->
        val stripped = layout.map { grp -> grp.filter { it != id } }
        val at = index.coerceIn(0, stripped.size)
        stripped.toMutableList().also { it.add(at, listOf(id)) }
    }

    /** Put the whole hand in one group, sorted (a convenience: arranging into sets is still up to the player). */
    fun sortHand(bySuit: Boolean) {
        val ui = _ui.value
        val hand = ui.game?.players?.getOrNull(ui.viewer)?.hand ?: return
        val sorted = if (bySuit) hand.sortedWith(compareBy({ it.isJoker }, { it.suit?.ordinal ?: 9 }, { it.rank?.value ?: 0 }))
        else hand.sortedWith(compareBy({ it.isJoker }, { it.rank?.value ?: 0 }, { it.suit?.ordinal ?: 9 }))
        relayout { listOf(sorted.map { it.id }) }
    }

    // ------------------------------------------------------------------ setup

    fun cycleSeat(i: Int) = _ui.update { ui -> ui.copy(setup = ui.setup.mapIndexed { j, k -> if (j == i) k.next else k }) }

    fun addSeat() = _ui.update { if (it.setup.size < BedoRules.MAX_PLAYERS) it.copy(setup = it.setup + SeatKind.EASY) else it }

    fun removeSeat(i: Int) = _ui.update {
        if (it.setup.size > BedoRules.MIN_PLAYERS) it.copy(setup = it.setup.filterIndexed { j, _ -> j != i }) else it
    }

    fun backToSetup() {
        aiJob?.cancel()
        layouts.clear()
        _ui.update { BedoUiState(setup = it.setup) }
    }

    fun startGame() {
        aiJob?.cancel()
        layouts.clear()
        val setup = _ui.value.setup
        val people = setup.count { it == SeatKind.HUMAN }
        var person = 0; var ai = 0
        val seats = setup.map { kind ->
            when (kind) {
                SeatKind.HUMAN -> Seat(if (people == 1) "You" else "Player ${++person}", null)
                SeatKind.EASY -> Seat("AI ${++ai} (Easy)", BedoLevel.EASY)
                SeatKind.HARD -> Seat("AI ${++ai} (Hard)", BedoLevel.HARD)
            }
        }
        val game = rules.newGame(seats)
        ais = seats.mapIndexedNotNull { i, s -> s.level?.let { i to BedoAi.create(it) } }.toMap()
        val only = if (people == 1) seats.indexOfFirst { it.isHuman } else -1
        publish(settle(BedoUiState(setup = setup, game = game, viewer = only), game, ""))
        advance()
    }

    // ------------------------------------------------------------------ human input

    fun onTakeGround() = humanTake(ground = true)
    fun onTakeSide() = humanTake(ground = false)

    private fun humanTake(ground: Boolean) {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn || g.phase != BedoPhase.TAKE) return
        val before = g.current.hand
        val next = (if (ground) rules.takeFromGround(g) else rules.takeFromSide(g))
        if (next == null) { say("There is nothing there to take."); return }
        if (next.isOver) { // the side pile ran out for good
            publish(ui.copy(game = next, selected = null, message = "The game is over."))
            recordIfOver(next)
            return
        }
        val taken = next.players[g.turn].hand.first { it !in before }
        val text = if (ground) "You took ${taken.label} from the ground. Now throw one card on the ground."
        else "You drew ${taken.label}. Now throw one card on the ground."
        publish(ui.copy(game = next, newCard = taken, selected = null, message = text,
            flight = flight(taken, faceDown = !ground, from = if (ground) Spot.GROUND else Spot.SIDE, to = Spot.HAND)))
    }

    /** Lift a card in your hand (tap it again to put it down). */
    fun onCardTapped(card: Card) {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn || g.phase != BedoPhase.DISCARD) return
        if (g.justTaken?.id == card.id) {
            say("You can't throw back the card you just took from the ground.")
            return
        }
        _ui.value = ui.copy(selected = if (ui.selected == card) null else card)
    }

    /** Throw the lifted card on the ground. */
    fun onThrowSelected() {
        val ui = _ui.value
        val card = ui.selected ?: return
        onDiscardCard(card)
    }

    /** Throw [card] on the ground (by dragging it there, or from the button). */
    fun onDiscardCard(card: Card) {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn || g.phase != BedoPhase.DISCARD) return
        if (g.justTaken?.id == card.id) { say("You can't throw back the card you just took from the ground."); return }
        val next = rules.discard(g, card) ?: return
        publish(settle(ui.copy(game = next, selected = null, newCard = null, flight = flight(card, false, Spot.HAND, Spot.GROUND)), next, "You threw ${card.label}."))
        advance()
    }

    /** The "Declare win" button. A false declaration is rejected and the turn simply continues. */
    fun onDeclareWin() {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn) return
        if (!rules.canDeclare(g)) {
            say("You can only declare after taking a card.")
            return
        }
        val won = rules.declareWin(g)
        if (won == null) {
            say("Declaration rejected: your 11 cards are not all arranged in sets. Keep playing — throw a card.")
            return
        }
        publish(ui.copy(game = won, selected = null, message = "You declared a win — all your cards are in sets!"))
        recordIfOver(won)
    }

    fun onHandoffConfirmed() = _ui.update { ui ->
        val g = ui.game ?: return@update ui
        withLayout(ui.copy(handoff = false, viewer = g.turn, message = turnHint(g)))
    }

    private fun say(text: String) = _ui.update { it.copy(message = text) }

    private fun flight(card: Card, faceDown: Boolean, from: String, to: String) = Flight(++flightSeq, card, faceDown, from, to)

    private fun turnHint(g: BedoState): String = when (g.phase) {
        BedoPhase.TAKE -> "Your turn: take the card on the ground, or one from the side pile."
        BedoPhase.DISCARD -> if (g.tookThisTurn) "Declare a win if all your cards are in sets, or throw one card." else "Throw one card on the ground."
        BedoPhase.OVER -> ""
    }

    /** After the turn moved on: should the device be handed to another person? */
    private fun settle(ui: BedoUiState, game: BedoState, summary: String): BedoUiState {
        if (game.isOver || !game.current.isHuman) return ui.copy(game = game, message = summary)
        val people = game.players.count { it.isHuman }
        return if (people > 1 && game.turn != ui.viewer) {
            ui.copy(game = game, handoff = true, selected = null, message = summary)
        } else {
            ui.copy(game = game, viewer = game.turn, handoff = false, message = "$summary ${turnHint(game)}".trim())
        }
    }

    // ------------------------------------------------------------------ the computer players

    private fun advance() {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            while (isActive) {
                val g = _ui.value.game ?: return@launch
                if (g.isOver || g.current.isHuman) return@launch
                delay(AI_DELAY_MS)
                val ai = ais[g.turn] ?: return@launch
                val name = g.current.name
                val seat = g.turn

                var state = g
                if (state.phase == BedoPhase.TAKE) {
                    val ground = withContext(Dispatchers.Default) { ai.wantsGround(state) }
                    val topCard = state.discard.lastOrNull()
                    val before = state.current.hand
                    state = (if (ground) rules.takeFromGround(state) else rules.takeFromSide(state)) ?: return@launch
                    if (state.isOver) { publish(_ui.value.copy(game = state, message = "The game is over.")); recordIfOver(state); return@launch }
                    val what = if (ground) "took ${topCard?.label ?: "the card"} from the ground" else "drew from the side pile"
                    val taken = state.players[seat].hand.first { it !in before }
                    val fl = flight(taken, faceDown = !ground, from = if (ground) Spot.GROUND else Spot.SIDE, to = Spot.seat(seat))
                    _ui.update { withLayout(it.copy(game = state, message = "$name $what.", flight = fl)) }
                    delay(AI_DELAY_MS)
                }
                // an AI declares as soon as all its cards are in sets (and is never wrong)
                if (rules.canDeclare(state) && BedoSets.canWin(state.current.hand)) {
                    val won = rules.declareWin(state) ?: return@launch
                    _ui.update { withLayout(it.copy(game = won, message = "$name declares a win — all its cards are in sets!")) }
                    recordIfOver(won)
                    return@launch
                }
                val thrown = withContext(Dispatchers.Default) { ai.chooseDiscard(state) }
                val after = rules.discard(state, thrown) ?: return@launch
                val fl = flight(thrown, faceDown = false, from = Spot.seat(seat), to = Spot.GROUND)
                _ui.update { withLayout(settle(it.copy(flight = fl), after, "$name threw ${thrown.label}.")) }
            }
        }
    }

    // ------------------------------------------------------------------ history

    private fun recordIfOver(g: BedoState) {
        if (!g.isOver) return
        val people = g.players.count { it.isHuman }
        val ais = g.players.filter { !it.isHuman }.joinToString(", ") { it.seat.level!!.label }
        val winner = g.winner
        val table = if (ais.isEmpty()) "$people people" else if (people == 1) "vs ${g.players.size - 1} AI ($ais)" else "$people people + ${g.players.size - people} AI"
        when {
            winner == null -> History.record(GameId.BEDO, Outcome.PLAYED, "Draw — the side pile ran out · $table", variant = table)
            people == 1 && g.players[winner].isHuman -> History.record(GameId.BEDO, Outcome.WIN, "You won $table", variant = "vs AI")
            people == 1 -> History.record(GameId.BEDO, Outcome.LOSS, "${g.players[winner].name} won $table", variant = "vs AI")
            else -> History.record(GameId.BEDO, Outcome.PLAYED, "${g.players[winner].name} won · $table", variant = table)
        }
    }

    private companion object { const val AI_DELAY_MS = 900L }
}
