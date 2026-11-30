package com.lughati3.spite.games.rummikub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lughati3.spite.games.bedo.BedoLevel
import com.lughati3.spite.games.bedo.Seat
import com.lughati3.spite.history.History
import com.lughati3.spite.history.Outcome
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

data class RUiState(
    val setup: List<SeatKind> = listOf(SeatKind.HUMAN, SeatKind.EASY),
    /** null while the setup screen is showing. */
    val game: RState? = null,
    /** The person whose rack is on screen (-1 until a person is about to play). */
    val viewer: Int = -1,
    val handoff: Boolean = false,
    /** The table as the current person is arranging it this turn (starts as the real table). */
    val workBoard: List<List<RTile>> = emptyList(),
    /** Their rack as it will be if the arrangement is kept. */
    val workRack: List<RTile> = emptyList(),
    /** Ids of the tiles picked up, to be moved with the next tap on a meld. */
    val selected: Set<Int> = emptySet(),
    val message: String = "",
) {
    val isMyTurn: Boolean
        get() = game != null && !game.isOver && !handoff && game.current.isHuman && game.turn == viewer

    /** Tiles that were on the table when the turn began (they can never go back to the rack). */
    val tableIds: Set<Int> get() = game?.board?.flatten()?.map { it.id }?.toSet() ?: emptySet()
}

class RummikubViewModel(initial: RUiState? = null) : ViewModel() {
    private val rules = RummikubRules()
    private var ais: Map<Int, RummikubAi> = emptyMap()
    private var aiJob: Job? = null

    private val _ui = MutableStateFlow(initial ?: RUiState())
    val uiState: StateFlow<RUiState> = _ui.asStateFlow()

    // ------------------------------------------------------------------ setup

    fun cycleSeat(i: Int) = _ui.update { ui -> ui.copy(setup = ui.setup.mapIndexed { j, k -> if (j == i) k.next else k }) }
    fun addSeat() = _ui.update { if (it.setup.size < RummikubRules.MAX_PLAYERS) it.copy(setup = it.setup + SeatKind.EASY) else it }
    fun removeSeat(i: Int) = _ui.update {
        if (it.setup.size > RummikubRules.MIN_PLAYERS) it.copy(setup = it.setup.filterIndexed { j, _ -> j != i }) else it
    }

    fun backToSetup() {
        aiJob?.cancel()
        _ui.update { RUiState(setup = it.setup) }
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
        ais = seats.mapIndexedNotNull { i, s -> s.level?.let { i to RummikubAi.create(it) } }.toMap()
        val only = if (people == 1) seats.indexOfFirst { it.isHuman } else -1
        _ui.value = settle(RUiState(setup = setup, game = game, viewer = only), game, "")
        advance()
    }

    // ------------------------------------------------------------------ arranging the table (a person's turn)

    fun onTileTapped(tile: RTile) = _ui.update { ui ->
        if (!ui.isMyTurn) ui else ui.copy(selected = if (tile.id in ui.selected) ui.selected - tile.id else ui.selected + tile.id)
    }

    /** Move every picked-up tile into the meld at [index]. */
    fun onMeldTapped(index: Int) = moveSelected(destination = index)

    /** Move every picked-up tile into a brand new meld. */
    fun onNewMeld() = moveSelected(destination = null)

    private fun moveSelected(destination: Int?) {
        val ui = _ui.value
        if (!ui.isMyTurn || ui.selected.isEmpty()) return
        val picked = (ui.workBoard.flatten() + ui.workRack).filter { it.id in ui.selected }
        val target = destination?.let { ui.workBoard.getOrNull(it) }
        // take the picked tiles out of wherever they are
        val stripped = ui.workBoard.map { meld -> meld.filter { it.id !in ui.selected } }
        val board = if (destination == null) stripped + listOf(picked)
        else stripped.mapIndexed { i, meld -> if (i == destination) meld + picked else meld }
        if (destination != null && target == null) return
        _ui.value = ui.copy(
            workBoard = board.filter { it.isNotEmpty() },
            workRack = ui.workRack.filter { it.id !in ui.selected },
            selected = emptySet(),
            message = "",
        )
    }

    /** Take tiles you placed this turn back to your rack (tiles that were already on the table must stay there). */
    fun onToRack() {
        val ui = _ui.value
        if (!ui.isMyTurn || ui.selected.isEmpty()) return
        val table = ui.tableIds
        val back = ui.selected.filter { it !in table }.toSet()
        if (back.isEmpty()) { say("Tiles that were on the table can't go back to your rack."); return }
        val tiles = ui.workBoard.flatten().filter { it.id in back }
        _ui.value = ui.copy(
            workBoard = ui.workBoard.map { m -> m.filter { it.id !in back } }.filter { it.isNotEmpty() },
            workRack = ui.workRack + tiles,
            selected = ui.selected - back,
            message = if (ui.selected.size > back.size) "Only the tiles you placed this turn went back." else "",
        )
    }

