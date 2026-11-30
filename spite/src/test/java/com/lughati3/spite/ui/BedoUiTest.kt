package com.lughati3.spite.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import com.lughati3.spite.games.bedo.BedoPhase
import com.lughati3.spite.games.bedo.BedoPlayer
import com.lughati3.spite.games.bedo.BedoScreen
import com.lughati3.spite.games.bedo.BedoState
import com.lughati3.spite.games.bedo.BedoUiState
import com.lughati3.spite.games.bedo.BedoViewModel
import com.lughati3.spite.games.bedo.Seat
import com.lughati3.spite.games.bedo.SeatKind
import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-xhdpi")
class BedoUiTest {
    @get:Rule val rule = createComposeRule()

    private var id = 7000
    private fun c(r: Int, s: Suit) = Card(id++, Rank.fromValue(r), s)

    /** Two seats (a person and a person), hand 0 is mine, a 7♥ lies on the ground and it is my turn to take. */
    private fun vm(): BedoViewModel {
        val mine = listOf(
            c(4, Suit.HEARTS), c(5, Suit.HEARTS), c(9, Suit.SPADES), c(9, Suit.HEARTS), c(9, Suit.CLUBS),
            c(1, Suit.DIAMONDS), c(12, Suit.SPADES), c(3, Suit.CLUBS), c(8, Suit.DIAMONDS), c(13, Suit.CLUBS),
        )
        val theirs = List(10) { c(2, Suit.CLUBS) }
        val game = BedoState(
            players = listOf(BedoPlayer(Seat("You", null), mine), BedoPlayer(Seat("AI 1 (Easy)", com.lughati3.spite.games.bedo.BedoLevel.EASY), theirs)),
            drawPile = List(30) { c(10, Suit.DIAMONDS) }, discard = listOf(c(6, Suit.HEARTS)),
            turn = 0, phase = BedoPhase.TAKE, known = listOf(emptyList(), emptyList()),
        )
        return BedoViewModel(BedoUiState(game = game, viewer = 0))
    }

    @Test fun setupScreenLetsYouChooseSeatsAndDeal() {
        val vm = BedoViewModel()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithText("Deal the cards").assertIsDisplayed()
        rule.onNodeWithText("+ Add a player").performClick()
        rule.waitForIdle()
        assertEquals(3, vm.uiState.value.setup.size)
        // seat 2 is an Easy AI by default; tapping cycles it to Hard
        rule.onAllNodesWithText("AI · Easy")[0].performClick()
        rule.waitForIdle()
        assertEquals(SeatKind.HARD, vm.uiState.value.setup[1])
        rule.onNodeWithText("Deal the cards").performClick()
        rule.waitForIdle()
        val g = vm.uiState.value.game
        assertNotNull(g)
        assertEquals(3, g!!.players.size)
        assertEquals(11, g.players[g.turn].hand.size)
    }

    @Test fun youCanTakeFromTheGroundThenThrowByTappingTwice() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        // the ground card is the 6♥ — taking it completes 4♥ 5♥ 6♥
        rule.onNodeWithContentDescription("6♥").performClick()
        rule.waitForIdle()
        var g = vm.uiState.value.game!!
        assertEquals(BedoPhase.DISCARD, g.phase)
        assertEquals(11, g.players[0].hand.size)
        assertTrue(g.justTaken?.label == "6♥")

        // the card just taken from the ground cannot be thrown back
        rule.onAllNodesWithContentDescription("6♥")[0].performClick()
        rule.waitForIdle()
        assertEquals(BedoPhase.DISCARD, vm.uiState.value.game!!.phase)

        // 12♠ is in no set: tap it to lift it, tap again to throw it
        rule.onNodeWithContentDescription("Q♠").performClick()
        rule.waitForIdle()
        assertEquals("Q♠", vm.uiState.value.selected?.label)
        rule.onNodeWithContentDescription("Q♠").performClick()
        rule.waitForIdle()
        g = vm.uiState.value.game!!
        assertEquals("Q♠", g.discard.last().label)
        assertEquals(10, g.players[0].hand.size)
        assertEquals(1, g.turn) // now the AI's turn
    }

    @Test fun theHandIsShownArrangedIntoSets() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithText("In sets: 3 of 10 cards").assertIsDisplayed() // only the 9♠ 9♥ 9♣ group so far
        rule.onNodeWithText("not in a set").assertIsDisplayed()
    }
}
