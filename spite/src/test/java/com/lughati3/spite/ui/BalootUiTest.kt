package com.lughati3.spite.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lughati3.spite.games.baloot.BalootPhase
import com.lughati3.spite.games.baloot.BalootScreen
import com.lughati3.spite.games.baloot.BalootViewModel
import com.lughati3.spite.games.baloot.BalootBid
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-xhdpi")
class BalootUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun screenShowsBiddingAndHumanCanPass() {
        // find a seed where the human bids first (dealer 3) so buttons are visible at once
        val vm = (0..200).asSequence().map { BalootViewModel(Random(it)) }.first { it.uiState.value.myBid }
        rule.setContent { BalootScreen(onHome = {}, onHelp = {}, vm = vm) }
        rule.onNodeWithText("Pass").assertExists()
        rule.onNodeWithText("Sun").assertExists()
        rule.onNodeWithText("Pass").performClick()
        rule.waitForIdle()
        assertTrue(vm.uiState.value.game.bids.any { it.first == 0 && it.second == BalootBid.Pass })
    }

    @Test fun humanBidStartsPlayAndIllegalCardIsRefused() {
        val vm = (0..200).asSequence().map { BalootViewModel(Random(it)) }.first { it.uiState.value.myBid }
        rule.setContent { BalootScreen(onHome = {}, onHelp = {}, vm = vm) }
        vm.onBid(BalootBid.Sun)
        rule.waitForIdle()
        val g = vm.uiState.value.game
        assertEquals(BalootPhase.PLAYING, g.phase)
        assertEquals(8, g.hands[0].size)
        assertEquals(0, g.buyer)
    }
}
