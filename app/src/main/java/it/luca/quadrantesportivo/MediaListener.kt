package it.luca.quadrantesportivo

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MediaListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private var sessions: MediaSessionManager? = null
    private var sessionListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val callbacks = mutableMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()

    private val periodicRefresh = object : Runnable {
        override fun run() {
            ComplicationRefresh.requestAll(this@MediaListener)
            handler.postDelayed(this, 30_000L)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            val manager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            sessions = manager
            val component = ComponentName(this, MediaListener::class.java)
            val listener = MediaSessionManager.OnActiveSessionsChangedListener { controllers -> syncControllers(controllers.orEmpty()) }
            sessionListener = listener
            manager.addOnActiveSessionsChangedListener(listener, component, handler)
            syncControllers(manager.getActiveSessions(component))
        } catch (_: Exception) { }
        handler.removeCallbacks(periodicRefresh)
        handler.postDelayed(periodicRefresh, 30_000L)
        ComplicationRefresh.requestAll(this)
    }

    private fun syncControllers(active: List<MediaController>) {
        val tokens = active.map { it.sessionToken }.toSet()
        callbacks.keys.filter { it !in tokens }.toList().forEach { token ->
            callbacks.remove(token)?.let { (controller, registered) -> controller.unregisterCallback(registered) }
        }
        active.forEach { controller ->
            if (!callbacks.containsKey(controller.sessionToken)) {
                val registered = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) = ComplicationRefresh.requestAll(this@MediaListener)
                    override fun onPlaybackStateChanged(state: PlaybackState?) = ComplicationRefresh.requestAll(this@MediaListener)
                    override fun onSessionEvent(event: String, extras: Bundle?) = ComplicationRefresh.requestAll(this@MediaListener)
                }
                controller.registerCallback(registered, handler)
                callbacks[controller.sessionToken] = controller to registered
            }
        }
        ComplicationRefresh.requestAll(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) { ComplicationRefresh.requestAll(this) }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { ComplicationRefresh.requestAll(this) }

    override fun onListenerDisconnected() {
        handler.removeCallbacks(periodicRefresh)
        sessionListener?.let { sessions?.removeOnActiveSessionsChangedListener(it) }
        sessionListener = null
        callbacks.values.forEach { (controller, registered) -> controller.unregisterCallback(registered) }
        callbacks.clear()
        super.onListenerDisconnected()
    }
}
