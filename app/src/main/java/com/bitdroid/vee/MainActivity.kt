package com.bitdroid.vee

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Vee's home card. Tapping the orb opens the assistant now; the second button jumps to the
 * system "Digital assistant app" picker so you can set Vee as the power-hold assistant.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Home(
            onTalk = { startActivity(Intent(this, AssistantActivity::class.java)) },
            onSetDefault = {
                runCatching { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
                    .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            },
        ) }
    }
}

@Composable
private fun Home(onTalk: () -> Unit, onSetDefault: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF140F22), Color(0xFF0A0810)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
            Text("Vee", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.W800)
            Spacer(Modifier.height(6.dp))
            Text("your bitDroid assistant", color = Color(0xB3FFFFFF), fontSize = 15.sp)
            Spacer(Modifier.height(44.dp))
            Box(
                Modifier.size(170.dp).clip(RoundedCornerShape(50))
                    .background(Brush.sweepGradient(listOf(
                        Color(0xFF8B6CFF), Color(0xFFFF6FAE), Color(0xFF3AD1C0), Color(0xFF8B6CFF))))
                    .clickable { onTalk() },
                contentAlignment = Alignment.Center,
            ) { Text("Tap to talk", color = Color.White, fontWeight = FontWeight.W700, textAlign = TextAlign.Center) }
            Spacer(Modifier.height(40.dp))
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF1C1B22))
                    .clickable { onSetDefault() }.padding(horizontal = 22.dp, vertical = 14.dp),
            ) { Text("Set Vee as my assistant (power-hold)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.W600) }
        }
    }
}
