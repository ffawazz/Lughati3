package com.lughati3.spite.games.rummikub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RummikubMeldsTest {
    private val f = TileFactory()
    private fun valid(tiles: List<RTile>) = RMelds.isValid(tiles)

    @Test fun theDeckHas106Tiles() {
        val deck = RTiles.deck()
        assertEquals(106, deck.size)
        assertEquals(2, deck.count { it.isJoker })
        assertEquals(106, deck.map { it.id }.toSet().size)
        // two of every number in every colour
        for (c in 0..3) for (n in 1..13) assertEquals(2, deck.count { it.number == n && it.color == c })
    }

    @Test fun runsAreOneColourInSequence() {
        assertTrue(valid(f.run(BLUE, 4, 5, 6)))
        assertTrue(valid(f.run(RED, 1, 2, 3)))
        assertTrue(valid(f.run(BLACK, 11, 12, 13)))
        assertTrue(valid((1..13).map { f.t(it, ORANGE) }))
        assertFalse(valid(f.run(BLUE, 4, 5)))                                    // too short
        assertFalse(valid(f.run(BLUE, 4, 5, 7)))                                 // gap
        assertFalse(valid(listOf(f.t(4, BLUE), f.t(5, RED), f.t(6, BLUE))))      // mixed colours
        assertFalse(valid(f.run(BLUE, 12, 13, 1)))                               // 1 is always low: no wrap
        assertFalse(valid(listOf(f.t(5, BLUE), f.t(5, BLUE), f.t(6, BLUE))))     // the same tile twice
    }

    @Test fun groupsAreOneNumberInDifferentColours() {
        assertTrue(valid(listOf(f.t(7, BLACK), f.t(7, BLUE), f.t(7, RED))))
        assertTrue(valid(listOf(f.t(7, BLACK), f.t(7, BLUE), f.t(7, RED), f.t(7, ORANGE))))
        assertFalse(valid(listOf(f.t(7, BLACK), f.t(7, BLACK), f.t(7, RED))))    // two blacks
        assertFalse(valid(listOf(f.t(7, BLACK), f.t(7, BLUE), f.t(8, RED))))
        assertFalse(valid(listOf(f.t(7, BLACK), f.t(7, BLUE), f.t(7, RED), f.t(7, ORANGE), f.joker()))) // 5 tiles
    }

    @Test fun jokersStandInForAnyTile() {
        assertTrue(valid(listOf(f.t(5, BLUE), f.joker(), f.t(7, BLUE))))
        assertTrue(valid(listOf(f.t(5, BLUE), f.t(6, BLUE), f.joker())))
        assertTrue(valid(listOf(f.joker(), f.t(5, BLUE), f.t(6, BLUE))))
        assertTrue(valid(listOf(f.t(12, BLUE), f.t(13, BLUE), f.joker())))       // the Joker is the 11
        assertFalse(valid(listOf(f.t(13, BLUE), f.t(1, BLUE), f.joker())))       // would need a wrap
        assertTrue(valid(listOf(f.t(9, RED), f.t(9, BLUE), f.joker())))          // group
        assertTrue(valid(listOf(f.t(9, RED), f.joker(), f.joker())))             // one tile and two Jokers
        assertFalse(valid(listOf(f.t(3, RED), f.t(9, RED), f.joker())))          // one Joker can't bridge 4..8
    }

    @Test fun meldsAreWorthTheNumbersTheTilesStandFor() {
        assertEquals(15, RMelds.value(f.run(BLUE, 4, 5, 6)))
        assertEquals(30, RMelds.value(listOf(f.t(10, BLACK), f.t(10, BLUE), f.t(10, RED))))
        assertEquals(21, RMelds.value(listOf(f.t(7, BLACK), f.t(7, BLUE), f.joker())))   // the Joker counts as a 7
        assertEquals(18, RMelds.value(listOf(f.t(5, BLUE), f.t(6, BLUE), f.joker())))    // best reading: 5 6 7
        assertEquals(0, RMelds.value(f.run(BLUE, 4, 5)))                                  // not a meld
        assertEquals(36, RMelds.value(f.run(BLACK, 11, 12, 13)))
    }

    @Test fun meldsAreShownInReadingOrder() {
        val j = f.joker()
        val run = RMelds.ordered(listOf(f.t(7, RED), j, f.t(5, RED)))
        assertEquals(listOf(5, 0, 7), run.map { it.number })
        val group = RMelds.ordered(listOf(f.t(8, ORANGE), f.t(8, BLACK), f.t(8, RED)))
        assertEquals(listOf(BLACK, RED, ORANGE), group.map { it.color })
    }
}
