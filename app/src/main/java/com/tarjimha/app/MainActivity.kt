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
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val OVERLAY_REQ = 101
    private val SCREEN_CAPTURE_REQ = 102
    private lateinit var mediaProjectionManager: MediaProjectionManager
    private lateinit var statusBadge: TextView
    private var selectedMode = "TEXT_ONLY"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mediaProjectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val rootBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#0B0F19"), Color.parseColor("#161B2E"), Color.parseColor("#0F172A"))
        )

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rootBg
            setPadding(56, 56, 56, 56)
        }

        val cardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#1E293B"))
            cornerRadius = 40f
            setStroke(2, Color.parseColor("#334155"))
        }

        val cardLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = cardBg
            setPadding(48, 56, 48, 56)
        }

        val title = TextView(this).apply {
            text = "تَـرْجِـمْـهَـا"
            textSize = 36f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            gravity = Gravity.CENTER
            letterSpacing = 0.05f
        }

        val subtitle = TextView(this).apply {
            text = "الترجمة السينمائية الفورية للصوت الداخلي والنصوص"
            textSize = 15f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 32)
        }

        val badgeBg = GradientDrawable().apply {
            setColor(Color.parseColor("#0F172A"))
            cornerRadius = 50f
            setStroke(2, Color.parseColor("#38BDF8"))
        }

        statusBadge = TextView(this).apply {
            text = "● جاهز للتشغيل (المايكروفون الخارجي معطل)"
            textSize = 14f
            setTextColor(Color.parseColor("#38BDF8"))
            background = badgeBg
            setPadding(32, 14, 32, 14)
            gravity = Gravity.CENTER
        }

        val spacer = TextView(this).apply { height = 40 }

        val btnTextOnly = createLuxuryButton(
            titleText = "ترجمة النصوص المكتوبة فقط (وضع الأفلام)",
            subText = "يقرأ الحوارات المكتوبة أسفل الشاشة ويترجمها فوراً",
            startColor = "#6366F1",
            endColor = "#8B5CF6"
        ) {
            selectedMode = "TEXT_ONLY"
            startCaptureFlow()
        }

        val btnInternalAudioAndText = createLuxuryButton(
            titleText = "ترجمة الصوت الداخلي للجهاز + النصوص",
            subText = "يسمع صوت اللعبة أو المقطع الداخلي ويترجمه كتابة فوراً",
            startColor = "#0EA5E9",
            endColor = "#2563EB"
        ) {
            selectedMode = "INTERNAL_AUDIO_AND_TEXT"
            startCaptureFlow()
        }

        val btnStop = createLuxuryButton(
            titleText = "إيقاف الخدمة",
            subText = "إغلاق طبقة الترجمة الفورية",
            startColor = "#EF4444",
            endColor = "#B91C1C"
        ) {
            stopService(Intent(this, TranslationService::class.java))
            statusBadge.text = "● تم إيقاف الترجمة"
            statusBadge.setTextColor(Color.parseColor("#F87171"))
            Toast.makeText(this, "تم إيقاف ترجمها", Toast.LENGTH_SHORT).show()
        }

        cardLayout.addView(title)
        cardLayout.addView(subtitle)
        cardLayout.addView(statusBadge)
        cardLayout.addView(spacer)
        cardLayout.addView(btnTextOnly)
        cardLayout.addView(btnInternalAudioAndText)
        cardLayout.addView(btnStop)

        rootLayout.addView(cardLayout)
        setContentView(rootLayout)
    }

    private fun createLuxuryButton(
        titleText: String,
        subText: String,
        startColor: String,
        endColor: String,
        onClick: () -> Unit
    ): Button {
        val btnBg = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor(startColor), Color.parseColor(endColor))
        ).apply {
            cornerRadius = 28f
        }

        return Button(this).apply {
            text = "$titleText\n$subText"
            textSize = 15f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = btnBg
            isFocusable = true
            isFocusableInTouchMode = true
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 14, 0, 14)
            }
            layoutParams = params
            setPadding(32, 24, 32, 24)
            setOnClickListener { onClick() }
        }
    }

    private fun startCaptureFlow() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "فعّل صلاحية الظهور فوق التطبيقات أولاً", Toast.LENGTH_LONG).show()
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivityForResult(intent, OVERLAY_REQ)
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
            statusBadge.text = if (selectedMode == "TEXT_ONLY") {
                "● وضع ترجمة النصوص (الأفلام) شغال الآن"
            } else {
                "● وضع ترجمة الصوت الداخلي + النصوص شغال الآن"
            }
            statusBadge.setTextColor(Color.parseColor("#4ADE80"))
        }
    }
}
