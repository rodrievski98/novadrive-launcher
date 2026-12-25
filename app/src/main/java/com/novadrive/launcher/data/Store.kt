package com.novadrive.launcher.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf

data class Mant(val id: String, val name: String, val interval: Int, val lastKm: Double)

/** Ajustes de NovaSound. Niveles en milibeles (100 = 1 dB); fuerza 0..1000. */
data class SoundCfg(
    val on: Boolean = true,
    val preset: String = "Envolvente",
    val virt: Int = 800,
    val bass: Int = 500,
    val loud: Int = 0,
    val eq: List<Int> = listOf(400, 150, 0, 200, 350),
) {
    fun encode(): String = listOf(on, preset, virt, bass, loud, eq.joinToString(",")).joinToString("|")

    companion object {
        fun decode(s: String): SoundCfg = try {
            val p = s.split("|")
            SoundCfg(p[0].toBoolean(), p[1], p[2].toInt(), p[3].toInt(), p[4].toInt(), p[5].split(",").map { it.toInt() })
        } catch (e: Exception) {
            SoundCfg()
        }

        val presets = linkedMapOf(
            "Envolvente" to SoundCfg(preset = "Envolvente", virt = 900, bass = 450, eq = listOf(350, 100, 0, 200, 400)),
            "Graves" to SoundCfg(preset = "Graves", virt = 500, bass = 900, eq = listOf(700, 350, 0, 0, 150)),
            "Concierto" to SoundCfg(preset = "Concierto", virt = 1000, bass = 500, eq = listOf(400, 0, -100, 250, 450)),
            "Voz" to SoundCfg(preset = "Voz", virt = 200, bass = 100, eq = listOf(-200, 0, 350, 300, 0)),
            "Plano" to SoundCfg(preset = "Plano", virt = 0, bass = 0, eq = listOf(0, 0, 0, 0, 0)),
        )
    }
}

/** Ajustes y datos del usuario, guardados en el dispositivo. */
object Store {
    private lateinit var sp: SharedPreferences
    private val ready get() = ::sp.isInitialized

    val accent = mutableStateOf(0xFF4CC9F0L)
    val autoWaze = mutableStateOf(false)
    val driveMode = mutableStateOf(true)
    val slots = mutableStateListOf<String>()
    val phonePkg = mutableStateOf("")
    val photoVersion = mutableIntStateOf(0)
    val aseguradora = mutableStateOf("")
    val docs: Map<String, MutableState<String>> = linkedMapOf(
        "seguro" to mutableStateOf(""),
        "verificacion" to mutableStateOf(""),
        "tenencia" to mutableStateOf(""),
    )
    val odoBase = mutableStateOf(-1.0)
    val gpsAtBase = mutableStateOf(0.0)
    val mant = mutableStateListOf<Mant>()
    val sound = mutableStateOf(SoundCfg())
    val aaPkg = mutableStateOf("")

    val slotNames = listOf("YouTube", "Netflix", "TikTok", "Instagram", "WhatsApp", "Brave", "Bluetooth", "Radio FM")
    private val defaultSlots = listOf(
        "com.google.android.youtube", "com.netflix.mediaclient", "com.zhiliaoapp.musically",
        "com.instagram.android", "com.whatsapp", "com.brave.browser", "", "",
    )
    private val mantDefaults = listOf(
        Mant("aceite", "Cambio de aceite", 10000, -1.0),
        Mant("llantas", "Rotación de llantas", 10000, -1.0),
        Mant("frenos", "Frenos", 30000, -1.0),
        Mant("afinacion", "Afinación", 40000, -1.0),
    )

    fun init(ctx: Context) {
        if (ready) return
        sp = ctx.applicationContext.getSharedPreferences("novadrive", Context.MODE_PRIVATE)
        accent.value = sp.getLong("accent", 0xFF4CC9F0L)
        autoWaze.value = sp.getBoolean("auto_waze", false)
        driveMode.value = sp.getBoolean("drive_mode", true)
        slots.clear()
        for (i in 0 until 8) {
            val key = "slot_$i"
            slots.add(if (sp.contains(key)) sp.getString(key, "").orEmpty() else guessSlot(ctx, i))
        }
        phonePkg.value = sp.getString("phone", null)
            ?: AppRepo.findByLabel(ctx, listOf("teléfono", "telefono", "phone", "bluetooth")).orEmpty()
        aseguradora.value = sp.getString("aseguradora", "").orEmpty()
        docs.forEach { (k, s) -> s.value = sp.getString("doc_$k", "").orEmpty() }
        odoBase.value = sp.getString("odo_base", null)?.toDoubleOrNull() ?: -1.0
        gpsAtBase.value = sp.getString("gps_at_base", null)?.toDoubleOrNull() ?: 0.0
        sound.value = sp.getString("sound", null)?.let { SoundCfg.decode(it) } ?: SoundCfg()
        aaPkg.value = sp.getString("aa_pkg", null)
            ?: AppRepo.findByLabel(ctx, listOf("zlink", "carplay", "android auto")).orEmpty()
        mant.clear()
        mantDefaults.forEach { d ->
            mant.add(
                d.copy(
                    interval = sp.getInt("m_${d.id}_int", d.interval),
                    lastKm = sp.getString("m_${d.id}_last", null)?.toDoubleOrNull() ?: -1.0,
                )
            )
        }
    }

    private fun guessSlot(ctx: Context, i: Int): String = when (i) {
        6 -> AppRepo.findByLabel(ctx, listOf("bluetooth", "bt")).orEmpty()
        7 -> AppRepo.findByLabel(ctx, listOf("radio", "fm")).orEmpty()
        else -> defaultSlots[i]
    }

    fun getStr(key: String): String = if (ready) sp.getString(key, "").orEmpty() else ""
    fun putStr(key: String, v: String) { if (ready) sp.edit().putString(key, v).apply() }
    fun getInt(key: String, def: Int): Int = if (ready) sp.getInt(key, def) else def
    fun putInt(key: String, v: Int) { if (ready) sp.edit().putInt(key, v).apply() }

    fun setAccent(v: Long) { accent.value = v; sp.edit().putLong("accent", v).apply() }
    fun setAutoWaze(v: Boolean) { autoWaze.value = v; sp.edit().putBoolean("auto_waze", v).apply() }
    fun setDriveMode(v: Boolean) { driveMode.value = v; sp.edit().putBoolean("drive_mode", v).apply() }
    fun setSlot(i: Int, pkg: String) { slots[i] = pkg; sp.edit().putString("slot_$i", pkg).apply() }
    fun setPhone(pkg: String) { phonePkg.value = pkg; sp.edit().putString("phone", pkg).apply() }
    fun setAseguradora(v: String) { aseguradora.value = v; putStr("aseguradora", v) }
    fun setDoc(key: String, v: String) { docs[key]?.value = v; putStr("doc_$key", v) }

    fun setOdometer(km: Double, gpsTotal: Double) {
        odoBase.value = km
        gpsAtBase.value = gpsTotal
        sp.edit().putString("odo_base", km.toString()).putString("gps_at_base", gpsTotal.toString()).apply()
    }

    fun setSound(c: SoundCfg) { sound.value = c; sp.edit().putString("sound", c.encode()).apply() }
    fun setAa(pkg: String) { aaPkg.value = pkg; sp.edit().putString("aa_pkg", pkg).apply() }

    fun setMant(i: Int, m: Mant) {
        mant[i] = m
        sp.edit().putInt("m_${m.id}_int", m.interval).putString("m_${m.id}_last", m.lastKm.toString()).apply()
    }
}
