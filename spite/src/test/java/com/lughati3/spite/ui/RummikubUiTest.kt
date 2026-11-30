package com.lughati3.spite.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lughati3.spite.games.bedo.BedoLevel
import com.lughati3.spite.games.bedo.Seat
import com.lughati3.spite.games.rummikub.RPlayer
import com.lughati3.spite.games.rummikub.RState
import com.lughati3.spite.games.rummikub.RTile
import com.lughati3.spite.games.rummikub.RUiState
import com.lughati3.spite.games.rummikub.RummikubScreen
import com.lughati3.spite.games.rummikub.RummikubViewModel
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
class RummikubUiTest {
    @get:Rule val rule = createComposeRule()

    private var id = 9000
    private fun t(n: Int, c: Int) = RTile(id++, n, c)

    /** You (already opened) hold 7■ 13▲ 2●; the table has a blue 4-5-6; an Easy AI is next. */
    private fun vm(): RummikubViewModel {
        val run = listOf(t(4, 1), t(5, 1), t(6, 1))
        val mine = listOf(t(7, 1), t(13, 2), t(2, 0))
        val game = RState(
            players = listOf(RPlayer(Seat("You", null), mine, hasMelded = true), RPlayer(Seat("AI 1 (Easy)", BedoLevel.EASY), List(14) { t(1, 0) }, hasMelded = false)),
            pool = List(20) { t(9, 3) }, board = listOf(run), turn = 0,
        )
        return RummikubViewModel(RUiState(game = game, viewer = 0, workBoard = game.board, workRack = mine))
    }

    @Test fun setupScreenStartsAGame() {
        val vm = RummikubViewModel()
        rule.setContent { RummikubScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithText("Deal the tiles").assertIsDisplayed()
        rule.onNodeWithText("+ Add a player").performClick()
        rule.waitForIdle()
        assertEquals(3, vm.uiState.value.setup.size)
        rule.onNodeWithText("Deal the tiles").performClick()
        rule.waitForIdle()
        val g = vm.uiState.value.game
        assertNotNull(g)
        assertTrue(g!!.players.all { it.rack.size == 14 })
    }

    @Test fun pickUpATileAndDropItIntoAMeldThenPlay() {
        val vm = vm()
        rule.setContent { RummikubScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithText("Play this arrangement").assertIsNotEnabled()        // nothing changed yet

        rule.onNodeWithContentDescription("Tile 7■").performClick()               // pick up the blue 7 from the rack
        rule.waitForIdle()
        assertEquals(1, vm.uiState.value.selected.size)
        rule.onNodeWithContentDescription("Add to meld 1").performClick()         // drop it on the 4-5-6
        rule.waitForIdle()
        var ui = vm.uiState.value
        assertEquals(4, ui.workBoard.single().size)
        assertEquals(2, ui.workRack.size)
        assertEquals(null, vm.problem(ui))
        rule.onNodeWithText("Play this arrangement").assertIsEnabled()

        rule.onNodeWithText("Play this arrangement").performClick()
        rule.waitForIdle()
        ui = vm.uiState.value
        assertEquals(4, ui.game!!.board.single().size)
        assertEquals(1, ui.game!!.turn)                                           // the AI's turn
    }

    @Test fun anInvalidArrangementCannotBePlayed() {
        val vm = vm()
        rule.setContent { RummikubScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithContentDescription("Tile 13▲").performClick()
        rule.onNodeWithContentDescription("Add to meld 1").performClick()          // 4 5 6 13 is not a run
        rule.waitForIdle()
        val ui = vm.uiState.value
        assertTrue(vm.problem(ui)!!.contains("valid"))
        rule.onNodeWithText("Play this arrangement").assertIsNotEnabled()
        rule.onNodeWithText("Undo changes").performClick()                        // put it all back
        rule.waitForIdle()
        assertEquals(3, vm.uiState.value.workBoard.single().size)
        assertEquals(3, vm.uiState.value.workRack.size)
    }

    @Test fun tilesFromTheTableCannotGoBackToTheRackButOnesYouPlacedCan() {
        val vm = vm()
        rule.setContent { RummikubScreen(onHome = {}, onHelp = {}, vm = vm) }
        // a table tile: "Back to rack" refuses
        rule.onNodeWithContentDescription("Tile 4■").performClick()
        rule.onNodeWithText("Back to rack").performClick()
        rule.waitForIdle()
        assertEquals(3, vm.uiState.value.workBoard.single().size)
        // your own tile: place it, then take it back
        rule.onNodeWithContentDescription("Tile 4■").performClick()                // deselect
        rule.onNodeWithContentDescription("Tile 7■").performClick()
        rule.onNodeWithText("+ New meld").performClick()
        rule.waitForIdle()
        assertEquals(2, vm.uiState.value.workBoard.size)
        rule.onNodeWithContentDescription("Tile 7■").performClick()
        rule.onNodeWithText("Back to rack").performClick()
        rule.waitForIdle()
        assertEquals(1, vm.uiState.value.workBoard.size)
        assertEquals(3, vm.uiState.value.workRack.size)
    }

    @Test fun drawingEndsTheTurnAndAddsATile() {
        val vm = vm()
        rule.setContent { RummikubScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithText("Draw a tile").performClick()
        rule.waitForIdle()
        val g = vm.uiState.value.game!!
        assertEquals(4, g.players[0].rack.size)
        assertEquals(1, g.turn)
        assertEquals(19, g.pool.size)
    }
}
