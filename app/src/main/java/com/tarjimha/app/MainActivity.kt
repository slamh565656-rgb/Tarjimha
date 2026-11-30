package com.tarjimha.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.Patterns
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class VectorGlyphView(
    context: Context,
    private val glyphType: String,
    private val strokeColor: Int,
    private val sizeDp: Int = 22
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = strokeColor
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val px = (sizeDp * resources.displayMetrics.density).toInt()
        setMeasuredDimension(px, px)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val p = w * 0.16f
        paint.strokeWidth = w * 0.085f

        when (glyphType) {
            "CINEMA" -> {
                canvas.drawRoundRect(RectF(p, p * 1.4f, w - p, h - p * 1.4f), w * 0.12f, w * 0.12f, paint)
                canvas.drawLine(w * 0.28f, h * 0.68f, w * 0.72f, h * 0.68f, paint)
            }
            "FULLSCREEN" -> {
                val len = w * 0.22f
                canvas.drawPath(Path().apply { moveTo(p, p + len); lineTo(p, p); lineTo(p + len, p) }, paint)
                canvas.drawPath(Path().apply { moveTo(w - p - len, p); lineTo(w - p, p); lineTo(w - p, p + len) }, paint)
                canvas.drawPath(Path().apply { moveTo(p, h - p - len); lineTo(p, h - p); lineTo(p + len, h - p) }, paint)
                canvas.drawPath(Path().apply { moveTo(w - p - len, h - p); lineTo(w - p, h - p); lineTo(w - p, h - p - len) }, paint)
            }
            "WAVE" -> {
                val midY = h / 2f
                val bars = floatArrayOf(0.22f, 0.36f, 0.50f, 0.64f, 0.78f)
                val heights = floatArrayOf(0.18f, 0.34f, 0.44f, 0.30f, 0.16f)
                for (i in bars.indices) {
                    val x = w * bars[i]
                    val dy = h * heights[i]
                    canvas.drawLine(x, midY - dy, x, midY + dy, paint)
                }
            }
            "THEME_SUN" -> {
                canvas.drawCircle(w / 2f, h / 2f, w * 0.20f, paint)
                for (angle in 0 until 360 step 45) {
                    val rad = Math.toRadians(angle.toDouble())
                    val r1 = w * 0.30f
                    val r2 = w * 0.38f
                    canvas.drawLine(
                        (w / 2f + r1 * Math.cos(rad)).toFloat(),
                        (h / 2f + r1 * Math.sin(rad)).toFloat(),
                        (w / 2f + r2 * Math.cos(rad)).toFloat(),
                        (h / 2f + r2 * Math.sin(rad)).toFloat(),
                        paint
                    )
                }
            }
            "THEME_MOON" -> {
                val path = Path().apply {
                    addArc(RectF(p * 1.2f, p * 1.2f, w - p * 1.2f, h - p * 1.2f), 40f, 250f)
                }
                canvas.drawPath(path, paint)
            }
            "SETTINGS" -> {
                canvas.drawLine(p, h * 0.32f, w - p, h * 0.32f, paint)
                canvas.drawLine(p, h * 0.68f, w - p, h * 0.68f, paint)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(w * 0.36f, h * 0.32f, w * 0.08f, paint)
                canvas.drawCircle(w * 0.64f, h * 0.68f, w * 0.08f, paint)
                paint.style = Paint.Style.STROKE
            }
            "CROWN" -> {
                val path = Path().apply {
                    moveTo(p, h * 0.72f)
                    lineTo(p, h * 0.34f)
                    lineTo(w * 0.34f, h * 0.52f)
                    lineTo(w * 0.50f, h * 0.26f)
                    lineTo(w * 0.66f, h * 0.52f)
                    lineTo(w - p, h * 0.34f)
                    lineTo(w - p, h * 0.72f)
                    close()
                }
                canvas.drawPath(path, paint)
            }
            "USER" -> {
                canvas.drawCircle(w / 2f, h * 0.36f, w * 0.16f, paint)
                val arc = RectF(w * 0.22f, h * 0.58f, w * 0.78f, h * 0.92f)
                canvas.drawArc(arc, 180f, 180f, false, paint)
            }
        }
    }
}

class MainActivity : AppCompatActivity() {

    private val OVERLAY_REQ = 101
    private val SCREEN_CAPTURE_REQ = 102
    private lateinit var mediaProjectionManager: MediaProjectionManager
    private lateinit var rootScroll: ScrollView

    private var selectedMode = "CINEMA_OCR"
    private var currentScreen = "HOME"
    private var authTab = "LOGIN"
    private var onboardingStep = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mediaProjectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val prefs = getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
        val seenOnboarding = prefs.getBoolean("seen_onboarding", false)
        currentScreen = if (seenOnboarding) "HOME" else "ONBOARDING"

