package com.bitdroid.vee.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.cos

enum class VeeState { IDLE, LISTENING, THINKING, SPEAKING }
val Ink = Color(0xFF101217)
val Panel = Color(0xFF1C2028)
val Accent = Color(0xFFB8E6D8)
val Muted = Color(0xFF9BA3B0)

@Composable
fun VeeOrb(state: VeeState, level: Float, modifier: Modifier = Modifier.size(172.dp)) {
    val transition = rememberInfiniteTransition(label = "orb")
    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(4500, easing = LinearEasing)), label = "flow")
    val mic by animateFloatAsState(level.coerceIn(0f,1f), tween(100), label = "mic")
    val energy = when (state) {
        VeeState.IDLE -> .12f
        VeeState.LISTENING -> .25f + mic * .55f
        VeeState.THINKING -> .45f
        VeeState.SPEAKING -> .5f
    }
    Canvas(modifier) {
        val c = center
        val unit = size.minDimension
        val angle = phase * 2 * PI
        val breathe = sin(angle * 2).toFloat()
        val r = unit * (.33f + .025f * energy * breathe + .03f * mic)
        val mint = Color(0xFF80DCC1)
        val blue = Color(0xFF6F91E8)
        val violet = Color(0xFFB6A8E7)
        drawCircle(Brush.radialGradient(listOf(mint.copy(alpha=.17f), Color.Transparent), center=c, radius=r*1.47f), radius=r*1.47f)
        drawCircle(Color(0xFF16252C), radius=r)
        drawCircle(Brush.radialGradient(listOf(mint, blue.copy(alpha=.85f), Color.Transparent),
            center=c+Offset(cos(angle).toFloat()*r*.43f, sin(angle).toFloat()*r*.43f), radius=r*1.35f), radius=r)
        drawCircle(Brush.radialGradient(listOf(violet.copy(alpha=.9f), Color.Transparent),
            center=c+Offset(-cos(angle).toFloat()*r*.5f, -sin(angle).toFloat()*r*.5f), radius=r*1.35f), radius=r)
        drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0xB0121D27)), center=c, radius=r), radius=r)
        for (i in 0..2) {
            val offset = r + unit * (.035f + i*.037f)
            drawArc(color=Accent.copy(alpha=(.29f-i*.067f)*(.65f+energy*.35f)),
                startAngle=phase*360f+i*125f, sweepAngle=155f+i*18f, useCenter=false,
                topLeft=c-Offset(offset,offset), size=Size(offset*2,offset*2), style=Stroke((1.25f-i*.22f).dp.toPx()))
        }
        drawCircle(Color.White.copy(alpha=.28f), radius=r, style=Stroke(1.dp.toPx()))
    }
}

@Composable
fun AssistantUI(
    state: VeeState, heard: String, reply: String, level: Float,
    onDismiss: () -> Unit, onTapDots: () -> Unit, onSuggestion: (String) -> Unit,
    pendingAction: String? = null, onConfirm: () -> Unit = {}, onReject: () -> Unit = {},
    fullScreen: Boolean = false, transcript: List<Pair<String,String>> = emptyList(),
    onSetup: () -> Unit = {}, modelReady: Boolean = true,
) {
    var draft by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    LaunchedEffect(heard, reply, transcript.size) { scroll.scrollTo(scroll.maxValue) }
    val status = when(state) {
        VeeState.IDLE -> "Ready when you are"
        VeeState.LISTENING -> "Listening"
        VeeState.THINKING -> "Thinking"
        VeeState.SPEAKING -> "Speaking"
    }
    Box(Modifier.fillMaxSize().background(if(fullScreen) Ink else Color.Black.copy(alpha=.34f))) {
        if (!fullScreen) Box(Modifier.fillMaxSize().clickable { onDismiss() })
        Column(
            Modifier.align(Alignment.BottomCenter)
                .then(if(fullScreen) Modifier.fillMaxSize().statusBarsPadding() else Modifier.fillMaxWidth().padding(10.dp))
                .imePadding().navigationBarsPadding()
                .clip(RoundedCornerShape(if(fullScreen) 0.dp else 30.dp))
                .background(Ink)
                .padding(horizontal=20.dp, vertical=16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("vee.", color=Color.White, fontWeight=FontWeight.Bold, fontSize=25.sp)
                    Text(if(modelReady) "ON-DEVICE  /  PRIVATE" else "AI SETUP REQUIRED", color=Muted, fontSize=10.sp, letterSpacing=1.4.sp)
                }
                IconButton(onClick=onDismiss) { Icon(Icons.Rounded.Close, "Close", tint=Muted) }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment=Alignment.CenterHorizontally) {
                VeeOrb(state, level, Modifier.size(if(fullScreen) 182.dp else 128.dp).clickable { onTapDots() })
                Text(status, color=Accent, fontSize=13.sp, fontWeight=FontWeight.Medium)
            }
            Spacer(Modifier.height(14.dp))
            Column(Modifier.fillMaxWidth().then(if(fullScreen) Modifier.weight(1f) else Modifier.heightIn(max=200.dp)).verticalScroll(scroll)) {
                transcript.forEach { (q,a) ->
                    Box(Modifier.fillMaxWidth(), contentAlignment=Alignment.CenterEnd) {
                        Text(q, Modifier.padding(vertical=4.dp).clip(RoundedCornerShape(18.dp)).background(Panel).padding(12.dp),
                            color=Color.White, fontSize=15.sp, lineHeight=21.sp)
                    }
                    if(a.isNotBlank()) Text(a, Modifier.padding(vertical=9.dp), color=Color(0xFFF1F3F6), fontSize=16.sp, lineHeight=23.sp)
                }
                if (heard.isNotBlank()) Text(heard, color=Muted, fontSize=14.sp, modifier=Modifier.padding(top=6.dp))
                if (reply.isNotBlank()) Text(reply, color=Color.White, fontSize=17.sp, lineHeight=24.sp, modifier=Modifier.padding(top=6.dp))
                if (heard.isBlank() && reply.isBlank() && transcript.isEmpty()) {
                    Text("What's on your mind?", color=Color.White, fontSize=25.sp, fontWeight=FontWeight.Medium)
                    Text("Ask a question, explore an idea, or control your phone.", color=Muted, fontSize=14.sp, lineHeight=20.sp)
                }
            }
            if(!modelReady) TextButton(onClick=onSetup) { Text("Set up local AI", color=Accent) }
            if(pendingAction != null) {
                Text(pendingAction, color=Color.White)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(onClick=onConfirm) { Text("Confirm") }
                    TextButton(onClick=onReject) { Text("Cancel") }
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Panel).padding(5.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    BasicTextField(value=draft, onValueChange={ draft=it.take(700) },
                        modifier=Modifier.weight(1f).padding(horizontal=12.dp,vertical=10.dp),
                        textStyle=TextStyle(color=Color.White,fontSize=15.sp),
                        cursorBrush=SolidColor(Accent), singleLine=true,
                        decorationBox={ inner -> Box { if(draft.isEmpty()) Text("Ask Vee anything",color=Muted,fontSize=15.sp); inner() } })
                    IconButton(onClick=onTapDots) { Icon(Icons.Rounded.Mic,"Speak",tint=Accent) }
                    IconButton(enabled=draft.isNotBlank(), onClick={ val text=draft; draft=""; onSuggestion(text) }) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(if(draft.isNotBlank()) Accent else Color(0xFF343A44)),contentAlignment=Alignment.Center) {
                            Icon(Icons.Rounded.ArrowUpward,"Send",tint=Ink)
                        }
                    }
                }
            }
        }
    }
}
