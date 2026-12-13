package com.zonic.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object VoiceBus {
    var state by mutableStateOf(0)
    var auto by mutableStateOf(false)
    var reply by mutableStateOf("")
    var info by mutableStateOf("")
    var memNote by mutableStateOf("")
    var sel by mutableStateOf("g:Aoede")
    var pnames by mutableStateOf<List<String>>(emptyList())
    var toggle by mutableStateOf(0)
    val active: Boolean get() = state != 0 || auto
}

const val VOICE_RULE = "\n\n[Awaaz mode: jawab sirf is format mein do: pehle 1 se 2 chhote jumle Roman Urdu mein (apne kirdaar ke andaaz mein), phir nayi line par ||| likho, phir wahi jawab Devanagari lipi mein. Agar yaad rakhne layak baat ho to sab se aakhri line par [[YAAD: ...]] likho. Kuch aur mat likho.]"

class Pcm(val data: ByteArray, val rate: Int)

private var ttsModel: String? = null
var ttsError: String = ""

private fun ttsBody(voice: String, style: String, text: String): JSONObject =
    JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", style + ": " + text)))))
        .put("generationConfig", JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))

private fun ttsModels(): List<String> =
    ttsModel?.let { listOf(it) } ?: listOf("gemini-2.5-flash-preview-tts", "gemini-3.1-flash-tts-preview", "gemini-2.5-flash-tts")

fun askFast(key: String, history: List<Msg>): String {
    val contents = JSONArray()
    for (m in history) {
        contents.put(
            JSONObject().put("role", if (m.mine) "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", m.text)))
        )
    }
    var last = 0
    for (model in listOf("gemini-flash-lite-latest", "gemini-flash-latest")) {
        for (think in listOf(true, false)) {
            var conn: HttpURLConnection? = null
            try {
                val gc = JSONObject().put("maxOutputTokens", 400)
                if (think) gc.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                val body = JSONObject()
                    .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", Persona.PROMPT + PhoneActions.CAPS))))
                    .put("contents", contents)
                    .put("generationConfig", gc)
                conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", key)
                conn.connectTimeout = 10000
                conn.readTimeout = 25000
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                if (code in 200..299) {
                    val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                    val sb = StringBuilder()
                    for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
                    val out = sb.toString().trim()
                    if (out.isNotEmpty()) return out
                    last = 204
                    break
                }
                last = code
                if (code == 401 || code == 403) throw Exception("Key galat ya band lagti hai. Chat mein Key badlo dabao. (code $code)")
                if (code != 400) break
            } finally {
                conn?.disconnect()
            }
        }
    }
    throw Exception(
        when (last) {
            429 -> "Free limit khatam. Thori der baad try karein."
            400 -> "Key ya request galat lagti hai (code 400). Mujhe bata dein."
            else -> "Gemini abhi masroof hai. Dobara bolo. (code $last)"
        }
    )
}

fun geminiSpeak(key: String, voice: String, style: String, text: String): Pcm? {
    for (m in ttsModels()) {
        var conn: HttpURLConnection? = null
        try {
            val body = ttsBody(voice, style, text)
            conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", key)
            conn.connectTimeout = 15000
            conn.readTimeout = 40000
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                ttsError = "$m: code $code"
                if (code == 404 || code == 400) continue else return null
            }
            val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            for (i in 0 until parts.length()) {
                val inl = parts.getJSONObject(i).optJSONObject("inlineData") ?: continue
                val b = Base64.decode(inl.optString("data"), Base64.DEFAULT)
                var rate = Regex("rate=(\\d+)").find(inl.optString("mimeType"))?.groupValues?.get(1)?.toIntOrNull() ?: 24000
                var pcm = b
                if (b.size > 44 && b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() && b[3] == 'F'.code.toByte()) {
                    rate = (b[24].toInt() and 0xFF) or ((b[25].toInt() and 0xFF) shl 8) or ((b[26].toInt() and 0xFF) shl 16) or ((b[27].toInt() and 0xFF) shl 24)
                    pcm = b.copyOfRange(44, b.size)
                }
                if (pcm.size < 2) continue
                ttsModel = m
                return Pcm(pcm, rate)
            }
            ttsError = "$m: audio nahi mila"
        } catch (e: Exception) {
            ttsError = e.message ?: "error"
            return null
        } finally {
            conn?.disconnect()
        }
    }
    return null
}

