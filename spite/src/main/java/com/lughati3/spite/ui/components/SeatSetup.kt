package com.lughati3.spite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lughati3.spite.model.SeatKind
import com.lughati3.spite.ui.theme.Gold
import com.lughati3.spite.ui.theme.TargetGreen

/** The list of seats on a game's setup screen: tap a seat to cycle person / Easy AI / Hard AI. */
@Composable
fun SeatSetupList(
    setup: List<SeatKind>,
    minSeats: Int,
    maxSeats: Int,
    onCycle: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
) {
    setup.forEachIndexed { i, kind ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Color(0x55000000), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Seat ${i + 1}", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Button(
                onClick = { onCycle(i) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = when (kind) { SeatKind.HUMAN -> Gold; SeatKind.EASY -> TargetGreen; SeatKind.HARD -> Color(0xFFE53935) },
                    contentColor = if (kind == SeatKind.HARD) Color.White else Color.Black,
                ),
            ) { Text(kind.label, fontWeight = FontWeight.Bold) }
            if (setup.size > minSeats) {
                Text("✕", color = Color.White.copy(alpha = 0.8f), fontSize = 20.sp,
                    modifier = Modifier.padding(start = 12.dp).clickable { onRemove(i) }.padding(6.dp))
            }
        }
    }
    if (setup.size < maxSeats) {
        OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("+ Add a player", color = Color.White)
        }
    }
}
