package com.zonic.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray

object MemoryStore {
    private var prefs: SharedPreferences? = null
    val items: MutableList<String> = mutableListOf()
    var useIt: Boolean = true
    var paused: Boolean = false

    fun init(c: Context) {
        if (prefs != null) return
        val p = c.applicationContext.getSharedPreferences("zonic_memory", Context.MODE_PRIVATE)
        prefs = p
        items.clear()
        try {
            val arr = JSONArray(p.getString("items", "[]"))
            for (i in 0 until arr.length()) items.add(arr.getString(i))
        } catch (e: Exception) {
        }
        useIt = p.getBoolean("use", true)
        paused = p.getBoolean("paused", false)
    }

    fun save() {
        val arr = JSONArray()
        for (s in items) arr.put(s)
        prefs?.edit()
            ?.putString("items", arr.toString())
            ?.putBoolean("use", useIt)
            ?.putBoolean("paused", paused)
            ?.apply()
    }

    fun add(t: String): Boolean {
        val s = t.trim()
        if (paused || s.isEmpty() || items.contains(s)) return false
        items.add(s)
        save()
        return true
    }

    fun removeAt(i: Int) {
        if (i in items.indices) {
            items.removeAt(i)
            save()
        }
    }

    fun clearAll() {
        items.clear()
        save()
    }

    fun block(): String {
        if (!useIt || items.isEmpty()) return ""
        return "\n\nUser ke baare mein tumhein yeh baatein pata hain " +
            "(sirf zaroorat ho tab istemal karo, har baar dohrao mat):\n" +
            items.joinToString("\n") { "- " + it }
    }
}

@Composable
fun YaadeinScreen() {
    val ctx = LocalContext.current
    MemoryStore.init(ctx)
    val list = remember { mutableStateListOf<String>().apply { addAll(MemoryStore.items) } }
    var text by remember { mutableStateOf("") }
    var useIt by remember { mutableStateOf(MemoryStore.useIt) }
    var paused by remember { mutableStateOf(MemoryStore.paused) }
    var note by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    fun add() {
        val v = text.trim()
        if (v.isEmpty()) return
        if (paused) {
            note = "Yaad rakhna ruka hua hai"
            return
        }
        if (MemoryStore.add(v)) {
            list.add(v)
            text = ""
            note = ""
        } else {
            note = "Yeh pehle se yaad hai"
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            "Yaadein",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Ink,
            modifier = Modifier.padding(end = 60.dp)
        )
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(
                "Mere baare mein",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Ink,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
            )
            if (list.isEmpty()) {
                Text(
                    "Abhi khaali hai. Apni details batao, jaise \"Mera naam Awais hai\" ya \"Mujhe trading pasand hai\". Main yaad rakhungi.",
                    color = Sub,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Card, RoundedCornerShape(22.dp))
                        .padding(16.dp)
                )
            }
            list.forEachIndexed { i, s ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .shadow(4.dp, RoundedCornerShape(20.dp))
                        .background(Card, RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s, color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(
                        "🗑",
                        fontSize = 20.sp,
                        modifier = Modifier
                            .clickable {
                                MemoryStore.removeAt(i)
                                list.removeAt(i)
                            }
                            .padding(8.dp)
                    )
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .background(Color(0x1A4A5A85), RoundedCornerShape(28.dp))
                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                    modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                    decorationBox = { inner ->
                        androidx.compose.foundation.layout.Box {
                            if (text.isEmpty()) Text("Kuch yaad rakhwao…", color = Sub, fontSize = 15.sp)
                            inner()
                        }
                    }
                )
                Text(
                    "Save",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .background(Acc, RoundedCornerShape(24.dp))
                        .clickable { add() }
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
            if (note.isNotBlank()) {
                Text(note, color = Color(0xFFB0213F), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, start = 8.dp))
            }
            Text(
                "Dhyan: password ya card number yahan mat likhein. Chat karte waqt yeh baatein Google Gemini ko bheji jati hain.",
                color = Sub,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp)
            )
            Spacer(Modifier.height(18.dp))
            ToggleRow("Yaadein istemal karo", "Band karein to ZONIC in baaton ko nahi dekhegi", useIt) {
                useIt = it
                MemoryStore.useIt = it
                MemoryStore.save()
            }
            ToggleRow("Yaad rakhna rok do", "On ho to naya kuch save nahi hoga", paused) {
                paused = it
                MemoryStore.paused = it
                MemoryStore.save()
            }
            Text(
                if (confirmClear) "Pakka? Mitane ke liye dobara dabao" else "Sab yaadein mita do",
                color = Color(0xFFB0213F),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier
                    .padding(top = 4.dp, bottom = 20.dp)
                    .clickable {
                        if (confirmClear) {
                            MemoryStore.clearAll()
                            list.clear()
                            confirmClear = false
                        } else {
                            confirmClear = true
                        }
                    }
                    .padding(8.dp)
            )
        }
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .shadow(6.dp, RoundedCornerShape(26.dp))
            .background(Card, RoundedCornerShape(26.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(sub, fontSize = 13.sp, color = Sub)
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}
