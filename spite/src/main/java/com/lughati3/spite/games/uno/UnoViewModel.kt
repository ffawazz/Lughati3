package com.lughati3.spite.games.uno

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lughati3.spite.games.bedo.BedoLevel
import com.lughati3.spite.games.bedo.Seat
import com.lughati3.spite.history.History
import com.lughati3.spite.history.Outcome
import com.lughati3.spite.model.GameId
import com.lughati3.spite.model.SeatKind
import kotlin.random.Random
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

data class UnoUiState(
    val setup: List<SeatKind> = listOf(SeatKind.HUMAN, SeatKind.EASY),
    /** null while the setup screen is showing. */
    val game: UnoState? = null,
    /** The person whose hand is on screen (-1 until a person is about to play). */
    val viewer: Int = -1,
    val handoff: Boolean = false,
    /** "UNO!" pressed for the next play: needed when you play down to your last card. */
    val calledUno: Boolean = false,
    /** A Wild the person tapped: waiting for them to choose its colour. */
    val pendingWild: UnoCard? = null,
    val message: String = "",
) {
    val isMyTurn: Boolean
        get() = game != null && !game.isOver && !handoff && game.current.isHuman && game.turn == viewer
}

class UnoViewModel(initial: UnoUiState? = null, private val random: Random = Random.Default) : ViewModel() {
    private val rules = UnoRules(random)
    private var ais: Map<Int, UnoAi> = emptyMap()
    private var levels: Map<Int, BedoLevel> = emptyMap()
    private var aiJob: Job? = null

    private val _ui = MutableStateFlow(initial ?: UnoUiState())
    val uiState: StateFlow<UnoUiState> = _ui.asStateFlow()

    fun playableCards(): Set<UnoCard> = if (_ui.value.isMyTurn) rules.playable(_ui.value.game!!).toSet() else emptySet()

    // ------------------------------------------------------------------ setup

    fun cycleSeat(i: Int) = _ui.update { ui -> ui.copy(setup = ui.setup.mapIndexed { j, k -> if (j == i) k.next else k }) }
    fun addSeat() = _ui.update { if (it.setup.size < UnoRules.MAX_PLAYERS) it.copy(setup = it.setup + SeatKind.EASY) else it }
    fun removeSeat(i: Int) = _ui.update {
        if (it.setup.size > UnoRules.MIN_PLAYERS) it.copy(setup = it.setup.filterIndexed { j, _ -> j != i }) else it
    }

    fun backToSetup() {
        aiJob?.cancel()
        _ui.update { UnoUiState(setup = it.setup) }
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
        ais = seats.mapIndexedNotNull { i, s -> s.level?.let { i to UnoAi.create(it, rules, Random(random.nextLong())) } }.toMap()
        levels = seats.mapIndexedNotNull { i, s -> s.level?.let { i to it } }.toMap()
        val only = if (people == 1) seats.indexOfFirst { it.isHuman } else -1
        _ui.value = settle(UnoUiState(setup = setup, game = game, viewer = only), game, "Top card: ${game.top.label}.")
        advance()
    }

    // ------------------------------------------------------------------ a person's turn

