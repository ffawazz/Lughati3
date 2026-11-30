package com.lughati3.spite.games.bedo

import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.Suit
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BedoRulesTest {
    private val rules = BedoRules(Random(3))
    private var id = 500
    private fun c(r: Int, s: Suit) = Card(id++, Rank.fromValue(r), s)
    private fun seats(n: Int) = List(n) { Seat("P$it", null) }

    @Test fun theStartingPlayerGets11AndOthersGet10() {
        for (n in 2..5) {
            val g = rules.newGame(seats(n))
            val sizes = g.players.map { it.hand.size }
            assertEquals(1, sizes.count { it == 11 })
            assertEquals(n - 1, sizes.count { it == 10 })
            assertEquals(11, g.players[g.turn].hand.size)            // the first player holds 11
            assertEquals(108 - (10 * n + 1), g.drawPile.size)        // the rest is the side pile
            assertTrue(g.discard.isEmpty())
            assertEquals(BedoPhase.DISCARD, g.phase)                 // and must throw a card first
            assertEquals(108, g.players.sumOf { it.hand.size } + g.drawPile.size)
        }
    }

    @Test fun onlyTwoToFivePlayersAreAllowed() {
        for (n in listOf(1, 6)) {
            val failed = runCatching { rules.newGame(seats(n)) }.isFailure
            assertTrue("$n players should be refused", failed)
        }
    }

    @Test fun theFirstPlayerThrowsACardAndTheTurnMovesOn() {
        val g = rules.newGame(seats(3))
        assertNull(rules.takeFromSide(g))                            // can't take before throwing
        assertNull(rules.takeFromGround(g))
        val card = g.current.hand.first()
        val after = rules.discard(g, card)!!
        assertEquals(listOf(card), after.discard)
        assertEquals(10, after.players[g.turn].hand.size)
        assertEquals((g.turn + 1) % 3, after.turn)
        assertEquals(BedoPhase.TAKE, after.phase)
    }

    @Test fun takingFromTheSideAddsACardThenYouMustThrow() {
        var g = rules.newGame(seats(2))
        g = rules.discard(g, g.current.hand.first())!!
        val me = g.turn
        val top = g.drawPile.last()
        g = rules.takeFromSide(g)!!
        assertTrue(top in g.players[me].hand)
        assertEquals(11, g.players[me].hand.size)
        // winning is checked right away; with a random hand we are in the discard phase
        assertEquals(BedoPhase.DISCARD, g.phase)
        assertNull(rules.takeFromSide(g))                            // can't take twice
        // a card taken from the side may be thrown straight back
        assertNotNull(rules.discard(g, top))
    }

    @Test fun takingTheGroundCardGivesAKnownCardAndItCannotBeThrownBack() {
        var g = rules.newGame(seats(2))
        val thrown = g.current.hand.first()
        g = rules.discard(g, thrown)!!
        val me = g.turn
        g = rules.takeFromGround(g)!!
        assertTrue(thrown in g.players[me].hand)
        assertTrue(g.discard.isEmpty())
        assertEquals(listOf(thrown), g.known[me])                    // everybody saw it
        assertNull(rules.discard(g, thrown))                         // not allowed to throw it back
        assertFalse(thrown in rules.discardable(g))
        val other = g.players[me].hand.first { it != thrown }
        val after = rules.discard(g, other)!!
        assertEquals(listOf(other), after.discard)
        assertEquals(listOf(thrown), after.known[me])                // still holds the known card
    }

    @Test fun aKnownCardLeavesTheListWhenItIsThrownLater() {
        var g = rules.newGame(seats(2))
        val first = g.current.hand.first()
        g = rules.discard(g, first)!!
        g = rules.takeFromGround(g)!!                                // seat B holds `first` now
        val b = g.turn
        g = rules.discard(g, g.players[b].hand.first { it != first })!!
        g = rules.takeFromSide(g)!!                                  // seat A draws and throws something
        g = rules.discard(g, g.current.hand.first())!!
        g = rules.takeFromSide(g)!!                                  // B draws, then throws `first`
        val after = rules.discard(g, first)!!
        assertTrue(after.known[b].isEmpty())
    }

    // ---------------------------------------------------------------- winning

    private fun table(hand0: List<Card>, hand1: List<Card>, ground: List<Card> = emptyList(), side: List<Card> = emptyList()) =
        BedoState(
            players = listOf(BedoPlayer(Seat("A", null), hand0), BedoPlayer(Seat("B", null), hand1)),
            drawPile = side, discard = ground, turn = 0, phase = BedoPhase.TAKE,
            known = listOf(emptyList(), emptyList()),
        )

    /** 10 cards: a run, a group and a 3-card run, missing one card to be 4 + 3 + 4. */
    private fun almostWinning(): List<Card> =
        listOf(c(4, Suit.HEARTS), c(5, Suit.HEARTS), c(6, Suit.HEARTS), c(7, Suit.HEARTS)) +
            listOf(c(9, Suit.SPADES), c(9, Suit.HEARTS), c(9, Suit.CLUBS)) +
            listOf(c(1, Suit.SPADES), c(2, Suit.SPADES), c(3, Suit.SPADES))

    @Test fun takingTheCompletingCardDoesNotWinByItselfYouMustDeclare() {
        val missing = c(4, Suit.SPADES)
        val g = rules.takeFromGround(table(almostWinning(), List(10) { c(2, Suit.CLUBS) }, ground = listOf(missing)))!!
        assertFalse(g.isOver)                                         // nothing automatic
        assertEquals(BedoPhase.DISCARD, g.phase)
        assertTrue(rules.canDeclare(g))
        val won = rules.declareWin(g)!!
        assertTrue(won.isOver)
        assertEquals(0, won.winner)
        assertEquals(11, won.players[0].hand.size)
        assertNull(rules.discard(won, missing))                       // nothing more to do
    }

    @Test fun drawingTheWinningCardFromTheSideAlsoNeedsADeclaration() {
        val g = rules.takeFromSide(table(almostWinning(), List(10) { c(2, Suit.CLUBS) }, side = listOf(c(9, Suit.DIAMONDS), c(4, Suit.SPADES))))!!
        assertFalse(g.isOver)
        assertEquals(0, rules.declareWin(g)!!.winner)
    }

    @Test fun aFalseDeclarationIsRejectedAndNothingChanges() {
        val g = rules.takeFromGround(table(almostWinning(), List(10) { c(2, Suit.CLUBS) }, ground = listOf(c(12, Suit.DIAMONDS))))!!
        assertFalse(g.isOver)
        assertEquals(BedoPhase.DISCARD, g.phase)
        assertTrue(rules.canDeclare(g))                               // allowed to try...
        assertNull(rules.declareWin(g))                               // ...but the hand isn't all sets: rejected
        assertEquals(BedoPhase.DISCARD, g.phase)
        assertNull(rules.discard(g, g.justTaken!!))                   // the card just taken from the ground can't go back...
        assertNotNull(rules.discard(g, g.players[0].hand.first()))    // ...but the game goes on: the player throws another card
    }

    @Test fun youCannotDeclareBeforeTakingACard() {
        // the starting player holds 11 and must throw first, even if those 11 happen to be all sets
        val start = rules.newGame(seats(2))
        assertFalse(rules.canDeclare(start))
        assertNull(rules.declareWin(start))
        // and not in the take phase either
        val takePhase = table(almostWinning() + c(4, Suit.SPADES), List(10) { c(2, Suit.CLUBS) })
        assertNull(rules.declareWin(takePhase))
    }

    @Test fun theDeclarationWindowClosesWhenYouThrow() {
        var g = rules.takeFromSide(table(almostWinning(), List(10) { c(2, Suit.CLUBS) }, side = listOf(c(9, Suit.DIAMONDS))))!!
        assertTrue(g.tookThisTurn)
        g = rules.discard(g, g.players[0].hand.last())!!
        assertFalse(g.tookThisTurn)
        assertFalse(rules.canDeclare(g))
    }

    // ---------------------------------------------------------------- running out of cards

    @Test fun anEmptySidePileIsRebuiltFromTheGroundKeepingTheTopCard() {
        val ground = List(6) { c(it + 2, Suit.CLUBS) }
        val g = rules.takeFromSide(table(List(10) { c(13, Suit.HEARTS) }, List(10) { c(2, Suit.CLUBS) }, ground = ground, side = emptyList()))!!
        assertEquals(1, g.discard.size)
        assertEquals(ground.last(), g.discard.single())
        assertEquals(1, g.reshuffles)
        assertEquals(4, g.drawPile.size)                              // 5 cards were shuffled, one was drawn
        assertEquals(11, g.players[0].hand.size)
    }

    @Test fun whenNothingCanBeDrawnTheGameIsADraw() {
        val g = rules.takeFromSide(table(List(10) { c(13, Suit.HEARTS) }, List(10) { c(2, Suit.CLUBS) }, ground = listOf(c(3, Suit.CLUBS)), side = emptyList()))!!
        assertTrue(g.isOver); assertNull(g.winner); assertTrue(g.isDraw)
    }

    @Test fun theSidePileMayOnlyBeRebuiltAFewTimes() {
        val ground = List(5) { c(it + 2, Suit.CLUBS) }
        val s = table(List(10) { c(13, Suit.HEARTS) }, List(10) { c(2, Suit.CLUBS) }, ground = ground).copy(reshuffles = BedoRules.MAX_RESHUFFLES)
        val g = rules.takeFromSide(s)!!
        assertTrue(g.isDraw)
    }

    // ---------------------------------------------------------------- whole games

    @Test fun randomGamesAlwaysConserveTheCardsAndFinish() {
        repeat(30) { seed ->
            val r = BedoRules(Random(seed))
            var g = r.newGame(seats(2 + seed % 4))
            val rnd = Random(seed + 99)
            var steps = 0
            while (!g.isOver) {
                check(steps++ < 20_000) { "seed $seed did not finish" }
                g = when (g.phase) {
                    BedoPhase.TAKE -> (if (g.discard.isNotEmpty() && rnd.nextBoolean()) r.takeFromGround(g) else r.takeFromSide(g))!!
                    BedoPhase.DISCARD -> r.declareWin(g) ?: r.discard(g, r.discardable(g).random(rnd))!!
                    BedoPhase.OVER -> g
                }
                val total = g.players.sumOf { it.hand.size } + g.drawPile.size + g.discard.size
                assertEquals(108, total)
            }
        }
    }
}
