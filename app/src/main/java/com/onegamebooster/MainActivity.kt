package com.onegamebooster

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.os.Build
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
    private lateinit var root: LinearLayout
    private var selectedFps = 120
    private var selectedPackage: String? = null
    private lateinit var fpsButtons: MutableList<TextView>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedFps = getPreferences(0).getInt("fps_target", 120)
        buildScreen()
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
        root = LinearLayout(this).apply {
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
        addGap(root)
        root.addView(status)

        addGap(root, 18)
        root.addView(text("Целевой лимит FPS", 20f, Color.WHITE, true))
        root.addView(text("Это желаемое значение профиля, не принудительная разблокировка FPS.", 12f, muted))
        addGap(root, 10)
        val fpsCard = card()
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fpsButtons = mutableListOf()
        listOf(30, 60, 90, 120).forEach { fps ->
            val b = text("$fps", 16f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(13), dp(12), dp(13))
                setOnClickListener {
                    selectedFps = fps
                    getPreferences(0).edit().putInt("fps_target", fps).apply()
                    updateFpsButtons()
                    Toast.makeText(this@MainActivity, "Целевой профиль: $fps FPS", Toast.LENGTH_SHORT).show()
                }
            }
            fpsButtons.add(b)
            val lp = LinearLayout.LayoutParams(0, dp(48), 1f)
            lp.marginEnd = dp(5)
            row.addView(b, lp)
        }
        fpsCard.addView(row)
        addGap(fpsCard, 8)
        fpsCard.addView(text("Игра может ограничивать FPS самостоятельно. Реальная частота зависит от игры, экрана и температуры.", 12f, muted))
        root.addView(fpsCard)
        updateFpsButtons()

        addGap(root, 18)
        root.addView(text("Быстрая оптимизация", 20f, Color.WHITE, true))
        addGap(root, 10)
        val settings = card()
        settings.addView(actionButton("Частота экрана до 120 Гц", "Открыть настройки дисплея") {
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
                        selectedPackage = info.activityInfo.packageName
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
        root.addView(text("Важно: приложение не подменяет системный Game Booster и не может менять внутренний FPS-лимит игр. Оно сохраняет целевой профиль, помогает открыть системные настройки и запускает игры.", 12f, muted))
    }

    private fun updateFpsButtons() {
        fpsButtons.forEachIndexed { index, view ->
            val fps = listOf(30, 60, 90, 120)[index]
            view.setBackgroundColor(if (fps == selectedFps) accent else Color.rgb(39, 49, 68))
        }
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
