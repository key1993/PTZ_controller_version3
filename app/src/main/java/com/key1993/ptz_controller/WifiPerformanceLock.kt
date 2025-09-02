package com.key1993.ptz_controller

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log

class WifiPerformanceLock(context: Context) {
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private var lock: WifiManager.WifiLock? = null

    fun acquire() {
        try {
            if (lock?.isHeld == true) return

            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Prefer the lower-latency radio mode when supported (Android 10+).
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }

            lock = wifi.createWifiLock(mode, "ptz_wifi_performance").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (t: Throwable) {
            Log.w("WifiPerformanceLock", "Failed to acquire Wi-Fi lock: ${t.message}")
        }
    }

    fun release() {
        try { lock?.let { if (it.isHeld) it.release() } }
        catch (t: Throwable) { Log.w("WifiPerformanceLock", "Failed to release Wi-Fi lock: ${t.message}") }
        finally { lock = null }
    }
}
