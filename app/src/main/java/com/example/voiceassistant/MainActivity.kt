package com.example.voiceassistant

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE
            ),
            100
        )

        val scrollView = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 48, 48, 48)
        }

        val titleText = TextView(this).apply {
            text = "دستیار صوتی کاملاً آفلاین فارسی"
            textSize = 20f
            setPadding(0, 0, 0, 24)
        }

        val guideText = TextView(this).apply {
            text = """راهنمای دستورات صوتی (بدون نیاز به اینترنت):
• جهت‌ها: چپ، راست، بالا، پایین
• سیستم: خانه، عقب، اعلان‌ها، برنامه‌های اخیر، اسکرین‌شات
• سخت‌افزار: چراغ قوه روشن، چراغ قوه خاموش، صدا زیاد، صدا کم، بی‌صدا
• باز کردن هر برنامه: «اینستا را باز کن»، «تلگرام را باز کن»، «دوربین را باز کن» و...
• کلیک روی دکمه‌ها: «روی ارسال بزن»، «روی جستجو بزن»
• تماس: «زنگ بزن به علی»
• پیامک: «پیام بده به مریم سلام»

ابتدا مجوزها را تایید کنید و سپس دکمه زیر را بزنید و سرویس «دستیار صوتی آفلاین» را روشن کنید."""
            textSize = 15f
            setPadding(0, 0, 0, 36)
        }

        val btnEnable = Button(this).apply {
            text = "فعال‌سازی سرویس دستیار در تنظیمات"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        layout.addView(titleText)
        layout.addView(guideText)
        layout.addView(btnEnable)
        scrollView.addView(layout)
        setContentView(scrollView)
    }
}
