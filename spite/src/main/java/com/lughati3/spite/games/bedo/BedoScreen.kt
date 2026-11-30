package com.lughati3.spite.games.bedo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lughati3.spite.model.Card
import com.lughati3.spite.ui.components.DragState
import com.lughati3.spite.ui.components.EmptySlot
import com.lughati3.spite.ui.components.GameTopBar
import com.lughati3.spite.ui.components.HandoffCover
import com.lughati3.spite.ui.components.MiniCard
import com.lughati3.spite.ui.components.PlayingCard
import com.lughati3.spite.ui.components.SeatSetupList
import com.lughati3.spite.ui.components.SmallButton
import com.lughati3.spite.ui.components.StatusText
import com.lughati3.spite.ui.components.dragSource
import com.lughati3.spite.ui.theme.Gold
import com.lughati3.spite.ui.theme.TakiAmber
import com.lughati3.spite.ui.theme.TargetGreen
import kotlin.math.abs
import kotlin.math.roundToInt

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
            SeatSetupList(ui.setup, BedoRules.MIN_PLAYERS, BedoRules.MAX_PLAYERS, vm::cycleSeat, vm::removeSeat, vm::addSeat)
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

/** Where a dragged hand card was let go. */
private sealed interface Drop {
    data object None : Drop
    data class Insert(val anchor: Int, val after: Boolean) : Drop
    data class NewGroup(val index: Int) : Drop
}

