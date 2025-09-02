// app/src/main/java/com/key1993/ptz_controller/ui/AppSettings.kt
package com.key1993.ptz_controller.ui

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class FeedConfig(
    val url: String,
    val hasPtz: Boolean,
    val ptzProtocol: String? = null, // "visca_tcp" | "visca_udp"
    val ptzHost: String? = null,
    val ptzPort: Int? = null
)
data class AppConfig(
    val feedCount: Int,
    val feeds: List<FeedConfig>
)

object AppSettings {
    private const val KEY = "app_config_json"

    fun save(ctx: Context, cfg: AppConfig) {
        val feeds = JSONArray().apply {
            cfg.feeds.forEach {
                put(JSONObject().apply {
                    put("url", it.url)
                    put("hasPtz", it.hasPtz)
                    put("ptzProtocol", it.ptzProtocol)
                    put("ptzHost", it.ptzHost)
                    put("ptzPort", it.ptzPort)
                })
            }
        }
        val obj = JSONObject().apply {
            put("feedCount", cfg.feedCount)
            put("feeds", feeds)
        }
        prefs(ctx).edit().putString(KEY, obj.toString()).apply()
    }

    fun load(ctx: Context): AppConfig? {
        val s = prefs(ctx).getString(KEY, null) ?: return null
        return runCatching {
            val o = JSONObject(s)
            val arr = o.getJSONArray("feeds")
            val list = mutableListOf<FeedConfig>()
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                list += FeedConfig(
                    url = it.getString("url"),
                    hasPtz = it.optBoolean("hasPtz", false),
                    ptzProtocol = it.optString("ptzProtocol", null),
                    ptzHost = it.optString("ptzHost", null),
                    ptzPort = it.optInt("ptzPort", 0).let { p -> if (p == 0) null else p }
                )
            }
            AppConfig(o.getInt("feedCount"), list)
        }.getOrNull()
    }

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("ptz_settings", Context.MODE_PRIVATE)
}
