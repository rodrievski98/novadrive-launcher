package com.novadrive.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.launcher.data.AppRepo
import com.novadrive.launcher.data.ImageCache
import com.novadrive.launcher.data.LyricLine
import com.novadrive.launcher.data.LyricsRepo
import com.novadrive.launcher.data.SpItem
import com.novadrive.launcher.data.SpotifyRepo
import com.novadrive.launcher.service.MediaRepo
import com.novadrive.launcher.service.NowPlaying
import kotlinx.coroutines.launch
import kotlin.math.max

/** Barra de la canción que se puede arrastrar para adelantar o regresar. */
@Composable
fun SeekBar(np: NowPlaying?, pos: Long) {
    val dur = (np?.durationMs ?: 0L).coerceAtLeast(1L)
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val value = if (dragging) dragValue else (pos.toFloat() / dur).coerceIn(0f, 1f)
    Column {
        Slider(
            value = value,
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = {
                MediaRepo.seekTo((dragValue * dur).toLong())
                dragging = false
            },
            enabled = np != null,
            colors = SliderDefaults.colors(
                thumbColor = C.Text, activeTrackColor = C.Text, inactiveTrackColor = C.Line,
            ),
            modifier = Modifier.fillMaxWidth().height(32.dp),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(fmtTime(if (dragging) (dragValue * dur).toLong() else pos), color = C.Muted, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(fmtTime(np?.durationMs ?: 0L), color = C.Muted, fontSize = 13.sp)
        }
    }
}

@Composable
fun MusicScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val np by MediaRepo.now.collectAsState()
    val pos = livePosition(np)
    var full by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("Letra") }
    LaunchedEffect(np?.title, np?.artist) {
        val n = np
        if (n != null) LyricsRepo.load(n.title, n.artist, n.durationMs)
    }

    if (full) {
        FullLyrics(np, pos) { full = false }
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Música", onBack) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIcon("⛶") { full = true }
                Pill("Abrir Spotify", Modifier.height(48.dp), bg = C.Card, fg = C.Text2, fontSize = 15.sp) {
                    AppRepo.launchOrStore(ctx, np?.pkg ?: AppRepo.SPOTIFY)
                }
            }
        }
        NowPlayingCard(np, pos)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Letra" to Icons.AutoMirrored.Filled.List, "Biblioteca" to Icons.Filled.Menu, "Buscar" to Icons.Filled.Search)
                .forEach { (name, icon) -> TabButton(name, icon, tab == name, Modifier.weight(1f)) { tab = name } }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (tab) {
                "Letra" -> LyricsPanel(pos, Modifier.fillMaxSize())
                "Biblioteca" -> LibraryPanel()
                else -> SearchPanel()
            }
        }
    }
}

@Composable
private fun RoundIcon(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(C.Card).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = C.Text, fontSize = 20.sp) }
}

@Composable
private fun TabButton(name: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val fg = if (selected) C.Bg else C.Text
    Row(
        modifier.height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (selected) C.Green else C.Card).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(name, color = fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NowPlayingCard(np: NowPlaying?, pos: Long) {
    val scope = rememberCoroutineScope()
    val logged by SpotifyRepo.loggedIn.collectAsState()
    var shuffle by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(R24).background(C.Card).padding(16.dp)) {
        AlbumArt(np, 128.dp)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f).height(128.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(np?.title ?: "Nada sonando", color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(np?.artist, np?.album).filter { it.isNotBlank() }.joinToString(" · ")
                Text(sub.ifBlank { "Elige algo en Biblioteca o Buscar" }, color = C.Muted, fontSize = 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SeekBar(np, pos)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (logged) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable {
                    shuffle = !shuffle
                    scope.launch { SpotifyRepo.setShuffle(shuffle) }
                },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Refresh, "Aleatorio", tint = if (shuffle) C.Green else C.Muted, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(10.dp))
        }
        Controls()
    }
}

@Composable
fun LyricsPanel(pos: Long, modifier: Modifier, big: Boolean = false) {
    val np by MediaRepo.now.collectAsState()
    val lines by LyricsRepo.lines.collectAsState()
    val status by LyricsRepo.status.collectAsState()
    val l: List<LyricLine> = lines ?: emptyList()
    Column(modifier.clip(R24).background(if (big) Color.Transparent else C.Card).padding(horizontal = 24.dp, vertical = 18.dp)) {
        if (np == null || l.isEmpty()) {
            Text(
                when {
                    np == null -> "Pon música para ver la letra."
                    status == "loading" -> "Buscando la letra…"
                    else -> "Letra no disponible para esta canción."
                },
                color = C.Muted, fontSize = 18.sp,
            )
        } else {
        val idx = currentIndex(l, pos)
        val state = rememberLazyListState()
        LaunchedEffect(idx) { if (idx >= 0) state.animateScrollToItem(max(0, idx - 2)) }
        LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(if (big) 22.dp else 14.dp)) {
            itemsIndexed(l) { i, line ->
                val current = i == idx
                Text(
                    line.text.ifBlank { "♪" },
                    color = when { current -> C.Text; i < idx -> C.Dim; else -> C.Muted },
                    fontSize = when { big && current -> 42.sp; big -> 28.sp; current -> 28.sp; else -> 20.sp },
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                    lineHeight = when { big && current -> 50.sp; big -> 34.sp; current -> 34.sp; else -> 26.sp },
                )
            }
        }
        }
    }
}

