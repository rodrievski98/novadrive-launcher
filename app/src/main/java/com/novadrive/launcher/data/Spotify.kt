package com.novadrive.launcher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.novadrive.launcher.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.security.SecureRandom

data class SpItem(val name: String, val sub: String, val uri: String, val image: String, val kind: String)

/**
 * Conexión con la cuenta de Spotify (Web API, flujo PKCE con dirección local 127.0.0.1).
 * Permite ver la biblioteca, buscar y reproducir en la app de Spotify de la radio.
 */
object SpotifyRepo {
    val loggedIn = MutableStateFlow(false)
    val status = MutableStateFlow("")

    private const val SCOPES = "user-library-read playlist-read-private playlist-read-collaborative " +
        "user-follow-read user-read-playback-state user-modify-playback-state"

    val hasClient get() = Keys.SPOTIFY_CLIENT_ID.isNotBlank()

    fun init() {
        loggedIn.value = Store.getStr("sp_refresh").isNotBlank()
    }

    // ------------------------------------------------------------------ inicio de sesión

    fun login(ctx: Context) {
        if (!hasClient) { status.value = "Falta el Client ID de Spotify"; return }
        val verifier = randomString(64)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
        val state = randomString(16)
        val app = ctx.applicationContext
        Thread { waitForCode(app, verifier, state) }.start()
        val url = "https://accounts.spotify.com/authorize?response_type=code" +
            "&client_id=${Keys.SPOTIFY_CLIENT_ID}&scope=${Http.enc(SCOPES)}" +
            "&redirect_uri=${Http.enc(Keys.SPOTIFY_REDIRECT)}&state=$state" +
            "&code_challenge_method=S256&code_challenge=$challenge"
        status.value = "Inicia sesión en el navegador…"
        AppRepo.open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun waitForCode(ctx: Context, verifier: String, state: String) {
        try {
            ServerSocket(8888, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 5 * 60_000
                server.accept().use { sock ->
                    val line = sock.getInputStream().bufferedReader().readLine().orEmpty()
                    val query = line.substringAfter("?", "").substringBefore(" ")
                    val params = query.split("&").mapNotNull {
                        val kv = it.split("=", limit = 2)
                        if (kv.size == 2) kv[0] to Uri.decode(kv[1]) else null
                    }.toMap()
                    val ok = params["code"] != null && params["state"] == state
                    val html = "<html><head><meta name='viewport' content='width=device-width'></head>" +
                        "<body style='background:#0A0C0F;color:#F2F4F7;font-family:sans-serif;text-align:center;padding-top:80px'>" +
                        "<h1>${if (ok) "¡Listo!" else "No se pudo conectar"}</h1><p>Regresa a NovaDrive.</p></body></html>"
                    val bytes = html.toByteArray()
                    sock.getOutputStream().apply {
                        write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
                            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
                        write(bytes)
                        flush()
                    }
                    if (ok) exchange(params["code"]!!, verifier) else status.value = "No se pudo conectar con Spotify"
                }
            }
        } catch (e: Exception) {
            status.value = "No se completó el inicio de sesión"
        }
        // Regresar al launcher.
        AppRepo.open(ctx, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }

    private fun exchange(code: String, verifier: String) {
        val r = Http.request(
            "POST", "https://accounts.spotify.com/api/token",
            body = Http.form(
                "grant_type" to "authorization_code", "code" to code,
                "redirect_uri" to Keys.SPOTIFY_REDIRECT, "client_id" to Keys.SPOTIFY_CLIENT_ID,
                "code_verifier" to verifier,
            ),
            contentType = "application/x-www-form-urlencoded",
        )
        if (r.code == 200 && saveTokens(r.body)) {
            loggedIn.value = true
            status.value = ""
        } else {
            status.value = "Spotify rechazó el inicio de sesión (${r.code})"
        }
    }

    private fun saveTokens(body: String): Boolean = try {
        val o = JSONObject(body)
        Store.putStr("sp_access", o.getString("access_token"))
        Store.putStr("sp_expires", (System.currentTimeMillis() + o.getInt("expires_in") * 1000L - 60_000).toString())
        if (o.has("refresh_token")) Store.putStr("sp_refresh", o.getString("refresh_token"))
        true
    } catch (e: Exception) {
        false
    }

    fun logout() {
        Store.putStr("sp_access", ""); Store.putStr("sp_refresh", "")
        loggedIn.value = false
    }

    private fun token(): String? {
        val exp = Store.getStr("sp_expires").toLongOrNull() ?: 0L
        if (System.currentTimeMillis() < exp) return Store.getStr("sp_access").ifBlank { null }
        val refresh = Store.getStr("sp_refresh").ifBlank { return null }
        val r = Http.request(
            "POST", "https://accounts.spotify.com/api/token",
            body = Http.form("grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to Keys.SPOTIFY_CLIENT_ID),
            contentType = "application/x-www-form-urlencoded",
        )
        if (r.code == 200 && saveTokens(r.body)) return Store.getStr("sp_access")
        if (r.code == 400 || r.code == 401) logout()
        return null
    }

    private fun api(method: String, path: String, body: String? = null): Http.Resp {
        val t = token() ?: return Http.Resp(401, "")
        return Http.request(method, "https://api.spotify.com/v1$path", mapOf("Authorization" to "Bearer $t"), body)
    }

    // ------------------------------------------------------------------ biblioteca y búsqueda

    suspend fun library(kind: String): List<SpItem> = withContext(Dispatchers.IO) {
        try {
            when (kind) {
                "Playlists" -> {
                    val out = ArrayList<SpItem>()
                    out.add(SpItem("Tus me gusta", "Canciones guardadas", "liked", "", "Playlist"))
                    val r = api("GET", "/me/playlists?limit=50")
                    if (r.code == 200) items(JSONObject(r.body).getJSONArray("items")) { o ->
                        SpItem(o.getString("name"), "Playlist", o.getString("uri"), img(o), "Playlist")
                    }.let { out.addAll(it) }
                    out
                }
                "Artistas" -> {
                    val r = api("GET", "/me/following?type=artist&limit=50")
                    if (r.code != 200) emptyList()
                    else items(JSONObject(r.body).getJSONObject("artists").getJSONArray("items")) { o ->
                        SpItem(o.getString("name"), "Artista", o.getString("uri"), img(o), "Artista")
                    }
                }
                "Álbumes" -> {
                    val r = api("GET", "/me/albums?limit=50")
                    if (r.code != 200) emptyList()
                    else items(JSONObject(r.body).getJSONArray("items")) { w ->
                        val o = w.getJSONObject("album")
                        SpItem(o.getString("name"), artists(o), o.getString("uri"), img(o), "Álbum")
                    }
                }
                else -> {
                    val r = api("GET", "/me/shows?limit=50")
                    if (r.code != 200) emptyList()
                    else items(JSONObject(r.body).getJSONArray("items")) { w ->
                        val o = w.getJSONObject("show")
                        SpItem(o.getString("name"), "Podcast", o.getString("uri"), img(o), "Podcast")
                    }
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun search(q: String): List<SpItem> = withContext(Dispatchers.IO) {
        if (q.isBlank()) return@withContext emptyList()
        try {
            val r = api("GET", "/search?type=track,artist,album,playlist&limit=6&market=from_token&q=${Http.enc(q)}")
            if (r.code != 200) return@withContext emptyList()
            val o = JSONObject(r.body)
            val out = ArrayList<SpItem>()
            o.optJSONObject("tracks")?.getJSONArray("items")?.let { a ->
                out.addAll(items(a) { t -> SpItem(t.getString("name"), "Canción · ${artists(t)}", t.getString("uri"), img(t.optJSONObject("album")), "Canción") })
            }
            o.optJSONObject("artists")?.getJSONArray("items")?.let { a ->
                out.addAll(items(a) { t -> SpItem(t.getString("name"), "Artista", t.getString("uri"), img(t), "Artista") }.take(3))
            }
            o.optJSONObject("albums")?.getJSONArray("items")?.let { a ->
                out.addAll(items(a) { t -> SpItem(t.getString("name"), "Álbum · ${artists(t)}", t.getString("uri"), img(t), "Álbum") }.take(3))
            }
            o.optJSONObject("playlists")?.getJSONArray("items")?.let { a ->
                out.addAll(items(a) { t -> SpItem(t.getString("name"), "Playlist", t.getString("uri"), img(t), "Playlist") }.take(3))
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ------------------------------------------------------------------ reproducir

    /** Reproduce en la app de Spotify de la radio. La abre si hace falta. */
    suspend fun play(ctx: Context, item: SpItem): Boolean = withContext(Dispatchers.IO) {
        val body = when {
            item.uri == "liked" -> {
                val me = api("GET", "/me")
                val id = if (me.code == 200) JSONObject(me.body).optString("id") else ""
                JSONObject().put("context_uri", "spotify:user:$id:collection").toString()
            }
            item.uri.startsWith("spotify:track:") -> JSONObject().put("uris", JSONArray().put(item.uri)).toString()
            else -> JSONObject().put("context_uri", item.uri).toString()
        }
        var r = api("PUT", "/me/player/play${deviceParam()}", body)
        if (r.code == 404 || r.code == 403) {
            // Sin dispositivo activo: abrir Spotify en la radio y reintentar.
            withContext(Dispatchers.Main) { AppRepo.launch(ctx, AppRepo.SPOTIFY) }
            delay(4000)
            withContext(Dispatchers.Main) {
                AppRepo.open(ctx, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            }
            r = api("PUT", "/me/player/play${deviceParam()}", body)
        }
        val ok = r.code in 200..299
        status.value = if (ok) "" else "No se pudo reproducir (${r.code})"
        ok
    }

    suspend fun setShuffle(on: Boolean) = withContext(Dispatchers.IO) { api("PUT", "/me/player/shuffle?state=$on") }

    private fun deviceParam(): String {
        val r = api("GET", "/me/player/devices")
        if (r.code != 200) return ""
        return try {
            val arr = JSONObject(r.body).getJSONArray("devices")
            var pick: JSONObject? = null
            for (i in 0 until arr.length()) {
                val d = arr.getJSONObject(i)
                if (d.optBoolean("is_active")) { pick = d; break }
                if (pick == null && d.optString("type") != "Computer") pick = d
            }
            pick?.let { "?device_id=${it.getString("id")}" }.orEmpty()
        } catch (e: Exception) {
            ""
        }
    }

    // ------------------------------------------------------------------ utilidades

    private fun <T> items(arr: JSONArray, f: (JSONObject) -> T): List<T> =
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { runCatching { f(it) }.getOrNull() } }

    private fun img(o: JSONObject?): String {
        val a = o?.optJSONArray("images") ?: return ""
        if (a.length() == 0) return ""
        return a.getJSONObject(a.length() - 1).optString("url")
    }

    private fun artists(o: JSONObject): String {
        val a = o.optJSONArray("artists") ?: return ""
        return (0 until a.length()).joinToString(", ") { a.getJSONObject(it).optString("name") }
    }

    private fun randomString(n: Int): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val rnd = SecureRandom()
        return (1..n).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
    }
}

/** Descarga y guarda en memoria las portadas pequeñas. */
object ImageCache {
    private val cache = HashMap<String, ImageBitmap>()

    suspend fun get(url: String): ImageBitmap? {
        if (url.isBlank()) return null
        cache[url]?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val bmp = java.net.URL(url).openStream().use { android.graphics.BitmapFactory.decodeStream(it) } ?: return@withContext null
                val img = bmp.asImageBitmap()
                if (cache.size > 200) cache.clear()
                cache[url] = img
                img
            } catch (e: Exception) {
                null
            }
        }
    }
}
