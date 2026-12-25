package com.novadrive.launcher.ui

import android.app.DatePickerDialog
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.launcher.data.AppRepo
import com.novadrive.launcher.data.CarLogic
import com.novadrive.launcher.data.LyricsRepo
import com.novadrive.launcher.data.MX
import com.novadrive.launcher.data.Mant
import com.novadrive.launcher.data.Store
import com.novadrive.launcher.data.TripRepo
import com.novadrive.launcher.service.MediaRepo
import com.novadrive.launcher.service.NotifRepo
import com.novadrive.launcher.service.Speaker
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

enum class Screen { Home, Music, Avisos, MiAuto, Apps, Settings }

// ---------------------------------------------------------------- Música

@Composable
fun MusicScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val np by MediaRepo.now.collectAsState()
    val lines by LyricsRepo.lines.collectAsState()
    val status by LyricsRepo.status.collectAsState()
    val pos = livePosition(np)
    LaunchedEffect(np?.title, np?.artist) {
        val n = np
        if (n != null) LyricsRepo.load(n.title, n.artist, n.durationMs)
    }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Ahora suena", onBack) {
            Pill("Abrir Spotify", Modifier.height(48.dp), bg = C.Card, fg = C.Text2, fontSize = 15.sp) {
                AppRepo.launchOrStore(ctx, np?.pkg ?: AppRepo.SPOTIFY)
            }
        }
        Row(Modifier.fillMaxWidth().clip(R24).background(C.Card).padding(22.dp)) {
            AlbumArt(np, 200.dp)
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f).height(200.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(np?.title ?: "Nada sonando", color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(np?.artist, np?.album).filter { it.isNotBlank() }.joinToString(" · ")
                    Text(sub.ifBlank { "Abre Spotify y pon una canción" }, color = C.Muted, fontSize = 16.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                Column {
                    ProgressBar(pos, np?.durationMs ?: 0L)
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${fmtTime(pos)} / ${fmtTime(np?.durationMs ?: 0L)}", color = C.Muted, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        Controls()
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).clip(R24).background(C.Card).padding(24.dp)) {
            Label("LETRA")
            Spacer(Modifier.height(12.dp))
            val l = lines ?: emptyList()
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
                LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(l) { i, line ->
                        val current = i == idx
                        Text(
                            line.text.ifBlank { "♪" },
                            color = when {
                                current -> C.Text
                                i < idx -> C.Dim
                                else -> C.Muted
                            },
                            fontSize = if (current) 28.sp else 21.sp,
                            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                            lineHeight = if (current) 34.sp else 27.sp,
                        )
                    }
                }
            }
        }
        Text(
            "Próxima versión: tus playlists, radios y artistas de Spotify aquí mismo.",
            color = C.Dim, fontSize = 13.sp,
        )
    }
}

// ---------------------------------------------------------------- Avisos

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvisosScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val items by NotifRepo.items.collectAsState()
    val access by NotifRepo.access.collectAsState()
    var sent by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Avisos", onBack) {
            Pill("Borrar todo", Modifier.height(48.dp), bg = C.Card, fg = C.Text2, fontSize = 15.sp) { NotifRepo.clearAll() }
        }
        SwitchRow("Modo manejo", "Lee los mensajes en voz alta y sugiere respuestas rápidas", Store.driveMode.value) {
            Store.setDriveMode(it)
            if (!it) Speaker.stop()
        }
        sent?.let { Text(it, color = C.Green, fontSize = 15.sp) }
        if (!access) {
            InfoCard("Activa los avisos", "Toca aquí y activa NovaDrive en \"Acceso a notificaciones\".") {
                AppRepo.openSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
        } else if (items.isEmpty()) {
            InfoCard("Sin avisos nuevos", "Aquí verás tus mensajes de WhatsApp, correos y llamadas perdidas.") {}
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.key }) { n ->
                Column(Modifier.fillMaxWidth().clip(R20).background(C.Card).padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        AppIcon(n.pkg, n.app, 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(n.app, color = C.Muted, fontSize = 13.sp)
                                Spacer(Modifier.weight(1f))
                                Text(ago(n.time), color = C.Muted, fontSize = 13.sp)
                            }
                            Text(n.title, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(n.text, color = C.Text2, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        Modifier.padding(start = 58.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Pill("Leer en voz alta", Modifier.height(44.dp), bg = accent(), fg = C.Bg, bold = true, fontSize = 14.sp) {
                            Speaker.say(ctx, "${n.title}. ${n.text}")
                        }
                        if (n.reply != null) NotifRepo.quickReplies.forEach { r ->
                            Pill(r, Modifier.height(44.dp), fontSize = 14.sp) {
                                sent = if (NotifRepo.reply(ctx, n, r)) "Respuesta enviada a ${n.title}" else "No se pudo enviar la respuesta"
                            }
                        }
                        Pill("Abrir", Modifier.height(44.dp), fontSize = 14.sp) { NotifRepo.open(ctx, n) }
                        Pill("Descartar", Modifier.height(44.dp), fg = C.Muted, fontSize = 14.sp) { NotifRepo.dismiss(n) }
                    }
                }
            }
        }
    }
}

