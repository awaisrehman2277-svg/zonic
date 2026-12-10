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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private const val VOICE_RULE =
    "\n\n[Awaaz mode: sirf is format mein jawab do, teen hisson mein, beech mein ||| likho. " +
        "(1) user ne jo kaha wo Roman Urdu mein likho. " +
        "(2) tumhara jawab 2 se 3 chhote jumlon mein Roman Urdu mein, meethe, pyaare aur meherbaan andaaz mein. " +
        "(3) wahi jawab Devanagari lipi mein. Is ke ilawa kuch mat likho.]"

private val GEM_VOICES = listOf("Aoede", "Kore", "Leda", "Zephyr")

class Pcm(val data: ByteArray, val rate: Int)

private var ttsModel: String? = null
var ttsError: String = ""

fun geminiSpeak(key: String, voice: String, text: String): Pcm? {
    val models = ttsModel?.let { listOf(it) }
        ?: listOf("gemini-2.5-flash-preview-tts", "gemini-3.1-flash-tts-preview", "gemini-2.5-flash-tts")
    for (m in models) {
        var conn: HttpURLConnection? = null
        try {
            val body = JSONObject()
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", "Say in a sweet, soft, warm young woman's voice: " + text)
                            )
                        )
                    )
                )
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("responseModalities", JSONArray().put("AUDIO"))
                        .put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice))
                            )
                        )
                )
            conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent")
                .openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", key)
            conn.connectTimeout = 20000
            conn.readTimeout = 60000
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                ttsError = "$m: code $code"
                if (code == 404 || code == 400) continue else return null
            }
            val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            for (i in 0 until parts.length()) {
                val inl = parts.getJSONObject(i).optJSONObject("inlineData") ?: continue
                val b = Base64.decode(inl.optString("data"), Base64.DEFAULT)
                val mime = inl.optString("mimeType")
                var rate = Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
                var pcm = b
                if (b.size > 44 && b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() &&
                    b[2] == 'F'.code.toByte() && b[3] == 'F'.code.toByte()
                ) {
                    rate = (b[24].toInt() and 0xFF) or ((b[25].toInt() and 0xFF) shl 8) or
                        ((b[26].toInt() and 0xFF) shl 16) or ((b[27].toInt() and 0xFF) shl 24)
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

@Composable
fun VoiceScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zonic", Context.MODE_PRIVATE) }
    val key = Store.getKey(ctx)
    val bg = remember { BgStore.load(ctx) }
    var state by remember { mutableStateOf(0) }
    var heard by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var gv by remember { mutableStateOf(prefs.getString("gv", "Aoede") ?: "Aoede") }
    val history = remember { mutableStateListOf<Msg>() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val ttsHolder = remember { arrayOfNulls<TextToSpeech>(1) }
    val srHolder = remember { arrayOfNulls<SpeechRecognizer>(1) }
    val trackHolder = remember { arrayOfNulls<AudioTrack>(1) }

    fun stopAll() {
        main.removeCallbacksAndMessages(null)
        try {
            trackHolder[0]?.stop()
            trackHolder[0]?.release()
        } catch (e: Exception) {
        }
        trackHolder[0] = null
        ttsHolder[0]?.stop()
    }

    DisposableEffect(Unit) {
        val t = TextToSpeech(ctx) { status ->
            main.post {
                val tt = ttsHolder[0]
                if (status == TextToSpeech.SUCCESS && tt != null) {
                    tt.setPitch(1.15f)
                    tt.setSpeechRate(0.95f)
                }
            }
        }
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                main.post { state = 0 }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post { state = 0 }
            }
        })
        ttsHolder[0] = t
        onDispose {
            stopAll()
            t.shutdown()
            srHolder[0]?.destroy()
        }
    }

    fun phoneSpeak(roman: String, deva: String) {
        val t = ttsHolder[0]
        if (t == null) {
            state = 0
            return
        }
        val hi = Locale("hi", "IN")
        val hindi = t.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE
        if (hindi) t.setLanguage(hi) else t.setLanguage(Locale("en", "IN"))
        val say = if (hindi && deva.isNotBlank()) deva else roman
        state = 3
        t.speak(say, TextToSpeech.QUEUE_FLUSH, null, "zonic")
    }

    fun play(a: Pcm, roman: String, deva: String) {
        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(a.rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(a.data.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(a.data, 0, a.data.size)
            trackHolder[0] = track
            state = 3
            track.play()
            val ms = a.data.size / 2L * 1000L / a.rate
            main.postDelayed({
                try {
                    track.stop()
                    track.release()
                } catch (e: Exception) {
                }
                trackHolder[0] = null
                state = 0
            }, ms + 500)
        } catch (e: Exception) {
            info = "Awaaz chalane mein masla, phone ki awaaz use ho rahi hai"
            phoneSpeak(roman, deva)
        }
    }

    fun speak(roman: String, deva: String) {
        state = 2
        val k = key
        val v = gv
        val say = if (deva.isNotBlank()) deva else roman
        Thread {
            val a = geminiSpeak(k, v, say)
            main.post {
                if (a != null) {
                    info = ""
                    play(a, roman, deva)
                } else {
                    info = "Gemini awaaz nahi chali (" + ttsError + "). Phone ki awaaz use ho rahi hai"
                    phoneSpeak(roman, deva)
                }
            }
        }.start()
    }

    fun nextVoice() {
        if (key.isBlank()) {
            info = "Pehle Chat mein Gemini key daalo"
            return
        }
        val nv = GEM_VOICES[(GEM_VOICES.indexOf(gv) + 1) % GEM_VOICES.size]
        gv = nv
        prefs.edit().putString("gv", nv).apply()
        stopAll()
        speak("Salaam, main Zonic hoon. Kya yeh awaaz aapko pasand aayi?", "सलाम, मैं ज़ोनिक हूँ। क्या यह आवाज़ आपको पसंद आई?")
    }

    fun ask(text: String) {
        heard = ""
        reply = ""
        info = ""
        state = 2
        history.add(Msg(true, text))
        val hist = history.takeLast(12).toMutableList()
        val last = hist.removeAt(hist.size - 1)
        hist.add(Msg(true, last.text + VOICE_RULE))
        val sendList = hist.dropWhile { !it.mine }
        val k = key
        Thread {
            var out: String
            var err = false
            try {
                out = askGemini(k, sendList)
            } catch (e: Exception) {
                err = true
                out = if (e is java.io.IOException) "Internet ka masla hai. Dobara try karein."
                else (e.message ?: "Kuch gadbad hui")
            }
            main.post {
                if (err) {
                    reply = out
                    state = 0
                } else {
                    val parts = out.split("|||")
                    if (parts.size >= 3) {
                        heard = parts[0].trim()
                        val roman = parts[1].trim()
                        val deva = parts[2].trim()
                        history.add(Msg(false, roman))
                        reply = roman
                        speak(roman, deva)
                    } else {
                        val r = out.replace("|||", " ").trim()
                        history.add(Msg(false, r))
                        reply = r
                        speak(r, "")
                    }
                }
            }
        }.start()
    }

    fun startListening() {
        if (key.isBlank()) {
            info = "Pehle Chat mein Gemini key daalo"
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            info = "Is phone mein awaaz pehchanne ki service nahi mili"
            return
        }
        stopAll()
        srHolder[0]?.destroy()
        val sr = SpeechRecognizer.createSpeechRecognizer(ctx)
        srHolder[0] = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                state = 1
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                state = 0
                info = if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                    "Kuch suna nahi, dobara mic dabao"
                else "Awaaz ka masla (code $error)"
            }

            override fun onResults(results: Bundle?) {
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t.isNullOrBlank()) {
                    state = 0
                    info = "Kuch suna nahi, dobara mic dabao"
                } else {
                    ask(t)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        info = ""
        heard = ""
        state = 1
        sr.startListening(i)
    }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startListening() else info = "Mic ki ijazat chahiye"
    }

    fun onMic() {
        when (state) {
            3 -> {
                stopAll()
                state = 0
            }
            1 -> srHolder[0]?.stopListening()
            2 -> {}
            else -> {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) startListening() else perm.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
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
            Image(
                bitmap = bg,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x99000000),
                        0.35f to Color(0x55000000),
                        1f to Color(0xEE0B0720)
                    )
                )
        )
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(end = 60.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Awaaz",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "🔊 " + gv + " ▸",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .background(Color(0x66000000), RoundedCornerShape(20.dp))
                        .clickable { nextVoice() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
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
                    Text(
                        reply,
                        color = Color.White,
                        fontSize = 17.sp,
                        modifier = Modifier
                            .background(Color(0x990B0720), RoundedCornerShape(22.dp))
                            .padding(14.dp)
                    )
                }
            }
            Text(
                status,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            if (info.isNotBlank()) {
                Text(
                    info,
                    color = Color(0xFFFFB3C4),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(92.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(micColors))
                        .clickable { onMic() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (state == 1 || state == 3) "⏹" else "🎤", fontSize = 36.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
