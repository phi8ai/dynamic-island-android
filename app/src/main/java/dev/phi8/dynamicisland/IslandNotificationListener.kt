package dev.phi8.dynamicisland

import android.content.ComponentName
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class IslandNotificationListener : NotificationListenerService() {
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()
    private var activeController: MediaController? = null
    private lateinit var sessionManager: MediaSessionManager

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { refreshSessions() }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        sessionManager = getSystemService(MediaSessionManager::class.java)
        try {
            sessionManager.addOnActiveSessionsChangedListener(
                sessionsChanged,
                ComponentName(this, IslandNotificationListener::class.java)
            )
        } catch (_: SecurityException) { }
        refreshSessions()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshSessions()
        val n = sbn?.notification ?: return
        if (sbn.packageName == packageName) return
        val extras = n.extras
        val title = extras.getCharSequence("android.title")?.toString()?.take(40) ?: return
        val text = extras.getCharSequence("android.text")?.toString()?.take(65).orEmpty()
        sendBroadcast(Intent(IslandService.ACTION_NOTIFICATION).setPackage(packageName)
            .putExtra("message", if (text.isBlank()) title else "$title · $text"))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) { refreshSessions() }

    private fun refreshSessions() {
        try {
            val sessions = sessionManager.getActiveSessions(
                ComponentName(this, IslandNotificationListener::class.java)
            )
            val chosen = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: sessions.firstOrNull()
            activeController = chosen
            sessions.forEach { controller ->
                if (!callbacks.containsKey(controller)) {
                    val callback = object : MediaController.Callback() {
                        override fun onMetadataChanged(metadata: MediaMetadata?) { publish(controller) }
                        override fun onPlaybackStateChanged(state: PlaybackState?) { publish(controller) }
                        override fun onSessionDestroyed() { refreshSessions() }
                    }
                    callbacks[controller] = callback
                    controller.registerCallback(callback)
                }
            }
            callbacks.keys.filter { old -> sessions.none { it.sessionToken == old.sessionToken } }
                .forEach { old -> callbacks.remove(old)?.let(old::unregisterCallback) }
            publish(chosen)
        } catch (_: SecurityException) { publish(null) }
        catch (_: IllegalStateException) { publish(null) }
    }

    private fun publish(controller: MediaController?) {
        val metadata = controller?.metadata
        val state = controller?.playbackState?.state ?: PlaybackState.STATE_NONE
        val playing = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        sendBroadcast(Intent(IslandService.ACTION_MUSIC).setPackage(packageName)
            .putExtra("title", metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty())
            .putExtra("artist", metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty())
            .putExtra("album", metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty())
            .putExtra("playing", playing).putExtra("available", controller != null))
    }

    override fun onListenerDisconnected() {
        try { sessionManager.removeOnActiveSessionsChangedListener(sessionsChanged) } catch (_: Exception) { }
        callbacks.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        callbacks.clear()
        activeController = null
        instance = null
        publish(null)
        super.onListenerDisconnected()
    }

    companion object {
        @Volatile private var instance: IslandNotificationListener? = null
        fun control(action: String) {
            val controller = instance?.activeController ?: return
            try {
                when (action) {
                    "play_pause" -> if (controller.playbackState?.state == PlaybackState.STATE_PLAYING)
                        controller.transportControls.pause() else controller.transportControls.play()
                    "next" -> controller.transportControls.skipToNext()
                    "previous" -> controller.transportControls.skipToPrevious()
                }
            } catch (_: SecurityException) { }
        }
    }
}