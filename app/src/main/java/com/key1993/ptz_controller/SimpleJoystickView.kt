package com.key1993.ptz_controller

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class SimpleJoystickView @JvmOverloads constructor(
    ctx: Context, attrs: AttributeSet? = null
) : View(ctx, attrs) {

    interface Listener {
        /** nx, ny in [-1..1], +x right, +y up */
        fun onMove(nx: Float, ny: Float)
        fun onRelease()
    }

    var listener: Listener? = null
    private val center = PointF()
    private val knob = PointF()
    private var radius = 0f
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x44FFFFFF; style = Paint.Style.FILL }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAAFFFFFF.toInt(); style = Paint.Style.FILL }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        center.set(w/2f, h/2f); knob.set(center.x, center.y)
        radius = min(w, h) * 0.45f
    }

    override fun onDraw(c: Canvas) {
        c.drawCircle(center.x, center.y, radius, basePaint)
        c.drawCircle(knob.x, knob.y, radius * 0.35f, knobPaint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val dx = e.x - center.x
                val dy = e.y - center.y
                val r = hypot(dx, dy).coerceAtMost(radius)
                val ang = atan2(dy, dx)
                knob.set(center.x + r*cos(ang), center.y + r*sin(ang))
                invalidate()

                val nx = (dx / radius).coerceIn(-1f, 1f)
                val ny = -(dy / radius).coerceIn(-1f, 1f) // screen Y down → PTZ +Y up
                listener?.onMove(nx, ny)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                knob.set(center.x, center.y); invalidate()
                listener?.onRelease()
            }
        }
        return true
    }
}
