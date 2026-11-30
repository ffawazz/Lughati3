package com.lughati3.spite.games.bedo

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lughati3.spite.model.Card
import com.lughati3.spite.ui.components.CardStack
import com.lughati3.spite.ui.components.EmptySlot
import com.lughati3.spite.ui.components.GameTopBar
import com.lughati3.spite.ui.components.MiniCard
import com.lughati3.spite.ui.components.PlayingCard
import com.lughati3.spite.ui.components.SmallButton
import com.lughati3.spite.ui.components.StatusText
import com.lughati3.spite.ui.theme.Gold
import com.lughati3.spite.ui.theme.TakiAmber
import com.lughati3.spite.ui.theme.TargetGreen

@Composable
fun BedoScreen(onHome: () -> Unit, onHelp: () -> Unit, vm: BedoViewModel = viewModel()) {
    val ui by vm.uiState.collectAsStateWithLifecycle()
    if (ui.game == null) SetupScreen(ui, vm, onHome, onHelp) else TableScreen(ui, vm, onHome, onHelp)
}

// ====================================================================================== setup

@Composable
private fun SetupScreen(ui: BedoUiState, vm: BedoViewModel, onHome: () -> Unit, onHelp: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Bedo", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 52.sp)
            Text("2–5 players · two decks and Jokers", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
            Spacer(Modifier.height(22.dp))

            ui.setup.forEachIndexed { i, kind ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Color(0x55000000), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Seat ${i + 1}", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Button(
                        onClick = { vm.cycleSeat(i) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when (kind) { SeatKind.HUMAN -> Gold; SeatKind.EASY -> TargetGreen; SeatKind.HARD -> Color(0xFFE53935) },
                            contentColor = if (kind == SeatKind.HARD) Color.White else Color.Black,
                        ),
                    ) { Text(kind.label, fontWeight = FontWeight.Bold) }
                    if (ui.setup.size > BedoRules.MIN_PLAYERS) {
                        Text("✕", color = Color.White.copy(alpha = 0.8f), fontSize = 20.sp,
                            modifier = Modifier.padding(start = 12.dp).clickable { vm.removeSeat(i) }.padding(6.dp))
                    }
                }
            }
            if (ui.setup.size < BedoRules.MAX_PLAYERS) {
                OutlinedButton(onClick = vm::addSeat, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text("+ Add a player", color = Color.White)
                }
            }
            Text(
                "Tap a seat to switch it between a person (pass & play on this device), an Easy AI or a Hard AI.",
                color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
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

// ====================================================================================== table

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TableScreen(ui: BedoUiState, vm: BedoViewModel, onHome: () -> Unit, onHelp: () -> Unit) {
    val g = ui.game!!
    val hand = g.players.getOrNull(ui.viewer)?.hand ?: emptyList()
    val arrangement = remember(hand) { BedoSets.arrange(hand) }
    val takePhase = ui.isMyTurn && g.phase == BedoPhase.TAKE

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
        val boardW = minOf(maxWidth, 980.dp)
        val step = 0.6f
        val segments = arrangement.sets.size + if (arrangement.loose.isNotEmpty()) 1 else 0
        val chrome = 10.dp * segments + 8.dp * (segments - 1).coerceAtLeast(0)
        val hw = if (hand.isEmpty()) 80.dp
        else minOf((boardW - 16.dp - chrome) / (segments + (hand.size - segments) * step), 112.dp).coerceAtLeast(34.dp)
        val tableW = (hw * 0.95f)

        Column(Modifier.fillMaxHeight().width(boardW).align(Alignment.TopCenter), verticalArrangement = Arrangement.SpaceBetween) {
            GameTopBar("Bedo", onHome, onHelp = onHelp) { SmallButton("New", vm::backToSetup) }

            // ---- the other players
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                g.players.indices.filter { it != ui.viewer }.forEach { i ->
                    Opponent(g, i, hw, Modifier.weight(1f))
                }
            }

            // ---- the table: side pile, the ground, and earlier throws
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CardStack(
                        top = null, count = g.drawPile.size, width = tableW, faceDown = g.drawPile.isNotEmpty(),
                        emptyLabel = "∅", showCount = true, highlighted = takePhase,
                        onClick = if (takePhase) vm::onTakeSide else null,
                    )
                    Text("Side pile", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.width(28.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val top = g.discard.lastOrNull()
                    if (top == null) EmptySlot(tableW, label = "")
                    else PlayingCard(top, tableW, highlighted = takePhase, onClick = if (takePhase) vm::onTakeGround else null)
                    Text("Ground", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.width(28.dp))
                Column(Modifier.widthIn(max = 260.dp)) {
                    Text("Earlier throws", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        g.discard.dropLast(1).takeLast(10).reversed().forEach { MiniCard(it, 24.dp) }
                    }
                }
            }

            StatusText(ui.message.ifEmpty { " " }, Modifier.align(Alignment.CenterHorizontally))

            // ---- your hand, arranged into sets
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                if (hand.isEmpty()) {
                    Text("Watching…", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(24.dp))
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        arrangement.sets.forEach { set -> CardGroup(set, hw, step, ui, g, inSet = true, vm = vm) }
                        if (arrangement.loose.isNotEmpty()) CardGroup(arrangement.loose, hw, step, ui, g, inSet = false, vm = vm)
                    }
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val covered = hand.size - arrangement.loose.size
                        Text("In sets: $covered of ${hand.size} cards", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                        Spacer(Modifier.width(16.dp))
                        Button(
                            onClick = vm::onThrowSelected,
                            enabled = ui.isMyTurn && g.phase == BedoPhase.DISCARD && ui.selected != null,
                            colors = ButtonDefaults.buttonColors(containerColor = TakiAmber, contentColor = Color.Black),
                        ) { Text("Throw selected card", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }

    if (ui.handoff) HandoffCover(g.current.name, ui.message, vm::onHandoffConfirmed)
    if (g.isOver) ResultDialog(g, vm)
}

/** An opponent: name, how many cards they hold, and the cards they visibly picked up from the ground. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Opponent(g: BedoState, seat: Int, hw: Dp, modifier: Modifier) {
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
        Text("${p.hand.size} cards", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
        Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy((-14).dp)) {
            repeat(minOf(p.hand.size, 6)) { PlayingCard(null, hw * 0.34f, faceDown = true) }
        }
        val known = g.known[seat]
        if (known.isNotEmpty()) {
            Text("took from the ground:", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                known.forEach { MiniCard(it, 22.dp) }
            }
        }
    }
}

/** A run of overlapping cards: a finished set (outlined) or the cards that are not in any set yet. */
@Composable
private fun CardGroup(cards: List<Card>, hw: Dp, step: Float, ui: BedoUiState, g: BedoState, inSet: Boolean, vm: BedoViewModel) {
    val width = hw + hw * step * (cards.size - 1)
    val shape = RoundedCornerShape(10.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (inSet) "set" else "not in a set", color = if (inSet) Gold else Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
        Box(
            Modifier
                .then(if (inSet) Modifier.background(Color(0x33FFD54F), shape).border(1.5.dp, Gold.copy(alpha = 0.8f), shape) else Modifier)
                .padding(horizontal = 5.dp, vertical = 3.dp),
        ) {
            Box(Modifier.width(width).height(hw * 1.4f + 14.dp).padding(top = 14.dp)) {
                cards.forEachIndexed { i, card ->
                    val blocked = g.phase == BedoPhase.DISCARD && g.justTaken?.id == card.id
                    PlayingCard(
                        card, hw,
                        Modifier.offset(x = hw * step * i).alpha(if (blocked) 0.55f else 1f),
                        selected = ui.selected == card,
                        highlighted = ui.newCard == card && ui.selected != card,
                        highlightColor = TargetGreen,
                        onClick = { vm.onCardTapped(card) },
                    )
                }
            }
        }
    }
}

// ====================================================================================== overlays

/** Opaque cover between people on a shared device so nobody sees a hand that is not theirs. */
@Composable
private fun HandoffCover(name: String, lastMessage: String, onReady: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B1F14)).pointerInput(Unit) {}.safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (lastMessage.isNotBlank()) Text(lastMessage, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Text("Pass the device to", color = Color.White, fontSize = 18.sp)
        Text(name, color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onReady, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black)) {
            Text("I'm ready — show my cards", fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultDialog(g: BedoState, vm: BedoViewModel) {
    val winner = g.winner?.let { g.players[it] }
    val sets = winner?.let { BedoSets.winningSets(it.hand) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (winner == null) "It's a draw" else "${winner.name} win${if (winner.name == "You") "" else "s"}! 🎉", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                if (winner == null) {
                    Text("The side pile ran out too many times and nobody could finish.")
                } else {
                    Text("All ${winner.hand.size} cards are in sets:")
                    sets?.forEach { set ->
                        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            set.forEach { MiniCard(it, 30.dp) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = vm::startGame) { Text("Deal again") } },
        dismissButton = { TextButton(onClick = vm::backToSetup) { Text("Change players") } },
    )
}
