package com.novadrive.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.launcher.data.AppRepo
import com.novadrive.launcher.data.Store

object C {
    val Bg = Color(0xFF0A0C0F)
    val Card = Color(0xFF14171C)
    val Card2 = Color(0xFF1D2128)
    val Line = Color(0xFF262B33)
    val Divider = Color(0xFF1F242B)
    val Text = Color(0xFFF2F4F7)
    val Text2 = Color(0xFFC9CFD6)
    val Soft = Color(0xFFA3ABB5)
    val Muted = Color(0xFF8A93A0)
    val Dim = Color(0xFF5C6570)
    val Sun = Color(0xFFF4C542)
    val Orange = Color(0xFFF4A259)
    val Green = Color(0xFF7CE38B)
    val Red = Color(0xFFFF7B72)
    val Ice = Color(0xFF9AD8FF)
}

val Accents = listOf(0xFF4CC9F0L, 0xFF7CE38B, 0xFFF4A259, 0xFFB79CFF)
val R24 = RoundedCornerShape(24.dp)
val R20 = RoundedCornerShape(20.dp)
val R16 = RoundedCornerShape(16.dp)

@Composable
fun accent(): Color = Color(Store.accent.value)

@Composable
fun Label(text: String, color: Color = C.Muted) =
    Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)

@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    bg: Color = C.Card2,
    fg: Color = C.Text,
    icon: ImageVector? = null,
    bold: Boolean = false,
    fontSize: TextUnit = 16.sp,
    onClick: () -> Unit,
) {
    Row(
        modifier.clip(R16).background(bg).clickable(onClick = onClick).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, fontSize = fontSize, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().height(52.dp)) {
        Row(
            Modifier.align(Alignment.CenterStart).height(48.dp).clip(RoundedCornerShape(24.dp)).background(C.Card)
                .clickable(onClick = onBack).padding(start = 12.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = C.Text2, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Inicio", color = C.Text2, fontSize = 16.sp)
        }
        Text(title, Modifier.align(Alignment.Center), color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        if (action != null) Box(Modifier.align(Alignment.CenterEnd)) { action() }
    }
}

@Composable
fun AppIcon(pkg: String, fallback: String, size: Dp) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) { if (pkg.isEmpty()) null else AppRepo.icon(ctx, pkg) }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(C.Card2), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.size(size * 0.74f))
        else Text(if (pkg.isEmpty()) "+" else fallback.take(1), color = C.Text2, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

enum class Transport { PREV, PLAY, PAUSE, NEXT }

@Composable
fun TransportIcon(kind: Transport, color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        fun tri(a: Offset, b: Offset, c: Offset) {
            val p = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() }
            drawPath(p, color)
        }
        when (kind) {
            Transport.PLAY -> tri(Offset(w * 0.28f, w * 0.18f), Offset(w * 0.28f, w * 0.82f), Offset(w * 0.84f, w * 0.5f))
            Transport.PAUSE -> {
                drawRect(color, Offset(w * 0.24f, w * 0.18f), Size(w * 0.18f, w * 0.64f))
                drawRect(color, Offset(w * 0.58f, w * 0.18f), Size(w * 0.18f, w * 0.64f))
            }
            Transport.PREV -> {
                drawRect(color, Offset(w * 0.2f, w * 0.2f), Size(w * 0.1f, w * 0.6f))
                tri(Offset(w * 0.82f, w * 0.2f), Offset(w * 0.82f, w * 0.8f), Offset(w * 0.34f, w * 0.5f))
            }
            Transport.NEXT -> {
                drawRect(color, Offset(w * 0.7f, w * 0.2f), Size(w * 0.1f, w * 0.6f))
                tri(Offset(w * 0.18f, w * 0.2f), Offset(w * 0.18f, w * 0.8f), Offset(w * 0.66f, w * 0.5f))
            }
        }
    }
}

@Composable
fun TransportButton(kind: Transport, big: Boolean = false, onClick: () -> Unit) {
    val s = if (big) 56.dp else 48.dp
    Box(
        Modifier.size(s).clip(CircleShape).background(if (big) C.Text else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        TransportIcon(kind, if (big) C.Bg else C.Text2, if (big) 22.dp else 24.dp)
    }
}
