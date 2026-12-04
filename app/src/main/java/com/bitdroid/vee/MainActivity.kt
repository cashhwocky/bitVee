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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Vee's home: talk (orb), chat (type), see/manage her brain, and set her as the power-hold
 * assistant.
 */
class MainActivity : ComponentActivity() {
    private var brainName by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            Home(
                brainName = brainName,
                onTalk = { startActivity(Intent(this, AssistantActivity::class.java)) },
                onChat = { startActivity(Intent(this, ChatActivity::class.java)) },
                onBrain = { startActivity(Intent(this, ChatActivity::class.java).putExtra("setup", true)) },
                onDeleteBrain = {
                    brainName = null
                    val app = applicationContext
                    Thread { LlmBrain.close(); VeeModels.delete(app) }.start()
                },
                onSetDefault = {
                    runCatching { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
                        .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        brainName = VeeModels.installed(this)?.name
    }
}

@Composable
private fun Home(
    brainName: String?,
    onTalk: () -> Unit,
    onChat: () -> Unit,
    onBrain: () -> Unit,
    onDeleteBrain: () -> Unit,
    onSetDefault: () -> Unit,
) {
    val card = Color(0xFF1E1930)
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF140F22), Color(0xFF0A0810)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.verticalScroll(rememberScrollState()).systemBarsPadding().padding(28.dp),
        ) {
            Text("Vee", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.W800)
            Spacer(Modifier.height(6.dp))
            Text("your bitDroid assistant", color = Color(0xB3FFFFFF), fontSize = 15.sp)
            Spacer(Modifier.height(36.dp))
            Box(
                Modifier.size(170.dp).clip(RoundedCornerShape(50))
                    .background(Brush.sweepGradient(listOf(
                        Color(0xFF8B6CFF), Color(0xFFFF6FAE), Color(0xFF3AD1C0), Color(0xFF8B6CFF))))
                    .clickable { onTalk() },
                contentAlignment = Alignment.Center,
            ) { Text("Tap to talk", color = Color.White, fontWeight = FontWeight.W700, textAlign = TextAlign.Center) }
            Spacer(Modifier.height(28.dp))
            Wide("💬  Chat with Vee", Brush.linearGradient(listOf(Color(0xFF8B6CFF), Color(0xFFFF6FAE))), onChat)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(card).padding(18.dp)) {
                Text("Vee's brain", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.W700)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (brainName != null) "$brainName · runs on your phone, offline"
                    else "Not downloaded. Without it Vee does commands and web searches only.",
                    color = Color(0x99FFFFFF), fontSize = 13.5.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row {
                    Chip(if (brainName == null) "Get Vee's brain" else "Change", onBrain)
                    if (brainName != null) { Spacer(Modifier.width(8.dp)); Chip("Delete (free space)", onDeleteBrain) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Wide("Set Vee as my assistant (power-hold)", Brush.linearGradient(listOf(card, card)), onSetDefault)
        }
    }
}

@Composable
private fun Wide(label: String, bg: Brush, onClick: () -> Unit) {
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
