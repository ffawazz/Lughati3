package com.lughati3.spite.games.rummikub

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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
import com.lughati3.spite.ui.theme.Gold
import com.lughati3.spite.ui.theme.TakiAmber
import com.lughati3.spite.ui.theme.TargetGreen

private val TileColors = listOf(Color(0xFF212121), Color(0xFF1565C0), Color(0xFFC62828), Color(0xFFEF6C00))

@Composable
fun RummikubScreen(onHome: () -> Unit, onHelp: () -> Unit, vm: RummikubViewModel = viewModel()) {
    val ui by vm.uiState.collectAsStateWithLifecycle()
    if (ui.game == null) SetupScreen(ui, vm, onHome, onHelp) else TableScreen(ui, vm, onHome, onHelp)
}

// ====================================================================================== setup

@Composable
private fun SetupScreen(ui: RUiState, vm: RummikubViewModel, onHome: () -> Unit, onHelp: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Rummikub", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 46.sp)
            Text("2–4 players · 106 tiles", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
            Spacer(Modifier.height(22.dp))
            SeatSetupList(ui.setup, RummikubRules.MIN_PLAYERS, RummikubRules.MAX_PLAYERS, vm::cycleSeat, vm::removeSeat, vm::addSeat)
            Text(
                "Tap a seat to switch it between a person (pass & play on this device), an Easy AI or a Hard AI.",
                color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = vm::startGame, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TakiAmber, contentColor = Color.Black),
            ) { Text("Deal the tiles", fontWeight = FontWeight.Bold) }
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
private fun TableScreen(ui: RUiState, vm: RummikubViewModel, onHome: () -> Unit, onHelp: () -> Unit) {
    val g = ui.game!!
    var byColor by remember { mutableStateOf(false) }
    val mine = ui.isMyTurn
    val board = if (mine) ui.workBoard else g.board
    val rack = ui.workRack
    val problem = if (mine) vm.problem(ui) else null
    val changed = mine && (ui.workBoard != g.board || ui.workRack != g.current.rack)
    val freshIds = if (mine) ui.workBoard.flatten().map { it.id }.toSet() - ui.tableIds else emptySet()

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
        val boardW = minOf(maxWidth, 1100.dp)
        val tile = if (maxWidth > 700.dp) 44.dp else 34.dp

        Column(Modifier.fillMaxHeight().width(boardW).align(Alignment.TopCenter).padding(bottom = 12.dp)) {
            GameTopBar("Rummikub", onHome, onHelp = onHelp) { SmallButton("New", vm::backToSetup) }

            // ---- the other players
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                g.players.indices.filter { it != ui.viewer }.forEach { i -> Opponent(g, i, Modifier.weight(1f)) }
                Text(
                    "Pool\n${g.pool.size}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.background(Color(0x66000000), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            // ---- the table
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp)
                    .background(Color(0x33000000), RoundedCornerShape(14.dp)).padding(8.dp).verticalScroll(rememberScrollState()),
            ) {
                if (board.isEmpty() && !mine) Text("The table is empty.", color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    board.forEachIndexed { i, meld ->
                        val valid = RMelds.isValid(meld)
                        val hasFresh = meld.any { it.id in freshIds }
                        val border = when {
                            !mine -> Color(0x66FFFFFF)
                            !valid -> Color(0xFFE53935)
                            hasFresh -> TargetGreen
                            else -> Color(0x66FFFFFF)
                        }
                        Row(
                            Modifier
                                .border(2.dp, border, RoundedCornerShape(10.dp))
                                .background(Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                                .clickable(enabled = mine && ui.selected.isNotEmpty()) { vm.onMeldTapped(i) }
                                .padding(6.dp)
                                .semantics { contentDescription = "Meld ${i + 1}" },
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RMelds.ordered(meld).forEach { t ->
                                TileView(t, tile, selected = t.id in ui.selected, fresh = t.id in freshIds, onClick = if (mine) ({ vm.onTileTapped(t) }) else null)
                            }
                            if (mine && !valid) Text("✗", color = Color(0xFFE53935), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
                            if (mine && ui.selected.isNotEmpty()) {
                                // a big, explicit drop target (tapping a tile would just pick that tile up)
                                Box(
                                    Modifier.size(tile, tile * 1.3f)
                                        .border(2.dp, Gold, RoundedCornerShape(8.dp))
                                        .background(Color(0x33FFD54F), RoundedCornerShape(8.dp))
                                        .clickable { vm.onMeldTapped(i) }
                                        .semantics { contentDescription = "Add to meld ${i + 1}" },
                                    contentAlignment = Alignment.Center,
                                ) { Text("+", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) }
                            }
                        }
                    }
                    if (mine) {
                        Box(
                            Modifier.height(tile * 1.3f + 16.dp).widthIn(min = 110.dp)
                                .border(2.dp, if (ui.selected.isNotEmpty()) Gold else Color(0x44FFFFFF), RoundedCornerShape(10.dp))
                                .clickable(enabled = ui.selected.isNotEmpty()) { vm.onNewMeld() }
                                .semantics { contentDescription = "New meld" },
                            contentAlignment = Alignment.Center,
                        ) { Text("+ New meld", color = if (ui.selected.isNotEmpty()) Gold else Color.White.copy(alpha = 0.5f), fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            StatusText((problem?.takeIf { changed } ?: ui.message).ifEmpty { " " }, Modifier.align(Alignment.CenterHorizontally))

            // ---- your rack
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (ui.viewer >= 0) "${g.players[ui.viewer].name.let { if (it == "You") "Your" else "$it's" }} rack · ${rack.size} tiles" else "Watching",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f),
                    )
                    SmallButton(if (byColor) "Sort: by colour" else "Sort: by number", { byColor = !byColor })
                }
                val sorted = if (byColor) rack.sortedWith(compareBy({ it.isJoker }, { it.color }, { it.number }))
                else rack.sortedWith(compareBy({ it.isJoker }, { it.number }, { it.color }))
                FlowRow(
                    Modifier.padding(vertical = 6.dp).fillMaxWidth().heightIn2(tile),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sorted.forEach { t ->
                        TileView(t, tile + 4.dp, selected = t.id in ui.selected, fresh = false, onClick = if (mine) ({ vm.onTileTapped(t) }) else null)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = vm::onDraw, enabled = mine) { Text(if (g.pool.isEmpty()) "Pass" else "Draw a tile", color = Color.White) }
                    OutlinedButton(onClick = vm::onReset, enabled = mine && changed) { Text("Undo changes", color = Color.White) }
                    OutlinedButton(onClick = vm::onToRack, enabled = mine && ui.selected.isNotEmpty()) { Text("Back to rack", color = Color.White) }
                    Button(
                        onClick = vm::onEndTurn, enabled = mine && changed && problem == null,
                        colors = ButtonDefaults.buttonColors(containerColor = TakiAmber, contentColor = Color.Black),
                    ) { Text("Play this arrangement", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    if (ui.handoff) HandoffCover(g.current.name, ui.message, vm::onHandoffConfirmed)
    if (g.over) ResultDialog(g, vm)
}

/** Keeps the rack area from jumping while tiles move in and out of it. */
private fun Modifier.heightIn2(tile: Dp): Modifier = this.then(Modifier.height(tile * 1.3f * 2 + 12.dp))

@Composable
private fun Opponent(g: RState, seat: Int, modifier: Modifier) {
    val p = g.players[seat]
    val active = !g.over && g.turn == seat
    Column(
        modifier
            .background(if (active) Color(0x55FFD54F) else Color(0x44000000), RoundedCornerShape(12.dp))
            .border(if (active) 2.dp else 0.dp, if (active) Gold else Color.Transparent, RoundedCornerShape(12.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(p.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        Text("${p.rack.size} tiles", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        Text(
            if (p.hasMelded) "opened" else "not opened",
            color = if (p.hasMelded) TargetGreen else Color.White.copy(alpha = 0.6f), fontSize = 11.sp,
        )
    }
}

/** One tile: its number in its colour, a Joker as a star. */
@Composable
fun TileView(tile: RTile, width: Dp, selected: Boolean, fresh: Boolean, onClick: (() -> Unit)?) {
    val shape = RoundedCornerShape(width * 0.14f)
    val color = if (tile.isJoker) Color(0xFF6A1B9A) else TileColors[tile.color]
    Box(
        Modifier
            .size(width, width * 1.3f)
            .shadow(if (selected) 8.dp else 2.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFF8E1), Color(0xFFF0E2B6))))
            .border(
                when { selected -> 3.dp; fresh -> 2.5.dp; else -> 1.dp },
                when { selected -> Gold; fresh -> TargetGreen; else -> Color(0x66000000) },
                shape,
            )
            .semantics { contentDescription = "Tile ${tile.label}" }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (tile.isJoker) {
            Text("★", color = color, fontSize = (width.value * 0.62f).sp, fontWeight = FontWeight.Bold)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tile.number.toString(), color = color, fontSize = (width.value * 0.56f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                Box(Modifier.size(width * 0.2f).border(width * 0.045f, color, CircleShape))
            }
        }
    }
}

@Composable
private fun ResultDialog(g: RState, vm: RummikubViewModel) {
    val winner = g.winner?.let { g.players[it] }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (winner == null) "It's a draw" else "${winner.name} win${if (winner.name == "You") "" else "s"}! 🎉", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                when {
                    winner == null -> "Nobody could play any more and the lowest racks were equal."
                    winner.rack.isEmpty() -> "All the tiles are on the table."
                    else -> "Nobody could play any more; ${winner.name} had the lowest rack (${RTiles.rackValue(winner.rack)} points)."
                },
            )
        },
        confirmButton = { TextButton(onClick = vm::startGame) { Text("Deal again") } },
        dismissButton = { TextButton(onClick = vm::backToSetup) { Text("Change players") } },
    )
}
