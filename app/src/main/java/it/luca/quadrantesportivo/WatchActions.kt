package it.luca.quadrantesportivo

import android.app.Activity
import android.content.Intent
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.support.v4.media.session.PlaybackStateCompat
import android.widget.Toast

abstract class WatchActionActivity : Activity() {
    protected abstract fun execute()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { execute() } catch (_: Exception) { Toast.makeText(this, "Comando non disponibile", Toast.LENGTH_SHORT).show() }
        ComplicationRefresh.requestAll(this)
        val refreshHandler = Handler(Looper.getMainLooper())
        listOf(250L, 700L, 1_500L).forEach { delay ->
            refreshHandler.postDelayed({ ComplicationRefresh.requestAll(applicationContext) }, delay)
        }
        finish()
    }
    protected fun controller() = MediaSessionSnapshot.controller(this)
    protected fun mediaAccessOrSettings(): Boolean = controller() != null
}

class WorkoutActionActivity : WatchActionActivity() {
    override fun execute() {
        val health = "com.samsung.android.wear.shealth"
        try { startActivity(Intent("com.samsung.android.wear.shealth.intent.action.VIEW_EXERCISE_ACTIVITY_TYPES").setPackage(health)) }
        catch (_: Exception) {
            packageManager.getLaunchIntentForPackage(health)?.let { startActivity(it) }
                ?: Toast.makeText(this, "Samsung Health non è disponibile", Toast.LENGTH_SHORT).show()
        }
    }
}

class PreviousActionActivity : WatchActionActivity() {
    override fun execute() = PhoneLink.send(this, "prev")
}
class PlayPauseActionActivity : WatchActionActivity() {
    override fun execute() = PhoneLink.send(this, "toggle")
}
class NextActionActivity : WatchActionActivity() {
    override fun execute() = PhoneLink.send(this, "next")
}
class ShuffleActionActivity : WatchActionActivity() {
    override fun execute() = PhoneLink.send(this, "shuffle")
}
class RepeatActionActivity : WatchActionActivity() {
    override fun execute() = PhoneLink.send(this, "repeat")
}
class NfcSettingsActivity : WatchActionActivity() {
    override fun execute() {
        try {
            startActivity(Intent(Settings.Panel.ACTION_NFC))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }
}
class LocationSettingsActivity : WatchActionActivity() {
    override fun execute() { try { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
}
