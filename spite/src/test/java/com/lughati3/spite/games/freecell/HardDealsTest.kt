package com.lughati3.spite.games.freecell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HardDealsTest {

    @Test fun theHardListIsSixtyDistinctDeals() {
        assertEquals(60, HardDeals.SEEDS.size)
        assertEquals(60, HardDeals.SEEDS.toSet().size)
    }

    private fun proveWinnable(seed: Long) {
        val r = solveSeed(seed, budget = 400_000)
        assertTrue("hard deal $seed was not solved", r.solved)
        val end = replaySolution(seed, r.moves)
        assertTrue("the solution to deal $seed does not replay on the real rules", end != null)
        assertTrue("the replayed solution to deal $seed does not win", end!!.isWon)
        assertTrue("deal $seed should be genuinely tricky (needed only ${r.nodes} nodes)", r.nodes >= 5_000)
    }

    @Test fun aSampleOfHardDealsIsWinnableAndTricky() {
        for (i in listOf(0, 17, 41)) proveWinnable(HardDeals.SEEDS[i])
    }

    /** The guarantee behind the Hard level: every listed deal has a solution, and the solution wins on the real rules. */
    @Test fun everyHardDealIsWinnableAndTricky() {
        HardDeals.SEEDS.forEach(::proveWinnable)
    }

    @Test fun hardDealsAreHarderThanTypicalOnes() {
        val typical = (1L..40L).map { solveSeed(it, 100_000).nodes }.sorted()
        val median = typical[typical.size / 2]
        val hard = listOf(3, 20, 33, 50).map { solveSeed(HardDeals.SEEDS[it], 400_000).nodes }
        assertTrue("hard deals ($hard) should need far more search than a typical deal (median $median)", hard.all { it > median * 5 })
    }

    @Test fun theHardLevelDealsOnlyFromTheList() {
        val vm = FreeCellViewModel()
        assertEquals(FreeCellLevel.NORMAL, vm.uiState.value.level)
        vm.toggleLevel()
        repeat(10) {
            val ui = vm.uiState.value
            assertEquals(FreeCellLevel.HARD, ui.level)
            assertTrue(ui.game.seed in HardDeals.SEEDS)
            assertTrue(ui.message.contains("#${ui.game.seed}"))
            assertFalse(ui.game.isWon)
            vm.newGame()                       // a new game keeps the level
        }
        vm.toggleLevel()
        assertEquals(FreeCellLevel.NORMAL, vm.uiState.value.level)
    }
}
