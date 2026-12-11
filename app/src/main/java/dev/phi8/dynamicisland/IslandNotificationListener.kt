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

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener {
        refreshSessions()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        sessionManager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
        try {
            sessionManager.addOnActiveSessionsChangedListener(
                sessionsChanged,
                ComponentName(this, IslandNotificationListener::class.java)
            )
        } catch (_: SecurityException) { }
        refreshSessions()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        if (sbn.packageName == packageName) return
        val extras = notification.extras
        val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (
            extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(android.app.Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)
            )?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        sendBroadcast(Intent(IslandService.ACTION_NOTIFICATION).setPackage(packageName)
            .putExtra("title", title.take(80))
            .putExtra("text", text.take(180))
            .putExtra("package", sbn.packageName))
        refreshSessions()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        sendBroadcast(Intent(IslandService.ACTION_NOTIFICATION_CLEAR).setPackage(packageName)
            .putExtra("package", sbn.packageName))
        refreshSessions()
    }

    private fun refreshSessions() {
        try {
            val sessions = sessionManager.getActiveSessions(
                ComponentName(this, IslandNotificationListener::class.java)
            )
            val chosen = sessions.firstOrNull {
                it.playbackState?.state == PlaybackState.STATE_PLAYING ||
                    it.playbackState?.state == PlaybackState.STATE_BUFFERING
            } ?: sessions.firstOrNull()
            activeController = chosen

            sessions.forEach { controller ->
                if (!callbacks.containsKey(controller)) {
                    val callback = object : MediaController.Callback() {
                        override fun onMetadataChanged(metadata: MediaMetadata?) = publish(controller)
                        override fun onPlaybackStateChanged(state: PlaybackState?) = publish(controller)
                        override fun onSessionDestroyed() = refreshSessions()
                    }
                    callbacks[controller] = callback
                    controller.registerCallback(callback)
                }
            }
            callbacks.keys.filter { old -> sessions.none { it.sessionToken == old.sessionToken } }
                .forEach { old -> callbacks.remove(old)?.let(old::unregisterCallback) }

            publish(chosen)
        } catch (_: SecurityException) {
            publish(null)
        } catch (_: IllegalStateException) {
            publish(null)
        }
    }

    private fun publish(controller: MediaController?) {
        val metadata = controller?.metadata
        val state = controller?.playbackState
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        val available = controller != null && (title.isNotBlank() || artist.isNotBlank())
        val playing = state?.state == PlaybackState.STATE_PLAYING ||
            state?.state == PlaybackState.STATE_BUFFERING
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val position = state?.position ?: 0L
        sendBroadcast(Intent(IslandService.ACTION_MUSIC).setPackage(packageName)
            .putExtra("available", available)
            .putExtra("title", title)
            .putExtra("artist", artist)
            .putExtra("playing", playing)
            .putExtra("duration", duration)
            .putExtra("position", position))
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
