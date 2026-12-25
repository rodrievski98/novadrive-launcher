@file:OptIn(ExperimentalFoundationApi::class)

package com.novadrive.launcher.ui

import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.launcher.data.AppRepo
import com.novadrive.launcher.data.LyricLine
import com.novadrive.launcher.data.LyricsRepo
import com.novadrive.launcher.data.MX
import com.novadrive.launcher.data.Quotes
import com.novadrive.launcher.data.Store
import com.novadrive.launcher.data.TripRepo
import com.novadrive.launcher.data.WeatherRepo
import com.novadrive.launcher.service.MediaRepo
import com.novadrive.launcher.service.NotifRepo
import com.novadrive.launcher.service.NowPlaying
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date

const val PHONE_SLOT = -1
const val AA_SLOT = -2

@Composable
fun HomeScreen(nav: (Screen) -> Unit, pickSlot: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Header { nav(Screen.Settings) }
        QuoteLine()
        MapCard(Modifier.fillMaxWidth().weight(1f)) { nav(Screen.Destino) }
        MusicCard(Modifier.fillMaxWidth().height(200.dp)) { nav(Screen.Music) }
        Dock(nav, pickSlot)
    }
}

@Composable
private fun Header(onSettings: () -> Unit) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            TripRepo.checkDay()
            delay(5000)
        }
    }
    val w by WeatherRepo.state.collectAsState()
    val time = SimpleDateFormat("HH:mm", MX).format(now)
    val date = SimpleDateFormat("EEEE, d 'de' MMMM", MX).format(now).replaceFirstChar { it.uppercase() }
    Row(Modifier.fillMaxWidth().height(98.dp), verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(time, color = C.Text, fontSize = 62.sp, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp, lineHeight = 66.sp)
            Text(date, color = C.Muted, fontSize = 16.sp, lineHeight = 20.sp)
        }
        Spacer(Modifier.weight(1f))
        w?.let { weather ->
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).background(C.Card).padding(start = 12.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WeatherIcon(weather.sky, 52.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("${weather.temp} °C", color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, lineHeight = 36.sp)
                    val sub = listOf(weather.text, weather.city).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) Text(sub, color = C.Muted, fontSize = 13.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.width(12.dp))
        }
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(C.Card).clickable(onClick = onSettings),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Settings, "Ajustes", tint = C.Text2, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
private fun QuoteLine() {
    val (q, author) = remember { Quotes.today() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("“$q”", color = C.Soft, fontSize = 15.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text("  — $author", color = C.Dim, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
fun livePosition(np: NowPlaying?): Long {
    var p by remember { mutableLongStateOf(0L) }
    LaunchedEffect(np) {
        while (true) {
            p = np?.positionNow() ?: 0L
            delay(250)
        }
    }
    return p
}

fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
fun AlbumArt(np: NowPlaying?, size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A2F38)), contentAlignment = Alignment.Center) {
        val art = np?.art
        if (art != null) Image(art, "Portada", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else TransportIcon(Transport.PLAY, C.Muted, size / 3)
    }
}

@Composable
fun ProgressBar(pos: Long, dur: Long) {
    val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(C.Line)) {
        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(C.Text))
    }
}

@Composable
fun Controls() {
    val np by MediaRepo.now.collectAsState()
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        TransportButton(Transport.PREV) { MediaRepo.prev() }
        TransportButton(if (np?.playing == true) Transport.PAUSE else Transport.PLAY, big = true) { MediaRepo.toggle() }
        TransportButton(Transport.NEXT) { MediaRepo.next() }
    }
}

fun currentIndex(lines: List<LyricLine>?, pos: Long): Int =
    lines?.indexOfLast { it.ms <= pos + 300 } ?: -1

