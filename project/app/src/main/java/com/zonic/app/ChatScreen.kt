package com.zonic.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ChatScreen() {
    var text by remember { mutableStateOf("") }
    val msgs = remember { mutableStateListOf<Pair<Boolean, String>>() }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Chat", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Text("ZONIC", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Sub)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (msgs.isEmpty()) {
                Text(
                    "ZONIC se kuch bhi poochho —\ntext likho, ya image / PDF / .md file bhejo.",
                    color = Sub,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(msgs) { (mine, t) ->
                        Box(
                            Modifier.fillMaxWidth(),
                            contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            Text(
                                t,
                                color = if (mine) Color.White else Ink,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(if (mine) Acc else Card)
                                    .padding(horizontal = 15.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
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
                        if (text.isEmpty()) Text("ZONIC se kuch bhi poochho…", color = Sub, fontSize = 15.sp)
                        inner()
                    }
                }
            )
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Acc)
                    .clickable {
                        val v = text.trim()
                        if (v.isNotEmpty()) {
                            msgs.add(true to v)
                            msgs.add(false to "Design preview: asli jawab Gemini key judne ke baad aayega.")
                            text = ""
                        }
                    },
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
