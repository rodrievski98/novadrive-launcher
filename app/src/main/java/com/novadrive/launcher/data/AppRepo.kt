package com.novadrive.launcher.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/** Abrir apps, buscar apps instaladas y sus íconos. */
object AppRepo {
    data class App(val label: String, val pkg: String)

    const val WAZE = "com.waze"
    const val SPOTIFY = "com.spotify.music"

    fun launchable(ctx: Context): List<App> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    fun findByLabel(ctx: Context, keys: List<String>): String? = try {
        launchable(ctx).firstOrNull { app ->
            val l = app.label.lowercase()
            keys.any { k -> if (k.length <= 3) l == k || l.startsWith("$k ") else l.contains(k) }
        }?.pkg
    } catch (e: Exception) {
        null
    }

    fun label(ctx: Context, pkg: String): String? = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        null
    }

    private val icons = HashMap<String, ImageBitmap>()

    fun icon(ctx: Context, pkg: String): ImageBitmap? {
        icons[pkg]?.let { return it }
        return try {
            val bmp = ctx.packageManager.getApplicationIcon(pkg).toBitmap(112, 112).asImageBitmap()
            icons[pkg] = bmp
            bmp
        } catch (e: Exception) {
            null
        }
    }

    fun launch(ctx: Context, pkg: String): Boolean {
        if (pkg.isEmpty()) return false
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(intent); true
        } catch (e: Exception) {
            false
        }
    }

    fun openStore(ctx: Context, pkg: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(market)
        } catch (e: ActivityNotFoundException) {
            open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")))
        }
    }

    fun launchOrStore(ctx: Context, pkg: String) {
        if (!launch(ctx, pkg)) openStore(ctx, pkg)
    }

    /** favorite = "home" o "work"; null abre Waze normal. */
    fun waze(ctx: Context, favorite: String? = null) {
        if (favorite == null) { launchOrStore(ctx, WAZE); return }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("waze://?favorite=$favorite&navigate=yes"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            openStore(ctx, WAZE)
        }
    }

    /** Navegar con Waze a unas coordenadas. */
    fun wazeTo(ctx: Context, lat: Double, lon: Double) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("waze://?ll=$lat,$lon&navigate=yes"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            openStore(ctx, WAZE)
        }
    }

    fun open(ctx: Context, intent: Intent) {
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
        }
    }

    fun openSettings(ctx: Context, action: String) = open(ctx, Intent(action))
}
