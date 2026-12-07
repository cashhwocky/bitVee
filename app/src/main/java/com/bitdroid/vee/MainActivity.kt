package com.bitdroid.vee

import android.content.Intent
import android.net.Uri
import android.app.role.RoleManager
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CancellationException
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
    private var installing by mutableStateOf(false)
    private var modelStatus by mutableStateOf("No model installed")
    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !installing) {
            installing = true
            modelStatus = "Copying and validating model…"
            lifecycleScope.launch {
                try {
                    LocalBrain.install(applicationContext, uri)
                    modelStatus = "Local AI ready"
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { modelStatus = "Import failed. Check model format, storage and device support." }
                finally { installing = false }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        modelStatus = if (LocalBrain.installed(this)) "Local AI ready" else "No model installed"
        VoiceEngine.warm(this)
        lifecycleScope.launch { while (true) { voiceStatus = VoiceEngine.status; delay(500) } }
        setContent {
            Home(
                voiceStatus = voiceStatus,
                testing = testing,
                modelStatus = modelStatus,
                installing = installing,
                onImport = { picker.launch(arrayOf("*/*")) },
                onModels = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://huggingface.co/litert-community/Gemma3-1B-IT"))) },
                onTalk = { startActivity(Intent(this, AssistantActivity::class.java)) },
                onTest = {
                    testing = true
                    VoiceEngine.speak(this, "Hi! I'm Vee. If you can hear me, my voice works!") { testing = false }
                },
                onSetDefault = {
                    val role = getSystemService(RoleManager::class.java)
                    if (role != null && role.isRoleAvailable(RoleManager.ROLE_ASSISTANT) && !role.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
                        roleRequest.launch(role.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
                    } else runCatching { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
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
    modelStatus: String,
    installing: Boolean,
    onImport: () -> Unit,
    onModels: () -> Unit,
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
        Text("Your private AI assistant. Ask questions, talk naturally, or control your phone.",
            color = Color(0xB3FFFFFF), fontSize = 15.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(24.dp))
        Big("Talk to Vee", Brush.linearGradient(listOf(Color(0xFF8B6CFF), Color(0xFFFF6FAE))), onTalk)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card).padding(18.dp)) {
            Text("Vee Intelligence", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.W700)
            Spacer(Modifier.height(8.dp))
            Text(modelStatus, color = Color(0xCCFFFFFF), fontSize = 15.sp)
            Text("On-device AI. No API key or subscription. Download the official Gemma 3 1B .task model (accept its license), then import it once.", color = Color(0x99FFFFFF), fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Chip("Get Gemma model", onModels)
            Spacer(Modifier.height(8.dp))
            if (!installing) Chip("Import local model", onImport)
        }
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
                "Explain how black holes work", "Tell me a joke", "What's my battery level", "Ask a follow-up question",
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
