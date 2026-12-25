package com.novadrive.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Teclado grande propio, fácil de usar en el auto. */
@Composable
fun BigKeyboard(
    onKey: (String) -> Unit,
    onBackspace: () -> Unit,
    onAction: () -> Unit,
    actionLabel: String = "Buscar",
    actionColor: Color = C.Green,
) {
    var numbers by remember { mutableStateOf(false) }
    val rows = if (numbers) listOf("1234567890", "@#\$&-+()/", ".,?!'\":") else listOf("qwertyuiop", "asdfghjklñ", "zxcvbnm")
    Column(
        Modifier.fillMaxWidth().clip(R20).background(C.Card).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                r.forEach { c -> Key(c.toString(), Modifier.weight(1f)) { onKey(c.toString()) } }
                if (i == 2) Key("⌫", Modifier.weight(1.5f), C.Card2) { onBackspace() }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Key(if (numbers) "abc" else "123", Modifier.weight(1.4f), C.Card2) { numbers = !numbers }
            Key("espacio", Modifier.weight(4f)) { onKey(" ") }
            Box(
                Modifier.weight(2.2f).height(58.dp).clip(RoundedCornerShape(12.dp)).background(actionColor).clickable(onClick = onAction),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, tint = C.Bg, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(actionLabel, color = C.Bg, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun Key(label: String, modifier: Modifier, bg: Color = C.Line, onClick: () -> Unit) {
    Box(
        modifier.height(58.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = C.Text, fontSize = if (label.length > 1) 18.sp else 24.sp, fontWeight = FontWeight.Medium)
    }
}

/** Campo de texto que se escribe con el teclado grande. */
@Composable
fun BigField(text: String, placeholder: String, accent: Color, onClear: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(16.dp)).background(C.Card)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, tint = accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            if (text.isEmpty()) placeholder else "$text|",
            color = if (text.isEmpty()) C.Muted else C.Text,
            fontSize = 22.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        if (text.isNotEmpty()) Text("Borrar", color = C.Muted, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onClear).padding(8.dp))
    }
}
