package com.novadrive.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.novadrive.launcher.R
import com.novadrive.launcher.data.AppRepo
import com.novadrive.launcher.data.Camera
import com.novadrive.launcher.data.CameraRepo
import com.novadrive.launcher.data.Keys
import com.novadrive.launcher.data.MapRepo
import com.novadrive.launcher.data.Place
import com.novadrive.launcher.data.Route
import com.novadrive.launcher.data.TripRepo
import com.novadrive.launcher.data.WeatherRepo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File
import java.util.Locale

/** Mosaicos de mapa desde una dirección con {z}/{x}/{y}. */
private class UrlTiles(name: String, private val tpl: String, maxZoom: Int) :
    OnlineTileSourceBase(name, 0, maxZoom, 256, ".png", arrayOf("https://tiles/")) {
    override fun getTileURLString(pMapTileIndex: Long): String = tpl
        .replace("{z}", MapTileIndex.getZoom(pMapTileIndex).toString())
        .replace("{x}", MapTileIndex.getX(pMapTileIndex).toString())
        .replace("{y}", MapTileIndex.getY(pMapTileIndex).toString())
}

/** Mapa oscuro con tráfico, incidentes, radares y ruta. */
private class MapHolder(private val ctx: Context) {
    val map: MapView = run {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = ctx.packageName
        cfg.osmdroidBasePath = File(ctx.filesDir, "osmdroid")
        cfg.osmdroidTileCache = File(ctx.cacheDir, "tiles")
        cfg.tileFileSystemCacheMaxBytes = 300L * 1024 * 1024
        cfg.tileFileSystemCacheTrimBytes = 250L * 1024 * 1024
        cfg.expirationOverrideDuration = 30L * 24 * 60 * 60 * 1000 // guardar el mapa 30 días: ahorra cuota
        MapView(ctx)
    }
    private val myLoc = MyLocationNewOverlay(GpsMyLocationProvider(ctx), map)
    private var traffic: TilesOverlay? = null
    private var incidents: TilesOverlay? = null
    private val camMarkers = ArrayList<Marker>()
    private var routeLine: Polyline? = null
    private var destMarker: Marker? = null

    init {
        // Mapa base oscuro de TomTom (CARTO ya pide llave propia).
        map.setTileSource(UrlTiles("tt-night", "https://api.tomtom.com/map/1/tile/basic/night/{z}/{x}/{y}.png?key=${Keys.TOMTOM}", 20))
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        map.isTilesScaledToDpi = true
        map.minZoomLevel = 4.0
        map.maxZoomLevel = 19.0
        map.overlayManager.tilesOverlay.setLoadingBackgroundColor(0xFF0F1216.toInt())
        map.overlayManager.tilesOverlay.setLoadingLineColor(0xFF0F1216.toInt())
        map.controller.setZoom(16.0)
        val last = TripRepo.lastLocation.value ?: WeatherRepo.lastKnown(ctx)
        map.controller.setCenter(if (last != null) GeoPoint(last.latitude, last.longitude) else GeoPoint(19.4326, -99.1332))
        myLoc.isDrawAccuracyEnabled = false
        try { myLoc.enableMyLocation() } catch (e: Exception) { }
        myLoc.enableFollowLocation()
        map.overlays.add(myLoc)
    }

    fun refreshTraffic() {
        if (Keys.TOMTOM.isBlank()) return
        traffic?.let { map.overlays.remove(it); it.onDetach(map) }
        incidents?.let { map.overlays.remove(it); it.onDetach(map) }
        val bucket = System.currentTimeMillis() / 300_000
        val flow = UrlTiles("tt-flow-$bucket",
            "https://api.tomtom.com/traffic/map/4/tile/flow/relative0-dark/{z}/{x}/{y}.png?key=${Keys.TOMTOM}&thickness=8", 18)
        val inc = UrlTiles("tt-inc-$bucket",
            "https://api.tomtom.com/traffic/map/4/tile/incidents/night/{z}/{x}/{y}.png?key=${Keys.TOMTOM}", 18)
        traffic = overlayOf(flow).also { map.overlays.add(0, it) }
        incidents = overlayOf(inc).also { map.overlays.add(1, it) }
        map.invalidate()
    }

    private fun overlayOf(src: UrlTiles) = TilesOverlay(MapTileProviderBasic(ctx, src), ctx).apply {
        setLoadingBackgroundColor(android.graphics.Color.TRANSPARENT)
        setLoadingLineColor(android.graphics.Color.TRANSPARENT)
    }

