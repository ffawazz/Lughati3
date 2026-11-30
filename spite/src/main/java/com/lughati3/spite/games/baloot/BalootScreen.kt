package com.lughati3.spite.games.baloot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lughati3.spite.model.Suit
import com.lughati3.spite.ui.components.CARD_ASPECT
import com.lughati3.spite.ui.components.CardStack
import com.lughati3.spite.ui.components.GameTopBar
import com.lughati3.spite.ui.components.PlayingCard
import com.lughati3.spite.ui.components.SmallButton
import com.lughati3.spite.ui.components.StatusText
import com.lughati3.spite.ui.theme.Gold
import com.lughati3.spite.ui.theme.TakiAmber

private const val HAND_STEP = 0.55f

@Composable
fun BalootScreen(onHome: () -> Unit, onHelp: () -> Unit, vm: BalootViewModel = viewModel()) {
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val g = ui.game

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
        val boardW = minOf(maxWidth, 900.dp)
        val byWidth = (boardW - 16.dp) / (1f + 7 * HAND_STEP)
        val byHeight = (maxHeight - 300.dp) / (CARD_ASPECT * 3.2f)
        val hw = minOf(byWidth, byHeight, 110.dp).coerceAtLeast(30.dp)
        val tw = hw * 0.85f

        Column(
            Modifier.fillMaxHeight().width(boardW).align(Alignment.TopCenter).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            GameTopBar("بلوت Baloot", onHome, onHelp = onHelp) {
                SmallButton("AI: ${ui.level.label}", vm::toggleLevel)
                SmallButton("New", vm::newGame)
            }
            Scoreboard(g)
            Contractbar(g)

            Seat(2, g, tw, Modifier.align(Alignment.CenterHorizontally))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Seat(3, g, tw)
                Centre(g, tw)
                Seat(1, g, tw)
            }

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (ui.message.isNotEmpty()) StatusText(ui.message, Modifier.padding(bottom = 4.dp))
                if (ui.myBid) BidButtons(g, vm)
                Hand(ui, vm, hw)
            }
        }
    }

    when (g.phase) {
        BalootPhase.ROUND_OVER -> AlertDialog(
            onDismissRequest = {}, title = { Text("Round ${g.round} result") },
            text = { RoundSummary(g) },
            confirmButton = { TextButton(onClick = vm::nextRound) { Text("Next round") } },
        )
        BalootPhase.GAME_OVER -> AlertDialog(
            onDismissRequest = {},
            title = { Text(if (g.scores[0] > g.scores[1]) "You win! 🎉" else "They win") },
            text = { RoundSummary(g) },
            confirmButton = { TextButton(onClick = vm::newGame) { Text("New Game") } },
        )
        else -> Unit
    }
}

@Composable
private fun Scoreboard(g: BalootState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Pill("We  ${g.scores[0]}", g.phase == BalootPhase.PLAYING && g.turn % 2 == 0)
        Text("first to 152", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        Pill("They  ${g.scores[1]}", g.phase == BalootPhase.PLAYING && g.turn % 2 == 1)
    }
}

@Composable
private fun Pill(text: String, active: Boolean) = Text(
    text, color = if (active) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
    modifier = Modifier.background(if (active) Gold else Color(0x66000000), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp),
)

@Composable
private fun Contractbar(g: BalootState) {
    val txt = when {
        g.contract == null -> "Round ${g.round} · dealer ${BALOOT_SEATS[g.dealer]}"
        g.contract == Contract.SUN -> "Sun · bought by ${BALOOT_SEATS[g.buyer!!]}"
        else -> "Hakam ${g.trump!!.symbol} · bought by ${BALOOT_SEATS[g.buyer!!]}"
    }
    val tricks = if (g.contract != null) "   Tricks  We ${g.tricksWon[0]} – They ${g.tricksWon[1]}" else ""
    val proj = if (g.tricksPlayed >= 1 && g.contract != null) {
        val counted = BalootRules().countedProjects(g)
        if (counted.isEmpty()) "" else "   Projects: " + counted.joinToString { (if (it.team == 0) "We " else "They ") + it.label }
    } else ""
    Text(txt + tricks + proj, color = Color.White, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Seat(seat: Int, g: BalootState, w: Dp, modifier: Modifier = Modifier) {
    val turn = (g.phase == BalootPhase.PLAYING && g.turn == seat) || (g.phase == BalootPhase.BIDDING && g.bidTurn == seat)
    val lastBid = if (g.phase == BalootPhase.BIDDING) g.bids.lastOrNull { it.first == seat }?.second else null
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        CardStack(null, g.hands[seat].size, w * 0.7f, faceDown = true, showCount = true)
        Text(
            BALOOT_SEATS[seat] + if (g.dealer == seat) " (D)" else "",
            color = if (turn) Color.Black else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 2.dp).background(if (turn) Gold else Color.Transparent, RoundedCornerShape(50)).padding(horizontal = 8.dp),
        )
        if (lastBid != null) Text(BalootViewModel.bidText(lastBid), color = TakiAmber, fontSize = 12.sp)
    }
}

