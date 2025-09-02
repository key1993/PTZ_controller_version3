package com.key1993.ptz_controller

import android.content.Context
import androidx.preference.PreferenceManager

data class PlaybackConfig(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val forceRtspTcp: Boolean,
    val targetLiveOffsetMs: Int
) {
    companion object {
        fun fromPrefs(context: Context): PlaybackConfig {
            val p = PreferenceManager.getDefaultSharedPreferences(context)
            val noLatency = p.getBoolean("pref_no_latency", false)
            val customMs = p.getString("pref_latency_ms", "300")!!.toIntOrNull()?.coerceAtLeast(0) ?: 300
            val forceTcp = p.getString("pref_rtsp_transport", "udp") == "tcp"

            return if (noLatency) {
                // Ultra-low but not suicidal: this avoids constant underruns on Wi-Fi.
                PlaybackConfig(
                    minBufferMs = 80,
                    maxBufferMs = 220,
                    bufferForPlaybackMs = 0,
                    bufferForPlaybackAfterRebufferMs = 80,
                    forceRtspTcp = forceTcp,
                    targetLiveOffsetMs = 0
                )
            } else {
                val min = customMs.coerceAtLeast(120)
                val max = (customMs * 1.3f).toInt().coerceAtLeast(min + 50)
                PlaybackConfig(
                    minBufferMs = min,
                    maxBufferMs = max,
                    bufferForPlaybackMs = 0,
                    bufferForPlaybackAfterRebufferMs = (customMs * 0.25f).toInt().coerceAtLeast(60),
                    forceRtspTcp = forceTcp,
                    targetLiveOffsetMs = customMs
                )
            }
        }
    }
}
