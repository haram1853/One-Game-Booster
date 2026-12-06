package com.onegamebooster

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Color
import android.widget.Toast

class ScreenCaptureActivity : Activity() {
    private val requestCapture = 7104
    private lateinit var status: TextView
    private lateinit var objectsText: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button
    private var receiverRegistered = false

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_STATUS) return
            status.text = intent.getStringExtra(ScreenCaptureService.EXTRA_STATUS) ?: "Статус обновлён"
            val objects = intent.getStringArrayListExtra(ScreenCaptureService.EXTRA_OBJECTS).orEmpty()
            val fps = intent.getIntExtra(ScreenCaptureService.EXTRA_FPS, 0)
            objectsText.text = if (objects.isEmpty()) "Объекты: пока не обнаружены" else
                "Объекты: " + objects.joinToString(", ") + "\nFPS анализа: $fps"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 36, 36, 36)
            setBackgroundColor(Color.rgb(10, 14, 24))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        content.addView(TextView(this).apply {
            text = "Захват экрана · ONE AI"; textSize = 25f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
        content.addView(TextView(this).apply {
            text = "После системного разрешения Android одновременно начнутся запись MP4 и локальный анализ кадров. ИИ распознаёт обычные объекты; поиск игроков и противников не выполняется."
            textSize = 14f; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER; setPadding(0, 20, 0, 20)
        })
        status = TextView(this).apply {
            text = "Готово к захвату"; textSize = 15f; setTextColor(Color.rgb(104, 151, 255)); gravity = Gravity.CENTER
        }
        content.addView(status)
        objectsText = TextView(this).apply {
            text = "Объекты: ожидание анализа"; textSize = 14f; setTextColor(Color.rgb(185, 197, 218)); gravity = Gravity.CENTER; setPadding(0, 18, 0, 18)
        }
        content.addView(objectsText)
        startButton = Button(this).apply {
            text = "Начать захват + ИИ"; isAllCaps = false
            setOnClickListener { requestScreenCapture() }
        }
        content.addView(startButton, LinearLayout.LayoutParams(-1, 52))
        stopButton = Button(this).apply {
            text = "Остановить запись и ИИ"; isAllCaps = false; isEnabled = false
            setOnClickListener {
                startService(Intent(this@ScreenCaptureActivity, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
                setRecordingUi(false)
            }
        }
        content.addView(stopButton, LinearLayout.LayoutParams(-1, 52))
        content.addView(Button(this).apply {
            text = "Открыть анализ сохранённого видео"; isAllCaps = false
            setOnClickListener { startActivity(Intent(this@ScreenCaptureActivity, VisionAiActivity::class.java)) }
        }, LinearLayout.LayoutParams(-1, 48))
        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(ScreenCaptureService.ACTION_STATUS)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(statusReceiver, filter)
        }
        receiverRegistered = true
    }

    override fun onStop() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(statusReceiver) }
            receiverRegistered = false
        }
        super.onStop()
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
    }

    @Deprecated("Deprecated by Android; retained for MediaProjection result flow")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != requestCapture) return
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Захват не разрешён", Toast.LENGTH_SHORT).show()
            return
        }
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ScreenCaptureService.ACTION_START
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
            setRecordingUi(true)
        } catch (_: Exception) {
            status.text = "Не удалось запустить захват"
            Toast.makeText(this, "Не удалось запустить службу записи", Toast.LENGTH_LONG).show()
        }
    }

    private fun setRecordingUi(recording: Boolean) {
        startButton.isEnabled = !recording
        stopButton.isEnabled = recording
        if (!recording) status.text = "Захват остановлен"
    }
}