    fun setCameras(list: List<Camera>) {
        camMarkers.forEach { map.overlays.remove(it) }
        camMarkers.clear()
        val icon = ContextCompat.getDrawable(ctx, R.drawable.ic_camera)
        list.forEach { c ->
            val m = Marker(map).apply {
                position = GeoPoint(c.lat, c.lon)
                this.icon = icon
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ -> true }
            }
            camMarkers.add(m)
            map.overlays.add(m)
        }
        map.invalidate()
    }

    fun setRoute(r: Route?, color: Int) {
        routeLine?.let { map.overlays.remove(it) }
        destMarker?.let { map.overlays.remove(it) }
        routeLine = null; destMarker = null
        if (r != null && r.points.size > 1) {
            val pts = r.points.map { GeoPoint(it.first, it.second) }
            routeLine = Polyline(map).apply {
                setPoints(pts)
                outlinePaint.color = color
                outlinePaint.strokeWidth = 12f
                setOnClickListener { _, _, _ -> true }
            }.also { map.overlays.add(map.overlays.indexOf(myLoc).coerceAtLeast(0), it) }
            destMarker = Marker(map).apply {
                position = GeoPoint(r.dest.lat, r.dest.lon)
                icon = ContextCompat.getDrawable(ctx, R.drawable.ic_dest)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setOnMarkerClickListener { _, _ -> true }
            }.also { map.overlays.add(it) }
            myLoc.disableFollowLocation()
            map.post {
                try { map.zoomToBoundingBox(BoundingBox.fromGeoPoints(pts), true, 90) } catch (e: Exception) { }
            }
        }
        map.invalidate()
    }

    fun follow() {
        myLoc.enableFollowLocation()
        myLoc.myLocation?.let { map.controller.animateTo(it) }
    }

    fun zoom(delta: Double) = map.controller.setZoom((map.zoomLevelDouble + delta).coerceIn(4.0, 19.0))

    fun resume() { map.onResume(); try { myLoc.enableMyLocation() } catch (e: Exception) { } }
    fun pause() { myLoc.disableMyLocation(); map.onPause() }
}

@SuppressLint("MissingPermission")
@Composable
fun MapCard(modifier: Modifier, onSearch: () -> Unit) {
    val ctx = LocalContext.current
    val holder = remember { MapHolder(ctx) }
    val route by MapRepo.route.collectAsState()
    val speed by TripRepo.speedKmh.collectAsState()
    val km by TripRepo.kmToday.collectAsState()
    val loc by TripRepo.lastLocation.collectAsState()
    val cams by CameraRepo.cameras.collectAsState()
    val near by CameraRepo.nearby.collectAsState()
    val acc = accent()

    DisposableEffect(Unit) {
        holder.resume()
        onDispose { holder.pause(); holder.map.onDetach() }
    }
    LaunchedEffect(Unit) { while (true) { holder.refreshTraffic(); delay(5 * 60_000L) } }
    LaunchedEffect(loc?.let { (it.latitude * 20).toInt() to (it.longitude * 20).toInt() }) {
        loc?.let { CameraRepo.refreshIfNeeded(it) }
    }
    LaunchedEffect(cams) { holder.setCameras(cams) }
    LaunchedEffect(route, acc) { holder.setRoute(route, acc.toArgb()) }
    LaunchedEffect(route?.dest) {
        while (route != null) {
            delay(2 * 60_000L)
            val r = route ?: break
            TripRepo.lastLocation.value?.let { MapRepo.computeRoute(it, r.dest) }
        }
    }

    Box(modifier.clip(R24).background(Color(0xFF0F1216))) {
        AndroidView(factory = { holder.map }, modifier = Modifier.fillMaxSize())

        // Velocidad y kilómetros del día
        Column(
            Modifier.align(Alignment.TopStart).padding(14.dp).clip(RoundedCornerShape(16.dp))
                .background(C.Bg.copy(alpha = 0.88f)).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$speed", color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
                Text(" km/h", color = C.Soft, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(String.format(Locale.US, "%.1f km hoy", km), color = C.Muted, fontSize = 12.sp)
        }

        // Controles del mapa
        Column(Modifier.align(Alignment.TopEnd).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MapButton("+") { holder.zoom(1.0) }
            MapButton("−") { holder.zoom(-1.0) }
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(C.Bg.copy(alpha = 0.88f))
                    .clickable { holder.follow() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.LocationOn, "Centrar", tint = acc, modifier = Modifier.size(22.dp)) }
        }

        // Aviso de radar
        near?.let { (cam, dist) ->
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 14.dp).clip(RoundedCornerShape(16.dp))
                    .background(C.Orange).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("📷 Radar a $dist m", color = C.Bg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (cam.maxspeed.isNotBlank()) Text("  · ${cam.maxspeed} km/h", color = C.Bg, fontSize = 15.sp)
            }
        }

        // Abajo: ruta con hora de llegada, o búsqueda
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp)) {
            val r = route
            if (r != null) RouteCard(r, acc) else SearchRow(onSearch, acc)
        }

        Text(
            if (Keys.TOMTOM.isBlank()) "© TomTom" else "© TomTom · OpenStreetMap",
            color = C.Dim, fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 2.dp),
        )
    }
}

