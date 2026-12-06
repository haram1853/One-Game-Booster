package com.onegamebooster

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class RefreshRateOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var indicator: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val updateTask = object : Runnable {
        override fun run() {
            updateRate()
            handler.postDelayed(this, 500L)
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
        val badge = TextView(this).apply {
            text = "-- Гц"
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(11), dp(7), dp(11), dp(7))
            background = GradientDrawable().apply {
                setColor(Color.argb(220, 22, 29, 45))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.rgb(104, 151, 255))
            }
            elevation = dp(6).toFloat()
        }
        indicator = badge
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(90)
        }
        runCatching { windowManager.addView(badge, params) }
            .onFailure { stopSelf() }
        handler.post(updateTask)
    }

    private fun updateRate() {
        val hz = runCatching {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.refreshRate
        }.getOrNull()
        indicator?.text = if (hz != null && hz > 0f) "${hz.toInt()} Гц" else "-- Гц"
    }

    private fun startAsForeground() {
        val channelId = "refresh_rate_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Индикатор частоты экрана", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }.setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("One Game Booster")
            .setContentText("Индикатор частоты экрана включён")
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
        indicator?.let { view -> runCatching { windowManager.removeView(view) } }
        indicator = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
