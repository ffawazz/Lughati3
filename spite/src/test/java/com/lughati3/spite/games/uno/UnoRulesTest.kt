package com.lughati3.spite.games.uno

import com.lughati3.spite.games.bedo.BedoLevel
import com.lughati3.spite.games.bedo.Seat
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnoRulesTest {
    private val rules = UnoRules(Random(4))
    private var id = 900
    private fun n(color: UnoColor, number: Int) = UnoCard(id++, color, UnoKind.NUMBER, number)
    private fun a(color: UnoColor, kind: UnoKind) = UnoCard(id++, color, kind)
    private fun wild() = UnoCard(id++, null, UnoKind.WILD)
    private fun wild4() = UnoCard(id++, null, UnoKind.WILD_FOUR)
    private fun seats(count: Int) = List(count) { Seat("P$it", null) }
    private val R = UnoColor.RED; private val B = UnoColor.BLUE; private val G = UnoColor.GREEN; private val Y = UnoColor.YELLOW

    /** A table with explicit hands; the top card is [top], the match colour [color], [turn] to play. */
    private fun table(hands: List<List<UnoCard>>, top: UnoCard, color: UnoColor = top.color ?: R, turn: Int = 0, direction: Int = 1) =
        UnoState(
            players = hands.mapIndexed { i, h -> UnoPlayer(Seat("P$i", null), h) },
            drawPile = List(30) { n(Y, it % 10) }, discard = listOf(top), turn = turn, direction = direction,
            color = color, phase = UnoPhase.PLAY, missing = hands.map { emptySet() },
        )

    @Test fun theDeckHas108CardsInTheRightMix() {
        val deck = UnoDeck.create()
        assertEquals(108, deck.size)
        assertEquals(108, deck.map { it.id }.toSet().size)
        for (c in UnoColor.entries) {
            assertEquals(1, deck.count { it.color == c && it.kind == UnoKind.NUMBER && it.number == 0 })
            for (k in 1..9) assertEquals(2, deck.count { it.color == c && it.kind == UnoKind.NUMBER && it.number == k })
            for (kind in listOf(UnoKind.SKIP, UnoKind.REVERSE, UnoKind.DRAW_TWO)) assertEquals(2, deck.count { it.color == c && it.kind == kind })
        }
        assertEquals(4, deck.count { it.kind == UnoKind.WILD })
        assertEquals(4, deck.count { it.kind == UnoKind.WILD_FOUR })
    }

    @Test fun dealGivesSevenEachAndNeverStartsWithAWildDrawFour() {
        repeat(60) { seed ->
            val g = UnoRules(Random(seed)).newGame(seats(2 + seed % 5))
            // a starting Draw Two hands the first player two extra cards
            val extra = if (g.top.kind == UnoKind.DRAW_TWO) 2 else 0
            assertEquals(7 * g.players.size + extra, g.players.sumOf { it.hand.size })
            assertTrue(g.top.kind != UnoKind.WILD_FOUR)
            assertEquals(108, g.players.sumOf { it.hand.size } + g.drawPile.size + g.discard.size)
        }
    }

    @Test fun youMayPlayTheSameColourNumberOrSymbol() {
        val top = n(R, 5)
        val hand = listOf(n(R, 9), n(B, 5), n(B, 7), a(G, UnoKind.SKIP), wild())
        val s = table(listOf(hand, List(7) { n(Y, 1) }), top)
        assertEquals(listOf(hand[0], hand[1], hand[4]), rules.playable(s))
        val onSkip = table(listOf(hand + a(B, UnoKind.SKIP), List(7) { n(Y, 1) }), a(R, UnoKind.SKIP))
        assertTrue(onSkip.players[0].hand.last() in rules.playable(onSkip))     // a Skip on a Skip, any colour
    }

    @Test fun aWildDrawFourIsOnlyLegalWithoutTheMatchingColour() {
        val legal = table(listOf(listOf(n(B, 1), wild4()), List(7) { n(Y, 1) }), n(R, 3))
        assertTrue(legal.players[0].hand.last() in rules.playable(legal))
        val illegal = table(listOf(listOf(n(R, 1), wild4()), List(7) { n(Y, 1) }), n(R, 3))
        assertFalse(illegal.players[0].hand.last() in rules.playable(illegal))
    }

    @Test fun aWildNeedsAColourAndSetsIt() {
        val w = wild()
        val s = table(listOf(listOf(w, n(R, 1)), List(7) { n(Y, 1) }), n(R, 3))
        assertNull(rules.play(s, w))
        val after = rules.play(s, w, G)!!
        assertEquals(G, after.color)
        assertEquals(1, after.turn)
    }

    @Test fun skipReverseAndDrawCardsActOnTheNextPlayer() {
        val hands = { extra: UnoCard -> listOf(listOf(extra, n(R, 1)), List(7) { n(Y, 1) }, List(7) { n(Y, 2) }, List(7) { n(Y, 3) }) }
        val skip = a(R, UnoKind.SKIP)
        assertEquals(2, rules.play(table(hands(skip), n(R, 3)), skip)!!.turn)                      // seat 1 is skipped

        val reverse = a(R, UnoKind.REVERSE)
        val r4 = rules.play(table(hands(reverse), n(R, 3)), reverse)!!
        assertEquals(-1, r4.direction)
        assertEquals(3, r4.turn)                                                                     // play goes the other way

        val two = a(R, UnoKind.DRAW_TWO)
        val d2 = rules.play(table(hands(two), n(R, 3)), two)!!
        assertEquals(9, d2.players[1].hand.size)                                                    // seat 1 draws 2...
        assertEquals(2, d2.turn)                                                                     // ...and misses the turn

        val four = wild4()
        val d4 = rules.play(table(listOf(listOf(four, n(B, 1)), List(7) { n(Y, 1) }, List(7) { n(Y, 2) }), n(R, 3)), four, B)!!
        assertEquals(11, d4.players[1].hand.size)
        assertEquals(2, d4.turn)
        assertEquals(B, d4.color)
    }

    @Test fun withTwoPlayersAReverseIsASkip() {
        val reverse = a(R, UnoKind.REVERSE)
        val s = table(listOf(listOf(reverse, n(R, 1)), List(7) { n(Y, 1) }), n(R, 3))
        val after = rules.play(s, reverse)!!
        assertEquals(0, after.turn)                       // the same player goes again
    }

    @Test fun cardsThatDoNotFitAreRefused() {
        val s = table(listOf(listOf(n(B, 7), n(R, 1)), List(7) { n(Y, 1) }), n(R, 3))
        assertNull(rules.play(s, s.players[0].hand[0]))
        assertNull(rules.play(s, n(R, 9)))                // not even in the hand
    }

    // ---------------------------------------------------------------- drawing

    @Test fun youMayOnlyDrawWhenNothingCanBePlayed() {
        val playable = table(listOf(listOf(n(R, 1), n(B, 2)), List(7) { n(Y, 1) }), n(R, 3))
        assertNull(rules.draw(playable))
        val stuck = table(listOf(listOf(n(B, 1), n(G, 2)), List(7) { n(Y, 1) }), n(R, 3))
        val after = rules.draw(stuck)!!
        assertEquals(3, after.players[0].hand.size)
        assertTrue(R in after.missing[0])                  // everybody has seen that seat could not match red
    }

    @Test fun aDrawnCardThatFitsMayBePlayedOrKept() {
        val base = table(listOf(listOf(n(B, 1), n(G, 2)), List(7) { n(Y, 1) }), n(R, 3))
        val withRed = base.copy(drawPile = listOf(n(Y, 4), n(R, 8)))             // the top of the pile is a red 8
        val drew = rules.draw(withRed)!!
        assertEquals(UnoPhase.DRAWN, drew.phase)
        assertEquals(listOf(drew.drawn!!), rules.playable(drew))                   // only the drawn card may be played now
        assertNotNull(rules.play(drew, drew.drawn!!))
        val kept = rules.pass(drew)!!
        assertEquals(1, kept.turn)
        assertEquals(3, kept.players[0].hand.size)

        val noFit = base.copy(drawPile = listOf(n(Y, 4), n(B, 8)))                // blue 8: does not fit red 3
        assertEquals(1, rules.draw(noFit)!!.turn)                                  // so the turn just passes
    }

    @Test fun theDrawPileIsRebuiltFromTheDiscards() {
        val s = table(listOf(listOf(n(B, 1), n(G, 2)), List(7) { n(Y, 1) }), n(R, 3))
            .copy(drawPile = emptyList(), discard = List(6) { n(R, it) })
        val after = rules.draw(s)!!
        assertEquals(1, after.discard.size)
        assertEquals(3, after.players[0].hand.size)
        assertEquals(4, after.drawPile.size)
    }

    @Test fun penaltyCardsGoToTheRightPlayer() {
        val s = table(listOf(List(2) { n(R, 1) }, List(2) { n(R, 2) }), n(R, 3))
        val after = rules.penalty(s, 1, 2)
        assertEquals(4, after.players[1].hand.size)
        assertEquals(2, after.players[0].hand.size)
    }

    // ---------------------------------------------------------------- winning

    @Test fun playingYourLastCardWins() {
        val last = n(R, 9)
        val s = table(listOf(listOf(last), List(7) { n(Y, 1) }), n(R, 3))
        val after = rules.play(s, last)!!
        assertTrue(after.isOver)
        assertEquals(0, after.winner)
        assertNull(rules.play(after, n(R, 1)))
    }

    @Test fun missingColoursClearWhenThatColourIsPlayed() {
        val s = table(listOf(listOf(n(R, 1), n(B, 2)), List(7) { n(Y, 1) }), n(R, 3)).let { it.copy(missing = listOf(setOf(R, G), emptySet())) }
        val after = rules.play(s, s.players[0].hand[0])!!                      // plays a red card
        assertEquals(setOf(G), after.missing[0])
    }

    @Test fun wholeGamesConserveTheCardsAndFinish() {
        repeat(40) { seed ->
            val r = UnoRules(Random(seed))
            val seatList = List(2 + seed % 5) { Seat("A$it", if (it % 2 == 0) BedoLevel.HARD else BedoLevel.EASY) }
            val ais = seatList.indices.associateWith { UnoAi.create(seatList[it].level!!, r, Random(seed + it)) }
            var s = r.newGame(seatList)
            var steps = 0
            while (!s.isOver) {
                check(steps++ < 20_000) { "seed $seed did not finish" }
                s = when (val act = ais.getValue(s.turn).decide(s)) {
                    is UnoAction.Play -> r.play(s, act.card, act.color)!!
                    UnoAction.Draw -> r.draw(s)!!
                    UnoAction.Pass -> r.pass(s)!!
                }
                assertEquals(108, s.players.sumOf { it.hand.size } + s.drawPile.size + s.discard.size)
            }
            assertEquals(0, s.players[s.winner!!].hand.size)
        }
    }
}
