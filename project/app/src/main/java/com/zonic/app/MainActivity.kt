package com.zonic.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

internal val Bg = Color(0xFFD9E2F4)
internal val Bg2 = Color(0xFFE8EEFB)
internal val Card = Color(0xFFF4F7FF)
internal val Ink = Color(0xFF14224A)
internal val Sub = Color(0xFF4A5A85)
internal val Acc = Color(0xFF3B8DF0)
internal val Acc2 = Color(0xFF7CB8FF)
internal val Pink = Color(0xFFFF6F8E)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MemoryStore.init(applicationContext)
        setContent { ZonicApp() }
    }
}

@Composable
fun Soon(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = Sub, fontSize = 16.sp)
    }
}

@Composable
fun ZonicBar(sel: Int, active: Boolean, onSel: (Int) -> Unit) {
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
                        .background(Brush.linearGradient(if (active) listOf(Color(0xFFFF6F9E), Color(0xFFE0457B)) else listOf(Acc2, Acc)))
                        .clickable { onSel(2) },
                    contentAlignment = Alignment.Center
                ) { Text(if (active) "⏹" else "🎤", fontSize = 24.sp) }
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
                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (sel == i) Color.White else Sub)
                }
            }
        }
    }
}

@Composable
fun ZonicApp() {
    var tab by remember { mutableStateOf(0) }
    var page by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val names = listOf("Home", "Scan", "Mic", "Yaadein", "Chat")
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg2, Bg)))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                val p = page
                if (p != null) {
                    if (p == "Settings") SettingsScreen() else Soon(p + " screen: jald aa raha hai")
                } else {
                    when (tab) {
                        0 -> HomeScreen()
                        2 -> ZonicVoice()
                        3 -> YaadeinScreen()
                        4 -> ChatScreen()
                        else -> Soon(names[tab] + " screen: jald aa raha hai")
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 16.dp)
                        .size(44.dp)
                        .shadow(6.dp, CircleShape)
                        .background(Card, CircleShape)
                        .clickable { menuOpen = true },
                    contentAlignment = Alignment.Center
                ) {
                    Text("☰", fontSize = 20.sp, color = Ink)
                }
            }
            ZonicBar(tab, VoiceCtl.active) { i ->
                tab = i
                page = null
                if (i == 2) VoiceCtl.press()
            }
        }
        DrawerMenu(
            open = menuOpen,
            onClose = { menuOpen = false },
            onPick = {
                if (it == "Home") {
                    tab = 0
                    page = null
                } else {
                    page = it
                }
                menuOpen = false
            }
        )
    }
}

private val MENU = listOf(
    "HOME" to listOf("🏠" to "Home"),
    "KAAM-KAAJ" to listOf(
        "📈" to "Markets",
        "🤖" to "Agents",
        "📣" to "Marketing",
        "📄" to "Documents",
        "🖼️" to "Meri photos",
        "</>" to "Website / Coding",
        "⌨️" to "Terminal",
        "🎮" to "Games with ZONIC",
        "🌐" to "Browser",
        "♿" to "Accessibility"
    ),
    "SYSTEM" to listOf(
        "⚙️" to "Settings",
        "🛡️" to "ZONIC ke rules",
        "⇄" to "PC ⇄ Phone"
    ),
    "AUR" to listOf(
        "🔒" to "Privacy Policy",
        "ℹ️" to "About",
        "🔔" to "Notifications"
    )
)

@Composable
fun DrawerMenu(open: Boolean, onClose: () -> Unit, onPick: (String) -> Unit) {
    val x by animateDpAsState(if (open) 0.dp else (-320).dp, label = "drawer")
    var query by remember { mutableStateOf("") }
    if (open) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x66101830))
                .clickable { onClose() }
        )
    }
    Column(
        Modifier
            .offset(x = x)
            .width(300.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(topEnd = 32.dp, bottomEnd = 32.dp))
            .background(Bg)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(Acc2, Acc))),
                contentAlignment = Alignment.Center
            ) {
                Text("Z", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            }
            Column(Modifier.padding(start = 12.dp)) {
                Text("ZONIC", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Text("Personal AI", fontSize = 14.sp, color = Sub)
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .background(Color(0x1A4A5A85), RoundedCornerShape(26.dp))
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🔍", fontSize = 16.sp)
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                modifier = Modifier.weight(1f).padding(start = 8.dp, top = 10.dp, bottom = 10.dp),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) Text("Settings me dhundo", color = Sub, fontSize = 15.sp)
                        inner()
                    }
                }
            )
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val q = query.trim().lowercase()
            MENU.forEach { (section, items) ->
                val shown = items.filter { q.isEmpty() || it.second.lowercase().contains(q) }
                if (shown.isNotEmpty()) {
                    if (q.isEmpty()) {
                        Text(
                            section,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Sub,
                            modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 8.dp)
                        )
                    }
                    shown.forEach { (icon, label) ->
                        DrawerRow(icon, label, label == "Home") { onPick(label) }
                    }
                }
            }
        }
        Text("v0.1 · design preview", fontSize = 13.sp, color = Sub, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun DrawerRow(icon: String, label: String, current: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .shadow(6.dp, RoundedCornerShape(24.dp))
            .background(if (current) Acc else Card, RoundedCornerShape(24.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, fontSize = 18.sp, modifier = Modifier.width(32.dp))
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (current) Color.White else Ink)
    }
}
