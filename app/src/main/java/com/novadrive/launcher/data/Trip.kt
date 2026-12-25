package com.novadrive.launcher.data

import android.location.Location
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

/** Kilómetros recorridos según el GPS. */
object TripRepo {
    val kmToday = MutableStateFlow(0.0)
    val totalKm = MutableStateFlow(0.0)
    val lastLocation = MutableStateFlow<Location?>(null)
    val speedKmh = MutableStateFlow(0)

    private var loaded = false
    private var prev: Location? = null
    private var lastSave = 0L

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun load() {
        if (loaded) return
        loaded = true
        kmToday.value = if (Store.getStr("trip_day") == today()) Store.getStr("trip_km").toDoubleOrNull() ?: 0.0 else 0.0
        totalKm.value = Store.getStr("gps_total").toDoubleOrNull() ?: 0.0
    }

    /** Llamar al mostrar la pantalla: reinicia a medianoche aunque no haya GPS. */
    fun checkDay() {
        if (Store.getStr("trip_day") != today()) {
            kmToday.value = 0.0
            Store.putStr("trip_day", today())
            Store.putStr("trip_km", "0")
        }
    }

    fun onLocation(loc: Location) {
        lastLocation.value = loc
        speedKmh.value = if (loc.hasSpeed()) Math.round(loc.speed * 3.6f) else 0
        CameraRepo.check(loc)
        checkDay()
        if (loc.hasAccuracy() && loc.accuracy > 30f) return
        val p = prev
        if (p != null) {
            val d = p.distanceTo(loc)
            val dt = max(1L, (loc.time - p.time) / 1000L)
            val moving = loc.hasSpeed() && loc.speed > 1.5f
            if (moving && d > 2f && d / dt < 70f) {
                kmToday.value += d / 1000.0
                totalKm.value += d / 1000.0
            }
        }
        prev = loc
        val now = System.currentTimeMillis()
        if (now - lastSave > 15_000) {
            lastSave = now
            Store.putStr("trip_km", kmToday.value.toString())
            Store.putStr("gps_total", totalKm.value.toString())
        }
    }
}

/** Cálculos de la pantalla "Mi auto". */
object CarLogic {
    val docNames = mapOf(
        "seguro" to "Seguro",
        "verificacion" to "Verificación vehicular",
        "tenencia" to "Tenencia / refrendo",
    )

    fun odometer(total: Double): Double? =
        if (Store.odoBase.value < 0) null else Store.odoBase.value + (total - Store.gpsAtBase.value)

    fun daysUntil(date: String): Long? {
        if (date.isBlank()) return null
        return try {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date) ?: return null
            val c = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            (d.time - c.timeInMillis) / 86_400_000L
        } catch (e: Exception) {
            null
        }
    }

    fun remaining(m: Mant, odo: Double?): Double? =
        if (odo == null || m.lastKm < 0) null else m.lastKm + m.interval - odo

    fun pendingCount(total: Double): Int {
        val odo = odometer(total)
        val docs = Store.docs.values.count { s -> daysUntil(s.value)?.let { it <= 30 } == true }
        val mant = Store.mant.count { m -> remaining(m, odo)?.let { it < 1000 } == true }
        return docs + mant
    }

    fun prettyDate(date: String): String = try {
        val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)
        if (d == null) date else SimpleDateFormat("d 'de' MMMM yyyy", MX).format(d)
    } catch (e: Exception) {
        date
    }
}
