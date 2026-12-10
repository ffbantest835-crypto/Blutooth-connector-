package com.example.btmusicremote

import android.app.*
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

class BtMonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val CHANNEL_ID = "bt_monitor"
    private val CHECK_INTERVAL_MS = 60 * 1000L

    private val checkRunnable = object : Runnable {
        override fun run() {
            checkAndEnable()
            handler.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(1, buildNotification("Watching Bluetooth"))
        handler.post(checkRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() { handler.removeCallbacks(checkRunnable); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    private fun checkAndEnable() {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
        if (adapter.isEnabled) return

        val svc = BtEnableAccessibilityService.instance
        if (svc == null) {
            log("Bluetooth is off but accessibility service not connected - cannot auto-enable.")
            return
        }

        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try { startActivity(intent) } catch (e: Exception) { log("Could not open BT dialog: ${e.message}"); return }

        handler.postDelayed({
            val tapped = BtEnableAccessibilityService.instance?.tryTapAllow() ?: false
            log(if (tapped) "Bluetooth was off - tapped Allow." else "BT dialog opened but no Allow button found.")
        }, 800)
    }

    private fun log(msg: String) {
        val time = java.text.SimpleDateFormat("HH:mm:ss").format(java.util.Date())
        getSharedPreferences("btmusic", Context.MODE_PRIVATE).edit()
            .putString("last_log", "[$time] $msg").apply()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Bluetooth Monitor", NotificationManager.IMPORTANCE_MIN)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String): Notification {
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("BT Music Remote")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .build()
    }
}