fun streamSpeak(key: String, voice: String, style: String, text: String, g: Int, gen: IntArray, holder: Array<AudioTrack?>, main: Handler, onStart: () -> Unit): Boolean {
    for (m in ttsModels()) {
        var conn: HttpURLConnection? = null
        var tr: AudioTrack? = null
        var frames = 0L
        try {
            val body = ttsBody(voice, style, text)
            conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:streamGenerateContent?alt=sse").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", key)
            conn.connectTimeout = 15000
            conn.readTimeout = 40000
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code !in 200..299) {
                ttsError = "$m: code $code"
                if (code == 404 || code == 400) continue else return false
            }
            val reader = conn.inputStream.bufferedReader()
            var line = reader.readLine()
            while (line != null) {
                if (g != gen[0]) return true
                if (line.startsWith("data:")) {
                    val js = line.substring(5).trim()
                    if (js.isNotEmpty() && js != "[DONE]") {
                        val parts = JSONObject(js).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                val inl = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                                var b = Base64.decode(inl.optString("data"), Base64.DEFAULT)
                                if (tr == null) {
                                    var rate = Regex("rate=(\\d+)").find(inl.optString("mimeType"))?.groupValues?.get(1)?.toIntOrNull() ?: 24000
                                    if (b.size > 44 && b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() && b[3] == 'F'.code.toByte()) {
                                        rate = (b[24].toInt() and 0xFF) or ((b[25].toInt() and 0xFF) shl 8) or ((b[26].toInt() and 0xFF) shl 16) or ((b[27].toInt() and 0xFF) shl 24)
                                        b = b.copyOfRange(44, b.size)
                                    }
                                    val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                                    val t = AudioTrack.Builder()
                                        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                                        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                                        .setBufferSizeInBytes(maxOf(minBuf * 4, 16384))
                                        .setTransferMode(AudioTrack.MODE_STREAM)
                                        .build()
                                    tr = t
                                    holder[0] = t
                                    t.play()
                                    ttsModel = m
                                    main.post { onStart() }
                                }
                                tr!!.write(b, 0, b.size)
                                frames += b.size / 2
                            }
                        }
                    }
                }
                line = reader.readLine()
            }
            if (tr == null) {
                ttsError = "$m: audio nahi mila"
                continue
            }
            val limit = System.currentTimeMillis() + 60000
            while (g == gen[0] && tr!!.playbackHeadPosition.toLong() < frames && System.currentTimeMillis() < limit) Thread.sleep(60)
            return true
        } catch (e: Exception) {
            ttsError = e.message ?: "error"
            return tr != null
        } finally {
            try {
                tr?.pause()
                tr?.flush()
                tr?.release()
            } catch (e: Exception) {
            }
            if (tr != null) holder[0] = null
            conn?.disconnect()
        }
    }
    return false
}

@Composable
fun BottomNav(sel: Int, onSel: (Int) -> Unit) {
    val items = listOf("🏠" to "Home", "🔍" to "Scan", "🎤" to "", "🧠" to "Yaadein", "💬" to "Chat")
    Row(
        Modifier.fillMaxWidth().padding(12.dp).shadow(8.dp, RoundedCornerShape(30.dp)).background(Card, RoundedCornerShape(30.dp)).padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, (icon, label) ->
            if (i == 2) {
                val on = VoiceBus.active
                Box(
                    Modifier.size(58.dp).clip(CircleShape)
                        .background(Brush.linearGradient(if (on) listOf(Color(0xFFFF6F9E), Color(0xFFE0457B)) else listOf(Acc2, Acc)))
                        .clickable { onSel(2) },
                    contentAlignment = Alignment.Center
                ) { Text(if (on) "⏹" else "🎤", fontSize = 24.sp) }
            } else {
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(if (sel == i) Acc else Color.Transparent)
                        .clickable { onSel(i) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(icon, fontSize = 19.sp)
                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (sel == i) Color.White else Sub)
                }
            }
        }
    }
}

@Composable
fun VoiceScreen() {
    val ctx = LocalContext.current
    val eng = remember { VoiceEngine.get(ctx) }
    ActionsHost()
    val prefs = remember { ctx.getSharedPreferences("zonic", Context.MODE_PRIVATE) }
    val bg = remember { BgStore.load(ctx) }

    val notifAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun askNotif() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("asked_notif", false)
        ) {
            prefs.edit().putBoolean("asked_notif", true).apply()
            notifAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            eng.begin()
            askNotif()
        } else {
            VoiceBus.info = "Mic ki ijazat chahiye"
        }
    }

    fun onMic() {
        if (VoiceBus.active) {
            eng.stop()
            return
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            eng.begin()
            askNotif()
        } else {
            perm.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(VoiceBus.toggle) {
        if (VoiceBus.toggle != eng.handled) {
            eng.handled = VoiceBus.toggle
            onMic()
        }
    }

    val ch = Persona.current
    val sel = VoiceBus.sel
    val label = if (sel.startsWith("p:")) {
        "⚡ Phone " + (VoiceBus.pnames.indexOf(sel) + 1)
    } else {
        "🔊 " + sel.removePrefix("g:")
    }
    val status = when (VoiceBus.state) {
        1 -> "Sun rahi hoon…"
        2 -> "Soch rahi hoon…"
        3 -> "Bol rahi hoon…"
        else -> "Neeche mic dabao aur bolo"
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0B0720))) {
        if (bg != null) {
            Image(bitmap = bg, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x99000000), 0.35f to Color(0x55000000), 1f to Color(0xEE0B0720))))
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(end = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ch.name, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.weight(1f))
                Text(
                    label + " ▸",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.background(Color(0x66000000), RoundedCornerShape(20.dp)).clickable { eng.nextVoice() }.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(140.dp))
                if (VoiceBus.reply.isNotBlank()) {
                    Text(VoiceBus.reply, color = Color.White, fontSize = 17.sp, modifier = Modifier.background(Color(0x990B0720), RoundedCornerShape(22.dp)).padding(14.dp))
                }
                if (VoiceBus.memNote.isNotBlank()) {
                    Text(VoiceBus.memNote, color = Color(0xFFFFE9A8), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Text(status, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (VoiceBus.auto) {
                Text("Baatcheet chal rahi hai, background mein bhi chalegi. Rokne ke liye neeche ⏹ dabao", color = Color(0xFFC9BDF5), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
            }
            if (VoiceBus.info.isNotBlank()) {
                Text(VoiceBus.info, color = Color(0xFFFFB3C4), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp))
            }
        }
    }
}
