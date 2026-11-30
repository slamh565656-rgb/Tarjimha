package com.tarjimha.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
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
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private val OVERLAY_REQ = 101
    private val SCREEN_CAPTURE_REQ = 102
    private val AUDIO_REQ = 103
    private lateinit var mediaProjectionManager: MediaProjectionManager
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mediaProjectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#121212"))
            setPadding(60, 60, 60, 60)
        }

        val title = TextView(this).apply {
            text = "ترجمها - Tarjimha"
            textSize = 32f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 20)
        }

        statusText = TextView(this).apply {
            text = "جاهز لترجمة أي لغة على الشاشة فوراً إلى العربية"
            textSize = 18f
            setTextColor(Color.parseColor("#AAAAAA"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 50)
        }

        val btnStartAll = createTvButton("تشغيل الترجمة الشاملة (شاشة + صوت)", "#00C853") {
            checkPermissionsAndStart(mode = "BOTH")
        }

        val btnStartAudio = createTvButton("تشغيل ترجمة الصوت فقط (لمنافذ HDMI)", "#2979FF") {
            checkPermissionsAndStart(mode = "AUDIO")
        }

        val btnStop = createTvButton("إيقاف الترجمة", "#D50000") {
            stopService(Intent(this, TranslationService::class.java))
            statusText.text = "تم إيقاف الخدمة"
            Toast.makeText(this, "تم إيقاف ترجمها", Toast.LENGTH_SHORT).show()
        }

        layout.addView(title)
        layout.addView(statusText)
        layout.addView(btnStartAll)
        layout.addView(btnStartAudio)
        layout.addView(btnStop)

        setContentView(layout)
    }

    private fun createTvButton(label: String, bgColor: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor(bgColor))
            isFocusable = true
            isFocusableInTouchMode = true
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 16, 0, 16)
            }
            layoutParams = params
            setPadding(30, 25, 30, 25)
            setOnClickListener { onClick() }
        }
    }

    private fun checkPermissionsAndStart(mode: String) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "فعّل صلاحية الظهور فوق التطبيقات أولاً", Toast.LENGTH_LONG).show()
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivityForResult(intent, OVERLAY_REQ)
            return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), AUDIO_REQ)
            return
        }

        if (mode == "BOTH") {
            startActivityForResult(mediaProjectionManager.createScreenCaptureIntent(), SCREEN_CAPTURE_REQ)
        } else {
            val serviceIntent = Intent(this, TranslationService::class.java).apply {
                putExtra("MODE", "AUDIO")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            statusText.text = "الترجمة الصوتية شغالة في الخلفية..."
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == SCREEN_CAPTURE_REQ && resultCode == Activity.RESULT_OK && data != null) {
            val serviceIntent = Intent(this, TranslationService::class.java).apply {
                putExtra("MODE", "BOTH")
                putExtra("RESULT_CODE", resultCode)
                putExtra("DATA", data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            statusText.text = "الترجمة الشاملة (شاشة + صوت) شغالة الآن!"
        }
    }
}