private fun ago(time: Long): String {
    val min = (System.currentTimeMillis() - time) / 60_000
    return when {
        min < 1 -> "ahora"
        min < 60 -> "hace $min min"
        min < 24 * 60 -> "hace ${min / 60} h"
        else -> "hace ${min / (24 * 60)} d"
    }
}

@Composable
fun InfoCard(title: String, text: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(R20).background(C.Card).clickable(onClick = onClick).padding(20.dp)) {
        Text(title, color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(text, color = C.Muted, fontSize = 15.sp)
    }
}

@Composable
fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(R20).background(C.Card).clickable { onChange(!checked) }.padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = C.Muted, fontSize = 14.sp)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent(), checkedThumbColor = C.Text),
        )
    }
}

// ---------------------------------------------------------------- Mi auto

@Composable
fun MiAutoScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val kmToday by TripRepo.kmToday.collectAsState()
    val total by TripRepo.totalKm.collectAsState()
    val odo = CarLogic.odometer(total)
    val nf = remember { NumberFormat.getIntegerInstance(MX) }
    var dialog by remember { mutableStateOf<DialogSpec?>(null) }

    fun pickDate(key: String, then: (() -> Unit)? = null) {
        val c = Calendar.getInstance()
        DatePickerDialog(ctx, { _, y, m, d ->
            Store.setDoc(key, String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d))
            then?.invoke()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { ScreenHeader("Mi auto", onBack) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat(Modifier.weight(1f), "HOY", String.format(Locale.US, "%.1f", kmToday), "km") {}
                Stat(Modifier.weight(1f), "ODÓMETRO", odo?.let { nf.format(it.toLong()) } ?: "Capturar", if (odo != null) "km" else "") {
                    dialog = DialogSpec("Kilometraje actual", listOf("Kilómetros que marca tu tablero" to (odo?.toLong()?.toString() ?: ""))) { v ->
                        v[0].replace(",", "").toDoubleOrNull()?.let { Store.setOdometer(it, TripRepo.totalKm.value) }
                    }
                }
            }
        }
        item {
            Section("DOCUMENTOS Y PAGOS") {
                CarLogic.docNames.forEach { (key, name) ->
                    val date = Store.docs[key]?.value.orEmpty()
                    val days = CarLogic.daysUntil(date)
                    val detail = when {
                        date.isBlank() -> "Toca para capturar la fecha"
                        key == "seguro" && Store.aseguradora.value.isNotBlank() -> "Vence el ${CarLogic.prettyDate(date)} · ${Store.aseguradora.value}"
                        key == "seguro" -> "Vence el ${CarLogic.prettyDate(date)}"
                        else -> "Fecha límite: ${CarLogic.prettyDate(date)}"
                    }
                    val (badge, color) = when {
                        days == null -> "Capturar" to C.Muted
                        days < 0 -> "Vencido" to C.Red
                        days == 0L -> "Hoy" to C.Orange
                        days <= 30 -> "En $days días" to C.Orange
                        key == "seguro" -> "Vigente" to C.Green
                        else -> "Al corriente" to C.Green
                    }
                    ListRow(name, detail, badge, color) {
                        if (key == "seguro") pickDate(key) {
                            dialog = DialogSpec("Aseguradora", listOf("Nombre de la aseguradora (opcional)" to Store.aseguradora.value), numeric = false) { v ->
                                Store.setAseguradora(v[0].trim())
                            }
                        } else pickDate(key)
                    }
                }
            }
        }
        item {
            Section("MANTENIMIENTO") {
                if (odo == null) Text("Captura el odómetro (arriba) para calcular cuánto falta para cada servicio.",
                    color = C.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 10.dp))
                Store.mant.forEachIndexed { i, m ->
                    val rem = CarLogic.remaining(m, odo)
                    val detail = when {
                        m.lastKm < 0 -> "Toca para capturar el último servicio · cada ${nf.format(m.interval)} km"
                        rem == null -> "Último a los ${nf.format(m.lastKm.toLong())} km"
                        rem < 0 -> "Pasado por ${nf.format((-rem).toLong())} km"
                        else -> "Faltan ${nf.format(rem.toLong())} km · cada ${nf.format(m.interval)} km"
                    }
                    val frac = if (rem == null) 0f else (1f - (rem / m.interval).toFloat()).coerceIn(0f, 1f)
                    val color = when {
                        rem == null -> C.Muted
                        rem < 0 -> C.Red
                        rem < 1000 -> C.Orange
                        else -> accent()
                    }
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            dialog = DialogSpec(
                                m.name,
                                listOf(
                                    "Kilometraje del último servicio" to (if (m.lastKm >= 0) m.lastKm.toLong().toString() else ""),
                                    "Cada cuántos km" to m.interval.toString(),
                                ),
                            ) { v ->
                                val last = v[0].replace(",", "").toDoubleOrNull() ?: m.lastKm
                                val every = v[1].replace(",", "").toIntOrNull()?.takeIf { it > 0 } ?: m.interval
                                Store.setMant(i, Mant(m.id, m.name, every, last))
                            }
                        }.padding(vertical = 14.dp),
                    ) {
                        Text(m.name, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        Text(detail, color = C.Muted, fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.Line)) {
                            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
                        }
                    }
                }
            }
        }
    }

    dialog?.let { spec -> InputDialog(spec) { dialog = null } }
}

