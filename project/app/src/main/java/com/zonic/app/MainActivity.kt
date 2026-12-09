package com.zonic.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
                    Soon(p + " screen: jald aa raha hai")
                } else {
                    when (tab) {
                        0 -> HomeScreen()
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
            BottomBar(tab) {
                tab = it
                page = null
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
