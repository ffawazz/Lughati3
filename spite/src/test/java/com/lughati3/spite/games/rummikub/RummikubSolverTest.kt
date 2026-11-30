package com.lughati3.spite.games.rummikub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RummikubSolverTest {
    private val f = TileFactory()

    private fun allValid(melds: List<List<RTile>>) = melds.all { RMelds.isValid(it) }

    @Test fun rackOnlyFindsTheBiggestSetOfMelds() {
        val rack = f.run(BLUE, 4, 5, 6, 7) + listOf(f.t(9, BLACK), f.t(9, RED), f.t(9, ORANGE)) + f.t(13, BLUE) + f.t(1, RED)
        val melds = RummikubSolver.rackOnly(rack, minValue = 30)!!
        assertEquals(7, melds.sumOf { it.size })                      // the run of 4 and the group of 3
        assertTrue(allValid(melds))
        assertTrue(melds.sumOf { RMelds.value(it) } >= 30)
        assertEquals(melds.flatten().size, melds.flatten().map { it.id }.toSet().size)
    }

    @Test fun rackOnlyRespectsTheMinimumValue() {
        val rack = f.run(BLUE, 1, 2, 3) + f.run(RED, 1, 2, 3)         // 6 + 6
        assertNotNull(RummikubSolver.rackOnly(rack, minValue = 12))
        assertNull(RummikubSolver.rackOnly(rack, minValue = 30))
    }

    @Test fun rackOnlyReturnsNullWhenThereIsNothing() {
        assertNull(RummikubSolver.rackOnly(listOf(f.t(1, BLUE), f.t(5, RED), f.t(9, BLACK), f.t(12, ORANGE))))
    }

    @Test fun jokersAreUsedOnlyWhenTheyHelp() {
        // a complete run does not need the Joker
        val rack = f.run(BLUE, 4, 5, 6) + f.joker()
        val melds = RummikubSolver.rackOnly(rack)!!
        assertEquals(4, melds.sumOf { it.size })                      // the Joker joins the run: more tiles out
        // but with two separate melds possible, the Joker is used where it adds a tile
        val rack2 = listOf(f.t(8, BLUE), f.t(10, BLUE), f.joker())
        assertEquals(3, RummikubSolver.rackOnly(rack2)!!.sumOf { it.size })
    }

    @Test fun rearrangingTheTableSplitsARunToFreeATile() {
        val run = f.run(RED, 2, 3, 4, 5, 6, 7, 8, 9)
        val rack = listOf(f.t(5, BLUE), f.t(5, BLACK))
        val plan = RummikubSolver.rearrange(listOf(run), rack)!!
        assertEquals(2, plan.rackTilesUsed)
        assertTrue(allValid(plan.melds))
        val ids = plan.melds.flatten().map { it.id }
        assertTrue(ids.containsAll(run.map { it.id }))               // every table tile is still there
        assertTrue(ids.containsAll(rack.map { it.id }))
        assertEquals(10, ids.size)
    }

    @Test fun rearrangingKeepsEveryTableTileEvenWhenNothingCanBePlayed() {
        val table = listOf(f.run(RED, 2, 3, 4), f.run(BLUE, 7, 8, 9))
        assertNull(RummikubSolver.rearrange(table, listOf(f.t(12, BLACK), f.t(1, ORANGE))))
    }

    @Test fun anAddedTileCanExtendARun() {
        val table = listOf(f.run(BLUE, 4, 5, 6))
        val plan = RummikubSolver.rearrange(table, listOf(f.t(7, BLUE), f.t(13, RED)))!!
        assertEquals(1, plan.rackTilesUsed)
        assertTrue(plan.melds.any { m -> m.size == 4 })
    }

    @Test fun jokersOnTheTableStayOnTheTable() {
        val j = f.joker()
        val table = listOf(listOf(f.t(5, RED), f.t(6, RED), j), f.run(BLUE, 9, 10, 11))
        val plan = RummikubSolver.rearrange(table, listOf(f.t(12, BLUE), f.t(1, BLACK)))!!
        assertTrue(plan.melds.flatten().any { it.id == j.id })
        assertTrue(allValid(plan.melds))
    }

    @Test fun aRealJokerSwapIsFound() {
        // table: red 5, red 6, Joker (as 7). Rack: red 7 and two 8s... the Joker is freed by the real 7 and re-used
        // in a new group with the two 8s (Joker + 8 black + 8 blue).
        val j = f.joker()
        val table = listOf(listOf(f.t(5, RED), f.t(6, RED), j))
        val rack = listOf(f.t(7, RED), f.t(8, BLACK), f.t(8, BLUE))
        val plan = RummikubSolver.rearrange(table, rack)!!
        assertEquals(3, plan.rackTilesUsed)
        assertTrue(allValid(plan.melds))
        assertEquals(6, plan.melds.sumOf { it.size })
    }

    @Test fun randomTablesAlwaysComeBackValid() {
        val rnd = kotlin.random.Random(9)
        repeat(60) {
            val deck = RTiles.deck().shuffled(rnd)
            val rack = deck.take(14)
            val board = RummikubSolver.rackOnly(deck.drop(14).take(26), 0, 3000)?.let { m -> m } ?: emptyList()
            val plan = RummikubSolver.rearrange(board, rack, budget = 3000) ?: return@repeat
            assertTrue(allValid(plan.melds))
            val ids = plan.melds.flatten().map { it.id }
            assertEquals(ids.size, ids.toSet().size)                                   // no tile twice
            assertTrue(ids.containsAll(board.flatten().map { it.id }))                 // nothing left the table
            assertTrue(ids.size - board.flatten().size == plan.rackTilesUsed)
        }
    }
}