@Composable
private fun Stat(modifier: Modifier, label: String, value: String, unit: String, onClick: () -> Unit) {
    Column(modifier.clip(R20).background(C.Card).clickable(onClick = onClick).padding(18.dp)) {
        Label(label)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = C.Text, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
            if (unit.isNotEmpty()) Text(" $unit", color = C.Muted, fontSize = 16.sp, modifier = Modifier.padding(bottom = 5.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(R24).background(C.Card).padding(horizontal = 20.dp, vertical = 8.dp)) {
        Box(Modifier.padding(top = 12.dp, bottom = 4.dp)) { Label(title) }
        content()
    }
}

@Composable
private fun ListRow(title: String, detail: String, badge: String, color: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = C.Muted, fontSize = 14.sp)
        }
        Text(
            badge, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.15f)).padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

class DialogSpec(
    val title: String,
    val fields: List<Pair<String, String>>,
    val numeric: Boolean = true,
    val onSave: (List<String>) -> Unit,
)

@Composable
private fun InputDialog(spec: DialogSpec, onClose: () -> Unit) {
    val values = remember(spec) { mutableStateListOf<String>().apply { addAll(spec.fields.map { it.second }) } }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = C.Card,
        title = { Text(spec.title, color = C.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                spec.fields.forEachIndexed { i, (label, _) ->
                    OutlinedTextField(
                        value = values[i], onValueChange = { values[i] = it },
                        label = { Text(label) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (spec.numeric) KeyboardType.Number else KeyboardType.Text),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { spec.onSave(values.toList()); onClose() }) { Text("Guardar", color = accent()) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar", color = C.Muted) } },
    )
}

// ---------------------------------------------------------------- Todas las apps / elegir app

@Composable
fun AppsScreen(title: String, onBack: () -> Unit, onPick: ((String) -> Unit)?) {
    val ctx = LocalContext.current
    val apps = remember { AppRepo.launchable(ctx) }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader(title, onBack)
        if (onPick != null) Text("Toca la app que quieres en este botón.", color = C.Muted, fontSize = 15.sp)
        LazyVerticalGrid(
            GridCells.Fixed(5),
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (onPick != null) item {
                AppCell(Modifier, "", "Quitar", onClick = { onPick("") })
            }
            items(apps, key = { it.pkg }) { app ->
                AppCell(Modifier, app.pkg, app.label, onClick = {
                    if (onPick != null) onPick(app.pkg) else AppRepo.launch(ctx, app.pkg)
                })
            }
        }
    }
}

// ---------------------------------------------------------------- Ajustes

@Composable
fun SettingsScreen(onBack: () -> Unit, pickPhoto: () -> Unit, askLocation: () -> Unit) {
    val ctx = LocalContext.current
    val notifAccess by NotifRepo.access.collectAsState()
    LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("Ajustes", onBack) }
        item { Label("PERMISOS") }
        item {
            InfoCard(
                if (notifAccess) "Acceso a notificaciones: activo" else "Acceso a notificaciones: apagado",
                "Necesario para ver tu música, la letra y tus avisos.",
            ) { AppRepo.openSettings(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
        }
        item { InfoCard("Ubicación", "Para el clima y los kilómetros del día.", askLocation) }
        item { Label("PANTALLA") }
        item { SwitchRow("Abrir Waze al encender", "Waze se abre solo cuando arranca la radio", Store.autoWaze.value) { Store.setAutoWaze(it) } }
        item { SwitchRow("Modo manejo", "Leer mensajes en voz alta", Store.driveMode.value) { Store.setDriveMode(it) } }
        item {
            Column(Modifier.fillMaxWidth().clip(R20).background(C.Card).padding(20.dp)) {
                Text("Color", color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Accents.forEach { c ->
                        val selected = Store.accent.value == c
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(Color(c))
                                .border(if (selected) 3.dp else 0.dp, C.Text, CircleShape)
                                .clickable { Store.setAccent(c) },
                        )
                    }
                }
            }
        }
        item { InfoCard("Foto del auto", "Elige una foto de tu Cruze de la galería.", pickPhoto) }
        item { InfoCard("Ajustes de Android", "Wi-Fi, Bluetooth, sonido y más.") { AppRepo.openSettings(ctx, Settings.ACTION_SETTINGS) } }
        item { InfoCard("Cambiar pantalla de inicio", "Para volver al launcher de la radio.") { AppRepo.openSettings(ctx, Settings.ACTION_HOME_SETTINGS) } }
        item { Text("NovaDrive · versión ${versionName(ctx)}", color = C.Dim, fontSize = 13.sp, modifier = Modifier.padding(8.dp)) }
    }
}

private fun versionName(ctx: android.content.Context): String = try {
    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
} catch (e: Exception) {
    ""
}
