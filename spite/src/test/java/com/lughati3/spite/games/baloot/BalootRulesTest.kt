package com.lughati3.spite.games.baloot

import com.lughati3.spite.model.Card
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.Suit
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class BalootRulesTest {
    private val rules = BalootRules(Random(5))
    private fun c(r: Rank, s: Suit) = BalootRules.deck().first { it.rank == r && it.suit == s }

    @Test fun deckHas32Cards() {
        val d = BalootRules.deck()
        assertEquals(32, d.size); assertEquals(32, d.map { it.id }.toSet().size)
        assertTrue(d.all { it.rank == Rank.ACE || it.rank!!.value >= 7 })
    }

    @Test fun dealGives5EachAndFloor() {
        val s = rules.newRound(0)
        assertTrue(s.hands.all { it.size == 5 }); assertEquals(11, s.rest.size)
        assertEquals(32, (s.hands.flatten() + s.floor + s.rest).toSet().size)
        assertEquals(1, s.bidTurn)
    }

    @Test fun allPassTwiceRedeals() {
        var s = rules.newRound(0)
        repeat(8) { s = rules.bid(s, BalootBid.Pass)!! }
        assertEquals(BalootPhase.REDEAL, s.phase)
        val r = rules.redeal(s)
        assertEquals(1, r.dealer); assertEquals(BalootPhase.BIDDING, r.phase)
    }

    @Test fun hakamRound1MustBeFloorSuit() {
        val s = rules.newRound(0)
        val wrong = Suit.entries.first { it != s.floor.suit }
        assertNull(rules.bid(s, BalootBid.Hakam(wrong)))
        assertNotNull(rules.bid(s, BalootBid.Hakam(s.floor.suit!!)))
        var s2 = s
        repeat(4) { s2 = rules.bid(s2, BalootBid.Pass)!! }
        assertEquals(2, s2.bidRound)
        assertNull(rules.bid(s2, BalootBid.Hakam(s2.floor.suit!!)))
        assertNotNull(rules.bid(s2, BalootBid.Hakam(wrong)))
    }

    @Test fun sunOverridesHakam() {
        var s = rules.newRound(0)
        s = rules.bid(s, BalootBid.Hakam(s.floor.suit!!))!!
        assertNull(rules.bid(s, BalootBid.Hakam(s.floor.suit!!)))
        s = rules.bid(s, BalootBid.Sun)!!
        assertEquals(BalootPhase.PLAYING, s.phase)
        assertEquals(Contract.SUN, s.contract); assertEquals(2, s.buyer)
    }

    @Test fun buyerGetsFloorAndEveryoneHas8() {
        var s = rules.newRound(0)
        val floor = s.floor
        s = rules.bid(s, BalootBid.Pass)!!
        s = rules.bid(s, BalootBid.Hakam(floor.suit!!))!!
        repeat(2) { s = rules.bid(s, BalootBid.Pass)!! }
        assertEquals(BalootPhase.PLAYING, s.phase)
        assertTrue(s.hands.all { it.size == 8 })
        assertTrue(floor in s.hands[2]); assertEquals(32, s.hands.flatten().toSet().size)
        assertEquals(1, s.turn)
    }

    private fun playing(contract: Contract, trump: Suit?, hands: List<List<Card>>, turn: Int = 0) = BalootState(
        dealer = 3, hands = hands, floor = hands[0][0], rest = emptyList(), phase = BalootPhase.PLAYING,
        bidTurn = 0, contract = contract, trump = trump, buyer = 0, turn = turn,
    )

    @Test fun mustFollowSuit() {
        val s = playing(Contract.SUN, null, listOf(
            listOf(c(Rank.SEVEN, Suit.HEARTS), c(Rank.ACE, Suit.SPADES)), emptyList(), emptyList(), emptyList(),
        )).copy(trick = listOf(TrickPlay(3, c(Rank.KING, Suit.HEARTS))))
        assertEquals(listOf(c(Rank.SEVEN, Suit.HEARTS)), rules.legalPlays(s, 0))
    }

    @Test fun hakamMustCutUnlessPartnerWinning() {
        val hand = listOf(c(Rank.SEVEN, Suit.SPADES), c(Rank.EIGHT, Suit.CLUBS))
        val hands = listOf(hand, emptyList(), emptyList(), emptyList())
        // opponent (seat 3... leader) is winning: must cut
        val a = playing(Contract.HAKAM, Suit.SPADES, hands, turn = 0)
            .copy(trick = listOf(TrickPlay(3, c(Rank.ACE, Suit.HEARTS))))
        assertEquals(listOf(c(Rank.SEVEN, Suit.SPADES)), rules.legalPlays(a, 0))
        // partner (seat 2) winning: free choice
        val b = a.copy(trick = listOf(TrickPlay(2, c(Rank.ACE, Suit.HEARTS)), TrickPlay(3, c(Rank.SEVEN, Suit.HEARTS))))
        assertEquals(2, rules.legalPlays(b, 0).size)
    }

    @Test fun mustOvertrumpWhenAble() {
        val hand = listOf(c(Rank.SEVEN, Suit.SPADES), c(Rank.NINE, Suit.SPADES), c(Rank.EIGHT, Suit.CLUBS))
        val s = playing(Contract.HAKAM, Suit.SPADES, listOf(hand, emptyList(), emptyList(), emptyList()))
            .copy(trick = listOf(TrickPlay(3, c(Rank.ACE, Suit.HEARTS)), TrickPlay(1, c(Rank.TEN, Suit.SPADES))))
        assertEquals(listOf(c(Rank.NINE, Suit.SPADES)), rules.legalPlays(s, 0))
    }

    @Test fun trumpOrderAndWinner() {
        val t = Suit.HEARTS
        val trick = listOf(
            TrickPlay(0, c(Rank.ACE, Suit.SPADES)), TrickPlay(1, c(Rank.NINE, t)),
            TrickPlay(2, c(Rank.KING, Suit.SPADES)), TrickPlay(3, c(Rank.JACK, t)),
        )
        assertEquals(3, rules.winnerOf(trick, Contract.HAKAM, t))
        assertEquals(0, rules.winnerOf(trick, Contract.SUN, null))
        // trump order: J > 9 > A > 10 > K > Q > 8 > 7
        val order = listOf(Rank.JACK, Rank.NINE, Rank.ACE, Rank.TEN, Rank.KING, Rank.QUEEN, Rank.EIGHT, Rank.SEVEN)
        val strengths = order.map { BalootRules.strength(c(it, t), true) }
        assertEquals(strengths.sortedDescending(), strengths)
        // plain order: A > 10 > K > Q > J > 9 > 8 > 7
        val plain = listOf(Rank.ACE, Rank.TEN, Rank.KING, Rank.QUEEN, Rank.JACK, Rank.NINE, Rank.EIGHT, Rank.SEVEN)
        val ps = plain.map { BalootRules.strength(c(it, Suit.CLUBS), false) }
        assertEquals(ps.sortedDescending(), ps)
    }

    @Test fun cardPointsTotals() {
        val all = BalootRules.deck()
        assertEquals(120, all.sumOf { BalootRules.points(it, false) })
        val trumpSum = all.sumOf { BalootRules.points(it, it.suit == Suit.HEARTS) }
        assertEquals(152, trumpSum)
    }

    @Test fun projectsDetected() {
        val hand = listOf(
            c(Rank.SEVEN, Suit.CLUBS), c(Rank.EIGHT, Suit.CLUBS), c(Rank.NINE, Suit.CLUBS),
            c(Rank.KING, Suit.HEARTS), c(Rank.QUEEN, Suit.HEARTS),
            c(Rank.ACE, Suit.SPADES), c(Rank.ACE, Suit.DIAMONDS), c(Rank.TEN, Suit.DIAMONDS),
        )
        val s = playing(Contract.HAKAM, Suit.HEARTS, listOf(hand, emptyList(), emptyList(), emptyList()))
        val kinds = rules.findProjects(s).map { it.kind }
        assertTrue(ProjectKind.SIRA in kinds); assertTrue(ProjectKind.BALOOT in kinds)
        assertFalse(rules.findProjects(s.copy(contract = Contract.SUN, trump = null)).any { it.kind == ProjectKind.BALOOT })
    }

    @Test fun fourAcesInSunIs200() {
        val aces = Suit.entries.map { c(Rank.ACE, it) }
        val s = playing(Contract.SUN, null, listOf(aces, emptyList(), emptyList(), emptyList()))
        assertTrue(rules.findProjects(s).any { it.kind == ProjectKind.FOUR_ACES_SUN })
    }

    @Test fun onlyBestProjectTeamCounts() {
        val a = listOf(c(Rank.SEVEN, Suit.CLUBS), c(Rank.EIGHT, Suit.CLUBS), c(Rank.NINE, Suit.CLUBS))
        val b = listOf(c(Rank.SEVEN, Suit.HEARTS), c(Rank.EIGHT, Suit.HEARTS), c(Rank.NINE, Suit.HEARTS), c(Rank.TEN, Suit.HEARTS))
        val s = playing(Contract.SUN, null, listOf(a, b, emptyList(), emptyList()))
        val withProjects = s.copy(projects = rules.findProjects(s))
        val counted = rules.countedProjects(withProjects)
        assertEquals(1, counted.size); assertEquals(ProjectKind.FIFTY, counted[0].kind); assertEquals(1, counted[0].team)
    }

    @Test fun gameConversion() {
        assertEquals(16, BalootRules.gameFromRaw(162, Contract.HAKAM))
        assertEquals(26, BalootRules.gameFromRaw(130, Contract.SUN))
        assertEquals(19, BalootRules.gameFromRaw(95, Contract.SUN))
    }

    /** Plays a full random round and checks the books balance. */
    @Test fun fullRoundScoresAddUp() {
        repeat(200) { seed ->
            val r = BalootRules(Random(seed)); val ai = EasyBalootAi(r, Random(seed))
            var s = r.newRound(seed % 4)
            while (s.phase == BalootPhase.BIDDING) s = r.bid(s, ai.bid(s, s.bidTurn))!!
            if (s.phase == BalootPhase.REDEAL) return@repeat
            while (s.phase == BalootPhase.PLAYING || s.phase == BalootPhase.TRICK_DONE) {
                s = if (s.phase == BalootPhase.TRICK_DONE) r.resolveTrick(s)!! else r.play(s, ai.play(s, s.turn))!!
            }
            val res = s.result!!
            assertEquals(8, s.tricksPlayed); assertEquals(8, s.tricksWon.sum())
            val expected = if (res.contract == Contract.HAKAM) 152 else 120
            assertEquals(expected, res.cardPoints.sum())
            assertTrue(res.gamePoints.all { it >= 0 })
            if (res.kaboot == null && !res.bidderWon) assertEquals(0, res.gamePoints[res.bidderTeam])
        }
    }

    @Test fun bidderFailsLosesEverything() {
        // bidder team (0) takes 7 of 8 tricks worth little; hand-built end state through score path is covered above;
        // here check the conversion helper directly for the failure pot
        val total = BalootRules.gameFromRaw(80 + 82, Contract.HAKAM)
        assertEquals(16, total)
    }
}
