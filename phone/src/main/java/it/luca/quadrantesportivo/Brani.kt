package it.luca.quadrantesportivo

import android.app.AlarmManager
import android.app.Notification
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService

/** Ultima app passata in primo piano (serve anche ai tasti del quadrante). */
private var foreground = ""

private fun player(context: Context): MediaController? {
    val sessions = context.getSystemService(MediaSessionManager::class.java)
        .getActiveSessions(ComponentName(context, Brani::class.java))
    return sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        ?: sessions.firstOrNull { it.packageName == foreground }
        ?: sessions.firstOrNull()
}

private fun customAction(controller: MediaController?, vararg terms: String) =
    controller?.playbackState?.customActions?.firstOrNull { action ->
        val value = "${action.action} ${action.name}".lowercase()
        terms.any(value::contains)
    }

// YT Music: il nome dell'azione descrive lo stato attuale
private fun shuffleOn(controller: MediaController?): Boolean {
    val name = customAction(controller, "shuffle", "casual")?.name?.toString()?.lowercase() ?: return false
    return listOf("non attiv", "disattiv", "off").none(name::contains)
}

/** 0 = spenta, 1 = brano, 2 = tutto (come in PlaybackStateCompat). */
private fun repeatMode(controller: MediaController?): Int {
    val name = customAction(controller, "repeat", "ripet")?.name?.toString()?.lowercase() ?: return 0
    return when {
        listOf("non attiv", "disattiv", "nessun", "off").any(name::contains) -> 0
        listOf("uno", "repeat one", "brano", "singol", "1").any(name::contains) -> 1
        else -> 2
    }
}

/** Manda il brano all'orologio ogni volta che cambia. */
class Brani : NotificationListenerService() {
    private var current: MediaController? = null
    private var watched = listOf<MediaController>()
    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = update()
        override fun onPlaybackStateChanged(state: PlaybackState?) = update()
    }
    private val changed = MediaSessionManager.OnActiveSessionsChangedListener { follow() }

    private val handler = Handler(Looper.getMainLooper())
    private val expire = AlarmManager.OnAlarmListener { send() }
    private var pausedSince = 0L
    private var checked = 0L
    private val resend = Runnable { send() }

    private fun update() {
        send()
        handler.removeCallbacks(resend)
        handler.postDelayed(resend, 1_000)
    }

    private fun updateForeground() {
        val now = System.currentTimeMillis()
        val since = if (checked == 0L) now - 3_600_000 else checked - 1_000
        val events = getSystemService(UsageStatsManager::class.java).queryEvents(since, now)
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) foreground = event.packageName
        }
        checked = now
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) { if (watched.any { it.packageName == sbn.packageName }) send() }
    override fun onNotificationRemoved(sbn: StatusBarNotification) { if (watched.any { it.packageName == sbn.packageName }) send() }

    // Ogni minuto legge km e calorie da Samsung Health
    private val health = object : Runnable {
        override fun run() {
            Salute.send(applicationContext)
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onListenerConnected() {
        handler.removeCallbacks(health)
        handler.post(health)
        getSystemService(MediaSessionManager::class.java)
            .addOnActiveSessionsChangedListener(changed, ComponentName(this, Brani::class.java))
        follow()
    }

    override fun onListenerDisconnected() {
        handler.removeCallbacks(health)
        getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(changed)
        watched.forEach { it.unregisterCallback(callback) }
        getSystemService(AlarmManager::class.java).cancel(expire)
    }

    private fun follow() {
        // Si ascoltano tutti i player, non solo quello scelto
        watched.forEach { it.unregisterCallback(callback) }
        watched = getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(ComponentName(this, Brani::class.java))
        watched.forEach { it.registerCallback(callback) }
        send()
    }

    private fun send() {
        getSystemService(AlarmManager::class.java).cancel(expire)
        updateForeground()
        current = player(this)
        val playing = current?.playbackState?.state == PlaybackState.STATE_PLAYING
        val notified = activeNotifications.any {
            it.packageName == current?.packageName && it.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
        }
        var visible = notified
        // In pausa il brano resta per 5 minuti, poi si toglie dal quadrante
        if (playing) pausedSince = 0L
        else if (notified) {
            val now = SystemClock.elapsedRealtime()
            if (pausedSince == 0L) pausedSince = now
            val end = pausedSince + 300_000
            visible = now < end
            // Con un allarme scatta anche se il telefono dorme
            if (visible) getSystemService(AlarmManager::class.java)
                .setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, "brano", expire, handler)
        }
        val metadata = if (visible) current?.metadata else null
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().replace("\n", " ")
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty().replace("\n", " ")
        val data = "$title\n$artist\n$playing\n${shuffleOn(current)}\n${repeatMode(current)}".toByteArray()
        Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
            nodes.forEach { Wearable.getMessageClient(this).sendMessage(it.id, "/brano", data) }
        }
    }
}

/** Esegue i tasti premuti sul quadrante. */
class Comandi : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        val controller = player(this) ?: return
        when (String(event.data)) {
            "prev" -> controller.transportControls.skipToPrevious()
            "next" -> controller.transportControls.skipToNext()
            "shuffle" -> customAction(controller, "shuffle", "casual")?.let { controller.transportControls.sendCustomAction(it, null) }
            "repeat" -> customAction(controller, "repeat", "ripet")?.let { controller.transportControls.sendCustomAction(it, null) }
            "toggle" ->
                if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) controller.transportControls.pause()
                else controller.transportControls.play()
        }
    }
}
