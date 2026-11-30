package com.lughati3.spite.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.semantics.SemanticsProperties
import com.lughati3.spite.games.bank.BankScreen
import com.lughati3.spite.games.bank.BankViewModel
import com.lughati3.spite.games.bank.GameMode
import com.lughati3.spite.games.bank.GameRules
import com.lughati3.spite.games.bank.GameUiState
import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-xhdpi")
class CoveredCardsUiTest {
    @get:Rule val rule = createComposeRule()

    private fun card(id: Int, r: Rank, s: Suit) = Card(id, r, s)

    /** A fresh game whose human slot 0 and AI slot 2 hold known stacks (bottom -> top). */
    private fun vmWithStacks(): BankViewModel {
        val g = GameRules().newGame()
        val mine = listOf(card(901, Rank.KING, Suit.SPADES), card(902, Rank.SEVEN, Suit.HEARTS), card(903, Rank.THREE, Suit.CLUBS))
        val theirs = listOf(card(911, Rank.QUEEN, Suit.DIAMONDS), card(912, Rank.NINE, Suit.SPADES))
        val players = g.players.toMutableList()
        players[0] = players[0].copy(ground = players[0].ground.mapIndexed { i, s -> if (i == 0) mine else s })
        players[1] = players[1].copy(ground = players[1].ground.mapIndexed { i, s -> if (i == 2) theirs else s })
        return BankViewModel(GameUiState(g.copy(players = players), mode = GameMode.VS_AI))
    }

    @Test fun coveredCardsAreVisibleForBothPlayers() {
        val vm = vmWithStacks()
        rule.setContent { BankScreen(onHome = {}, onHelp = {}, viewModel = vm) }
        // my stack: top 3♣ is the card itself; the 7♥ and K♠ under it are shown as covered
        rule.onNodeWithContentDescription("Covered 7♥").assertIsDisplayed()
        rule.onNodeWithContentDescription("Covered K♠").assertIsDisplayed()
        // the opponent's covered cards are shown too
        rule.onNodeWithContentDescription("Covered Q♦").assertIsDisplayed()
        // the top cards are not "covered"
        assertEquals(0, rule.onAllNodesWithContentDescription("Covered 3♣").fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithContentDescription("Covered 9♠").fetchSemanticsNodes().size)
    }

    @Test fun veryDeepStacksShowTheNearestAndCountTheRest() {
        val g = GameRules().newGame()
        var id = 950
        val deep = (1..12).map { card(id++, Rank.fromValue(it), Suit.CLUBS) } // top is Q♣, 11 cards covered
        val players = g.players.toMutableList()
        players[0] = players[0].copy(ground = players[0].ground.mapIndexed { i, s -> if (i == 1) deep else s })
        val vm = BankViewModel(GameUiState(g.copy(players = players), mode = GameMode.VS_AI))
        rule.setContent { BankScreen(onHome = {}, onHelp = {}, viewModel = vm) }

        // nearest first: the card directly under the top card must be shown
        rule.onNodeWithContentDescription("Covered J♣").assertIsDisplayed()
        // nothing is silently dropped: shown + "+n more" accounts for all 11 covered cards
        val shown = rule.onAllNodesWithContentDescription("Covered ", substring = true).fetchSemanticsNodes().size
        val more = rule.onNodeWithContentDescription("more covered cards", substring = true)
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].first()
            .substringBefore(" ").toInt()
        assertEquals(11, shown + more)
        assertTrue("some cards must be summarised for such a deep stack", more > 0)
    }
}
