package com.tarjimha.app

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.zip.ZipInputStream

class CinemaSubtitleView(context: Context) : View(context) {
    var ocrSubtitleText: String = ""
    var audioSubtitleText: String = ""
    var statusNotice: String = ""
    var subtitleTopY: Float = -1f

    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#99000000")
        style = Paint.Style.FILL
    }

    private val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 42f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }

    private val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFF")
        textSize = 42f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.FILL
        setShadowLayer(6f, 2f, 2f, Color.BLACK)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val activeText = when {
            ocrSubtitleText.isNotEmpty() -> ocrSubtitleText
            audioSubtitleText.isNotEmpty() -> audioSubtitleText
            statusNotice.isNotEmpty() -> statusNotice
            else -> ""
        }
        if (activeText.isEmpty()) return

        val maxTextWidth = (width * 0.84f).toInt()
        val fontSize = (height * 0.042f).coerceIn(32f, 52f)
        strokePaint.textSize = fontSize
        fillPaint.textSize = fontSize

        val strokeLayout = StaticLayout.Builder.obtain(
            activeText, 0, activeText.length, strokePaint, maxTextWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.0f)
            .setIncludePad(false)
            .build()

        val fillLayout = StaticLayout.Builder.obtain(
            activeText, 0, activeText.length, fillPaint, maxTextWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.0f)
            .setIncludePad(false)
            .build()

        var maxLineWidth = 0f
        for (i in 0 until fillLayout.lineCount) {
            val lineW = fillLayout.getLineWidth(i)
            if (lineW > maxLineWidth) maxLineWidth = lineW
        }

        val padX = 28f
        val padY = 14f
        val boxW = maxLineWidth + padX * 2
        val boxH = fillLayout.height + padY * 2

        val left = (width - boxW) / 2f
        val defaultBottomY = height * 0.90f
        val top = if (ocrSubtitleText.isNotEmpty() && subtitleTopY > 0f) {
            (subtitleTopY - 8f).coerceIn(height * 0.62f, height - boxH - 24f)
        } else {
            (defaultBottomY - boxH).coerceAtLeast(height * 0.65f)
        }

        val bgRect = RectF(left, top, left + boxW, top + boxH)
        canvas.drawRoundRect(bgRect, 12f, 12f, backdropPaint)

        val textStartX = (width - maxTextWidth) / 2f
        val textStartY = top + padY

        canvas.save()
        canvas.translate(textStartX, textStartY)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restore()
    }
}

