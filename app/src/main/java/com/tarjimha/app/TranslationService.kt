package com.tarjimha.app

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class TranslationService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var subtitleView: TextView
    private lateinit var floatingChip: TextView

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var translator: Translator? = null
    private var isModelReady = false
    private var isTranslating = false

    private val handler = Handler(Looper.getMainLooper())
    private var mode = "CINEMA_OCR"
    private var lastCandidateText = ""
    private var stableHits = 0
    private var lastTranslatedSource = ""
    private var lastRenderTime = 0L

    // مدة بقاء الترجمة على الشاشة قبل الإخفاء (6 ثوانٍ)
    private val SUBTITLE_HOLD_MS = 6000L
    // الفاصل الزمني بين الفحوصات لإعطاء المعالجة مجالاً عالياً للدقة
    private val SCAN_INTERVAL_MS = 1400L

    private val hideSubtitleRunnable = Runnable {
        if (::subtitleView.isInitialized) {
            subtitleView.text = ""
            subtitleView.alpha = 0f
        }
    }

    private val scanRunnable = object : Runnable {
        override fun run() {
            if (isModelReady && !isTranslating) {
                captureAndTranslate()
            }
            handler.postDelayed(this, SCAN_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        initTranslator()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        mode = intent?.getStringExtra("MODE") ?: "CINEMA_OCR"
        val resultCode = intent?.getIntExtra("RESULT_CODE", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra("DATA", Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra("DATA")
        }

        startForeground(1, buildNotification("وضع الدقة العالية نشط"))
        setupOverlayViews()

        if (resultCode == Activity.RESULT_OK && data != null && mediaProjection == null) {
            val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = mpManager.getMediaProjection(resultCode, data)
            setupVirtualDisplay()
            handler.removeCallbacks(scanRunnable)
            handler.postDelayed(scanRunnable, 600)
        }
        return START_STICKY
    }

    private fun initTranslator() {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.ARABIC)
            .build()
        translator = Translation.getClient(options)
        val conditions = DownloadConditions.Builder().build()
        translator?.downloadModelIfNeeded(conditions)
            ?.addOnSuccessListener {
                isModelReady = true
                showStatusMessage("نموذج الترجمة جاهز")
            }
            ?.addOnFailureListener {
                isModelReady = true
                showStatusMessage("تحقق من اتصال الإنترنت لتحميل قاموس العربية")
            }
    }

    private fun setupOverlayViews() {
        val prefs = getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
        val fontSize = prefs.getFloat("sub_font_size", 21f)
        val fontStyle = prefs.getString("sub_font_style", "BOLD") ?: "BOLD"
        val bgAlpha = prefs.getInt("sub_bg_alpha", 215)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        if (!::subtitleView.isInitialized) {
            subtitleView = TextView(this).apply {
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                alpha = 0f
                setShadowLayer(4f, 0f, 2f, Color.BLACK)
            }
            val subParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = if (mode == "FULL_OCR") Gravity.CENTER else Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = if (mode == "FULL_OCR") 0 else 95
            }
            windowManager.addView(subtitleView, subParams)
        }

        subtitleView.textSize = fontSize
        subtitleView.typeface = when (fontStyle) {
            "MODERN" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            "SOFT" -> Typeface.create("sans-serif-light", Typeface.BOLD)
            else -> Typeface.create("sans-serif", Typeface.BOLD)
        }
        subtitleView.setPadding(36, 18, 36, 18)
        subtitleView.background = GradientDrawable().apply {
            setColor(Color.argb(bgAlpha, 9, 9, 11))
            cornerRadius = 20f
            setStroke(2, Color.argb(120, 212, 175, 55))
        }

        if (!::floatingChip.isInitialized) {
            floatingChip = TextView(this).apply {
                text = "ترجمها"
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.parseColor("#D4AF37"))
                setPadding(24, 12, 24, 12)
                background = GradientDrawable().apply {
                    setColor(Color.argb(230, 9, 9, 11))
                    cornerRadius = 28f
                    setStroke(2, Color.parseColor("#D4AF37"))
                }
                setOnClickListener { stopSelf() }
            }
            val chipParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 24
                y = 140
            }
            windowManager.addView(floatingChip, chipParams)
        }
    }

    private fun setupVirtualDisplay() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "TarjimhaCapture",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            null
        )
    }

    private fun captureAndTranslate() {
        val image = imageReader?.acquireLatestImage() ?: return
        try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width

            val fullBitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            fullBitmap.copyPixelsFromBuffer(buffer)

            val croppedBitmap = if (mode == "CINEMA_OCR") {
                val cropTop = (fullBitmap.height * 0.62f).toInt().coerceAtLeast(0)
                val cropHeight = (fullBitmap.height - cropTop).coerceAtLeast(1)
                Bitmap.createBitmap(fullBitmap, 0, cropTop, fullBitmap.width, cropHeight)
            } else {
                Bitmap.createBitmap(fullBitmap, 0, 0, fullBitmap.width, fullBitmap.height)
            }

            isTranslating = true
            val inputImage = InputImage.fromBitmap(croppedBitmap, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val cleaned = cleanExtractedText(visionText.text)
                    if (cleaned.length < 3) {
                        isTranslating = false
                        return@addOnSuccessListener
                    }

                    // تأكيد ثبات النص عبر فحصين متتاليين لتجنب ترجمة اللقطات العابرة أو الناقصة
                    if (cleaned == lastCandidateText) {
                        stableHits++
                    } else {
                        lastCandidateText = cleaned
                        stableHits = 1
                        isTranslating = false
                        return@addOnSuccessListener
                    }

                    if (stableHits < 2 || cleaned == lastTranslatedSource) {
                        isTranslating = false
                        return@addOnSuccessListener
                    }

                    translator?.translate(cleaned)
                        ?.addOnSuccessListener { translated ->
                            lastTranslatedSource = cleaned
                            displayTranslation(translated.trim())
                            isTranslating = false
                        }
                        ?.addOnFailureListener {
                            isTranslating = false
                        }
                }
                .addOnFailureListener {
                    isTranslating = false
                }
        } catch (_: Exception) {
            isTranslating = false
        } finally {
            image.close()
        }
    }

    private fun cleanExtractedText(raw: String): String {
        return raw
            .replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("[^\\p{L}\\p{N}\\s.,?!'\"-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun displayTranslation(text: String) {
        if (text.isBlank()) return
        val now = System.currentTimeMillis()
        // منع استبدال ترجمة واضحة قبل مرور نصف مدة العرض إلا إذا تغيرت بشكل جوهري
        if (now - lastRenderTime < 2200L && subtitleView.alpha > 0.5f) {
            return
        }
        lastRenderTime = now
        handler.removeCallbacks(hideSubtitleRunnable)
        subtitleView.text = text
        subtitleView.alpha = 1f
        handler.postDelayed(hideSubtitleRunnable, SUBTITLE_HOLD_MS)
    }

    private fun showStatusMessage(msg: String) {
        handler.removeCallbacks(hideSubtitleRunnable)
        subtitleView.text = msg
        subtitleView.alpha = 1f
        handler.postDelayed(hideSubtitleRunnable, 4000L)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "tarjimha_channel",
                "خدمة الترجمة الفورية",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(content: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, "tarjimha_channel")
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("ترجمها")
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_launcher)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(scanRunnable)
        handler.removeCallbacks(hideSubtitleRunnable)
        virtualDisplay?.release()
        mediaProjection?.stop()
        translator?.close()
        if (::subtitleView.isInitialized) {
            try { windowManager.removeView(subtitleView) } catch (_: Exception) {}
        }
        if (::floatingChip.isInitialized) {
            try { windowManager.removeView(floatingChip) } catch (_: Exception) {}
        }
    }
}
