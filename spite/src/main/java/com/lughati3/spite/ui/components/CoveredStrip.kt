package com.lughati3.spite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lughati3.spite.model.Card

/** Geometry shared by the strip and the screen that has to reserve room for it. */
object CoveredStripSpec {
    private val gap = 2.dp
    const val LINES = 2

    /** Edge length of one little card for a ground slot that is [slotWidth] wide. */
    fun tile(slotWidth: Dp): Dp = maxOf(slotWidth * 0.3f, 20.dp)
    fun tileHeight(slotWidth: Dp): Dp = tile(slotWidth) * 1.2f

    /** The fixed height reserved under every slot (so the board never jumps when a stack grows). */
    fun height(slotWidth: Dp): Dp = tileHeight(slotWidth) * LINES + gap * (LINES - 1)

    fun perLine(slotWidth: Dp): Int = maxOf(1, ((slotWidth + gap) / (tile(slotWidth) + gap)).toInt())
    fun capacity(slotWidth: Dp): Int = perLine(slotWidth) * LINES
    fun spacing(): Dp = gap
}

/**
 * Everything covered in a ground stack, drawn as small cards under the slot, nearest first — so the first
 * little card is the one that returns when the top card is played away. Both players' stacks use it, so nobody
 * has to remember what was covered. If more cards are covered than fit, the nearest ones are shown plus "+n".
 *
 * @param covered the cards under the top card, in the order they will be revealed (nearest first).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoveredStrip(covered: List<Card>, slotWidth: Dp, modifier: Modifier = Modifier) {
    val tile = CoveredStripSpec.tile(slotWidth)
    val capacity = CoveredStripSpec.capacity(slotWidth)
    val overflow = covered.size > capacity
    val shown = if (overflow) covered.take(capacity - 1) else covered

    FlowRow(
        modifier.width(slotWidth).height(CoveredStripSpec.height(slotWidth)),
        horizontalArrangement = Arrangement.spacedBy(CoveredStripSpec.spacing()),
        verticalArrangement = Arrangement.spacedBy(CoveredStripSpec.spacing()),
    ) {
        shown.forEach { MiniCard(it, tile) }
        if (overflow) {
            val more = covered.size - shown.size
            Box(
                Modifier
                    .size(tile, CoveredStripSpec.tileHeight(slotWidth))
                    .background(Color(0xAA000000), RoundedCornerShape(3.dp))
                    .semantics { contentDescription = "$more more covered cards" },
                contentAlignment = Alignment.Center,
            ) {
                Text("+$more", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (tile.value * 0.42f).sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MiniCard(card: Card, tile: Dp) {
    val shape = RoundedCornerShape(3.dp)
    Column(
        Modifier
            .size(tile, tile * 1.2f)
            .background(if (card.isJoker) Color(0xFFE9DDF5) else Color(0xFFFAF8F2), shape)
            .border(1.dp, Color(0x55000000), shape)
            .semantics { contentDescription = "Covered ${card.label}" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (card.isJoker) {
            Text("★", color = Color(0xFF6A1B9A), fontSize = (tile.value * 0.62f).sp, maxLines = 1)
        } else {
            Text(
                card.rank!!.label, color = card.suit!!.color, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                fontSize = (tile.value * if (card.rank.label.length > 1) 0.42f else 0.52f).sp, maxLines = 1, softWrap = false,
                lineHeight = (tile.value * 0.55f).sp,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
            SuitIcon(card.suit, tile * 0.3f)
        }
    }
}
