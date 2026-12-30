package it.luca.quadrantesportivo

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService

/** Ultimo brano ricevuto dal telefono e invio dei comandi. */
object PhoneLink {
    private fun prefs(context: Context) = context.getSharedPreferences("brano", Context.MODE_PRIVATE)
    const val PAUSE_TIMEOUT_MS = 300_000L

    // Anche se il telefono non avvisa, dopo 5 minuti di pausa il brano sparisce
    fun title(context: Context): String {
        val pausedAt = prefs(context).getLong("pausedAt", 0L)
        if (pausedAt != 0L && System.currentTimeMillis() - pausedAt >= PAUSE_TIMEOUT_MS) return ""
        return prefs(context).getString("title", "").orEmpty()
    }
    fun artist(context: Context): String = prefs(context).getString("artist", "").orEmpty()
    fun playing(context: Context): Boolean = prefs(context).getBoolean("playing", false)

    fun shuffle(context: Context): Boolean = prefs(context).getBoolean("shuffle", false)
    fun repeat(context: Context): Int = prefs(context).getInt("repeat", 0)

    fun save(context: Context, title: String, artist: String, playing: Boolean, shuffle: Boolean, repeat: Int) {
        val previous = prefs(context).getLong("pausedAt", 0L)
        val pausedAt = if (playing) 0L else if (previous != 0L) previous else System.currentTimeMillis()
        prefs(context).edit().putLong("pausedAt", pausedAt).putString("title", title).putString("artist", artist)
            .putBoolean("playing", playing)
            .putBoolean("shuffle", shuffle).putInt("repeat", repeat).apply()
    }

    fun send(context: Context, command: String) {
        val app = context.applicationContext
        Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { nodes ->
            nodes.forEach { Wearable.getMessageClient(app).sendMessage(it.id, "/cmd", command.toByteArray()) }
        }
    }
}

private val later = Handler(Looper.getMainLooper())
private var lastRefresh = Runnable {}

class PhoneListener : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        val parts = String(event.data).split("\n")
        if (event.path == "/salute") {
            if (parts.size != 3) return
            val meters = parts[0].toFloatOrNull() ?: return
            val kcal = parts[1].toFloatOrNull() ?: return
            LiveHealth.prefs(this).edit().putFloat("meters", meters).putFloat("kcal", kcal)
                .putLong("healthDay", parts[2].toLongOrNull() ?: return).apply()
            LiveHealth(this).refresh()
            return
        }
        if (parts.size != 5) return
        PhoneLink.save(this, parts[0], parts[1], parts[2] == "true",
            parts[3] == "true", parts[4].toIntOrNull() ?: 0)
        ComplicationRefresh.requestAll(this)
        val context = applicationContext
        later.removeCallbacks(lastRefresh)
        lastRefresh = Runnable { ComplicationRefresh.requestAll(context) }
        later.postDelayed(lastRefresh, 2_000)
        if (parts[2] != "true") {
            val app = applicationContext
            Handler(Looper.getMainLooper()).postDelayed({ ComplicationRefresh.requestAll(app) }, PhoneLink.PAUSE_TIMEOUT_MS)
        }
    }
}
