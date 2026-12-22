package com.phoesai.waifuagent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.ProjectWaifuTheme

/**
 * P1-1 entry point. Renders a minimal dark "cyberpunk" starter screen.
 * No AI / Room / Turso / Voice / Orb / Accessibility logic yet.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ProjectWaifuTheme {
                WaifuStarterScreen()
            }
        }
    }
}

// Cyberpunk palette (spec: bg #050b14, cyan #06b6d4)
private val CyberBackground = Color(0xFF050B14)
private val CyberCyan = Color(0xFF06B6D4)
private val CyberText = Color(0xFFCEFAFE)

@Composable
fun WaifuStarterScreen() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = CyberBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = CyberCyan,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .background(CyberBackground)
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "PROJECT WAIFU — ANDROID v0.1",
                    color = CyberCyan,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Alice · Zero Two · Mikasa",
                    color = CyberText,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
                HorizontalDivider(color = CyberCyan.copy(alpha = 0.4f))
                // Sample Burmese (standard Myanmar Unicode) to verify rendering on Xiaomi Civi 2.
                Text(
                    text = "မင်္ဂလာပါ သခင် — စနစ် အဆင်သင့်ဖြစ်ပါပြီ။",
                    color = CyberText,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                AssistChip(
                    onClick = { /* placeholder — no action in P1-1 */ },
                    label = { Text("SYSTEM ONLINE", color = CyberCyan) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = Color(0xFF053345)
                    ),
                    border = BorderStroke(1.dp, CyberCyan)
                )
            }
        }
    }
}
