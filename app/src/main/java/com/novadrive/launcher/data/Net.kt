package com.novadrive.launcher.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

val MX: Locale = Locale("es", "MX")

object Http {
    fun get(url: String): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "NovaDrive Launcher 1.0 (https://github.com/rodrievski98/novadrive-launcher)")
        if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
    } catch (e: Exception) {
        null
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    data class Resp(val code: Int, val body: String)

    /** Petición genérica: método, encabezados y cuerpo opcional. */
    fun request(method: String, url: String, headers: Map<String, String> = emptyMap(), body: String? = null,
                contentType: String = "application/json"): Resp = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 10000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "NovaDrive Launcher 1.1 (https://github.com/rodrievski98/novadrive-launcher)")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", contentType)
            c.outputStream.use { it.write(body.toByteArray()) }
        } else if (method == "PUT" || method == "POST") {
            c.doOutput = true
            c.setRequestProperty("Content-Length", "0")
            c.outputStream.use { }
        }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        Resp(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
    } catch (e: Exception) {
        Resp(-1, e.message.orEmpty())
    }

    fun form(vararg pairs: Pair<String, String>): String = pairs.joinToString("&") { "${enc(it.first)}=${enc(it.second)}" }
}

// ---------------- Clima (Open-Meteo, gratis y sin clave) ----------------

enum class Sky { HOT, MILD, COLD, RAIN }

data class Weather(val temp: Int, val code: Int, val city: String) {
    val sky: Sky
        get() = when {
            code in 51..67 || code in 80..82 || code >= 95 -> Sky.RAIN
            code in 71..77 || code == 85 || code == 86 -> Sky.COLD
            temp >= 25 -> Sky.HOT
            temp <= 14 -> Sky.COLD
            else -> Sky.MILD
        }
    val text: String
        get() = when (code) {
            0 -> "Despejado"
            1, 2 -> "Parcialmente nublado"
            3 -> "Nublado"
            45, 48 -> "Niebla"
            in 51..57 -> "Llovizna"
            in 61..67, in 80..82 -> "Lluvia"
            in 71..77, 85, 86 -> "Nieve"
            in 95..99 -> "Tormenta"
            else -> ""
        }
}

object WeatherRepo {
    val state = MutableStateFlow<Weather?>(null)

    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        val loc = TripRepo.lastLocation.value ?: lastKnown(ctx) ?: return@withContext
        val body = Http.get(
            "https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                "&current=temperature_2m,weather_code&timezone=auto"
        ) ?: return@withContext
        try {
            val cur = JSONObject(body).getJSONObject("current")
            val city = cityOf(ctx, loc) ?: state.value?.city.orEmpty()
            state.value = Weather(cur.getDouble("temperature_2m").roundToInt(), cur.getInt("weather_code"), city)
        } catch (e: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun cityOf(ctx: Context, loc: Location): String? = try {
        Geocoder(ctx, MX).getFromLocation(loc.latitude, loc.longitude, 1)
            ?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
    } catch (e: Exception) {
        null
    }

    @SuppressLint("MissingPermission")
    fun lastKnown(ctx: Context): Location? {
        if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ctx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (e: Exception) { null } }
            .maxByOrNull { it.time }
    }
}

// ---------------- Letras sincronizadas (LRCLIB) ----------------

data class LyricLine(val ms: Long, val text: String)

object LyricsRepo {
    /** null = sin canción; lista vacía = sin letra. */
    val lines = MutableStateFlow<List<LyricLine>?>(null)
    val status = MutableStateFlow("idle") // idle, loading, ok, none
    @Volatile private var currentKey = ""

    suspend fun load(rawTitle: String, rawArtist: String, durationMs: Long) {
        val key = "$rawTitle|$rawArtist"
        if (key == currentKey) return
        currentKey = key
        lines.value = null
        if (rawTitle.isBlank()) { status.value = "idle"; return }
        status.value = "loading"
        val title = rawTitle.substringBefore(" - ")
            .replace(Regex("\\s*[(\\[](feat|ft|with|con)\\.?[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE), "").trim()
        val artist = rawArtist.substringBefore(",").substringBefore(" & ").trim()
        val result = withContext(Dispatchers.IO) {
            val base = "https://lrclib.net/api/get?track_name=${Http.enc(title)}&artist_name=${Http.enc(artist)}"
            val tries = if (durationMs > 0) listOf("$base&duration=${durationMs / 1000}", base) else listOf(base)
            var synced: String? = null
            for (u in tries) {
                synced = Http.get(u)?.let { runCatching { syncedOf(JSONObject(it)) }.getOrNull() }
                if (synced != null) break
            }
            if (synced == null) {
                val arr = Http.get("https://lrclib.net/api/search?track_name=${Http.enc(title)}&artist_name=${Http.enc(artist)}")
                    ?.let { runCatching { JSONArray(it) }.getOrNull() }
                if (arr != null) for (i in 0 until arr.length()) {
                    synced = runCatching { syncedOf(arr.getJSONObject(i)) }.getOrNull()
                    if (synced != null) break
                }
            }
            synced?.let { parse(it) } ?: emptyList()
        }
        if (currentKey != key) return
        lines.value = result
        status.value = if (result.isEmpty()) "none" else "ok"
    }

    private fun syncedOf(o: JSONObject): String? =
        if (o.isNull("syncedLyrics")) null else o.optString("syncedLyrics").ifBlank { null }

    private val lineRe = Regex("""^\[(\d+):(\d+)(?:[.:](\d+))?](.*)$""")

    fun parse(lrc: String): List<LyricLine> = lrc.lines().mapNotNull { raw ->
        val m = lineRe.find(raw.trim()) ?: return@mapNotNull null
        val (mm, ss, frac, text) = m.destructured
        val fracMs = when (frac.length) {
            0 -> 0
            1 -> frac.toInt() * 100
            2 -> frac.toInt() * 10
            else -> frac.take(3).toInt()
        }
        LyricLine(mm.toLong() * 60_000 + ss.toLong() * 1000 + fracMs, text.trim())
    }.sortedBy { it.ms }
}
