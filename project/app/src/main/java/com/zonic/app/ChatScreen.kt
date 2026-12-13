package com.zonic.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Msg(val mine: Boolean, val text: String, val err: Boolean = false)

object Store {
    private var cache: String? = null
    private fun p(c: Context) = c.getSharedPreferences("zonic", Context.MODE_PRIVATE)

    fun getKey(c: Context): String {
        cache?.let { return it }
        val e = p(c).getString("gemini_key_enc", "") ?: ""
        var k = ""
        if (e.isNotEmpty()) {
            k = Safe.dec(e)
        } else {
            val old = p(c).getString("gemini_key", "") ?: ""
            if (old.isNotEmpty()) {
                setKey(c, old)
                k = old
            }
        }
        cache = k
        return k
    }

    fun setKey(c: Context, k: String) {
        val t = k.trim()
        val ed = p(c).edit()
        ed.remove("gemini_key_enc").remove("gemini_key")
        if (t.isNotEmpty()) {
            try {
                ed.putString("gemini_key_enc", Safe.enc(t))
            } catch (e: Exception) {
                ed.putString("gemini_key", t)
            }
        }
        ed.apply()
        cache = t
    }
}

private val CHAT_MODELS = listOf("gemini-flash-latest", "gemini-flash-lite-latest")

fun askGemini(key: String, history: List<Msg>): String {
    val contents = JSONArray()
    for (m in history) {
        contents.put(
            JSONObject()
                .put("role", if (m.mine) "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", m.text)))
        )
    }
    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", Persona.PROMPT + Actions.CAPS))))
        .put("contents", contents)
    var lastCode = 0
    for (attempt in 0 until 3) {
        for ((mi, model) in CHAT_MODELS.withIndex()) {
            var conn: HttpURLConnection? = null
            try {
                conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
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
                if (code in 200..299) {
                    val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts")
                    val sb = StringBuilder()
                    for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
                    val out = sb.toString().trim()
                    return if (out.isEmpty()) "(Khaali jawab aaya, dobara poochho)" else out
                }
                lastCode = code
                if (code == 400 || code == 401 || code == 403) {
                    throw Exception("Key galat ya band lagti hai. Upar Key badlo dabao aur sahi key daalo. (code $code)")
                }
                if (code == 404 && mi == 0) {
                    throw Exception("Model nahi mila (code 404). Mujhe bata dein.")
                }
            } finally {
                conn?.disconnect()
            }
        }
        if (attempt < 2) Thread.sleep(1500L * (attempt + 1))
    }
    throw Exception(
        when (lastCode) {
            429 -> "Free limit khatam. Thori der baad try karein."
            500, 503 -> "Gemini abhi bahut masroof hai. Thori der baad dobara try karein. (code $lastCode)"
            else -> "Server error (code $lastCode)"
        }
    )
}

