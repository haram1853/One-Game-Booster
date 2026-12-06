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
        status.addView(text("Это целевой профиль, а не принудительная установка FPS. Игровой лимит задаётся в самой игре.", 12f, muted))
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
        root.addView(text("Плавающая панель One UI", 20f, Color.WHITE, true))
        root.addView(text("Компактное окно поверх приложений с частотой экрана и быстрым переходом к ИИ.", 12f, muted))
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
        overlayCard.addView(actionButton("Выключить плавающее окно", "Скрыть панель") {
            stopService(Intent(this, RefreshRateOverlayService::class.java))
        })
        root.addView(overlayCard)

        addGap(root, 18)
        root.addView(text("Захват экрана", 20f, Color.WHITE, true))
        root.addView(text("Запись экрана в MP4 без звука. Android запросит системное разрешение; видео сохраняется в Movies/OneGameBooster.", 12f, muted))
        addGap(root, 10)
        val captureCard = card()
        captureCard.addView(actionButton("Открыть захват экрана", "Начать или остановить запись экрана") {
            startActivity(Intent(this, ScreenCaptureActivity::class.java))
        })
        root.addView(captureCard)

        addGap(root, 18)
        root.addView(text("ИИ · анализ записи экрана", 20f, Color.WHITE, true))
        root.addView(text("Выбери запись экрана из галереи: ML Kit проверит кадры, распознает обычные объекты и покажет квадратные рамки в отдельном просмотрщике. До 50 кадров с интервалом 0,7 секунды.", 12f, muted))
        addGap(root, 10)
        val aiCard = card()
        aiCard.addView(actionButton("Проверить запись экрана", "Открыть ИИ-анализ видео или изображения") {
            startActivity(Intent(this, VisionAiActivity::class.java))
        })
        root.addView(aiCard)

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
                line.addView(text(label, 15f, Color.WHITE, true), LinearLayout.LayoutParams(0, dp(44), 1f))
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
                games.addView(View(this).apply { setBackgroundColor(Color.rgb(47, 57, 75)) },
                    LinearLayout.LayoutParams(-1, dp(1)))
            }
        }
        root.addView(games)
        addGap(root, 18)
        root.addView(text("Анализ выполняется после записи, без игрового оверлея и без подсказок во время матча.", 12f, muted))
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
