package com.bitdroid.vee

import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.bitdroid.vee.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var ready by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var status by mutableStateOf("Model not installed")
    private var terms by mutableStateOf(false)
    private var defaultAssistant by mutableStateOf(false)
    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updateRole()
    }

    private fun updateRole() {
        defaultAssistant = getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
    }

    override fun onResume() {
        super.onResume()
        updateRole()
    }

    private fun install() {
        if (busy || ready) return
        if (!LocalBrain.accepted(this)) { terms=true; return }
        busy=true
        lifecycleScope.launch {
            try {
                LocalBrain.download(applicationContext) { status=it }
                ready=LocalBrain.installed(this@MainActivity)
                status="Local model ready"
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { status=e.message?.take(160) ?: "Setup failed. Please retry." }
            catch(e: LinkageError) { status="AI runtime is unsupported on this device." }
            finally { busy=false }
        }
    }

    private fun setDefault() {
        val role=getSystemService(RoleManager::class.java)
        if(role != null && role.isRoleAvailable(RoleManager.ROLE_ASSISTANT) && !role.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            roleRequest.launch(role.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
        } else runCatching { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
            .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun chat(voice: Boolean) {
        startActivity(Intent(this,AssistantActivity::class.java)
            .putExtra("full_screen",true).putExtra("start_voice",voice))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        ready=LocalBrain.installed(this)
        status=if(ready) "Local model ready" else "Model not installed"
        VoiceEngine.warm(this)
        setContent {
            MaterialTheme(colorScheme=darkColorScheme(primary=Accent,onPrimary=Ink,surface=Panel,background=Ink)) {
                Column(Modifier.fillMaxSize().background(Ink).systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("vee.",color=Color.White,fontSize=34.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                        Text(if(ready) "●  LOCAL" else "○  SETUP",color=Accent,fontSize=12.sp,letterSpacing=1.2.sp)
                    }
                    Spacer(Modifier.height(22.dp))
                    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
                        VeeOrb(VeeState.IDLE,0f,Modifier.size(210.dp).clickable { chat(true) })
                        Text("A little more human.",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Medium)
                        Text("Your ideas. Your phone. Your AI.",color=Muted,fontSize=15.sp)
                    }
                    Spacer(Modifier.height(28.dp))
                    Button(onClick={chat(false)},modifier=Modifier.fillMaxWidth().height(54.dp)) { Text("Start a conversation",fontSize=16.sp) }
                    OutlinedButton(onClick={chat(true)},modifier=Modifier.fillMaxWidth().padding(top=8.dp).height(52.dp)) { Text("Talk to Vee") }
                    Spacer(Modifier.height(24.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(18.dp)) {
                        Text("Intelligence",fontSize=19.sp,color=Color.White,fontWeight=FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(status,color=Accent,fontSize=13.sp)
                        Text("Gemma 3 · 1B · runs on your device. No API key or subscription.",color=Muted,fontSize=14.sp,lineHeight=20.sp,modifier=Modifier.padding(top=8.dp))
                        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=15.dp))
                        if(!ready && !busy) Button(onClick={install()},modifier=Modifier.padding(top=10.dp)) { Text("Install AI · 555 MB") }
                    }
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(18.dp)) {
                        Text("System assistant",fontSize=19.sp,color=Color.White,fontWeight=FontWeight.SemiBold)
                        Text(if(defaultAssistant) "Vee is selected" else "Launch Vee with your power button or assistant gesture.",color=Muted,fontSize=14.sp,modifier=Modifier.padding(top=6.dp))
                        TextButton(onClick={setDefault()}) { Text(if(defaultAssistant) "Assistant settings" else "Make Vee my assistant") }
                    }
                }
                if(terms) AlertDialog(onDismissRequest={terms=false},
                    title={Text("Set up local AI")},
                    text={Column {
                        Text("Vee downloads the standard Gemma model (about 555 MB). Use is subject to the Gemma Terms of Use and Prohibited Use Policy. Review and agree before installing.")
                        TextButton(onClick={startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(LocalBrain.TERMS)))}) {Text("Gemma terms")}
                        TextButton(onClick={startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(LocalBrain.POLICY)))}) {Text("Use policy")}
                    }},
                    confirmButton={TextButton(onClick={LocalBrain.accept(this@MainActivity); terms=false; install()}) {Text("Agree and download")}},
                    dismissButton={TextButton(onClick={terms=false}){Text("Not now")}})
            }
        }
        if(!ready && LocalBrain.accepted(this)) install()
    }
}
