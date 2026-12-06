package com.onegamebooster

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var encoder: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var outputUri: Uri? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputPath: String? = null
    private var muxerStarted = false
    private var videoTrack = -1
    private var frameIndex = 0L
    private var lastEncodeNs = 0L
    private var aiBusy = false
    private var detector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
    )
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    private var width = 0
    private var height = 0
    private var stopped = false

    companion object {
        const val ACTION_START = "com.onegamebooster.capture.START"
        const val ACTION_STOP = "com.onegamebooster.capture.STOP"
        const val ACTION_STATUS = "com.onegamebooster.capture.STATUS"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_STATUS = "status"
        const val EXTRA_OBJECTS = "objects"
        const val EXTRA_FPS = "fps"
        private const val CHANNEL_ID = "screen_capture"
        private const val NOTIFICATION_ID = 7105
        private const val FPS_LIMIT = 30
        private const val AI_EVERY_N_FRAMES = 5
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopCapture()
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                val data = if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (data == null || resultCode == 0) { stopSelf(); return START_NOT_STICKY }
                startCapture(resultCode, data)
            }
        }
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        try {
            createNotificationChannel()
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= 29) startForeground(
                NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            ) else startForeground(NOTIFICATION_ID, notification)

            worker = HandlerThread("OGB-Capture").also { it.start() }
            handler = Handler(worker!!.looper)

            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, data)
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopCapture() }
            }, handler)

            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            width = (metrics.widthPixels.coerceAtLeast(2) and -2).coerceAtMost(1280)
            height = (metrics.heightPixels * (width.toFloat() / metrics.widthPixels)).toInt().coerceAtLeast(2) and -2

            prepareOutput()
            prepareEncoder()
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
            imageReader!!.setOnImageAvailableListener({ reader ->
                val image = try { reader.acquireLatestImage() } catch (_: Exception) { null }
                if (image != null) processImage(image)
            }, handler)

            virtualDisplay = projection?.createVirtualDisplay(
                "OneGameBoosterCapture", width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader!!.surface, null, handler
            )
            sendStatus("Запись + ИИ-анализ запущены")
        } catch (e: Exception) {
            sendStatus("Ошибка запуска: ${e.message ?: "неизвестно"}")
            stopCapture()
        }
    }

    private fun prepareOutput() {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "OneGameBooster_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/OneGameBooster")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            outputUri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Не удалось создать видео")
            outputPfd = contentResolver.openFileDescriptor(outputUri!!, "w")
                ?: throw IllegalStateException("Не удалось открыть файл видео")
            muxer = MediaMuxer(outputPfd!!.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } else {
            val dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: throw IllegalStateException("Папка Movies недоступна")
            if (!dir.exists()) dir.mkdirs()
            outputPath = File(dir, "OneGameBooster_${System.currentTimeMillis()}.mp4").absolutePath
            muxer = MediaMuxer(outputPath!!, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        }
    }

    private fun prepareEncoder() {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS_LIMIT)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).also {
            it.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            it.start()
        }
    }

    private fun processImage(image: Image) {
        try {
            val now = System.nanoTime()
            val minInterval = 1_000_000_000L / FPS_LIMIT
            if (lastEncodeNs == 0L || now - lastEncodeNs >= minInterval) {
                val bitmapForAi = if (frameIndex % AI_EVERY_N_FRAMES == 0L && !aiBusy) imageToBitmap(image) else null
                encodeImage(image, now)
                if (bitmapForAi != null) analyzeFrame(bitmapForAi)
                frameIndex++
                lastEncodeNs = now
            }
        } catch (e: Exception) {
            sendStatus("Ошибка обработки кадра: ${e.message ?: "неизвестно"}")
        } finally {
            image.close()
        }
    }

    private fun encodeImage(image: Image, timestampNs: Long) {
        val codec = encoder ?: return
        val inputIndex = codec.dequeueInputBuffer(0)
        if (inputIndex >= 0) {
            val input = codec.getInputBuffer(inputIndex) ?: return
            input.clear()
            rgbaToYuv420(image, input)
            val pts = frameIndex * 1_000_000L / FPS_LIMIT
            codec.queueInputBuffer(inputIndex, 0, input.position(), pts, 0)
        }
        drainEncoder(false)
    }

    private fun rgbaToYuv420(image: Image, out: ByteBuffer) {
        val plane = image.planes[0]
        val src = plane.buffer
        val base = src.position()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val ySize = width * height
        val chromaSize = ySize / 4
        val required = ySize + chromaSize * 2
        if (out.remaining() < required) throw IllegalStateException("Буфер кодировщика слишком мал")
        val yStart = out.position()
        val uStart = yStart + ySize
        val vStart = uStart + chromaSize
        for (row in 0 until height) {
            for (col in 0 until width) {
                val p = base + row * rowStride + col * pixelStride
                val r = src.get(p).toInt() and 255
                val g = src.get(p + 1).toInt() and 255
                val b = src.get(p + 2).toInt() and 255
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                out.put(yStart + row * width + col, y.coerceIn(0, 255).toByte())
                if (row % 2 == 0 && col % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    val ci = (row / 2) * (width / 2) + col / 2
                    out.put(uStart + ci, u.coerceIn(0, 255).toByte())
                    out.put(vStart + ci, v.coerceIn(0, 255).toByte())
                }
            }
        }
        out.position(yStart + required)
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val src = plane.buffer
        val pixels = IntArray(width * height)
        val base = src.position()
        for (row in 0 until height) {
            for (col in 0 until width) {
                val p = base + row * plane.rowStride + col * plane.pixelStride
                val r = src.get(p).toInt() and 255
                val g = src.get(p + 1).toInt() and 255
                val b = src.get(p + 2).toInt() and 255
                val a = src.get(p + 3).toInt() and 255
                pixels[row * width + col] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun analyzeFrame(bitmap: Bitmap) {
        aiBusy = true
        detector.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { objects ->
                // Keep this a general-purpose object preview, not a player/enemy locator.
                val labels = objects.mapNotNull { item ->
                    val name = item.labels.maxByOrNull { it.confidence }?.text ?: return@mapNotNull null
                    if (name.lowercase() in setOf("person", "people", "human", "player")) return@mapNotNull null
                    name
                }.take(5)
                sendStatus("ИИ: найдено объектов — ${labels.size}", labels, FPS_LIMIT / AI_EVERY_N_FRAMES)
            }
            .addOnFailureListener { sendStatus("ИИ: ошибка анализа") }
            .addOnCompleteListener {
                aiBusy = false
                bitmap.recycle()
            }
    }

    private fun drainEncoder(endOfStream: Boolean) {
        val codec = encoder ?: return
        val info = MediaCodec.BufferInfo()
        var idleReads = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream || ++idleReads > 100) return
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (muxerStarted) throw IllegalStateException("Формат видео изменился повторно")
                    videoTrack = muxer!!.addTrack(codec.outputFormat)
                    muxer!!.start()
                    muxerStarted = true
                }
                index >= 0 -> {
                    val encoded = codec.getOutputBuffer(index)
                    if (encoded != null && info.size > 0 && muxerStarted) {
                        encoded.position(info.offset)
                        encoded.limit(info.offset + info.size)
                        muxer!!.writeSampleData(videoTrack, encoded, info)
                    }
                    val eos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    codec.releaseOutputBuffer(index, false)
                    if (eos) return
                }
            }
        }
    }

    private fun sendStatus(message: String, objects: List<String> = emptyList(), fps: Int = 0) {
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).apply {
            putExtra(EXTRA_STATUS, message)
            putStringArrayListExtra(EXTRA_OBJECTS, ArrayList(objects))
            putExtra(EXTRA_FPS, fps)
        })
        if (!stopped && projection != null) {
            val summary = if (objects.isEmpty()) message else
                "ИИ $fps FPS · " + objects.take(3).joinToString(", ")
            runCatching {
                (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                    .notify(NOTIFICATION_ID, buildNotification(summary))
            }
        }
    }

    private fun buildNotification(statusLine: String = "Идёт запись экрана и ИИ-анализ"): Notification {
        val stopIntent = Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP)
        val pending = PendingIntent.getService(this, 7106, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setContentTitle("One Game Booster")
            .setContentText(statusLine)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Остановить", pending).build())
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Захват экрана", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun stopCapture() {
        if (stopped) return
        stopped = true
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching {
            val codec = encoder
            if (codec != null) {
                val inputIndex = codec.dequeueInputBuffer(10_000)
                if (inputIndex >= 0) {
                    codec.queueInputBuffer(inputIndex, 0, 0, frameIndex * 1_000_000L / FPS_LIMIT,
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
                drainEncoder(true)
            }
        }
        runCatching { encoder?.stop() }
        runCatching { encoder?.release() }
        encoder = null
        runCatching { if (muxerStarted) muxer?.stop() }
        runCatching { muxer?.release() }
        muxer = null
        muxerStarted = false
        runCatching { projection?.stop() }
        projection = null
        runCatching { outputPfd?.close() }
        outputPfd = null
        outputUri?.let { uri ->
            runCatching {
                val values = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                contentResolver.update(uri, values, null, null)
            }
        }
        outputUri = null
        runCatching { detector.close() }
        runCatching { worker?.quitSafely() }
        worker = null
        handler = null
        sendStatus("Запись остановлена. Видео сохранено.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (!stopped) stopCapture()
        super.onDestroy()
    }
}
