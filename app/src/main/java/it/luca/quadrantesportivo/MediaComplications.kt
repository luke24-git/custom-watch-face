package it.luca.quadrantesportivo

import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.location.LocationManager
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.nfc.NfcAdapter
import android.provider.Settings
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import java.util.Locale
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService

internal object MediaSessionSnapshot {
    private fun listenerComponent(context: Context) = ComponentName(context, MediaListener::class.java)

    fun hasAccess(context: Context): Boolean = try {
        context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(listenerComponent(context))
    } catch (_: Exception) { false }

    fun controller(context: Context): MediaControllerCompat? {
        return try {
            val listener = listenerComponent(context)
            if (!hasAccess(context)) null
            else {
                val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val sessions = manager.getActiveSessions(listener)
                val active = sessions.firstOrNull { it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING }
                    ?: sessions.firstOrNull()
                active?.let { MediaControllerCompat(context, MediaSessionCompat.Token.fromToken(it.sessionToken)) }
            }
        } catch (_: Exception) { null }
    }

    fun hasActiveTrack(context: Context): Boolean = PhoneLink.title(context).isNotBlank()
    fun title(context: Context): String = PhoneLink.title(context).ifBlank { "NESSUN BRANO" }
    fun artist(context: Context): String = PhoneLink.artist(context)
    fun playing(context: Context): Boolean = PhoneLink.playing(context)

    fun shuffle(context: Context): Boolean = PhoneLink.shuffle(context)
    fun repeat(context: Context): Int = PhoneLink.repeat(context)
    fun nfc(context: Context): Boolean = try { NfcAdapter.getDefaultAdapter(context)?.isEnabled == true } catch (_: Exception) { false }
    fun location(context: Context): Boolean = try { context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true } catch (_: Exception) { false }
}

internal object ComplicationRefresh {
    fun requestAll(context: Context) {
        val providers = listOf(MediaTitleComplication::class.java, NfcStatusComplication::class.java,
            LocationStatusComplication::class.java, ShuffleStatusComplication::class.java, RepeatStatusComplication::class.java,
            PlaybackStatusComplication::class.java, PreviousStatusComplication::class.java, NextStatusComplication::class.java)
        providers.forEach { provider ->
            try { ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, provider)).requestUpdateAll() }
            catch (_: Exception) { }
        }
    }
}

abstract class WatchStatusComplication : SuspendingComplicationDataSourceService() {
    protected abstract val displayName: String
    protected abstract val actionActivity: Class<out Activity>
    protected abstract fun currentText(): String
    protected open val previewText: String = "Quadrante Sportivo"

