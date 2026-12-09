package com.zonic.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
