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
import androidx.health.services.client.HealthServices
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.PassiveListenerCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DeltaDataType
import androidx.health.services.client.data.PassiveListenerConfig
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import java.time.LocalDate
import java.util.Locale

/** NFC solo con Google Wallet, posizione solo con Samsung Health o in allenamento. */
class LifecycleToggleAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var healthMisses = 0
    private var nfcMisses = 0
    private var waitingNfc = false
    private var health: LiveHealth? = null
    private var level = -1

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val now = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            if (now != level) { level = now; health?.refresh() }
        }
    }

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
                health?.start()
                main.postDelayed(check, 800)
            } else {
                health?.stop()
                main.postDelayed(standby, 120_000)
            }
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
        health = LiveHealth(this)
        registerReceiver(battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (awake()) health?.start()
    }

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(workout)
        runCatching { unregisterReceiver(screen) }
        health?.close()
        runCatching { unregisterReceiver(battery) }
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

/** Passi e battito letti da Health Services finché lo schermo è acceso. */
class LiveHealth(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val passive = HealthServices.getClient(context).passiveMonitoringClient
    private val measure = HealthServices.getClient(context).measureClient
    private var running = false
    private var listening = false

    private val steps = object : PassiveListenerCallback {
        override fun onRegistered() { Log.i(TAG, "passi: registrato") }
        override fun onRegistrationFailed(throwable: Throwable) {
            listening = false
            Log.w(TAG, "passi: registrazione fallita $throwable")
        }
        override fun onPermissionLost() {
            listening = false
            Log.w(TAG, "passi: permesso mancante")
        }
        override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
            val value = dataPoints.getData(DataType.STEPS_DAILY).lastOrNull()?.value ?: return
            Log.i(TAG, "passi: $value")
            prefs(context).edit().putInt("steps", value.toInt()).putLong("day", today()).apply()
            refresh()
        }
    }

    private val heart = object : MeasureCallback {
        override fun onRegistered() { Log.i(TAG, "battito: registrato") }
        override fun onRegistrationFailed(throwable: Throwable) { Log.w(TAG, "battito: registrazione fallita $throwable") }
        override fun onAvailabilityChanged(dataType: DeltaDataType<*, *>, availability: Availability) = Unit
        override fun onDataReceived(data: DataPointContainer) {
            val value = data.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.toInt() ?: return
            if (value <= 0 || value == prefs(context).getInt("heart", 0)) return
            prefs(context).edit().putInt("heart", value).apply()
            refresh()
        }
    }

    // chiede i passi accumulati senza aspettare il prossimo invio del sistema
    private val flush = object : Runnable {
        override fun run() {
            runCatching { passive.flushAsync() }
            refresh()
            main.postDelayed(this, 10_000)
        }
    }

    fun start() {
        if (running) return
        running = true
        if (!listening) runCatching {
            listening = true
            val config = PassiveListenerConfig.builder().setDataTypes(setOf(DataType.STEPS_DAILY)).build()
            passive.setPassiveListenerCallback(config, steps)
        }.onFailure { listening = false; Log.w(TAG, "passi: $it") }
        runCatching { measure.registerMeasureCallback(DataType.HEART_RATE_BPM, heart) }
            .onFailure { Log.w(TAG, "battito: $it") }
        main.post(flush)
    }

    fun stop() {
        if (!running) return
        running = false
        main.removeCallbacks(flush)
        runCatching { measure.unregisterMeasureCallbackAsync(DataType.HEART_RATE_BPM, heart) }
    }

    fun close() {
        stop()
        listening = false
        runCatching { passive.clearPassiveListenerCallbackAsync() }
    }

    fun refresh() {
        runCatching {
            ComplicationDataSourceUpdateRequester
                .create(context, ComponentName(context, HealthComplication::class.java)).requestUpdateAll()
        }
    }

    companion object {
        private const val TAG = "QuadranteSalute"
        fun prefs(context: Context) = context.getSharedPreferences("salute", Context.MODE_PRIVATE)
        fun today() = LocalDate.now().toEpochDay()
    }
}

/** value = passi, max = 1000000 + battito, min = -batteria: tre numeri in un solo riquadro. */
class HealthComplication : SuspendingComplicationDataSourceService() {
    private fun data(steps: Int, heart: Int, battery: Int, km: String, kcal: String): ComplicationData {
        val text = PlainComplicationText.Builder("$steps").build()
        return RangedValueComplicationData.Builder(steps.toFloat(), -battery.toFloat(), 1_000_000f + heart, text)
            .setText(PlainComplicationText.Builder(km).build())
            .setTitle(PlainComplicationText.Builder(kcal).build()).build()
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData {
        val p = LiveHealth.prefs(this)
        val steps = if (p.getLong("day", 0) == LiveHealth.today()) p.getInt("steps", 0) else 0
        val battery = getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val fresh = p.getLong("healthDay", 0) == LiveHealth.today()
        val km = if (fresh) String.format(Locale.ITALY, "%.2f", (p.getFloat("meters", 0f) / 10).toInt() / 100f) else "--"
        val kcal = if (fresh) "${p.getFloat("kcal", 0f).toInt()}" else "--"
        return data(steps, p.getInt("heart", 0), battery, km, kcal)
    }

    override fun getPreviewData(type: ComplicationType) = data(5230, 72, 80, "3,90", "210")
}
