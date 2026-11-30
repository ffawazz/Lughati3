package com.lughati3.spite.games.bank

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lughati3.spite.ui.components.CARD_ASPECT
import com.lughati3.spite.ui.components.CardStack
import com.lughati3.spite.ui.components.CoveredStrip
import com.lughati3.spite.ui.components.CoveredStripSpec
import com.lughati3.spite.ui.components.PlayingCard
import com.lughati3.spite.ui.theme.Gold
import com.lughati3.spite.ui.theme.TakiAmber

@Composable
fun BankScreen(onHome: () -> Unit, onHelp: () -> Unit, viewModel: BankViewModel = viewModel()) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    if (ui.mode == null) MenuScreen({ mode, level -> viewModel.startGame(mode, level) }, onHome, onHelp) else GameContent(ui, viewModel, onHome, onHelp)
}

@Composable
private fun MenuScreen(onStart: (GameMode, AiLevel) -> Unit, onHome: () -> Unit, onHelp: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
    Column(
        Modifier.widthIn(max = 460.dp).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Bank", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 56.sp)
        Text("Empty your Bank first", color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp)
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = { onStart(GameMode.VS_AI, AiLevel.EASY) }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black),
        ) { Text("1 Player  ·  vs AI  ·  Easy", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onStart(GameMode.VS_AI, AiLevel.HARD) }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935), contentColor = Color.White),
        ) { Text("1 Player  ·  vs AI  ·  Hard", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onStart(GameMode.TWO_PLAYERS, AiLevel.EASY) }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = TakiAmber, contentColor = Color.Black),
        ) { Text("2 Players  ·  pass & play", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onHelp, modifier = Modifier.fillMaxWidth()) {
            Text("? How to play", color = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth()) {
            Text("⌂ All games", color = Color.White)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Easy plans well and defends a little. Hard counts cards, calculates what you could play next and plays to deny it.\n" +
                "2 Players: share one device. After each turn a cover screen hides the cards until the next player is ready.",
            color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, textAlign = TextAlign.Center,
        )
    }
    }
}

/** Opaque cover between turns in pass-and-play so nobody sees the other player's hand. */
@Composable
private fun HandoffCover(ui: GameUiState, onReady: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B1F14)).safeDrawingPadding().padding(32.dp)
            .pointerInput(Unit) {}, // swallow touches: the next player must not see or tap anything
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(ui.message, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Text("Pass the device to", color = Color.White, fontSize = 18.sp)
        Text(ui.game.current.name, color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp)
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onReady,
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black),
        ) { Text("I'm ready — show my cards", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun GameContent(ui: GameUiState, vm: BankViewModel, onHome: () -> Unit, onHelp: () -> Unit) {
    val game = ui.game
    val human = game.players[ui.viewer]      // bottom of the screen
    val ai = game.players[1 - ui.viewer]     // top of the screen (the AI, or the other human)

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val gap = 6.dp
        // 6 columns (bank + 5 ground slots) must fit the width; 4 card rows must fit the height.
        // On wide (landscape tablet) screens the board is a centred column, not stretched edge to edge.
        val boardW = minOf(maxWidth, 860.dp)
        val byWidth = (boardW - 16.dp - gap * 5) / 6
        // 4 rows of cards + 2 covered-card strips (each ~0.72 x card width tall) + fixed chrome
        val byHeight = (maxHeight - 289.dp) / (4 * CARD_ASPECT + 2 * 0.72f)
        val cardW = minOf(byWidth, byHeight, 120.dp).coerceAtLeast(36.dp) // large cap: tablets
        val cardH = cardW * CARD_ASPECT

        Column(
            Modifier.fillMaxHeight().width(boardW).align(Alignment.TopCenter).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Header(ui, vm::newGame, onHome, onHelp)

            // ---- AI: hand (hidden), then bank + ground
            AiHandRow(ai.name, ai.hand.size, cardW)
            ZoneRow(ai, cardW, isHuman = false, ui = ui, vm = vm)

            // ---- Centre
            CenterRow(ui, cardW, vm)

            MessageBar(ui.message, ui.discardMode)

            // ---- Human: bank + ground, then hand, then actions
            ZoneRow(human, cardW, isHuman = true, ui = ui, vm = vm)
            HandRow(human, ui, cardW, vm)
            ActionRow(ui, vm)
        }
    }

    if (ui.handoff) HandoffCover(ui, vm::onHandoffConfirmed)

    if (game.isOver) {
        val winner = game.winner
        val twoPlayers = ui.mode == GameMode.TWO_PLAYERS
        val name = winner?.let { game.players[it].name }
        AlertDialog(
            onDismissRequest = {},
            title = {
                Text(
                    when {
                        winner == null -> "It's a draw"
                        twoPlayers -> "$name wins! 🎉"
                        winner == GameState.HUMAN -> "You win! 🎉"
                        else -> "You lose 😕"
                    },
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    when {
                        winner == null -> "Nobody can play any more and both Banks are the same size."
                        game.stalemate -> "Nobody can play any more. $name wins with fewer cards left in the Bank."
                        else -> "$name emptied the Bank first."
                    },
                )
            },
            confirmButton = { TextButton(onClick = vm::newGame) { Text("New Game") } },
        )
    }
}

// ------------------------------------------------------------------------------------ header

@Composable
private fun Header(ui: GameUiState, onNewGame: () -> Unit, onHome: () -> Unit, onHelp: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Bank", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
        Spacer(Modifier.weight(1f))
        val yours = ui.isHumanTurn
        Text(
            when {
                ui.game.isOver -> "Game over"
                ui.mode == GameMode.TWO_PLAYERS -> "● ${ui.game.current.name}'s turn"
                yours -> "● YOUR TURN"
                else -> "● AI is playing…"
            },
            color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp,
            modifier = Modifier
                .background(if (yours) Gold else Color(0xFFB0BEC5), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onNewGame, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)) {
            Text("New Game", color = Color.White, fontSize = 12.sp)
        }
        Spacer(Modifier.width(6.dp))
        OutlinedButton(onClick = onHelp, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)) {
            Text("? Rules", color = Color.White, fontSize = 12.sp)
        }
        Spacer(Modifier.width(6.dp))
        OutlinedButton(onClick = onHome, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)) {
            Text("⌂ Games", color = Color.White, fontSize = 12.sp)
        }
    }
}

