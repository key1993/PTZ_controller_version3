package com.key1993.ptz_controller

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import java.net.InetAddress

class MulticastHelper(context: Context) {
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private var lock: WifiManager.MulticastLock? = null

    fun acquireIfMulticast(host: String?) {
        runCatching {
            val addr = host?.let { InetAddress.getByName(it) } ?: return
            if (addr.isMulticastAddress && lock == null) {
                lock = wifi.createMulticastLock("ptz_multicast_lock").apply {
                    setReferenceCounted(true); acquire()
                }
                Log.i("MulticastHelper", "Acquired Wi-Fi multicast lock for $host")
            }
        }
    }

    fun release() {
        runCatching { lock?.let { if (it.isHeld) it.release() } }
        lock = null
    }
}
