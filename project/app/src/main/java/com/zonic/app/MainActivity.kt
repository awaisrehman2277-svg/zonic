package com.zonic.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
fun ZonicApp() {
    var tab by remember { mutableStateOf(0) }
    var page by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val names = listOf("Home", "Scan", "Mic", "Yaadein", "Chat")
    val runActs = rememberActionRunner()
    LaunchedEffect(Persona.acts.size) {
        if (Persona.acts.isNotEmpty()) {
            val l = Persona.acts.toList()
            Persona.acts.clear()
            runActs(l)
        }
    }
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
                        1 -> ScanScreen()
                        2 -> VoiceScreen()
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
            BottomNav(tab) { i ->
                page = null
                if (i == 2) {
                    tab = 2
                    VoiceBus.toggle = VoiceBus.toggle + 1
                } else {
                    tab = i
                }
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
