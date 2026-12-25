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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.launcher.data.AppRepo
import com.novadrive.launcher.data.CarLogic
import com.novadrive.launcher.data.CarPhoto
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
import java.util.Locale

@Composable
fun HomeScreen(nav: (Screen) -> Unit, pickSlot: (Int) -> Unit, pickPhoto: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header { nav(Screen.Settings) }
        CarCard(pickPhoto)
        WazeCard()
        MusicCard(Modifier.fillMaxWidth().weight(1f)) { nav(Screen.Music) }
        QuoteCard()
        CarRow { nav(Screen.MiAuto) }
        NotifRow(onOpen = { nav(Screen.Avisos) }, pickPhone = { pickSlot(PHONE_SLOT) })
        AppsRow(pickSlot) { nav(Screen.Apps) }
    }
}

const val PHONE_SLOT = -1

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
    val date = SimpleDateFormat("EEE, d MMM", MX).format(now).replace(".", "").replaceFirstChar { it.uppercase() }
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(time, color = C.Text, fontSize = 40.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1).sp)
        Spacer(Modifier.width(12.dp))
        Text(date, color = C.Muted, fontSize = 15.sp)
        Spacer(Modifier.weight(1f))
        w?.let { weather ->
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).background(C.Card).padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WeatherIcon(weather.sky, 34.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("${weather.temp} °C", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    val sub = listOf(weather.text, weather.city).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) Text(sub, color = C.Muted, fontSize = 12.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.width(14.dp))
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(C.Card).clickable(onClick = onSettings),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Settings, "Ajustes", tint = C.Text2, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun CarCard(pickPhoto: () -> Unit) {
    val ctx = LocalContext.current
    val version = Store.photoVersion.intValue
    val photo = remember(version) { CarPhoto.load(ctx) }
    val km by TripRepo.kmToday.collectAsState()
    Row(Modifier.fillMaxWidth().height(150.dp).clip(R24).background(C.Card)) {
        Box(
            Modifier.width(250.dp).fillMaxHeight().background(Color(0xFF1A1E24)).clickable(onClick = pickPhoto),
            contentAlignment = Alignment.Center,
        ) {
            if (photo != null) Image(photo, "Tu auto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text("Toca para poner\nla foto de tu Cruze", color = C.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Chevrolet Cruze", color = C.Text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                Text("LT · 2012", color = C.Soft, fontSize = 14.sp)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Column {
                    Label("RECORRIDO HOY")
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(String.format(Locale.US, "%.1f", km), color = accent(), fontSize = 38.sp, fontWeight = FontWeight.SemiBold)
                        Text(" km", color = C.Muted, fontSize = 16.sp, modifier = Modifier.padding(bottom = 7.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("Se reinicia\na medianoche", color = C.Muted, fontSize = 13.sp, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun WazeCard() {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxWidth().height(132.dp).clip(R24).background(C.Card).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("WAZE")
            Spacer(Modifier.weight(1f))
            Text(
                if (Store.autoWaze.value) "Se abre solo al encender la pantalla" else "Apertura automática apagada",
                color = C.Muted, fontSize = 13.sp,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Casa", Modifier.weight(1f).height(56.dp), icon = Icons.Filled.Home) { AppRepo.waze(ctx, "home") }
            Pill("Trabajo", Modifier.weight(1f).height(56.dp), icon = Icons.Filled.Place) { AppRepo.waze(ctx, "work") }
            Pill("Abrir Waze", Modifier.weight(1.4f).height(56.dp), bg = accent(), fg = C.Bg, icon = Icons.Filled.LocationOn, bold = true) {
                AppRepo.waze(ctx)
            }
        }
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
fun AlbumArt(np: NowPlaying?, size: androidx.compose.ui.unit.Dp) {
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
        Column(
            Modifier.width(330.dp).fillMaxHeight().padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(np, 88.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    val pkg = np?.pkg
                    val source = remember(pkg) { pkg?.let { AppRepo.label(ctx, it) }?.uppercase() ?: "MÚSICA" }
                    Label(source, C.Green)
                    Text(np?.title ?: "Nada sonando", color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(np?.artist ?: "Toca ▶ o abre Spotify", color = C.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column {
                ProgressBar(pos, np?.durationMs ?: 0L)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(fmtTime(pos), color = C.Muted, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text(fmtTime(np?.durationMs ?: 0L), color = C.Muted, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (np == null) Pill("Abrir Spotify", Modifier.height(48.dp)) { AppRepo.launchOrStore(ctx, AppRepo.SPOTIFY) }
                else Controls()
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(C.Divider))
        Column(
            Modifier.weight(1f).fillMaxHeight().padding(horizontal = 22.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            Label("LETRA")
            val l = lines
            when {
                np == null -> Text("Pon música para ver la letra aquí.", color = C.Muted, fontSize = 16.sp)
                status == "loading" -> Text("Buscando la letra…", color = C.Muted, fontSize = 16.sp)
                l.isNullOrEmpty() -> Text("Letra no disponible para esta canción.", color = C.Muted, fontSize = 16.sp)
                else -> {
                    val ll: List<LyricLine> = l ?: emptyList()
                    val i = currentIndex(ll, pos)
                    LyricRow(ll.getOrNull(i - 1)?.text, 15, C.Dim)
                    Text(ll.getOrNull(i)?.text?.ifBlank { "♪" } ?: "♪", color = C.Text, fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold, lineHeight = 28.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    LyricRow(ll.getOrNull(i + 1)?.text, 15, C.Muted)
                    LyricRow(ll.getOrNull(i + 2)?.text, 15, C.Dim)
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
private fun QuoteCard() {
    val (q, author) = remember { Quotes.today() }
    Column(
        Modifier.fillMaxWidth().height(88.dp).clip(R24).background(C.Card).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("“$q”", color = C.Text, fontSize = 20.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 25.sp)
        Spacer(Modifier.height(4.dp))
        Text("$author · Frase del día", color = C.Muted, fontSize = 13.sp)
    }
}

@Composable
private fun CarRow(onOpen: () -> Unit) {
    val total by TripRepo.totalKm.collectAsState()
    val pending = CarLogic.pendingCount(total)
    val seguroDays = CarLogic.daysUntil(Store.docs["seguro"]?.value.orEmpty())
    val (seguroText, seguroColor) = when {
        seguroDays == null -> "Captura tu seguro" to C.Text2
        seguroDays < 0 -> "Seguro vencido" to C.Red
        seguroDays <= 30 -> "Seguro: $seguroDays días" to C.Orange
        else -> "Seguro vigente" to C.Green
    }
    Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pill("Mantenimiento", Modifier.weight(1f).fillMaxHeight(), bg = C.Card, fg = C.Text2, icon = Icons.Filled.Build, fontSize = 14.sp, onClick = onOpen)
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Pill("Recordatorios", Modifier.fillMaxSize(), bg = C.Card, fg = C.Text2, icon = Icons.Filled.DateRange, fontSize = 14.sp, onClick = onOpen)
            if (pending > 0) Badge(pending, C.Orange, Modifier.align(Alignment.TopEnd).offset(x = (-10).dp, y = 8.dp))
        }
        Pill(seguroText, Modifier.weight(1f).fillMaxHeight(), bg = C.Card, fg = seguroColor, icon = Icons.Filled.CheckCircle, fontSize = 14.sp, onClick = onOpen)
    }
}

@Composable
fun Badge(n: Int, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(22.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(if (n > 9) "9+" else "$n", color = C.Bg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NotifRow(onOpen: () -> Unit, pickPhone: () -> Unit) {
    val ctx = LocalContext.current
    val items by NotifRepo.items.collectAsState()
    val access by NotifRepo.access.collectAsState()
    val latest = items.firstOrNull()
    Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(C.Card).clickable {
                if (access) onOpen() else AppRepo.openSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(C.Card2), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Notifications, null, tint = C.Text2, modifier = Modifier.size(20.dp))
                }
                if (items.isNotEmpty()) Badge(items.size, accent(), Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                when {
                    !access -> {
                        Text("Avisos desactivados", color = C.Muted, fontSize = 13.sp)
                        Text("Toca para activarlos", color = C.Text, fontSize = 16.sp)
                    }
                    latest == null -> {
                        Text("Avisos", color = C.Muted, fontSize = 13.sp)
                        Text("Sin avisos nuevos", color = C.Text, fontSize = 16.sp)
                    }
                    else -> {
                        Text("${latest.app} · ${latest.title}", color = C.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(latest.text, color = C.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (access && latest != null) Text("Ver avisos", color = accent(), fontSize = 13.sp)
        }
        Row(
            Modifier.width(150.dp).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(C.Card).combinedClickable(
                onClick = { if (!AppRepo.launch(ctx, Store.phonePkg.value)) pickPhone() },
                onLongClick = pickPhone,
            ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Phone, null, tint = C.Green, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Teléfono", color = C.Text, fontSize = 15.sp)
        }
    }
}

@Composable
private fun AppsRow(pickSlot: (Int) -> Unit, openAll: () -> Unit) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(R24).background(C.Card).padding(vertical = 16.dp, horizontal = 8.dp),
    ) {
        Store.slots.forEachIndexed { i, pkg ->
            val name = if (pkg.isEmpty()) Store.slotNames[i] else AppRepo.label(ctx, pkg) ?: Store.slotNames[i]
            AppCell(Modifier.weight(1f), pkg, name,
                onClick = { if (pkg.isEmpty()) pickSlot(i) else AppRepo.launchOrStore(ctx, pkg) },
                onLong = { pickSlot(i) })
        }
        Column(Modifier.weight(1f).clickable(onClick = openAll), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(C.Card2), contentAlignment = Alignment.Center) {
                Text("⋯", color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(7.dp))
            Text("Todas", color = C.Text2, fontSize = 12.sp)
        }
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
