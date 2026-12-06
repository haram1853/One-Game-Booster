package com.onegamebooster

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions

class VisionAiActivity : Activity() {
    private lateinit var preview: ImageView
    private lateinit var resultText: TextView
    private lateinit var statusText: TextView
    private val detector by lazy {
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
        ObjectDetection.getClient(options)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(22), dp(16), dp(18))
            setBackgroundColor(Color.rgb(10, 14, 24))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(TextView(this).apply {
            text = "ONE AI · COMPUTER VISION"
            textSize = 21f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })
        content.addView(label("Локальная модель ML Kit распознаёт обычные объекты на выбранном изображении. Анализ выполняется на телефоне."))
        content.addView(Button(this).apply {
            text = "Выбрать изображение"
            isAllCaps = false
            setOnClickListener { openPicker() }
        }, LinearLayout.LayoutParams(-1, dp(50)))
        statusText = label("Статус: ожидание изображения")
        content.addView(statusText)
        preview = ImageView(this).apply {
            setBackgroundColor(Color.rgb(22, 29, 45))
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            minimumHeight = dp(220)
        }
        content.addView(preview, LinearLayout.LayoutParams(-1, dp(300)))
        resultText = label("Результаты появятся здесь. Максимум отображаемых объектов: 5.")
        content.addView(resultText)
        content.addView(Button(this).apply {
            text = "Назад"
            isAllCaps = false
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(-1, dp(48)))
        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun openPicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        @Suppress("DEPRECATION")
        startActivityForResult(Intent.createChooser(intent, "Выбери изображение для ИИ"), PICK_IMAGE)
    }

    @Deprecated("Using activity result for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_IMAGE || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        statusText.text = "Статус: загружаю изображение…"
        Thread {
            val bitmap = runCatching {
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            runOnUiThread {
                if (bitmap == null) {
                    statusText.text = "Не удалось открыть изображение."
                } else {
                    preview.setImageBitmap(bitmap)
                    analyze(bitmap)
                }
            }
        }.start()
    }

    private fun analyze(bitmap: Bitmap) {
        statusText.text = "Статус: ИИ анализирует изображение…"
        resultText.text = "Выполняется локальное распознавание."
        detector.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { objects ->
                val shown = objects.take(5)
                statusText.text = "Готово · найдено: ${objects.size} · показано: ${shown.size}"
                resultText.text = if (shown.isEmpty()) {
                    "Модель не обнаружила уверенно распознаваемых объектов."
                } else {
                    shown.mapIndexed { index, item ->
                        val label = item.labels.maxByOrNull { it.confidence }
                        val name = label?.text ?: "Объект без класса"
                        val confidence = label?.confidence?.let { "${(it * 100).toInt()}%" } ?: "—"
                        val box = item.boundingBox
                        "${index + 1}. $name · уверенность $confidence\nКоординаты: x=${box.left}, y=${box.top}, ширина=${box.width()}, высота=${box.height()}"
                    }.joinToString("\n\n")
                }
            }
            .addOnFailureListener { error ->
                statusText.text = "Ошибка анализа"
                resultText.text = error.localizedMessage ?: "Не удалось выполнить распознавание."
            }
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 13f
        setTextColor(Color.rgb(185, 197, 218))
        setPadding(0, dp(10), 0, dp(12))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        runCatching { detector.close() }
        super.onDestroy()
    }

    companion object { private const val PICK_IMAGE = 7301 }
}
