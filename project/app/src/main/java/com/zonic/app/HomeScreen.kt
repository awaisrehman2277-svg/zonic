package com.zonic.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Avatar() }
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
fun Avatar() {
    val ctx = LocalContext.current
    val resId = remember { ctx.resources.getIdentifier("zonic_girl", "drawable", ctx.packageName) }
    var time by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { time = (it - start) / 1_000_000_000f }
        }
    }
    Box(
        Modifier
            .size(260.dp)
            .graphicsLayer {
                val s = 1f + 0.025f * sin(time * 2f)
                scaleX = s
                scaleY = s
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension / 2f
            val t = time
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Pink.copy(alpha = 0.45f + 0.15f * sin(t * 2f)), Color.Transparent),
                    center = c,
                    radius = r
                ),
                radius = r,
                center = c
            )
            drawCircle(
                color = Pink.copy(alpha = 0.7f),
                radius = r * 0.82f,
                center = c,
                style = Stroke(width = 5f)
            )
            drawCircle(
                color = Pink.copy(alpha = 0.5f),
                radius = r * 0.93f,
                center = c,
                style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 14f), t * 40f))
            )
            for (i in 0 until 12) {
                val dir = if (i % 2 == 0) 1f else -1f
                val a = i * 0.5236f + t * 0.3f * dir
                val rad = r * (0.88f + 0.08f * sin(t * 1.5f + i))
                val al = 0.35f + 0.65f * abs(sin(t * 2f + i))
                drawCircle(
                    color = Color(0xFFFFE08A).copy(alpha = al),
                    radius = 3f + 2f * al,
                    center = Offset(c.x + cos(a) * rad, c.y + sin(a) * rad)
                )
            }
        }
        if (resId != 0) {
            Image(
                painter = painterResource(resId),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(205.dp).clip(CircleShape)
            )
        } else {
            Canvas(Modifier.size(205.dp)) { drawGirl(time) }
        }
    }
}

private fun DrawScope.drawGirl(time: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val skin = Color(0xFFFFDCC8)
    val hair = Color(0xFF4A2A1E)
    val disc = Path().apply { addOval(Rect(0f, 0f, w, h)) }
    clipPath(disc) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1B1B4B), Color(0xFF6A46B5))))
        for (i in 0 until 9) {
            val sx = w * (((i * 53) % 100) / 100f)
            val sy = h * (((i * 29) % 45) / 100f)
            val a = 0.35f + 0.65f * abs(sin(time * 1.8f + i))
            drawCircle(Color.White.copy(alpha = a), radius = 2.2f, center = Offset(sx, sy))
        }
        translate(left = 0f, top = sin(time * 2f) * h * 0.006f) {
            drawOval(hair, topLeft = Offset(cx - w * 0.36f, h * 0.14f), size = Size(w * 0.72f, h * 0.80f))
            drawOval(Color(0xFF3B6FE8), topLeft = Offset(cx - w * 0.46f, h * 0.80f), size = Size(w * 0.92f, h * 0.5f))
            drawOval(skin, topLeft = Offset(cx - w * 0.07f, h * 0.66f), size = Size(w * 0.14f, h * 0.18f))
            drawOval(skin, topLeft = Offset(cx - w * 0.25f, h * 0.25f), size = Size(w * 0.5f, h * 0.5f))

            val bangs = Path().apply {
                moveTo(cx - w * 0.27f, h * 0.46f)
                cubicTo(cx - w * 0.30f, h * 0.14f, cx + w * 0.30f, h * 0.14f, cx + w * 0.27f, h * 0.46f)
                quadraticBezierTo(cx + w * 0.14f, h * 0.34f, cx + w * 0.05f, h * 0.41f)
                quadraticBezierTo(cx - w * 0.02f, h * 0.30f, cx - w * 0.10f, h * 0.39f)
                quadraticBezierTo(cx - w * 0.20f, h * 0.31f, cx - w * 0.27f, h * 0.46f)
                close()
            }
            drawPath(bangs, hair)
            drawOval(hair, topLeft = Offset(cx - w * 0.31f, h * 0.34f), size = Size(w * 0.10f, h * 0.40f))
            drawOval(hair, topLeft = Offset(cx + w * 0.21f, h * 0.34f), size = Size(w * 0.10f, h * 0.40f))

            val ph = time % 4f
            val open = if (ph > 3.85f) 0.12f else 1f
            val eyeW = w * 0.10f
            val eyeH = h * 0.105f * open
            for (side in listOf(-1f, 1f)) {
                val ex = cx + side * w * 0.125f
                val ey = h * 0.545f
                drawOval(
                    Color(0xFF2B1B3A),
                    topLeft = Offset(ex - eyeW / 2f, ey - eyeH / 2f),
                    size = Size(eyeW, eyeH)
                )
                if (open > 0.5f) {
                    drawCircle(Color.White, radius = w * 0.016f, center = Offset(ex - eyeW * 0.15f, ey - eyeH * 0.22f))
                    drawCircle(
                        Color.White.copy(alpha = 0.8f),
                        radius = w * 0.008f,
                        center = Offset(ex + eyeW * 0.18f, ey + eyeH * 0.2f)
                    )
                }
                drawOval(
                    Color(0xFFFF7F9C).copy(alpha = 0.4f),
                    topLeft = Offset(cx + side * w * 0.17f - w * 0.04f, h * 0.60f),
                    size = Size(w * 0.08f, h * 0.04f)
                )
            }

            drawArc(
                color = Color(0xFFD9506A),
                startAngle = 25f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.06f, h * 0.625f),
                size = Size(w * 0.12f, h * 0.06f),
                style = Stroke(width = w * 0.012f, cap = StrokeCap.Round)
            )

            val bx = cx + w * 0.20f
            val by = h * 0.22f
            val bow = Path().apply {
                moveTo(bx, by)
                lineTo(bx - w * 0.09f, by - w * 0.05f)
                lineTo(bx - w * 0.09f, by + w * 0.05f)
                close()
                moveTo(bx, by)
                lineTo(bx + w * 0.09f, by - w * 0.05f)
                lineTo(bx + w * 0.09f, by + w * 0.05f)
                close()
            }
            drawPath(bow, Pink)
            drawCircle(Color(0xFFFF9DB5), radius = w * 0.022f, center = Offset(bx, by))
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
