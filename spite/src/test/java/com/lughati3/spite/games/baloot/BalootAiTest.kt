package com.lughati3.spite.games.baloot

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class BalootAiTest {
    private val games = (System.getenv("BALOOT_GAMES") ?: "300").toInt()

    private fun playGame(seed: Int, ais: List<BalootAi>, rules: BalootRules): Int {
        var s = rules.newRound(seed % 4)
        var guard = 0
        while (s.phase != BalootPhase.GAME_OVER && guard++ < 20000) {
            s = when (s.phase) {
                BalootPhase.BIDDING -> rules.bid(s, ais[s.bidTurn].bid(s, s.bidTurn)) ?: error("illegal bid")
                BalootPhase.REDEAL -> rules.redeal(s)
                BalootPhase.PLAYING -> rules.play(s, ais[s.turn].play(s, s.turn)) ?: error("illegal play")
                BalootPhase.TRICK_DONE -> rules.resolveTrick(s)!!
                BalootPhase.ROUND_OVER -> rules.nextRound(s)
                BalootPhase.GAME_OVER -> s
            }
        }
        assertEquals(BalootPhase.GAME_OVER, s.phase)
        return if (s.scores[0] > s.scores[1]) 0 else 1
    }

    @Test fun aisAlwaysMakeLegalMovesAndFinish() {
        repeat(30) { seed ->
            val r = BalootRules(Random(seed))
            val ais = List(4) { BalootAi.create(if (it % 2 == 0) BalootLevel.HARD else BalootLevel.EASY, r, Random(seed + it)) }
            playGame(seed, ais, r)
        }
    }

    @Test fun hardTeamBeatsEasyTeam() {
        var hardWins = 0
        for (seed in 0 until games) {
            val r = BalootRules(Random(seed))
            // alternate which team is Hard to cancel seating advantage
            val hardTeam = seed % 2
            val ais = List(4) { BalootAi.create(if (it % 2 == hardTeam) BalootLevel.HARD else BalootLevel.EASY, r, Random(seed * 4 + it)) }
            if (playGame(seed, ais, r) == hardTeam) hardWins++
        }
        val pct = 100.0 * hardWins / games
        println("BALOOT hard team won $hardWins/$games = ${"%.1f".format(pct)}%")
        assertTrue("Hard team should beat Easy team, got $pct%", pct >= 58.0)
    }
}
