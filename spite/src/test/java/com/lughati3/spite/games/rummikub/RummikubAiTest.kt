package com.lughati3.spite.games.rummikub

import com.lughati3.spite.games.bedo.BedoLevel
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RummikubAiTest {
    private val f = TileFactory()
    private val rules = RummikubRules(Random(2))

    private fun play(ai: RummikubAi, s: RState): RState {
        val a = ai.decide(s)
        return if (a is RAction.Play) (rules.play(s, a.board, a.rack) as TurnResult.Ok).state else rules.draw(s)
    }

    @Test fun bothOpenWith30PointsFromTheirOwnRack() {
        for (lv in BedoLevel.entries) {
            val rack = listOf(f.t(10, BLACK), f.t(10, BLUE), f.t(10, RED)) + listOf(f.t(1, ORANGE), f.t(5, BLACK), f.t(8, BLUE))
            val s = table(listOf(rack, List(14) { f.t(2, BLACK) }), levels = listOf(lv, null))
            val a = RummikubAi.create(lv).decide(s)
            assertTrue("$lv should open", a is RAction.Play)
            val after = (rules.play(s, (a as RAction.Play).board, a.rack) as TurnResult.Ok).state
            assertTrue(after.players[0].hasMelded)
        }
    }

    @Test fun bothDrawWhenTheyCannotOpen() {
        for (lv in BedoLevel.entries) {
            val rack = f.run(BLUE, 1, 2, 3) + listOf(f.t(7, RED), f.t(9, BLACK), f.t(12, ORANGE))      // only 6 points
            val s = table(listOf(rack, List(14) { f.t(2, BLACK) }), levels = listOf(lv, null))
            assertEquals("$lv should draw", RAction.Draw, RummikubAi.create(lv).decide(s))
        }
    }

    @Test fun hardFindsARearrangementEasyCannot() {
        // table: red run 2..9. Rack: 5 blue + 5 black. Only by splitting the run can the 5s be played (and then the
        // rack is empty and the AI wins). Easy never rearranges: it can only draw.
        val run = f.run(RED, 2, 3, 4, 5, 6, 7, 8, 9)
        val rack = listOf(f.t(5, BLUE), f.t(5, BLACK))
        val mk = { lv: BedoLevel -> table(listOf(rack, List(14) { f.t(1, BLACK) }), board = listOf(run), melded = listOf(true, false), levels = listOf(lv, null)) }

        assertEquals(RAction.Draw, RummikubAi.create(BedoLevel.EASY).decide(mk(BedoLevel.EASY)))
        val s = mk(BedoLevel.HARD)
        val a = RummikubAi.create(BedoLevel.HARD).decide(s) as RAction.Play
        val after = (rules.play(s, a.board, a.rack) as TurnResult.Ok).state
        assertTrue(after.over)
        assertEquals(0, after.winner)
    }

    @Test fun easyExtendsMeldsOnTheTable() {
        val table = listOf(f.run(BLUE, 4, 5, 6))
        val rack = listOf(f.t(7, BLUE), f.t(3, BLUE), f.t(13, RED), f.t(1, BLACK))
        val s = table(listOf(rack, List(14) { f.t(2, BLACK) }), board = table, melded = listOf(true, false), levels = listOf(BedoLevel.EASY, null))
        val a = RummikubAi.create(BedoLevel.EASY).decide(s) as RAction.Play
        assertEquals(2, rack.size - a.rack.size)                       // the 7 and the 3 both fit
    }

    @Test fun aiNeverBreaksTheRulesOverWholeGames() {
        repeat(20) { seed ->
            val r = RummikubRules(Random(seed))
            val seats = List(2 + seed % 3) { com.lughati3.spite.games.bedo.Seat("A$it", if (it % 2 == 0) BedoLevel.HARD else BedoLevel.EASY) }
            val ais = seats.mapIndexed { i, s -> i to RummikubAi.create(s.level!!) }.toMap()
            var g = r.newGame(seats)
            var turns = 0
            while (!g.over) {
                check(turns++ < 400) { "seed $seed did not finish" }
                val a = ais.getValue(g.turn).decide(g)
                g = if (a is RAction.Play) {
                    val res = r.play(g, a.board, a.rack)
                    assertTrue("AI proposed an illegal play: ${(res as? TurnResult.Invalid)?.reason}", res is TurnResult.Ok)
                    (res as TurnResult.Ok).state
                } else r.draw(g)
                // 106 tiles exist, exactly once
                val all = g.pool + g.board.flatten() + g.players.flatMap { it.rack }
                assertEquals(106, all.size)
                assertEquals(106, all.map { it.id }.toSet().size)
                assertTrue(g.board.all { RMelds.isValid(it) })
            }
        }
    }

    @Test fun hardAnswersQuicklyEnoughToPlayAgainst() {
        val r = RummikubRules(Random(8))
        val seats = listOf(com.lughati3.spite.games.bedo.Seat("H", BedoLevel.HARD), com.lughati3.spite.games.bedo.Seat("E", BedoLevel.EASY))
        val hard = HardRummikubAi(); val easy = EasyRummikubAi()
        var g = r.newGame(seats)
        var worst = 0L; var total = 0L; var n = 0; var turns = 0
        while (!g.over && turns++ < 300) {
            val isHard = g.turn == 0
            val t0 = System.nanoTime()
            val a = (if (isHard) hard else easy).decide(g)
            if (isHard) { val ms = (System.nanoTime() - t0) / 1_000_000; worst = maxOf(worst, ms); total += ms; n++ }
            g = if (a is RAction.Play) (r.play(g, a.board, a.rack) as TurnResult.Ok).state else r.draw(g)
        }
        println("RUMMIKUB HARD decision time: avg ${total / maxOf(n, 1)} ms, worst $worst ms over $n decisions")
        assertTrue("worst decision took $worst ms", worst < 4000)
    }

    @Test fun hardBeatsEasyHeadToHead() {
        val games = System.getenv("RUMMIKUB_GAMES")?.toIntOrNull() ?: 16
        var hardWins = 0; var easyWins = 0; var draws = 0
        repeat(games) { i ->
            val hardFirst = i % 2 == 0
            val seats = if (hardFirst) listOf(com.lughati3.spite.games.bedo.Seat("H", BedoLevel.HARD), com.lughati3.spite.games.bedo.Seat("E", BedoLevel.EASY))
                        else listOf(com.lughati3.spite.games.bedo.Seat("E", BedoLevel.EASY), com.lughati3.spite.games.bedo.Seat("H", BedoLevel.HARD))
            val r = RummikubRules(Random(500 + i / 2))
            val ais = seats.mapIndexed { idx, s -> idx to RummikubAi.create(s.level!!) }.toMap()
            var g = r.newGame(seats)
            var turns = 0
            while (!g.over && turns++ < 600) {
                val a = ais.getValue(g.turn).decide(g)
                g = if (a is RAction.Play) (r.play(g, a.board, a.rack) as TurnResult.Ok).state else r.draw(g)
            }
            val w = g.winner
            if (w == null) draws++ else if (g.players[w].seat.level == BedoLevel.HARD) hardWins++ else easyWins++
        }
        println("RUMMIKUB: Hard won $hardWins, Easy won $easyWins, $draws drawn of $games")
        assertTrue("Hard should clearly beat Easy: $hardWins vs $easyWins", hardWins > easyWins)
        assertFalse(hardWins == 0)
    }
}
