package com.zonic.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
import java.util.Locale

private const val RULE = "\n\n[Awaaz mode: sirf teen hisson mein jawab do, beech mein ||| likho. (1) tumhara jawab sirf 1 se 2 bahut chhote jumle, Roman Urdu mein, meethe aur pyaare andaaz mein. (2) wahi jawab Devanagari mein. (3) user ne jo kaha wo Roman Urdu mein. Kuch aur mat likho.]"
private val GEM_VOICES = listOf("Aoede", "Kore", "Leda", "Zephyr")

class Pcm(val data: ByteArray, val rate: Int)

private var ttsModel: String? = null
var ttsError: String = ""

fun askFast(key: String, history: List<Msg>): String {
    var conn: HttpURLConnection? = null
    try {
        val contents = JSONArray()
        for (m in history) {
            contents.put(JSONObject().put("role", if (m.mine) "user" else "model").put("parts", JSONArray().put(JSONObject().put("text", m.text))))
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", Persona.PROMPT))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("maxOutputTokens", 220).put("temperature", 0.8))
        conn = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-lite-latest:generateContent").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("x-goog-api-key", key)
        conn.connectTimeout = 10000
        conn.readTimeout = 20000
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = conn.responseCode
        if (code !in 200..299) return askGemini(key, history)
        val raw = conn.inputStream.bufferedReader().use { it.readText() }
        val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
        val out = sb.toString().trim()
        return if (out.isEmpty()) askGemini(key, history) else out
    } catch (e: Exception) {
        return askGemini(key, history)
    } finally {
        conn?.disconnect()
    }
}

fun geminiSpeak(key: String, voice: String, text: String): Pcm? {
    val models = ttsModel?.let { listOf(it) }
        ?: listOf("gemini-2.5-flash-preview-tts", "gemini-3.1-flash-tts-preview", "gemini-2.5-flash-tts")
    for (m in models) {
        var conn: HttpURLConnection? = null
        try {
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Say in a sweet, soft, warm young woman's voice: " + text)))))
                .put("generationConfig", JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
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

private fun chunksOf(t: String): List<String> {
    val parts = t.split(Regex("(?<=[।.?!])\\s*")).map { it.trim() }.filter { it.length > 1 }
    if (parts.size <= 1) return listOf(t)
    return listOf(parts[0], parts.drop(1).joinToString(" "))
}

@Composable
fun VoiceScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zonic", Context.MODE_PRIVATE) }
    val key = Store.getKey(ctx)
    val bg = remember { BgStore.load(ctx) }
    var state by remember { mutableStateOf(0) }
    var auto by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var gv by remember { mutableStateOf(prefs.getString("gv", "Aoede") ?: "Aoede") }
    val history = remember { mutableStateListOf<Msg>() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val tts = remember { arrayOfNulls<TextToSpeech>(1) }
    val sr = remember { arrayOfNulls<SpeechRecognizer>(1) }
    val track = remember { arrayOfNulls<AudioTrack>(1) }
    val again = remember { arrayOfNulls<() -> Unit>(1) }
    val pumpRef = remember { arrayOfNulls<() -> Unit>(1) }
    val empties = remember { intArrayOf(0) }
    val gen = remember { intArrayOf(0) }
    val lastSaid = remember { arrayOf("") }
    val bufs = remember { arrayOfNulls<Pcm>(2) }
    val rdy = remember { BooleanArray(2) }
    val texts = remember { arrayOf("", "") }
    val total = remember { intArrayOf(0) }
    val next = remember { intArrayOf(0) }
    val busy = remember { BooleanArray(1) }

    fun done() {
        state = 0
        if (auto) main.postDelayed({ again[0]?.invoke() }, 700)
    }

    fun chunkEnd() {
        busy[0] = false
        next[0]++
        if (next[0] >= total[0]) done() else pumpRef[0]?.invoke()
    }

    fun stopAll() {
        gen[0]++
        main.removeCallbacksAndMessages(null)
        try {
            track[0]?.stop()
            track[0]?.release()
        } catch (e: Exception) {
        }
        track[0] = null
        tts[0]?.stop()
        try {
            sr[0]?.cancel()
        } catch (e: Exception) {
        }
        busy[0] = false
        total[0] = 0
    }

    DisposableEffect(Unit) {
        val t = TextToSpeech(ctx) { s ->
            main.post {
                val tt = tts[0]
                if (s == TextToSpeech.SUCCESS && tt != null) {
                    tt.setPitch(1.15f)
                    tt.setSpeechRate(0.95f)
                }
            }
        }
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                main.post { chunkEnd() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post { chunkEnd() }
            }
        })
        tts[0] = t
        onDispose {
            auto = false
            stopAll()
            t.shutdown()
            sr[0]?.destroy()
        }
    }

    fun phoneSpeak(text: String) {
        val t = tts[0]
        if (t == null) {
            chunkEnd()
            return
        }
        val hi = Locale("hi", "IN")
        if (t.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE) t.setLanguage(hi) else t.setLanguage(Locale("en", "IN"))
        state = 3
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zonic")
    }

    fun play(a: Pcm, text: String) {
        try {
            val tr = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(a.rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(a.data.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            tr.write(a.data, 0, a.data.size)
            track[0] = tr
            state = 3
            tr.play()
            val ms = a.data.size / 2L * 1000L / a.rate
            main.postDelayed({
                try {
                    tr.stop()
                    tr.release()
                } catch (e: Exception) {
                }
                track[0] = null
                chunkEnd()
            }, ms + 150)
        } catch (e: Exception) {
            phoneSpeak(text)
        }
    }

    fun pump() {
        if (busy[0]) return
        val i = next[0]
        if (i >= total[0] || !rdy[i]) return
        busy[0] = true
        val a = bufs[i]
        if (a != null) play(a, texts[i]) else phoneSpeak(texts[i])
    }
    pumpRef[0] = { pump() }

    fun speak(roman: String, deva: String) {
        val full = if (deva.isNotBlank()) deva else roman
        lastSaid[0] = full + " " + roman
        val parts = chunksOf(full)
        total[0] = parts.size
        next[0] = 0
        busy[0] = false
        for (i in 0 until 2) {
            rdy[i] = false
            bufs[i] = null
            texts[i] = if (i < parts.size) parts[i] else ""
        }
        state = 2
        val k = key
        val v = gv
        val g = gen[0]
        for (i in parts.indices) {
            val p = parts[i]
            Thread {
                val a = geminiSpeak(k, v, p)
                main.post {
                    if (g == gen[0]) {
                        if (a == null) info = "Gemini awaaz nahi chali (" + ttsError + "). Phone ki awaaz use ho rahi hai"
                        bufs[i] = a
                        rdy[i] = true
                        pump()
                    }
                }
            }.start()
        }
    }

    fun ask(text: String) {
        heard = ""
        reply = ""
        info = ""
        state = 2
        history.add(Msg(true, text))
        val hist = history.takeLast(8).toMutableList()
        val last = hist.removeAt(hist.size - 1)
        hist.add(Msg(true, last.text + RULE))
        val sendList = hist.dropWhile { !it.mine }
        val k = key
        val g = gen[0]
        Thread {
            var out: String
            var err = false
            try {
                out = askFast(k, sendList)
            } catch (e: Exception) {
                err = true
                out = if (e is java.io.IOException) "Internet ka masla hai. Dobara try karein." else (e.message ?: "Kuch gadbad hui")
            }
            main.post {
                if (g == gen[0]) {
                    if (err) {
                        reply = out
                        auto = false
                        state = 0
                    } else {
                        val p = out.split("|||")
                        if (p.size >= 2) {
                            val roman = p[0].trim()
                            if (p.size >= 3) heard = p[2].trim()
                            history.add(Msg(false, roman))
                            reply = roman
                            speak(roman, p[1].trim())
                        } else {
                            val r = out.replace("|||", " ").trim()
                            history.add(Msg(false, r))
                            reply = r
                            speak(r, "")
                        }
                    }
                }
            }
        }.start()
    }

    fun isEcho(t: String): Boolean {
        val splitter = Regex("[^\\p{L}\\p{M}\\p{N}]+")
        val a = t.lowercase().split(splitter).filter { it.length > 1 }
        val b = lastSaid[0].lowercase().split(splitter).filter { it.length > 1 }.toSet()
        if (a.size < 2 || b.isEmpty()) return false
        return a.count { it in b }.toFloat() / a.size >= 0.6f
    }

    fun startListening() {
        if (key.isBlank()) {
            info = "Pehle Chat mein Gemini key daalo"
            auto = false
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            info = "Is phone mein awaaz pehchanne ki service nahi mili"
            auto = false
            return
        }
        stopAll()
        sr[0]?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        sr[0] = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                state = 1
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                if (error == SpeechRecognizer.ERROR_CLIENT) return
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    empties[0]++
                    if (auto && empties[0] < 4) {
                        main.postDelayed({ again[0]?.invoke() }, 300)
                    } else {
                        state = 0
                        auto = false
                        info = "Kuch suna nahi, mic dabao"
                    }
                } else {
                    state = 0
                    auto = false
                    info = "Awaaz ka masla (code $error)"
                }
            }

            override fun onResults(results: Bundle?) {
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t.isNullOrBlank() || isEcho(t)) {
                    onError(SpeechRecognizer.ERROR_NO_MATCH)
                } else {
                    empties[0] = 0
                    ask(t)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        i.putExtra("android.speech.extras.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", 1200L)
        i.putExtra("android.speech.extras.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", 1000L)
        info = ""
        state = 1
        r.startListening(i)
    }
    again[0] = { if (auto) startListening() }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startListening() else {
            info = "Mic ki ijazat chahiye"
            auto = false
        }
    }

    fun onMic() {
        if (state != 0 || auto) {
            auto = false
            stopAll()
            state = 0
            return
        }
        auto = true
        empties[0] = 0
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening()
        else perm.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun nextVoice() {
        if (key.isBlank()) {
            info = "Pehle Chat mein Gemini key daalo"
            return
        }
        auto = false
        val nv = GEM_VOICES[(GEM_VOICES.indexOf(gv) + 1) % GEM_VOICES.size]
        gv = nv
        prefs.edit().putString("gv", nv).apply()
        stopAll()
        speak("Salaam, main Zonic hoon. Kya yeh awaaz aapko pasand aayi?", "सलाम, मैं ज़ोनिक हूँ। क्या यह आवाज़ आपको पसंद आई?")
    }

    val status = when (state) {
        1 -> "Sun rahi hoon…"
        2 -> "Soch rahi hoon…"
        3 -> "Bol rahi hoon…"
        else -> "Mic dabao aur bolo"
    }
    val micColors = when (state) {
        1 -> listOf(Color(0xFFFF6F9E), Color(0xFFE0457B))
        3 -> listOf(Color(0xFFB69CFF), Color(0xFF8B5CF6))
        else -> listOf(Acc2, Acc)
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0B0720))) {
        if (bg != null) {
            Image(bitmap = bg, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x99000000), 0.35f to Color(0x55000000), 1f to Color(0xEE0B0720))))
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(end = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Awaaz", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.weight(1f))
                Text(
                    "🔊 " + gv + " ▸",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.background(Color(0x66000000), RoundedCornerShape(20.dp)).clickable { nextVoice() }.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(120.dp))
                if (heard.isNotBlank()) {
                    Text("Aap ne kaha:", color = Color(0xFFC9BDF5), fontSize = 13.sp)
                    Text(heard, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                }
                if (reply.isNotBlank()) {
                    Text(reply, color = Color.White, fontSize = 17.sp, modifier = Modifier.background(Color(0x990B0720), RoundedCornerShape(22.dp)).padding(14.dp))
                }
            }
            Text(status, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (auto) {
                Text("Baatcheet chal rahi hai. Rokne ke liye ⏹ dabao", color = Color(0xFFC9BDF5), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
            }
            if (info.isNotBlank()) {
                Text(info, color = Color(0xFFFFB3C4), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(92.dp).clip(CircleShape).background(Brush.linearGradient(micColors)).clickable { onMic() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (state != 0 || auto) "⏹" else "🎤", fontSize = 36.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
