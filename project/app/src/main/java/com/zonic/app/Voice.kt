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
import android.speech.tts.Voice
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
import java.util.Locale

object VoiceBus {
    var active by mutableStateOf(false)
    var toggle by mutableStateOf(0)
    var stopHook: (() -> Unit)? = null
}

private const val RULE = "\n\n[Awaaz mode: jawab sirf is format mein do: pehle 1 se 2 chhote jumle Roman Urdu mein (apne kirdaar ke andaaz mein), phir nayi line par ||| likho, phir wahi jawab Devanagari lipi mein. Agar yaad rakhne layak baat ho to sab se aakhri line par [[YAAD: ...]] likho. Kuch aur mat likho.]"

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
                    .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", Persona.PROMPT + Actions.CAPS))))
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
    Persona.init(ctx)
    ActionsHost()
    val prefs = remember { ctx.getSharedPreferences("zonic", Context.MODE_PRIVATE) }
    val key = Store.getKey(ctx)
    val bg = remember { BgStore.load(ctx) }
    var state by remember { mutableStateOf(0) }
    var auto by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var memNote by remember { mutableStateOf("") }
    var pvoices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var sel by remember { mutableStateOf(prefs.getString("vsel_" + Persona.current.id, "g:" + Persona.current.voices[0]) ?: ("g:" + Persona.current.voices[0])) }
    val history = remember { mutableStateListOf<Msg>() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val tts = remember { arrayOfNulls<TextToSpeech>(1) }
    val sr = remember { arrayOfNulls<SpeechRecognizer>(1) }
    val track = remember { arrayOfNulls<AudioTrack>(1) }
    val again = remember { arrayOfNulls<() -> Unit>(1) }
    val empties = remember { intArrayOf(0) }
    val netFails = remember { intArrayOf(0) }
    val busy = remember { intArrayOf(0) }
    val lang = remember { arrayOf("hi-IN") }
    val gen = remember { intArrayOf(0) }
    val lastSaid = remember { arrayOf("") }

    fun setAuto(v: Boolean) {
        auto = v
        VoiceBus.active = v || state != 0
        try {
            if (v) ContextCompat.startForegroundService(ctx, Intent(ctx, KeepAliveService::class.java))
            else ctx.stopService(Intent(ctx, KeepAliveService::class.java))
        } catch (e: Exception) {
        }
    }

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
                    tt.setSpeechRate(0.95f)
                    val all = try {
                        tt.voices?.toList() ?: emptyList()
                    } catch (e: Exception) {
                        emptyList()
                    }
                    pvoices = all.filter {
                        (it.locale.language == "hi" || (it.locale.language == "en" && it.locale.country == "IN")) &&
                            !it.features.contains("notInstalled")
                    }.sortedBy { it.name }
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
            setAuto(false)
            VoiceBus.active = false
            VoiceBus.stopHook = null
            stopAll()
            t.shutdown()
            sr[0]?.destroy()
        }
    }

    fun phoneSpeak(roman: String, deva: String, v: Voice?) {
        val t = tts[0]
        if (t == null) {
            done()
            return
        }
        t.setPitch(Persona.current.pitch)
        var hindi: Boolean
        if (v != null) {
            t.setVoice(v)
            hindi = v.locale.language == "hi"
        } else {
            val hi = Locale("hi", "IN")
            hindi = t.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE
            if (hindi) t.setLanguage(hi) else t.setLanguage(Locale("en", "IN"))
        }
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
        if (sel.startsWith("p:")) {
            val pv = pvoices.firstOrNull { "p:" + it.name == sel }
            phoneSpeak(roman, deva, pv)
            return
        }
        val k = key
        val v = sel.removePrefix("g:")
        val style = Persona.styleFor(roman)
        val g = gen[0]
        val t0 = System.currentTimeMillis()
        Thread {
            val ok = streamSpeak(k, v, style, src, g, gen, track, main) {
                if (g == gen[0]) {
                    state = 3
                    info = "Awaaz " + ((System.currentTimeMillis() - t0) / 100) / 10.0 + "s mein shuru"
                }
            }
            var fb: Pcm? = null
            if (!ok && g == gen[0]) fb = geminiSpeak(k, v, style, src)
            main.post {
                if (g == gen[0]) {
                    if (ok) {
                        done()
                    } else if (fb != null) {
                        info = "Awaaz " + ((System.currentTimeMillis() - t0) / 100) / 10.0 + "s mein aayi"
                        play(fb) { done() }
                    } else {
                        info = "Gemini awaaz nahi chali (" + ttsError + "). Phone ki awaaz use ho rahi hai"
                        phoneSpeak(roman, deva, null)
                    }
                }
            }
        }.start()
    }

    fun chat(text: String) {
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
                        setAuto(false)
                        state = 0
                    } else {
                        val ex = Persona.extract(out)
                        val saved = ex.second.filter { MemoryStore.add(it) }
                        if (saved.isNotEmpty()) memNote = "🧠 Yaad rakh liya: " + saved.joinToString(", ")
                        val raw = ex.first.replace("|||", "\n").trim()
                        val idx = raw.indexOfFirst { it in '\u0900'..'\u097F' }
                        val roman = (if (idx >= 0) raw.substring(0, idx) else raw).trim()
                        val deva = (if (idx >= 0) raw.substring(idx) else "").trim()
                        val shown = if (roman.isBlank()) deva else roman
                        history.add(Msg(false, shown))
                        reply = shown
                        speak(shown, deva)
                    }
                }
            }
        }.start()
    }

    fun ask(text: String) {
        val sw = Persona.detectSwitch(text)
        if (sw != null) {
            Persona.setCurrent(ctx, sw)
            sel = prefs.getString("vsel_" + sw.id, "g:" + sw.voices[0]) ?: ("g:" + sw.voices[0])
            history.clear()
            info = ""
            memNote = ""
            reply = sw.enter
            speak(sw.enter, sw.enterDeva)
            return
        }
        reply = ""
        info = ""
        memNote = ""
        state = 2
        val g = gen[0]
        Actions.run(ctx, key, text) { handled, r, d ->
            if (g == gen[0]) {
                if (handled) {
                    history.add(Msg(true, text))
                    history.add(Msg(false, r))
                    reply = r
                    speak(r, d)
                } else {
                    chat(text)
                }
            }
        }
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
            setAuto(false)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            info = "Is phone mein awaaz pehchanne ki service nahi mili"
            setAuto(false)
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
                        setAuto(false)
                        netFails[0] = 0
                        lang[0] = "hi-IN"
                        info = "Awaaz ka masla (code $error). Internet ya Google Speech service check karein"
                    }
                    return
                }
                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_AUDIO) {
                    busy[0]++
                    if (auto && busy[0] <= 6) {
                        main.postDelayed({ again[0]?.invoke() }, 900)
                    } else {
                        state = 0
                        setAuto(false)
                        info = "Awaaz ka masla (code $error)"
                    }
                    return
                }
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    empties[0]++
                    if (auto && empties[0] < 60) {
                        main.postDelayed({ again[0]?.invoke() }, 500)
                    } else {
                        state = 0
                        setAuto(false)
                        info = "Kuch suna nahi, neeche mic dabao"
                    }
                } else {
                    state = 0
                    setAuto(false)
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
                    busy[0] = 0
                    ask(t)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang[0])
        i.putExtra("android.speech.extras.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", 2000L)
        i.putExtra("android.speech.extras.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", 1500L)
        state = 1
        r.startListening(i)
    }
    again[0] = { if (auto) startListening() }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            setAuto(true)
            startListening()
        } else {
            info = "Mic ki ijazat chahiye"
            setAuto(false)
        }
    }

    fun onMic() {
        if (state != 0 || auto) {
            setAuto(false)
            stopAll()
            state = 0
            return
        }
        empties[0] = 0
        netFails[0] = 0
        busy[0] = 0
        lang[0] = "hi-IN"
        info = ""
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            setAuto(true)
            startListening()
        } else {
            perm.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    VoiceBus.stopHook = {
        setAuto(false)
        stopAll()
        state = 0
    }

    LaunchedEffect(VoiceBus.toggle) {
        if (VoiceBus.toggle > 0) onMic()
    }
    SideEffect { VoiceBus.active = state != 0 || auto }

    val ch = Persona.current
    val entries = pvoices.map { "p:" + it.name } + ch.voices.map { "g:$it" }
    val label = if (sel.startsWith("p:")) {
        "⚡ Phone " + (pvoices.indexOfFirst { "p:" + it.name == sel } + 1)
    } else {
        "🔊 " + sel.removePrefix("g:")
    }

    fun nextVoice() {
        if (key.isBlank()) {
            info = "Pehle Chat mein Gemini key daalo"
            return
        }
        setAuto(false)
        val cur = entries.indexOf(sel)
        sel = entries[(cur + 1) % entries.size]
        prefs.edit().putString("vsel_" + ch.id, sel).apply()
        stopAll()
        state = 0
        speak(ch.enter, ch.enterDeva)
    }

    val status = when (state) {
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
                    modifier = Modifier.background(Color(0x66000000), RoundedCornerShape(20.dp)).clickable { nextVoice() }.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(140.dp))
                if (reply.isNotBlank()) {
                    Text(reply, color = Color.White, fontSize = 17.sp, modifier = Modifier.background(Color(0x990B0720), RoundedCornerShape(22.dp)).padding(14.dp))
                }
                if (memNote.isNotBlank()) {
                    Text(memNote, color = Color(0xFFFFE9A8), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Text(status, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (auto) {
                Text("Baatcheet chal rahi hai. Background mein bhi chalegi. Rokne ke liye neeche ⏹ dabao", color = Color(0xFFC9BDF5), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
            }
            if (info.isNotBlank()) {
                Text(info, color = Color(0xFFFFB3C4), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp))
            }
        }
    }
}