@Composable
fun KeyScreen(onSave: (String) -> Unit) {
    val ctx = LocalContext.current
    var k by remember { mutableStateOf("") }
    val ok = k.trim().length >= 20 && !k.contains(" ") && !k.contains("\n")
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Gemini key daalo", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Spacer(Modifier.height(8.dp))
        Text(
            "ZONIC ka dimaagh Google Gemini par chalta hai. Key free hai aur lagbhag ek minute lagta hai.",
            color = Sub,
            fontSize = 15.sp
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "1. \"Free key lo\" dabao, Google AI Studio khulega.\n" +
                "2. Google account se sign in karo.\n" +
                "3. \"Create API key\" dabao, phir Copy.\n" +
                "4. Yahan wapas aao aur key paste karo.",
            color = Sub,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .shadow(6.dp, RoundedCornerShape(28.dp))
                .background(Card, RoundedCornerShape(28.dp))
                .clickable {
                    try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
                    } catch (e: Exception) {
                    }
                }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Free key lo", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0x1A4A5A85), RoundedCornerShape(28.dp))
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = k,
                onValueChange = { k = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                decorationBox = { inner ->
                    Box {
                        if (k.isEmpty()) Text("Apni key yahan paste karo", color = Sub, fontSize = 15.sp)
                        inner()
                    }
                }
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .background(if (ok) Acc else Acc.copy(alpha = 0.4f), RoundedCornerShape(28.dp))
                .clickable(enabled = ok) { onSave(k.trim()) }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Save karke aage badho", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Key phone mein encrypt hokar save hoti hai. Isay kisi ko mat bhejein.",
            color = Sub,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ChatScreen() {
    val ctx = LocalContext.current
    Persona.init(ctx)
    ActionsHost()
    var key by remember { mutableStateOf(Store.getKey(ctx)) }
    if (key.isBlank()) {
        KeyScreen { newKey ->
            Store.setKey(ctx, newKey)
            key = newKey
        }
        return
    }
    var text by remember { mutableStateOf("") }
    var waiting by remember { mutableStateOf(false) }
    val msgs = remember { mutableStateListOf<Msg>() }
    val listState = rememberLazyListState()

    LaunchedEffect(msgs.size, waiting) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1)
    }

    fun send() {
        val v = text.trim()
        if (v.isEmpty() || waiting) return
        msgs.add(Msg(true, v))
        text = ""
        val sw = Persona.detectSwitch(v)
        if (sw != null) {
            Persona.setCurrent(ctx, sw)
            msgs.add(Msg(false, sw.enter))
            return
        }
        waiting = true
        val hist = msgs.filter { !it.err }.takeLast(20).dropWhile { !it.mine }.toList()
        val main = Handler(Looper.getMainLooper())
        val k = key
        Actions.run(ctx, k, v) { handled, r, _ ->
            if (handled) {
                msgs.add(Msg(false, r))
                waiting = false
            } else {
                Thread {
                    var saved: List<String> = emptyList()
                    val res = try {
                        val ex = Persona.extract(askGemini(k, hist))
                        saved = ex.second
                        Msg(false, ex.first.ifBlank { "…" })
                    } catch (e: Exception) {
                        val m = if (e is java.io.IOException) "Internet ya network ka masla. Dobara try karein."
                        else (e.message ?: "Kuch gadbad hui")
                        Msg(false, m, true)
                    }
                    main.post {
                        val ok = saved.filter { MemoryStore.add(it) }
                        val note = if (ok.isNotEmpty()) "\n\n🧠 Yaad rakh liya: " + ok.joinToString(", ") else ""
                        msgs.add(Msg(false, res.text + note, res.err))
                        waiting = false
                    }
                }.start()
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Chat", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Text(Persona.current.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Sub)
            }
            Text(
                "Key badlo",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Acc,
                modifier = Modifier
                    .padding(end = 60.dp)
                    .clickable {
                        Store.setKey(ctx, "")
                        key = ""
                    }
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (msgs.isEmpty()) {
                Text(
                    Persona.current.name + " se kuch bhi poochho.\n\"Venom ko bulao\", \"Ali ko call karo\", \"6 baje alarm lagao\" bhi bol sakte ho.",
                    color = Sub,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(msgs) { m ->
                        Box(
                            Modifier.fillMaxWidth(),
                            contentAlignment = if (m.mine) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            Text(
                                m.text,
                                color = if (m.mine) Color.White else if (m.err) Color(0xFFB0213F) else Ink,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(if (m.mine) Acc else if (m.err) Color(0xFFFBE3E8) else Card)
                                    .padding(horizontal = 15.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
        if (waiting) {
            Text(Persona.current.name + " soch rahi hai…", color = Sub, fontSize = 14.sp, modifier = Modifier.padding(vertical = 6.dp))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(6.dp, RoundedCornerShape(30.dp))
                .background(Card, RoundedCornerShape(30.dp))
                .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (text.isEmpty()) Text("Kuch bhi poochho…", color = Sub, fontSize = 15.sp)
                        inner()
                    }
                }
            )
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Acc)
                    .clickable { send() },
                contentAlignment = Alignment.Center
            ) { Text("➤", color = Color.White, fontSize = 18.sp) }
        }
    }
}

@Composable
fun BottomBar(sel: Int, onSel: (Int) -> Unit) {
    val items = listOf("🏠" to "Home", "🔍" to "Scan", "🎤" to "", "🧠" to "Yaadein", "💬" to "Chat")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .shadow(8.dp, RoundedCornerShape(30.dp))
            .background(Card, RoundedCornerShape(30.dp))
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, (icon, label) ->
            if (i == 2) {
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Acc2, Acc)))
                        .clickable { onSel(2) },
                    contentAlignment = Alignment.Center
                ) { Text("🎤", fontSize = 24.sp) }
            } else {
                Column(
                    Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (sel == i) Acc else Color.Transparent)
                        .clickable { onSel(i) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(icon, fontSize = 19.sp)
                    Text(
                        label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (sel == i) Color.White else Sub
                    )
                }
            }
        }
    }
}
