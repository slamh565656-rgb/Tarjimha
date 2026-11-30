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
import android.graphics.drawable.GradientDrawable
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
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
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
import java.util.LinkedList
import java.util.zip.ZipInputStream

data class ScreenOverlayItem(
    val text: String,
    val bounds: RectF
)

class CinemaSubtitleView(context: Context) : View(context) {
    var mode: String = "CINEMA_OCR"
    var cinemaText: String = ""
    var statusNotice: String = ""
    var subtitleTopY: Float = -1f
    var fullScreenItems: List<ScreenOverlayItem> = emptyList()

    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }

    private val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        setShadowLayer(5f, 2f, 2f, Color.BLACK)
    }

    private fun applyUserStyle() {
        val prefs = context.getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
        val sizeSp = prefs.getFloat("sub_font_size", 20f)
        val styleKey = prefs.getString("sub_font_style", "BOLD") ?: "BOLD"
        val bgAlpha = prefs.getInt("sub_bg_alpha", 175)

        val pxSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics
        )

        val tf = when (styleKey) {
            "MODERN" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            "SOFT" -> Typeface.create("sans-serif-light", Typeface.BOLD)
            else -> Typeface.create("sans-serif", Typeface.BOLD)
        }

        strokePaint.textSize = pxSize
        strokePaint.typeface = tf
        fillPaint.textSize = pxSize
        fillPaint.typeface = tf
        backdropPaint.color = Color.argb(bgAlpha, 10, 14, 23)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        applyUserStyle()

        if (statusNotice.isNotEmpty()) {
            drawCenteredSubtitle(canvas, statusNotice, -1f)
            return
        }

        if (mode == "FULL_OCR" && fullScreenItems.isNotEmpty()) {
            for (item in fullScreenItems) {
                drawInPlaceBox(canvas, item)
            }
            return
        }

        if (cinemaText.isNotEmpty()) {
            drawCenteredSubtitle(canvas, cinemaText, subtitleTopY)
        }
    }

    private fun drawCenteredSubtitle(canvas: Canvas, rawText: String, customTopY: Float) {
        val maxTextWidth = (width * 0.84f).toInt().coerceAtLeast(200)
        val cleanText = formatTwoLines(rawText)

        val strokeLayout = StaticLayout.Builder.obtain(
            cleanText, 0, cleanText.length, strokePaint, maxTextWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.0f)
            .setMaxLines(2)
            .setIncludePad(false)
            .build()

        val fillLayout = StaticLayout.Builder.obtain(
            cleanText, 0, cleanText.length, fillPaint, maxTextWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.0f)
            .setMaxLines(2)
            .setIncludePad(false)
            .build()

        var maxLineWidth = 0f
        for (i in 0 until fillLayout.lineCount) {
            val w = fillLayout.getLineWidth(i)
            if (w > maxLineWidth) maxLineWidth = w
        }

        val padX = 28f
        val padY = 14f
        val boxW = maxLineWidth + padX * 2
        val boxH = fillLayout.height + padY * 2

        val left = (width - boxW) / 2f
        val defaultBottomY = height * 0.90f
        val top = if (customTopY > 0f) {
            (customTopY - 8f).coerceIn(height * 0.62f, height - boxH - 24f)
        } else {
            (defaultBottomY - boxH).coerceAtLeast(height * 0.65f)
        }

        canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), 14f, 14f, backdropPaint)

        val textStartX = (width - maxTextWidth) / 2f
        val textStartY = top + padY

        canvas.save()
        canvas.translate(textStartX, textStartY)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restore()
    }

    private fun drawInPlaceBox(canvas: Canvas, item: ScreenOverlayItem) {
        val boxWidth = item.bounds.width().coerceIn(140f, width * 0.85f).toInt()
        val origSize = fillPaint.textSize
        val compactSize = (origSize * 0.82f).coerceIn(24f, 40f)
        strokePaint.textSize = compactSize
        fillPaint.textSize = compactSize

        val layout = StaticLayout.Builder.obtain(
            item.text, 0, item.text.length, fillPaint, boxWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(4f, 1.0f)
            .setMaxLines(3)
            .setIncludePad(false)
            .build()

        val sLayout = StaticLayout.Builder.obtain(
            item.text, 0, item.text.length, strokePaint, boxWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(4f, 1.0f)
            .setMaxLines(3)
            .setIncludePad(false)
            .build()

        val pad = 12f
        val left = item.bounds.left.coerceIn(12f, width - boxWidth - 12f)
        val top = item.bounds.top.coerceIn(24f, height - layout.height - 24f)
        val bgRect = RectF(left - pad, top - pad / 2f, left + boxWidth + pad, top + layout.height + pad / 2f)

        canvas.drawRoundRect(bgRect, 10f, 10f, backdropPaint)
        canvas.save()
        canvas.translate(left, top)
        sLayout.draw(canvas)
        layout.draw(canvas)
        canvas.restore()

        strokePaint.textSize = origSize
        fillPaint.textSize = origSize
    }

    private fun formatTwoLines(text: String): String {
        val singleLine = text.replace("\n", " ").replace(Regex("\\s+"), " ").trim()
        if (singleLine.length <= 48) return singleLine
        val mid = singleLine.length / 2
        val splitIdx = singleLine.indexOf(' ', mid).takeIf { it != -1 }
            ?: singleLine.lastIndexOf(' ', mid).takeIf { it != -1 }
            ?: return singleLine
        return singleLine.substring(0, splitIdx) + "\n" + singleLine.substring(splitIdx + 1)
    }
}

class TranslationService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var cinemaView: CinemaSubtitleView
    private var floatingPill: TextView? = null
    private var isPaused = false
    private var currentMode = "CINEMA_OCR"

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var audioRecord: AudioRecord? = null
    private var voskModel: Model? = null
    private var isCapturingAudio = false

    private val handler = Handler(Looper.getMainLooper())
    private var isProcessingScreen = false
    private var lastSourceSubtitle = ""
    private var emptyFramesCount = 0
    private val translationCache = LinkedHashMap<String, String>(250, 0.75f, true)

    // طابور التوقيت السينمائي لمنع تداخل الجمل
    private val subtitleQueue = LinkedList<String>()
    private var isDisplayingQueuedSubtitle = false
    private var lastQueuedEn = ""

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
            .setContentTitle("ترجمها")
            .setContentText("الترجمة الفورية نشطة")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(1, notification)
        setupOverlays()
        enToArTranslator.downloadModelIfNeeded()
    }

    private fun setupOverlays() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        cinemaView = CinemaSubtitleView(this)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val subtitleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        windowManager.addView(cinemaView, subtitleParams)

        // زر إيقاف مؤقت/تشغيل عائم صغير في طرف الشاشة
        floatingPill = TextView(this).apply {
            text = "⏸"
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(22, 14, 22, 14)
            background = GradientDrawable().apply {
                setColor(Color.argb(170, 15, 23, 42))
                cornerRadius = 50f
                setStroke(2, Color.parseColor("#38BDF8"))
            }
        }

        val pillParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 140
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        floatingPill?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = pillParams.x
                    initialY = pillParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (initialTouchX - event.rawX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                        moved = true
                        pillParams.x = initialX + dx
                        pillParams.y = initialY + dy
                        windowManager.updateViewLayout(floatingPill, pillParams)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        isPaused = !isPaused
                        floatingPill?.text = if (isPaused) "▶" else "⏸"
                        if (isPaused) {
                            cinemaView.cinemaText = ""
                            cinemaView.fullScreenItems = emptyList()
                            cinemaView.invalidate()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(floatingPill, pillParams)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        currentMode = intent?.getStringExtra("MODE") ?: "CINEMA_OCR"
        cinemaView.mode = currentMode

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

            if (currentMode == "INTERNAL_AUDIO" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                prepareVoskAndStartInternalAudio()
            }
        }
        return START_STICKY
    }

    private fun enqueueSyncedSubtitle(arabicLine: String) {
        val clean = arabicLine.trim()
        if (clean.isEmpty()) return
        handler.post {
            if (isPaused) return@post
            if (subtitleQueue.size >= 3) {
                subtitleQueue.removeFirst()
            }
            if (subtitleQueue.lastOrNull() != clean) {
                subtitleQueue.add(clean)
            }
            if (!isDisplayingQueuedSubtitle) {
                playNextSubtitleInQueue()
            }
        }
    }

    private fun playNextSubtitleInQueue() {
        if (subtitleQueue.isEmpty() || isPaused) {
            isDisplayingQueuedSubtitle = false
            cinemaView.cinemaText = ""
            cinemaView.invalidate()
            return
        }

        isDisplayingQueuedSubtitle = true
        val nextLine = subtitleQueue.removeFirst()
        cinemaView.cinemaText = nextLine
        cinemaView.subtitleTopY = -1f
        cinemaView.invalidate()

        val wordCount = nextLine.split(" ").size
        val displayDurationMs = (2400L + wordCount * 280L).coerceIn(2800L, 5200L)

        handler.postDelayed({
            playNextSubtitleInQueue()
        }, displayDurationMs)
    }

    private fun prepareVoskAndStartInternalAudio() {
        Thread {
            try {
                val modelDir = File(filesDir, "vosk-model-small-en-us-0.15")
                if (!modelDir.exists() || modelDir.listFiles().isNullOrEmpty()) {
                    handler.post {
                        cinemaView.statusNotice = "⏳ جاري تجهيز محرك الصوت الداخلي (40 ميجا)..."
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
                    cinemaView.statusNotice = "✅ الصوت الداخلي جاهز"
                    cinemaView.invalidate()
                }
                handler.postDelayed({
                    cinemaView.statusNotice = ""
                    cinemaView.invalidate()
                }, 2000)

                startInternalAudioRecognition()
            } catch (e: Exception) {
                handler.post {
                    cinemaView.statusNotice = "تعذر تحميل محرك الصوت، تحقق من الإنترنت"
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
                while (isCapturingAudio) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (read > 0 && !isPaused) {
                        val isFinal = recognizer.acceptWaveForm(buffer, read)
                        if (isFinal) {
                            val spokenText = JSONObject(recognizer.result).optString("text", "").trim()
                            if (spokenText.length >= 3 && spokenText != lastQueuedEn) {
                                lastQueuedEn = spokenText
                                val cached = translationCache[spokenText]
                                if (cached != null) {
                                    enqueueSyncedSubtitle(cached)
                                } else {
                                    enToArTranslator.translate(spokenText)
                                        .addOnSuccessListener { translatedAr ->
                                            translationCache[spokenText] = translatedAr
                                            enqueueSyncedSubtitle(translatedAr)
                                        }
                                }
                            }
                        }
                    }
                }
                recognizer.close()
            }.start()
        } catch (e: Exception) {
            handler.post {
                cinemaView.statusNotice = "التطبيق الحالي يمنع التقاط الصوت الداخلي"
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
                if (!isPaused) {
                    captureScreenText()
                }
                val interval = if (currentMode == "FULL_OCR") 700L else 400L
                handler.postDelayed(this, interval)
            }
        }, 400)
    }

    private fun captureScreenText() {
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

            if (currentMode == "FULL_OCR") {
                val inputImage = InputImage.fromBitmap(fullBitmap, 0)
                latinRecognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        processFullScreenBlocks(visionText.textBlocks)
                        fullBitmap.recycle()
                        isProcessingScreen = false
                    }
                    .addOnFailureListener {
                        fullBitmap.recycle()
                        isProcessingScreen = false
                    }
            } else {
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
                            handleCinemaBlocks(visionText.textBlocks, cropStartY)
                        } else {
                            tryAsianCinema(inputImage, cropStartY)
                        }
                        isProcessingScreen = false
                    }
                    .addOnFailureListener {
                        isProcessingScreen = false
                    }
            }
        } catch (e: Exception) {
            try { image.close() } catch (_: Exception) {}
            isProcessingScreen = false
        }
    }

    private fun processFullScreenBlocks(blocks: List<Text.TextBlock>) {
        val validBlocks = blocks.filter { it.text.trim().length >= 2 && it.boundingBox != null }.take(12)
        if (validBlocks.isEmpty()) {
            handler.post {
                cinemaView.fullScreenItems = emptyList()
                cinemaView.invalidate()
            }
            return
        }

        val items = ArrayList<ScreenOverlayItem>()
        var pending = validBlocks.size

        for (block in validBlocks) {
            val raw = block.text.replace("\n", " ").trim()
            val rect = RectF(block.boundingBox!!)
            val cached = translationCache[raw]
            if (cached != null) {
                items.add(ScreenOverlayItem(cached, rect))
                pending--
                if (pending == 0) updateFullScreenOverlay(items)
            } else {
                enToArTranslator.translate(raw)
                    .addOnSuccessListener { ar ->
                        translationCache[raw] = ar
                        items.add(ScreenOverlayItem(ar, rect))
                        pending--
                        if (pending == 0) updateFullScreenOverlay(items)
                    }
                    .addOnFailureListener {
                        pending--
                        if (pending == 0) updateFullScreenOverlay(items)
                    }
            }
        }
    }

    private fun updateFullScreenOverlay(items: List<ScreenOverlayItem>) {
        handler.post {
            if (!isPaused && currentMode == "FULL_OCR") {
                cinemaView.fullScreenItems = items
                cinemaView.invalidate()
            }
        }
    }

    private fun tryAsianCinema(inputImage: InputImage, cropStartY: Int) {
        japaneseRecognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                if (visionText.textBlocks.isNotEmpty()) {
                    handleCinemaBlocks(visionText.textBlocks, cropStartY)
                } else {
                    emptyFramesCount++
                    if (emptyFramesCount >= 5 && !isDisplayingQueuedSubtitle) {
                        lastSourceSubtitle = ""
                        handler.post {
                            cinemaView.cinemaText = ""
                            cinemaView.invalidate()
                        }
                    }
                }
            }
    }

    private fun handleCinemaBlocks(blocks: List<Text.TextBlock>, cropStartY: Int) {
        val sortedBlocks = blocks
            .filter { it.text.trim().length >= 2 }
            .sortedBy { it.boundingBox?.top ?: 0 }

        if (sortedBlocks.isEmpty()) {
            emptyFramesCount++
            if (emptyFramesCount >= 5 && !isDisplayingQueuedSubtitle) {
                lastSourceSubtitle = ""
                handler.post {
                    cinemaView.cinemaText = ""
                    cinemaView.invalidate()
                }
            }
            return
        }

        emptyFramesCount = 0
        val combinedSubtitle = sortedBlocks.joinToString(" ") {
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
                cinemaView.cinemaText = cached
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
                        cinemaView.cinemaText = sourceText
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
                                    cinemaView.cinemaText = translated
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
                "ترجمها",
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
        floatingPill?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