@Composable
private fun Centre(g: BalootState, w: Dp) {
    val h = w * CARD_ASPECT
    Box(Modifier.size(w * 3.3f, h * 2.1f)) {
        if (g.phase == BalootPhase.BIDDING) {
            PlayingCard(g.floor, w, Modifier.align(Alignment.Center))
            Text("Floor card", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomCenter))
        }
        g.trick.forEach { play ->
            val align = when (play.player) {
                0 -> Alignment.BottomCenter
                1 -> Alignment.CenterEnd
                2 -> Alignment.TopCenter
                else -> Alignment.CenterStart
            }
            PlayingCard(play.card, w, Modifier.align(align))
        }
    }
}

@Composable
private fun BidButtons(g: BalootState, vm: BalootViewModel) {
    val legal = vm.legalBids()
    Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        legal.filterIsInstance<BalootBid.Hakam>().forEach { b ->
            BidButton("Hakam ${b.suit.symbol}", if (b.suit.isRed) Color(0xFFD32F2F) else Color(0xFF263238)) { vm.onBid(b) }
        }
        if (BalootBid.Sun in legal) BidButton("Sun", Color(0xFFF9A825)) { vm.onBid(BalootBid.Sun) }
        BidButton("Pass", Color(0xFF546E7A)) { vm.onBid(BalootBid.Pass) }
    }
}

@Composable
private fun BidButton(text: String, color: Color, onClick: () -> Unit) = Button(
    onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
) { Text(text, fontWeight = FontWeight.Bold) }

@Composable
private fun Hand(ui: BalootUiState, vm: BalootViewModel, w: Dp) {
    val hand = ui.game.hands[0]
    val legal = vm.legalCards()
    val step = w * HAND_STEP
    Box(Modifier.height(w * CARD_ASPECT + 14.dp).width(w + step * (hand.size - 1).coerceAtLeast(0)).padding(top = 14.dp)) {
        hand.forEachIndexed { i, card ->
            val dim = ui.myTurn && card !in legal
            PlayingCard(
                card, w, Modifier.offset(x = step * i).alpha(if (dim) 0.45f else 1f),
                selected = ui.selected == card, onClick = { vm.onCardTapped(card) },
            )
        }
    }
}

@Composable
private fun RoundSummary(g: BalootState) {
    val r = g.result ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val bidder = if (r.bidderTeam == 0) "We" else "They"
        Text("${r.contract.label} — $bidder bid, " + if (r.bidderWon) "and made it." else "and failed: the other side takes everything.", fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth()) {
            Text("", Modifier.weight(1.4f)); Text("We", Modifier.weight(1f), fontWeight = FontWeight.Bold); Text("They", Modifier.weight(1f), fontWeight = FontWeight.Bold)
        }
        SummaryRow("Card points", r.cardPoints[0].toString(), r.cardPoints[1].toString())
        SummaryRow("Last trick", if (r.lastTrickTeam == 0) "+10" else "", if (r.lastTrickTeam == 1) "+10" else "")
        SummaryRow("Projects", r.projectRaw[0].toString(), r.projectRaw[1].toString())
        if (r.kaboot != null) Text("Kaboot — ${if (r.kaboot == 0) "We" else "They"} took all 8 tricks!", color = Color(0xFF2E7D32))
        SummaryRow("Round game points", "+${r.gamePoints[0]}", "+${r.gamePoints[1]}")
        SummaryRow("Total", g.scores[0].toString(), g.scores[1].toString())
    }
}

@Composable
private fun SummaryRow(label: String, a: String, b: String) = Row(Modifier.fillMaxWidth()) {
    Text(label, Modifier.weight(1.4f)); Text(a, Modifier.weight(1f)); Text(b, Modifier.weight(1f))
}
