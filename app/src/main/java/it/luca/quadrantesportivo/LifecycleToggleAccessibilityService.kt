package it.luca.quadrantesportivo

import android.accessibilityservice.AccessibilityService
import android.content.*
import android.database.ContentObserver
import android.location.LocationManager
import android.nfc.NfcAdapter
import android.os.*
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/** NFC solo con Google Wallet, posizione solo con Samsung Health o in allenamento. */
class LifecycleToggleAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var healthMisses = 0
    private var nfcMisses = 0
    private var waitingNfc = false

    private val check = object : Runnable {
        override fun run() {
            evaluate(true)
            if (awake()) main.postDelayed(this, 1500)
        }
    }

    private val standby = Runnable {
        if (!awake()) {
            if (nfcOn()) setNfc(false)
            if (!exercising() && locationOn()) setLocation(false)
        }
    }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            main.removeCallbacks(check)
            main.removeCallbacks(standby)
            if (i.action == Intent.ACTION_SCREEN_ON) {
                healthMisses = 0; nfcMisses = 0
                main.postDelayed(check, 800)
            } else main.postDelayed(standby, 120_000)
        }
    }

    private val workout = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) { setLocation(exercising()) }
    }

    override fun onServiceConnected() {
        contentResolver.registerContentObserver(Settings.Global.getUriFor(STATE), false, workout)
        registerReceiver(screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
        })
        main.post(check)
    }

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(workout)
        runCatching { unregisterReceiver(screen) }
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val app = event?.packageName?.toString()
        if (app == HEALTH || app == WALLET) evaluate(false)
    }

    override fun onInterrupt() = Unit

    private fun onScreen(app: String) =
        rootInActiveWindow?.packageName?.toString() == app ||
            windows.any { it.root?.packageName?.toString() == app }

    private fun evaluate(poll: Boolean) {
        if (onScreen(HEALTH)) {
            healthMisses = 0
            if (!locationOn()) setLocation(true)
        } else if (poll && !exercising() && locationOn() && ++healthMisses >= CHECKS) {
            setLocation(false)
        }

        if (onScreen(WALLET)) {
            nfcMisses = 0
            if (!nfcOn() && !waitingNfc) {
                setNfc(true)
            }
        } else if (poll && !waitingNfc && nfcOn() && ++nfcMisses >= CHECKS) {
            setNfc(false)
        }
    }

    // Wallet controlla l'NFC solo all'apertura: si riapre quando è davvero pronto
    private fun reopenWallet(start: Long) {
        main.postDelayed({
            val elapsed = SystemClock.uptimeMillis() - start
            if (nfcOn() && elapsed >= 2000) {
                waitingNfc = false
                nfcMisses = 0
                packageManager.getLaunchIntentForPackage(WALLET)?.let {
                    startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                }
            } else if (elapsed < 8000) reopenWallet(start)
            else { waitingNfc = false; Log.w(TAG, "l'NFC non si è acceso") }
        }, 200)
    }

    private fun awake() = (getSystemService(POWER_SERVICE) as PowerManager).isInteractive
    private fun exercising() = (Settings.Global.getString(contentResolver, STATE) ?: "0") != "0"
    private fun nfcOn() = NfcAdapter.getDefaultAdapter(this)?.isEnabled == true
    private fun locationOn() =
        Settings.Secure.getInt(contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0

    private fun setNfc(on: Boolean) {
        try {
            val a = NfcAdapter.getDefaultAdapter(this) ?: return
            a.javaClass.getMethod(if (on) "enable" else "disable").invoke(a)
            Log.i(TAG, "NFC $on")
        } catch (e: Exception) { Log.w(TAG, "NFC: $e ${e.cause}") }
    }

    private fun setLocation(on: Boolean) {
        try {
            try {
                val lm = getSystemService(LocationManager::class.java)
                lm.javaClass.getMethod("setLocationEnabledForUser", Boolean::class.javaPrimitiveType, UserHandle::class.java)
                    .invoke(lm, on, Process.myUserHandle())
            } catch (e: Exception) {
                Settings.Secure.putInt(contentResolver, Settings.Secure.LOCATION_MODE, if (on) 3 else 0)
            }
            Log.i(TAG, "posizione $on")
        } catch (e: SecurityException) { Log.w(TAG, "posizione: $e") }
    }

    companion object {
        private const val TAG = "QuadranteToggle"
        private const val HEALTH = "com.samsung.android.wear.shealth"
        private const val WALLET = "com.google.android.apps.walletnfcrel"
        private const val STATE = "health_exercising_state"
        private const val CHECKS = 7
    }
}