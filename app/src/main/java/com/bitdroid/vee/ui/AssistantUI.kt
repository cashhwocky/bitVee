package com.bitdroid.vee.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

/** Vee's states on screen. */
enum class VeeState { IDLE, LISTENING, THINKING, SPEAKING }

private val Violet = Color(0xFF8B6CFF)
private val Pink = Color(0xFFFF6FAE)
private val Teal = Color(0xFF3AD1C0)

@Composable
fun AssistantUI(
    state: VeeState,
    heard: String,
    reply: String,
    amplitude: Float,
    hasBrain: Boolean = false,
    onTap: () -> Unit = {},
    onType: () -> Unit = {},
) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xF2140F22), Color(0xF60A0810)))
        ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(28.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Box(Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTap() }) {
                VeeOrb(state, amplitude)
            }
            Spacer(Modifier.height(30.dp))
            val label = when (state) {
                VeeState.LISTENING -> "Listening…"
                VeeState.THINKING -> if (reply.isBlank()) "Thinking…" else "Vee"
                VeeState.SPEAKING -> "Vee"
                VeeState.IDLE -> "Tap to talk"
            }
            Text(label, color = Color(0xCCFFFFFF), fontSize = 14.sp, fontWeight = FontWeight.W600)
            Spacer(Modifier.height(10.dp))
            if (heard.isNotBlank() && reply.isNotBlank()) {
                Text("“$heard”", color = Color(0x99FFFFFF), fontSize = 15.sp,
                    textAlign = TextAlign.Center, lineHeight = 20.sp)
                Spacer(Modifier.height(10.dp))
            }
            val main = when {
                reply.isNotBlank() -> reply
                heard.isNotBlank() -> "“$heard”"
                else -> if (hasBrain) "Ask me anything, or tell me what to do." else "Hold the power button anytime to summon me."
            }
            Text(main, color = Color.White, fontSize = if (main.length > 140) 18.sp else 22.sp,
                fontWeight = FontWeight.W700, textAlign = TextAlign.Center, lineHeight = 27.sp)
            Spacer(Modifier.height(28.dp))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Color(0x22FFFFFF))
                    .clickable { onType() }.padding(horizontal = 18.dp, vertical = 10.dp),
            ) { Text("⌨  Type instead", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.W600) }
        }
    }
}

@Composable
private fun VeeOrb(state: VeeState, amplitude: Float) {
    val t = rememberInfiniteTransition(label = "orb")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val breathe by t.animateFloat(0.96f, 1.04f,
        infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "s")

    Canvas(Modifier.size(240.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val base = size.minDimension * 0.28f
        val amp = when (state) {
            VeeState.LISTENING -> 0.10f + amplitude * 0.5f
            VeeState.SPEAKING -> 0.14f + 0.08f * sin(pulse * 6.28f * 2)
            VeeState.THINKING -> 0.06f
            VeeState.IDLE -> 0.02f
        }
        val r = base * breathe * (1f + amp)

        // outward ripple when listening/speaking
        if (state == VeeState.LISTENING || state == VeeState.SPEAKING) {
            val rr = r * (1f + pulse * 1.6f)
            drawCircle(Pink.copy(alpha = (1f - pulse) * 0.5f), rr, c, style = Stroke(width = 6f))
        }
        // soft glow
        drawCircle(Brush.radialGradient(listOf(Violet.copy(alpha = 0.55f), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
        // core gradient orb
        drawCircle(Brush.sweepGradient(listOf(Violet, Pink, Teal, Violet), c), r, c)
        drawCircle(Color(0xFF140F22), r * 0.62f, c)
        // inner pip rotating
        val pipR = r * 0.42f
        val px = c.x + pipR * kotlin.math.cos(Math.toRadians(spin.toDouble())).toFloat()
        val py = c.y + pipR * kotlin.math.sin(Math.toRadians(spin.toDouble())).toFloat()
        drawCircle(Teal, r * 0.10f, Offset(px, py))
        // little cat ears so it reads as Vee
        val ear = r * 0.5f
        drawPath(androidx.compose.ui.graphics.Path().apply {
            moveTo(c.x - r * 0.55f, c.y - r * 0.72f); lineTo(c.x - r * 0.30f, c.y - r * 1.15f)
            lineTo(c.x - r * 0.05f, c.y - r * 0.80f); close()
        }, Violet)
        drawPath(androidx.compose.ui.graphics.Path().apply {
            moveTo(c.x + r * 0.55f, c.y - r * 0.72f); lineTo(c.x + r * 0.30f, c.y - r * 1.15f)
            lineTo(c.x + r * 0.05f, c.y - r * 0.80f); close()
        }, Violet)
    }
}
