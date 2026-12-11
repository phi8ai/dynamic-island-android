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
import android.view.View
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
    private var receiverRegistered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                    batteryText = if (charging) "⚡ $level%" else "Battery $level%"
                    if (!hasMedia) render()
                }
                ACTION_NOTIFICATION -> {
                    if (!hasMedia) {
                        message = intent.getStringExtra("message") ?: message
                        render()
                    }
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
                ACTION_TOGGLE -> {
                    expanded = !expanded
                    render()
                }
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
            addAction(ACTION_NOTIFICATION)
            addAction(ACTION_MUSIC)
            addAction(ACTION_CONTROL)
            addAction(ACTION_TOGGLE)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
        receiverRegistered = true
        registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { }
        render()
    }

    private fun render() {
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = dp(if (expanded) 28 else 40).toFloat()
                setStroke(dp(1), 0xFF303038.toInt())
            }
            isClickable = true
            setOnClickListener {
                expanded = !expanded
                render()
            }
        }
        val headline = if (hasMedia) {
            if (title.isNotBlank()) title else "Now playing"
        } else message
        val first = TextView(this).apply {
            text = if (hasMedia) "♫  $headline" else "●  $headline"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            gravity = Gravity.CENTER
        }
        view.addView(first, LinearLayout.LayoutParams(dp(if (expanded) 280 else 176), dp(22)))
        if (expanded) {
            if (hasMedia) {
                val sub = TextView(this).apply {
                    text = artist.ifBlank { " " }
                    setTextColor(0xFFB7B7C2.toInt())
                    textSize = 11f
                    gravity = Gravity.CENTER
                    maxLines = 1
                }
                view.addView(sub, LinearLayout.LayoutParams(dp(280), dp(20)))
                val controls = LinearLayout(this).apply {
                    gravity = Gravity.CENTER
                    orientation = LinearLayout.HORIZONTAL
                }
                controls.addView(controlButton("⏮") { sendControl("previous") })
                controls.addView(controlButton(if (playing) "Ⅱ" else "▶") { sendControl("play_pause") })
                controls.addView(controlButton("⏭") { sendControl("next") })
                view.addView(controls, LinearLayout.LayoutParams(dp(240), dp(42)))
            } else {
                val detail = TextView(this).apply {
                    text = batteryText
                    setTextColor(0xFFB7B7C2.toInt())
                    textSize = 12f
                    gravity = Gravity.CENTER
                }
                view.addView(detail)
            }
        } else if (!hasMedia) {
            first.text = "⚡  $batteryText"
        } else {
            val sub = TextView(this).apply {
                text = if (playing) "Playing · $artist" else "Paused · $artist"
                setTextColor(0xFFB7B7C2.toInt())
                textSize = 10f
                gravity = Gravity.CENTER
                maxLines = 1
            }
            view.addView(sub, LinearLayout.LayoutParams(dp(176), dp(16)))
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 0
        }
        try {
            if (root == null) {
                root = view
                wm.addView(view, params)
            } else {
                val old = root!!
                if (old.parent != null) wm.removeView(old)
                root = view
                wm.addView(view, params)
            }
        } catch (_: Exception) { root = null }
    }

    private fun controlButton(label: String, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 19f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(dp(58), dp(38))
    }

    private fun sendControl(control: String) {
        sendBroadcast(Intent(ACTION_CONTROL).setPackage(packageName).putExtra("control", control))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("island_status", "Island status", NotificationManager.IMPORTANCE_MIN))
        }
    }
    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "island_status") else Notification.Builder(this)
        return builder.setContentTitle("Dynamic Island is running")
            .setContentText("Tap the island to expand")
            .setSmallIcon(android.R.drawable.ic_media_play).build()
    }

    override fun onDestroy() {
        if (receiverRegistered) try { unregisterReceiver(receiver) } catch (_: Exception) { }
        root?.let { try { wm.removeView(it) } catch (_: Exception) { } }
        root = null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_NOTIFICATION = "dev.phi8.dynamicisland.NOTIFICATION"
        const val ACTION_MUSIC = "dev.phi8.dynamicisland.MUSIC"
        const val ACTION_CONTROL = "dev.phi8.dynamicisland.CONTROL"
        const val ACTION_TOGGLE = "dev.phi8.dynamicisland.TOGGLE"
    }
}