// ------------------------------------------------------------------------------------ zones

@Composable
private fun AiHandRow(name: String, count: Int, cardW: Dp) {
    val mini = cardW * 0.45f
    Row(Modifier.fillMaxWidth().height(mini * CARD_ASPECT), verticalAlignment = Alignment.CenterVertically) {
        Text("$name hand", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
        repeat(count) { PlayingCard(null, mini, Modifier.padding(end = 4.dp), faceDown = true) }
    }
}

/** Bank on the left + the 5 ground slots. For the AI these are display-only. */
@Composable
private fun ZoneRow(player: PlayerState, cardW: Dp, isHuman: Boolean, ui: GameUiState, vm: BankViewModel) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Column {
            CardStack(
                top = player.bankTop,
                count = player.bank.size,
                width = cardW,
                showCount = true,
                emptyLabel = "0",
                selected = isHuman && ui.selected == CardSource.Bank,
                onClick = if (isHuman) vm::onBankTapped else null,
            )
            Spacer(Modifier.height(CoveredStripSpec.height(cardW) + 3.dp)) // keeps the Bank level with the ground slots
        }
        player.ground.forEachIndexed { slot, stack ->
            val discardTarget = isHuman && slot in ui.validDiscardSlots
            Column {
                CardStack(
                    top = stack.lastOrNull(),
                    count = stack.size,
                    width = cardW,
                    emptyLabel = "",
                    selected = isHuman && ui.selected == CardSource.Ground(slot),
                    highlighted = discardTarget,
                    highlightColor = TakiAmber,
                    onClick = if (isHuman) ({ vm.onGroundSlotTapped(slot) }) else null,
                )
                // Everything under the top card, nearest first: nobody has to remember what was covered.
                CoveredStrip(stack.dropLast(1).reversed(), cardW, Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun CenterRow(ui: GameUiState, cardW: Dp, vm: BankViewModel) {
    val game = ui.game
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            // Draw pile (face down) with its remaining count.
            CardStack(
                top = game.drawPile.lastOrNull(), count = game.drawPile.size, width = cardW,
                faceDown = game.drawPile.isNotEmpty(), emptyLabel = "∅", showCount = true,
            )
            game.centerPiles.forEachIndexed { i, pile ->
                val top = pile.lastOrNull()
                CardStack(
                    top = top?.card,
                    count = pile.size,
                    width = cardW,
                    jokerAs = if (top?.card?.isJoker == true) top.asRank else null,
                    emptyLabel = "A",
                    highlighted = i in ui.validPiles,
                    showCount = pile.isNotEmpty(),
                    onClick = { vm.onPileTapped(i) },
                )
            }
        }
        Text(
            "Draw pile ${game.drawPile.size} · Completed ${game.completedCards.size / 13} (reshuffled when the deck runs out)",
            color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun MessageBar(text: String, takiMode: Boolean) {
    Text(
        text,
        color = Color.White,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (takiMode) Color(0x99BF6A00) else Color(0x66000000), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .height(36.dp),
        maxLines = 2,
    )
}

@Composable
private fun HandRow(human: PlayerState, ui: GameUiState, cardW: Dp, vm: BankViewModel) {
    Row(
        Modifier.fillMaxWidth().height(cardW * CARD_ASPECT + 12.dp).padding(top = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top,
    ) {
        if (human.hand.isEmpty()) {
            Text("Hand empty", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.CenterVertically))
        }
        human.hand.forEachIndexed { i, card ->
            PlayingCard(
                card = card,
                width = cardW * 1.1f,
                selected = ui.selected == CardSource.Hand(i),
                onClick = { vm.onHandCardTapped(i) },
            )
        }
    }
}

@Composable
private fun ActionRow(ui: GameUiState, vm: BankViewModel) {
    val taki = ui.discardMode
    val needsTaki = !ui.game.current.hasEmptyGroundSlot
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
        Button(
            onClick = vm::onEndTurnClicked,
            enabled = ui.isHumanTurn,
            colors = ButtonDefaults.buttonColors(containerColor = if (taki) Color(0xFFB0BEC5) else TakiAmber, contentColor = Color.Black),
        ) {
            Text(
                when {
                    taki -> "Cancel"
                    ui.game.current.hand.isEmpty() -> "Pass"
                    needsTaki -> "End Turn · Taki (تكي)"
                    else -> "Fill ground (${ui.game.current.ground.count { it.isEmpty() }} empty)"
                },
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