private const val CARD_STEP = 0.6f

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TableScreen(ui: BedoUiState, vm: BedoViewModel, onHome: () -> Unit, onHelp: () -> Unit) {
    val g = ui.game!!
    val hand = g.players.getOrNull(ui.viewer)?.hand ?: emptyList()
    val byId = remember(hand) { hand.associateBy { it.id } }
    val takePhase = ui.isMyTurn && g.phase == BedoPhase.TAKE
    val discardPhase = ui.isMyTurn && g.phase == BedoPhase.DISCARD
    val density = LocalDensity.current
    val slop = with(density) { 12.dp.toPx() }

    // Where things are on screen, so drops and card flights can find them.
    val rects = remember { HashMap<String, Rect>() }
    var drag by remember { mutableStateOf<DragState<String>?>(null) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var boardOrigin by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
        val boardW = minOf(maxWidth, 980.dp)
        val segments = ui.layout.size.coerceAtLeast(1)
        val chrome = 12.dp * segments + 8.dp * (segments - 1)
        val hw = if (hand.isEmpty()) 80.dp
        else minOf((boardW - 16.dp - chrome) / (segments + (hand.size - segments) * CARD_STEP), 112.dp).coerceAtLeast(34.dp)
        val tableW = hw * 0.95f

        /** The hand drop: next to a card (joining its group), or above the cards to start a new group. */
        fun handDrop(finger: Offset, draggedId: Int): Drop {
            val row = rects["handRow"] ?: return Drop.None
            if (!Rect(row.left - slop * 3, row.top - slop * 7, row.right + slop * 3, row.bottom + slop * 2).contains(finger)) return Drop.None
            val cardRects = ui.layout.flatten().filter { it != draggedId }.mapNotNull { id -> rects["card:$id"]?.let { id to it } }
            if (cardRects.isEmpty()) return Drop.None
            val cardsTop = cardRects.minOf { it.second.top }
            // well above the cards: a new group of its own
            if (finger.y < cardsTop - slop * 2) {
                val index = ui.layout.indices.count { i -> (rects["group:$i"]?.center?.x ?: 0f) < finger.x }
                return Drop.NewGroup(index)
            }
            // otherwise: the group nearest the finger sideways, and the slot between its cards the finger is at
            val gi = ui.layout.indices.filter { rects["group:$it"] != null }.minByOrNull { i ->
                val r = rects["group:$i"]!!
                when { finger.x < r.left -> r.left - finger.x; finger.x > r.right -> finger.x - r.right; else -> 0f }
            } ?: return Drop.None
            val ids = ui.layout[gi].filter { it != draggedId }
            if (ids.isEmpty()) return Drop.None
            val k = ids.withIndex().count { (n, id) ->
                val r = rects["card:$id"] ?: return@count false
                val visible = if (n == ids.lastIndex) r.width else r.width * CARD_STEP
                r.left + visible / 2 < finger.x
            }
            return if (k == 0) Drop.Insert(ids.first(), after = false) else Drop.Insert(ids[k - 1], after = true)
        }

        fun overHand(finger: Offset) = rects["handArea"]?.let { Rect(it.left - slop * 3, it.top - slop * 5, it.right + slop * 3, it.bottom + slop * 3).contains(finger) } == true

        fun endDrag() {
            val d = drag ?: return
            drag = null
            when {
                d.source == "side" -> if (takePhase && overHand(finger)) vm.onTakeSide()
                d.source == "ground" -> if (takePhase && overHand(finger)) vm.onTakeGround()
                d.source.startsWith("card:") -> {
                    val id = d.source.removePrefix("card:").toInt()
                    val card = byId[id] ?: return
                    val ground = rects["ground"]
                    if (discardPhase && ground != null && ground.inflate(slop * 2).contains(finger)) vm.onDiscardCard(card)
                    else when (val drop = handDrop(finger, id)) {
                        is Drop.Insert -> vm.moveCard(id, drop.anchor, drop.after)
                        is Drop.NewGroup -> vm.moveToNewGroup(id, drop.index)
                        Drop.None -> Unit
                    }
                }
            }
        }

        fun beginDrag(source: String, card: Card, origin: Offset, touch: Offset) {
            grab = touch
            finger = origin + touch
            drag = DragState(source, listOf(card), origin)
        }

        /** The finger is at [at] (root coordinates): the floating card follows it, keeping the grab point under the finger. */
        fun moveDrag(at: Offset) {
            finger = at
            drag = drag?.copy(topLeft = at - grab)
        }

        // preview for the new-group drop zone
        val draggingHandCard = drag?.source?.startsWith("card:") == true
        val dropHint: Drop? = if (draggingHandCard) drag?.let { d -> handDrop(finger, d.source.removePrefix("card:").toInt()) } else null
        val newGroupHover = dropHint is Drop.NewGroup

        Box(Modifier.fillMaxSize().onGloballyPositioned { boardOrigin = it.positionInRoot() }) {
            Column(Modifier.fillMaxHeight().width(boardW).align(Alignment.TopCenter).padding(bottom = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                GameTopBar("Bedo", onHome, onHelp = onHelp) { SmallButton("New", vm::backToSetup) }

                // ---- the other players
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    g.players.indices.filter { it != ui.viewer }.forEach { i ->
                        Opponent(g, i, hw, Modifier.weight(1f).onGloballyPositioned { rects[Spot.seat(i)] = it.boundsInRoot() })
                    }
                }

                // ---- the table: the side pile, the ground, and the declare button on the side
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SidePile(
                            count = g.drawPile.size, width = tableW, highlighted = takePhase,
                            hideTop = drag?.source == "side",
                            modifier = Modifier.onGloballyPositioned { rects[Spot.SIDE] = it.boundsInRoot() },
                            onClick = if (takePhase) vm::onTakeSide else null,
                            dragEnabled = takePhase,
                            onDragStart = { origin, touch -> beginDrag("side", Card(-1, null, null), origin, touch) },
                            onDragMove = ::moveDrag, onDragEnd = ::endDrag,
                        )
                        Text("Side pile · ${g.drawPile.size}", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.width(36.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GroundPile(
                            cards = g.discard, width = tableW, highlighted = takePhase,
                            hideTop = drag?.source == "ground",
                            modifier = Modifier.onGloballyPositioned { rects[Spot.GROUND] = it.boundsInRoot() },
                            onClick = if (takePhase) vm::onTakeGround else null,
                            dragEnabled = takePhase,
                            onDragStart = { origin, touch -> g.discard.lastOrNull()?.let { beginDrag("ground", it, origin, touch) } },
                            onDragMove = ::moveDrag, onDragEnd = ::endDrag,
                        )
                        Text("Ground", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.width(36.dp))
                    // the win declaration is its own button, never automatic
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 170.dp)) {
                        Button(
                            onClick = vm::onDeclareWin,
                            enabled = discardPhase && g.tookThisTurn,
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black),
                        ) { Text("Declare win", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
                        Text(
                            "after taking a card, when all 11 are in sets",
                            color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                StatusText(ui.message.ifEmpty { " " }, Modifier.align(Alignment.CenterHorizontally))

                // ---- your hand, arranged by you
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().onGloballyPositioned { rects["handArea"] = it.boundsInRoot() }
                        .onGloballyPositioned { rects[Spot.HAND] = it.boundsInRoot() },
                ) {
                    if (hand.isEmpty()) {
                        Text("Watching…", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(24.dp))
                    } else {
                        Text(
                            if (newGroupHover) "Drop here to start a new group"
                            else "Drag cards to arrange them · drop between cards to place them there · drop above the cards for a new group" +
                                if (discardPhase) " · drag a card to the ground to throw it" else "",
                            color = if (newGroupHover) Gold else Color.White.copy(alpha = 0.6f), fontSize = 11.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                        Row(
                            Modifier.onGloballyPositioned { rects["handRow"] = it.boundsInRoot() },
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom,
                        ) {
                            ui.layout.forEachIndexed { gi, ids ->
                                HandGroup(
                                    cards = ids.mapNotNull { byId[it] }, index = gi, hw = hw, ui = ui, g = g, vm = vm, rects = rects, hint = dropHint,
                                    draggingId = drag?.source?.takeIf { it.startsWith("card:") }?.removePrefix("card:")?.toInt(),
                                    onDragStart = { card, origin, touch -> beginDrag("card:${card.id}", card, origin, touch) },
                                    onDragMove = ::moveDrag, onDragEnd = ::endDrag,
                                )
                            }
                        }
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallButton("Sort by suit", { vm.sortHand(bySuit = true) })
                            SmallButton("Sort by number", { vm.sortHand(bySuit = false) })
                            Button(
                                onClick = vm::onThrowSelected,
                                enabled = discardPhase && ui.selected != null,
                                colors = ButtonDefaults.buttonColors(containerColor = TakiAmber, contentColor = Color.Black),
                            ) { Text("Throw selected card", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            // ---- floating things: the card being dragged, and cards sliding across the table
            drag?.let { d ->
                val card = d.cards.first()
                val faceDown = d.source == "side"
                Box(Modifier.offset { IntOffset((d.topLeft.x - boardOrigin.x).roundToInt(), (d.topLeft.y - boardOrigin.y).roundToInt()) }) {
                    PlayingCard(card, if (d.source.startsWith("card:")) hw else tableW, faceDown = faceDown, selected = true)
                }
            }
            FlightLayer(ui.flight, rects, boardOrigin, hw)
        }
    }

    if (ui.handoff) HandoffCover(g.current.name, ui.message, vm::onHandoffConfirmed)
    if (g.isOver) ResultDialog(g, vm)
}

// ====================================================================================== the hand

/** One group of cards in the player's own arrangement. The game doesn't tell you whether it is a set. */
@Composable
private fun HandGroup(
    cards: List<Card>, index: Int, hw: Dp, ui: BedoUiState, g: BedoState, vm: BedoViewModel,
    rects: MutableMap<String, Rect>, hint: Drop?, draggingId: Int?,
    onDragStart: (Card, Offset, Offset) -> Unit, onDragMove: (Offset) -> Unit, onDragEnd: () -> Unit,
) {
    val width = hw + hw * CARD_STEP * (cards.size - 1).coerceAtLeast(0)
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .onGloballyPositioned { rects["group:$index"] = it.boundsInRoot() }
            .background(Color(0x22000000), shape)
            .border(1.dp, Color(0x33FFFFFF), shape)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        Box(Modifier.width(width).height(hw * 1.4f + 14.dp).padding(top = 14.dp)) {
            val marker = (hint as? Drop.Insert)?.let { h -> cards.indexOfFirst { it.id == h.anchor }.takeIf { it >= 0 }?.let { it + if (h.after) 1 else 0 } }
            cards.forEachIndexed { i, card ->
                val blocked = g.phase == BedoPhase.DISCARD && g.justTaken?.id == card.id
                PlayingCard(
                    card, hw,
                    Modifier
                        .offset(x = animateDpAsState(hw * CARD_STEP * i, tween(160), label = "slot").value)
                        .onGloballyPositioned { rects["card:${card.id}"] = it.boundsInRoot() }
                        .alpha(if (draggingId == card.id) 0f else if (blocked) 0.55f else 1f)
                        .dragSource(
                            enabled = !ui.handoff,
                            onStart = { origin, touch -> onDragStart(card, origin, touch) },
                            onDelta = {}, onMove = onDragMove, onEnd = onDragEnd,
                        ),
                    selected = ui.selected == card,
                    highlighted = ui.newCard == card && ui.selected != card,
                    highlightColor = TargetGreen,
                    onClick = { vm.onCardTapped(card) },
                )
            }
            if (marker != null) {
                val x = if (marker >= cards.size) width + 3.dp else hw * CARD_STEP * marker - 3.dp
                Box(Modifier.offset(x = x - 1.5.dp).width(3.dp).height(hw * 1.4f).background(Gold, RoundedCornerShape(2.dp)))
            }
        }
    }
}

// ====================================================================================== the piles

/**
 * The side pile: a thick deck of face-down cards with the top few slid out to one side, like a real stack, so it is clear
 * you draw by sliding the top card off.
 */
@Composable
private fun SidePile(
    count: Int, width: Dp, highlighted: Boolean, hideTop: Boolean, modifier: Modifier,
    onClick: (() -> Unit)?, dragEnabled: Boolean,
    onDragStart: (Offset, Offset) -> Unit, onDragMove: (Offset) -> Unit, onDragEnd: () -> Unit,
) {
    Box(modifier.size(width * 1.5f, width * 1.4f + 10.dp)) {
        if (count == 0) {
            EmptySlot(width, Modifier.align(Alignment.CenterStart), label = "∅")
            return@Box
        }
        val thickness = ((count + 9) / 10).coerceIn(1, 6)
        repeat(thickness) { i ->
            PlayingCard(null, width, Modifier.offset(x = 1.5.dp * i, y = 8.dp - 1.5.dp * i), faceDown = true)
        }
        val slid = minOf(3, count)
        val base = 1.5.dp * thickness
        for (k in 0 until slid) {
            val top = k == slid - 1
            PlayingCard(
                null, width,
                Modifier
                    .offset(x = base + width * 0.2f * (k + 1), y = 4.dp - 1.dp * k)
                    .rotate(2f * (k + 1))
                    .alpha(if (top && hideTop) 0f else 1f)
                    .then(if (top) Modifier.testTag("side-pile-top").dragSource(dragEnabled, onDragStart, {}, onDragEnd, onMove = onDragMove) else Modifier),
                faceDown = true,
                highlighted = top && highlighted,
                onClick = if (top) onClick else null,
            )
        }
    }
}

/** Where the cards land: thrown on top of each other at slightly different angles, with earlier throws peeking out. */
@Composable
private fun GroundPile(
    cards: List<Card>, width: Dp, highlighted: Boolean, hideTop: Boolean, modifier: Modifier,
    onClick: (() -> Unit)?, dragEnabled: Boolean,
    onDragStart: (Offset, Offset) -> Unit, onDragMove: (Offset) -> Unit, onDragEnd: () -> Unit,
) {
    Box(modifier.size(width * 1.6f, width * 1.4f + 28.dp), contentAlignment = Alignment.Center) {
        if (cards.isEmpty()) {
            EmptySlot(width, label = "")
            return@Box
        }
        val shown = cards.takeLast(7)
        shown.forEachIndexed { i, card ->
            val top = i == shown.lastIndex
            val h = card.id * 2654435761L
            val dx = (((h shr 3) % 23).toInt() - 11) * 0.9f
            val dy = (((h shr 9) % 19).toInt() - 9) * 0.8f
            val turn = (((h shr 15) % 31).toInt() - 15).toFloat()
            PlayingCard(
                card, width,
                Modifier
                    .offset(x = dx.dp, y = dy.dp)
                    .rotate(turn)
                    .alpha(if (top && hideTop) 0f else 1f)
                    .then(if (top) Modifier.dragSource(dragEnabled, onDragStart, {}, onDragEnd, onMove = onDragMove) else Modifier),
                highlighted = top && highlighted,
                onClick = if (top) onClick else null,
            )
        }
    }
}

/** A card sliding across the table from where it was to where it went. */
@Composable
private fun FlightLayer(flight: Flight?, rects: Map<String, Rect>, boardOrigin: Offset, width: Dp) {
    if (flight == null) return
    val progress = remember(flight.id) { Animatable(0f) }
    LaunchedEffect(flight.id) { progress.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
    val from = rects[flight.from]?.center ?: return
    val to = rects[flight.to]?.center ?: return
    if (progress.value >= 1f) return
    val density = LocalDensity.current
    val halfW = with(density) { width.toPx() } / 2
    val halfH = halfW * 1.4f
    val t = progress.value
    val x = from.x + (to.x - from.x) * t - boardOrigin.x - halfW
    val y = from.y + (to.y - from.y) * t - boardOrigin.y - halfH
    Box(Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.rotate(8f * (1f - t))) {
        PlayingCard(flight.card, width, faceDown = flight.faceDown)
    }
}

// ====================================================================================== opponents and overlays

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
                    Text("${winner.name} declared a win — all ${winner.hand.size} cards are in sets:")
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
