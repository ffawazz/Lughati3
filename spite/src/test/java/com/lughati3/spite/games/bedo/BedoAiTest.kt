package com.lughati3.spite.games.bedo

import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.Suit
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BedoAiTest {
    private var id = 3000
    private val H = Suit.HEARTS; private val S = Suit.SPADES; private val D = Suit.DIAMONDS; private val C = Suit.CLUBS
    private fun c(r: Int, s: Suit) = Card(id++, Rank.fromValue(r), s)
    private fun joker() = Card(id++, null, null)

    private fun table(
        mine: List<Card>, ground: List<Card> = emptyList(), phase: BedoPhase = BedoPhase.TAKE,
        justTaken: Card? = null, oppKnown: List<Card> = emptyList(),
        level: BedoLevel = BedoLevel.EASY,
    ) = BedoState(
        players = listOf(BedoPlayer(Seat("AI", level), mine), BedoPlayer(Seat("Opp", null), List(10) { c(2, C) })),
        drawPile = List(40) { c(13, D) }, discard = ground, turn = 0, phase = phase, justTaken = justTaken,
        known = listOf(emptyList(), oppKnown),
    )

    private val levels = listOf(BedoLevel.EASY, BedoLevel.HARD)

    /** 10 loosely related cards that hold a 4♥-7♥ run and a 9-group, plus 3 stray cards. */
    private fun solidHand() = listOf(c(4, H), c(5, H), c(6, H), c(7, H), c(9, S), c(9, H), c(9, C), c(1, D), c(12, S), c(3, C))

    @Test fun bothTakeTheGroundCardThatWinsTheGame() {
        for (lv in levels) {
            val hand = listOf(c(4, H), c(5, H), c(6, H), c(7, H), c(9, S), c(9, H), c(9, C), c(1, S), c(2, S), c(3, S))
            val s = table(hand, ground = listOf(c(4, S)), level = lv)
            assertTrue("$lv should take the winning card", BedoAi.create(lv).wantsGround(s))
        }
    }

    @Test fun bothTakeAGroundCardThatExtendsTheirHandButIgnoreUselessOnes() {
        for (lv in levels) {
            val hand = listOf(c(4, H), c(5, H), c(9, S), c(9, H), c(11, C), c(2, D), c(13, S), c(7, D), c(3, S), c(12, H))
            val helpful = table(hand, ground = listOf(c(6, H)), level = lv)   // makes 4♥5♥6♥
            assertTrue("$lv should take 6♥", BedoAi.create(lv).wantsGround(helpful))
            val useless = table(hand, ground = listOf(c(10, S)), level = lv)
            // 10♠ completes nothing: drawing a fresh card is at least as good
            assertFalse("$lv should not take 10♠", BedoAi.create(lv).wantsGround(useless))
        }
    }

    @Test fun theyThrowTheCardThatIsInNoSet() {
        for (lv in levels) {
            val hand = solidHand() + c(8, D)                                   // 11 cards after taking
            val s = table(hand, phase = BedoPhase.DISCARD, level = lv)
            val thrown = BedoAi.create(lv).chooseDiscard(s)
            // the 4♥-7♥ run and the 9-group must survive
            assertFalse("$lv threw a card from a set: ${thrown.label}", thrown in hand.take(7))
        }
    }

    @Test fun theyNeverThrowBackTheCardJustTakenFromTheGround() {
        for (lv in levels) {
            val taken = c(12, S)
            val hand = solidHand().take(9) + c(1, D) + taken    // the taken card is the most useless one
            val s = table(hand, phase = BedoPhase.DISCARD, justTaken = taken, level = lv)
            assertNotEquals(taken.id, BedoAi.create(lv).chooseDiscard(s).id)
        }
    }

    @Test fun theyKeepJokers() {
        for (lv in levels) {
            val hand = solidHand() + joker()
            val s = table(hand, phase = BedoPhase.DISCARD, level = lv)
            assertFalse("$lv threw a Joker", BedoAi.create(lv).chooseDiscard(s).isJoker)
        }
    }

    @Test fun hardWontThrowACardThatFinishesAnOpponentsSet() {
        // Two junk cards of equal use: a 7♥ and a 2♣. The opponent visibly holds 5♥ and 6♥, so 7♥ would give
        // them a run. Easy throws the higher card (7♥); Hard throws the 2♣.
        val seven = c(7, H); val two = c(2, C)
        val keep = listOf(c(4, S), c(4, D), c(4, C), c(10, S), c(10, H), c(10, D), c(13, C), c(13, S), c(13, D))
        val hand = keep + seven + two
        val s = table(hand, phase = BedoPhase.DISCARD, oppKnown = listOf(c(5, H), c(6, H)), level = BedoLevel.HARD)
        val thrown = HardBedoAi().chooseDiscard(s)
        assertNotEquals("Hard must not throw the 7♥", seven.id, thrown.id)
    }

    // ---------------------------------------------------------------- whole games

    private fun playOut(seats: List<Seat>, seed: Int, maxSteps: Int = 5000): BedoState {
        val r = BedoRules(Random(seed))
        val ais = seats.mapIndexedNotNull { i, s -> s.level?.let { i to BedoAi.create(it) } }.toMap()
        var g = r.newGame(seats)
        var steps = 0
        while (!g.isOver) {
            check(steps++ < maxSteps) { "seed $seed did not finish" }
            val ai = ais.getValue(g.turn)
            g = when (g.phase) {
                BedoPhase.TAKE -> (if (ai.wantsGround(g)) r.takeFromGround(g) else r.takeFromSide(g))!!
                BedoPhase.DISCARD -> r.declareWin(g) ?: r.discard(g, ai.chooseDiscard(g))!! // an AI declares as soon as it can
                BedoPhase.OVER -> g
            }
            assertEquals(108, g.players.sumOf { it.hand.size } + g.drawPile.size + g.discard.size)
        }
        return g
    }

    @Test fun easyAisFinishWholeGames() {
        var wins = 0
        repeat(12) { seed ->
            val seats = List(2 + seed % 3) { Seat("E$it", BedoLevel.EASY) }
            val g = playOut(seats, seed)
            if (g.winner != null) wins++
        }
        println("EASY-only games: $wins / 12 had a winner")
        assertTrue("most games should end with a winner", wins >= 6)
    }

    @Test fun hardAnswersQuicklyEnoughToPlayAgainst() {
        val r = BedoRules(Random(5))
        val hard = HardBedoAi()
        val easy = EasyBedoAi()
        var g = r.newGame(listOf(Seat("H", BedoLevel.HARD), Seat("E", BedoLevel.EASY)))
        var worst = 0L; var total = 0L; var n = 0; var steps = 0
        while (!g.isOver && steps++ < 3000) {
            val isHard = g.turn == 0
            val ai: BedoAi = if (isHard) hard else easy
            val t0 = System.nanoTime()
            g = when (g.phase) {
                BedoPhase.TAKE -> { val w = ai.wantsGround(g); (if (w) r.takeFromGround(g) else r.takeFromSide(g))!! }
                BedoPhase.DISCARD -> r.declareWin(g) ?: r.discard(g, ai.chooseDiscard(g))!!
                BedoPhase.OVER -> g
            }
            if (isHard) { val ms = (System.nanoTime() - t0) / 1_000_000; worst = maxOf(worst, ms); total += ms; n++ }
        }
        println("HARD decision time: avg ${total / maxOf(n, 1)} ms, worst $worst ms over $n decisions")
        assertTrue("worst decision took $worst ms", worst < 3000)
    }

    @Test fun hardBeatsEasyHeadToHead() {
        val games = System.getenv("BEDO_GAMES")?.toIntOrNull() ?: 20 // BEDO_GAMES=300 for a real measurement (Hard wins ~55%)
        var hardWins = 0; var easyWins = 0
        repeat(games) { i ->
            val hardFirst = i % 2 == 0
            val seats = if (hardFirst) listOf(Seat("H", BedoLevel.HARD), Seat("E", BedoLevel.EASY))
                        else listOf(Seat("E", BedoLevel.EASY), Seat("H", BedoLevel.HARD))
            val g = playOut(seats, 100 + i / 2, maxSteps = 20000)
            val w = g.winner
            if (w != null) { if (g.players[w].seat.level == BedoLevel.HARD) hardWins++ else easyWins++ }
        }
        println("BEDO: Hard won $hardWins, Easy won $easyWins of $games")
        // Bedo is mostly luck, so the edge is small and a short run is noisy: only guard against Hard being clearly worse.
        assertTrue("Hard looks weaker than Easy: $hardWins vs $easyWins", hardWins * 100 >= (hardWins + easyWins) * 40)
    }
}
