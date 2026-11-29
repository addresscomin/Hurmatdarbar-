package com.zahidmir.zmpaybox

import android.app.Activity
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.content.Intent
import android.provider.Settings
import android.widget.*
import android.graphics.Color
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private lateinit var historyBox: LinearLayout
    private lateinit var statusText: TextView
    private var demoCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        render()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("en", "IN")
            tts?.setSpeechRate(0.92f)
        }
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 28)
            setBackgroundColor(Color.rgb(245, 247, 248))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)

        content.addView(label("ZM PAYBOX", 26, Color.rgb(17, 35, 32), true))
        content.addView(label("Merchant payment soundbox", 15, Color.rgb(98, 111, 108), false))
        content.addView(space(22))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 30, 28, 30)
            setBackgroundColor(Color.WHITE)
        }
        card.addView(label("DEMO MODE", 13, Color.rgb(20, 150, 100), true))
        card.addView(label("₹0.00", 42, Color.rgb(18, 36, 32), true))
        card.addView(label("No real payment connected", 14, Color.rgb(100, 110, 108), false))
        statusText = label("Soundbox ready for demo", 14, Color.rgb(30, 120, 88), true)
        card.addView(statusText)
        content.addView(card)
        content.addView(space(14))

        content.addView(button("▶  Test announcement", Color.rgb(17, 142, 99)) {
            speak("This is a demo announcement. No payment has been received.")
        })
        content.addView(space(8))
        content.addView(button("＋  Add demo payment", Color.rgb(35, 48, 45)) {
            demoCount++
            val amount = if (demoCount % 2 == 0) 250 else 100
            addHistory("DEMO • ₹$amount • Simulated payment")
            speak("Demo. $amount rupees. Simulated payment only.")
        })
        content.addView(space(8))
        content.addView(button("Notification access settings", Color.rgb(75, 85, 90)) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        content.addView(space(18))
        content.addView(label("Recent activity", 20, Color.rgb(20, 35, 32), true))
        content.addView(label("Demo entries are not real transactions.", 13, Color.rgb(100, 110, 108), false))
        historyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(historyBox)
        content.addView(space(22))
        content.addView(label("Safety: notifications, screenshots, and SMS are not bank verification. Real announcements require a payment provider's verified transaction event.", 13, Color.rgb(105, 112, 110), false))

        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun addHistory(text: String) {
        historyBox.addView(label(text, 15, Color.rgb(60, 70, 68), false))
        historyBox.addView(space(8))
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zm-paybox-demo")
        statusText.text = "Speaking demo announcement"
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 8, 0, 8)
        }

    private fun space(height: Int) = android.view.View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, height)
    }

    private fun button(text: String, color: Int, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setBackgroundColor(color)
            setOnClickListener { action() }
        }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
