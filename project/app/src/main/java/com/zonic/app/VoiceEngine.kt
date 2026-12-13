package com.zonic.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import java.util.Locale

class VoiceEngine private constructor(private val app: Context) {
    companion object {
        private var inst: VoiceEngine? = null
        fun get(c: Context): VoiceEngine {
            val i = inst
            if (i != null) return i
            val n = VoiceEngine(c.applicationContext)
            inst = n
            return n
        }
    }

    private val prefs = app.getSharedPreferences("zonic", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var sr: SpeechRecognizer? = null
    private val track = arrayOfNulls<AudioTrack>(1)
    private val gen = intArrayOf(0)
    private var empties = 0
    private var netFails = 0
    private var lang = "hi-IN"
    private var lastSaid = ""
    private val history = ArrayList<Msg>()
    private var pvoices: List<Voice> = emptyList()
    var handled = 0

    init {
        Persona.init(app)
        VoiceBus.sel = prefs.getString("vsel_" + Persona.current.id, "g:" + Persona.current.voices[0]) ?: ("g:" + Persona.current.voices[0])
        val t = TextToSpeech(app) { s ->
            main.post {
                val tt = tts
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
                    VoiceBus.pnames = pvoices.map { "p:" + it.name }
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
        tts = t
    }

    private fun done() {
        VoiceBus.state = 0
        if (VoiceBus.auto) main.postDelayed({ listen() }, 700)
    }

    private fun stopAll() {
        gen[0]++
        main.removeCallbacksAndMessages(null)
        try {
            track[0]?.pause()
            track[0]?.flush()
            track[0]?.release()
        } catch (e: Exception) {
        }
        track[0] = null
        tts?.stop()
        try {
            sr?.cancel()
        } catch (e: Exception) {
        }
    }

    private fun endAuto() {
        VoiceBus.auto = false
        VoiceBus.state = 0
        try {
            app.stopService(Intent(app, VoiceService::class.java))
        } catch (e: Exception) {
        }
    }

    fun stop() {
        stopAll()
        endAuto()
    }

    fun begin() {
        VoiceBus.auto = true
        empties = 0
        netFails = 0
        lang = "hi-IN"
        VoiceBus.info = ""
        try {
            ContextCompat.startForegroundService(app, Intent(app, VoiceService::class.java))
        } catch (e: Exception) {
            VoiceBus.info = "Background service nahi chali, sirf screen khuli rakhne par chalegi"
        }
        listen()
    }

    private fun phoneSpeak(roman: String, deva: String, v: Voice?) {
        val t = tts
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
        VoiceBus.state = 3
        t.speak(if (hindi && deva.isNotBlank()) deva else roman, TextToSpeech.QUEUE_FLUSH, null, "zonic")
    }

    private fun play(a: Pcm, onEnd: () -> Unit) {
        try {
            val tr = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(a.rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(a.data.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            tr.write(a.data, 0, a.data.size)
            track[0] = tr
            VoiceBus.state = 3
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
        VoiceBus.state = 2
        val src = (if (deva.isNotBlank()) deva else roman).take(300)
        lastSaid = src + " " + roman
        val sel = VoiceBus.sel
        if (sel.startsWith("p:")) {
            phoneSpeak(roman, deva, pvoices.firstOrNull { "p:" + it.name == sel })
            return
        }
        val k = Store.getKey(app)
        val v = sel.removePrefix("g:")
        val style = Persona.styleFor(roman)
        val g = gen[0]
        val t0 = System.currentTimeMillis()
        Thread {
            val ok = streamSpeak(k, v, style, src, g, gen, track, main) {
                if (g == gen[0]) {
                    VoiceBus.state = 3
                    VoiceBus.info = "Awaaz " + ((System.currentTimeMillis() - t0) / 100) / 10.0 + "s mein shuru"
                }
            }
            var fb: Pcm? = null
            if (!ok && g == gen[0]) fb = geminiSpeak(k, v, style, src)
            main.post {
                if (g == gen[0]) {
                    if (ok) {
                        done()
                    } else if (fb != null) {
                        VoiceBus.info = "Awaaz " + ((System.currentTimeMillis() - t0) / 100) / 10.0 + "s mein aayi"
                        play(fb) { done() }
                    } else {
                        VoiceBus.info = "Gemini awaaz nahi chali (" + ttsError + "). Phone ki awaaz use ho rahi hai"
                        phoneSpeak(roman, deva, null)
                    }
                }
            }
        }.start()
    }

    private fun chat(text: String) {
        history.add(Msg(true, text))
        val hist = history.takeLast(8).toMutableList()
        val last = hist.removeAt(hist.size - 1)
        hist.add(Msg(true, last.text + VOICE_RULE))
        val sendList = hist.dropWhile { !it.mine }
        val k = Store.getKey(app)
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
                        VoiceBus.reply = out
                        endAuto()
                    } else {
                        val ex = Persona.extract(out)
                        val saved = ex.second.filter { MemoryStore.add(it) }
                        if (saved.isNotEmpty()) VoiceBus.memNote = "🧠 Yaad rakh liya: " + saved.joinToString(", ")
                        val raw = ex.first.replace("|||", "\n").trim()
                        val idx = raw.indexOfFirst { it in '\u0900'..'\u097F' }
                        val roman = (if (idx >= 0) raw.substring(0, idx) else raw).trim()
                        val deva = (if (idx >= 0) raw.substring(idx) else "").trim()
                        val shown = if (roman.isBlank()) deva else roman
                        history.add(Msg(false, shown))
                        VoiceBus.reply = shown
                        speak(shown, deva)
                    }
                }
            }
        }.start()
    }

    private fun ask(text: String) {
        val sw = Persona.detectSwitch(text)
        if (sw != null) {
            Persona.setCurrent(app, sw)
            VoiceBus.sel = prefs.getString("vsel_" + sw.id, "g:" + sw.voices[0]) ?: ("g:" + sw.voices[0])
            history.clear()
            VoiceBus.info = ""
            VoiceBus.memNote = ""
            VoiceBus.reply = sw.enter
            speak(sw.enter, sw.enterDeva)
            return
        }
        VoiceBus.reply = ""
        VoiceBus.info = ""
        VoiceBus.memNote = ""
        VoiceBus.state = 2
        val g = gen[0]
        PhoneActions.run(app, Store.getKey(app), text) { handled, r, d ->
            if (g == gen[0]) {
                if (handled) {
                    history.add(Msg(true, text))
                    history.add(Msg(false, r))
                    VoiceBus.reply = r
                    speak(r, d)
                } else {
                    chat(text)
                }
            }
        }
    }

    private fun isEcho(t: String): Boolean {
        val splitter = Regex("[^\\p{L}\\p{M}\\p{N}]+")
        val a = t.lowercase().split(splitter).filter { it.length > 1 }
        val b = lastSaid.lowercase().split(splitter).filter { it.length > 1 }.toSet()
        if (a.size < 2 || b.isEmpty()) return false
        return a.count { it in b }.toFloat() / a.size >= 0.6f
    }

    private fun listen() {
        if (!VoiceBus.auto) return
        if (Store.getKey(app).isBlank()) {
            VoiceBus.info = "Pehle Chat mein Gemini key daalo"
            endAuto()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(app)) {
            VoiceBus.info = "Is phone mein awaaz pehchanne ki service nahi mili"
            endAuto()
            return
        }
        stopAll()
        sr?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(app)
        sr = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                VoiceBus.state = 1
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
                    netFails++
                    if (netFails <= 4 && VoiceBus.auto) {
                        if (error == 12 || error == 13 || netFails == 3) {
                            lang = "en-IN"
                            VoiceBus.info = "Hindi service nahi mili, English (India) par try kar rahi hoon"
                        }
                        main.postDelayed({ listen() }, 700)
                    } else {
                        netFails = 0
                        lang = "hi-IN"
                        VoiceBus.info = "Awaaz ka masla (code $error). Internet ya Google Speech service check karein"
                        endAuto()
                    }
                    return
                }
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    empties++
                    if (VoiceBus.auto && empties < 30) {
                        main.postDelayed({ listen() }, 250)
                    } else {
                        VoiceBus.info = "Kuch suna nahi, neeche mic dabao"
                        endAuto()
                    }
                } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        VoiceBus.info = "Mic ki ijazat chahiye"
                        endAuto()
                    } else {
                        main.postDelayed({ listen() }, 800)
                    }
                } else {
                    VoiceBus.info = "Awaaz ka masla (code $error)"
                    endAuto()
                }
            }

            override fun onResults(results: Bundle?) {
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t.isNullOrBlank() || isEcho(t)) {
                    onError(SpeechRecognizer.ERROR_NO_MATCH)
                } else {
                    empties = 0
                    netFails = 0
                    ask(t)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        i.putExtra("android.speech.extras.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", 2000L)
        i.putExtra("android.speech.extras.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", 1500L)
        VoiceBus.state = 1
        r.startListening(i)
    }

    fun nextVoice() {
        if (Store.getKey(app).isBlank()) {
            VoiceBus.info = "Pehle Chat mein Gemini key daalo"
            return
        }
        val ch = Persona.current
        val entries = pvoices.map { "p:" + it.name } + ch.voices.map { "g:$it" }
        val cur = entries.indexOf(VoiceBus.sel)
        VoiceBus.sel = entries[(cur + 1) % entries.size]
        prefs.edit().putString("vsel_" + ch.id, VoiceBus.sel).apply()
        stopAll()
        endAuto()
        speak(ch.enter, ch.enterDeva)
    }
}

class VoiceService : Service() {
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            VoiceEngine.get(this).stop()
            stopSelf()
            return START_NOT_STICKY
        }
        val ch = "zonic_voice"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(ch, "ZONIC Awaaz", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, VoiceService::class.java).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(this, ch)
            .setContentTitle("ZONIC sun rahi hai")
            .setContentText("Baatcheet chal rahi hai")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_media_pause), "Roko", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(1, n)
        if (wake == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zonic:voice")
            wake?.acquire(4 * 60 * 60 * 1000L)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try {
            if (wake?.isHeld == true) wake?.release()
        } catch (e: Exception) {
        }
        wake = null
        super.onDestroy()
    }
}
