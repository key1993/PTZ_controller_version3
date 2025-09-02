package com.key1993.ptz_controller.ptz

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs
import kotlin.math.roundToInt

class ViscaTcpController(
    private val host: String,
    private val port: Int = 52381,
    private val invertPan: Boolean = false,
    private val invertTilt: Boolean = false
) : PtzController {

    private var sock: Socket? = null

    override suspend fun connect() = withContext(Dispatchers.IO) {
        sock = Socket().apply { connect(InetSocketAddress(host, port), 1000) }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        runCatching { sock?.close() }; sock = null
    }

    override suspend fun panTilt(nx: Float, ny: Float, speed: Float) = withContext(Dispatchers.IO) {
        val sp = (0x01 + (0x18 - 1) * speed.coerceIn(0f,1f)).roundToInt().coerceIn(0x01, 0x18)
        val x = nx * (if (invertPan) -1 else 1)
        val y = ny * (if (invertTilt) -1 else 1)
        val panDir  = when { x >  0.05f -> 0x02; x < -0.05f -> 0x01; else -> 0x03 }
        val tiltDir = when { y >  0.05f -> 0x01; y < -0.05f -> 0x02; else -> 0x03 }
        val panSp  = if (abs(x) < 0.05f) 0x01 else sp
        val tiltSp = if (abs(y) < 0.05f) 0x01 else sp

        // VISCA pan/tilt drive
        write(byteArrayOf(0x81.toByte(),0x01,0x06,0x01,panSp.toByte(),tiltSp.toByte(),panDir.toByte(),tiltDir.toByte(),0xFF.toByte()))
    }

    override suspend fun stopPanTilt() = withContext(Dispatchers.IO) {
        write(byteArrayOf(0x81.toByte(),0x01,0x06,0x01,0x01,0x01,0x03,0x03,0xFF.toByte()))
    }

    override suspend fun zoomIn(speed: Float) = withContext(Dispatchers.IO) {
        val p = (7 * speed.coerceIn(0f,1f)).roundToInt().coerceIn(0,7)
        write(byteArrayOf(0x81.toByte(),0x01,0x04,0x07,(0x20 or p).toByte(),0xFF.toByte()))
    }

    override suspend fun zoomOut(speed: Float) = withContext(Dispatchers.IO) {
        val p = (7 * speed.coerceIn(0f,1f)).roundToInt().coerceIn(0,7)
        write(byteArrayOf(0x81.toByte(),0x01,0x04,0x07,(0x30 or p).toByte(),0xFF.toByte()))
    }

    override suspend fun zoomStop() = withContext(Dispatchers.IO) {
        write(byteArrayOf(0x81.toByte(),0x01,0x04,0x07,0x00,0xFF.toByte()))
    }

    private fun write(bytes: ByteArray) {
        val s = sock ?: return
        s.getOutputStream().write(bytes)
        s.getOutputStream().flush()
    }
}
