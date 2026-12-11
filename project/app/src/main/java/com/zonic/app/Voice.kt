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

private const val RULE = "\n\n[Awaaz mode: sirf do hisson mein jawab do, beech mein ||| likho. (1) tumhara jawab sirf 1 se 2 chhote jumle, Roman Urdu mein, meethe aur pyaare andaaz mein. (2) wahi jawab Devanagari lipi mein. Kuch aur mat likho.]"
private val GEM_VOICES = listOf("Aoede", "Kore", "Leda", "Zephyr")

class Pcm(val data: ByteArray, val rate: Int)

private var ttsModel: String? = null
var ttsError: String = ""

private fun ttsBody(voice: String, text: String): JSONObject =
    JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Say in a sweet, soft, warm young woman's voice: " + text)))))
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
                    .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", Persona.PROMPT))))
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

fun geminiSpeak(key: String, voice: String, text: String): Pcm? {
    for (m in ttsModels()) {
        var conn: HttpURLConnection? = null
        try {
            val body = ttsBody(voice, text)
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

fun streamSpeak(key: String, voice: String, text: String, g: Int, gen: IntArray, holder: Array<AudioTrack?>, main: Handler, onStart: () -> Unit): Boolean {
    for (m in ttsModels()) {
        var conn: HttpURLConnection? = null
        var tr: AudioTrack? = null
        var frames = 0L
        try {
            val body = ttsBody(voice, text)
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
fun VoiceScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zonic", Context.MODE_PRIVATE) }
    val key = Store.getKey(ctx)
    val bg = remember { BgStore.load(ctx) }
    var state by remember { mutableStateOf(0) }
    var auto by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var gv by remember { mutableStateOf(prefs.getString("gv", "Aoede") ?: "Aoede") }
    val history = remember { mutableStateListOf<Msg>() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val tts = remember { arrayOfNulls<TextToSpeech>(1) }
    val sr = remember { arrayOfNulls<SpeechRecognizer>(1) }
    val track = remember { arrayOfNulls<AudioTrack>(1) }
    val again = remember { arrayOfNulls<() -> Unit>(1) }
    val empties = remember { intArrayOf(0) }
    val netFails = remember { intArrayOf(0) }
    val lang = remember { arrayOf("hi-IN") }
    val gen = remember { intArrayOf(0) }
    val lastSaid = remember { arrayOf("") }

    fun done() {
        state = 0
        if (auto) main.postDelayed({ again[0]?.invoke() }, 700)
    }

    fun stopAll() {
        gen[0]++
        main.removeCallbacksAndMessages(null)
        try {
            track[0]?.pause()
            track[0]?.flush()
            track[0]?.release()
        } catch (e: Exception) {
        }
        track[0] = null
        tts[0]?.stop()
        try {
            sr[0]?.cancel()
        } catch (e: Exception) {
        }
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
                main.post { done() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post { done() }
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

    fun phoneSpeak(roman: String, deva: String) {
        val t = tts[0]
        if (t == null) {
            done()
            return
        }
        val hi = Locale("hi", "IN")
        val hindi = t.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE
        if (hindi) t.setLanguage(hi) else t.setLanguage(Locale("en", "IN"))
        state = 3
        t.speak(if (hindi && deva.isNotBlank()) deva else roman, TextToSpeech.QUEUE_FLUSH, null, "zonic")
    }

    fun play(a: Pcm, onEnd: () -> Unit) {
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
                onEnd()
            }, ms + 150)
        } catch (e: Exception) {
            onEnd()
        }
    }

    fun speak(roman: String, deva: String) {
        state = 2
        val src = (if (deva.isNotBlank()) deva else roman).take(300)
        lastSaid[0] = src + " " + roman
        val k = key
        val v = gv
        val g = gen[0]
        val t0 = System.currentTimeMillis()
        Thread {
            var ok = streamSpeak(k, v, src, g, gen, track, main) {
                if (g == gen[0]) {
                    state = 3
                    info = "Awaaz " + ((System.currentTimeMillis() - t0) / 100) / 10.0 + "s mein shuru (" + (ttsModel ?: "") + ")"
                }
            }
            var fb: Pcm? = null
            if (!ok && g == gen[0]) {
                fb = geminiSpeak(k, v, src)
            }
            main.post {
                if (g == gen[0]) {
                    if (ok) {
                        done()
                    } else if (fb != null) {
                        info = "Awaaz " + ((System.currentTimeMillis() - t0) / 100) / 10.0 + "s mein aayi (purana tareeqa)"
                        play(fb) { done() }
                    } else {
                        info = "Gemini awaaz nahi chali (" + ttsError + "). Phone ki awaaz use ho rahi hai"
                        phoneSpeak(roman, deva)
                    }
                }
            }
        }.start()
    }

    fun ask(text: String) {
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
                        val roman = p[0].trim()
                        val deva = if (p.size > 1) p[1].trim() else ""
                        history.add(Msg(false, roman))
                        reply = roman
                        speak(roman, deva)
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
                val netLike = error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_SERVER || error == 12 || error == 13
                if (netLike) {
                    netFails[0]++
                    if (netFails[0] <= 3 && auto) {
                        if (error == 12 || error == 13 || netFails[0] == 3) {
                            lang[0] = "en-IN"
                            info = "Hindi service nahi mili, English (India) par try kar rahi hoon"
                        }
                        main.postDelayed({ again[0]?.invoke() }, 700)
                    } else {
                        state = 0
                        auto = false
                        netFails[0] = 0
                        lang[0] = "hi-IN"
                        info = "Awaaz ka masla (code $error). Internet ya Google Speech service check karein"
                    }
                    return
                }
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    empties[0]++
                    if (auto && empties[0] < 4) {
                        main.postDelayed({ again[0]?.invoke() }, 250)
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
                    netFails[0] = 0
                    ask(t)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang[0])
        i.putExtra("android.speech.extras.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", 1100L)
        i.putExtra("android.speech.extras.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", 800L)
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
        netFails[0] = 0
        lang[0] = "hi-IN"
        info = ""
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
                Spacer(Modifier.height(140.dp))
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
