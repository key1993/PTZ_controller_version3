package com.key1993.ptz_controller.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.media3.ui.PlayerView
import com.google.android.material.progressindicator.CircularProgressIndicator
import kotlin.math.max

/**
 * Small pill over the PlayerView:
 *  - Solid "LIVE" when near the live edge
 *  - Spinner + "+Xs" when catching up / buffering
 */
class LiveIndicator(private val playerView: PlayerView) {

    private val ctx: Context = playerView.context
    private val container = LinearLayout(ctx)
    private val text = TextView(ctx)
    private val spinner = CircularProgressIndicator(ctx)

    init {
        val bg = GradientDrawable().apply {
            cornerRadius = dpf(18f)                 // Float expected
            setColor(Color.parseColor("#CC000000")) // semi-transparent black
        }
        container.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPadding(dp(10), dp(6), dp(10), dp(6))
            elevation = dpf(3f)
        }

        text.apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(0, 0, dp(6), 0)
            text = "LIVE"
        }

        spinner.apply {
            isIndeterminate = true
            indicatorSize = dp(16)   // Int (px)
            trackThickness = dp(2)   // Int (px)
            isVisible = false
        }

        container.addView(spinner)
        container.addView(text)

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END
        )
        val m = dp(10)
        lp.setMargins(m, m, m, m)

        val parent: FrameLayout = playerView.overlayFrameLayout ?: playerView
        parent.addView(container, lp)
    }

    /** Update badge contents. */
    fun update(isLive: Boolean, offsetMs: Long, buffering: Boolean) {
        val showSpinner = buffering || !isLive
        spinner.isVisible = showSpinner
        text.text = if (isLive) "LIVE" else String.format("LIVE +%.1fs", max(0L, offsetMs) / 1000f)

        val color = if (isLive) Color.parseColor("#2ECC71") else Color.parseColor("#F5A623")
        text.setTextColor(color)
        spinner.setIndicatorColor(color)
    }

    fun remove() {
        val parent: FrameLayout = playerView.overlayFrameLayout ?: playerView
        parent.removeView(container)
    }

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * ctx.resources.displayMetrics.density
}
