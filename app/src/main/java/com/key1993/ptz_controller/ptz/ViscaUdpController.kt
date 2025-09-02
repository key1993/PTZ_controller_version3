package com.key1993.ptz_controller.ptz

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs
import kotlin.math.roundToInt

class ViscaUdpController(
    private val host: String,
    private val port: Int = 52381,
    private val invertPan: Boolean = false,
    private val invertTilt: Boolean = false
) : PtzController {

    private var socket: DatagramSocket? = null
    private lateinit var addr: InetAddress

    override suspend fun connect() = withContext(Dispatchers.IO) {
        addr = InetAddress.getByName(host)
        socket = DatagramSocket().apply { soTimeout = 500 }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        socket?.close(); socket = null
    }

    override suspend fun panTilt(nx: Float, ny: Float, speed: Float) = withContext(Dispatchers.IO) {
        val sp = (0x01 + (0x18 - 1) * speed.coerceIn(0f,1f)).roundToInt().coerceIn(0x01, 0x18)
        val x = nx * (if (invertPan) -1 else 1)
        val y = ny * (if (invertTilt) -1 else 1)
        val panDir  = when { x >  0.05f -> 0x02; x < -0.05f -> 0x01; else -> 0x03 }
        val tiltDir = when { y >  0.05f -> 0x01; y < -0.05f -> 0x02; else -> 0x03 }
        val panSp  = if (abs(x) < 0.05f) 0x01 else sp
        val tiltSp = if (abs(y) < 0.05f) 0x01 else sp

        // VISCA pan/tilt drive: 81 01 06 01 VV WW XX YY FF
        send(byteArrayOf(0x81.toByte(),0x01,0x06,0x01,panSp.toByte(),tiltSp.toByte(),panDir.toByte(),tiltDir.toByte(),0xFF.toByte()))
    }

    override suspend fun stopPanTilt() = withContext(Dispatchers.IO) {
        send(byteArrayOf(0x81.toByte(),0x01,0x06,0x01,0x01,0x01,0x03,0x03,0xFF.toByte()))
    }

    override suspend fun zoomIn(speed: Float) = withContext(Dispatchers.IO) {
        val p = (7 * speed.coerceIn(0f,1f)).roundToInt().coerceIn(0,7)
        send(byteArrayOf(0x81.toByte(),0x01,0x04,0x07,(0x20 or p).toByte(),0xFF.toByte()))
    }

    override suspend fun zoomOut(speed: Float) = withContext(Dispatchers.IO) {
        val p = (7 * speed.coerceIn(0f,1f)).roundToInt().coerceIn(0,7)
        send(byteArrayOf(0x81.toByte(),0x01,0x04,0x07,(0x30 or p).toByte(),0xFF.toByte()))
    }

    override suspend fun zoomStop() = withContext(Dispatchers.IO) {
        send(byteArrayOf(0x81.toByte(),0x01,0x04,0x07,0x00,0xFF.toByte()))
    }

    private fun send(bytes: ByteArray) {
        val s = socket ?: return
        s.send(DatagramPacket(bytes, bytes.size, addr, port))
    }
}
