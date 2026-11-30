package com.lughati3.spite.games.bedo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lughati3.spite.history.History
import com.lughati3.spite.history.Outcome
import com.lughati3.spite.model.Card
import com.lughati3.spite.model.GameId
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

/** What kind of player sits on a chair when setting up a game. */
enum class SeatKind(val label: String) {
    HUMAN("Person"), EASY("AI · Easy"), HARD("AI · Hard");

    val next: SeatKind get() = entries[(ordinal + 1) % entries.size]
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
    val selected: Card? = null,
    /** The card the viewer most recently took, highlighted in the hand. */
    val newCard: Card? = null,
    val message: String = "",
) {
    val isMyTurn: Boolean
        get() = game != null && !game.isOver && !handoff && game.current.isHuman && game.turn == viewer
}

class BedoViewModel(initial: BedoUiState? = null) : ViewModel() {
    private val rules = BedoRules()
    private var ais: Map<Int, BedoAi> = emptyMap()
    private var aiJob: Job? = null

    private val _ui = MutableStateFlow(initial ?: BedoUiState())
    val uiState: StateFlow<BedoUiState> = _ui.asStateFlow()

    // ------------------------------------------------------------------ setup

    fun cycleSeat(i: Int) = _ui.update { ui -> ui.copy(setup = ui.setup.mapIndexed { j, k -> if (j == i) k.next else k }) }

    fun addSeat() = _ui.update { if (it.setup.size < BedoRules.MAX_PLAYERS) it.copy(setup = it.setup + SeatKind.EASY) else it }

    fun removeSeat(i: Int) = _ui.update {
        if (it.setup.size > BedoRules.MIN_PLAYERS) it.copy(setup = it.setup.filterIndexed { j, _ -> j != i }) else it
    }

    fun backToSetup() {
        aiJob?.cancel()
        _ui.update { BedoUiState(setup = it.setup) }
    }

    fun startGame() {
        aiJob?.cancel()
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
        _ui.value = settle(BedoUiState(setup = setup, game = game, viewer = only), game, "")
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
        val taken = next.players[g.turn].hand.firstOrNull { it !in before }
        val text = when {
            next.isOver && next.winner == g.turn -> "All your cards are in sets!"
            next.isOver -> "The game is over."
            ground -> "You took ${taken?.label ?: "the card"} from the ground. Now throw one card on the ground."
            else -> "You drew ${taken?.label ?: "a card"}. Now throw one card on the ground."
        }
        _ui.value = ui.copy(game = next, newCard = taken, selected = null, message = text)
        recordIfOver(next)
    }

    /** First tap selects a card, tapping the selected card again throws it. */
    fun onCardTapped(card: Card) {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn || g.phase != BedoPhase.DISCARD) return
        if (g.justTaken?.id == card.id) {
            say("You can't throw back the card you just took from the ground.")
            return
        }
        if (ui.selected == card) throwCard(card) else _ui.value = ui.copy(selected = card)
    }

    fun onThrowSelected() {
        val ui = _ui.value
        val card = ui.selected ?: return
        if (ui.isMyTurn && ui.game?.phase == BedoPhase.DISCARD) throwCard(card)
    }

    private fun throwCard(card: Card) {
        val ui = _ui.value
        val g = ui.game ?: return
        val next = rules.discard(g, card) ?: return
        _ui.value = settle(ui.copy(game = next, selected = null, newCard = null), next, "You threw ${card.label}.")
        advance()
    }

    fun onHandoffConfirmed() = _ui.update { ui ->
        val g = ui.game ?: return@update ui
        ui.copy(handoff = false, viewer = g.turn, message = turnHint(g))
    }

    private fun say(text: String) = _ui.update { it.copy(message = text) }

    private fun turnHint(g: BedoState): String = when (g.phase) {
        BedoPhase.TAKE -> "Your turn: take the card on the ground, or one from the side pile."
        BedoPhase.DISCARD -> "Throw one card on the ground."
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

                var state = g
                if (state.phase == BedoPhase.TAKE) {
                    val ground = withContext(Dispatchers.Default) { ai.wantsGround(state) }
                    val topCard = state.discard.lastOrNull()
                    state = (if (ground) rules.takeFromGround(state) else rules.takeFromSide(state)) ?: return@launch
                    val what = if (ground) "took ${topCard?.label ?: "the card"} from the ground" else "drew from the side pile"
                    _ui.update { it.copy(game = state, message = "$name $what.") }
                    if (state.isOver) { recordIfOver(state); return@launch }
                    delay(AI_DELAY_MS)
                }
                val thrown = withContext(Dispatchers.Default) { ai.chooseDiscard(state) }
                val after = rules.discard(state, thrown) ?: return@launch
                _ui.update { settle(it, after, "$name threw ${thrown.label}.") }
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
