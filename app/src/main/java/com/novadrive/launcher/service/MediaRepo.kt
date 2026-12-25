package com.novadrive.launcher.service

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.novadrive.launcher.data.AppRepo
import kotlinx.coroutines.flow.MutableStateFlow

data class NowPlaying(
    val pkg: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val art: ImageBitmap?,
    val playing: Boolean,
    val position: Long,
    val updateTime: Long,
    val speed: Float,
) {
    fun positionNow(): Long {
        if (!playing) return position
        val p = position + ((SystemClock.elapsedRealtime() - updateTime) * speed).toLong()
        return if (durationMs > 0) p.coerceAtMost(durationMs) else p
    }
}

/** Lee lo que suena (Spotify u otra app) y lo controla. */
object MediaRepo {
    val now = MutableStateFlow<NowPlaying?>(null)
    val hasAccess = MutableStateFlow(false)

    private var controller: MediaController? = null
    private var listenerAdded = false
    private val handler = Handler(Looper.getMainLooper())
    private var lastBitmap: Bitmap? = null
    private var lastArt: ImageBitmap? = null

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() {
            controller = null
            publish()
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> select(list) }

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        val msm = app.getSystemService(MediaSessionManager::class.java) ?: return
        val cn = ComponentName(app, NotifListener::class.java)
        try {
            select(msm.getActiveSessions(cn))
            if (!listenerAdded) {
                msm.addOnActiveSessionsChangedListener(sessionsListener, cn, handler)
                listenerAdded = true
            }
            hasAccess.value = true
        } catch (e: SecurityException) {
            hasAccess.value = false
        }
    }

    private fun select(list: List<MediaController>?) {
        val l = list.orEmpty()
        val pick = l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: l.firstOrNull { it.packageName == AppRepo.SPOTIFY }
            ?: l.firstOrNull()
        if (pick?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = pick
            pick?.registerCallback(callback, handler)
        }
        publish()
    }

    private fun publish() {
        val c = controller
        val md = c?.metadata
        if (c == null || md == null) {
            now.value = null
            return
        }
        val st = c.playbackState
        val bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (bmp !== lastBitmap) {
            lastBitmap = bmp
            lastArt = try { bmp?.asImageBitmap() } catch (e: Exception) { null }
        }
        now.value = NowPlaying(
            pkg = c.packageName,
            title = md.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artist = (md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty(),
            album = md.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
            art = lastArt,
            playing = st?.state == PlaybackState.STATE_PLAYING,
            position = st?.position ?: 0L,
            updateTime = st?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            speed = st?.playbackSpeed ?: 1f,
        )
    }

    fun toggle() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }

    fun seekTo(ms: Long) { controller?.transportControls?.seekTo(ms.coerceAtLeast(0)) }

    fun next() { controller?.transportControls?.skipToNext() }
    fun prev() { controller?.transportControls?.skipToPrevious() }
}
