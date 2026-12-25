package com.novadrive.launcher.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.novadrive.launcher.MainActivity
import com.novadrive.launcher.R
import com.novadrive.launcher.data.AppRepo
import com.novadrive.launcher.data.Store
import kotlin.math.abs

/** NovaSound: ecualizador, graves, sonido envolvente y volumen extra. */
object NovaSound {
    private class Chain(
        val eq: Equalizer?,
        val bass: BassBoost?,
        val virt: Virtualizer?,
        val loud: LoudnessEnhancer?,
    ) {
        fun release() {
            listOf<AudioEffect?>(eq, bass, virt, loud).forEach { try { it?.release() } catch (e: Exception) { } }
        }
    }

    private val chains = HashMap<Int, Chain>()
    private val targetHz = listOf(60_000, 230_000, 910_000, 3_600_000, 14_000_000) // en milihertz
    private var registered = false

    val bandLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")

    /** Escucha cuando Spotify u otra app abre una sesión de audio. */
    fun register(ctx: Context) {
        if (registered) return
        registered = true
        val app = ctx.applicationContext
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        app.registerReceiver(AudioSessionReceiver(), filter)
        attach(0) // salida general, como respaldo
    }

    fun attach(session: Int) {
        if (session < 0 || chains.containsKey(session)) return
        chains[session] = Chain(
            eq = make { Equalizer(1000, session) },
            bass = make { BassBoost(1000, session) },
            virt = make { Virtualizer(1000, session) },
            loud = make { LoudnessEnhancer(session) },
        )
        apply()
    }

    fun detach(session: Int) {
        if (session == 0) return
        chains.remove(session)?.release()
    }

    private fun <T> make(f: () -> T): T? = try { f() } catch (e: Throwable) { null }

    fun apply() {
        val c = Store.sound.value
        for (ch in chains.values) {
            try {
                ch.eq?.let { eq ->
                    val range = eq.bandLevelRange
                    for (b in 0 until eq.numberOfBands.toInt()) {
                        val center = eq.getCenterFreq(b.toShort())
                        val idx = targetHz.indices.minByOrNull { abs(targetHz[it] - center) } ?: 0
                        val level = c.eq.getOrElse(idx) { 0 }.coerceIn(range[0].toInt(), range[1].toInt())
                        eq.setBandLevel(b.toShort(), level.toShort())
                    }
                    eq.enabled = c.on
                }
            } catch (e: Exception) { }
            try {
                ch.bass?.let { if (it.strengthSupported) it.setStrength(c.bass.coerceIn(0, 1000).toShort()); it.enabled = c.on && c.bass > 0 }
            } catch (e: Exception) { }
            try {
                ch.virt?.let { if (it.strengthSupported) it.setStrength(c.virt.coerceIn(0, 1000).toShort()); it.enabled = c.on && c.virt > 0 }
            } catch (e: Exception) { }
            try {
                ch.loud?.let { it.setTargetGain(c.loud.coerceIn(0, 1000)); it.enabled = c.on && c.loud > 0 }
            } catch (e: Exception) { }
        }
    }

    /** ¿Hay al menos un efecto funcionando? */
    fun active(): Boolean = chains.values.any { it.eq != null || it.virt != null }
}

class AudioSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
        when (intent.action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> NovaSound.attach(session)
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> NovaSound.detach(session)
        }
    }
}

/** Botón flotante para regresar a NovaDrive desde Waze u otras apps. */
object Bubble {
    private var view: View? = null
    private var x = 24
    private var y = 220

    fun canShow(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun show(ctx: Context) {
        if (view != null || !canShow(ctx)) return
        val app = ctx.applicationContext
        val wm = app.getSystemService(WindowManager::class.java) ?: return
        val size = (64 * app.resources.displayMetrics.density).toInt()
        val iv = ImageView(app).apply {
            setImageResource(R.drawable.ic_home_bubble)
            setBackgroundResource(R.drawable.bubble_bg)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = "Regresar a NovaDrive"
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            this.x = Bubble.x
            this.y = Bubble.y
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        iv.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (downX - e.rawX).toInt(); val dy = (e.rawY - downY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    lp.x = startX + dx; lp.y = startY + dy
                    try { wm.updateViewLayout(v, lp) } catch (ex: Exception) { }
                }
                MotionEvent.ACTION_UP -> {
                    Bubble.x = lp.x; Bubble.y = lp.y
                    if (!moved) {
                        v.performClick()
                        AppRepo.open(app, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                    }
                }
            }
            true
        }
        try {
            wm.addView(iv, lp)
            view = iv
        } catch (e: Exception) {
        }
    }

    fun hide(ctx: Context) {
        val v = view ?: return
        try { ctx.applicationContext.getSystemService(WindowManager::class.java)?.removeView(v) } catch (e: Exception) { }
        view = null
    }
}
