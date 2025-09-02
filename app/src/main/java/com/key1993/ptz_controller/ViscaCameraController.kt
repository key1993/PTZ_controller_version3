package com.key1993.ptz_controller

import android.util.Log
import kotlinx.coroutines.*
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentLinkedQueue

class ViscaCameraController(private val ipAddress: String, private val port: Int) {

    companion object {
        private const val TAG = "ViscaController"
    }

    private var socket: Socket? = null
    private var outputStream: OutputStream? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val commandQueue = ConcurrentLinkedQueue<ByteArray>()
    private var isConnected = false

    var onConnectionStateChanged: ((Boolean) -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    fun connect() {
        scope.launch {
            try {
                Log.d(TAG, "Attempting to connect to $ipAddress:$port")
                println("VISCA: Attempting to connect to $ipAddress:$port")

                val newSocket = Socket()
                newSocket.soTimeout = 5000  // 5 second timeout
                newSocket.connect(InetSocketAddress(ipAddress, port), 5000)

                socket = newSocket
                outputStream = newSocket.getOutputStream()
                isConnected = true

                Log.d(TAG, "Connected successfully to $ipAddress:$port")
                println("VISCA: Connected successfully")

                withContext(Dispatchers.Main) {
                    onConnectionStateChanged?.invoke(true)
                }

                // Start processing command queue
                processCommandQueue()

            } catch (e: Exception) {
                isConnected = false
                val errorMsg = "VISCA connection failed to $ipAddress:$port - ${e.message}"
                Log.e(TAG, errorMsg, e)
                println("VISCA ERROR: $errorMsg")
                e.printStackTrace()

                withContext(Dispatchers.Main) {
                    onConnectionStateChanged?.invoke(false)
                    onError?.invoke(errorMsg)
                }
            }
        }
    }

    private suspend fun processCommandQueue() {
        while (isConnected) {
            try {
                val command = commandQueue.poll()
                if (command != null) {
                    Log.d(TAG, "Sending command: ${command.joinToString(" ") { "%02X".format(it) }}")
                    outputStream?.write(command)
                    outputStream?.flush()
                }
                delay(10) // Small delay between commands
            } catch (e: Exception) {
                Log.e(TAG, "Error processing command: ${e.message}", e)
                isConnected = false
                withContext(Dispatchers.Main) {
                    onConnectionStateChanged?.invoke(false)
                    onError?.invoke("Connection lost: ${e.message}")
                }
            }
        }
    }

    fun disconnect() {
        isConnected = false
        scope.launch {
            try {
                outputStream?.close()
                socket?.close()
                Log.d(TAG, "Disconnected from $ipAddress:$port")
            } catch (e: Exception) {
                Log.e(TAG, "Error during disconnect: ${e.message}", e)
            }
            withContext(Dispatchers.Main) {
                onConnectionStateChanged?.invoke(false)
            }
        }
        scope.cancel()
    }

    private fun sendCommand(command: ByteArray) {
        if (isConnected) {
            commandQueue.offer(command)
            Log.d(TAG, "Command queued: ${command.joinToString(" ") { "%02X".format(it) }}")
        } else {
            Log.w(TAG, "Cannot send command - not connected")
        }
    }

    fun panTilt(panSpeed: Int, tiltSpeed: Int) {
        // VISCA Pan/Tilt command: 81 01 06 01 VV WW PP TT FF
        // VV WW = Pan speed (00 00 to 18 18)
        // PP TT = Tilt speed (00 00 to 14 14)
        val panSpeedClamped = panSpeed.coerceIn(-24, 24)
        val tiltSpeedClamped = tiltSpeed.coerceIn(-20, 20)

        val panByte = if (panSpeedClamped >= 0) panSpeedClamped.toByte() else (256 + panSpeedClamped).toByte()
        val tiltByte = if (tiltSpeedClamped >= 0) tiltSpeedClamped.toByte() else (256 + tiltSpeedClamped).toByte()

        val command = byteArrayOf(
            0x81.toByte(), 0x01, 0x06, 0x01,
            panByte, panByte,
            tiltByte, tiltByte,
            0xFF.toByte()
        )

        sendCommand(command)
    }

    fun stopPanTilt() {
        // VISCA Stop command: 81 01 06 01 00 00 03 03 FF
        val command = byteArrayOf(
            0x81.toByte(), 0x01, 0x06, 0x01,
            0x00, 0x00, 0x03, 0x03,
            0xFF.toByte()
        )
        sendCommand(command)
    }

    fun zoomIn(speed: Int = 2) {
        // VISCA Zoom Tele command: 81 01 04 07 2p FF (p = speed 0-7)
        val zoomSpeed = speed.coerceIn(0, 7).toByte()
        val command = byteArrayOf(
            0x81.toByte(), 0x01, 0x04, 0x07,
            (0x20 or zoomSpeed.toInt()).toByte(),
            0xFF.toByte()
        )
        sendCommand(command)
    }

    fun zoomOut(speed: Int = 2) {
        // VISCA Zoom Wide command: 81 01 04 07 3p FF (p = speed 0-7)
        val zoomSpeed = speed.coerceIn(0, 7).toByte()
        val command = byteArrayOf(
            0x81.toByte(), 0x01, 0x04, 0x07,
            (0x30 or zoomSpeed.toInt()).toByte(),
            0xFF.toByte()
        )
        sendCommand(command)
    }

    fun zoomStop() {
        // VISCA Zoom Stop command: 81 01 04 07 00 FF
        val command = byteArrayOf(
            0x81.toByte(), 0x01, 0x04, 0x07,
            0x00,
            0xFF.toByte()
        )
        sendCommand(command)
    }
}