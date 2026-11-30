package com.lughati3.spite.games.uno

import com.lughati3.spite.games.bedo.BedoLevel
import com.lughati3.spite.games.bedo.Seat
import kotlin.random.Random
import org.junit.Assume
import org.junit.Test

/** Developer tool (UNO_TUNE=1): plays weight variants of the Hard AI against Easy and prints win rates. */
class UnoTuneScratchTest {
    private fun winRate(w: UnoWeights, players: Int, games: Int, seedBase: Int): Double {
        var wins = 0
        repeat(games) { g ->
            val hardSeat = g % players
            val seats = List(players) { Seat("S$it", if (it == hardSeat) BedoLevel.HARD else BedoLevel.EASY) }
            val r = UnoRules(Random(seedBase + g / players))
            val ais: Map<Int, UnoAi> = seats.indices.associateWith { i ->
                if (i == hardSeat) HardUnoAi(r, w) else EasyUnoAi(r, Random(g * 31 + i))
            }
            var s = r.newGame(seats); var steps = 0
            while (!s.isOver && steps++ < 5000) {
                s = when (val a = ais.getValue(s.turn).decide(s)) {
                    is UnoAction.Play -> r.play(s, a.card, a.color)!!
                    UnoAction.Draw -> r.draw(s)!!
                    UnoAction.Pass -> r.pass(s)!!
                }
            }
            if (s.winner == hardSeat) wins++
        }
        return 100.0 * wins / games
    }

    @Test fun sweep() {
        Assume.assumeTrue(System.getenv("UNO_TUNE") != null)
        val games = System.getenv("UNO_TUNE_GAMES")?.toInt() ?: 4000
        val b = UnoWeights()
        val variants = linkedMapOf(
            "tuned default" to b,
            "colour 3 (old)" to b.copy(colorWeight = 3.0),
            "no hoard" to b.copy(wildPenalty = -9.0, wildFourPenalty = -8.0),
            "action 6" to b.copy(action = 6.0),
            "flex 3 + colour -3" to b.copy(flex = 3.0),
        )
        for ((name, w) in variants) {
            println("UNOTUNE %-18s 2p: %.1f%%   4p (1 Hard vs 3 Easy, par 25): %.1f%%".format(name, winRate(w, 2, games, 5000), winRate(w, 4, games, 9000)))
        }
    }
}
