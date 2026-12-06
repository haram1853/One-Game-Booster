package com.onegamebooster

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.content.pm.PackageManager

class MainActivity : Activity() {
    private val bg = Color.rgb(10, 14, 24)
    private val panel = Color.rgb(22, 29, 45)
    private val accent = Color.rgb(104, 151, 255)
    private val muted = Color.rgb(160, 174, 198)
    private lateinit var refreshText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    override fun onResume() {
        super.onResume()
        if (::refreshText.isInitialized) updateRefreshRate()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(16))
        setBackgroundColor(panel)
        elevation = dp(2).toFloat()
    }

    private fun addGap(parent: LinearLayout, h: Int = 12) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(h)))
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { setBackgroundColor(bg) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(26), dp(18), dp(30))
            setBackgroundColor(bg)
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(text("ONE GAME BOOSTER", 13f, accent, true))
        addGap(root, 5)
        root.addView(text("Игровой центр", 30f, Color.WHITE, true))
        root.addView(text("Оптимизация и быстрый запуск игр", 14f, muted))
        addGap(root, 20)

        val status = card()
        status.addView(text("ПРОФИЛЬ УСТРОЙСТВА", 11f, muted, true))
        addGap(status, 8)
        status.addView(text("Samsung Galaxy • игровой профиль", 17f, Color.WHITE, true))
        status.addView(text("Без Root · настройки применяются средствами Android", 12f, muted))
        addGap(status, 10)
        status.addView(text("Целевой профиль: до 120 FPS", 17f, accent, true))
        status.addView(text("Профиль фиксированный. Приложение не может принудительно установить FPS в Fortnite: игровой лимит задаётся в самой игре.", 12f, muted))
        addGap(root)
        root.addView(status)

        addGap(root, 18)
        root.addView(text("Текущая частота экрана", 20f, Color.WHITE, true))
        refreshText = text("Проверяем…", 16f, accent, true)
        root.addView(refreshText)
        root.addView(text("Это частота дисплея в Гц, а не измерение FPS внутри Fortnite.", 12f, muted))
        updateRefreshRate()

        addGap(root, 18)
        root.addView(text("Быстрая оптимизация", 20f, Color.WHITE, true))
        addGap(root, 10)
        val settings = card()
        settings.addView(actionButton("Частота экрана", "Открыть настройки дисплея") {
            runCatching { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
                .onFailure { toast("Не удалось открыть настройки дисплея") }
        })
        addGap(settings, 8)
        settings.addView(actionButton("Режим батареи", "Проверить режим энергосбережения") {
            runCatching { startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
                .onFailure { openAppDetails() }
        })
        addGap(settings, 8)
        settings.addView(actionButton("Настройки приложения", "Разрешения и использование батареи") { openAppDetails() })
        root.addView(settings)

        addGap(root, 18)
        root.addView(text("Индикатор частоты экрана", 20f, Color.WHITE, true))
        root.addView(text("Показывает текущую частоту дисплея поверх игры — например, 120 Гц.", 12f, muted))
        addGap(root, 10)
        val overlayCard = card()
        overlayCard.addView(actionButton("Включить плавающее окно", "Разрешить показ поверх других приложений") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                val permissionIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                runCatching { startActivity(permissionIntent) }
                    .onFailure { toast("Не удалось открыть разрешение") }
            } else {
                runCatching { startService(Intent(this, RefreshRateOverlayService::class.java)) }
                    .onFailure { toast("Не удалось включить индикатор") }
            }
        })
        addGap(overlayCard, 8)
        overlayCard.addView(actionButton("Выключить плавающее окно", "Скрыть индикатор") {
            stopService(Intent(this, RefreshRateOverlayService::class.java))
        })
        root.addView(overlayCard)

        addGap(root, 18)
        root.addView(text("Демо компьютерного зрения", 20f, Color.WHITE, true))
        root.addView(text("Тестовая сцена с пятью движущимися объектами и визуализацией их траекторий. Это автономная симуляция, она не захватывает экран и не анализирует Fortnite.", 12f, muted))
        addGap(root, 10)
        val demo = card()
        demo.addView(actionButton("Открыть демо отслеживания", "Отдельный тестовый экран · до 5 объектов") {
            startActivity(Intent(this, MotionDemoActivity::class.java))
        })
        root.addView(demo)

        addGap(root, 20)
        root.addView(text("Твои игры", 20f, Color.WHITE, true))
        root.addView(text("Найди игру и запускай её прямо отсюда.", 12f, muted))
        addGap(root, 10)
        val games = card()
        val apps = getLauncherApps()
        if (apps.isEmpty()) {
            games.addView(text("Игры не найдены. Android не пометил установленные приложения как игры.", 13f, muted))
        } else {
            apps.forEach { info ->
                val label = info.loadLabel(packageManager).toString()
                val line = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(8), 0, dp(8))
                }
                val name = text(label, 15f, Color.WHITE, true)
                line.addView(name, LinearLayout.LayoutParams(0, dp(44), 1f))
                val launch = Button(this).apply {
                    text = "Играть"
                    isAllCaps = false
                    setOnClickListener {
                        val intent = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                        if (intent != null) startActivity(intent) else toast("Не удалось запустить приложение")
                    }
                }
                line.addView(launch)
                games.addView(line)
                val divider = View(this).apply { setBackgroundColor(Color.rgb(47, 57, 75)) }
                games.addView(divider, LinearLayout.LayoutParams(-1, dp(1)))
            }
        }
        root.addView(games)
        addGap(root, 18)
        root.addView(text("Важно: One Game Booster не подменяет системный Game Booster, не меняет внутренний FPS-лимит игр и не показывает реальный FPS сторонней игры. Он отображает частоту экрана, открывает системные настройки и запускает игры.", 12f, muted))
    }

    private fun updateRefreshRate() {
        val hz = runCatching {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.refreshRate
        }.getOrNull()
        refreshText.text = if (hz != null && hz > 0f) "Сейчас: ${hz.toInt()} Гц" else "Частота экрана недоступна"
    }

    private fun actionButton(title: String, subtitle: String, action: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(6), dp(4), dp(6))
            addView(text(title, 15f, Color.WHITE, true))
            addView(text(subtitle, 12f, muted))
            setOnClickListener { action() }
        }
    }

    private fun getLauncherApps(): List<android.content.pm.ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .filter { it.activityInfo?.applicationInfo?.category == android.content.pm.ApplicationInfo.CATEGORY_GAME }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
    }

    private fun openAppDetails() {
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }.onFailure { toast("Не удалось открыть настройки приложения") }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
