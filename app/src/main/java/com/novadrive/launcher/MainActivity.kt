package com.novadrive.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.novadrive.launcher.data.AppRepo
import com.novadrive.launcher.data.CarPhoto
import com.novadrive.launcher.data.Store
import com.novadrive.launcher.data.TripRepo
import com.novadrive.launcher.data.WeatherRepo
import com.novadrive.launcher.service.MediaRepo
import com.novadrive.launcher.service.NotifRepo
import com.novadrive.launcher.service.TripService
import com.novadrive.launcher.ui.AppsScreen
import com.novadrive.launcher.ui.AvisosScreen
import com.novadrive.launcher.ui.C
import com.novadrive.launcher.ui.HomeScreen
import com.novadrive.launcher.ui.MiAutoScreen
import com.novadrive.launcher.ui.MusicScreen
import com.novadrive.launcher.ui.PHONE_SLOT
import com.novadrive.launcher.ui.Screen
import com.novadrive.launcher.ui.SettingsScreen
import com.novadrive.launcher.ui.accent
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    companion object {
        private var autoLaunchedThisProcess = false
    }

    private val homeSignal = mutableIntStateOf(0)

    private val locationPerm = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) startTrip()
    }

    private val photoPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) CarPhoto.save(this, uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        TripRepo.load()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()

        setContent {
            NovaApp(
                homeSignal = homeSignal.intValue,
                pickPhoto = { photoPicker.launch("image/*") },
                askLocation = { requestLocation() },
            )
        }

        if (hasLocation()) startTrip() else requestLocation()
        maybeAutoLaunchWaze()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homeSignal.intValue++
    }

    override fun onResume() {
        super.onResume()
        hideBars()
        NotifRepo.refreshAccess(this)
        MediaRepo.start(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    /** Pantalla completa: oculta las barras de la radio (deslizar desde el borde las muestra). */
    private fun hideBars() {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.hide(WindowInsetsCompat.Type.systemBars())
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun hasLocation() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestLocation() {
        if (hasLocation()) startTrip()
        else locationPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun startTrip() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, TripService::class.java))
        } catch (e: Exception) {
        }
    }

    /** Abre Waze una vez por cada encendido de la radio. */
    private fun maybeAutoLaunchWaze() {
        if (!Store.autoWaze.value || autoLaunchedThisProcess) return
        val boot = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)
        val shouldLaunch = if (boot >= 0) boot != Store.getInt("boot_waze", -2)
        else SystemClock.elapsedRealtime() < 5 * 60_000
        autoLaunchedThisProcess = true
        if (!shouldLaunch) return
        if (boot >= 0) Store.putInt("boot_waze", boot)
        window.decorView.postDelayed({ AppRepo.launch(this, AppRepo.WAZE) }, 2500)
    }
}

@Composable
private fun NovaApp(homeSignal: Int, pickPhoto: () -> Unit, askLocation: () -> Unit) {
    val ctx = LocalContext.current
    var screen by remember { mutableStateOf(Screen.Home) }
    var pickingSlot by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(homeSignal) {
        screen = Screen.Home
        pickingSlot = null
    }
    LaunchedEffect(Unit) {
        while (true) {
            WeatherRepo.refresh(ctx)
            delay(if (WeatherRepo.state.value == null) 60_000L else 20 * 60_000L)
        }
    }
    BackHandler(enabled = true) {
        if (pickingSlot != null) pickingSlot = null else screen = Screen.Home
    }

    val scheme = darkColorScheme(primary = accent(), background = C.Bg, surface = C.Card, onSurface = C.Text)
    MaterialTheme(colorScheme = scheme) {
        Box(Modifier.fillMaxSize().background(C.Bg)) {
            val slot = pickingSlot
            val back = { screen = Screen.Home }
            when {
                slot != null -> AppsScreen("Elige una app", onBack = { pickingSlot = null }) { pkg ->
                    if (slot == PHONE_SLOT) Store.setPhone(pkg) else Store.setSlot(slot, pkg)
                    pickingSlot = null
                }
                screen == Screen.Home -> HomeScreen(
                    nav = { screen = it },
                    pickSlot = { pickingSlot = it },
                    pickPhoto = pickPhoto,
                )
                screen == Screen.Music -> MusicScreen(back)
                screen == Screen.Avisos -> AvisosScreen(back)
                screen == Screen.MiAuto -> MiAutoScreen(back)
                screen == Screen.Apps -> AppsScreen("Todas las apps", onBack = back, onPick = null)
                screen == Screen.Settings -> SettingsScreen(back, pickPhoto, askLocation)
            }
        }
    }
}