@Composable
private fun FullLyrics(np: NowPlaying?, pos: Long, onExit: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(np, 72.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(np?.title ?: "Nada sonando", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(np?.artist.orEmpty(), color = C.Muted, fontSize = 15.sp, maxLines = 1)
            }
            RoundIcon("✕", onExit)
        }
        LyricsPanel(pos, Modifier.fillMaxWidth().weight(1f), big = true)
        SeekBar(np, pos)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Controls() }
    }
}

// ---------------------------------------------------------------- Spotify: conexión

@Composable
private fun ConnectCard() {
    val ctx = LocalContext.current
    val status by SpotifyRepo.status.collectAsState()
    Column(Modifier.fillMaxWidth().clip(R24).background(C.Card).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!SpotifyRepo.hasClient) {
            Text("Falta configurar Spotify", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("Cuando registres la app en developer.spotify.com, el Client ID se agrega en la siguiente actualización.",
                color = C.Muted, fontSize = 15.sp)
        } else {
            Text("Conecta tu cuenta de Spotify", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("Se abrirá el navegador una sola vez para iniciar sesión. Después verás tu biblioteca aquí.",
                color = C.Muted, fontSize = 15.sp)
            Pill("Conectar", Modifier.height(56.dp), bg = C.Green, fg = C.Bg, bold = true) { SpotifyRepo.login(ctx) }
        }
        if (status.isNotBlank()) Text(status, color = C.Orange, fontSize = 14.sp)
    }
}

@Composable
private fun SpRow(item: SpItem, onClick: () -> Unit) {
    val img by produceState<ImageBitmap?>(null, item.image) { value = ImageCache.get(item.image) }
    Row(
        Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(16.dp)).background(C.Card).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)).background(C.Card2), contentAlignment = Alignment.Center) {
            val i = img
            if (i != null) Image(i, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text(if (item.uri == "liked") "♥" else "♪", color = C.Text2, fontSize = 22.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.sub, color = C.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LibraryPanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val logged by SpotifyRepo.loggedIn.collectAsState()
    if (!logged) { ConnectCard(); return }
    var filter by remember { mutableStateOf("Playlists") }
    val list by produceState<List<SpItem>?>(null, filter) { value = SpotifyRepo.library(filter) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Playlists", "Artistas", "Álbumes", "Podcasts").forEach { f ->
                val sel = f == filter
                Text(
                    f, color = if (sel) C.Bg else C.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (sel) C.Text else C.Card2)
                        .clickable { filter = f }.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
        val l = list
        when {
            l == null -> Text("Cargando…", color = C.Muted, fontSize = 16.sp)
            l.isEmpty() -> Text("No hay nada aquí todavía.", color = C.Muted, fontSize = 16.sp)
            else -> LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(l) { item -> SpRow(item) { scope.launch { SpotifyRepo.play(ctx, item) } } }
            }
        }
    }
}

@Composable
private fun SearchPanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val logged by SpotifyRepo.loggedIn.collectAsState()
    if (!logged) { ConnectCard(); return }
    var text by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SpItem>>(emptyList()) }
    var msg by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BigField(text, "Canción, artista o álbum", C.Green) { text = ""; results = emptyList() }
        if (msg.isNotEmpty()) Text(msg, color = C.Muted, fontSize = 15.sp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results) { item -> SpRow(item) { scope.launch { SpotifyRepo.play(ctx, item) } } }
        }
        BigKeyboard(
            onKey = { text += it },
            onBackspace = { text = text.dropLast(1) },
            onAction = {
                msg = "Buscando…"
                scope.launch {
                    results = SpotifyRepo.search(text)
                    msg = if (results.isEmpty()) "Sin resultados" else ""
                }
            },
        )
    }
}
