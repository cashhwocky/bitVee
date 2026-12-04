package com.bitdroid.vee

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The chat lives for as long as the app process does, so leaving and coming back keeps it. */
object ChatStore {
    data class Msg(val fromVee: Boolean, val text: String)
    val messages = mutableStateListOf<Msg>()
}

private val Bg = Color(0xFF110D1C)
private val Card = Color(0xFF1E1930)
private val Violet = Color(0xFF8B6CFF)
private val Pink = Color(0xFFFF6FAE)
private val Teal = Color(0xFF3AD1C0)
private val Dim = Color(0x99FFFFFF)

/*
 * Type to Vee. Quick commands still work here ("set a timer for 5 minutes"); everything else
 * goes to the on-device LLM, streamed in as it's written. If her brain isn't downloaded yet,
 * this screen offers the download first.
 */
class ChatActivity : ComponentActivity() {

    private lateinit var voice: VoiceEngine
    private lateinit var brain: CommandHandler

    private var haveBrain by mutableStateOf(false)
    private var setup by mutableStateOf(false)
    private var progress by mutableStateOf<VeeModels.Progress>(VeeModels.Progress.None)
    private var busy by mutableStateOf(false)
    private var speak by mutableStateOf(false)
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        voice = VoiceEngine(this)
        brain = CommandHandler(this)
        speak = getSharedPreferences("vee_chat", MODE_PRIVATE).getBoolean("speak", false)
        if (speak) { voice.initTts(lifecycleScope); ttsReady = true }
        setup = intent.getBooleanExtra("setup", false)
        haveBrain = LlmBrain.available(this)
        if (haveBrain) LlmBrain.preload(this)
        if (ChatStore.messages.isEmpty()) ChatStore.messages += ChatStore.Msg(true,
            "Hi, I'm Vee! Ask me anything, or tell me to do something like \"set a timer for 10 minutes\".")

        // keep an eye on the brain download while this screen is open
        lifecycleScope.launch {
            while (true) {
                val p = VeeModels.progress(this@ChatActivity)
                progress = p
                if (p is VeeModels.Progress.Done) {
                    haveBrain = true; setup = false
                    LlmBrain.preload(this@ChatActivity)
                    ChatStore.messages += ChatStore.Msg(true, "Brain installed! I can actually think now. What do you want to talk about?")
                }
                delay(if (p is VeeModels.Progress.Running) 700 else 2000)
            }
        }

        setContent {
            ChatScreen(
                haveBrain = haveBrain,
                showSetup = setup || !haveBrain,
                progress = progress,
                busy = busy,
                speak = speak,
                modelName = VeeModels.installed(this)?.name,
                onBack = { finish() },
                onToggleSpeak = { toggleSpeak() },
                onNewChat = { if (!busy) { ChatStore.messages.clear(); LlmBrain.reset()
                    ChatStore.messages += ChatStore.Msg(true, "Fresh start! What's up?") } },
                onSend = { send(it) },
                onMic = { startActivity(Intent(this, AssistantActivity::class.java)) },
                onDownload = { m -> VeeModels.start(this, m); progress = VeeModels.progress(this) },
                onCancel = { VeeModels.cancel(this); progress = VeeModels.Progress.None },
                onSkipSetup = { setup = false },
                onChangeBrain = { setup = true },
            )
        }
    }

    private fun toggleSpeak() {
        speak = !speak
        getSharedPreferences("vee_chat", MODE_PRIVATE).edit().putBoolean("speak", speak).apply()
        if (speak && !ttsReady) { voice.initTts(lifecycleScope); ttsReady = true }
    }

    private fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || busy) return
        val msgs = ChatStore.messages
        msgs += ChatStore.Msg(false, text)
        val cmd = brain.command(text)
        if (cmd != null) { veeSays(cmd.reply); return }
        if (!haveBrain) {
            veeSays("I need my brain for that one. Tap \"Get Vee's brain\" above and I'll be able to answer.")
            return
        }
        busy = true
        val idx = msgs.size
        msgs += ChatStore.Msg(true, "")
        fun put(s: String) { if (idx < msgs.size) msgs[idx] = ChatStore.Msg(true, s) }
        LlmBrain.ask(
            this, text, spoken = false,
            onPartial = { put(it) },
            onDone = { put(it); busy = false; if (speak) voice.speak(lifecycleScope, LlmBrain.forSpeech(it)) },
            onError = { put(it); busy = false },
        )
    }

    private fun veeSays(s: String) {
        ChatStore.messages += ChatStore.Msg(true, s)
        if (speak) voice.speak(lifecycleScope, s)
    }

    override fun onDestroy() { super.onDestroy(); voice.release() }
}

