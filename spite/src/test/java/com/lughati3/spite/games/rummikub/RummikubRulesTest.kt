package com.lughati3.spite.games.rummikub

import com.lughati3.spite.games.bedo.Seat
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RummikubRulesTest {
    private val rules = RummikubRules(Random(1))
    private val f = TileFactory()

    private fun ok(r: TurnResult) = (r as TurnResult.Ok).state
    private fun reason(r: TurnResult) = (r as TurnResult.Invalid).reason

    @Test fun everyoneGets14Tiles() {
        for (n in 2..4) {
            val g = rules.newGame(List(n) { Seat("P$it", null) })
            assertTrue(g.players.all { it.rack.size == 14 })
            assertEquals(106 - 14 * n, g.pool.size)
            assertTrue(g.board.isEmpty())
            assertTrue(g.players.none { it.hasMelded })
        }
        for (n in listOf(1, 5)) assertTrue(runCatching { rules.newGame(List(n) { Seat("P$it", null) }) }.isFailure)
    }

    // ---------------------------------------------------------------- the opening

    @Test fun theOpeningMustBeWorth30Points() {
        val low = f.run(BLUE, 4, 5, 6)                                   // 15
        val s = table(listOf(low + f.t(13, RED), List(14) { f.t(1, BLACK) }))
        val r = rules.play(s, listOf(low), listOf(s.players[0].rack.last()))
        assertTrue(reason(r).contains("30"))

        val high = listOf(f.t(10, BLACK), f.t(10, BLUE), f.t(10, RED))   // 30
        val s2 = table(listOf(high + f.t(2, RED), List(14) { f.t(1, BLACK) }))
        val after = ok(rules.play(s2, listOf(high), listOf(s2.players[0].rack.last())))
        assertTrue(after.players[0].hasMelded)
        assertEquals(1, after.turn)
        assertEquals(listOf(high), after.board)
    }

    @Test fun severalMeldsAddUpForTheOpening() {
        val a = f.run(BLUE, 4, 5, 6); val b = f.run(RED, 8, 9, 10)       // 15 + 27
        val s = table(listOf(a + b + f.t(1, BLACK), List(14) { f.t(1, BLACK) }))
        val r = rules.play(s, listOf(a, b), listOf(s.players[0].rack.last()))
        assertNotNull(ok(r))
    }

    @Test fun theOpeningCannotUseOrChangeTilesOnTheTable() {
        val onTable = f.run(BLUE, 4, 5, 6)
        val mine = listOf(f.t(7, BLUE)) + listOf(f.t(13, BLACK), f.t(13, BLUE), f.t(13, RED))
        val s = table(listOf(mine, List(14) { f.t(1, BLACK) }), board = listOf(onTable))
        // extending a table meld is not allowed before you have opened
        val r = rules.play(s, listOf(onTable + mine[0], mine.drop(1)), emptyList())
        assertTrue(reason(r).contains("first play"))
    }

    // ---------------------------------------------------------------- conservation

    @Test fun tilesCannotBeTakenOffTheTable() {
        val a = f.run(BLUE, 4, 5, 6, 7); val mine = f.run(RED, 1, 2, 3)
        val s = table(listOf(mine, List(14) { f.t(1, BLACK) }), board = listOf(a), melded = listOf(true, false))
        val r = rules.play(s, listOf(a.take(3), mine), emptyList())     // the 7 vanished
        assertTrue(reason(r).contains("take tiles off the table"))
    }

    @Test fun onlyTilesFromYourRackCanBeAdded() {
        val a = f.run(BLUE, 4, 5, 6); val stranger = f.t(7, BLUE)
        val s = table(listOf(f.run(RED, 1, 2, 3), List(14) { f.t(1, BLACK) }), board = listOf(a), melded = listOf(true, false))
        val r = rules.play(s, listOf(a + stranger), s.players[0].rack)
        assertTrue(reason(r).contains("rack"))
    }

    @Test fun youMustPlayAtLeastOneTile() {
        val a = f.run(BLUE, 4, 5, 6)
        val s = table(listOf(f.run(RED, 1, 2, 3), List(14) { f.t(1, BLACK) }), board = listOf(a), melded = listOf(true, false))
        assertTrue(reason(rules.play(s, listOf(a), s.players[0].rack)).contains("at least one"))
    }

    @Test fun everyMeldMustBeValid() {
        val mine = f.run(RED, 1, 2, 3) + f.t(9, BLUE)
        val s = table(listOf(mine, List(14) { f.t(1, BLACK) }), melded = listOf(true, false))
        val r = rules.play(s, listOf(mine), emptyList())                   // 1 2 3 9 is not a run
        assertTrue(reason(r).contains("valid"))
    }

    // ---------------------------------------------------------------- rearranging

    @Test fun afterOpeningYouMayReCutTheTable() {
        // table: red run 2..9. You hold 5 blue and 5 black: take the red 5 out to make a group of 5s,
        // leaving 2-3-4 and 6-7-8-9, which are both still valid. Your rack is empty: you win.
        val run = f.run(RED, 2, 3, 4, 5, 6, 7, 8, 9)
        val mine = listOf(f.t(5, BLUE), f.t(5, BLACK))
        val s = table(listOf(mine, List(14) { f.t(1, BLACK) }), board = listOf(run), melded = listOf(true, false))
        val newBoard = listOf(run.slice(0..2), run.slice(4..7), listOf(run[3]) + mine)
        val after = ok(rules.play(s, newBoard, emptyList()))
        assertTrue(after.over)
        assertEquals(0, after.winner)
    }

    @Test fun aJokerTakenFromTheTableMustBeReusedInTheSameTurn() {
        val j = f.joker()
        val meld = listOf(f.t(5, RED), f.t(6, RED), j)
        val mine = listOf(f.t(7, RED), f.t(3, BLUE))
        val s = table(listOf(mine, List(14) { f.t(1, BLACK) }), board = listOf(meld), melded = listOf(true, false))
        // replace the Joker (as a 7) with the real 7, and put the Joker back into another meld — with nothing to put it
        // in, the table would be missing a tile: rejected
        val bad = rules.play(s, listOf(listOf(meld[0], meld[1], mine[0])), listOf(mine[1]))
        assertTrue(reason(bad).contains("take tiles off the table"))
    }

    // ---------------------------------------------------------------- drawing and the end

    @Test fun drawingAddsATileAndPassesTheTurn() {
        val tile = f.t(9, BLUE)
        val s = table(listOf(List(3) { f.t(1, BLACK) }, List(3) { f.t(2, BLACK) }), pool = listOf(f.t(3, RED), tile))
        val after = rules.draw(s)
        assertTrue(tile in after.players[0].rack)
        assertEquals(1, after.turn)
        assertEquals(1, after.pool.size)
    }

    @Test fun whenNobodyCanDrawOrPlayTheLowestRackWins() {
        var s = table(listOf(listOf(f.t(1, BLACK), f.t(2, BLACK)), listOf(f.t(12, BLACK), f.t(13, BLACK)), listOf(f.t(5, RED))))
        repeat(3) { s = rules.draw(s) }
        assertTrue(s.over)
        assertEquals(0, s.winner)          // P0 holds 3 points, P1 25, P2 5: the lowest rack wins
    }

    @Test fun anEqualLowestRackIsADraw() {
        var s = table(listOf(listOf(f.t(3, BLACK)), listOf(f.t(3, BLUE))))
        repeat(2) { s = rules.draw(s) }
        assertTrue(s.isDraw)
    }

    @Test fun anEmptyRackWins() {
        val a = f.run(BLUE, 4, 5, 6); val mine = listOf(f.t(10, BLACK), f.t(10, BLUE), f.t(10, RED))
        val s = table(listOf(mine, List(14) { f.t(1, BLACK) }))
        val after = ok(rules.play(s, listOf(mine), emptyList()))
        assertTrue(after.over && after.winner == 0)
        assertFalse(a.isEmpty())
    }
}
