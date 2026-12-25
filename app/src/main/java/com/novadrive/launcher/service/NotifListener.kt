package com.novadrive.launcher.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationManagerCompat
import com.novadrive.launcher.data.AppRepo
import com.novadrive.launcher.data.MX
import com.novadrive.launcher.data.Store
import kotlinx.coroutines.flow.MutableStateFlow

data class Notif(
    val key: String,
    val pkg: String,
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
    val content: PendingIntent?,
    val reply: Notification.Action?,
)

/** Avisos de las apps instaladas en la radio. */
object NotifRepo {
    val items = MutableStateFlow<List<Notif>>(emptyList())
    val access = MutableStateFlow(false)
    var service: NotifListener? = null

    val messaging = setOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.google.android.apps.messaging", "com.facebook.orca")
    val quickReplies = listOf("Voy manejando, te escribo al rato", "Llego en 20 min", "Te llamo en un momento")

    fun refreshAccess(ctx: Context) {
        access.value = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    }

    fun from(ctx: Context, sbn: StatusBarNotification): Notif? {
        val n = sbn.notification ?: return null
        if (sbn.packageName == ctx.packageName) return null
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return null
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (n.category == Notification.CATEGORY_TRANSPORT || n.category == Notification.CATEGORY_SERVICE ||
            n.category == Notification.CATEGORY_PROGRESS
        ) return null
        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null
        val reply = n.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        return Notif(sbn.key, sbn.packageName, AppRepo.label(ctx, sbn.packageName) ?: sbn.packageName,
            title, text, sbn.postTime, n.contentIntent, reply)
    }

    fun open(ctx: Context, n: Notif) {
        val pi = n.content
        if (pi != null) {
            try { pi.send(); return } catch (e: Exception) { }
        }
        AppRepo.launch(ctx, n.pkg)
    }

    fun reply(ctx: Context, n: Notif, message: String): Boolean {
        val action = n.reply ?: return false
        val inputs = action.remoteInputs ?: return false
        val intent = Intent()
        val results = Bundle()
        inputs.forEach { results.putCharSequence(it.resultKey, message) }
        RemoteInput.addResultsToIntent(inputs, intent, results)
        return try {
            action.actionIntent.send(ctx, 0, intent)
            dismiss(n)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun dismiss(n: Notif) {
        try { service?.cancelNotification(n.key) } catch (e: Exception) { }
        items.value = items.value.filterNot { it.key == n.key }
    }

    fun clearAll() {
        try { service?.cancelAllNotifications() } catch (e: Exception) { }
        items.value = emptyList()
    }
}

class NotifListener : NotificationListenerService() {
    private val spoken = HashSet<String>()

    override fun onListenerConnected() {
        Store.init(this)
        NotifRepo.service = this
        NotifRepo.access.value = true
        refresh()
        MediaRepo.start(this)
        NovaSound.register(this)
    }

    override fun onListenerDisconnected() {
        NotifRepo.service = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
        val n = sbn?.let { NotifRepo.from(this, it) } ?: return
        if (Store.driveMode.value && n.pkg in NotifRepo.messaging) {
            val id = n.key + n.text.hashCode()
            if (spoken.add(id)) Speaker.say(this, "Mensaje de ${n.title}: ${n.text}")
            if (spoken.size > 300) spoken.clear()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val list = try { activeNotifications?.toList().orEmpty() } catch (e: Exception) { emptyList() }
        NotifRepo.items.value = list.mapNotNull { NotifRepo.from(this, it) }.sortedByDescending { it.time }
    }
}

/** Lectura en voz alta en español de México. */
object Speaker : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = mutableListOf<String>()

    fun say(ctx: Context, text: String) {
        if (tts == null) tts = TextToSpeech(ctx.applicationContext, this)
        if (ready) speak(text) else pending.add(text)
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            val r = tts?.setLanguage(MX) ?: TextToSpeech.LANG_NOT_SUPPORTED
            if (r < 0) tts?.setLanguage(java.util.Locale("es"))
            pending.forEach { speak(it) }
        }
        pending.clear()
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "nova${System.nanoTime()}")
    }

    fun stop() { tts?.stop() }
}
