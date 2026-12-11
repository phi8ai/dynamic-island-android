package dev.phi8.dynamicisland

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

class IslandService : Service() {
    private lateinit var windowManager: WindowManager
    private var pill: TextView? = null
    private var currentMessage = "Dynamic Island is active"
    private val systemEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                    currentMessage = if (charging) "⚡ Charging · $level%" else "Battery · $level%"
                    render()
                }
                ACTION_ISLAND_MESSAGE -> {
                    currentMessage = intent.getStringExtra("message") ?: currentMessage
                    render()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(41, buildNotification())
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(ACTION_ISLAND_MESSAGE)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(systemEvents, filter, RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(systemEvents, filter)
        render()
    }

    private fun render() {
        if (!android.provider.Settings.canDrawOverlays(this)) { stopSelf(); return }
        if (pill == null) {
            pill = TextView(this).apply {
                setTextColor(Color.WHITE)
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setPadding(30, 14, 30, 14)
                background = GradientDrawable().apply {
                    setColor(Color.BLACK)
                    cornerRadius = 100f
                    setStroke(1, 0xFF33333B.toInt())
                }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 8 }
            windowManager.addView(pill, params)
        }
        pill?.text = currentMessage
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("island_status", "Island status", NotificationManager.IMPORTANCE_LOW))
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "island_status") else Notification.Builder(this)
        return builder.setContentTitle("Dynamic Island is running")
            .setContentText("Tap the app to manage your overlay and permissions")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
    }

    override fun onDestroy() {
        try { unregisterReceiver(systemEvents) } catch (_: Exception) {}
        pill?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        pill = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_ISLAND_MESSAGE = "dev.phi8.dynamicisland.MESSAGE"
    }
}
