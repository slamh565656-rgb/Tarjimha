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
        enToArTranslator
