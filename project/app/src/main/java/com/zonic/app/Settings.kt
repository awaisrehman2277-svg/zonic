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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.sin

object BgStore {
    private fun prefs(c: Context) = c.getSharedPreferences("zonic", Context.MODE_PRIVATE)

    private fun dir(c: Context): File {
        val d = File(c.filesDir, "photos")
        if (!d.exists()) d.mkdirs()
        val old = File(c.filesDir, "home_bg.jpg")
        if (old.exists()) {
            try {
                old.copyTo(File(d, "p_0000.jpg"), overwrite = true)
                old.delete()
            } catch (e: Exception) {
            }
        }
        return d
    }

    fun list(c: Context): List<String> =
        dir(c).listFiles()?.filter { it.name.endsWith(".jpg") }?.map { it.name }?.sorted() ?: emptyList()

    fun current(c: Context): String? {
        val l = list(c)
        val n = prefs(c).getString("bg_current", "") ?: ""
        return if (l.contains(n)) n else l.lastOrNull()
    }

    fun setCurrent(c: Context, name: String) {
        prefs(c).edit().putString("bg_current", name).apply()
    }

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
            val name = "p_" + System.currentTimeMillis() + ".jpg"
            File(dir(c), name).outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            setCurrent(c, name)
            return true
        } catch (t: Throwable) {
            return false
        }
    }

    private fun decode(f: File, sample: Int): ImageBitmap? {
        if (!f.exists()) return null
        return try {
            val o = BitmapFactory.Options()
            o.inSampleSize = sample
            BitmapFactory.decodeFile(f.path, o)?.asImageBitmap()
        } catch (t: Throwable) {
            null
        }
    }

    fun load(c: Context): ImageBitmap? {
        val n = current(c) ?: return null
        return decode(File(dir(c), n), 1)
    }

    fun thumb(c: Context, name: String): ImageBitmap? = decode(File(dir(c), name), 4)

    fun delete(c: Context, name: String) {
        File(dir(c), name).delete()
    }

    fun deleteAll(c: Context) {
        dir(c).listFiles()?.forEach { it.delete() }
    }
}

@Composable
private fun PhotoThumb(name: String, selected: Boolean, onSelect: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val bmp = remember(name) { BgStore.thumb(ctx, name) }
    Box(
        Modifier
            .padding(end = 10.dp)
            .size(width = 90.dp, height = 120.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(
                if (selected) 3.dp else 0.dp,
                if (selected) Acc else Color.Transparent,
                RoundedCornerShape(16.dp)
            )
            .background(Color(0xFF0B0720))
            .clickable { onSelect() }
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Text(
            "✕",
            color = Color.White,
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .background(Color(0x99000000), CircleShape)
                .clickable { onDelete() }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
        if (selected) {
            Text(
                "✓ Home",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(Color(0x99000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zonic", Context.MODE_PRIVATE) }
    var photos by remember { mutableStateOf(BgStore.list(ctx)) }
    var cur by remember { mutableStateOf(BgStore.current(ctx)) }
    var fx by remember { mutableStateOf(prefs.getInt("fx", 1)) }
    var zoom by remember { mutableStateOf(prefs.getBoolean("zoom", true)) }
    var confirmAll by remember { mutableStateOf(false) }
    var time by remember { mutableStateOf(0f) }

    fun refresh() {
        photos = BgStore.list(ctx)
        cur = BgStore.current(ctx)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && BgStore.save(ctx, uri)) refresh()
    }

    LaunchedEffect(fx, zoom) {
        if (fx != 0 || zoom) {
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { time = (it - start) / 1_000_000_000f }
            }
        }
    }

    val preview = remember(cur) { cur?.let { BgStore.thumb(ctx, it) } }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            "Settings",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Ink,
            modifier = Modifier.padding(end = 60.dp)
        )
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(
                "Home ki tasveerein",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Ink,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
            )
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Box(
                    Modifier
                        .padding(end = 10.dp)
                        .size(width = 90.dp, height = 120.dp)
                        .shadow(4.dp, RoundedCornerShape(16.dp))
                        .background(Card, RoundedCornerShape(16.dp))
                        .clickable { picker.launch("image/*") },
                    contentAlignment = Alignment.Center
                ) {
                    Text("➕\nNayi photo", color = Acc, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                photos.forEach { name ->
                    PhotoThumb(
                        name = name,
                        selected = name == cur,
                        onSelect = {
                            BgStore.setCurrent(ctx, name)
                            refresh()
                        },
                        onDelete = {
                            BgStore.delete(ctx, name)
                            refresh()
                        }
                    )
                }
            }
            Text(
                if (photos.isEmpty()) "Abhi koi tasveer nahi. ➕ se Gallery se chuno."
                else "Tasveer par tap karke Home par lagao. ✕ se ek tasveer mitao. " + photos.size + " tasveerein save hain.",
                color = Sub,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
            if (photos.isNotEmpty()) {
                Text(
                    if (confirmAll) "Pakka? Sab mitane ke liye dobara dabao" else "Sab tasveerein mita do",
                    color = Color(0xFFB0213F),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clickable {
                            if (confirmAll) {
                                BgStore.deleteAll(ctx)
                                confirmAll = false
                                refresh()
                            } else {
                                confirmAll = true
                            }
                        }
                        .padding(vertical = 8.dp)
                )
            }

            Text(
                "Effect",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Ink,
                modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF0B0720))
            ) {
                if (preview != null) {
                    Image(
                        bitmap = preview,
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
                                }
                            }
                    )
                }
                Canvas(Modifier.fillMaxSize()) {
                    if (fx != 0) drawFx(fx, time)
                }
                Text(
                    "Preview",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .background(Color(0x99000000), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            FX_NAMES.forEachIndexed { i, n ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .shadow(4.dp, RoundedCornerShape(20.dp))
                        .background(if (fx == i) Acc else Card, RoundedCornerShape(20.dp))
                        .clickable {
                            fx = i
                            prefs.edit().putInt("fx", i).apply()
                        }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        n,
                        modifier = Modifier.weight(1f),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (fx == i) Color.White else Ink
                    )
                    if (fx == i) Text("✓", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 24.dp)
                    .shadow(6.dp, RoundedCornerShape(26.dp))
                    .background(Card, RoundedCornerShape(26.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Halki zoom", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("Tasveer dheere dheere paas aur door hoti hai", fontSize = 13.sp, color = Sub)
                }
                Switch(
                    checked = zoom,
                    onCheckedChange = {
                        zoom = it
                        prefs.edit().putBoolean("zoom", it).apply()
                    }
                )
            }
        }
    }
}
