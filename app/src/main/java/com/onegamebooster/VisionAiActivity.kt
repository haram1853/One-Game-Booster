package com.onegamebooster

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions

class VisionAiActivity : Activity() {
    private lateinit var preview: ImageView
    private lateinit var boxesView: DetectionOverlay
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
    private var videoRetriever: MediaMetadataRetriever? = null
    private var videoDurationMs = 0L
    private var nextFrameMs = 0L
    private var frameNumber = 0
    private var totalDetections = 0
    private var processingVideo = false
    private val frameStepMs = 700L
    private val maxFrames = 50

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
            text = "ONE AI · VIDEO REVIEW"
            textSize = 21f
            setTextColor(Color.WHITE)
        })
        content.addView(label("Выбери запись экрана из галереи. ИИ проверит отдельные кадры и нарисует рамки в этом просмотрщике. Анализ выполняется локально."))
        content.addView(Button(this).apply {
            text = "Выбрать запись экрана"
            isAllCaps = false
            setOnClickListener { openVideoPicker() }
        }, LinearLayout.LayoutParams(-1, dp(50)))
        content.addView(Button(this).apply {
            text = "Выбрать изображение"
            isAllCaps = false
            setOnClickListener { openImagePicker() }
        }, LinearLayout.LayoutParams(-1, dp(46)))
        statusText = label("Статус: ожидание видео или изображения")
        content.addView(statusText)
        val previewFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(22, 29, 45))
        }
        preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
        }
        boxesView = DetectionOverlay(this)
        previewFrame.addView(preview, FrameLayout.LayoutParams(-1, dp(300)))
        previewFrame.addView(boxesView, FrameLayout.LayoutParams(-1, dp(300)))
        content.addView(previewFrame)
        resultText = label("Результаты анализа появятся здесь.")
        content.addView(resultText)
        content.addView(label("Подсказка: запусти стандартную запись экрана Android во время тренировки, затем открой запись здесь. Приложение не рисует подсказки поверх игры."))
        content.addView(Button(this).apply {
            text = "Назад"
            isAllCaps = false
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(-1, dp(48)))
        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun openVideoPicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "video/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        @Suppress("DEPRECATION")
        startActivityForResult(Intent.createChooser(intent, "Выбери запись экрана"), PICK_VIDEO)
    }

    private fun openImagePicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        @Suppress("DEPRECATION")
        startActivityForResult(Intent.createChooser(intent, "Выбери изображение"), PICK_IMAGE)
    }

    @Deprecated("Using activity result for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            PICK_IMAGE -> loadImage(uri)
            PICK_VIDEO -> startVideoAnalysis(uri)
        }
    }

    private fun loadImage(uri: Uri) {
        stopVideoAnalysis()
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
                    analyzeImage(bitmap)
                }
            }
        }.start()
    }

    private fun analyzeImage(bitmap: Bitmap) {
        statusText.text = "Статус: ИИ анализирует изображение…"
        resultText.text = "Выполняется локальное распознавание."
        detector.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { objects ->
                val found = objects.map { item ->
                    val label = item.labels.maxByOrNull { it.confidence }
                    Detection(RectF(item.boundingBox), label?.text ?: "Объект")
                }
                boxesView.setDetections(bitmap.width, bitmap.height, found)
                statusText.text = "Готово · найдено объектов: ${objects.size}"
                resultText.text = found.take(10).mapIndexed { index, item ->
                    "${index + 1}. ${item.name} · рамка на изображении"
                }.ifEmpty { listOf("Объекты не обнаружены.") }.joinToString("\n")
            }
            .addOnFailureListener { error ->
                statusText.text = "Ошибка анализа"
                resultText.text = error.localizedMessage ?: "Не удалось выполнить распознавание."
            }
    }

    private fun startVideoAnalysis(uri: Uri) {
        stopVideoAnalysis()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(this, uri)
            videoDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (videoDurationMs <= 0L) {
                statusText.text = "Не удалось определить длительность видео."
                retriever.release()
                return
            }
            videoRetriever = retriever
            nextFrameMs = 0L
            frameNumber = 0
            totalDetections = 0
            processingVideo = true
            resultText.text = "Идёт проверка кадров с интервалом ${frameStepMs} мс."
            processNextFrame()
        } catch (error: Exception) {
            runCatching { retriever.release() }
            statusText.text = "Не удалось открыть видео."
            resultText.text = error.localizedMessage ?: "Формат видео не поддерживается."
        }
    }

    private fun processNextFrame() {
        val retriever = videoRetriever
        if (!processingVideo || retriever == null) return
        if (nextFrameMs >= videoDurationMs || frameNumber >= maxFrames) {
            processingVideo = false
            statusText.text = "Проверка завершена · кадров: $frameNumber · обнаружений: $totalDetections"
            runCatching { retriever.release() }
            videoRetriever = null
            return
        }
        val timeUs = nextFrameMs * 1000L
        val bitmap = runCatching {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
        }.getOrNull()
        val currentTime = nextFrameMs
        nextFrameMs += frameStepMs
        if (bitmap == null) {
            processNextFrame()
            return
        }
        frameNumber++
        statusText.text = "ИИ анализирует кадр $frameNumber · ${currentTime / 1000}s"
        detector.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { objects ->
                if (!processingVideo) return@addOnSuccessListener
                val found = objects.map { item ->
                    val label = item.labels.maxByOrNull { it.confidence }
                    Detection(RectF(item.boundingBox), label?.text ?: "Объект")
                }
                totalDetections += found.size
                preview.setImageBitmap(bitmap)
                boxesView.setDetections(bitmap.width, bitmap.height, found)
                resultText.text = if (found.isEmpty()) {
                    "Кадр $frameNumber: распознанных объектов нет."
                } else {
                    "Кадр $frameNumber:\n" + found.take(8).mapIndexed { index, item ->
                        "${index + 1}. ${item.name}"
                    }.joinToString("\n")
                }
                processNextFrame()
            }
            .addOnFailureListener { error ->
                if (!processingVideo) return@addOnFailureListener
                resultText.text = "Ошибка обработки кадра: ${error.localizedMessage ?: "неизвестная ошибка"}"
                processNextFrame()
            }
    }

    private fun stopVideoAnalysis() {
        processingVideo = false
        runCatching { videoRetriever?.release() }
        videoRetriever = null
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 13f
        setTextColor(Color.rgb(185, 197, 218))
        setPadding(0, dp(10), 0, dp(12))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        stopVideoAnalysis()
        runCatching { detector.close() }
        super.onDestroy()
    }

    private data class Detection(val bounds: RectF, val name: String)

    private class DetectionOverlay(context: android.content.Context) : View(context) {
        private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(87, 220, 160)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            style = Paint.Style.FILL
        }
        private var sourceWidth = 1
        private var sourceHeight = 1
        private var detections: List<Detection> = emptyList()

        fun setDetections(width: Int, height: Int, items: List<Detection>) {
            sourceWidth = width.coerceAtLeast(1)
            sourceHeight = height.coerceAtLeast(1)
            detections = items
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val scale = minOf(width.toFloat() / sourceWidth, height.toFloat() / sourceHeight)
            val offsetX = (width - sourceWidth * scale) / 2f
            val offsetY = (height - sourceHeight * scale) / 2f
            detections.forEach { item ->
                val r = RectF(
                    offsetX + item.bounds.left * scale,
                    offsetY + item.bounds.top * scale,
                    offsetX + item.bounds.right * scale,
                    offsetY + item.bounds.bottom * scale
                )
                canvas.drawRect(r, boxPaint)
                canvas.drawText(item.name.take(24), r.left, (r.top - 8f).coerceAtLeast(28f), textPaint)
            }
        }
    }

    companion object {
        private const val PICK_IMAGE = 7301
        private const val PICK_VIDEO = 7302
    }
}