        rootScroll = ScrollView(this).apply {
            isFillViewport = true
        }
        setContentView(rootScroll)
        renderUI()
    }

    private fun renderUI() {
        val prefs = getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
        val isDark = prefs.getBoolean("dark_mode", true)

        val bgMain = if (isDark) Color.parseColor("#09090B") else Color.parseColor("#FAFAFA")
        val bgSurface = if (isDark) Color.parseColor("#121215") else Color.parseColor("#FFFFFF")
        val bgElevated = if (isDark) Color.parseColor("#1A1A1F") else Color.parseColor("#F4F4F5")
        val borderCol = if (isDark) Color.parseColor("#27272A") else Color.parseColor("#E4E4E7")
        val textPrimary = if (isDark) Color.parseColor("#FAFAFA") else Color.parseColor("#09090B")
        val textMuted = if (isDark) Color.parseColor("#A1A1AA") else Color.parseColor("#71717A")
        val goldAccent = Color.parseColor("#D4AF37")

        rootScroll.setBackgroundColor(bgMain)
        rootScroll.removeAllViews()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 44, 48, 48)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 36 }
        }

        val brandBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply {
                text = "ترجمها"
                textSize = 24f
                letterSpacing = 0.04f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(textPrimary)
            })
            val isPro = prefs.getBoolean("is_pro", false)
            addView(TextView(context).apply {
                text = if (isPro) "عضوية PRO مفعّلة" else "النسخة الأساسية"
                textSize = 11f
                setTextColor(if (isPro) goldAccent else textMuted)
            })
        }

        val proChip = createIconChip("CROWN", "PRO", bgSurface, goldAccent, goldAccent) {
            currentScreen = if (currentScreen == "SUBSCRIPTION") "HOME" else "SUBSCRIPTION"
            renderUI()
        }

        val userChip = createIconChip("USER", null, bgSurface, borderCol, textPrimary) {
            currentScreen = if (currentScreen == "AUTH") "HOME" else "AUTH"
            renderUI()
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginStart = 12
        }

        val themeChip = createIconChip(if (isDark) "THEME_SUN" else "THEME_MOON", null, bgSurface, borderCol, textPrimary) {
            prefs.edit().putBoolean("dark_mode", !isDark).apply()
            renderUI()
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginStart = 12
        }

        val settingsChip = createIconChip("SETTINGS", null, bgSurface, borderCol, textPrimary) {
            currentScreen = if (currentScreen == "SETTINGS") "HOME" else "SETTINGS"
            renderUI()
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginStart = 12
        }

        topBar.addView(brandBox)
        topBar.addView(proChip)
        topBar.addView(userChip)
        topBar.addView(themeChip)
        topBar.addView(settingsChip)
        root.addView(topBar)

        when (currentScreen) {
            "ONBOARDING" -> renderOnboarding(root, bgSurface, borderCol, textPrimary, textMuted, goldAccent)
            "AUTH" -> renderAuth(root, bgSurface, bgElevated, borderCol, textPrimary, textMuted, goldAccent)
            "SUBSCRIPTION" -> renderSubscription(root, bgSurface, borderCol, textPrimary, textMuted, goldAccent)
            "SETTINGS" -> renderSettings(root, bgSurface, bgElevated, borderCol, textPrimary, textMuted, goldAccent)
            else -> renderHome(root, bgSurface, bgElevated, borderCol, textPrimary, textMuted, goldAccent)
        }

        rootScroll.addView(root)
    }

    private fun renderOnboarding(
        parent: LinearLayout, bgSurface: Int, borderCol: Int,
        textPrimary: Int, textMuted: Int, goldAccent: Int
    ) {
        val slides = listOf(
            Triple("CINEMA", "ترجمة سينمائية فورية", "حوارات واضحة أسفل الشاشة بدون تشويش"),
            Triple("FULLSCREEN", "ترجمة شاملة للشاشة", "تترجم القوائم والنصوص في مكانها الفعلي"),
            Triple("WAVE", "صوت داخلي نقي", "يلتقط صوت اللعبة والفيديو فقط بلا ضوضاء")
        )
        val (glyph, title, desc) = slides[onboardingStep]

        val card = createLuxuryCard(bgSurface, borderCol)

        val iconHolder = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(36, 36, 36, 36)
            background = GradientDrawable().apply {
                setColor(Color.argb(25, 212, 175, 55))
                cornerRadius = 100f
                setStroke(2, goldAccent)
            }
            addView(VectorGlyphView(context, glyph, goldAccent, 36))
        }

        val stepText = TextView(this).apply {
            text = "${onboardingStep + 1} / 3"
            textSize = 12f
            setTextColor(goldAccent)
            setPadding(0, 28, 0, 8)
        }

        val titleTv = TextView(this).apply {
            text = title
            textSize = 22f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(textPrimary)
            gravity = Gravity.CENTER
        }

        val descTv = TextView(this).apply {
            text = desc
            textSize = 14f
            setTextColor(textMuted)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 36)
        }

        val nextBtn = createPrimaryLuxuryBtn(
            label = if (onboardingStep < 2) "التالي" else "دخول التطبيق",
            bgCol = textPrimary,
            txtCol = bgSurface
        ) {
            if (onboardingStep < 2) {
                onboardingStep++
                renderUI()
            } else {
                getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
                    .edit().putBoolean("seen_onboarding", true).apply()
                currentScreen = "HOME"
                renderUI()
            }
        }

        card.addView(iconHolder)
        card.addView(stepText)
        card.addView(titleTv)
        card.addView(descTv)
        card.addView(nextBtn)
        parent.addView(card)
    }

    private fun renderHome(
        parent: LinearLayout, bgSurface: Int, bgElevated: Int, borderCol: Int,
        textPrimary: Int, textMuted: Int, goldAccent: Int
    ) {
        val card = createLuxuryCard(bgSurface, borderCol)

        val sectionHeader = TextView(this).apply {
            text = "اختر وضع الترجمة"
            textSize = 13f
            setTextColor(textMuted)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }
        card.addView(sectionHeader)

        val modes = listOf(
            Triple("CINEMA_OCR", "CINEMA", "ترجمة سفلية" to "للأفلام والمشاهد السينمائية"),
