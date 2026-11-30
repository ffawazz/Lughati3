package com.lughati3.spite.games.baloot

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lughati3.spite.history.History
import com.lughati3.spite.history.Outcome
import com.lughati3.spite.model.Card
import com.lughati3.spite.model.GameId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Seat 0 is you; going counter-clockwise: right, your partner across the table, left. */
val BALOOT_SEATS = listOf("You", "Right", "Partner", "Left")

data class BalootUiState(
    val game: BalootState,
    val level: BalootLevel = BalootLevel.HARD,
    val selected: Card? = null,
    val message: String = "",
) {
    val myBid: Boolean get() = game.phase == BalootPhase.BIDDING && game.bidTurn == 0
    val myTurn: Boolean get() = game.phase == BalootPhase.PLAYING && game.turn == 0
}

class BalootViewModel(private val random: Random = Random.Default) : ViewModel() {
    private val rules = BalootRules(random)
    private var ai: BalootAi = BalootAi.create(BalootLevel.HARD, rules, random)
    private var job: Job? = null
    private var recorded = false

    private val _ui = MutableStateFlow(fresh(rules.newRound(random.nextInt(4)), BalootLevel.HARD))
    val uiState: StateFlow<BalootUiState> = _ui.asStateFlow()

    init { advance() }

    private fun fresh(g: BalootState, level: BalootLevel) = BalootUiState(g, level, message = hint(g))

    private fun hint(g: BalootState): String = when (g.phase) {
        BalootPhase.BIDDING -> if (g.bidTurn == 0) "Your bid: Hakam, Sun or Pass." else "${BALOOT_SEATS[g.bidTurn]} is bidding…"
        BalootPhase.PLAYING -> if (g.turn == 0) "Your turn: tap a card, then tap it again to play." else ""
        else -> ""
    }

    fun newGame() {
        job?.cancel(); recorded = false
        _ui.value = fresh(rules.newRound(random.nextInt(4)), _ui.value.level)
        advance()
    }

    fun toggleLevel() {
        val level = if (_ui.value.level == BalootLevel.HARD) BalootLevel.EASY else BalootLevel.HARD
        ai = BalootAi.create(level, rules, random)
        job?.cancel(); recorded = false
        _ui.value = fresh(rules.newRound(random.nextInt(4)), level)
        advance()
    }

    fun legalCards(): Set<Card> = if (_ui.value.myTurn) rules.legalPlays(_ui.value.game, 0).toSet() else emptySet()
    fun legalBids(): List<BalootBid> = if (_ui.value.myBid) rules.legalBids(_ui.value.game) else emptyList()

    fun onBid(bid: BalootBid) {
        val ui = _ui.value
        if (!ui.myBid) return
        val next = rules.bid(ui.game, bid) ?: return
        _ui.value = ui.copy(game = next, message = hint(next))
        advance()
    }

    fun onCardTapped(card: Card) {
        val ui = _ui.value
        if (!ui.myTurn) return
        if (card !in rules.legalPlays(ui.game, 0)) {
            _ui.value = ui.copy(message = illegalReason(ui.game))
            return
        }
        if (ui.selected != card) { _ui.value = ui.copy(selected = card, message = ""); return }
        val next = rules.play(ui.game, card) ?: return
        _ui.value = ui.copy(game = next, selected = null, message = "")
        advance()
    }

    private fun illegalReason(g: BalootState): String {
        val lead = g.trick.first().card.suit!!.symbol
        return if (g.contract == Contract.HAKAM) "Follow suit ($lead); with none you must trump (and over-trump) unless your partner is winning."
        else "You must follow suit ($lead) if you can."
    }

    fun nextRound() {
        val g = _ui.value.game
        if (g.phase != BalootPhase.ROUND_OVER) return
        _ui.value = fresh(rules.nextRound(g), _ui.value.level)
        advance()
    }

    private fun advance() {
        job?.cancel()
        job = viewModelScope.launch {
            while (isActive) {
                val g = _ui.value.game
                when (g.phase) {
                    BalootPhase.BIDDING -> {
                        if (g.bidTurn == 0) { _ui.value = _ui.value.copy(message = hint(g)); return@launch }
                        delay(AI_DELAY_MS)
                        val seat = g.bidTurn
                        val bid = ai.bid(g, seat)
                        val next = rules.bid(g, bid) ?: return@launch
                        _ui.value = _ui.value.copy(game = next, message = "${BALOOT_SEATS[seat]}: ${bidText(bid)}")
                    }
                    BalootPhase.REDEAL -> {
                        _ui.value = _ui.value.copy(message = "Everyone passed — redealing.")
                        delay(PICKUP_DELAY_MS)
                        _ui.value = fresh(rules.redeal(g), _ui.value.level).copy(message = "Redealt.")
                    }
                    BalootPhase.PLAYING -> {
                        if (g.turn == 0) { _ui.value = _ui.value.copy(message = _ui.value.message.ifEmpty { hint(g) }); return@launch }
                        delay(AI_DELAY_MS)
                        val next = rules.play(g, ai.play(g, g.turn)) ?: return@launch
                        _ui.value = _ui.value.copy(game = next)
                    }
                    BalootPhase.TRICK_DONE -> {
                        delay(PICKUP_DELAY_MS)
                        val winner = rules.currentWinner(g)
                        val next = rules.resolveTrick(g) ?: return@launch
                        _ui.value = _ui.value.copy(game = next, message = if (next.phase == BalootPhase.PLAYING) "${BALOOT_SEATS[winner]} took the trick." else "")
                    }
                    BalootPhase.GAME_OVER -> { recordGameOver(g); return@launch }
                    BalootPhase.ROUND_OVER -> return@launch
                }
            }
        }
    }

    private fun recordGameOver(g: BalootState) {
        if (recorded) return
        recorded = true
        val won = g.scores[0] > g.scores[1]
        History.record(
            GameId.BALOOT, if (won) Outcome.WIN else Outcome.LOSS,
            "${g.round} rounds · We ${g.scores[0]} – They ${g.scores[1]}", score = g.scores[0],
            variant = _ui.value.level.label,
        )
    }

    companion object {
        const val AI_DELAY_MS = 800L
        const val PICKUP_DELAY_MS = 1100L
        fun bidText(b: BalootBid) = when (b) {
            BalootBid.Pass -> "Pass"
            BalootBid.Sun -> "Sun"
            is BalootBid.Hakam -> "Hakam ${b.suit.symbol}"
        }
    }
}
