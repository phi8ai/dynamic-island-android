package dev.phi8.dynamicisland

import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class IslandNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val extras = notification.extras
        val title = extras.getCharSequence("android.title")?.toString()?.take(40) ?: return
        val text = extras.getCharSequence("android.text")?.toString()?.take(65).orEmpty()
        val packageName = sbn.packageName
        if (packageName == this.packageName) return
        val message = if (text.isBlank()) title else "$title · $text"
        sendBroadcast(Intent(IslandService.ACTION_ISLAND_MESSAGE).setPackage(this.packageName).putExtra("message", message))
    }
}
