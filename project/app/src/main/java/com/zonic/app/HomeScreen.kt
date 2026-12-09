package com.zonic.app

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

@Composable
fun HomeScreen() {
    val day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("ZONIC", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Card)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Gemini key lagao", fontWeight = FontWeight.Bold, color = Ink, fontSize = 14.sp)
                Text("Key ke baghair ZONIC jawab nahi de sakta", fontSize = 13.sp, color = Sub)
            }
            Text("Key daalo", color = Acc, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
        Spacer(Modifier.height(18.dp))
        Text("Salaam,", fontSize = 18.sp, color = Sub, fontWeight = FontWeight.Bold)
        Text("dost", fontSize = 34.sp, color = Ink, fontWeight = FontWeight.ExtraBold)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Orb() }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Trading", Modifier.weight(1f))
            Pill("Notes", Modifier.weight(1f))
            Pill("Agents", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Aaj", day, "Is mahine", Modifier.weight(1f))
            Tile("Mic", "On", "Sun rahi hoon", Modifier.weight(1f))
            Tile("Market", "Analysis", "Orders nahi", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun Orb() {
    val t = rememberInfiniteTransition(label = "orb")
    val s by t.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "scale"
    )
    Box(
        Modifier
            .size(190.dp)
            .scale(s)
            .clip(CircleShape)
            .background(Brush.sweepGradient(listOf(Pink, Color(0xFFFFB3C4), Pink, Color(0xFFFF9DB5), Pink))),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(150.dp).clip(CircleShape).background(Color(0xFF1A1020)))
    }
}

@Composable
fun Pill(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .shadow(6.dp, RoundedCornerShape(26.dp))
            .background(Card, RoundedCornerShape(26.dp))
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
    }
}

@Composable
fun Tile(title: String, big: String, small: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .shadow(6.dp, RoundedCornerShape(30.dp))
            .background(Card, RoundedCornerShape(30.dp))
            .padding(14.dp)
    ) {
        Text(title, color = Sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(big, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text(small, color = Sub, fontSize = 12.sp)
    }
}
