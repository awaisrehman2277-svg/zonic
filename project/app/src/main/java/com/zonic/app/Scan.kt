package com.zonic.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private fun loadImage(c: Context, uri: Uri): Bitmap? {
    try {
        val b = BitmapFactory.Options()
        b.inJustDecodeBounds = true
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
        var s = 1
        while (b.outWidth / s > 1600 || b.outHeight / s > 1600) s *= 2
        val o = BitmapFactory.Options()
        o.inSampleSize = s
        var bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) } ?: return null
        val rot = c.contentResolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (rot != 0f) {
            val m = Matrix()
            m.postRotate(rot)
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        return bmp
    } catch (e: Throwable) {
        return null
    }
}

fun askVision(key: String, jpeg: ByteArray, q: String): String {
    val prompt = (if (q.isBlank()) "Is tasveer mein jo kuch hai wo saaf aur mukhtasir batao (4 se 6 chhote jumle). Agar kuch likha hua hai to usay padh kar batao." else q) + " Jawab Roman Urdu mein do."
    val parts = JSONArray()
        .put(JSONObject().put("text", prompt))
        .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))))
    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", Persona.PROMPT))))
        .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
    var last = 0
    for (attempt in 0 until 3) {
        for (model in listOf("gemini-flash-latest", "gemini-flash-lite-latest")) {
            var conn: HttpURLConnection? = null
            try {
                conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", key)
                conn.connectTimeout = 15000
                conn.readTimeout = 60000
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                if (code in 200..299) {
                    val ps = JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                    val sb = StringBuilder()
                    for (i in 0 until ps.length()) sb.append(ps.getJSONObject(i).optString("text"))
                    val out = sb.toString().trim()
                    return if (out.isEmpty()) "(Khaali jawab aaya, dobara koshish karein)" else out
                }
                last = code
                if (code == 401 || code == 403) throw Exception("Key galat ya band lagti hai. Chat mein Key badlo dabao. (code $code)")
                if (code == 400) throw Exception("Tasveer ya request galat lagti hai (code 400).")
            } finally {
                conn?.disconnect()
            }
        }
        if (attempt < 2) Thread.sleep(1500L * (attempt + 1))
    }
    throw Exception(
        when (last) {
            429 -> "Free limit khatam. Thori der baad try karein."
            else -> "Gemini abhi masroof hai. Dobara try karein. (code $last)"
        }
    )
}

@Composable
fun ScanScreen() {
    val ctx = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var result by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Uri?>(null) }
    val key = Store.getKey(ctx)

    fun process(uri: Uri, del: Boolean) {
        if (key.isBlank()) {
            err = "Pehle Chat mein Gemini key daalo"
            return
        }
        busy = true
        result = ""
        err = ""
        val question = q
        Thread {
            val bmp = loadImage(ctx, uri)
            if (del) {
                try {
                    ctx.contentResolver.delete(uri, null, null)
                } catch (e: Exception) {
                }
            }
            if (bmp == null) {
                main.post {
                    busy = false
                    err = "Tasveer nahi khuli. Dobara try karein."
                }
                return@Thread
            }
            main.post { preview = bmp.asImageBitmap() }
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
            try {
                val text = askVision(key, out.toByteArray(), question)
                main.post {
                    result = text
                    busy = false
                }
            } catch (e: Exception) {
                val m = if (e is java.io.IOException) "Internet ka masla. Dobara try karein." else (e.message ?: "Kuch gadbad hui")
                main.post {
                    err = m
                    busy = false
                }
            }
        }.start()
    }

    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = pending
        if (u != null) {
            if (ok) {
                process(u, true)
            } else {
                try {
                    ctx.contentResolver.delete(u, null, null)
                } catch (e: Exception) {
                }
            }
        }
        pending = null
    }
    val gal = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) process(u, false)
    }

    fun takePhoto() {
        val v = ContentValues()
        v.put(MediaStore.Images.Media.DISPLAY_NAME, "zonic_scan_" + System.currentTimeMillis() + ".jpg")
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= 29) v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ZONIC")
        val u = try {
            ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
        } catch (e: Exception) {
            null
        }
        if (u == null) {
            err = "Camera ke liye jagah nahi bani"
            return
        }
        pending = u
        cam.launch(u)
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B0720), Color(0xFF1A1450))))) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("ZONIC VISION", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF7CB8FF), modifier = Modifier.padding(end = 60.dp))
            Text("Tasveer kheencho ya Gallery se chuno, main dekh kar batati hoon", fontSize = 13.sp, color = Color(0xFFC9BDF5), modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
            Box(
                Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(24.dp)).background(Color(0x33FFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                val p = preview
                if (p != null) {
                    Image(bitmap = p, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Canvas(Modifier.size(150.dp)) {
                        drawCircle(Color(0xFF4AA3FF), radius = size.minDimension / 2f - 4f, style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f)))
                        drawCircle(Color(0xFF4AA3FF), radius = 6f)
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 10.dp)) {
                if (busy) Text("ZONIC dekh rahi hai…", color = Color.White, fontSize = 15.sp)
                if (result.isNotBlank()) {
                    Text(result, color = Color.White, fontSize = 16.sp, modifier = Modifier.background(Color(0x990B0720), RoundedCornerShape(20.dp)).padding(14.dp))
                }
                if (err.isNotBlank()) Text(err, color = Color(0xFFFFB3C4), fontSize = 14.sp)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).background(Color(0x33FFFFFF), RoundedCornerShape(26.dp)).padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                    decorationBox = { inner ->
                        Box {
                            if (q.isEmpty()) Text("Kuch poochna hai? (zaroori nahi)", color = Color(0xFFC9BDF5), fontSize = 14.sp)
                            inner()
                        }
                    }
                )
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "📷 Photo kheencho",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).background(Acc, RoundedCornerShape(26.dp)).clickable(enabled = !busy) { takePhoto() }.padding(vertical = 15.dp)
                )
                Text(
                    "🖼️ Gallery",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).background(Color(0x55FFFFFF), RoundedCornerShape(26.dp)).clickable(enabled = !busy) { gal.launch("image/*") }.padding(vertical = 15.dp)
                )
            }
        }
    }
}