class TranslationService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var cinemaView: CinemaSubtitleView
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var audioRecord: AudioRecord? = null
    private var voskModel: Model? = null
    private var isCapturingAudio = false
    private val handler = Handler(Looper.getMainLooper())
    private var isProcessingScreen = false
    private var lastSourceSubtitle = ""
    private var lastSpokenSentence = ""
    private var emptyFramesCount = 0
    private val translationCache = LinkedHashMap<String, String>(200, 0.75f, true)

    private val latinRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val japaneseRecognizer = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    private val languageIdentifier = LanguageIdentification.getClient()

    private val enToArTranslator by lazy {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.ARABIC)
            .build()
        Translation.getClient(options)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = NotificationCompat.Builder(this, "TARJIMHA_CHANNEL")
            .setContentTitle("ترجمها - الترجمة الفورية")
            .setContentText("الترجمة السينمائية نشطة")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(1, notification)
        setupOverlay()
        enToArTranslator.downloadModelIfNeeded()
    }

    private fun setupOverlay() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        cinemaView = CinemaSubtitleView(this)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        windowManager.addView(cinemaView, params)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = intent?.getStringExtra("MODE") ?: "TEXT_ONLY"
        val resultCode = intent?.getIntExtra("RESULT_CODE", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra("DATA", Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra("DATA")
        }

        if (resultCode == Activity.RESULT_OK && data != null) {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = projectionManager.getMediaProjection(resultCode, data)
            startScreenCapture()

            if (mode == "INTERNAL_AUDIO_AND_TEXT" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                prepareVoskAndStartInternalAudio()
            }
        }
        return START_STICKY
    }

    private fun prepareVoskAndStartInternalAudio() {
        Thread {
            try {
                val modelDir = File(filesDir, "vosk-model-small-en-us-0.15")
                if (!modelDir.exists() || modelDir.listFiles().isNullOrEmpty()) {
                    handler.post {
                        cinemaView.statusNotice = "⏳ جاري تجهيز محرك الصوت الداخلي لأول مرة (40 ميجا)..."
                        cinemaView.invalidate()
                    }
                    val zipFile = File(cacheDir, "vosk-en.zip")
                    URL("https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip").openStream().use { input ->
                        FileOutputStream(zipFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    ZipInputStream(zipFile.inputStream()).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            val outFile = File(filesDir, entry.name)
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    zis.copyTo(fos)
                                }
                            }
                            entry = zis.nextEntry
                        }
                    }
                    zipFile.delete()
                }

                voskModel = Model(modelDir.absolutePath)
                handler.post {
                    cinemaView.statusNotice = "✅ محرك الصوت الداخلي جاهز!"
                    cinemaView.invalidate()
                }
                handler.postDelayed({
                    cinemaView.statusNotice = ""
                    cinemaView.invalidate()
                }, 2500)

                startInternalAudioRecognition()
            } catch (e: Exception) {
                handler.post {
                    cinemaView.statusNotice = "تعذر تحميل محرك الصوت، تأكد من الإنترنت لأول مرة"
                    cinemaView.invalidate()
                }
            }
        }.start()
    }

    private fun startInternalAudioRecognition() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val projection = mediaProjection ?: return
        val model = voskModel ?: return

        try {
            val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .build()

            val sampleRate = 16000
            val audioFormat = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()

            val bufferSize = AudioRecord.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            ) * 2

            audioRecord = AudioRecord.Builder()
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(bufferSize)
                .setAudioPlaybackCaptureConfig(config)
                .build()

            val recognizer = Recognizer(model, sampleRate.toFloat())
            audioRecord?.startRecording()
            isCapturingAudio = true

            Thread {
                val buffer = ShortArray(2048)
                var clearTimer: Runnable? = null

                while (isCapturingAudio) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (read > 0) {
                        val isFinal = recognizer.acceptWaveForm(buffer, read)
                        val jsonStr = if (isFinal) recognizer.result else recognizer.partialResult
                        val key = if (isFinal) "text" else "partial"
                        val spokenText = JSONObject(jsonStr).optString(key, "").trim()

                        if (spokenText.length >= 3 && spokenText != lastSpokenSentence) {
                            lastSpokenSentence = spokenText
                            val cached = translationCache[spokenText]
                            if (cached != null) {
                                handler.post {
                                    cinemaView.audioSubtitleText = cached
                                    cinemaView.invalidate()
                                }
                            } else {
                                enToArTranslator.translate(spokenText)
                                    .addOnSuccessListener { translatedAr ->
                                        if (isFinal) translationCache[spokenText] = translatedAr
                                        handler.post {
                                            cinemaView.audioSubtitleText = translatedAr
                                            cinemaView.invalidate()
                                        }
                                    }
                            }

                            clearTimer?.let { handler.removeCallbacks(it) }
                            clearTimer = Runnable {
                                cinemaView.audioSubtitleText = ""
                                cinemaView.invalidate()
                            }
                            handler.postDelayed(clearTimer!!, 3500)
                        }
                    }
                }
                recognizer.close()
            }.start()
        } catch (e: Exception) {
            handler.post {
                cinemaView.statusNotice = "هذا التطبيق يمنع التقاط الصوت الداخلي"
                cinemaView.invalidate()
            }
        }
    }

    private fun startScreenCapture() {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "TarjimhaCapture", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface, null, null
        )

        handler.postDelayed(object : Runnable {
            override fun run() {
                captureSubtitleZone()
                handler.postDelayed(this, 350)
            }
        }, 350)
    }

    private fun captureSubtitleZone() {
        if (isProcessingScreen) return
        val image = imageReader?.acquireLatestImage() ?: return
        isProcessingScreen = true

        try {
            val planes = image.planes
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * image.width

            val fullBitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height, Bitmap.Config.ARGB_8888
            )
            fullBitmap.copyPixelsFromBuffer(buffer)
            image.close()

            val cropStartY = (image.height * 0.65).toInt()
            val cropHeight = image.height - cropStartY
            val cropStartX = (image.width * 0.08).toInt()
            val cropWidth = (image.width * 0.84).toInt()

            val subtitleAreaBitmap = Bitmap.createBitmap(
                fullBitmap, cropStartX, cropStartY, cropWidth, cropHeight
            )
            fullBitmap.recycle()

            val inputImage = InputImage.fromBitmap(subtitleAreaBitmap, 0)

            latinRecognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    if (visionText.textBlocks.isNotEmpty()) {
                        handleSubtitleBlocks(visionText.textBlocks, cropStartY)
                    } else {
                        tryAsianSubtitle(inputImage, cropStartY)
                    }
                    isProcessingScreen = false
                }
                .addOnFailureListener {
                    isProcessingScreen = false
                }
        } catch (e: Exception) {
            image.close()
            isProcessingScreen = false
        }
    }

    private fun tryAsianSubtitle(inputImage: InputImage, cropStartY: Int) {
        japaneseRecognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                if (visionText.textBlocks.isNotEmpty()) {
                    handleSubtitleBlocks(visionText.textBlocks, cropStartY)
                } else {
                    emptyFramesCount++
                    if (emptyFramesCount >= 3) {
                        lastSourceSubtitle = ""
                        handler.post {
                            cinemaView.ocrSubtitleText = ""
                            cinemaView.invalidate()
                        }
                    }
                }
            }
    }

    private fun handleSubtitleBlocks(blocks: List<Text.TextBlock>, cropStartY: Int) {
        val sortedBlocks = blocks
            .filter { it.text.trim().length >= 2 }
            .sortedBy { it.boundingBox?.top ?: 0 }

        if (sortedBlocks.isEmpty()) {
            emptyFramesCount++
            if (emptyFramesCount >= 3) {
                lastSourceSubtitle = ""
                handler.post {
                    cinemaView.ocrSubtitleText = ""
                    cinemaView.invalidate()
                }
            }
            return
        }

        emptyFramesCount = 0
        val combinedSubtitle = sortedBlocks.joinToString("\n") {
            it.text.replace("\n", " ").trim()
        }

        val firstBlockTop = sortedBlocks.first().boundingBox?.top ?: 0
        val screenY = (cropStartY + firstBlockTop).toFloat()

        if (combinedSubtitle == lastSourceSubtitle) {
            handler.post {
                cinemaView.subtitleTopY = screenY
                cinemaView.invalidate()
            }
            return
        }

        lastSourceSubtitle = combinedSubtitle

        val cached = translationCache[combinedSubtitle]
        if (cached != null) {
            handler.post {
                cinemaView.ocrSubtitleText = cached
                cinemaView.subtitleTopY = screenY
                cinemaView.invalidate()
            }
            return
        }

        translateCinemaLine(combinedSubtitle, screenY)
    }

    private fun translateCinemaLine(sourceText: String, screenY: Float) {
        languageIdentifier.identifyLanguage(sourceText)
            .addOnSuccessListener { languageCode ->
                if (languageCode == "ar") {
                    handler.post {
                        cinemaView.ocrSubtitleText = sourceText
                        cinemaView.subtitleTopY = screenY
                        cinemaView.invalidate()
                    }
                    return@addOnSuccessListener
                }

                val sourceLang = if (languageCode == "und") {
                    TranslateLanguage.ENGLISH
                } else {
                    TranslateLanguage.fromLanguageTag(languageCode) ?: TranslateLanguage.ENGLISH
                }

                val options = TranslatorOptions.Builder()
                    .setSourceLanguage(sourceLang)
                    .setTargetLanguage(TranslateLanguage.ARABIC)
                    .build()

                val translator = Translation.getClient(options)
                translator.downloadModelIfNeeded()
                    .addOnSuccessListener {
                        translator.translate(sourceText)
                            .addOnSuccessListener { translated ->
                                translationCache[sourceText] = translated
                                handler.post {
                                    cinemaView.ocrSubtitleText = translated
                                    cinemaView.subtitleTopY = screenY
                                    cinemaView.invalidate()
                                }
                            }
                    }
            }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "TARJIMHA_CHANNEL",
                "خدمة ترجمة ترجمها",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isCapturingAudio = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        voskModel?.close()
        handler.removeCallbacksAndMessages(null)
        virtualDisplay?.release()
        mediaProjection?.stop()
        if (::cinemaView.isInitialized) {
            windowManager.removeView(cinemaView)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
