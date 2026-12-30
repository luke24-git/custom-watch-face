package it.luca.quadrantesportivo

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import com.samsung.android.sdk.health.data.HealthDataService
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** Chiede il permesso di Samsung Health e apre la schermata per l'accesso alle notifiche. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainScope().launch {
            try {
                val store = HealthDataService.getStore(this@MainActivity)
                if (!store.getGrantedPermissions(Salute.PERMISSIONS).containsAll(Salute.PERMISSIONS)) {
                    store.requestPermissions(Salute.PERMISSIONS, this@MainActivity)
                }
                Salute.send(applicationContext)
            } catch (error: Exception) {
                Toast.makeText(this@MainActivity, "Samsung Health: ${error.message}", Toast.LENGTH_LONG).show()
            }
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            finish()
        }
    }
}
