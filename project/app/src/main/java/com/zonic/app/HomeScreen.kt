package com.zonic.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object BgStore {
    private fun file(c: Context) = File(c.filesDir, "home_bg.jpg")

    fun save(c: Context, uri: Uri): Boolean {
        try {
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            c.contentResolver.openInputStream(uri).use { s ->
                if (s != null) BitmapFactory.decodeStream(s, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800) sample *= 2
            val opts = BitmapFactory.Options()
            opts.inSampleSize = sample
            val bmp = c.contentResolver.openInputStream(uri).use { s ->
                if (s != null) BitmapFactory.decodeStream(s, null, opts) else null
            }
            if (bmp == null) return false
            file(c).outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            return true
        } catch (t: Throwable) {
            return false
        }
    }

    fun load(c: Context): ImageBitmap? {
        val f = file(c)
        if (!f.exists()) return null
        return try {
            BitmapFactory.decodeFile(f.path)?.asImageBitmap()
        } catch (t: Throwable) {
            null
        }
    }
}

private val FX_NAMES = listOf("Band", "Sitare", "Dil", "Roshni", "Phool", "Aurora")

private fun frac(i: Int, m: Int, k: Int): Float = ((i * m) % k) / k.toFloat()

private fun DrawScope.heart(cx: Float, cy: Float, s: Float, color: Color) {
    val p = Path()
    p.moveTo(cx, cy + s * 0.35f)
    p.cubicTo(cx - s, cy - s * 0.3f, cx - s * 0.5f, cy - s, cx, cy - s * 0.4f)
    p.cubicTo(cx + s * 0.5f, cy - s, cx + s, cy - s * 0.3f, cx, cy + s * 0.35f)
    p.close()
    drawPath(p, color)
}

private fun DrawScope.drawFx(fx: Int, t: Float) {
    val w = size.width
    val h = size.height
    val d = density
    val pi = PI.toFloat()
    when (fx) {
        1 -> {
            for (i in 0 until 42) {
                val x = w * frac(i, 97, 100)
                val y = h * frac(i, 57, 100)
                val a = 0.25f + 0.75f * abs(sin(t * 1.4f + i * 1.7f))
                val r = (1.5f + 2.5f * a) * d
                val col = if (i % 3 == 0) Color(0xFFFFE9A8) else Color.White
                drawCircle(col.copy(alpha = a), radius = r, center = Offset(x, y))
                if (i % 4 == 0) {
                    val l = 7f * d * a
                    drawLine(col.copy(alpha = a * 0.8f), Offset(x - l, y), Offset(x + l, y), strokeWidth = 1.5f)
                    drawLine(col.copy(alpha = a * 0.8f), Offset(x, y - l), Offset(x, y + l), strokeWidth = 1.5f)
                }
            }
        }
        2 -> {
            for (i in 0 until 14) {
                val period = 8f + (i % 4) * 2f
                val ph = (t / period + i * 0.173f) % 1f
                val x = w * (0.08f + 0.84f * frac(i, 61, 100)) + sin(t * 0.9f + i) * w * 0.03f
                val y = h * (1.05f - 1.15f * ph)
                val s = (7f + (i % 3) * 4f) * d
                val al = sin(ph * pi).coerceIn(0f, 1f) * 0.85f
                val col = if (i % 2 == 0) Color(0xFFFF6F9E) else Color(0xFFFFB3D1)
                heart(x, y, s, col.copy(alpha = al))
            }
        }
        3 -> {
            for (i in 0 until 16) {
                val period = 14f + (i % 5) * 3f
                val ph = (t / period + i * 0.211f) % 1f
                val x = w * frac(i, 43, 100) + sin(t * 0.4f + i) * w * 0.06f
                val y = h * (1.1f - 1.2f * ph)
                val r = (14f + (i % 4) * 9f) * d
                val col = when (i % 3) {
                    0 -> Color(0xFFFFB3E6)
                    1 -> Color(0xFFB69CFF)
                    else -> Color.White
                }
                drawCircle(col.copy(alpha = 0.10f + 0.14f * sin(ph * pi)), radius = r, center = Offset(x, y))
            }
        }
        4 -> {
            for (i in 0 until 22) {
                val period = 9f + (i % 5) * 2f
                val ph = (t / period + i * 0.137f) % 1f
                val x = w * frac(i, 37, 100) + sin(t * 1.1f + i) * w * 0.05f
                val y = -20f * d + (h + 40f * d) * ph
                val s = (5f + (i % 3) * 2f) * d
                rotate(degrees = t * 60f + i * 40f, pivot = Offset(x, y)) {
                    drawOval(
                        Color(0xFFFFC2D9).copy(alpha = 0.85f),
                        topLeft = Offset(x - s, y - s * 0.5f),
                        size = Size(s * 2f, s)
                    )
                }
            }
        }
        5 -> {
            val cols = listOf(Color(0xFF8B5CF6), Color(0xFF22D3EE), Color(0xFFEC4899))
            for (k in 0 until 3) {
                val cx = w * (0.5f + 0.4f * sin(t * 0.25f + k * 2.1f))
                val cy = h * (0.35f + 0.25f * cos(t * 0.2f + k * 1.7f))
                val rad = w * 0.7f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(cols[k].copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = rad
                    ),
                    radius = rad,
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zonic", Context.MODE_PRIVATE) }
    var bg by remember { mutableStateOf(BgStore.load(ctx)) }
    var fx by remember { mutableStateOf(prefs.getInt("fx", 1)) }
    var zoom by remember { mutableStateOf(prefs.getBoolean("zoom", true)) }
    var panel by remember { mutableStateOf(false) }
    var time by remember { mutableStateOf(0f) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && BgStore.save(ctx, uri)) {
            bg = BgStore.load(ctx)
        }
    }
    val hasKey = Store.getKey(ctx).isNotBlank()
    val cal = Calendar.getInstance()
    val day = cal.get(Calendar.DAY_OF_MONTH).toString()
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val greet = if (hour < 12) "Subah bakhair," else if (hour < 17) "Salaam," else "Shaam bakhair,"
    val img = bg
    val onPhoto = img != null
    val tc = if (onPhoto) Color.White else Ink
    val sc = if (onPhoto) Color(0xFFE6DEFF) else Sub

    LaunchedEffect(onPhoto, fx, zoom) {
        if (onPhoto && (fx != 0 || zoom)) {
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { time = (it - start) / 1_000_000_000f }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (zoom) {
                            val s = 1.06f + 0.035f * sin(time * 0.5f)
                            scaleX = s
                            scaleY = s
                            translationX = sin(time * 0.3f) * 14f
                        }
                    }
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x66000000),
                            0.30f to Color.Transparent,
                            0.60f to Color.Transparent,
                            1f to Color(0xEE0B0720)
                        )
                    )
            )
            Canvas(Modifier.fillMaxSize()) {
                if (fx != 0) drawFx(fx, time)
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(end = 60.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Zonic",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tc,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (onPhoto) "Photo badlo" else "Photo lagao",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (onPhoto) Color.White else Acc,
                    modifier = Modifier
                        .background(
                            if (onPhoto) Color(0x66000000) else Card,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { picker.launch("image/*") }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(greet, fontSize = 18.sp, color = sc, fontWeight = FontWeight.Bold)
            Text("Awais", fontSize = 36.sp, color = tc, fontWeight = FontWeight.ExtraBold)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!onPhoto) {
                    Column(
                        Modifier
                            .align(Alignment.Center)
                            .background(Card, RoundedCornerShape(30.dp))
                            .clickable { picker.launch("image/*") }
                            .padding(horizontal = 28.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🖼️", fontSize = 40.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Apni pasand ki tasveer lagao",
                            color = Ink,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Yahan tap karke Gallery se chuno", color = Sub, fontSize = 13.sp)
                    }
                } else {
                    Text(
                        if (hasKey) "Sun rahi hoon..." else "Chat mein Gemini key daalo",
                        color = tc,
                        fontSize = 16.sp,
                        modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 12.dp)
                    )
                    if (panel) {
                        Column(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(bottom = 52.dp)
                                .width(170.dp)
                                .background(Color(0xDD0B0720), RoundedCornerShape(22.dp))
                                .padding(8.dp)
                        ) {
                            FX_NAMES.forEachIndexed { i, n ->
                                Text(
                                    (if (fx == i) "✓  " else "    ") + n,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            fx = i
                                            prefs.edit().putInt("fx", i).apply()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                            Text(
                                (if (zoom) "✓  " else "    ") + "Halki zoom",
                                color = Color(0xFFFFE9A8),
                                fontSize = 15.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        zoom = !zoom
                                        prefs.edit().putBoolean("zoom", zoom).apply()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                    Text(
                        "✨ Effect",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 6.dp)
                            .background(Color(0x99000000), RoundedCornerShape(20.dp))
                            .clickable { panel = !panel }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Trading", onPhoto, Modifier.weight(1f))
                Pill("Notes", onPhoto, Modifier.weight(1f))
                Pill("Agents", onPhoto, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile("Aaj", day, "Is mahine", onPhoto, Modifier.weight(1f))
                Tile("Mic", "On", "Sun rahi hoon", onPhoto, Modifier.weight(1f))
                Tile("Market", "Chart", "Orders nahi", onPhoto, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun Pill(label: String, dark: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier
            .then(if (dark) Modifier else Modifier.shadow(6.dp, shape))
            .background(if (dark) Color(0x990B0720) else Card, shape)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (dark) Color.White else Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
    }
}

@Composable
fun Tile(title: String, big: String, small: String, dark: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(30.dp)
    Column(
        modifier
            .then(if (dark) Modifier else Modifier.shadow(6.dp, shape))
            .background(if (dark) Color(0x990B0720) else Card, shape)
            .padding(14.dp)
    ) {
        Text(title, color = if (dark) Color(0xFFC9BDF5) else Sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(big, color = if (dark) Color.White else Ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text(small, color = if (dark) Color(0xFFC9BDF5) else Sub, fontSize = 12.sp)
    }
}
