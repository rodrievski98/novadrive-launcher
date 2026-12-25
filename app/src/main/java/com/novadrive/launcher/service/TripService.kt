package com.novadrive.launcher.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import com.novadrive.launcher.R
import com.novadrive.launcher.data.Store
import com.novadrive.launcher.data.TripRepo

/** Cuenta los kilómetros con el GPS aunque Waze esté al frente. */
class TripService : Service(), LocationListener {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        TripRepo.load()
        com.novadrive.launcher.data.CameraRepo.appContext = applicationContext
        NovaSound.register(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel("trip", "Kilómetros del día", NotificationManager.IMPORTANCE_MIN))
        val notif = Notification.Builder(this, "trip")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("NovaDrive")
            .setContentText("Contando los kilómetros del día")
            .setOngoing(true)
            .build()
        startForeground(7, notif)
        startGps()
        // Al apagar el auto la radio apaga la pantalla: soltamos el GPS para no gastar batería.
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenReceiver, f)
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_OFF) stopGps() else startGps()
        }
    }

    private var gpsOn = false

    private fun startGps() {
        if (gpsOn) return
        try {
            getSystemService(LocationManager::class.java)
                ?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
            gpsOn = true
        } catch (e: SecurityException) {
            stopSelf()
        } catch (e: IllegalArgumentException) {
        }
    }

    private fun stopGps() {
        try { getSystemService(LocationManager::class.java)?.removeUpdates(this) } catch (e: Exception) { }
        gpsOn = false
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        stopGps()
        try { unregisterReceiver(screenReceiver) } catch (e: Exception) { }
        super.onDestroy()
    }

    override fun onLocationChanged(location: Location) = TripRepo.onLocation(location)

    // Android 9 necesita estos tres métodos implementados.
    @Deprecated("Requerido en Android 9")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
}
