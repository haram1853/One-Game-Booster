package com.onegamebooster

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class RefreshRateOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var overlay: LinearLayout? = null
    private var rateText: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val updateTask = object : Runnable {
        override fun run() {
            updateRate()
            handler.postDelayed(this, 700L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !android.provider.Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val bg = GradientDrawable().apply {
            setColor(Color.argb(238, 20, 25, 38))
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1), Color.rgb(78, 111, 178))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(12), dp(15), dp(12))
            background = bg
            elevation = dp(12).toFloat()
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "ONE AI  ·  GAME PANEL"
            textSize = 11f
            setTextColor(Color.rgb(151, 181, 255))
            setTypeface(typeface, Typeface.BOLD)
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(24), 1f))
        val close = TextView(this).apply {
            text = "×"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setOnClickListener { stopSelf() }
        }
        header.addView(close, LinearLayout.LayoutParams(dp(28), dp(28)))
        root.addView(header)

        val status = TextView(this).apply {
            text = "●  ДЕМО-МОДУЛЬ ГОТОВ"
            textSize = 12f
            setTextColor(Color.rgb(116, 220, 177))
            setPadding(0, dp(7), 0, dp(3))
        }
        root.addView(status)

        val description = TextView(this).apply {
            text = "Тестовое отслеживание объектов"
            textSize = 12f
            setTextColor(Color.rgb(196, 205, 222))
        }
        root.addView(description)

        rateText = TextView(this).apply {
            text = "-- Гц  ·  цель 120 FPS"
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, dp(9))
            setTypeface(typeface, Typeface.BOLD)
        }
        root.addView(rateText)

        val demo = Button(this).apply {
            text = "Открыть ИИ-демо"
            isAllCaps = false
            setOnClickListener {
                val intent = Intent(this@RefreshRateOverlayService, MotionDemoActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { startActivity(intent) }
            }
        }
        root.addView(demo, LinearLayout.LayoutParams(-1, dp(42)))

        val hint = TextView(this).apply {
            text = "Панель не анализирует Fortnite и не ищет игроков."
            textSize = 10f
            setTextColor(Color.rgb(151, 161, 181))
            setPadding(0, dp(7), 0, 0)
        }
        root.addView(hint)
        overlay = root

        val params = WindowManager.LayoutParams(
            dp(248),
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10)
            y = dp(100)
        }
        runCatching { windowManager.addView(root, params) }
            .onFailure { stopSelf() }
        handler.post(updateTask)
    }

    private fun updateRate() {
        val hz = runCatching {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.refreshRate
        }.getOrNull()
        rateText?.text = if (hz != null && hz > 0f) "${hz.toInt()} Гц  ·  цель 120 FPS" else "-- Гц  ·  цель 120 FPS"
    }

    private fun startAsForeground() {
        val channelId = "refresh_rate_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Плавающая панель One Game Booster", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }.setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("One Game Booster")
            .setContentText("Плавающая панель включена")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(7, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(7, notification)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        handler.removeCallbacks(updateTask)
        overlay?.let { view -> runCatching { windowManager.removeView(view) } }
        overlay = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
