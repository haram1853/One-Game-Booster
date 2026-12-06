package com.onegamebooster

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.sin

class MotionDemoActivity : Activity() {
    private val bg = Color.rgb(10, 14, 24)
    private val muted = Color.rgb(160, 174, 198)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(22), dp(16), dp(16))
            setBackgroundColor(bg)
        }
        val title = TextView(this).apply {
            text = "Демо отслеживания движения"
            textSize = 23f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        root.addView(title)
        val description = TextView(this).apply {
            text = "Пять тестовых объектов движутся по сцене. Рамки и линии показывают условные траектории и номера объектов. Это симуляция, не ИИ-анализ камеры или Fortnite."
            textSize = 13f
            setTextColor(muted)
            setPadding(0, dp(8), 0, dp(12))
        }
        root.addView(description)
        root.addView(MotionDemoView(this), LinearLayout.LayoutParams(-1, 0, 1f))
        val back = Button(this).apply {
            text = "Назад в игровой центр"
            isAllCaps = false
            setOnClickListener { finish() }
        }
        root.addView(back, LinearLayout.LayoutParams(-1, dp(50)))
        setContentView(root)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

private class MotionDemoView(context: android.content.Context) : View(context) {
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(104, 151, 255)
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(122, 220, 180)
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(12f)
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(34, 45, 65)
        strokeWidth = dp(1f)
    }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, 122, 220, 180)
        strokeWidth = dp(2f)
        style = Paint.Style.STROKE
    }
    private val start = System.nanoTime()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(15, 21, 34))
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val gridStep = dp(32f)
        var gx = 0f
        while (gx < w) {
            canvas.drawLine(gx, 0f, gx, h, gridPaint)
            gx += gridStep
        }
        var gy = 0f
        while (gy < h) {
            canvas.drawLine(0f, gy, w, gy, gridPaint)
            gy += gridStep
        }

        val t = (System.nanoTime() - start) / 1_000_000_000f
        for (i in 0 until 5) {
            val phase = i * 1.18f
            val x = w * (0.5f + 0.34f * sin(t * (0.42f + i * 0.035f) + phase))
            val y = h * (0.5f + 0.31f * cos(t * (0.36f + i * 0.025f) + phase * 1.3f))
            val boxW = dp(48f)
            val boxH = dp(68f)
            val rect = RectF(x - boxW / 2f, y - boxH / 2f, x + boxW / 2f, y + boxH / 2f)
            canvas.drawRoundRect(rect, dp(7f), dp(7f), linePaint)
            canvas.drawLine(x, y + boxH / 2f, x - dp(12f) * sin(t + phase), y + boxH / 2f + dp(18f), trailPaint)
            canvas.drawCircle(x, y, dp(5f), dotPaint)
            canvas.drawText("TRACK ${i + 1}", rect.left, rect.top - dp(7f), textPaint)
        }

        textPaint.color = Color.rgb(160, 174, 198)
        textPaint.textSize = dp(11f)
        canvas.drawText("ТЕСТОВАЯ СЦЕНА · 5 ОБЪЕКТОВ", dp(12f), h - dp(14f), textPaint)
        postInvalidateDelayed(33L)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
