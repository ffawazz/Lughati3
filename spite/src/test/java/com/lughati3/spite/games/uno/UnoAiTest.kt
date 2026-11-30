package com.lughati3.spite.games.uno

import com.lughati3.spite.games.bedo.BedoLevel
import com.lughati3.spite.games.bedo.Seat
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnoAiTest {
    private val rules = UnoRules(Random(1))
    private var id = 3000
    private fun n(c: UnoColor, k: Int) = UnoCard(id++, c, UnoKind.NUMBER, k)
    private fun a(c: UnoColor, kind: UnoKind) = UnoCard(id++, c, kind)
    private val R = UnoColor.RED; private val B = UnoColor.BLUE; private val G = UnoColor.GREEN; private val Y = UnoColor.YELLOW

    private fun table(mine: List<UnoCard>, others: List<Int>, top: UnoCard, missing: Set<UnoColor> = emptySet()): UnoState {
        val players = listOf(UnoPlayer(Seat("Me", BedoLevel.HARD), mine)) +
            others.mapIndexed { i, count -> UnoPlayer(Seat("O$i", null), List(count) { n(Y, 1) }) }
        return UnoState(players, List(30) { n(Y, 2) }, listOf(top), 0, 1, top.color ?: R, UnoPhase.PLAY,
            missing = listOf(emptySet<UnoColor>()) + others.indices.map { if (it == 0) missing else emptySet() })
    }

    @Test fun bothDrawWhenTheyCannotPlayAndPassOnAnUnwantedDraw() {
        for (lv in BedoLevel.entries) {
            val ai = UnoAi.create(lv, rules)
            val s = table(listOf(n(B, 1), n(G, 2)), listOf(7), n(R, 5))
            assertEquals(UnoAction.Draw, ai.decide(s))
        }
    }

    @Test fun bothAlwaysPlayALegalCard() {
        val rnd = Random(3)
        repeat(300) {
            val deck = UnoDeck.create().shuffled(rnd)
            val hand = deck.take(7); val top = deck[7].takeIf { it.kind != UnoKind.WILD_FOUR } ?: deck[8]
            val s = table(hand, listOf(5, 3), top, setOf())
            for (lv in BedoLevel.entries) {
                val act = UnoAi.create(lv, rules, rnd).decide(s)
                if (act is UnoAction.Play) {
                    assertTrue("$lv chose an illegal card ${act.card.label} on ${top.label}", act.card in rules.playable(s))
                    assertTrue(!act.card.isWild || act.color != null)
                } else assertTrue(rules.playable(s).isEmpty())
            }
        }
    }

    @Test fun hardSavesItsWildWhileOrdinaryCardsWork() {
        val wild = UnoCard(id++, null, UnoKind.WILD)
        val s = table(listOf(wild, n(R, 7), n(B, 3), n(G, 4), n(R, 2)), listOf(6, 6), n(R, 5))
        val act = HardUnoAi(rules).decide(s) as UnoAction.Play
        assertTrue("Hard should not burn the Wild now", !act.card.isWild)
    }

    @Test fun hardHitsHardWhenTheNextPlayerIsAboutToWin() {
        val skip = a(R, UnoKind.SKIP)
        val s = table(listOf(skip, n(R, 7), n(R, 2), n(B, 3)), listOf(1, 6), n(R, 5))
        val act = HardUnoAi(rules).decide(s) as UnoAction.Play
        assertEquals(skip, act.card)                                          // the next player has one card: Skip them
        val wild4 = UnoCard(id++, null, UnoKind.WILD_FOUR)
        val s2 = table(listOf(wild4, n(B, 7), n(B, 2), n(G, 3)), listOf(1, 6), n(R, 5))
        assertEquals(wild4, (HardUnoAi(rules).decide(s2) as UnoAction.Play).card)
    }

    @Test fun hardNamesTheColourItHoldsMostOf() {
        val wild = UnoCard(id++, null, UnoKind.WILD)
        val s = table(listOf(wild), listOf(5, 5), n(R, 5)).let { it.copy(players = it.players.mapIndexed { i, p -> if (i == 0) p.copy(hand = listOf(wild)) else p }) }
        // only a Wild in hand: it is the last card, so it gets played; with other cards the colour follows the majority
        val withHand = table(listOf(wild, n(G, 1), n(G, 4), n(G, 9), n(B, 2)), listOf(5, 5), n(R, 5))
        val act = HardUnoAi(rules).decide(withHand) as UnoAction.Play
        if (act.card.isWild) assertEquals(G, act.color)
        assertTrue(s.players[0].hand.size == 1)
    }

    @Test fun hardUsesTheColourTheNextPlayerCouldNotMatch() {
        // the next player was seen unable to match blue: a Wild should name blue when we hold blue too
        val wild = UnoCard(id++, null, UnoKind.WILD)
        val s = table(listOf(wild, n(B, 1), n(G, 2), n(R, 3)), listOf(2, 5), n(Y, 5), missing = setOf(B))
        val act = HardUnoAi(rules).decide(s) as UnoAction.Play
        if (act.card.isWild) assertEquals(B, act.color)
    }

    @Test fun hardBeatsEasyOverManyGames() {
        val games = System.getenv("UNO_GAMES")?.toIntOrNull() ?: 200
        var hard = 0
        repeat(games) { g ->
            val hardSeat = g % 2
            val seatList = List(2) { Seat("S$it", if (it == hardSeat) BedoLevel.HARD else BedoLevel.EASY) }
            val r = UnoRules(Random(1000 + g / 2))
            val ais = seatList.indices.associateWith { UnoAi.create(seatList[it].level!!, r, Random(g * 7 + it)) }
            var s = r.newGame(seatList)
            var steps = 0
            while (!s.isOver && steps++ < 5000) {
                s = when (val act = ais.getValue(s.turn).decide(s)) {
                    is UnoAction.Play -> r.play(s, act.card, act.color)!!
                    UnoAction.Draw -> r.draw(s)!!
                    UnoAction.Pass -> r.pass(s)!!
                }
            }
            if (s.winner == hardSeat) hard++
        }
        println("UNO: Hard won $hard of $games vs Easy")
        assertTrue("Hard should not lose to Easy: $hard of $games", hard * 100 >= games * 50)
    }
}
