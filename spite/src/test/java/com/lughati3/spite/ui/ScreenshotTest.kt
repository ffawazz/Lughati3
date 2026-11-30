package com.lughati3.spite.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.graphics.Canvas
import androidx.compose.ui.unit.dp
import com.lughati3.spite.games.klondike.KlondikeScreen
import com.lughati3.spite.games.bedo.BedoLevel
import com.lughati3.spite.games.bedo.BedoPhase
import com.lughati3.spite.games.bedo.BedoPlayer
import com.lughati3.spite.games.bedo.BedoScreen
import com.lughati3.spite.games.bedo.BedoState
import com.lughati3.spite.games.bedo.BedoUiState
import com.lughati3.spite.games.bedo.BedoViewModel
import com.lughati3.spite.games.bedo.Seat
import com.lughati3.spite.games.klondike.KlondikeViewModel
import com.lughati3.spite.games.rummikub.RPlayer
import com.lughati3.spite.games.rummikub.RState
import com.lughati3.spite.games.rummikub.RTile
import com.lughati3.spite.games.rummikub.RUiState
import com.lughati3.spite.games.rummikub.RummikubScreen
import com.lughati3.spite.games.rummikub.RummikubViewModel
import com.lughati3.spite.history.Outcome
import com.lughati3.spite.model.Card
import com.lughati3.spite.model.GameId
import com.lughati3.spite.model.Rank
import com.lughati3.spite.model.Suit
import com.lughati3.spite.ui.components.PlayingCard
import com.lughati3.spite.ui.hub.HubScreen
import com.lughati3.spite.ui.theme.FeltBrush
import com.lughati3.spite.ui.theme.TakiTheme
import java.io.File
import kotlin.random.Random
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders screens to PNGs (build/screenshots) for visual review. Not an assertion test, and it needs
 * Robolectric's native graphics, so it only runs when RENDER_SCREENSHOTS is set in the environment.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-xhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun onlyWhenAsked() = Assume.assumeTrue(System.getenv("RENDER_SCREENSHOTS") != null)

    private fun save(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val dir = File(System.getProperty("shots.dir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun cardGallery() {
        var id = 0
        rule.setContent {
            TakiTheme {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (suit in listOf(Suit.SPADES, Suit.HEARTS)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Rank.entries.forEach { PlayingCard(Card(id++, it, suit), 80.dp) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (suit in listOf(Suit.DIAMONDS, Suit.CLUBS)) {
                            listOf(Rank.ACE, Rank.SEVEN, Rank.TEN, Rank.QUEEN).forEach { PlayingCard(Card(id++, it, suit), 80.dp) }
                        }
                        PlayingCard(Card(id++, null, null), 80.dp)
                        PlayingCard(Card(id++, null, null), 80.dp, jokerAs = Rank.FIVE)
                        PlayingCard(null, 80.dp, faceDown = true)
                        PlayingCard(Card(id++, Rank.KING, Suit.HEARTS), 80.dp, selected = true)
                    }
                }
            }
        }
        save("cards")
    }

    @Test fun hub() {
        rule.setContent { TakiTheme { HubScreen(onOpen = {}, onGuide = {}, onHistory = {}) } }
        save("hub")
    }

    @Test fun baloot() {
        val vm = (0..200).asSequence().map { com.lughati3.spite.games.baloot.BalootViewModel(kotlin.random.Random(it)) }.first { it.uiState.value.myBid }
        rule.setContent { TakiTheme { com.lughati3.spite.games.baloot.BalootScreen(onHome = {}, onHelp = {}, vm = vm) } }
        save("baloot")
    }

    @Test fun unoSetup() {
        rule.setContent { TakiTheme { com.lughati3.spite.games.uno.UnoScreen(onHome = {}, onHelp = {}, vm = com.lughati3.spite.games.uno.UnoViewModel()) } }
        save("uno_setup")
    }

    @Test fun hearts() {
        rule.setContent { TakiTheme { com.lughati3.spite.games.hearts.HeartsScreen(onHome = {}, onHelp = {}, vm = com.lughati3.spite.games.hearts.HeartsViewModel()) } }
        save("hearts")
    }

    @Test fun bank() {
        val vm = com.lughati3.spite.games.bank.BankViewModel()
        vm.startGame(com.lughati3.spite.games.bank.GameMode.VS_AI)
        rule.setContent { TakiTheme { com.lughati3.spite.games.bank.BankScreen(onHome = {}, onHelp = {}, viewModel = vm) } }
        save("bank")
    }

    @Test fun memory() {
        val vm = com.lughati3.spite.games.memory.MemoryViewModel()
        rule.setContent { TakiTheme { com.lughati3.spite.games.memory.MemoryScreen(onHome = {}, onHelp = {}, vm = vm) } }
        rule.waitForIdle()
        vm.onCardTapped(0); vm.onCardTapped(1); rule.waitForIdle()
        Thread.sleep(500); rule.waitForIdle()
        save("memory")
    }

    @Test fun guide() {
        rule.setContent { TakiTheme { com.lughati3.spite.ui.help.GuideScreen(GameId.BANK, onClose = {}) } }
        save("guide")
    }

    @Test fun history() {
        com.lughati3.spite.history.History.init(com.lughati3.spite.history.InMemoryHistoryStore())
        val h = com.lughati3.spite.history.History
        h.record(GameId.SOLITAIRE, Outcome.WIN, "Draw 1 · 98 moves", 98, "Draw 1", now = 1_700_000_000_000)
        h.record(GameId.SOLITAIRE, Outcome.WIN, "Draw 3 · 131 moves", 131, "Draw 3", now = 1_700_000_100_000)
        h.record(GameId.MEMORY, Outcome.WIN, "Medium · 19 moves · 1:12", 19, "Medium", now = 1_700_000_200_000)
        h.record(GameId.HEARTS, Outcome.LOSS, "4 rounds · You 104, West 61, North 88, East 73", 104, now = 1_700_000_300_000)
        h.record(GameId.BANK, Outcome.WIN, "You emptied your Bank first", variant = "vs AI", now = 1_700_000_400_000)
        h.record(GameId.FREECELL, Outcome.LOSS, "Gave up after 12 moves", now = 1_700_000_500_000)
        rule.setContent { TakiTheme { com.lughati3.spite.ui.history.HistoryScreen(onClose = {}) } }
        save("history")
    }

    @Test fun bankMenu() {
        rule.setContent { TakiTheme { com.lughati3.spite.games.bank.BankScreen(onHome = {}, onHelp = {}, viewModel = com.lughati3.spite.games.bank.BankViewModel()) } }
        save("bank_menu")
    }

    @Test fun bankCovered() {
        val g = com.lughati3.spite.games.bank.GameRules(Random(5)).newGame(aiName = "AI (Hard)")
        var id = 2000
        fun c(r: Rank, su: Suit) = Card(id++, r, su)
        fun stack(vararg x: Pair<Rank, Suit>) = x.map { c(it.first, it.second) }
        val mine = listOf(
            stack(Rank.KING to Suit.SPADES, Rank.SEVEN to Suit.HEARTS, Rank.THREE to Suit.CLUBS),
            stack(Rank.QUEEN to Suit.DIAMONDS),
            stack(Rank.TEN to Suit.CLUBS, Rank.NINE to Suit.HEARTS, Rank.EIGHT to Suit.SPADES, Rank.FIVE to Suit.DIAMONDS, Rank.FOUR to Suit.HEARTS, Rank.TWO to Suit.CLUBS),
            stack(Rank.JACK to Suit.HEARTS, Rank.SIX to Suit.CLUBS),
            (1..11).map { c(Rank.fromValue(it), if (it % 2 == 0) Suit.HEARTS else Suit.SPADES) } + listOf(Card(id++, null, null)),
        )
        val theirs = listOf(
            stack(Rank.NINE to Suit.CLUBS, Rank.FOUR to Suit.DIAMONDS),
            stack(Rank.KING to Suit.HEARTS, Rank.QUEEN to Suit.SPADES, Rank.EIGHT to Suit.CLUBS, Rank.ACE to Suit.HEARTS),
            stack(Rank.SIX to Suit.SPADES),
            stack(Rank.TEN to Suit.DIAMONDS, Rank.SEVEN to Suit.SPADES, Rank.TWO to Suit.HEARTS),
            stack(Rank.FIVE to Suit.CLUBS, Rank.JACK to Suit.SPADES),
        )
        val players = g.players.toMutableList()
        players[0] = players[0].copy(ground = mine)
        players[1] = players[1].copy(ground = theirs)
        val vm = com.lughati3.spite.games.bank.BankViewModel(
            com.lughati3.spite.games.bank.GameUiState(g.copy(players = players), mode = com.lughati3.spite.games.bank.GameMode.VS_AI),
        )
        rule.setContent { TakiTheme { com.lughati3.spite.games.bank.BankScreen(onHome = {}, onHelp = {}, viewModel = vm) } }
        save("bank_covered")
    }

    @Test fun bedoSetup() {
        val vm = BedoViewModel()
        vm.addSeat()
        rule.setContent { TakiTheme { BedoScreen(onHome = {}, onHelp = {}, vm = vm) } }
        save("bedo_setup")
    }

    @Test fun bedoTable() {
        var id = 5000
        fun c(r: Int, su: Suit) = Card(id++, Rank.fromValue(r), su)
        val j = { Card(id++, null, null) }
        val mine = listOf(
            c(4, Suit.HEARTS), c(5, Suit.HEARTS), c(6, Suit.HEARTS), c(7, Suit.HEARTS),
            c(9, Suit.SPADES), c(9, Suit.HEARTS), c(9, Suit.CLUBS),
            j(), c(5, Suit.SPADES), c(12, Suit.DIAMONDS), c(1, Suit.CLUBS),
        )
        val players = listOf(
            BedoPlayer(Seat("You", null), mine),
            BedoPlayer(Seat("AI 1 (Hard)", BedoLevel.HARD), List(10) { c(2, Suit.CLUBS) }),
            BedoPlayer(Seat("AI 2 (Easy)", BedoLevel.EASY), List(10) { c(3, Suit.CLUBS) }),
        )
        val game = BedoState(
            players = players, drawPile = List(52) { c(10, Suit.DIAMONDS) },
            discard = listOf(c(13, Suit.CLUBS), c(2, Suit.DIAMONDS), c(8, Suit.SPADES), c(11, Suit.HEARTS), c(3, Suit.DIAMONDS), c(6, Suit.SPADES)),
            turn = 0, phase = BedoPhase.DISCARD, justTaken = null,
            known = listOf(emptyList(), listOf(c(7, Suit.CLUBS), c(8, Suit.CLUBS)), listOf(c(12, Suit.HEARTS))),
        )
        val vm = BedoViewModel(BedoUiState(game = game, viewer = 0, newCard = mine[8], message = "You drew 5♠. Now throw one card on the ground."))
        rule.setContent { TakiTheme { BedoScreen(onHome = {}, onHelp = {}, vm = vm) } }
        save("bedo_table")
    }

    @Test fun rummikubTable() {
        var id = 100
        fun t(n: Int, c: Int) = RTile(id++, n, c)
        val joker = { RTile(id++, 0, -1) }
        val onTable = listOf(
            listOf(t(3, 1), t(4, 1), t(5, 1), t(6, 1)),
            listOf(t(9, 0), t(9, 2), t(9, 3)),
            listOf(t(10, 2), joker(), t(12, 2), t(13, 2)),
            listOf(t(1, 3), t(2, 3), t(3, 3)),
        )
        val mine = listOf(t(7, 1), t(11, 0), t(8, 1), t(2, 0), t(5, 2), t(13, 0), t(6, 3), t(1, 2), t(12, 3), t(4, 0), joker())
        val game = RState(
            players = listOf(
                RPlayer(Seat("You", null), mine, hasMelded = true),
                RPlayer(Seat("AI 1 (Hard)", BedoLevel.HARD), List(9) { t(2, 0) }, hasMelded = true),
                RPlayer(Seat("AI 2 (Easy)", BedoLevel.EASY), List(12) { t(2, 0) }, hasMelded = false),
            ),
            pool = List(31) { t(9, 3) }, board = onTable, turn = 0,
        )
        // mid-turn: the 7 and 8 were dropped on the blue run (valid), a lone 13 made a new (invalid) meld, 11 and 4 are picked up
        val seven = mine[0]; val eight = mine[2]; val thirteen = mine[5]
        val work = listOf(onTable[0] + seven + eight, onTable[1], onTable[2], onTable[3], listOf(thirteen))
        val rack = mine.filter { it != seven && it != eight && it != thirteen }
        val vm = RummikubViewModel(RUiState(game = game, viewer = 0, workBoard = work, workRack = rack, selected = setOf(mine[1].id, mine[9].id)))
        rule.setContent { TakiTheme { RummikubScreen(onHome = {}, onHelp = {}, vm = vm) } }
        save("rummikub_table")
    }

    @Test fun rummikubSetup() {
        val vm = RummikubViewModel()
        rule.setContent { TakiTheme { RummikubScreen(onHome = {}, onHelp = {}, vm = vm) } }
        save("rummikub_setup")
    }

    @Test fun solitaire() {
        rule.setContent { TakiTheme { KlondikeScreen(onHome = {}, onHelp = {}, vm = KlondikeViewModel()) } }
        save("solitaire")
    }
}
