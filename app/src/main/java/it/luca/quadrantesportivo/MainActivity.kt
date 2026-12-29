package it.luca.quadrantesportivo

import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.nfc.NfcAdapter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

class MainActivity : Activity() {
    companion object {
        private const val HEALTH = "com.samsung.android.wear.shealth"
        private const val EXERCISE_ACTION = "$HEALTH.intent.action.VIEW_EXERCISE_ACTIVITY_TYPES"
        private const val GREEN = 0xFF1DB980.toInt()
        private const val BLUE = 0xFF008FB3.toInt()
        private const val DARK = 0xFF252C40.toInt()
        private const val PALE = 0xFFA9BCE8.toInt()
        private const val WHITE = Color.WHITE
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var surface: ControlSurface
    private var player: MediaController? = null
    private var compat: MediaControllerCompat? = null
    private var compatCallback: MediaControllerCompat.Callback? = null
    private var listenerGranted = false
    private var lastError: String? = null

    private val playerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = redraw()
        override fun onPlaybackStateChanged(state: PlaybackState?) = redraw()
    }

    private val ticker = object : Runnable {
        override fun run() {
            updateMediaSession()
            redraw()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        surface = ControlSurface()
        setContentView(surface)
        updateMediaSession()
    }

    override fun onResume() {
        super.onResume()
        updateMediaSession()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        player?.unregisterCallback(playerCallback)
        compatCallback?.let { compat?.unregisterCallback(it) }
        super.onDestroy()
    }

    private fun redraw() {
        if (::surface.isInitialized) surface.invalidate()
    }

    private fun hasMediaAccess(): Boolean = try {
        val manager = getSystemService(NotificationManager::class.java)
        manager.isNotificationListenerAccessGranted(ComponentName(this, MediaListener::class.java))
    } catch (_: Exception) {
        false
    }

    private fun updateMediaSession() {
        listenerGranted = hasMediaAccess()
        if (!listenerGranted) {
            player?.unregisterCallback(playerCallback)
            compatCallback?.let { compat?.unregisterCallback(it) }
            player = null
            compat = null
            compatCallback = null
            return
        }
        try {
            val manager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            val sessions = manager.getActiveSessions(ComponentName(this, MediaListener::class.java))
            val next = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: sessions.firstOrNull()
            if (next?.sessionToken != player?.sessionToken) {
                player?.unregisterCallback(playerCallback)
                compatCallback?.let { compat?.unregisterCallback(it) }
                player = next
                compat = next?.let {
                    MediaControllerCompat(this, MediaSessionCompat.Token.fromToken(it.sessionToken))
                }
                compatCallback = object : MediaControllerCompat.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadataCompat?) = redraw()
                    override fun onPlaybackStateChanged(state: PlaybackStateCompat?) = redraw()
                    override fun onShuffleModeChanged(shuffleMode: Int) = redraw()
                    override fun onRepeatModeChanged(repeatMode: Int) = redraw()
                }
                next?.registerCallback(playerCallback)
                compatCallback?.let { compat?.registerCallback(it, handler) }
            }
            lastError = null
        } catch (_: SecurityException) {
            listenerGranted = false
            lastError = "Autorizzazione media non concessa"
        } catch (_: Exception) {
            lastError = "Lettore multimediale non disponibile"
        }
    }

    private fun isPlaying(): Boolean = player?.playbackState?.state == PlaybackState.STATE_PLAYING

    private fun customAction(vararg terms: String): PlaybackState.CustomAction? =
        player?.playbackState?.customActions?.firstOrNull { action ->
            terms.any { "${action.action} ${action.name}".contains(it, ignoreCase = true) }
        }

    private fun toggleShuffle() {
        customAction("shuffle", "casual")?.let {
            player?.transportControls?.sendCustomAction(it, null)
            return
        }
        val controller = compat ?: return
        val next = if (controller.shuffleMode == PlaybackStateCompat.SHUFFLE_MODE_ALL) {
            PlaybackStateCompat.SHUFFLE_MODE_NONE
        } else {
            PlaybackStateCompat.SHUFFLE_MODE_ALL
        }
        controller.transportControls.setShuffleMode(next)
    }

    private fun cycleRepeat() {
        customAction("repeat", "ripet")?.let {
            player?.transportControls?.sendCustomAction(it, null)
            return
        }
        val controller = compat ?: return
        val next = when (controller.repeatMode) {
            PlaybackStateCompat.REPEAT_MODE_NONE -> PlaybackStateCompat.REPEAT_MODE_ALL
            PlaybackStateCompat.REPEAT_MODE_ALL -> PlaybackStateCompat.REPEAT_MODE_ONE
            else -> PlaybackStateCompat.REPEAT_MODE_NONE
        }
        controller.transportControls.setRepeatMode(next)
    }

    private fun openNotificationAccess() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun openSystemSettings(action: String) {
        try {
            startActivity(Intent(action))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun launchWorkout() {
        try {
            startActivity(Intent(EXERCISE_ACTION).setPackage(HEALTH))
        } catch (_: Exception) {
            val launchIntent = packageManager.getLaunchIntentForPackage(HEALTH)
            if (launchIntent != null) startActivity(launchIntent)
            else Toast.makeText(this, "Samsung Health non è disponibile", Toast.LENGTH_SHORT).show()
        }
    }

    private fun locationEnabled(): Boolean = try {
        Settings.Secure.getInt(contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0
    } catch (_: Exception) {
        false
    }

    private fun nfcEnabled(): Boolean = NfcAdapter.getDefaultAdapter(this)?.isEnabled == true

    private inner class ControlSurface : View(this@MainActivity) {
        private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        private val hitZones = mutableListOf<Pair<RectF, () -> Unit>>()
        private val dateFormat = SimpleDateFormat("EEE d MMM", Locale.ITALY)
        private val timeFormat = SimpleDateFormat("HH:mm", Locale.ITALY)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(Color.BLACK)
            val scale = min(width / 450f, height / 450f)
            val left = (width - 450f * scale) / 2f
            val top = (height - 450f * scale) / 2f
            canvas.save()
            canvas.translate(left, top)
            canvas.scale(scale, scale)
            hitZones.clear()

            drawText(canvas, "CONTROLLI MULTIMEDIALI", 225f, 35f, 16f, PALE)
            val metadata = player?.metadata
            val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: if (listenerGranted) "Nessuna musica in riproduzione" else "Abilita l'accesso multimediale"
            val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            drawText(canvas, title, 225f, 82f, 24f, WHITE, 370f)
            drawText(canvas, artist, 225f, 108f, 16f, PALE, 350f)
            drawText(canvas, timeFormat.format(Date()), 225f, 137f, 21f, 0xFF7FC4FF.toInt())

            val shuffleOn = compat?.shuffleMode == PlaybackStateCompat.SHUFFLE_MODE_ALL
            val repeat = compat?.repeatMode ?: PlaybackStateCompat.REPEAT_MODE_NONE
            val repeatLabel = when (repeat) {
                PlaybackStateCompat.REPEAT_MODE_ALL -> "RIP ∞"
                PlaybackStateCompat.REPEAT_MODE_ONE -> "RIP 1"
                else -> "RIP"
            }
            button(canvas, "CAS", 48f, 185f, 58f, 58f, if (shuffleOn) GREEN else DARK, 14f) { toggleShuffle() }
            button(canvas, "◀◀", 126f, 185f, 62f, 62f, DARK, 20f) {
                player?.transportControls?.skipToPrevious()
            }
            button(canvas, if (isPlaying()) "❚❚" else "▶", 225f, 185f, 76f, 76f, GREEN, 28f) {
                if (isPlaying()) player?.transportControls?.pause() else player?.transportControls?.play()
            }
            button(canvas, "▶▶", 324f, 185f, 62f, 62f, DARK, 20f) {
                player?.transportControls?.skipToNext()
            }
            button(canvas, repeatLabel, 402f, 185f, 62f, 62f,
                if (repeat == PlaybackStateCompat.REPEAT_MODE_NONE) DARK else GREEN, 14f) { cycleRepeat() }

            val accessText = if (listenerGranted) "Tocca i tasti per controllare la musica" else "CONSENTI ACCESSO ALLA MUSICA"
            drawText(canvas, accessText, 225f, 245f, 14f, PALE, 380f)
            if (!listenerGranted) {
                button(canvas, "ABILITA ACCESSO", 225f, 266f, 250f, 38f, BLUE, 14f) {
                    openNotificationAccess()
                }
            }

            button(canvas, "ALLENAMENTO", 225f, 307f, 350f, 48f, 0xFFFF6B5E.toInt(), 18f) {
                launchWorkout()
            }
            val nfcOn = nfcEnabled()
            val gpsOn = locationEnabled()
            button(canvas, if (nfcOn) "NFC · ATTIVO" else "NFC · SPENTO", 135f, 363f,
                126f, 46f, if (nfcOn) BLUE else DARK, 13f) {
                openSystemSettings(Settings.ACTION_NFC_SETTINGS)
            }
            button(canvas, if (gpsOn) "POS · ATTIVA" else "POS · SPENTA", 315f, 363f,
                126f, 46f, if (gpsOn) GREEN else DARK, 13f) {
                openSystemSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            }
            canvas.restore()
        }

        private fun drawText(
            canvas: Canvas,
            value: String,
            x: Float,
            baseline: Float,
            size: Float,
            color: Int,
            maxWidth: Float = 410f
        ) {
            paint.color = color
            paint.textSize = size
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            val fitted = TextUtils.ellipsize(value, paint, maxWidth, TextUtils.TruncateAt.END)
            canvas.drawText(fitted.toString(), x, baseline, paint)
        }

        private fun button(
            canvas: Canvas,
            label: String,
            x: Float,
            y: Float,
            buttonWidth: Float,
            buttonHeight: Float,
            color: Int,
            textSize: Float,
            action: () -> Unit
        ) {
            val bounds = RectF(
                x - buttonWidth / 2f,
                y - buttonHeight / 2f,
                x + buttonWidth / 2f,
                y + buttonHeight / 2f
            )
            paint.color = color
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(bounds, buttonHeight / 2f, buttonHeight / 2f, paint)
            drawText(canvas, label, x, y + textSize * 0.34f, textSize, WHITE, buttonWidth - 10f)
            hitZones.add(bounds to action)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.action != MotionEvent.ACTION_UP) return true
            val scale = min(width / 450f, height / 450f)
            val left = (width - 450f * scale) / 2f
            val top = (height - 450f * scale) / 2f
            val x = (event.x - left) / scale
            val y = (event.y - top) / scale
            hitZones.firstOrNull { it.first.contains(x, y) }?.second?.invoke()
            invalidate()
            return true
        }
    }
}

