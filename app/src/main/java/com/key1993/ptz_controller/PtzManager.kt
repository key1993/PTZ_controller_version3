package com.key1993.ptz_controller

import android.content.Context
import androidx.preference.PreferenceManager
import com.key1993.ptz_controller.ptz.PtzController
import com.key1993.ptz_controller.ptz.ViscaTcpController
import com.key1993.ptz_controller.ptz.ViscaUdpController


class PtzManager(private val ctx: Context) {
    fun build(): PtzController {
        val p = PreferenceManager.getDefaultSharedPreferences(ctx)
        val host = p.getString("pref_cam_host", "192.168.1.100")!!
        val port = p.getString("pref_cam_port", "52381")!!.toIntOrNull() ?: 52381
        val invertPan = p.getBoolean("pref_invert_pan", false)
        val invertTilt = p.getBoolean("pref_invert_tilt", false)
        return when (p.getString("pref_ptz_protocol", "visca_udp")) {
            "visca_tcp" -> ViscaTcpController(host, port, invertPan, invertTilt)
            else        -> ViscaUdpController(host, port, invertPan, invertTilt)
        }
    }
}
