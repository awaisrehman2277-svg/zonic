package com.zonic.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import java.util.Locale

private const val VOICE_RULE =
    "\n\n[Awaaz mode: pehle 2 se 3 chhote jumlon mein Roman Urdu mein jawab likho. " +
        "Phir nayi line par ||| likho aur usi jawab ko Devanagari lipi mein likho taake awaaz mein parha ja sake. " +
        "Is ke ilawa kuch na likho.]"

@Composable
fun VoiceScreen() {
    val ctx = LocalContext.current
    val key = Store.getKey(ctx)
    val bg = remember { BgStore.load(ctx) }
    var state by remember { mutableStateOf(0) } // 0 khaali, 1 sun rahi, 2 soch rahi, 3 bol rahi
    var heard by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    val history = remember { mutableStateListOf<Msg>() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val ttsHolder = remember { arrayOfNulls<TextToSpeech>(1) }
    val srHolder = remember { arrayOfNulls<SpeechRecognizer>(1) }

    DisposableEffect(Unit) {
        val t = TextToSpeech(ctx) { _ -> }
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
            t.stop()
            t.shutdown()
            srHolder[0]?.destroy()
        }
    }

    fun speak(roman: String, deva: String) {
        val t = ttsHolder[0]
        if (t == null) {
            state = 0
            return
        }
        val hi = Locale("hi", "IN")
        val useHindi = deva.isNotBlank() && t.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE
        if (useHindi) t.setLanguage(hi) else t.setLanguage(Locale("en", "IN"))
        val say = if (useHindi) deva else roman
        state = 3
        t.speak(say, TextToSpeech.QUEUE_FLUSH, null, "zonic")
    }

    fun ask(text: String) {
        heard = text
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
                    val roman = parts[0].trim()
                    val deva = if (parts.size > 1) parts[1].trim() else ""
                    history.add(Msg(false, roman))
                    reply = roman
                    speak(roman, deva)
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
        ttsHolder[0]?.stop()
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

            override fun onPartialResults(partialResults: Bundle?) {
                val l = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (l != null && l.isNotEmpty()) heard = l[0]
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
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
                ttsHolder[0]?.stop()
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
            Text("Awaaz", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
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
                            .background(Color(0x990B0720), androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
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