    fun onCardTapped(card: UnoCard) {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn) return
        if (card !in rules.playable(g)) {
            say(if (card.kind == UnoKind.WILD_FOUR) "Wild Draw 4 only works when you have no ${g.color.label} card." else "${card.label} doesn't match ${g.top.label} (${g.color.label}).")
            return
        }
        if (card.isWild) { _ui.value = ui.copy(pendingWild = card); return }       // ask for the colour first
        playCard(card, null)
    }

    fun onColorChosen(color: UnoColor) {
        val ui = _ui.value
        val card = ui.pendingWild ?: return
        _ui.value = ui.copy(pendingWild = null)
        playCard(card, color)
    }

    fun cancelColorChoice() = _ui.update { it.copy(pendingWild = null) }

    fun onDraw() {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn || g.phase != UnoPhase.PLAY) return
        val next = rules.draw(g)
        if (next == null) { say("You have a card you can play, so you can't draw."); return }
        val text = if (next.phase == UnoPhase.DRAWN) "You drew ${next.drawn!!.label} — play it, or keep it and pass."
        else "You drew a card that doesn't fit. Next player."
        _ui.value = settle(ui.copy(calledUno = false), next, text)
        advance()
    }

    /** Keep the card you just drew and pass. */
    fun onKeep() {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn) return
        val next = rules.pass(g) ?: return
        _ui.value = settle(ui.copy(calledUno = false), next, "You kept the card.")
        advance()
    }

    /** "UNO!" — say it before playing your second-to-last card. */
    fun onCallUno() {
        val ui = _ui.value
        if (!ui.isMyTurn || ui.game!!.current.hand.size > 2) return
        _ui.value = ui.copy(calledUno = true, message = "UNO! Now play your card.")
    }

    private fun playCard(card: UnoCard, color: UnoColor?) {
        val ui = _ui.value
        val g = ui.game ?: return
        val name = g.current.name
        var next = rules.play(g, card, color) ?: return
        var text = describe(name, card, color, next, g)
        if (next.isOver) {
            _ui.value = ui.copy(game = next, calledUno = false, message = "$name played the last card!")
            recordIfOver(next)
            return
        }
        // forgot to say UNO on the way down to one card? the AIs at the table may notice
        if (next.players[g.turn].hand.size == 1 && !ui.calledUno && caught(g.turn)) {
            next = rules.penalty(next, g.turn, 2)
            text += " — but ${name} forgot to say UNO and is caught: draws 2!"
        } else if (next.players[g.turn].hand.size == 1) text += " — UNO!"
        _ui.value = settle(ui.copy(calledUno = false), next, text)
        advance()
    }

    /** Does an AI at the table notice that seat [who] forgot to say UNO? Easy usually misses it, Hard never does. */
    private fun caught(who: Int): Boolean =
        levels.any { (seat, level) -> seat != who && (level == BedoLevel.HARD || random.nextInt(100) < EASY_CATCH_PERCENT) }

    fun onHandoffConfirmed() = _ui.update { ui ->
        val g = ui.game ?: return@update ui
        ui.copy(handoff = false, viewer = g.turn, message = turnHint(g))
    }

    private fun say(text: String) = _ui.update { it.copy(message = text) }

    private fun turnHint(g: UnoState) = "Your turn: match ${g.color.label} or the ${g.top.label.substringAfter(' ')}, or draw."

    private fun settle(ui: UnoUiState, game: UnoState, summary: String): UnoUiState {
        if (game.isOver || !game.current.isHuman) return ui.copy(game = game, message = summary)
        val people = game.players.count { it.isHuman }
        return if (people > 1 && game.turn != ui.viewer) ui.copy(game = game, handoff = true, message = summary)
        else ui.copy(game = game, viewer = game.turn, handoff = false, message = "$summary ${turnHint(game)}".trim())
    }

    private fun describe(name: String, card: UnoCard, color: UnoColor?, after: UnoState, before: UnoState): String {
        val victim = before.players[rules.next(before, 1)].name
        val base = "$name played ${card.label}" + (color?.let { " and chose ${it.label}" } ?: "")
        return when (card.kind) {
            UnoKind.SKIP -> "$base — $victim is skipped"
            UnoKind.DRAW_TWO -> "$base — $victim draws 2"
            UnoKind.WILD_FOUR -> "$base — $victim draws 4"
            UnoKind.REVERSE -> "$base — direction reversed"
            else -> base
        } + "."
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
                val action = withContext(Dispatchers.Default) { ai.decide(g) }
                when (action) {
                    is UnoAction.Play -> {
                        var next = rules.play(g, action.card, action.color) ?: return@launch
                        var text = describe(name, action.card, action.color, next, g)
                        if (next.isOver) {
                            _ui.update { it.copy(game = next, message = "$name played the last card!") }
                            recordIfOver(next); return@launch
                        }
                        if (next.players[g.turn].hand.size == 1) text += " — UNO!"           // the AIs never forget
                        _ui.update { settle(it, next, text) }
                    }
                    UnoAction.Draw -> {
                        val next = rules.draw(g) ?: return@launch
                        _ui.update { settle(it, next, "$name drew a card.") }
                    }
                    UnoAction.Pass -> {
                        val next = rules.pass(g) ?: return@launch
                        _ui.update { settle(it, next, "$name drew and kept the card.") }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ history

    private fun recordIfOver(g: UnoState) {
        val winner = g.winner ?: return
        val people = g.players.count { it.isHuman }
        val ais = g.players.filter { !it.isHuman }.joinToString(", ") { it.seat.level!!.label }
        val table = if (ais.isEmpty()) "$people people" else if (people == 1) "vs ${g.players.size - 1} AI ($ais)" else "$people people + ${g.players.size - people} AI"
        when {
            people == 1 && g.players[winner].isHuman -> History.record(GameId.UNO, Outcome.WIN, "You won $table", variant = "vs AI")
            people == 1 -> History.record(GameId.UNO, Outcome.LOSS, "${g.players[winner].name} won $table", variant = "vs AI")
            else -> History.record(GameId.UNO, Outcome.PLAYED, "${g.players[winner].name} won · $table", variant = table)
        }
    }

    private companion object {
        const val AI_DELAY_MS = 1000L
        const val EASY_CATCH_PERCENT = 40
    }
}
