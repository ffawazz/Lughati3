package com.lughati3.spite.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.test.down
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.up
import com.lughati3.spite.games.bedo.BedoLevel
import com.lughati3.spite.games.bedo.BedoPhase
import com.lughati3.spite.games.bedo.BedoPlayer
import com.lughati3.spite.games.bedo.BedoScreen
import com.lughati3.spite.games.bedo.BedoState
import com.lughati3.spite.games.bedo.BedoUiState
import com.lughati3.spite.games.bedo.BedoViewModel
import com.lughati3.spite.games.bedo.Seat
import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.SeatKind
import com.lughati3.spite.model.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun game(mine: List<Card>, ground: List<Card>): BedoState = BedoState(
        players = listOf(
            BedoPlayer(Seat("You", null), mine),
            BedoPlayer(Seat("AI 1 (Easy)", BedoLevel.EASY), List(10) { c(2, Suit.CLUBS) }),
        ),
        drawPile = List(30) { c(10, Suit.DIAMONDS) }, discard = ground,
        turn = 0, phase = BedoPhase.TAKE, known = listOf(emptyList(), emptyList()),
    )

    /** Ten cards of no particular value, and a 6♥ on the ground. */
    private fun vm(ground: List<Card> = listOf(c(6, Suit.HEARTS))): BedoViewModel {
        val mine = listOf(
            c(4, Suit.HEARTS), c(5, Suit.HEARTS), c(9, Suit.SPADES), c(9, Suit.HEARTS), c(9, Suit.CLUBS),
            c(1, Suit.DIAMONDS), c(12, Suit.SPADES), c(3, Suit.CLUBS), c(8, Suit.DIAMONDS), c(13, Suit.CLUBS),
        )
        return BedoViewModel(BedoUiState(game = game(mine, ground), viewer = 0))
    }

    @Test fun setupScreenLetsYouChooseSeatsAndDeal() {
        val vm = BedoViewModel()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithText("Deal the cards").assertIsDisplayed()
        rule.onNodeWithText("+ Add a player").performClick()
        rule.waitForIdle()
        assertEquals(3, vm.uiState.value.setup.size)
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

    @Test fun takeFromTheGroundLiftACardAndThrowIt() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithContentDescription("6♥").performClick()                  // take the ground card
        rule.waitForIdle()
        var g = vm.uiState.value.game!!
        assertEquals(BedoPhase.DISCARD, g.phase)
        assertEquals(11, g.players[0].hand.size)
        assertFalse(g.isOver)                                                    // taking never wins on its own

        // the card just taken from the ground cannot be thrown back
        rule.onAllNodesWithContentDescription("6♥")[0].performClick()
        rule.waitForIdle()
        assertEquals(null, vm.uiState.value.selected)

        rule.onNodeWithContentDescription("Q♠").performClick()                   // lift it
        rule.waitForIdle()
        assertEquals("Q♠", vm.uiState.value.selected?.label)
        rule.onNodeWithText("Throw selected card").performClick()                // and throw it
        rule.waitForIdle()
        g = vm.uiState.value.game!!
        assertEquals("Q♠", g.discard.last().label)
        assertEquals(10, g.players[0].hand.size)
        assertEquals(1, g.turn)                                                  // the AI's turn
    }

    @Test fun aFalseDeclarationIsRejectedOnScreen() {
        val vm = vm(ground = listOf(c(11, Suit.DIAMONDS)))                       // J♦ completes nothing
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithText("Declare win").assertIsNotEnabled()                  // not before you take a card
        rule.onNodeWithContentDescription("J♦").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Declare win").assertIsEnabled()
        rule.onNodeWithText("Declare win").performClick()
        rule.waitForIdle()
        val ui = vm.uiState.value
        assertFalse(ui.game!!.isOver)
        assertEquals(BedoPhase.DISCARD, ui.game!!.phase)                         // still must throw a card
        assertTrue(ui.message.contains("rejected"))
        rule.onNodeWithText(ui.message).assertIsDisplayed()
    }

    @Test fun aTrueDeclarationWins() {
        val mine = listOf(
            c(4, Suit.HEARTS), c(5, Suit.HEARTS), c(6, Suit.HEARTS), c(7, Suit.HEARTS),
            c(9, Suit.SPADES), c(9, Suit.HEARTS), c(9, Suit.CLUBS),
            c(1, Suit.SPADES), c(2, Suit.SPADES), c(3, Suit.SPADES),
        )
        val vm = BedoViewModel(BedoUiState(game = game(mine, listOf(c(4, Suit.SPADES))), viewer = 0))
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithContentDescription("4♠").performClick()                   // take the completing card
        rule.waitForIdle()
        assertFalse(vm.uiState.value.game!!.isOver)                              // still nothing automatic
        rule.onNodeWithText("Declare win").performClick()
        rule.waitForIdle()
        assertTrue(vm.uiState.value.game!!.isOver)
        assertEquals(0, vm.uiState.value.game!!.winner)
        rule.onNodeWithText("You win! 🎉").assertIsDisplayed()
    }

    @Test fun yourHandIsNotArrangedForYou() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        // no hints: no "In sets", no "not in a set" labels
        assertEquals(0, rule.onAllNodesWithText("In sets", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithText("not in a set").fetchSemanticsNodes().size)
        // a card you take starts as its own group, for you to place
        rule.onNodeWithContentDescription("6♥").performClick()
        rule.waitForIdle()
        val layout = vm.uiState.value.layout
        assertEquals(2, layout.size)
        assertEquals(10, layout[0].size)
        assertEquals(1, layout[1].size)
    }

    @Test fun draggingACardReordersYourHand() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        val before = vm.uiState.value.layout.single()
        val last = vm.uiState.value.game!!.players[0].hand.first { it.id == before.last() }
        val first = vm.uiState.value.game!!.players[0].hand.first { it.id == before.first() }

        val srcNode = rule.onNodeWithContentDescription(last.label)
        val src = srcNode.fetchSemanticsNode().boundsInRoot
        val dst = rule.onNodeWithContentDescription(first.label).fetchSemanticsNode().boundsInRoot
        val grab = Offset(src.width / 2, 30f)
        // drop on the left half of the first card
        val drop = Offset(dst.left + 6f - src.left, dst.center.y - src.top)
        srcNode.performTouchInput {
            down(grab)
            moveTo(grab + Offset(-30f, 0f))
            moveTo(drop)
            up()
        }
        rule.waitForIdle()
        val after = vm.uiState.value.layout.single()
        assertEquals(last.id, after.first())                                     // the card now leads the hand
        assertEquals(before.size, after.size)
        assertEquals(before.toSet(), after.toSet())                              // nothing lost
    }

    @Test fun theGroundIsAMessyHeapNotATidyList() {
        val ground = listOf(c(13, Suit.CLUBS), c(2, Suit.DIAMONDS), c(8, Suit.SPADES), c(11, Suit.HEARTS), c(3, Suit.DIAMONDS), c(6, Suit.SPADES))
        val vm = vm(ground)
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithContentDescription("6♠").assertIsDisplayed()              // the latest throw, on top
        // earlier throws are still lying there under it, but there is no separate "earlier throws" list
        assertTrue(rule.onAllNodesWithContentDescription("J♥").fetchSemanticsNodes().isNotEmpty())
        assertEquals(0, rule.onAllNodesWithText("Earlier throws").fetchSemanticsNodes().size)
    }

    /** Drags [from] so that the finger lands at fraction [fx] across [to] (0 = its left edge), at height fraction [fy]. */
    private fun dragTo(from: String, to: String, fx: Float, fy: Float = 0.5f) {
        val node = rule.onNodeWithContentDescription(from)
        val src = node.fetchSemanticsNode().boundsInRoot
        val dst = rule.onNodeWithContentDescription(to).fetchSemanticsNode().boundsInRoot
        val grab = Offset(src.width / 2, 30f)
        node.performTouchInput {
            down(grab)
            moveTo(grab + Offset(-30f, 0f))
            moveTo(Offset(dst.left + dst.width * fx - src.left, dst.top + dst.height * fy - src.top))
            up()
        }
        rule.waitForIdle()
    }

    private fun flat(vm: BedoViewModel) = vm.uiState.value.layout.flatten()
    private fun idOf(vm: BedoViewModel, label: String) = vm.uiState.value.game!!.players[0].hand.first { it.label == label }.id

    @Test fun equalCardsCanBePlacedNextToEachOtherWhereverYouDropThem() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        for (fx in listOf(0.1f, 0.3f, 0.5f)) for (fy in listOf(-0.1f, 0.05f, 0.5f, 0.9f)) {
            vm.sortHand(bySuit = true)       // back to the starting order (9♠ first, 9♣ far away)
            rule.waitForIdle()
            val nine = idOf(vm, "9♠")
            dragTo(from = "9♣", to = "9♠", fx = fx, fy = fy)
            val order = flat(vm)
            val moved = idOf(vm, "9♣")
            assertEquals("fx=$fx fy=$fy", 1, kotlin.math.abs(order.indexOf(moved) - order.indexOf(nine)))
            assertEquals("fx=$fx fy=$fy", 1, vm.uiState.value.layout.size)
            assertEquals(10, order.size)
        }
    }

    @Test fun droppingOnTheLastCardsRightHalfPutsItAfter() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        dragTo(from = "9♠", to = "K♣", fx = 0.8f)
        assertEquals(idOf(vm, "9♠"), flat(vm).last())
    }

    // ---------------------------------------------------------------- more drags

    /** Drags the node with this description onto the centre of the node with that one, in slow-ish steps. */
    private fun dragOnto(from: String, to: String, dy: Float = 0f) {
        val node = rule.onNodeWithContentDescription(from)
        val src = node.fetchSemanticsNode().boundsInRoot
        val dst = rule.onNodeWithContentDescription(to).fetchSemanticsNode().boundsInRoot
        val grab = Offset(src.width / 2, 30f)
        node.performTouchInput {
            down(grab)
            moveTo(grab + Offset(-30f, 0f))
            moveTo(Offset(dst.center.x - src.left, dst.center.y - src.top + dy))
            up()
        }
        rule.waitForIdle()
    }

    private fun discardPhaseVm(): BedoViewModel {
        val mine = listOf(
            c(4, Suit.HEARTS), c(5, Suit.HEARTS), c(9, Suit.SPADES), c(9, Suit.HEARTS), c(9, Suit.CLUBS),
            c(1, Suit.DIAMONDS), c(12, Suit.SPADES), c(3, Suit.CLUBS), c(8, Suit.DIAMONDS), c(13, Suit.CLUBS), c(7, Suit.DIAMONDS),
        )
        val g = game(mine, listOf(c(6, Suit.SPADES))).copy(phase = BedoPhase.DISCARD, tookThisTurn = true)
        return BedoViewModel(BedoUiState(game = g, viewer = 0))
    }

    @Test fun draggingACardOntoTheGroundThrowsIt() {
        val vm = discardPhaseVm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        dragOnto(from = "Q♠", to = "6♠")
        val g = vm.uiState.value.game!!
        assertEquals("Q♠", g.discard.last().label)
        assertEquals(10, g.players[0].hand.size)
        assertEquals(1, g.turn)
    }

    @Test fun draggingTheSidePileIntoYourHandTakesACard() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        val node = rule.onNodeWithTag("side-pile-top")
        val src = node.fetchSemanticsNode().boundsInRoot
        val dst = rule.onNodeWithContentDescription("9♠").fetchSemanticsNode().boundsInRoot
        val grab = Offset(src.width / 2, 30f)
        node.performTouchInput {
            down(grab)
            moveTo(grab + Offset(0f, 30f))
            moveTo(Offset(dst.center.x - src.left, dst.center.y - src.top))
            up()
        }
        rule.waitForIdle()
        val g = vm.uiState.value.game!!
        assertEquals(11, g.players[0].hand.size)
        assertEquals(BedoPhase.DISCARD, g.phase)
        assertEquals(29, g.drawPile.size)
        assertEquals(2, vm.uiState.value.layout.size)                          // the drawn card sits in its own group
    }

    @Test fun droppingAboveTheCardsStartsANewGroup() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        val moving = vm.uiState.value.game!!.players[0].hand.first { it.label == "K♣" }
        dragOnto(from = "K♣", to = "9♠", dy = -260f)                             // well above the row of cards
        val layout = vm.uiState.value.layout
        assertEquals(2, layout.size)
        assertTrue(layout.any { it == listOf(moving.id) })
        assertEquals(10, layout.sumOf { it.size })
    }

    @Test fun layoutHelpersMoveCardsBetweenGroups() {
        val vm = vm()
        rule.setContent { BedoScreen(onHome = {}, onHelp = {}, vm = vm) }
        val ids = vm.uiState.value.layout.single()
        // split off one card as its own group at the front
        vm.moveToNewGroup(ids[5], 0)
        var layout = vm.uiState.value.layout
        assertEquals(listOf(ids[5]), layout[0])
        assertEquals(9, layout[1].size)
        // put it back next to another card, in that card's group
        vm.moveCard(ids[5], anchor = ids[2], after = true)
        layout = vm.uiState.value.layout
        assertEquals(1, layout.size)                                              // the emptied group disappeared
        assertEquals(ids[5], layout[0][layout[0].indexOf(ids[2]) + 1])
        // sorting puts everything in one sorted group
        vm.sortHand(bySuit = false)
        val ranks = vm.uiState.value.layout.single().map { id -> vm.uiState.value.game!!.players[0].hand.first { it.id == id }.rank!!.value }
        assertEquals(ranks.sorted(), ranks)
    }
}
