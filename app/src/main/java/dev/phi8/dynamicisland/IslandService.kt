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
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class IslandService : Service() {
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null
    private var expanded = false
    private var message = "Dynamic Island"
    private var title = ""
    private var artist = ""
    private var playing = false
    private var hasMedia = false
    private var batteryText = "Battery"

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                    batteryText = if (charging) "⚡ $level%" else "Battery $level%"
                    if (!hasMedia) render()
                }
                ACTION_NOTIFICATION -> {
                    if (!hasMedia) { message = intent.getStringExtra("message") ?: message; render() }
                }
                ACTION_MUSIC -> {
                    hasMedia = intent.getBooleanExtra("available", false)
                    title = intent.getStringExtra("title").orEmpty()
                    artist = intent.getStringExtra("artist").orEmpty()
                    playing = intent.getBooleanExtra("playing", false)
                    if (title.isBlank() && artist.isBlank()) hasMedia = false
                    render()
                }
                ACTION_CONTROL -> IslandNotificationListener.control(intent.getStringExtra("control").orEmpty())
                ACTION_TOGGLE -> { expanded = !expanded; render() }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(41, buildNotification())
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(ACTION_NOTIFICATION); addAction(ACTION_MUSIC)
            addAction(ACTION_CONTROL); addAction(ACTION_TOGGLE)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
        registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { receiver.onReceive(this, it) }
        render()
    }

    private fun render() {
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.BLACK); cornerRadius = dp(if (expanded) 28 else 40).toFloat()
                setStroke(dp(1), 0xFF303038.toInt())
            }
            isClickable = true
            setOnClickListener { expanded = !expanded; render() }
        }
        val headline = if (hasMedia) title.ifBlank { "Now playing" } else batteryText
        val first = TextView(this).apply {
            text = if (hasMedia) "♫  $headline" else "⚡  $headline"
            setTextColor(Color.WHITE); textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1; gravity = Gravity.CENTER
        }
        view.addView(first, LinearLayout.LayoutParams(dp(if (expanded) 280 else 176), dp(22)))
        if (expanded && hasMedia) {
            view.addView(TextView(this).apply {
                text = artist; setTextColor(0xFFB7B7C2.toInt()); textSize = 11f
                gravity = Gravity.CENTER; maxLines = 1
            }, LinearLayout.LayoutParams(dp(280), dp(20)))
            val controls = LinearLayout(this).apply { gravity = Gravity.CENTER }
            controls.addView(controlButton("⏮") { sendControl("previous") })
            controls.addView(controlButton(if (playing) "Ⅱ" else "▶") { sendControl("play_pause") })
            controls.addView(controlButton("⏭") { sendControl("next") })
            view.addView(controls, LinearLayout.LayoutParams(dp(240), dp(42)))
        } else if (expanded) {
            view.addView(TextView(this).apply {
                text = message; setTextColor(0xFFB7B7C2.toInt()); textSize = 11f; gravity = Gravity.CENTER
            })
        } else if (hasMedia) {
            view.addView(TextView(this).apply {
                text = (if (playing) "Playing" else "Paused") + " · " + artist
                setTextColor(0xFFB7B7C2.toInt()); textSize = 10f; gravity = Gravity.CENTER; maxLines = 1
            }, LinearLayout.LayoutParams(dp(176), dp(16)))
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; x = 0; y = 0 }
        try {
            root?.let { if (it.parent != null) wm.removeView(it) }
            root = view
            wm.addView(view, params)
        } catch (_: Exception) { root = null }
    }

    private fun controlButton(label: String, action: () -> Unit) = TextView(this).apply {
        text = label; textSize = 19f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setOnClickListener { action() }; layoutParams = LinearLayout.LayoutParams(dp(58), dp(38))
    }
    private fun sendControl(control: String) {
        sendBroadcast(Intent(ACTION_CONTROL).setPackage(packageName).putExtra("control", control))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("island_status", "Island status", NotificationManager.IMPORTANCE_MIN))
    }
    private fun buildNotification(): Notification {
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "island_status") else Notification.Builder(this)
        return b.setContentTitle("Dynamic Island is running").setContentText("Tap the island to expand")
            .setSmallIcon(android.R.drawable.ic_media_play).build()
    }
    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) { }
        root?.let { try { wm.removeView(it) } catch (_: Exception) { } }
        root = null; super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_NOTIFICATION = "dev.phi8.dynamicisland.NOTIFICATION"
        const val ACTION_MUSIC = "dev.phi8.dynamicisland.MUSIC"
        const val ACTION_CONTROL = "dev.phi8.dynamicisland.CONTROL"
        const val ACTION_TOGGLE = "dev.phi8.dynamicisland.TOGGLE"
    }
}