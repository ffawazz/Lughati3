package com.lughati3.spite.games.bedo

import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BedoSetsTest {
    private var id = 0
    private val H = Suit.HEARTS; private val S = Suit.SPADES; private val D = Suit.DIAMONDS; private val C = Suit.CLUBS

    private fun c(r: Int, s: Suit) = Card(id++, Rank.fromValue(r), s)
    private fun joker() = Card(id++, null, null)
    private fun run(s: Suit, vararg ranks: Int) = ranks.map { c(it, s) }
    private fun valid(cards: List<Card>) = BedoSets.isValidSet(cards)

    // ---------------------------------------------------------------- runs

    @Test fun runsAreSameSuitInSequence() {
        assertTrue(valid(run(H, 4, 5, 6)))
        assertTrue(valid(run(H, 4, 5, 6, 7, 8)))
        assertFalse(valid(run(H, 4, 5, 7)))                       // gap
        assertFalse(valid(listOf(c(4, H), c(5, S), c(6, H))))     // mixed suits
        assertFalse(valid(run(H, 4, 5)))                          // too short
        assertFalse(valid(listOf(c(5, H), c(5, H), c(6, H))))     // the same card twice (two decks)
    }

    @Test fun theAceIsLowOrHighButNeverWraps() {
        assertTrue(valid(run(S, 1, 2, 3)))                         // A 2 3
        assertTrue(valid(run(S, 12, 13, 1)))                       // Q K A
        assertTrue(valid(run(S, 10, 11, 12, 13, 1)))               // 10 J Q K A
        assertFalse(valid(run(S, 13, 1, 2)))                       // K A 2 wraps round
        assertFalse(valid(run(S, 11, 12, 13, 1, 2)))               // J Q K A 2
        assertTrue(valid((1..13).map { c(it, D) }))                // the full A..K run
    }

    @Test fun jokersFillGapsAndEnds() {
        assertTrue(valid(listOf(c(5, D), joker(), c(7, D))))       // gap
        assertTrue(valid(listOf(c(5, D), c(6, D), joker())))       // extend above
        assertTrue(valid(listOf(joker(), c(5, D), c(6, D))))       // extend below
        assertTrue(valid(listOf(c(1, H), c(13, H), joker())))      // A K + joker = Q K A
        assertTrue(valid(listOf(c(1, H), c(2, H), joker())))
        assertFalse(valid(listOf(c(2, H), c(9, H), joker())))      // one joker cannot bridge 3..8
        assertTrue(valid(listOf(c(2, H), c(9, H)) + List(6) { joker() })) // but six can
        assertFalse(valid(listOf(c(1, H), c(2, H), c(13, H), joker(), joker()))) // would need A to be both ends
    }

    // ---------------------------------------------------------------- groups

    @Test fun groupsAreSameNumberInDifferentSuits() {
        assertTrue(valid(listOf(c(9, S), c(9, H), c(9, C))))
        assertTrue(valid(listOf(c(9, S), c(9, H), c(9, C), c(9, D))))
        assertFalse(valid(listOf(c(9, S), c(9, H), c(9, H))))      // two hearts
        assertFalse(valid(listOf(c(9, S), c(9, H), c(8, C))))
        assertFalse(valid(listOf(c(9, S), c(9, H), c(9, C), c(9, D), joker()))) // 5 cards cannot be 4 suits
        assertTrue(valid(listOf(c(9, S), c(9, H), joker())))
        assertTrue(valid(listOf(c(9, S), joker(), joker())))
        assertTrue(valid(listOf(joker(), joker(), joker())))       // any number of Jokers
        assertTrue(valid(listOf(c(9, S), c(9, H), joker(), joker()))) // two Jokers = the other two suits
    }

    // ---------------------------------------------------------------- the whole hand

    @Test fun elevenCardsInSetsWin() {
        val hand = run(H, 4, 5, 6, 7) + listOf(c(9, S), c(9, H), c(9, C)) + run(S, 1, 2, 3, 4)
        assertEquals(11, hand.size)
        assertTrue(BedoSets.canWin(hand))
        val sets = BedoSets.winningSets(hand)!!
        assertEquals(11, sets.sumOf { it.size })
        assertTrue(sets.all { valid(it) })
    }

    @Test fun oneLooseCardMeansNoWin() {
        val hand = run(H, 4, 5, 6, 7) + listOf(c(9, S), c(9, H), c(9, C)) + run(S, 1, 2, 3) + c(12, D)
        assertEquals(11, hand.size)
        assertFalse(BedoSets.canWin(hand))
        assertNull(BedoSets.winningSets(hand))
        assertEquals(10, BedoSets.maxMelded(hand))                // everything except the Q♦
    }

    @Test fun findsThePartitionWhenOnlyOneWorks() {
        // 3♠..7♠ (5) + 7♥ 7♦ 7♣ (the sevens group needs a spade, so the run must not take the 7♠... it can't both)
        val hand = run(S, 3, 4, 5, 6) + listOf(c(7, S), c(7, H), c(7, D), c(7, C)) + run(D, 9, 10, 11)
        // 3♠4♠5♠6♠ is a run, 7♠7♥7♦7♣ a group, 9♦10♦J♦ a run
        assertTrue(BedoSets.canWin(hand))
    }

    @Test fun jokersCompleteTheHand() {
        val hand = run(H, 4, 5) + joker() + listOf(c(9, S), c(9, H), joker()) + run(S, 1, 2, 3, 4, 5)
        assertEquals(11, hand.size)
        assertTrue(BedoSets.canWin(hand))
    }

    @Test fun identicalCardsFromBothDecksAreHandledCorrectly() {
        // two 7♥ cannot share a run, but can sit in two different sets
        val hand = run(H, 5, 6, 7) + run(H, 7, 8, 9) + run(S, 2, 3, 4, 5, 6)
        assertTrue(BedoSets.canWin(hand))
        assertFalse(valid(run(H, 5, 6, 7, 7, 8, 9)))
    }

    // ---------------------------------------------------------------- the arranged view

    @Test fun arrangementShowsSetsThenLooseCards() {
        val hand = listOf(c(12, D), c(9, S)) + run(H, 4, 5, 6) + listOf(c(9, C), c(9, H))
        val a = BedoSets.arrange(hand)
        assertEquals(2, a.sets.size)
        assertEquals(listOf(Rank.QUEEN, Rank.NINE).toSet(), a.loose.map { it.rank }.toSet().intersect(setOf(Rank.QUEEN)) + Rank.NINE)
        assertEquals(1, a.loose.size)
        assertEquals(Rank.QUEEN, a.loose.single().rank)
        assertEquals(hand.size, a.sets.sumOf { it.size } + a.loose.size)
    }

    @Test fun jokersAreShownInTheGapsOfARun() {
        val j = joker()
        val shown = BedoSets.orderSet(listOf(j, c(7, D), c(5, D)))
        assertEquals(listOf(Rank.FIVE, null, Rank.SEVEN), shown.map { it.rank })
    }

    @Test fun anAceRunIsOrderedWithTheAceAtTheRightEnd() {
        val high = BedoSets.orderSet(listOf(c(1, H), c(13, H), c(12, H)))
        assertEquals(listOf(12, 13, 1), high.map { it.rank!!.value })
        val low = BedoSets.orderSet(listOf(c(3, H), c(1, H), c(2, H)))
        assertEquals(listOf(1, 2, 3), low.map { it.rank!!.value })
    }

    @Test fun tinyHandsAreHandledWithoutErrors() {
        assertFalse(BedoSets.canWin(emptyList()))
        assertEquals(0, BedoSets.maxMelded(listOf(c(1, H), c(2, H))))
        assertNotNull(BedoSets.arrange(listOf(c(1, H))))
    }
}
