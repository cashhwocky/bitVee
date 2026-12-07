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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.text.style.TextOverflow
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
val Ink = Color(0xFF181818)
val Panel = Color(0xFF292929)
val Accent = Color(0xFFF2F2F2)
val Muted = Color(0xFFAAAAAA)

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
    onNewChat: () -> Unit = {}, onSettings: () -> Unit = {},
) {
    var draft by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    LaunchedEffect(heard, reply, transcript.size) { scroll.scrollTo(scroll.maxValue) }
    val status = when(state) {
        VeeState.IDLE -> "Ready"
        VeeState.LISTENING -> "Listening"
        VeeState.THINKING -> "Thinking"
        VeeState.SPEAKING -> "Speaking"
    }
    Box(Modifier.fillMaxSize().background(if(fullScreen) Ink else Color.Black.copy(alpha=.18f))) {
        if (!fullScreen) {
            Box(Modifier.fillMaxSize().clickable { onDismiss() })
            Column(Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding()
                .padding(horizontal=20.dp,vertical=12.dp).widthIn(max=420.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                VeeOrb(state,level,Modifier.size(120.dp).clickable { onTapDots() })
                val caption = when {
                    reply.isNotBlank() -> reply
                    heard.isNotBlank() -> heard
                    state == VeeState.THINKING -> "Thinking…"
                    else -> ""
                }
                if(caption.isNotBlank()) Text(caption,modifier=Modifier.clip(RoundedCornerShape(18.dp))
                    .background(Ink.copy(alpha=.94f)).padding(horizontal=14.dp,vertical=9.dp),
                    color=Color.White,fontSize=14.sp,maxLines=4,overflow=TextOverflow.Ellipsis)
                if(!modelReady) TextButton(onClick=onSetup) { Text("Set up AI",color=Color.White) }
                if(pendingAction != null) {
                    Row(Modifier.clip(RoundedCornerShape(24.dp)).background(Ink).padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(pendingAction,color=Color.White,modifier=Modifier.weight(1f),fontSize=13.sp)
                        TextButton(onClick=onReject) { Text("Cancel") }
                        Button(onClick=onConfirm) { Text("Confirm") }
                    }
                } else {
                    Composer(draft,{draft=it},onTapDots,{
                        val text=draft.trim(); draft=""; if(text.isNotEmpty()) onSuggestion(text)
                    },compact=true)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick=onNewChat) { Icon(Icons.Rounded.Add,"New chat",tint=Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text("Vee",color=Color.White,fontSize=19.sp,fontWeight=FontWeight.SemiBold)
                        Text(if(modelReady) "On-device" else "Setup required",color=Muted,fontSize=11.sp)
                    }
                    IconButton(onClick=onSettings) { Icon(Icons.Rounded.Settings,"Settings",tint=Color.White) }
                }
                if(transcript.isEmpty() && heard.isBlank() && reply.isBlank()) {
                    Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.padding(24.dp)) {
                            Text("What can I help with?",color=Color.White,fontSize=27.sp,fontWeight=FontWeight.Medium)
                            Spacer(Modifier.height(12.dp))
                            Text("Ask Vee anything.",color=Muted,fontSize=15.sp)
                        }
                    }
                } else {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal=18.dp,vertical=12.dp)) {
                        transcript.forEach { (q,a) -> MessagePair(q,a) }
                        if(heard.isNotBlank() || reply.isNotBlank()) MessagePair(heard,reply)
                        if(state==VeeState.THINKING && reply.isBlank()) Text("Thinking…",color=Muted,fontSize=14.sp)
                    }
                }
                if(state==VeeState.LISTENING || state==VeeState.SPEAKING) Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) {
                    VeeOrb(state,level,Modifier.size(54.dp).clickable { onTapDots() })
                    Text(status,color=Muted,fontSize=13.sp)
                }
                if(!modelReady) TextButton(onClick=onSetup) { Text("Set up local AI") }
                if(pendingAction!=null) Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(pendingAction,color=Color.White,modifier=Modifier.weight(1f))
                    TextButton(onClick=onReject){Text("Cancel")}
                    Button(onClick=onConfirm){Text("Confirm")}
                } else Box(Modifier.padding(horizontal=12.dp,vertical=8.dp)) {
                    Composer(draft,{draft=it},onTapDots,{
                        val text=draft.trim(); draft=""; if(text.isNotEmpty()) onSuggestion(text)
                    },compact=false)
                }
            }
        }
    }
}

@Composable
private fun MessagePair(question: String, answer: String) {
    if(question.isNotBlank()) Box(Modifier.fillMaxWidth().padding(vertical=10.dp),contentAlignment=Alignment.CenterEnd) {
        Text(question,Modifier.widthIn(max=310.dp).clip(RoundedCornerShape(22.dp)).background(Panel).padding(horizontal=16.dp,vertical=12.dp),
            color=Color.White,fontSize=16.sp,lineHeight=23.sp)
    }
    if(answer.isNotBlank()) Text(answer,Modifier.fillMaxWidth().padding(top=5.dp,bottom=18.dp),color=Color(0xFFF1F1F1),fontSize=16.sp,lineHeight=25.sp)
}

@Composable
private fun Composer(draft:String,onDraft:(String)->Unit,onMic:()->Unit,onSend:()->Unit,compact:Boolean) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Panel).padding(horizontal=6.dp,vertical=3.dp),
        verticalAlignment=Alignment.CenterVertically) {
        BasicTextField(value=draft,onValueChange={onDraft(it.take(700))},
            modifier=Modifier.weight(1f).padding(horizontal=12.dp,vertical=12.dp),
            textStyle=TextStyle(color=Color.White,fontSize=16.sp),cursorBrush=SolidColor(Color.White),
            singleLine=compact,maxLines=if(compact) 1 else 4,
            decorationBox={inner->Box{if(draft.isEmpty()) Text(if(compact) "Ask Vee" else "Message Vee",color=Muted,fontSize=16.sp); inner()}})
        IconButton(onClick=onMic) { Icon(Icons.Rounded.Mic,"Speak",tint=Color.White) }
        if(draft.isNotBlank()) IconButton(onClick=onSend) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White),contentAlignment=Alignment.Center) {
                Icon(Icons.Rounded.ArrowUpward,"Send",tint=Ink)
            }
        }
    }
}
