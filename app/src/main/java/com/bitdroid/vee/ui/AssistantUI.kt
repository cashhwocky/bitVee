package com.bitdroid.vee.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

/** Vee's states on screen. */
enum class VeeState { IDLE, LISTENING, THINKING, SPEAKING }

private val Violet = Color(0xFF8B6CFF)
private val Pink = Color(0xFFFF6FAE)
private val Teal = Color(0xFF3AD1C0)
private val Lilac = Color(0xFFC3B3FF)
private val Sheet = Color(0xF2161221)

val VeeSuggestions = listOf("Set a timer for 5 minutes", "Flashlight on", "Open Spotify", "What's the weather", "Wake me up at 7 am")

/*
 * Vee: a floating card at the bottom of the screen (the app you're in stays visible, dimmed a
 * little), a soft glowing edge along the bottom, and four colored dots that are her face:
 * they jump with your voice while she listens, ripple while she thinks and wave while she talks.
 */
@Composable
fun AssistantUI(
    state: VeeState,
    heard: String,
    reply: String,
    level: Float,
    onDismiss: () -> Unit,
    onTapDots: () -> Unit,
    onSuggestion: (String) -> Unit,
    pendingAction: String? = null,
    onConfirm: () -> Unit = {},
    onReject: () -> Unit = {},
) {
    var draft by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val noRipple = remember { MutableInteractionSource() }

    Box(Modifier.fillMaxSize()) {
        // dim + tap outside to close
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                .clickable(interactionSource = noRipple, indication = null) { onDismiss() },
        )
        EdgeGlow(state, level, Modifier.align(Alignment.BottomCenter))
        AnimatedVisibility(
            visible = shown,
            enter = slideInVertically(spring(dampingRatio = 0.78f, stiffness = 420f)) { it / 2 } + fadeIn(tween(180)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val shape = RoundedCornerShape(30.dp)
            Column(
                Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 14.dp)
                    .clip(shape).background(Sheet)
                    .border(1.dp, Brush.linearGradient(listOf(Violet.copy(alpha = 0.7f), Pink.copy(alpha = 0.5f), Teal.copy(alpha = 0.5f))), shape)
                    .clickable(interactionSource = noRipple, indication = null) { }
                    .padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clickable(interactionSource = noRipple, indication = null) { onTapDots() }) {
                        VeeDots(state, level)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        when (state) {
                            VeeState.LISTENING -> "Listening…"
                            VeeState.THINKING -> "On it…"
                            VeeState.SPEAKING -> "Vee"
                            VeeState.IDLE -> "Ask a follow-up or tap to talk"
                        },
                        color = Lilac, fontSize = 14.sp, fontWeight = FontWeight.W600,
                    )
                }
                Spacer(Modifier.height(12.dp))
                val main = when {
                    reply.isNotBlank() -> reply
                    heard.isNotBlank() -> heard
                    else -> "Hi! What should I do?"
                }
                if (heard.isNotBlank() && reply.isNotBlank()) {
                    Text(heard, color = Color.White.copy(alpha = 0.55f), fontSize = 15.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(4.dp))
                }
                Text(main, modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), color = Color.White, fontSize = if (main.length > 90) 19.sp else 24.sp,
                    fontWeight = FontWeight.W700, lineHeight = if (main.length > 90) 25.sp else 30.sp)
                if (pendingAction != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(pendingAction, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onConfirm) { Text("Confirm") }
                        Button(onClick = onReject) { Text("Cancel") }
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = draft, onValueChange = { draft = it.take(1000) },
                            label = { Text("Ask Vee") }, modifier = Modifier.weight(1f), singleLine = true)
                        Spacer(Modifier.width(8.dp))
                        Button(enabled = draft.isNotBlank(), onClick = {
                            val text = draft
                            draft = ""
                            onSuggestion(text)
                        }) { Text("Send") }
                    }
                }
                if (state == VeeState.LISTENING && heard.isBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VeeSuggestions.forEach { s ->
                            Text(s, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.W600,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
                                    .clickable { onSuggestion(s) }.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Four dots: violet, pink, teal, lilac. */
@Composable
fun VeeDots(state: VeeState, level: Float) {
    val t = rememberInfiniteTransition(label = "dots")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "ph")
    val lvl by animateFloatAsState(level, spring(dampingRatio = 0.6f, stiffness = 700f), label = "lvl")
    val colors = listOf(Violet, Pink, Teal, Lilac)
    Canvas(Modifier.width(64.dp).height(30.dp)) {
        val dot = 9.dp.toPx()
        val gap = 6.dp.toPx()
        val cy = size.height / 2
        for (i in 0 until 4) {
            val x = i * (dot + gap)
            val wave = sin(2 * PI * (phase - i * 0.18)).toFloat()
            // each dot's height: pills that stretch with your voice / ripple / wave
            val h = when (state) {
                VeeState.LISTENING -> dot + (size.height - dot) * (lvl * (0.55f + 0.45f * ((i % 2) * 0.6f + 0.4f)) + 0.08f * (wave + 1) / 2)
                VeeState.THINKING -> dot
                VeeState.SPEAKING -> dot + (size.height - dot) * 0.55f * ((wave + 1) / 2)
                VeeState.IDLE -> dot
            }.coerceIn(dot, size.height)
            val dy = if (state == VeeState.THINKING) -6.dp.toPx() * ((wave + 1) / 2) else 0f
            drawRoundRect(colors[i], Offset(x, cy - h / 2 + dy), Size(dot, h), CornerRadius(dot / 2, dot / 2))
        }
    }
}

/** A soft glow across the bottom edge of the screen that flows through Vee's colors. */
@Composable
private fun EdgeGlow(state: VeeState, level: Float, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "edge")
    val flow by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "f")
    val breathe by t.animateFloat(0.75f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "b")
    val lvl by animateFloatAsState(level, tween(120), label = "l")
    val strength = when (state) {
        VeeState.LISTENING -> 0.55f + 0.45f * lvl
        VeeState.SPEAKING -> 0.8f * breathe
        VeeState.THINKING -> 0.6f * breathe
        VeeState.IDLE -> 0.35f
    }
    Canvas(modifier.fillMaxWidth().height(70.dp)) {
        val w = size.width
        val x0 = -w + 2f * w * flow
        val brush = Brush.linearGradient(listOf(Violet, Pink, Teal, Lilac, Violet),
            start = Offset(x0, 0f), end = Offset(x0 + w, 0f), tileMode = TileMode.Mirror)
        // stacked translucent bands = a cheap, smooth glow
        val bands = 10
        for (i in 0 until bands) {
            val hh = size.height * (i + 1) / bands
            drawRect(brush, topLeft = Offset(0f, size.height - hh), size = Size(w, hh),
                alpha = strength * 0.06f)
        }
        drawRect(brush, topLeft = Offset(0f, size.height - 3.dp.toPx()), size = Size(w, 3.dp.toPx()), alpha = strength)
    }
}
