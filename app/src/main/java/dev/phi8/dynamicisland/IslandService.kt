package dev.phi8.dynamicisland

import android.animation.ValueAnimator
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
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

class IslandService : Service() {
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded = false
    private var hasMedia = false
    private var title = ""
    private var artist = ""
    private var playing = false
    private var duration = 0L
    private var position = 0L
    private var notificationTitle = ""
    private var notificationText = ""
    private var notificationPackage = ""
    private var batteryText = "Battery"
    private var titleView: TextView? = null
    private var subtitleView: TextView? = null
    private var iconView: TextView? = null
    private var detailView: TextView? = null
    private var progressView: ProgressBar? = null
    private var controls: LinearLayout? = null
    private var batteryReceiverRegistered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                    batteryText = if (charging) "⚡ $level% · Charging" else "Battery · $level%"
                    if (!hasMedia && notificationTitle.isBlank()) renderContent()
                }
                ACTION_MUSIC -> {
                    hasMedia = intent.getBooleanExtra("available", false)
                    title = intent.getStringExtra("title").orEmpty()
                    artist = intent.getStringExtra("artist").orEmpty()
                    playing = intent.getBooleanExtra("playing", false)
                    duration = intent.getLongExtra("duration", 0L)
                    position = intent.getLongExtra("position", 0L)
                    renderContent()
                }
                ACTION_NOTIFICATION -> {
                    notificationTitle = intent.getStringExtra("title").orEmpty()
                    notificationText = intent.getStringExtra("text").orEmpty()
                    notificationPackage = intent.getStringExtra("package").orEmpty()
                    if (!hasMedia) renderContent()
                }
                ACTION_NOTIFICATION_CLEAR -> {
                    val pkg = intent.getStringExtra("package").orEmpty()
                    if (pkg == notificationPackage) {
                        notificationTitle = ""
                        notificationText = ""
                        notificationPackage = ""
                        if (!hasMedia) renderContent()
                    }
                }
                ACTION_CONTROL -> {
                    IslandNotificationListener.control(intent.getStringExtra("control").orEmpty())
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
            addAction(ACTION_MUSIC)
            addAction(ACTION_NOTIFICATION)
            addAction(ACTION_NOTIFICATION_CLEAR)
            addAction(ACTION_CONTROL)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
        batteryReceiverRegistered = true
        registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let {
            receiver.onReceive(this, it)
        }
        createIsland()
    }

    private fun createIsland() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(7), dp(12), dp(8))
            background = islandBackground(false)
            clipToOutline = true
            elevation = dp(10).toFloat()
        }
        root = panel
        renderContent()

        val lp = WindowManager.LayoutParams(
            dp(146), dp(42),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= 30) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        params = lp

        panel.setOnClickListener { setExpanded(!expanded) }
        panel.setOnLongClickListener {
            openSourceApp()
            true
        }
        panel.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 28) {
                val cutout = insets.displayCutout
                val topCutout = cutout?.boundingRects?.firstOrNull { it.top <= dp(90) }
                if (topCutout != null) {
                    lp.x = (topCutout.centerX() - dp(if (expanded) 304 else 146) / 2).coerceAtLeast(0)
                    try { wm.updateViewLayout(panel, lp) } catch (_: Exception) { }
                }
            }
            insets
        }
        try {
            wm.addView(panel, lp)
            panel.requestApplyInsets()
            panel.post { alignToCutout() }
        } catch (_: Exception) {
            root = null
        }
    }

    private fun alignToCutout() {
        val panel = root ?: return
        val lp = params ?: return
        val width = resources.displayMetrics.widthPixels
        val targetWidth = dp(if (expanded) 304 else 146)
        // If Android provides cutout geometry, the insets callback positions the island on it.
        // A centered fallback is used on devices without a reported cutout.
        if (lp.x == 0) lp.x = ((width - targetWidth) / 2).coerceAtLeast(0)
        try { wm.updateViewLayout(panel, lp) } catch (_: Exception) { }
    }

    private fun renderContent() {
        val panel = root ?: return
        panel.removeAllViews()
        panel.background = islandBackground(expanded)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        iconView = TextView(this).apply {
            text = when {
                hasMedia -> "♫"
                notificationTitle.isNotBlank() -> "●"
                batteryText.contains("Charging") -> "⚡"
                else -> "◉"
            }
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(37, 37, 42))
            }
        }
        row.addView(iconView, LinearLayout.LayoutParams(dp(30), dp(30)))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), 0, 0, 0)
        }
        titleView = TextView(this).apply {
            text = when {
                hasMedia -> title.ifBlank { "Now Playing" }
                notificationTitle.isNotBlank() -> notificationTitle
                else -> batteryText
            }
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        subtitleView = TextView(this).apply {
            text = when {
                hasMedia -> artist
                notificationTitle.isNotBlank() -> notificationText
                else -> "Live status"
            }
            setTextColor(Color.rgb(170, 170, 178))
            textSize = 10f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        labels.addView(titleView)
        labels.addView(subtitleView)
        row.addView(labels, LinearLayout.LayoutParams(0, dp(34), 1f))
        panel.addView(row, LinearLayout.LayoutParams(-1, dp(36)))

        if (expanded) {
            val divider = View(this).apply { setBackgroundColor(Color.rgb(55, 55, 61)) }
            val dividerLp = LinearLayout.LayoutParams(-1, dp(1)).apply {
                topMargin = dp(8); bottomMargin = dp(8)
            }
            panel.addView(divider, dividerLp)

            detailView = TextView(this).apply {
                text = when {
                    hasMedia -> if (playing) "Now playing" else "Playback paused"
                    notificationTitle.isNotBlank() -> notificationPackage.substringAfterLast('.').ifBlank { "Notification" }
                    else -> "Device status"
                }
                setTextColor(Color.rgb(190, 190, 198))
                textSize = 11f
            }
            panel.addView(detailView, LinearLayout.LayoutParams(-1, dp(18)))

            if (hasMedia) {
                progressView = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 1000
                    progress = if (duration > 0) ((position.coerceAtLeast(0L).toFloat() / duration) * 1000).toInt().coerceIn(0, 1000) else 0
                    progressTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                    progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(70, 70, 76))
                }
                panel.addView(progressView, LinearLayout.LayoutParams(-1, dp(3)).apply {
                    topMargin = dp(8); bottomMargin = dp(8)
                })
                controls = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }
                controls?.addView(controlButton("⏮") { sendControl("previous") })
                controls?.addView(controlButton(if (playing) "Ⅱ" else "▶") { sendControl("play_pause") })
                controls?.addView(controlButton("⏭") { sendControl("next") })
                panel.addView(controls, LinearLayout.LayoutParams(-1, dp(42)))
            } else {
                val body = TextView(this).apply {
                    text = if (notificationTitle.isNotBlank()) notificationText else "Tap to collapse · Hold to open the related app"
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    maxLines = 2
                }
                panel.addView(body, LinearLayout.LayoutParams(-1, dp(42)))
            }
        }
    }

    private fun controlButton(label: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(dp(62), dp(40))
        }

    private fun setExpanded(value: Boolean) {
        if (expanded == value) return
        expanded = value
        val panel = root ?: return
        val lp = params ?: return
        renderContent()
        val fromW = lp.width
        val fromH = lp.height
        val toW = dp(if (expanded) 304 else 146)
        val toH = dp(if (expanded) if (hasMedia) 154 else 124 else 42)
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = OvershootInterpolator(0.72f)
            addUpdateListener {
                val f = it.animatedValue as Float
                lp.width = (fromW + (toW - fromW) * f).toInt()
                lp.height = (fromH + (toH - fromH) * f).toInt()
                lp.x = ((resources.displayMetrics.widthPixels - lp.width) / 2).coerceAtLeast(0)
                try { wm.updateViewLayout(panel, lp) } catch (_: Exception) { }
                panel.scaleX = 0.985f + 0.015f * f
                panel.scaleY = 0.985f + 0.015f * f
            }
        }
        animator.start()
        panel.background = islandBackground(expanded)
        panel.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun islandBackground(open: Boolean) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(Color.rgb(5, 5, 7))
        cornerRadius = dp(if (open) 28 else 28).toFloat()
        setStroke(dp(1), Color.rgb(38, 38, 43))
    }

    private fun sendControl(control: String) {
        sendBroadcast(Intent(ACTION_CONTROL).setPackage(packageName).putExtra("control", control))
    }

    private fun openSourceApp() {
        if (notificationPackage.isBlank()) return
        try {
            packageManager.getLaunchIntentForPackage(notificationPackage)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(it)
            }
        } catch (_: Exception) { }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(
                "island_status", "Island status", NotificationManager.IMPORTANCE_MIN
            ))
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "island_status")
            else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setContentTitle("Dynamic Island is active")
            .setContentText("Tap the island to expand · Long-press to open the current app")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        if (batteryReceiverRegistered) {
            try { unregisterReceiver(receiver) } catch (_: Exception) { }
        }
        root?.let { try { wm.removeView(it) } catch (_: Exception) { } }
        root = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_MUSIC = "dev.phi8.dynamicisland.MUSIC"
        const val ACTION_NOTIFICATION = "dev.phi8.dynamicisland.NOTIFICATION"
        const val ACTION_NOTIFICATION_CLEAR = "dev.phi8.dynamicisland.NOTIFICATION_CLEAR"
        const val ACTION_CONTROL = "dev.phi8.dynamicisland.CONTROL"
    }
}