    private fun actionIntent(): PendingIntent =
        PendingIntent.getActivity(this, actionActivity.name.hashCode(), Intent(this, actionActivity),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    protected fun makeData(text: String, title: String? = null, iconResource: Int? = null): ComplicationData {
        val content = PlainComplicationText.Builder(text).build()
        val description = PlainComplicationText.Builder(displayName).build()
        val builder = LongTextComplicationData.Builder(content, description).setTapAction(actionIntent())
        if (!title.isNullOrBlank()) builder.setTitle(PlainComplicationText.Builder(title).build())
        if (iconResource != null) {
            val image = MonochromaticImage.Builder(Icon.createWithResource(this, iconResource)).build()
            builder.setMonochromaticImage(image)
        }
        return builder.build()
    }

    protected fun makeIconData(iconResource: Int, descriptionText: String): ComplicationData {
        val image = MonochromaticImage.Builder(Icon.createWithResource(this, iconResource)).build()
        val description = PlainComplicationText.Builder(descriptionText).build()
        return MonochromaticImageComplicationData.Builder(image, description).setTapAction(actionIntent()).build()
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData = makeData(currentText())
    override fun getPreviewData(type: ComplicationType): ComplicationData = makeData(previewText)
}

class MediaTitleComplication : WatchStatusComplication() {
    override val displayName = "Brano in riproduzione"
    override val actionActivity = PlayPauseActionActivity::class.java
    override val previewText = "♫ Titolo del brano"
    override fun currentText() = MediaSessionSnapshot.title(this)

    private fun songData(): ComplicationData {
        val title = MediaSessionSnapshot.title(this)
        val artist = if (title == "NESSUN BRANO" || title == "ABILITA ACCESSO MUSICA") "" else MediaSessionSnapshot.artist(this)
        val line = if (artist.isBlank() || title == "NESSUN BRANO" || title == "ABILITA ACCESSO MUSICA") title else "♫ $title"
        return makeData(line, artist)
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData =
        if (MediaSessionSnapshot.hasActiveTrack(this)) songData() else NoDataComplicationData()
    override fun getPreviewData(type: ComplicationType): ComplicationData = makeData("♫ Titolo del brano", "Nome artista")
}

class NfcStatusComplication : WatchStatusComplication() {
    override val displayName = "Stato NFC"
    override val actionActivity = NfcSettingsActivity::class.java
    override val previewText = "NFC OFF"
    override fun currentText() = if (MediaSessionSnapshot.nfc(this)) "NFC ON" else "NFC OFF"
    private fun currentIcon() = if (MediaSessionSnapshot.nfc(this)) R.drawable.ic_nfc_on else R.drawable.ic_nfc_off
    override suspend fun onComplicationRequest(request: ComplicationRequest) =
        makeData(currentText(), iconResource = currentIcon())
    override fun getPreviewData(type: ComplicationType) = makeData(previewText, iconResource = R.drawable.ic_nfc_off)
}

class LocationStatusComplication : WatchStatusComplication() {
    override val displayName = "Stato posizione"
    override val actionActivity = LocationSettingsActivity::class.java
    override val previewText = "POS OFF"
    override fun currentText() = if (MediaSessionSnapshot.location(this)) "POS ON" else "POS OFF"
    private fun currentIcon() = if (MediaSessionSnapshot.location(this)) R.drawable.ic_location_on else R.drawable.ic_location_off
    override suspend fun onComplicationRequest(request: ComplicationRequest) =
        makeData(currentText(), iconResource = currentIcon())
    override fun getPreviewData(type: ComplicationType) = makeData(previewText, iconResource = R.drawable.ic_location_off)
}
class ShuffleStatusComplication : WatchStatusComplication() {
    override val displayName = "Riproduzione casuale"
    override val actionActivity = ShuffleActionActivity::class.java
    override val previewText = "Riproduzione casuale disattivata"
    override fun currentText() = if (MediaSessionSnapshot.shuffle(this)) "Casuale attiva" else "Casuale disattivata"
    private fun currentIcon() = if (MediaSessionSnapshot.shuffle(this)) R.drawable.ic_shuffle_on else R.drawable.ic_shuffle_off
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData =
        if (MediaSessionSnapshot.hasActiveTrack(this)) makeIconData(currentIcon(), currentText()) else NoDataComplicationData()
    override fun getPreviewData(type: ComplicationType) = makeIconData(R.drawable.ic_shuffle_off, previewText)
}

class RepeatStatusComplication : WatchStatusComplication() {
    override val displayName = "Ripetizione"
    override val actionActivity = RepeatActionActivity::class.java
    override val previewText = "Ripetizione disattivata"
    override fun currentText() = when (MediaSessionSnapshot.repeat(this)) {
        PlaybackStateCompat.REPEAT_MODE_ONE -> "Ripeti brano"
        PlaybackStateCompat.REPEAT_MODE_ALL -> "Ripeti album"
        else -> "Ripetizione disattivata"
    }
    private fun currentIcon() = when (MediaSessionSnapshot.repeat(this)) {
        PlaybackStateCompat.REPEAT_MODE_ONE -> R.drawable.ic_repeat_one
        PlaybackStateCompat.REPEAT_MODE_ALL -> R.drawable.ic_repeat_all
        else -> R.drawable.ic_repeat_off
    }
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData =
        if (MediaSessionSnapshot.hasActiveTrack(this)) makeIconData(currentIcon(), currentText()) else NoDataComplicationData()
    override fun getPreviewData(type: ComplicationType) = makeIconData(R.drawable.ic_repeat_off, previewText)
}

class PlaybackStatusComplication : WatchStatusComplication() {
    override val displayName = "Stato riproduzione"
    override val actionActivity = PlayPauseActionActivity::class.java
    override val previewText = "Riproduci"
    override fun currentText() = if (MediaSessionSnapshot.playing(this)) "Pausa" else "Riproduci"
    private fun currentIcon() = if (MediaSessionSnapshot.playing(this)) R.drawable.ic_pause else R.drawable.ic_play
    override suspend fun onComplicationRequest(request: ComplicationRequest) =
        if (MediaSessionSnapshot.hasActiveTrack(this)) makeIconData(currentIcon(), currentText()) else NoDataComplicationData()
    override fun getPreviewData(type: ComplicationType) = makeIconData(R.drawable.ic_play, previewText)
}

class PreviousStatusComplication : WatchStatusComplication() {
    override val displayName = "Brano precedente"
    override val actionActivity = PreviousActionActivity::class.java
    override val previewText = "Brano precedente"
    override fun currentText() = "Brano precedente"
    override suspend fun onComplicationRequest(request: ComplicationRequest) =
        if (MediaSessionSnapshot.hasActiveTrack(this)) makeIconData(R.drawable.ic_previous, currentText()) else NoDataComplicationData()
    override fun getPreviewData(type: ComplicationType) = makeIconData(R.drawable.ic_previous, previewText)
}

class NextStatusComplication : WatchStatusComplication() {
    override val displayName = "Brano successivo"
    override val actionActivity = NextActionActivity::class.java
    override val previewText = "Brano successivo"
    override fun currentText() = "Brano successivo"
    override suspend fun onComplicationRequest(request: ComplicationRequest) =
        if (MediaSessionSnapshot.hasActiveTrack(this)) makeIconData(R.drawable.ic_next, currentText()) else NoDataComplicationData()
    override fun getPreviewData(type: ComplicationType) = makeIconData(R.drawable.ic_next, previewText)
}

