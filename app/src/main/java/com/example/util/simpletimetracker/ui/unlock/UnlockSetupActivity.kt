package com.example.util.simpletimetracker.ui.unlock

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class UnlockSetupActivity : Activity() {

    private lateinit var permission: TextView
    private lateinit var toggle: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(32), dp(24), dp(24))
        }
        column.addView(label("Unlock screen", 28f))
        column.addView(label("Record your time each time you unlock the phone.", 15f, 0xB3FFFFFF.toInt()))

        permission = button {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
            )
        }
        toggle = button {
            if (!Settings.canDrawOverlays(this)) {
                permission.performClick()
            } else {
                UnlockPrefs.setEnabled(this, !UnlockPrefs.isEnabled(this))
                update()
            }
        }
        val preview = button { startActivity(Intent(this, UnlockActivity::class.java)) }
        preview.text = "3.  Preview the screen"
        val battery = button {
            runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        battery.text = "If it stops working: battery settings"
        listOf(permission, toggle, preview, battery).forEach { view ->
            column.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        }

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111433"))
            addView(column)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        UnlockPrefs.start(this)
        update()
    }

    private fun update() {
        val allowed = Settings.canDrawOverlays(this)
        permission.text = if (allowed) "1.  Display over other apps: allowed ✓" else "1.  Allow “Display over other apps”"
        val on = allowed && UnlockPrefs.isEnabled(this)
        toggle.text = if (on) "2.  Unlock screen is ON ✓  (tap to turn off)" else "2.  Turn ON"
        toggle.background = rounded(Color.parseColor(if (on) "#2E7D5B" else "#5B5FEF"), 16)
    }

    private fun label(value: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        setPadding(0, 0, 0, dp(8))
    }

    private fun button(onClick: (View) -> Unit) = TextView(this).apply {
        textSize = 16f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = rounded(Color.parseColor("#262B5C"), 16)
        setOnClickListener(onClick)
    }
}
