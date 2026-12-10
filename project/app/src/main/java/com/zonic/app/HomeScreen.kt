package com.zonic.app

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val hasKey = Store.getKey(ctx).isNotBlank()
    val day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("ZONIC", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Spacer(Modifier.height(12.dp))
        if (!hasKey) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Card)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Gemini key lagao", fontWeight = FontWeight.Bold, color = Ink, fontSize = 14.sp)
                    Text("Chat screen mein key daalo", fontSize = 13.sp, color = Sub)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
        Text("Salaam,", fontSize = 18.sp, color = Sub, fontWeight = FontWeight.Bold)
        Text("dost", fontSize = 34.sp, color = Ink, fontWeight = FontWeight.ExtraBold)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Orb() }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Trading", Modifier.weight(1f))
            Pill("Notes", Modifier.weight(1f))
            Pill("Agents", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Aaj", day, "Is mahine", Modifier.weight(1f))
            Tile("Mic", "On", "Sun rahi hoon", Modifier.weight(1f))
            Tile("Market", "Chart", "Orders nahi", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun Orb() {
    val t = rememberInfiniteTransition(label = "orb")
    val spin by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(30000, easing = LinearEasing)),
        label = "spin"
    )
    val pulse by t.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val flow by t.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing)),
        label = "flow"
    )
    Canvas(Modifier.size(260.dp)) {
        val c = center
        val r = size.minDimension / 2f

        drawCircle(
            brush = Brush.radialGradient(listOf(Pink.copy(alpha = 0.5f), Color.Transparent), center = c, radius = r),
            radius = r * pulse,
            center = c
        )

        drawCircle(
            color = Pink.copy(alpha = 0.5f),
            radius = r * 0.97f,
            center = c,
            style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 12f), 0f))
        )

        for (i in 0 until 90) {
            val a = Math.toRadians((i * 4f + spin).toDouble()).toFloat()
            val inner = r * 0.80f
            val outer = if (i % 2 == 0) r * 0.90f else r * 0.86f
            drawLine(
                color = Pink.copy(alpha = 0.85f),
                start = Offset(c.x + cos(a) * inner, c.y + sin(a) * inner),
                end = Offset(c.x + cos(a) * outer, c.y + sin(a) * outer),
                strokeWidth = 2.5f
            )
        }

        drawCircle(
            brush = Brush.sweepGradient(listOf(Pink, Color(0xFFFFB3C4), Pink, Color(0xFFFF9DB5), Pink), center = c),
            radius = r * 0.73f,
            center = c,
            style = Stroke(width = 12f)
        )
        drawCircle(color = Color(0xFF1A1020), radius = r * 0.68f, center = c)

        val n = 24
        val pts = List(n) { i ->
            val dir = if (i % 2 == 0) 1f else -1f
            val a = i * 2.3999631f + flow * dir * (0.5f + (i % 5) * 0.15f)
            val base = (0.12f + 0.78f * (((i * 37) % 100) / 100f)) * r * 0.62f
            val rad = base * (1f + 0.08f * sin(flow * 2f + i))
            Offset(c.x + cos(a) * rad, c.y + sin(a) * rad)
        }
        val gold = Color(0xFFFFC857)
        val maxD = r * 0.30f
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val dx = pts[i].x - pts[j].x
                val dy = pts[i].y - pts[j].y
                val d = sqrt(dx * dx + dy * dy)
                if (d < maxD) {
                    drawLine(
                        color = gold.copy(alpha = 0.55f * (1f - d / maxD)),
                        start = pts[i],
                        end = pts[j],
                        strokeWidth = 1.5f
                    )
                }
            }
        }
        for (p in pts) {
            drawCircle(color = gold, radius = 3.5f, center = p)
        }
    }
}

@Composable
fun Pill(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .shadow(6.dp, RoundedCornerShape(26.dp))
            .background(Card, RoundedCornerShape(26.dp))
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
    }
}

@Composable
fun Tile(title: String, big: String, small: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .shadow(6.dp, RoundedCornerShape(30.dp))
            .background(Card, RoundedCornerShape(30.dp))
            .padding(14.dp)
    ) {
        Text(title, color = Sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(big, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text(small, color = Sub, fontSize = 12.sp)
    }
}