@Composable
private fun MapButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(C.Bg.copy(alpha = 0.88f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = C.Text, fontSize = 24.sp) }
}

@Composable
private fun SearchRow(onSearch: () -> Unit, acc: Color) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(16.dp)).background(C.Bg.copy(alpha = 0.9f))
                .clickable(onClick = onSearch).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = acc, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("¿A dónde vamos?", color = C.Text, fontSize = 17.sp)
        }
        Pill("Casa", Modifier.fillMaxSize().weight(0.38f), bg = C.Bg.copy(alpha = 0.9f), icon = Icons.Filled.Home, fontSize = 15.sp) {
            AppRepo.waze(ctx, "home")
        }
        Pill("Trabajo", Modifier.fillMaxSize().weight(0.45f), bg = C.Bg.copy(alpha = 0.9f), icon = Icons.Filled.Place, fontSize = 15.sp) {
            AppRepo.waze(ctx, "work")
        }
    }
}

@Composable
private fun RouteCard(r: Route, acc: Color) {
    val ctx = LocalContext.current
    val mins = (r.seconds + 59) / 60
    val time = if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"
    val dist = if (r.meters >= 1000) String.format(Locale.US, "%.1f km", r.meters / 1000.0) else "${r.meters} m"
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Bg.copy(alpha = 0.94f)).padding(14.dp)) {
        Text(r.dest.name, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text(if (r.arrival.isNotBlank()) "Llegas ${r.arrival}" else time, color = acc, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Text("  ·  $time  ·  $dist", color = C.Soft, fontSize = 16.sp)
        }
        if (r.delaySeconds >= 120) Text("+${r.delaySeconds / 60} min por tráfico", color = C.Orange, fontSize = 13.sp)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Ir con Waze", Modifier.weight(1f).height(52.dp), bg = acc, fg = C.Bg, bold = true) {
                AppRepo.wazeTo(ctx, r.dest.lat, r.dest.lon)
            }
            Pill("Quitar", Modifier.height(52.dp), bg = C.Card2) { MapRepo.clear() }
        }
    }
}

/** Pantalla para buscar destino con el teclado grande. */
@Composable
fun DestinoScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var msg by remember { mutableStateOf("") }
    val acc = accent()
    fun run() {
        msg = "Buscando…"
        scope.launch {
            results = MapRepo.search(text, TripRepo.lastLocation.value)
            msg = if (results.isEmpty()) "Sin resultados" else ""
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("¿A dónde vamos?", onBack)
        if (!MapRepo.hasKey) InfoCard("Falta la llave de TomTom", "Se agrega en la siguiente actualización. Mientras, usa Waze.") {}
        BigField(text, "Escribe un lugar o dirección", acc) { text = ""; results = emptyList() }
        if (msg.isNotEmpty()) Text(msg, color = C.Muted, fontSize = 15.sp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results) { p ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Card).clickable {
                        val here = TripRepo.lastLocation.value ?: WeatherRepo.lastKnown(ctx)
                        if (here != null) scope.launch { MapRepo.computeRoute(here, p) }
                        onBack()
                    }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Place, null, tint = acc, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p.address.isNotBlank() && p.address != p.name)
                            Text(p.address, color = C.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (p.distM > 0) Text(String.format(Locale.US, "%.1f km", p.distM / 1000), color = C.Soft, fontSize = 14.sp)
                }
            }
        }
        BigKeyboard(onKey = { text += it }, onBackspace = { text = text.dropLast(1) }, onAction = { run() }, actionColor = acc)
    }
}