@Composable
private fun MusicCard(modifier: Modifier, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val np by MediaRepo.now.collectAsState()
    val access by MediaRepo.hasAccess.collectAsState()
    val lines by LyricsRepo.lines.collectAsState()
    val status by LyricsRepo.status.collectAsState()
    val pos = livePosition(np)
    LaunchedEffect(np?.title, np?.artist) {
        val n = np
        if (n != null) LyricsRepo.load(n.title, n.artist, n.durationMs)
    }

    if (!access) {
        Column(
            modifier.clip(R24).background(C.Card).clickable {
                AppRepo.openSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }.padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Label("MÚSICA")
            Spacer(Modifier.height(8.dp))
            Text("Activa el permiso para ver tu música y tus avisos", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("Toca aquí y activa NovaDrive en \"Acceso a notificaciones\".", color = accent(), fontSize = 15.sp)
        }
        return
    }

    Row(modifier.clip(R24).background(C.Card).clickable(onClick = onOpen)) {
        Column(Modifier.width(300.dp).fillMaxHeight().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(np, 76.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    val pkg = np?.pkg
                    val source = remember(pkg) { pkg?.let { AppRepo.label(ctx, it) }?.uppercase() ?: "MÚSICA" }
                    Label(source, C.Green)
                    Text(np?.title ?: "Nada sonando", color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(np?.artist ?: "Toca para elegir música", color = C.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            ProgressBar(pos, np?.durationMs ?: 0L)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (np == null) Pill("Abrir Spotify", Modifier.height(48.dp)) { AppRepo.launchOrStore(ctx, AppRepo.SPOTIFY) }
                else Controls()
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(C.Divider))
        Column(
            Modifier.weight(1f).fillMaxHeight().padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            val l = lines ?: emptyList()
            when {
                np == null -> Text("Pon música para ver la letra aquí.", color = C.Muted, fontSize = 16.sp)
                status == "loading" -> Text("Buscando la letra…", color = C.Muted, fontSize = 16.sp)
                l.isEmpty() -> Text("Letra no disponible para esta canción.", color = C.Muted, fontSize = 16.sp)
                else -> {
                    val i = currentIndex(l, pos)
                    LyricRow(l.getOrNull(i - 1)?.text, 14, C.Dim)
                    Text(l.getOrNull(i)?.text?.ifBlank { "♪" } ?: "♪", color = C.Text, fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold, lineHeight = 29.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    LyricRow(l.getOrNull(i + 1)?.text, 15, C.Muted)
                    LyricRow(l.getOrNull(i + 2)?.text, 14, C.Dim)
                }
            }
        }
    }
}

@Composable
private fun LyricRow(text: String?, size: Int, color: Color) {
    if (text != null) Text(text.ifBlank { "♪" }, color = color, fontSize = size.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Dock(nav: (Screen) -> Unit, pickSlot: (Int) -> Unit) {
    val ctx = LocalContext.current
    val items by NotifRepo.items.collectAsState()
    val access by NotifRepo.access.collectAsState()
    Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DockButton("Apps", GridIcon, C.Text2, Modifier.weight(1f)) { nav(Screen.Apps) }
        DockButton("NovaSound", EqIcon, Color(0xFFB79CFF), Modifier.weight(1.2f)) { nav(Screen.Sound) }
        Box(Modifier.weight(1f)) {
            DockButton("Avisos", Icons.Filled.Notifications, C.Orange, Modifier.fillMaxSize()) {
                if (access) nav(Screen.Avisos) else AppRepo.openSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
            if (items.isNotEmpty()) Badge(items.size, accent(), Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = 6.dp))
        }
        DockButton("Teléfono", Icons.Filled.Phone, C.Green, Modifier.weight(1.1f), onLong = { pickSlot(PHONE_SLOT) }) {
            if (!AppRepo.launch(ctx, Store.phonePkg.value)) pickSlot(PHONE_SLOT)
        }
        DockButton("Android Auto", Icons.Filled.Star, accent(), Modifier.weight(1.4f), onLong = { pickSlot(AA_SLOT) }) {
            if (!AppRepo.launch(ctx, Store.aaPkg.value)) pickSlot(AA_SLOT)
        }
    }
}

private val GridIcon: ImageVector? = null
private val EqIcon: ImageVector? = null

@Composable
private fun DockButton(
    label: String,
    icon: ImageVector?,
    tint: Color,
    modifier: Modifier,
    onLong: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(C.Card).combinedClickable(onClick = onClick, onLongClick = onLong),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        else Text(if (label == "Apps") "⋯" else "≋", color = tint, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        Text(label, color = C.Text, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
fun Badge(n: Int, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(22.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(if (n > 9) "9+" else "$n", color = C.Bg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun AppCell(modifier: Modifier, pkg: String, name: String, onClick: () -> Unit, onLong: (() -> Unit)? = null) {
    Column(
        modifier.combinedClickable(onClick = onClick, onLongClick = onLong),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(pkg, name, 54.dp)
        Spacer(Modifier.height(7.dp))
        Text(name, color = C.Text2, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
