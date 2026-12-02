package com.example.autodraw

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var toggle: Button
    private lateinit var stepLabel: TextView
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = dp(20)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = "AutoDraw"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        })

        status = TextView(this).apply {
            textSize = 15f
            setPadding(0, dp(12), 0, dp(12))
        }
        root.addView(status)

        root.addView(button("1. Overlay permission dao") {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        })
        root.addView(button("2. Accessibility service ON koro") {
            Toast.makeText(this, "Installed apps > AutoDraw > ON", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        if (Build.VERSION.SDK_INT >= 33) {
            root.addView(button("3. Notification permission dao") {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            })
        }

        stepLabel = TextView(this).apply { setPadding(0, dp(20), 0, 0) }
        root.addView(stepLabel)
        root.addView(SeekBar(this).apply {
            max = 9 // step = 3..12 px
            progress = Prefs.step(this@MainActivity) - 3
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    Prefs.setStep(this@MainActivity, p + 3)
                    updateStepLabel()
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        updateStepLabel()

        toggle = button("") { onToggle() }.apply { textSize = 18f }
        root.addView(toggle)

        root.addView(TextView(this).apply {
            text = "\nKibhabe use korbe:\n" +
                    "• ON koro, tarpor drawing app (Paint, Sketchbook, etc.) khulo.\n" +
                    "• Floating 'Draw' button drag kore jekhane khushi rakho.\n" +
                    "• Button e click > gallery theke image select koro.\n" +
                    "• Screen e drag kore area select koro > 'Draw' chapo.\n" +
                    "• Drawing cholar somoy bondho korte notification e 'Stop drawing' chapo."
            textSize = 14f
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun onToggle() {
        if (OverlayService.running) {
            stopService(Intent(this, OverlayService::class.java))
        } else {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Age Overlay permission dao", Toast.LENGTH_SHORT).show()
                return
            }
            if (DrawAccessibilityService.instance == null) {
                Toast.makeText(this, "Age Accessibility service ON koro", Toast.LENGTH_SHORT).show()
                return
            }
            startForegroundService(Intent(this, OverlayService::class.java))
        }
        handler.postDelayed({ refresh() }, 400)
    }

    private fun refresh() {
        val overlay = Settings.canDrawOverlays(this)
        val acc = DrawAccessibilityService.instance != null
        status.text = "Overlay permission: ${if (overlay) "OK" else "NOT GIVEN"}\n" +
                "Accessibility service: ${if (acc) "OK" else "OFF"}"
        toggle.text = if (OverlayService.running) "TURN OFF" else "TURN ON"
    }

    private fun updateStepLabel() {
        val s = Prefs.step(this)
        stepLabel.text = "Line spacing: $s px  (choto = beshi detail, kintu beshi slow)"
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }
}
