package it.luca.quadrantesportivo

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

/** Apre solo la schermata per concedere l'accesso alle notifiche. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        finish()
    }
}
