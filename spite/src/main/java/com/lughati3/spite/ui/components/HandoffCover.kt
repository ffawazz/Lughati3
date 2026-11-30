package com.lughati3.spite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lughati3.spite.ui.theme.Gold

/** Opaque cover between people on a shared device so nobody sees a hand that is not theirs. */
@Composable
fun HandoffCover(name: String, lastMessage: String, onReady: () -> Unit) {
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

