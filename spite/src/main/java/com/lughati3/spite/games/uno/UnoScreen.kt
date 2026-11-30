package com.lughati3.spite.games.uno

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lughati3.spite.ui.components.GameTopBar
import com.lughati3.spite.ui.components.HandoffCover
import com.lughati3.spite.ui.components.SeatSetupList
import com.lughati3.spite.ui.components.SmallButton
import com.lughati3.spite.ui.components.StatusText
import com.lughati3.spite.ui.components.UnoCardView
import com.lughati3.spite.ui.components.paint
import com.lughati3.spite.ui.theme.Gold
import com.lughati3.spite.ui.theme.TakiAmber

@Composable
fun UnoScreen(onHome: () -> Unit, onHelp: () -> Unit, vm: UnoViewModel = viewModel()) {
    val ui by vm.uiState.collectAsStateWithLifecycle()
    if (ui.game == null) SetupScreen(ui, vm, onHome, onHelp) else TableScreen(ui, vm, onHome, onHelp)
}

@Composable
private fun SetupScreen(ui: UnoUiState, vm: UnoViewModel, onHome: () -> Unit, onHelp: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("UNO", color = Color(0xFFFFEB3B), fontWeight = FontWeight.Black, fontSize = 56.sp)
            Text("2–6 players · 108 cards", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
            Spacer(Modifier.height(22.dp))
            SeatSetupList(ui.setup, UnoRules.MIN_PLAYERS, UnoRules.MAX_PLAYERS, vm::cycleSeat, vm::removeSeat, vm::addSeat)
            Text(
                "Tap a seat to switch it between a person (pass & play on this device), an Easy AI or a Hard AI.",
                color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = vm::startGame, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TakiAmber, contentColor = Color.Black),
            ) { Text("Deal the cards", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onHelp, modifier = Modifier.fillMaxWidth()) { Text("? How to play", color = Color.White) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth()) { Text("⌂ All games", color = Color.White) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TableScreen(ui: UnoUiState, vm: UnoViewModel, onHome: () -> Unit, onHelp: () -> Unit) {
    val g = ui.game!!
    val hand = g.players.getOrNull(ui.viewer)?.hand ?: emptyList()
    val playable = vm.playableCards()
    val mine = ui.isMyTurn
    val step = 0.55f

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
        val boardW = minOf(maxWidth, 1000.dp)
        val hw = if (hand.isEmpty()) 80.dp
        else minOf((boardW - 16.dp) / (1 + (hand.size - 1).coerceAtLeast(0) * step), 100.dp).coerceAtLeast(42.dp)
        val pileW = (hw * 0.95f).coerceAtMost(90.dp)

        Column(Modifier.fillMaxHeight().width(boardW).align(Alignment.TopCenter).padding(bottom = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            GameTopBar("UNO", onHome, onHelp = onHelp) { SmallButton("New", vm::backToSetup) }

            // ---- the other players
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                g.players.indices.filter { it != ui.viewer }.forEach { i -> Opponent(g, i, Modifier.widthIn(min = 150.dp)) }
            }

            // ---- the table: draw pile, the discard, and the colour to match
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val canDraw = mine && g.phase == UnoPhase.PLAY && playable.isEmpty()
                    UnoCardView(null, pileW, highlighted = canDraw, onClick = if (canDraw) vm::onDraw else null)
                    Text(if (canDraw) "Draw a card" else "Draw pile · ${g.drawPile.size}", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.width(36.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    UnoCardView(g.top, pileW)
                    Text("Top card", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.width(36.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(56.dp).background(g.color.paint(), CircleShape).border(3.dp, Color.White, CircleShape)
                            .semantics { contentDescription = "Colour to match: ${g.color.label}" },
                    )
                    Text("Match ${g.color.label}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    Text(if (g.direction > 0) "play →" else "← play", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }

            StatusText(ui.message.ifEmpty { " " }, Modifier.align(Alignment.CenterHorizontally))

            // ---- your hand
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (hand.isEmpty()) {
                    Text("Watching…", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(24.dp))
                } else {
                    Box(Modifier.width(hw + hw * step * (hand.size - 1)).height(hw * 1.5f + 14.dp).padding(top = 14.dp)) {
                        hand.forEachIndexed { i, card ->
                            UnoCardView(
                                card, hw, Modifier.offset(x = hw * step * i),
                                highlighted = mine && card in playable,
                                dimmed = mine && card !in playable,
                                onClick = { vm.onCardTapped(card) },
                            )
                        }
                    }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = vm::onCallUno,
                        enabled = mine && hand.size <= 2 && !ui.calledUno,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F), contentColor = Color.White),
                    ) { Text(if (ui.calledUno) "UNO! ✓" else "UNO!", fontWeight = FontWeight.Black, fontSize = 18.sp) }
                    OutlinedButton(onClick = vm::onKeep, enabled = mine && g.phase == UnoPhase.DRAWN) { Text("Keep it & pass", color = Color.White) }
                }
            }
        }
    }

    ui.pendingWild?.let { ColorChooser(vm) }
    if (ui.handoff) HandoffCover(g.current.name, ui.message, vm::onHandoffConfirmed)
    if (g.isOver) ResultDialog(g, vm)
}

@Composable
private fun Opponent(g: UnoState, seat: Int, modifier: Modifier) {
    val p = g.players[seat]
    val active = !g.isOver && g.turn == seat
    Column(
        modifier
            .background(if (active) Color(0x55FFD54F) else Color(0x44000000), RoundedCornerShape(12.dp))
            .border(if (active) 2.dp else 0.dp, if (active) Gold else Color.Transparent, RoundedCornerShape(12.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(p.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy((-16).dp)) {
            repeat(minOf(p.hand.size, 7)) { UnoCardView(null, 26.dp) }
        }
        Text(
            if (p.hand.size == 1) "UNO!" else "${p.hand.size} cards",
            color = if (p.hand.size == 1) Color(0xFFFFEB3B) else Color.White.copy(alpha = 0.8f),
            fontWeight = if (p.hand.size == 1) FontWeight.Black else FontWeight.Normal, fontSize = 12.sp,
        )
    }
}

@Composable
private fun ColorChooser(vm: UnoViewModel) {
    AlertDialog(
        onDismissRequest = vm::cancelColorChoice,
        title = { Text("Choose a colour") },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                UnoColor.entries.forEach { c ->
                    Box(
                        Modifier.size(54.dp).background(c.paint(), CircleShape).border(2.dp, Color.White, CircleShape)
                            .clickable { vm.onColorChosen(c) }
                            .semantics { contentDescription = "Choose ${c.label}" },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = vm::cancelColorChoice) { Text("Cancel") } },
    )
}

@Composable
private fun ResultDialog(g: UnoState, vm: UnoViewModel) {
    val winner = g.winner?.let { g.players[it] }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (winner == null) "Game over" else "${winner.name} win${if (winner.name == "You") "" else "s"}! 🎉", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("${winner?.name ?: "Someone"} played the last card.")
                g.players.forEachIndexed { i, p -> if (i != g.winner) Text("${p.name}: ${p.hand.size} card${if (p.hand.size == 1) "" else "s"} left", fontSize = 13.sp) }
            }
        },
        confirmButton = { TextButton(onClick = vm::startGame) { Text("Deal again") } },
        dismissButton = { TextButton(onClick = vm::backToSetup) { Text("Change players") } },
    )
}
