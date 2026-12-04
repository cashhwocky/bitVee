package com.bitdroid.vee

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.bitdroid.vee.ui.VeeDots
import com.bitdroid.vee.ui.VeeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Vee's home: talk to her, check her voice works (and which voice is in use), set her as the
 * power-hold assistant, and see what she can do.
 */
class MainActivity : ComponentActivity() {
    private var voiceStatus by mutableStateOf(VoiceEngine.status)
    private var testing by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        VoiceEngine.warm(this)
        lifecycleScope.launch { while (true) { voiceStatus = VoiceEngine.status; delay(500) } }
        setContent {
            Home(
                voiceStatus = voiceStatus,
                testing = testing,
                onTalk = { startActivity(Intent(this, AssistantActivity::class.java)) },
                onTest = {
                    testing = true
                    VoiceEngine.speak(this, "Hi! I'm Vee. If you can hear me, my voice works!") { testing = false }
                },
                onSetDefault = {
                    runCatching { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
                        .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                },
            )
        }
    }
}

private val Card = Color(0xFF1C1828)

@Composable
private fun Home(
    voiceStatus: String,
    testing: Boolean,
    onTalk: () -> Unit,
    onTest: () -> Unit,
    onSetDefault: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF15111F), Color(0xFF0B0910))))
            .verticalScroll(rememberScrollState()).systemBarsPadding().padding(22.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        VeeDots(if (testing) VeeState.SPEAKING else VeeState.IDLE, 0f)
        Spacer(Modifier.height(14.dp))
        Text("Vee", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.W800)
        Text("bitDroid's assistant. Hold the power button, say what you want.",
            color = Color(0xB3FFFFFF), fontSize = 15.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(24.dp))
        Big("Talk to Vee", Brush.linearGradient(listOf(Color(0xFF8B6CFF), Color(0xFFFF6FAE))), onTalk)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card).padding(18.dp)) {
            Text("Voice", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.W700)
            Spacer(Modifier.height(4.dp))
            Text(voiceStatus, color = Color(0x99FFFFFF), fontSize = 13.5.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(12.dp))
            Chip(if (testing) "Speaking…" else "Test voice", onTest)
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card).padding(18.dp)) {
            Text("Things to say", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.W700)
            Spacer(Modifier.height(8.dp))
            listOf(
                "Set a timer for 10 minutes", "Wake me up at 7:30 am", "Flashlight on / off",
                "Open Spotify", "Call 555 1234", "What's the weather", "Open Wi-Fi / Bluetooth / Settings",
                "Search for anything else",
            ).forEach { Text("•  $it", color = Color(0xCCFFFFFF), fontSize = 14.sp, lineHeight = 22.sp) }
        }
        Spacer(Modifier.height(12.dp))
        Big("Set Vee as my assistant (power-hold)", Brush.linearGradient(listOf(Card, Card)), onSetDefault)
    }
}

@Composable
private fun Big(label: String, bg: Brush, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg)
            .clickable { onClick() }.padding(horizontal = 22.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.W700) }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    Text(label, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.W600,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x268B6CFF))
            .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 8.dp))
}
