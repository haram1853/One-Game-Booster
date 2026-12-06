package com.onegamebooster

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.view.Gravity
import android.widget.Toast

class ScreenCaptureActivity : Activity() {
    private val requestCapture = 7104
    private lateinit var status: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 36, 36, 36)
            setBackgroundColor(Color.rgb(10, 14, 24))
        }
        root.addView(TextView(this).apply {
            text = "Захват экрана"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "Запись экрана в MP4 без звука. Android покажет системное окно подтверждения. Запись можно остановить здесь или через уведомление."
            textSize = 14f; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER; setPadding(0, 20, 0, 20)
        })
        status = TextView(this).apply {
            text = "Готово к захвату"; textSize = 15f; setTextColor(Color.rgb(104, 151, 255)); gravity = Gravity.CENTER
        }
        root.addView(status)
        startButton = Button(this).apply {
            text = "Начать захват"; isAllCaps = false
            setOnClickListener { requestScreenCapture() }
        }
        root.addView(startButton)
        stopButton = Button(this).apply {
            text = "Остановить запись"; isAllCaps = false; isEnabled = false
            setOnClickListener {
                startService(Intent(this@ScreenCaptureActivity, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
                setRecordingUi(false)
            }
        }
        root.addView(stopButton)
        setContentView(root)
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
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
            setRecordingUi(true)
        } catch (_: Exception) {
            status.text = "Не удалось запустить захват"
            Toast.makeText(this, "Не удалось запустить службу записи", Toast.LENGTH_LONG).show()
        }
    }

    private fun setRecordingUi(recording: Boolean) {
        startButton.isEnabled = !recording
        stopButton.isEnabled = recording
        status.text = if (recording) "Захват экрана запущен" else "Захват остановлен"
    }
}
