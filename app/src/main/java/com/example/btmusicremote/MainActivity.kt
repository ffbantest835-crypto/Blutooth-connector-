package com.example.btmusicremote

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var statusText: TextView

    fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    fun tv(t: String, size: Float = 14f, color: Int = Color.BLACK) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
    }
    fun btn(t: String, action: () -> Unit) = Button(this).apply { text = t; setOnClickListener { action() } }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(48), dp(24), dp(24))
        }

        root.addView(tv("BT Music Remote Setup", 22f).apply { setPadding(0, 0, 0, dp(8)) })
        root.addView(tv("4 steps, one time only:", 14f, Color.DKGRAY).apply { setPadding(0, 0, 0, dp(20)) })

        root.addView(tv("Step 1: Enable Accessibility Service", 16f).apply { setPadding(0, dp(12), 0, dp(4)) })
        root.addView(tv("Find \"BT Music Remote\" and turn it on.", 12f, Color.GRAY))
        root.addView(btn("Open Accessibility Settings") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        root.addView(tv("Step 2: Grant permissions", 16f).apply { setPadding(0, dp(20), 0, dp(4)) })
        root.addView(tv("Bluetooth + music files access.", 12f, Color.GRAY))
        root.addView(btn("Grant Permissions") { requestPerms() })

        root.addView(tv("Step 3: Allow to run in background", 16f).apply { setPadding(0, dp(20), 0, dp(4)) })
        root.addView(btn("Ignore Battery Optimization") {
            try {
                val pm = getSystemService(POWER_SERVICE) as PowerManager
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    })
                } else {
                    statusText.text = "Already ignoring battery optimization."
                }
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        })

        root.addView(tv("Step 4: Start", 16f).apply { setPadding(0, dp(20), 0, dp(4)) })
        root.addView(tv("Scans your songs, watches Bluetooth, and auto-plays on connect.", 12f, Color.GRAY))
        root.addView(btn("Start BT Music Remote") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)

            startForegroundService(Intent(this, BtMonitorService::class.java))
            startForegroundService(Intent(this, MusicPlaybackService::class.java))
            statusText.text = "Running. Connect your earbuds to test."
        })

        statusText = tv("", 13f, Color.parseColor("#2E7D32")).apply { setPadding(0, dp(20), 0, 0) }
        root.addView(statusText)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun requestPerms() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        requestPermissions(perms.toTypedArray(), 100)
    }
}
