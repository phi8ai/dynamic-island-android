package dev.phi8.dynamicisland

import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class IslandNotificationListener : NotificationListenerService() {
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()
    private var activeController: MediaController? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshSessions()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn?.notification ?: return
        if (sbn.packageName == packageName) return
        val extras = n.extras
        val title = extras.getCharSequence("android.title")?.toString()?.take(40) ?: return
        val text = extras.getCharSequence("android.text")?.toString()?.take(65).orEmpty()
        sendBroadcast(Intent(IslandService.ACTION_NOTIFICATION).setPackage(packageName)
            .putExtra("message", if (text.isBlank()) title else "$title · $text"))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshSessions()
    }

    private fun refreshSessions() {
        try {
            val sessions = activeSessions.orEmpty()
            val chosen = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: sessions.firstOrNull()
            activeController = chosen
            sessions.forEach { controller ->
                if (!callbacks.containsKey(controller)) {
                    val callback = object : MediaController.Callback() {
                        override fun onMetadataChanged(metadata: android.media.MediaMetadata?) = publish(controller)
                        override fun onPlaybackStateChanged(state: PlaybackState?) = publish(controller)
                        override fun onSessionDestroyed() = refreshSessions()
                    }
                    callbacks[controller] = callback
                    controller.registerCallback(callback)
                }
            }
            callbacks.keys.filter { old -> sessions.none { it.sessionToken == old.sessionToken } }
                .forEach { old -> callbacks.remove(old)?.let(old::unregisterCallback) }
            if (chosen != null) publish(chosen) else publish(null)
        } catch (_: SecurityException) {
            publish(null)
        } catch (_: IllegalStateException) {
            publish(null)
        }
    }

    private fun publish(controller: MediaController?) {
        val metadata = controller?.metadata
        val state = controller?.playbackState?.state ?: PlaybackState.STATE_NONE
        val playing = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        sendBroadcast(Intent(IslandService.ACTION_MUSIC).setPackage(packageName)
            .putExtra("title", metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE).orEmpty())
            .putExtra("artist", metadata?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST).orEmpty())
            .putExtra("album", metadata?.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM).orEmpty())
            .putExtra("playing", playing)
            .putExtra("available", controller != null))
    }

    companion object {
        @Volatile private var instance: IslandNotificationListener? = null

        fun control(action: String) {
            val service = instance ?: return
            val controller = service.activeController ?: return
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

    override fun onListenerConnectedCompat() { }
    override fun onListenerDisconnected() {
        callbacks.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        callbacks.clear()
        activeController = null
        publish(null)
        super.onListenerDisconnected()
    }
}