    /** Undo everything done this turn. */
    fun onReset() {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn) return
        _ui.value = ui.copy(workBoard = g.board, workRack = g.current.rack, selected = emptySet(), message = "Table put back as it was.")
    }

    /** Why the current arrangement can't be played yet (null = it can). */
    fun problem(ui: RUiState): String? {
        val g = ui.game ?: return null
        if (ui.workBoard == g.board && ui.workRack == g.current.rack) return null // nothing changed yet
        return rules.check(g, ui.workBoard, ui.workRack)
    }

    fun onEndTurn() {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn) return
        when (val r = rules.play(g, ui.workBoard, ui.workRack)) {
            is TurnResult.Invalid -> say(r.reason)
            is TurnResult.Ok -> {
                val next = r.state
                _ui.value = settle(ui.copy(selected = emptySet()), next, if (next.isOver) "All your tiles are on the table!" else "Turn played.")
                recordIfOver(next)
                advance()
            }
        }
    }

    fun onDraw() {
        val ui = _ui.value
        val g = ui.game ?: return
        if (!ui.isMyTurn) return
        val drew = g.pool.isNotEmpty()
        val next = rules.draw(g)
        _ui.value = settle(ui.copy(selected = emptySet()), next, if (drew) "You drew a tile." else "No tiles left to draw — you pass.")
        recordIfOver(next)
        advance()
    }

    fun onHandoffConfirmed() = _ui.update { ui ->
        val g = ui.game ?: return@update ui
        ui.copy(handoff = false, viewer = g.turn, workBoard = g.board, workRack = g.current.rack, message = turnHint(g))
    }

    private fun say(text: String) = _ui.update { it.copy(message = text) }

    private fun turnHint(g: RState): String =
        if (!g.current.hasMelded) "Your turn. To open, play 30+ points from your own tiles — or draw a tile."
        else "Your turn: arrange the table and play tiles, or draw a tile."

    /** After the turn moved on: reset the working copy, and hand the device over if another person is next. */
    private fun settle(ui: RUiState, game: RState, summary: String): RUiState {
        val shown = ui.copy(game = game, workBoard = game.board, workRack = game.current.rack.takeIf { game.current.isHuman } ?: emptyList(), selected = emptySet())
        if (game.over || !game.current.isHuman) {
            val viewerRack = game.players.getOrNull(ui.viewer)?.rack ?: emptyList()
            return shown.copy(workRack = viewerRack, message = summary)
        }
        val people = game.players.count { it.isHuman }
        return if (people > 1 && game.turn != ui.viewer) shown.copy(handoff = true, message = summary)
        else shown.copy(viewer = game.turn, handoff = false, message = "$summary ${turnHint(game)}".trim())
    }

    // ------------------------------------------------------------------ the computer players

    private fun advance() {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            while (isActive) {
                val g = _ui.value.game ?: return@launch
                if (g.over || g.current.isHuman) return@launch
                delay(AI_DELAY_MS)
                val ai = ais[g.turn] ?: return@launch
                val name = g.current.name
                val action = withContext(Dispatchers.Default) { ai.decide(g) }

                var next: RState? = null
                var text = ""
                if (action is RAction.Play) {
                    when (val r = rules.play(g, action.board, action.rack)) {
                        is TurnResult.Ok -> { next = r.state; text = "$name played ${g.current.rack.size - action.rack.size} tile(s)." }
                        is TurnResult.Invalid -> { /* an AI bug must never stall the game: it just draws instead */ }
                    }
                }
                if (next == null) { next = rules.draw(g); text = "$name drew a tile." }
                val done = next
                _ui.update { settle(it, done, text) }
                recordIfOver(done)
            }
        }
    }

    // ------------------------------------------------------------------ history

    private fun recordIfOver(g: RState) {
        if (!g.over) return
        val people = g.players.count { it.isHuman }
        val ais = g.players.filter { !it.isHuman }.joinToString(", ") { it.seat.level!!.label }
        val winner = g.winner
        val table = if (ais.isEmpty()) "$people people" else if (people == 1) "vs ${g.players.size - 1} AI ($ais)" else "$people people + ${g.players.size - people} AI"
        when {
            winner == null -> History.record(GameId.RUMMIKUB, Outcome.PLAYED, "Draw · $table", variant = table)
            people == 1 && g.players[winner].isHuman -> History.record(GameId.RUMMIKUB, Outcome.WIN, "You won $table", variant = "vs AI")
            people == 1 -> History.record(GameId.RUMMIKUB, Outcome.LOSS, "${g.players[winner].name} won $table", variant = "vs AI")
            else -> History.record(GameId.RUMMIKUB, Outcome.PLAYED, "${g.players[winner].name} won · $table", variant = table)
        }
    }

    private companion object { const val AI_DELAY_MS = 1200L }
}
