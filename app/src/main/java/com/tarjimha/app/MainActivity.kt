package com.tarjimha.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val OVERLAY_REQ = 101
    private val SCREEN_CAPTURE_REQ = 102
    private lateinit var mediaProjectionManager: MediaProjectionManager
    private lateinit var rootScroll: ScrollView
    private var selectedMode = "CINEMA_OCR"
    private var currentScreen = "HOME" // ONBOARDING, HOME, SETTINGS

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

        val bgMain = if (isDark) Color.parseColor("#0A0E17") else Color.parseColor("#F4F6FA")
        val bgCard = if (isDark) Color.parseColor("#131A29") else Color.parseColor("#FFFFFF")
        val borderCol = if (isDark) Color.parseColor("#232F46") else Color.parseColor("#E2E8F0")
        val textPrimary = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
        val textSecondary = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#64748B")
        val accentGold = if (isDark) Color.parseColor("#38BDF8") else Color.parseColor("#0284C7")

        rootScroll.setBackgroundColor(bgMain)
        rootScroll.removeAllViews()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(44, 48, 44, 48)
        }

        // الشريط العلوي: الشعار + زر الوضع الليلي/النهاري + الإعدادات
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 32 }
        }

        val brandTitle = TextView(this).apply {
            text = "تَـرْجِـمْـهَـا"
            textSize = 26f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val themeToggleBtn = createPillIconBtn(
            label = if (isDark) "☀️ نهاري" else "🌙 ليلي",
            bgCol = bgCard,
            strokeCol = borderCol,
            txtCol = textPrimary
        ) {
            prefs.edit().putBoolean("dark_mode", !isDark).apply()
            renderUI()
        }

        val settingsToggleBtn = createPillIconBtn(
            label = if (currentScreen == "SETTINGS") "← رجوع" else "⚙️ الإعدادات",
            bgCol = bgCard,
            strokeCol = borderCol,
            txtCol = accentGold
        ) {
            currentScreen = if (currentScreen == "SETTINGS") "HOME" else "SETTINGS"
            renderUI()
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginStart = 16
        }

        topBar.addView(brandTitle)
        topBar.addView(themeToggleBtn)
        topBar.addView(settingsToggleBtn)
        container.addView(topBar)

        when (currentScreen) {
            "ONBOARDING" -> buildOnboardingView(container, bgCard, borderCol, textPrimary, textSecondary, accentGold)
            "SETTINGS" -> buildSettingsView(container, bgCard, borderCol, textPrimary, textSecondary, accentGold)
            else -> buildHomeView(container, bgCard, borderCol, textPrimary, textSecondary, accentGold)
        }

        rootScroll.addView(container)
    }

    private fun buildOnboardingView(
        parent: LinearLayout, bgCard: Int, borderCol: Int,
        textPrimary: Int, textSecondary: Int, accent: Int
    ) {
        val card = createCard(bgCard, borderCol)

        val badge = TextView(this).apply {
            text = "تجربة سينمائية متكاملة"
            textSize = 13f
            setTextColor(accent)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }

        val heading = TextView(this).apply {
            text = "ترجم أي شاشة أو لعبة فوراً"
            textSize = 24f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(textPrimary)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 28)
        }

        val feature1 = createFeatureRow("🎬", "ترجمة سفلية متزامنة", "توقيت دقيق بلا تداخل", textPrimary, textSecondary)
        val feature2 = createFeatureRow("🖥️", "ترجمة شاملة للشاشة", "تترجم القوائم والنصوص في مكانها", textPrimary, textSecondary)
        val feature3 = createFeatureRow("🎧", "صوت داخلي نقي", "بدون التقاط أي ضوضاء خارجية", textPrimary, textSecondary)

        val startBtn = createActionBtn("ابدأ الآن", "#0284C7", "#2563EB") {
            getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("seen_onboarding", true).apply()
            currentScreen = "HOME"
            renderUI()
        }

        card.addView(badge)
        card.addView(heading)
        card.addView(feature1)
        card.addView(feature2)
        card.addView(feature3)
        card.addView(startBtn)
        parent.addView(card)
    }

    private fun buildHomeView(
        parent: LinearLayout, bgCard: Int, borderCol: Int,
        textPrimary: Int, textSecondary: Int, accent: Int
    ) {
        val mainCard = createCard(bgCard, borderCol)

        val statusDot = TextView(this).apply {
            text = "● جاهز للتشغيل"
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#10B981"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }

        val btnCinema = createModeCardBtn(
            icon = "🎬",
            title = "ترجمة سفلية",
            sub = "للأفلام والحوارات أسفل الشاشة",
            startCol = "#0EA5E9",
            endCol = "#2563EB"
        ) {
            selectedMode = "CINEMA_OCR"
            startCaptureFlow()
        }

        val btnFullScreen = createModeCardBtn(
            icon = "🖥️",
            title = "ترجمة شاملة للشاشة",
            sub = "تترجم كل نص ظاهر في مكانه",
            startCol = "#6366F1",
            endCol = "#4F46E5"
        ) {
            selectedMode = "FULL_OCR"
            startCaptureFlow()
        }

        val btnAudio = createModeCardBtn(
            icon = "🎧",
            title = "صوت داخلي + نص",
            sub = "ترجمة صوت اللعبة والفيديو مباشرة",
            startCol = "#0D9488",
            endCol = "#059669"
        ) {
            selectedMode = "INTERNAL_AUDIO"
            startCaptureFlow()
        }

        val btnStop = createActionBtn("إيقاف الترجمة", "#DC2626", "#991B1B") {
            stopService(Intent(this, TranslationService::class.java))
            Toast.makeText(this, "تم الإيقاف", Toast.LENGTH_SHORT).show()
        }

        mainCard.addView(statusDot)
        mainCard.addView(btnCinema)
        mainCard.addView(btnFullScreen)
        mainCard.addView(btnAudio)
        mainCard.addView(btnStop)
        parent.addView(mainCard)
    }

    private fun buildSettingsView(
        parent: LinearLayout, bgCard: Int, borderCol: Int,
        textPrimary: Int, textSecondary: Int, accent: Int
    ) {
        val prefs = getSharedPreferences("tarjimha_prefs", Context.MODE_PRIVATE)
        var fontSizeSp = prefs.getFloat("sub_font_size", 20f)
        var fontStyle = prefs.getString("sub_font_style", "BOLD") ?: "BOLD"
        var bgAlpha = prefs.getInt("sub_bg_alpha", 170)

        val card = createCard(bgCard, borderCol)

        val title = TextView(this).apply {
            text = "تخصيص الترجمة"
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(textPrimary)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 20)
        }

        // معاينة حية لشكل الترجمة
        val previewBox = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(24, 28, 24, 28)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = 24f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 28 }
        }

        val previewText = TextView(this).apply {
            text = "معاينة شكل وحجم الترجمة"
            textSize = fontSizeSp
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(28, 14, 28, 14)
            typeface = getSelectedTypeface(fontStyle)
            background = GradientDrawable().apply {
                setColor(Color.argb(bgAlpha, 0, 0, 0))
                cornerRadius = 14f
            }
        }
        previewBox.addView(previewText)

        // حجم الخط
        val sizeLabel = TextView(this).apply {
            text = "حجم الخط: ${fontSizeSp.toInt()}"
            textSize = 15f
            setTextColor(textPrimary)
        }

        val sizeSeek = SeekBar(this).apply {
            max = 20
            progress = (fontSizeSp - 14f).toInt().coerceIn(0, 20)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    fontSizeSp = 14f + p
                    sizeLabel.text = "حجم الخط: ${fontSizeSp.toInt()}"
                    previewText.textSize = fontSizeSp
                    prefs.edit().putFloat("sub_font_size", fontSizeSp).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        // شفافية الخلفية
        val alphaLabel = TextView(this).apply {
            text = "تعتيم الخلفية: ${(bgAlpha * 100 / 255)}%"
            textSize = 15f
            setTextColor(textPrimary)
            setPadding(0, 20, 0, 0)
        }

        val alphaSeek = SeekBar(this).apply {
            max = 255
            progress = bgAlpha
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    bgAlpha = p
                    alphaLabel.text = "تعتيم الخلفية: ${(bgAlpha * 100 / 255)}%"
                    previewText.background = GradientDrawable().apply {
                        setColor(Color.argb(bgAlpha, 0, 0, 0))
                        cornerRadius = 14f
                    }
                    prefs.edit().putInt("sub_bg_alpha", bgAlpha).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        // نوع الخط
        val fontLabel = TextView(this).apply {
            text = "نوع الخط"
            textSize = 15f
            setTextColor(textPrimary)
            setPadding(0, 24, 0, 12)
        }

        val fontRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val styles = listOf("BOLD" to "سينمائي", "MODERN" to "حديث", "SOFT" to "ناعم")
        for ((key, name) in styles) {
            val btn = createPillIconBtn(
                label = name,
                bgCol = if (fontStyle == key) accent else bgCard,
                strokeCol = borderCol,
                txtCol = if (fontStyle == key) Color.WHITE else textPrimary
            ) {
                fontStyle = key
                prefs.edit().putString("sub_font_style", key).apply()
                renderUI()
            }.apply {
                (layoutParams as LinearLayout.LayoutParams).setMargins(8, 0, 8, 0)
            }
            fontRow.addView(btn)
        }

        card.addView(title)
        card.addView(previewBox)
        card.addView(sizeLabel)
        card.addView(sizeSeek)
        card.addView(alphaLabel)
        card.addView(alphaSeek)
        card.addView(fontLabel)
        card.addView(fontRow)
        parent.addView(card)
    }

    private fun getSelectedTypeface(style: String): Typeface {
        return when (style) {
            "MODERN" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            "SOFT" -> Typeface.create("sans-serif-light", Typeface.BOLD)
            else -> Typeface.create("sans-serif", Typeface.BOLD)
        }
    }

    private fun createCard(bgColor: Int, strokeColor: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(36, 40, 36, 40)
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 36f
                setStroke(2, strokeColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun createPillIconBtn(label: String, bgCol: Int, strokeCol: Int, txtCol: Int, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(txtCol)
            gravity = Gravity.CENTER
            isFocusable = true
            setPadding(28, 16, 28, 16)
            background = GradientDrawable().apply {
                setColor(bgCol)
                cornerRadius = 50f
                setStroke(2, strokeCol)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onClick() }
        }
    }

    private fun createFeatureRow(icon: String, title: String, sub: String, primaryCol: Int, secCol: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 16, 16, 16)
            val iconTv = TextView(context).apply {
                text = icon
                textSize = 24f
                setPadding(0, 0, 20, 0)
            }
            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(context).apply {
                    text = title
                    textSize = 16f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(primaryCol)
                })
                addView(TextView(context).apply {
                    text = sub
                    textSize = 13f
                    setTextColor(secCol)
                })
            }
            addView(iconTv)
            addView(textCol)
        }
    }

    private fun createModeCardBtn(icon: String, title: String, sub: String, startCol: String, endCol: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            setPadding(32, 26, 32, 26)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor(startCol), Color.parseColor(endCol))
            ).apply { cornerRadius = 26f }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 12, 0, 12) }

            val iconTv = TextView(context).apply {
                text = icon
                textSize = 26f
                setPadding(0, 0, 24, 0)
            }
            val textBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(context).apply {
                    text = title
                    textSize = 17f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                })
                addView(TextView(context).apply {
                    text = sub
                    textSize = 13f
                    setTextColor(Color.parseColor("#E2E8F0"))
                })
            }
            addView(iconTv)
            addView(textBox)
            setOnClickListener { onClick() }
        }
    }

    private fun createActionBtn(label: String, startCol: String, endCol: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 16f
            isAllCaps = false
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            isFocusable = true
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor(startCol), Color.parseColor(endCol))
            ).apply { cornerRadius = 26f }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 20, 0, 8) }
            setPadding(24, 22, 24, 22)
            setOnClickListener { onClick() }
        }
    }

    private fun startCaptureFlow() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "فعّل إذن الظهور فوق التطبيقات", Toast.LENGTH_SHORT).show()
            startActivityForResult(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                OVERLAY_REQ
            )
            return
        }
        startActivityForResult(mediaProjectionManager.createScreenCaptureIntent(), SCREEN_CAPTURE_REQ)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == SCREEN_CAPTURE_REQ && resultCode == Activity.RESULT_OK && data != null) {
            val serviceIntent = Intent(this, TranslationService::class.java).apply {
                putExtra("MODE", selectedMode)
                putExtra("RESULT_CODE", resultCode)
                putExtra("DATA", data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            Toast.makeText(this, "تم تفعيل الترجمة", Toast.LENGTH_SHORT).show()
        }
    }
}
