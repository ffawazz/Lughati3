package com.lughati3.spite.games.freecell

import com.lughati3.spite.model.Card
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

/** Replays a solver solution on the real game rules: proof that a deal can be won. */
fun replaySolution(seed: Long, moves: List<FreeCellSolver.Move>): FreeCellState? {
    val rules = FreeCellRules()
    var s = rules.newGame(seed)
    for (m in moves) {
        val src = if (m.srcKind == 0) FSource.Cascade(m.src, s.cascades[m.src].lastIndex) else FSource.Cell(m.src)
        val dst = when (m.dstKind) { 0 -> FTarget.Cascade(m.dst); 1 -> FTarget.Cell(m.dst); else -> FTarget.Foundation(m.dst) }
        s = rules.move(s, src, dst) ?: return null
    }
    return s
}

fun cardCode(c: Card) = c.suit!!.ordinal * 13 + (c.rank!!.value - 1)

fun solveSeed(seed: Long, budget: Int = 300_000): FreeCellSolver.Result {
    val deal = FreeCellRules().newGame(seed)
    return FreeCellSolver(budget).solve(deal.cascades.map { col -> col.map(::cardCode) })
}

class FreeCellDealRatingTest {

    @Test fun theSolverSolvesDealsAndEverySolutionReplaysOnTheRealRules() {
        var solved = 0
        for (seed in 1L..25L) {
            val r = solveSeed(seed, budget = 100_000)
            if (!r.solved) continue
            solved++
            val end = replaySolution(seed, r.moves)
            assertTrue("seed $seed: the solution did not replay", end != null)
            assertTrue("seed $seed: the replay did not win", end!!.isWon)
        }
        assertTrue("the solver should solve most random deals (solved $solved of 25)", solved >= 22)
    }

    @Test fun sameSeedSameDealDifferentSeedsDiffer() {
        val rules = FreeCellRules()
        assertEquals(rules.newGame(77).cascades, rules.newGame(77).cascades)
        assertTrue(rules.newGame(77).cascades != rules.newGame(78).cascades)
        assertEquals(77L, rules.newGame(77).seed)
    }

    /**
     * Developer tool (FREECELL_RATE=<count>): rates deals by how much search the solver needs and prints the hardest
     * ones that it can still win, ready to paste into HardDeals.
     */
    @Test fun rateDeals() {
        val count = System.getenv("FREECELL_RATE")?.toIntOrNull() ?: return
        Assume.assumeTrue(count > 0)
        val rnd = Random(2024)
        data class Rated(val seed: Long, val nodes: Int, val moves: Int)
        val rated = ArrayList<Rated>()
        var unsolved = 0
        repeat(count) {
            val seed = rnd.nextLong() and 0x7fffffffL
            val r = solveSeed(seed, budget = 400_000)
            if (r.solved) rated += Rated(seed, r.nodes, r.moves.size) else unsolved++
        }
        rated.sortByDescending { it.nodes }
        println("RATED ${rated.size} solved, $unsolved unsolved within the budget")
        println("RATED median nodes=${rated[rated.size / 2].nodes}, p90=${rated[rated.size / 10].nodes}, p99=${rated[rated.size / 100].nodes}")
        // "Hard" = the 90th to 99th percentile: genuinely tricky, but not the freak deals that need hundreds of thousands
        // of nodes. Spread 60 of them evenly through that band.
        val band = rated.subList(rated.size / 100, rated.size / 10)
        val step = maxOf(1, band.size / 60)
        val picked = band.filterIndexed { i, _ -> i % step == 0 }.take(60)
        println("RATED band: ${band.size} deals, nodes ${band.last().nodes}..${band.first().nodes}; picked ${picked.size} with nodes ${picked.minOf { it.nodes }}..${picked.maxOf { it.nodes }}, moves ${picked.minOf { it.moves }}..${picked.maxOf { it.moves }}")
        println("RATED seeds: " + picked.joinToString(", ") { "${it.seed}L" })
    }
}
