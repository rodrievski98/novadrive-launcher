package com.novadrive.launcher.data

import android.content.Context
import android.location.Location
import com.novadrive.launcher.service.Speaker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

data class Place(val name: String, val address: String, val lat: Double, val lon: Double, val distM: Double)

data class Route(
    val dest: Place,
    val meters: Int,
    val seconds: Int,
    val delaySeconds: Int,
    val arrival: String,
    val points: List<Pair<Double, Double>>,
)

data class Camera(val id: Long, val lat: Double, val lon: Double, val maxspeed: String)

/** Búsqueda de destinos y rutas con tráfico (TomTom). */
object MapRepo {
    val route = MutableStateFlow<Route?>(null)
    val routeError = MutableStateFlow("")

    val hasKey get() = Keys.TOMTOM.isNotBlank()

    suspend fun search(query: String, near: Location?): List<Place> = withContext(Dispatchers.IO) {
        if (!hasKey || query.isBlank()) return@withContext emptyList()
        val bias = near?.let { "&lat=${it.latitude}&lon=${it.longitude}" }.orEmpty()
        val url = "https://api.tomtom.com/search/2/search/${Http.enc(query)}.json?key=${Keys.TOMTOM}" +
            "&limit=8&language=es-MX&countrySet=MX&typeahead=false$bias"
        val r = Http.request("GET", url)
        if (r.code != 200) return@withContext emptyList()
        try {
            val arr = JSONObject(r.body).getJSONArray("results")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val addr = o.optJSONObject("address")?.optString("freeformAddress").orEmpty()
                val name = o.optJSONObject("poi")?.optString("name")?.ifBlank { null } ?: addr
                val pos = o.getJSONObject("position")
                Place(name, addr, pos.getDouble("lat"), pos.getDouble("lon"), o.optDouble("dist", -1.0))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun computeRoute(from: Location, dest: Place) = withContext(Dispatchers.IO) {
        if (!hasKey) return@withContext
        val url = "https://api.tomtom.com/routing/1/calculateRoute/" +
            "${from.latitude},${from.longitude}:${dest.lat},${dest.lon}/json?key=${Keys.TOMTOM}" +
            "&traffic=true&routeType=fastest&travelMode=car"
        val r = Http.request("GET", url)
        if (r.code != 200) {
            routeError.value = "No se pudo calcular la ruta"
            return@withContext
        }
        try {
            val rt = JSONObject(r.body).getJSONArray("routes").getJSONObject(0)
            val sum = rt.getJSONObject("summary")
            val pts = ArrayList<Pair<Double, Double>>()
            val legs = rt.getJSONArray("legs")
            for (l in 0 until legs.length()) {
                val p = legs.getJSONObject(l).getJSONArray("points")
                for (i in 0 until p.length()) {
                    val o = p.getJSONObject(i)
                    pts.add(o.getDouble("latitude") to o.getDouble("longitude"))
                }
            }
            route.value = Route(
                dest = dest,
                meters = sum.getInt("lengthInMeters"),
                seconds = sum.getInt("travelTimeInSeconds"),
                delaySeconds = sum.optInt("trafficDelayInSeconds", 0),
                arrival = hhmm(sum.optString("arrivalTime")),
                points = pts,
            )
            routeError.value = ""
        } catch (e: Exception) {
            routeError.value = "No se pudo calcular la ruta"
        }
    }

    fun clear() { route.value = null }

    private fun hhmm(iso: String): String = try {
        val d = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).parse(iso)
        if (d == null) "" else SimpleDateFormat("HH:mm", Locale.US).format(d)
    } catch (e: Exception) {
        ""
    }
}

/** Radares fijos y fotomultas marcados en OpenStreetMap. */
object CameraRepo {
    val cameras = MutableStateFlow<List<Camera>>(emptyList())
    /** Radar cercano para mostrar aviso en pantalla: distancia en metros. */
    val nearby = MutableStateFlow<Pair<Camera, Int>?>(null)

    private var lastFetch: Location? = null
    private var fetching = false
    private val warned = HashSet<Long>()
    var appContext: Context? = null

    suspend fun refreshIfNeeded(loc: Location) = withContext(Dispatchers.IO) {
        val lf = lastFetch
        if (fetching || (lf != null && lf.distanceTo(loc) < 5000)) return@withContext
        fetching = true
        try {
            val q = "[out:json][timeout:20];(node(around:20000,${loc.latitude},${loc.longitude})[highway=speed_camera];" +
                "node(around:20000,${loc.latitude},${loc.longitude})[enforcement=maxspeed];);out;"
            val r = Http.request("GET", "https://overpass-api.de/api/interpreter?data=${Http.enc(q)}")
            if (r.code == 200) {
                val arr = JSONObject(r.body).getJSONArray("elements")
                cameras.value = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.getJSONObject(i)
                    if (!o.has("lat")) return@mapNotNull null
                    Camera(o.getLong("id"), o.getDouble("lat"), o.getDouble("lon"),
                        o.optJSONObject("tags")?.optString("maxspeed").orEmpty())
                }
                lastFetch = loc
            }
        } catch (e: Exception) {
        } finally {
            fetching = false
        }
    }

    fun check(loc: Location) {
        var best: Pair<Camera, Int>? = null
        val tmp = FloatArray(1)
        for (c in cameras.value) {
            Location.distanceBetween(loc.latitude, loc.longitude, c.lat, c.lon, tmp)
            val d = tmp[0].toInt()
            if (d > 1200) warned.remove(c.id)
            if (d <= 500 && (best == null || d < best.second)) best = c to d
        }
        nearby.value = best
        val b = best ?: return
        if (warned.add(b.first.id)) {
            val limit = b.first.maxspeed.takeIf { it.isNotBlank() }?.let { ", límite $it" }.orEmpty()
            appContext?.let { Speaker.say(it, "Radar de velocidad a ${(b.second / 50) * 50 + 50} metros$limit") }
        }
    }
}
