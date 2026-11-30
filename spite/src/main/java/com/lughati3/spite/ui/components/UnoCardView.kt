package com.lughati3.spite.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lughati3.spite.games.uno.UnoCard
import com.lughati3.spite.games.uno.UnoColor
import com.lughati3.spite.games.uno.UnoKind
import com.lughati3.spite.ui.theme.Gold
import com.lughati3.spite.ui.theme.TargetGreen

fun UnoColor.paint(): Color = when (this) {
    UnoColor.RED -> Color(0xFFD32F2F)
    UnoColor.YELLOW -> Color(0xFFF9A825)
    UnoColor.GREEN -> Color(0xFF2E7D32)
    UnoColor.BLUE -> Color(0xFF1565C0)
}

const val UNO_ASPECT = 1.5f

/** An Uno card (or its back when [card] is null). */
@Composable
fun UnoCardView(
    card: UnoCard?,
    width: Dp,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    dimmed: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(width * 0.12f)
    val body = card?.color?.paint() ?: Color(0xFF1B1B1B)
    Box(
        modifier
            .size(width, width * UNO_ASPECT)
            .alpha(if (dimmed) 0.45f else 1f)
            .shadow(if (highlighted) 8.dp else 3.dp, shape)
            .clip(shape)
            .background(body)
            .border(if (highlighted) 3.dp else 2.dp, if (highlighted) TargetGreen else Color.White, shape)
            .semantics { contentDescription = card?.label ?: "Uno card back" }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width, width * UNO_ASPECT)) { drawFace(card) }
        if (card == null) {
            Text("UNO", color = Color(0xFFFFEB3B), fontWeight = FontWeight.Black, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                fontSize = (width.value * 0.3f).sp, modifier = Modifier.rotate(-20f))
        } else when (card.kind) {
            UnoKind.NUMBER -> Text(card.number.toString(), color = card.color!!.paint(), fontWeight = FontWeight.Black, fontFamily = FontFamily.SansSerif, fontSize = (width.value * 0.62f).sp)
            UnoKind.DRAW_TWO -> Text("+2", color = card.color!!.paint(), fontWeight = FontWeight.Black, fontSize = (width.value * 0.46f).sp)
            UnoKind.WILD_FOUR -> Text("+4", color = Color.White, fontWeight = FontWeight.Black, fontSize = (width.value * 0.44f).sp)
            UnoKind.SKIP, UnoKind.REVERSE, UnoKind.WILD -> Unit   // drawn on the canvas
        }
        if (card != null && card.kind == UnoKind.NUMBER) {
            Text(card.number.toString(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (width.value * 0.2f).sp,
                modifier = Modifier.align(Alignment.TopStart).padding(start = width * 0.08f, top = width * 0.04f))
        }
    }
}

/** The white oval and the symbols that are drawn rather than typed. */
private fun DrawScope.drawFace(card: UnoCard?) {
    val w = size.width; val h = size.height
    val center = Offset(w / 2, h / 2)
    // the tilted white oval in the middle of every card
    val ovalW = w * 0.8f; val ovalH = h * 0.68f
    rotateScope(-24f, center) {
        if (card?.isWild == true) {
            // a Wild's oval is split into the four colours
            val colors = listOf(UnoColor.RED, UnoColor.BLUE, UnoColor.GREEN, UnoColor.YELLOW)
            val topLeft = Offset(center.x - ovalW / 2, center.y - ovalH / 2)
            colors.forEachIndexed { i, c ->
                drawArc(c.paint(), startAngle = -90f + i * 90f, sweepAngle = 90f, useCenter = true, topLeft = topLeft, size = Size(ovalW, ovalH))
            }
            drawOval(Color.White, topLeft, Size(ovalW, ovalH), style = Stroke(w * 0.03f))
        } else if (card != null) {
            drawOval(Color.White, Offset(center.x - ovalW / 2, center.y - ovalH / 2), Size(ovalW, ovalH))
        }
    }
    val color = card?.color?.paint() ?: Color.White
    when (card?.kind) {
        UnoKind.SKIP -> {                                         // a ring with a bar through it
            val r = w * 0.27f
            drawCircle(color, r, center, style = Stroke(w * 0.09f))
            drawLine(color, Offset(center.x - r * 0.7f, center.y + r * 0.7f), Offset(center.x + r * 0.7f, center.y - r * 0.7f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
        }
        UnoKind.REVERSE -> {                                      // two arrows chasing each other
            drawArrow(color, Offset(center.x - w * 0.16f, center.y + h * 0.1f), up = true, w)
            drawArrow(color, Offset(center.x + w * 0.16f, center.y - h * 0.1f), up = false, w)
        }
        else -> Unit
    }
    // small marks in the corners
    if (card != null && !card.isWild) {
        val mark = if (card.kind == UnoKind.NUMBER) null else Color.White
        if (mark != null) drawCircle(mark, w * 0.06f, Offset(w * 0.18f, h * 0.12f))
    }
}

private fun DrawScope.drawArrow(color: Color, at: Offset, up: Boolean, w: Float) {
    val len = w * 0.4f; val head = w * 0.17f; val dir = if (up) -1f else 1f
    drawLine(color, Offset(at.x, at.y - dir * len / 2), Offset(at.x, at.y + dir * len / 2 - dir * head * 0.2f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    val tip = Offset(at.x, at.y + dir * len / 2 + dir * head * 0.6f)
    val p = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x - head, tip.y - dir * head * 1.3f)
        lineTo(tip.x + head, tip.y - dir * head * 1.3f)
        close()
    }
    drawPath(p, color)
}

/** The Uno logo used as this game's icon on the hub: a red card with the name across it. */
@Composable
fun UnoLogoCard(width: Dp) {
    val shape = RoundedCornerShape(width * 0.12f)
    Box(
        Modifier.size(width, width * UNO_ASPECT).shadow(3.dp, shape).clip(shape).background(UnoColor.RED.paint()).border(2.dp, Color.White, shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width, width * UNO_ASPECT)) {
            rotateScope(-24f, Offset(size.width / 2, size.height / 2)) {
                drawOval(Color.White, Offset(size.width * 0.1f, size.height * 0.16f), Size(size.width * 0.8f, size.height * 0.68f))
            }
        }
        Text("UNO", color = UnoColor.RED.paint(), fontWeight = FontWeight.Black, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            fontSize = (width.value * 0.3f).sp, modifier = Modifier.rotate(-24f))
    }
}

/** A game's icon: the Uno logo, or a playing card. */
@Composable
fun GameIcon(game: com.lughati3.spite.model.GameId, width: Dp) {
    if (game == com.lughati3.spite.model.GameId.UNO) UnoLogoCard(width)
    else PlayingCard(com.lughati3.spite.model.Card(game.ordinal, game.iconRank, game.iconSuit), width)
}