@Composable
private fun ChatScreen(
    haveBrain: Boolean,
    showSetup: Boolean,
    progress: VeeModels.Progress,
    busy: Boolean,
    speak: Boolean,
    modelName: String?,
    onBack: () -> Unit,
    onToggleSpeak: () -> Unit,
    onNewChat: () -> Unit,
    onSend: (String) -> Unit,
    onMic: () -> Unit,
    onDownload: (VeeModels.Model) -> Unit,
    onCancel: () -> Unit,
    onSkipSetup: () -> Unit,
    onChangeBrain: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Bg)) {
        // top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            MiniOrb(busy)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Vee", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.W800)
                Text(
                    when { busy -> "typing…"; modelName != null -> "$modelName · on-device"; else -> "no brain yet · commands only" },
                    color = Dim, fontSize = 12.sp,
                    modifier = Modifier.clickable { onChangeBrain() },
                )
            }
            IconBtn(if (speak) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                if (speak) "Vee reads replies out loud" else "Replies are silent", onToggleSpeak)
            IconBtn(Icons.Rounded.Refresh, "New chat", onNewChat)
        }

        if (showSetup) {
            BrainSetup(haveBrain, progress, onDownload, onCancel, onSkipSetup, Modifier.weight(1f))
        } else {
            val msgs = ChatStore.messages
            val list = rememberLazyListState()
            val lastLen = msgs.lastOrNull()?.text?.length ?: 0
            LaunchedEffect(msgs.size, lastLen) { if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.size - 1) }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = list,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(msgs) { _, m -> Bubble(m) }
            }
            InputBar(busy, onSend, onMic)
        }
    }
}

@Composable
private fun Bubble(m: ChatStore.Msg) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromVee) Arrangement.Start else Arrangement.End) {
        val shape = if (m.fromVee) RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp) else RoundedCornerShape(22.dp, 6.dp, 22.dp, 22.dp)
        Box(
            Modifier.widthIn(max = 310.dp).clip(shape)
                .background(if (m.fromVee) Brush.linearGradient(listOf(Card, Card)) else Brush.linearGradient(listOf(Violet, Color(0xFFB06CFF))))
                .padding(horizontal = 15.dp, vertical = 11.dp),
        ) {
            if (m.fromVee && m.text.isEmpty()) TypingDots()
            else Text(m.text.replace("**", ""), color = Color.White, fontSize = 15.5.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
private fun TypingDots() {
    val t = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        repeat(3) { i ->
            val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(
                tween(500, delayMillis = i * 160, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "d$i")
            Box(Modifier.size(8.dp).alpha(a).clip(CircleShape).background(Pink))
        }
    }
}

@Composable
private fun InputBar(busy: Boolean, onSend: (String) -> Unit, onMic: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(Card)
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(26.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            if (text.isEmpty()) Text("Message Vee…", color = Dim, fontSize = 15.5.sp)
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                textStyle = TextStyle(color = Color.White, fontSize = 15.5.sp),
                cursorBrush = SolidColor(Pink),
                maxLines = 5,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (!busy && text.isNotBlank()) { onSend(text); text = "" } }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(10.dp))
        val canSend = text.isNotBlank() && !busy
        Box(
            Modifier.size(50.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Violet, Pink)))
                .alpha(if (busy) 0.5f else 1f)
                .clickable { if (canSend) { onSend(text); text = "" } else if (text.isBlank() && !busy) onMic() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (text.isBlank()) Icons.Rounded.Mic else Icons.AutoMirrored.Rounded.Send,
                contentDescription = if (text.isBlank()) "Talk to Vee" else "Send", tint = Color.White)
        }
    }
}

