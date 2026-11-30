package com.tarjimha.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.*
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
import android.widget.*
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
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val px = (sizeDp * resources.displayMetrics.density).toInt()
        setMeasuredDimension(px, px)
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat(); val p = w * 0.16f
        paint.strokeWidth = w * 0.085f
        when (glyphType) {
            "CINEMA" -> {
                canvas.drawRoundRect(RectF(p, p * 1.4f, w - p, h - p * 1.4f), w * 0.12f, w * 0.12f, paint)
                canvas.drawLine(w * 0.28f, h * 0.68f, w * 0.72f, h * 0.68f, paint)
            }
            "FULLSCREEN" -> {
                val l = w * 0.22f
                canvas.drawPath(Path().apply { moveTo(p, p + l); lineTo(p, p); lineTo(p + l, p) }, paint)
                canvas.drawPath(Path().apply { moveTo(w - p - l, p); lineTo(w - p, p); lineTo(w - p, p + l) }, paint)
                canvas.drawPath(Path().apply { moveTo(p, h - p - l); lineTo(p, h - p); lineTo(p + l, h - p) }, paint)
                canvas.drawPath(Path().apply { moveTo(w - p - l, h - p); lineTo(w - p, h - p); lineTo(w - p, h - p - l) }, paint)
            }
            "WAVE" -> {
                val mid = h / 2f
                val xs = floatArrayOf(0.22f, 0.36f, 0.50f, 0.64f, 0.78f)
                val hs = floatArrayOf(0.18f, 0.34f, 0.44f, 0.30f, 0.16f)
                for (i in xs.indices) canvas.drawLine(w * xs[i], mid - h * hs[i], w * xs[i], mid + h * hs[i], paint)
            }
            "THEME_SUN" -> {
                canvas.drawCircle(w / 2f, h / 2f, w * 0.20f, paint)
                for (a in 0 until 360 step 45) {
                    val r = Math.toRadians(a.toDouble())
                    canvas.drawLine((w/2f + w*0.30f*Math.cos(r)).toFloat(), (h/2f + w*0.30f*Math.sin(r)).toFloat(),
                        (w/2f + w*0.38f*Math.cos(r)).toFloat(), (h/2f + w*0.38f*Math.sin(r)).toFloat(), paint)
                }
            }
            "THEME_MOON" -> canvas.drawPath(Path().apply { addArc(RectF(p*1.2f, p*1.2f, w-p*1.2f, h-p*1.2f), 40f, 250f) }, paint)
            "SETTINGS" -> {
                canvas.drawLine(p, h * 0.32f, w - p, h * 0.32f, paint)
                canvas.drawLine(p, h * 0.68f, w - p, h * 0.68f, paint)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(w * 0.36f, h * 0.32f, w * 0.08f, paint)
                canvas.drawCircle(w * 0.64f, h * 0.68f, w * 0.08f, paint)
                paint.style = Paint.Style.STROKE
            }
            "CROWN" -> canvas.drawPath(Path().apply {
                moveTo(p, h*0.72f); lineTo(p, h*0.34f); lineTo(w*0.34f, h*0.52f)
                lineTo(w*0.50f, h*0.26f); lineTo(w*0.66f, h*0.52f); lineTo(w-p, h*0.34f); lineTo(w-p, h*0.72f); close()
            }, paint)
            "USER" -> {
                canvas.drawCircle(w / 2f, h * 0.36f, w * 0.16f, paint)
                canvas.drawArc(RectF(w * 0.22f, h * 0.58f, w * 0.78f, h * 0.92f), 180f, 180f, false, paint)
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
        val seen = getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE).getBoolean("seen_onboarding", false)
        currentScreen = if (seen) "HOME" else "ONBOARDING"
        rootScroll = ScrollView(this).apply { isFillViewport = true }
        setContentView(rootScroll)
        renderUI()
    }

    private fun renderUI() {
        val prefs = getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
        val isDark = prefs.getBoolean("dark_mode", true)
        val bgMain = if (isDark) Color.parseColor("#09090B") else Color.parseColor("#FAFAFA")
        val bgSurface = if (isDark) Color.parseColor("#121215") else Color.parseColor("#FFFFFF")
        val bgElev = if (isDark) Color.parseColor("#1A1A1F") else Color.parseColor("#F4F4F5")
        val borderCol = if (isDark) Color.parseColor("#27272A") else Color.parseColor("#E4E4E7")
        val txtPri = if (isDark) Color.parseColor("#FAFAFA") else Color.parseColor("#09090B")
        val txtMut = if (isDark) Color.parseColor("#A1A1AA") else Color.parseColor("#71717A")
        val gold = Color.parseColor("#D4AF37")

        rootScroll.setBackgroundColor(bgMain)
        rootScroll.removeAllViews()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(44, 40, 44, 44)
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 32 }
        }
        val brandBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            addView(TextView(context).apply {
                text = "ترجمها"; textSize = 24f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(txtPri)
            })
            val isPro = prefs.getBoolean("is_pro", false)
            addView(TextView(context).apply {
                text = if (isPro) "عضوية PRO مفعّلة" else "النسخة الأساسية"; textSize = 11f; setTextColor(if (isPro) gold else txtMut)
            })
        }
        topBar.addView(brandBox)
        topBar.addView(createIconChip("CROWN", "PRO", bgSurface, gold, gold) {
            currentScreen = if (currentScreen == "SUBSCRIPTION") "HOME" else "SUBSCRIPTION"; renderUI()
        })
        topBar.addView(createIconChip("USER", null, bgSurface, borderCol, txtPri) {
            currentScreen = if (currentScreen == "AUTH") "HOME" else "AUTH"; renderUI()
        }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = 10 })
        topBar.addView(createIconChip(if (isDark) "THEME_SUN" else "THEME_MOON", null, bgSurface, borderCol, txtPri) {
            prefs.edit().putBoolean("dark_mode", !isDark).apply(); renderUI()
        }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = 10 })
        topBar.addView(createIconChip("SETTINGS", null, bgSurface, borderCol, txtPri) {
            currentScreen = if (currentScreen == "SETTINGS") "HOME" else "SETTINGS"; renderUI()
        }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = 10 })
        root.addView(topBar)

        when (currentScreen) {
            "ONBOARDING" -> renderOnboarding(root, bgSurface, borderCol, txtPri, txtMut, gold)
            "AUTH" -> renderAuth(root, bgSurface, bgElev, borderCol, txtPri, txtMut, gold)
            "SUBSCRIPTION" -> renderSubscription(root, bgSurface, borderCol, txtPri, txtMut, gold)
            "SETTINGS" -> renderSettings(root, bgSurface, bgElev, borderCol, txtPri, txtMut, gold)
            else -> renderHome(root, bgSurface, bgElev, borderCol, txtPri, txtMut, gold)
        }
        rootScroll.addView(root)
    }
    private fun renderOnboarding(parent: LinearLayout, bgS: Int, brd: Int, txtP: Int, txtM: Int, gold: Int) {
        val slides = listOf(
            Triple("CINEMA", "ترجمة سينمائية فورية", "حوارات واضحة أسفل الشاشة بدون تشويش"),
            Triple("FULLSCREEN", "ترجمة شاملة للشاشة", "تترجم القوائم والنصوص في مكانها الفعلي"),
            Triple("WAVE", "صوت داخلي نقي", "يلتقط صوت اللعبة والفيديو فقط بلا ضوضاء")
        )
        val (glyph, title, desc) = slides[onboardingStep]
        val card = createLuxuryCard(bgS, brd)
        card.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER; setPadding(34, 34, 34, 34)
            background = GradientDrawable().apply { setColor(Color.argb(25, 212, 175, 55)); cornerRadius = 100f; setStroke(2, gold) }
            addView(VectorGlyphView(context, glyph, gold, 34))
        })
        card.addView(TextView(this).apply { text = "${onboardingStep + 1} / 3"; textSize = 12f; setTextColor(gold); setPadding(0, 24, 0, 8) })
        card.addView(TextView(this).apply { text = title; textSize = 21f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(txtP); gravity = Gravity.CENTER })
        card.addView(TextView(this).apply { text = desc; textSize = 14f; setTextColor(txtM); gravity = Gravity.CENTER; setPadding(0, 12, 0, 32) })
        card.addView(createPrimaryLuxuryBtn(if (onboardingStep < 2) "التالي" else "دخول التطبيق", txtP, bgS) {
            if (onboardingStep < 2) { onboardingStep++; renderUI() }
            else { getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE).edit().putBoolean("seen_onboarding", true).apply(); currentScreen = "HOME"; renderUI() }
        })
        parent.addView(card)
    }

    private fun renderHome(parent: LinearLayout, bgS: Int, bgE: Int, brd: Int, txtP: Int, txtM: Int, gold: Int) {
        val card = createLuxuryCard(bgS, brd)
        card.addView(TextView(this).apply {
            text = "اختر وضع الترجمة"; textSize = 13f; setTextColor(txtM)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 18 }
        })
        val modes = listOf(
            Triple("CINEMA_OCR", "CINEMA", "ترجمة سفلية" to "للأفلام والمشاهد السينمائية"),
            Triple("FULL_OCR", "FULLSCREEN", "ترجمة شاملة" to "لكل نص ظاهر في الشاشة"),
            Triple("INTERNAL_AUDIO", "WAVE", "صوت داخلي + نص" to "ترجمة صوت اللعبة والفيديو")
        )
        for ((modeKey, glyph, texts) in modes) {
            val sel = selectedMode == modeKey
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; isFocusable = true; setPadding(26, 22, 26, 22)
                background = GradientDrawable().apply { setColor(if (sel) bgE else bgS); cornerRadius = 22f; setStroke(if (sel) 3 else 2, if (sel) gold else brd) }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14 }
                addView(VectorGlyphView(context, glyph, if (sel) gold else txtM, 24))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = 22 }
                    addView(TextView(context).apply { text = texts.first; textSize = 16f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(txtP) })
                    addView(TextView(context).apply { text = texts.second; textSize = 12f; setTextColor(txtM) })
                })
                addView(View(context).apply {
                    val sz = (14 * resources.displayMetrics.density).toInt(); layoutParams = LinearLayout.LayoutParams(sz, sz)
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (sel) gold else Color.TRANSPARENT); setStroke(3, if (sel) gold else brd) }
                })
                setOnClickListener { selectedMode = modeKey; renderUI() }
            }
            card.addView(row)
        }
        card.addView(createPrimaryLuxuryBtn("تشغيل الترجمة", txtP, bgS) { startCaptureFlow() }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = 14 })
        card.addView(createSecondaryLuxuryBtn("إيقاف الخدمة", brd, txtM) {
            stopService(Intent(this, TranslationService::class.java)); Toast.makeText(this, "تم إيقاف الخدمة", Toast.LENGTH_SHORT).show()
        })
        parent.addView(card)
    }

    private fun renderAuth(parent: LinearLayout, bgS: Int, bgE: Int, brd: Int, txtP: Int, txtM: Int, gold: Int) {
        val prefs = getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
        val loggedEmail = prefs.getString("user_email", null)
        val card = createLuxuryCard(bgS, brd)
        if (loggedEmail != null) {
            card.addView(TextView(this).apply { text = "الحساب الشخصي"; textSize = 20f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(txtP) })
            card.addView(TextView(this).apply { text = loggedEmail; textSize = 14f; setTextColor(gold); setPadding(0, 12, 0, 26) })
            card.addView(createSecondaryLuxuryBtn("تسجيل الخروج", brd, txtP) { prefs.edit().remove("user_email").apply(); renderUI() })
            card.addView(createPrimaryLuxuryBtn("رجوع للرئيسية", txtP, bgS) { currentScreen = "HOME"; renderUI() })
            parent.addView(card); return
        }
        val tabsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 22 } }
        for ((key, label) in listOf("LOGIN" to "دخول", "REGISTER" to "حساب جديد", "RESET" to "استعادة")) {
            val active = authTab == key
            tabsRow.addView(TextView(this).apply {
                text = label; textSize = 13f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(if (active) gold else txtM); gravity = Gravity.CENTER; setPadding(20, 14, 20, 14)
                background = GradientDrawable().apply { setColor(if (active) bgE else Color.TRANSPARENT); cornerRadius = 18f }
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f); setOnClickListener { authTab = key; renderUI() }
            })
        }
        card.addView(tabsRow)
        val emailInput = createLuxuryInput("البريد الإلكتروني", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, bgE, brd, txtP, txtM)
        card.addView(emailInput)
        var passInput: EditText? = null
        if (authTab != "RESET") {
            passInput = createLuxuryInput("كلمة المرور", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, bgE, brd, txtP, txtM)
            card.addView(passInput)
        }
        val subLabel = when (authTab) { "REGISTER" -> "إنشاء الحساب"; "RESET" -> "إرسال رابط الاستعادة"; else -> "تسجيل الدخول" }
        card.addView(createPrimaryLuxuryBtn(subLabel, txtP, bgS) {
            val email = emailInput.text.toString().trim()
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { Toast.makeText(this, "أدخل بريداً صحيحاً", Toast.LENGTH_SHORT).show(); return@createPrimaryLuxuryBtn }
            if (authTab == "RESET") { Toast.makeText(this, "تم إرسال رابط الاستعادة", Toast.LENGTH_SHORT).show(); authTab = "LOGIN"; renderUI(); return@createPrimaryLuxuryBtn }
            if ((passInput?.text?.length ?: 0) < 6) { Toast.makeText(this, "كلمة المرور 6 أحرف على الأقل", Toast.LENGTH_SHORT).show(); return@createPrimaryLuxuryBtn }
            prefs.edit().putString("user_email", email).apply(); currentScreen = "HOME"; renderUI()
        })
        card.addView(createSecondaryLuxuryBtn("المتابعة عبر Google", brd, txtP) {
            prefs.edit().putString("user_email", "google.user@gmail.com").apply(); currentScreen = "HOME"; renderUI()
        })
        card.addView(TextView(this).apply { text = "إغلاق"; textSize = 13f; setTextColor(txtM); setPadding(0, 20, 0, 0); setOnClickListener { currentScreen = "HOME"; renderUI() } })
        parent.addView(card)
    }

    private fun renderSubscription(parent: LinearLayout, bgS: Int, brd: Int, txtP: Int, txtM: Int, gold: Int) {
        val prefs = getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
        val isPro = prefs.getBoolean("is_pro", false)
        val card = createLuxuryCard(bgS, gold)
        card.addView(VectorGlyphView(this, "CROWN", gold, 34))
        card.addView(TextView(this).apply { text = "باقة ترجمها PRO"; textSize = 22f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(txtP); setPadding(0, 14, 0, 6) })
        card.addView(TextView(this).apply { text = "3 ريال / شهرياً"; textSize = 25f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(gold); setPadding(0, 0, 0, 22) })
        for (perk in listOf("ترجمة صوت داخلي لا محدودة", "ترجمة شاملة لكل الشاشة بدون قيود", "تخصيص كامل للخطوط والمظهر", "بدون إعلانات نهائياً")) {
            card.addView(TextView(this).apply { text = "—  $perk"; textSize = 14f; setTextColor(txtP); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 12 } })
        }
        card.addView(createPrimaryLuxuryBtn(if (isPro) "اشتراكك مفعّل حالياً" else "اشترك الآن — 3 ريال", gold, Color.parseColor("#09090B")) {
            prefs.edit().putBoolean("is_pro", true).apply(); Toast.makeText(this, "تم تفعيل PRO", Toast.LENGTH_SHORT).show(); currentScreen = "HOME"; renderUI()
        }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = 18 })
        card.addView(createSecondaryLuxuryBtn("العودة", brd, txtM) { currentScreen = "HOME"; renderUI() })
        parent.addView(card)
    }

    private fun renderSettings(parent: LinearLayout, bgS: Int, bgE: Int, brd: Int, txtP: Int, txtM: Int, gold: Int) {
        val prefs = getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
        var fSize = prefs.getFloat("sub_font_size", 20f)
        var fStyle = prefs.getString("sub_font_style", "BOLD") ?: "BOLD"
        var alpha = prefs.getInt("sub_bg_alpha", 180)
        val card = createLuxuryCard(bgS, brd)
        val previewTv = TextView(this).apply {
            text = "معاينة نص الترجمة"; textSize = fSize; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(26, 12, 26, 12)
            typeface = when (fStyle) { "MODERN" -> Typeface.create("sans-serif-medium", 0); "SOFT" -> Typeface.create("sans-serif-light", 1); else -> Typeface.create("sans-serif", 1) }
            background = GradientDrawable().apply { setColor(Color.argb(alpha, 9, 9, 11)); cornerRadius = 12f }
        }
        card.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER; setPadding(20, 28, 20, 28); background = GradientDrawable().apply { setColor(bgE); cornerRadius = 18f; setStroke(2, brd) }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 24 }; addView(previewTv)
        })
        val sizeLbl = TextView(this).apply { text = "حجم الخط: ${fSize.toInt()}"; textSize = 14f; setTextColor(txtP); layoutParams = LinearLayout.LayoutParams(-1, -2) }
        val sizeSeek = SeekBar(this).apply {
            max = 18; progress = (fSize - 14f).toInt().coerceIn(0, 18); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 18 }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { fSize = 14f + p; sizeLbl.text = "حجم الخط: ${fSize.toInt()}"; previewTv.textSize = fSize; prefs.edit().putFloat("sub_font_size", fSize).apply() }
                override fun onStartTrackingTouch(s: SeekBar?) {}; override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        val alphaLbl = TextView(this).apply { text = "تعتيم الخلفية: ${(alpha * 100 / 255)}%"; textSize = 14f; setTextColor(txtP); layoutParams = LinearLayout.LayoutParams(-1, -2) }
        val alphaSeek = SeekBar(this).apply {
            max = 255; progress = alpha; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 22 }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { alpha = p; alphaLbl.text = "تعتيم الخلفية: ${(alpha * 100 / 255)}%"; previewTv.background = GradientDrawable().apply { setColor(Color.argb(alpha, 9, 9, 11)); cornerRadius = 12f }; prefs.edit().putInt("sub_bg_alpha", alpha).apply() }
                override fun onStartTrackingTouch(s: SeekBar?) {}; override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        val fontRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 22 } }
        for ((k, n) in listOf("BOLD" to "عريض", "MODERN" to "حديث", "SOFT" to "خفيف")) {
            val act = fStyle == k
            fontRow.addView(TextView(this).apply {
                text = n; textSize = 13f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(if (act) Color.parseColor("#09090B") else txtP); gravity = Gravity.CENTER; setPadding(18, 14, 18, 14)
                background = GradientDrawable().apply { setColor(if (act) gold else bgE); cornerRadius = 16f; setStroke(2, if (act) gold else brd) }
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(6, 0, 6, 0) }
                setOnClickListener { prefs.edit().putString("sub_font_style", k).apply(); renderUI() }
            })
        }
        card.addView(sizeLbl); card.addView(sizeSeek); card.addView(alphaLbl); card.addView(alphaSeek); card.addView(fontRow)
        card.addView(createPrimaryLuxuryBtn("حفظ ورجوع", txtP, bgS) { currentScreen = "HOME"; renderUI() })
        parent.addView(card)
    }

    private fun createIconChip(glyph: String, label: String?, bg: Int, stroke: Int, cCol: Int, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; isFocusable = true; setPadding(20, 16, 20, 16)
        background = GradientDrawable().apply { setColor(bg); cornerRadius = 20f; setStroke(2, stroke) }
        layoutParams = LinearLayout.LayoutParams(-2, -2)
        addView(VectorGlyphView(context, glyph, cCol, 18))
        if (label != null) addView(TextView(context).apply { text = label; textSize = 12f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(cCol); setPadding(8, 0, 0, 0) })
        setOnClickListener { onClick() }
    }

    private fun createLuxuryCard(bg: Int, stroke: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(34, 38, 34, 38)
        background = GradientDrawable().apply { setColor(bg); cornerRadius = 30f; setStroke(2, stroke) }
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }

    private fun createLuxuryInput(hintTxt: String, type: Int, bg: Int, brd: Int, txt: Int, hintCol: Int) = EditText(this).apply {
        hint = hintTxt; inputType = type; textSize = 14f; setTextColor(txt); setHintTextColor(hintCol); setPadding(26, 22, 26, 22)
        background = GradientDrawable().apply { setColor(bg); cornerRadius = 18f; setStroke(2, brd) }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14 }
    }

    private fun createPrimaryLuxuryBtn(label: String, bg: Int, txt: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 15f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextColor(txt); gravity = Gravity.CENTER
        isFocusable = true; setPadding(26, 24, 26, 24); background = GradientDrawable().apply { setColor(bg); cornerRadius = 20f }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 12 }; setOnClickListener { onClick() }
    }

    private fun createSecondaryLuxuryBtn(label: String, brd: Int, txt: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 14f; setTextColor(txt); gravity = Gravity.CENTER; isFocusable = true; setPadding(26, 20, 26, 20)
        background = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = 20f; setStroke(2, brd) }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 }; setOnClickListener { onClick() }
    }

    private fun startCaptureFlow() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "فعّل إذن الظهور فوق التطبيقات", Toast.LENGTH_SHORT).show()
            startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), OVERLAY_REQ)
            return
        }
        startActivityForResult(mediaProjectionManager.createScreenCaptureIntent(), SCREEN_CAPTURE_REQ)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == SCREEN_CAPTURE_REQ && resultCode == Activity.RESULT_OK && data != null) {
            val svc = Intent(this, TranslationService::class.java).apply { putExtra("MODE", selectedMode); putExtra("RESULT_CODE", resultCode); putExtra("DATA", data) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc)
            Toast.makeText(this, "تم تشغيل الترجمة", Toast.LENGTH_SHORT).show()
        }
    }
}
