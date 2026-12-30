package it.luca.quadrantesportivo

import android.content.Context
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService

/** Ultimo brano ricevuto dal telefono e invio dei comandi. */
object PhoneLink {
    private fun prefs(context: Context) = context.getSharedPreferences("brano", Context.MODE_PRIVATE)
    fun title(context: Context): String = prefs(context).getString("title", "").orEmpty()
    fun artist(context: Context): String = prefs(context).getString("artist", "").orEmpty()
    fun playing(context: Context): Boolean = prefs(context).getBoolean("playing", false)

    fun shuffle(context: Context): Boolean = prefs(context).getBoolean("shuffle", false)
    fun repeat(context: Context): Int = prefs(context).getInt("repeat", 0)

    fun save(context: Context, title: String, artist: String, playing: Boolean, shuffle: Boolean, repeat: Int) {
        prefs(context).edit().putString("title", title).putString("artist", artist)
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

class PhoneListener : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        val parts = String(event.data).split("\n")
        if (parts.size != 5) return
        PhoneLink.save(this, parts[0], parts[1], parts[2] == "true",
            parts[3] == "true", parts[4].toIntOrNull() ?: 0)
        ComplicationRefresh.requestAll(this)
    }
}