@Composable
private fun BrainSetup(
    haveBrain: Boolean,
    progress: VeeModels.Progress,
    onDownload: (VeeModels.Model) -> Unit,
    onCancel: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
    ) {
        Text(if (haveBrain) "Change Vee's brain" else "Give Vee a brain", color = Color.White,
            fontSize = 26.sp, fontWeight = FontWeight.W800)
        Spacer(Modifier.height(8.dp))
        Text(
            "Vee's brain is a small AI model that runs entirely on your phone. It's free, private (nothing " +
                "you say leaves the phone) and works offline once it's downloaded. Wi-Fi recommended.",
            color = Dim, fontSize = 14.5.sp, lineHeight = 20.sp,
        )
        Spacer(Modifier.height(20.dp))
        when (progress) {
            is VeeModels.Progress.Running -> {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(18.dp)) {
                    Text("Downloading ${progress.model.name}…", color = Color.White, fontWeight = FontWeight.W700, fontSize = 16.sp)
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color(0x22FFFFFF))) {
                        Box(Modifier.fillMaxWidth(progress.fraction.coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(Violet, Pink, Teal))))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("${progress.doneMb} / ${progress.totalMb} MB · ${(progress.fraction * 100).toInt()}%  —  you can leave this screen",
                        color = Dim, fontSize = 12.5.sp)
                    Spacer(Modifier.height(14.dp))
                    PillButton("Cancel", Color(0x22FFFFFF), onCancel)
                }
            }
            else -> {
                if (progress is VeeModels.Progress.Failed) {
                    Text(progress.reason, color = Pink, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                }
                BrainCard(VeeModels.SMART, recommended = true) { onDownload(VeeModels.SMART) }
                Spacer(Modifier.height(12.dp))
                BrainCard(VeeModels.LITE, recommended = false) { onDownload(VeeModels.LITE) }
                Spacer(Modifier.height(18.dp))
                Text(if (haveBrain) "Keep the current brain" else "Not now — just use commands",
                    color = Teal, fontSize = 14.5.sp, fontWeight = FontWeight.W600,
                    modifier = Modifier.clickable { onSkip() }.padding(vertical = 8.dp))
            }
        }
    }
}

@Composable
private fun BrainCard(m: VeeModels.Model, recommended: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card)
            .border(if (recommended) 1.5.dp else 1.dp, if (recommended) Violet else Color(0x22FFFFFF), RoundedCornerShape(24.dp))
            .clickable { onClick() }.padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.W800)
            if (recommended) {
                Spacer(Modifier.width(8.dp))
                Text("RECOMMENDED", color = Violet, fontSize = 10.5.sp, fontWeight = FontWeight.W800,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x268B6CFF)).padding(horizontal = 8.dp, vertical = 3.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(m.size, color = Dim, fontSize = 13.sp, fontWeight = FontWeight.W600)
        }
        Spacer(Modifier.height(6.dp))
        Text(m.blurb, color = Dim, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        Text("Download", color = Color.White, fontWeight = FontWeight.W700, fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Brush.linearGradient(listOf(Violet, Pink)))
                .padding(horizontal = 18.dp, vertical = 9.dp))
    }
}

@Composable
private fun PillButton(label: String, bg: Color, onClick: () -> Unit) {
    Text(label, color = Color.White, fontWeight = FontWeight.W700, fontSize = 14.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 9.dp))
}

@Composable
private fun IconBtn(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = desc, tint = Color.White)
    }
}

@Composable
private fun MiniOrb(busy: Boolean) {
    val t = rememberInfiniteTransition(label = "mini")
    val s by t.animateFloat(0.9f, 1.08f, infiniteRepeatable(tween(if (busy) 450 else 1600), RepeatMode.Reverse), label = "s")
    Box(
        Modifier.size(34.dp * s).clip(CircleShape)
            .background(Brush.sweepGradient(listOf(Violet, Pink, Teal, Violet))),
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(18.dp * s).clip(CircleShape).background(Bg)) }
}
