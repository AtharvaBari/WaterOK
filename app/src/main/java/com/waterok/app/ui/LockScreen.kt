package com.waterok.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun LockScreen(
    lockedSinceMs: Long,
    onVerify: () -> Unit,
) {
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(lockedSinceMs) {
        while (true) {
            elapsed = System.currentTimeMillis() - lockedSinceMs
            delay(500)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WaterTokens.Background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Box(
                Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(WaterTokens.SurfaceAlt),
                contentAlignment = Alignment.Center,
            ) {
                Text("💧", fontSize = 52.sp)
            }
            Text(
                "Time to drink water",
                color = WaterTokens.Ink,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Show a glass or bottle of water to unlock.",
                color = WaterTokens.Muted,
                fontSize = 15.sp,
            )
            Text(
                formatElapsed(elapsed),
                color = WaterTokens.Muted.copy(alpha = 0.7f),
                fontSize = 13.sp,
            )
            Box(Modifier.height(8.dp))
            Button(
                onClick = onVerify,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WaterTokens.Primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Text("Take a photo", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun formatElapsed(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val m = s / 60
    val r = s % 60
    return if (m > 0) "locked for ${m}m ${r}s" else "locked for ${s}s"
}

