package com.key1993.ptz_controller

import android.media.MediaCodec
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import kotlinx.coroutines.*
import java.net.*

class UdpVideoReceiver(
    private val surface: Surface,
    private val multicastAddress: String = "239.16.1.120",  // Multicast address
    private val port: Int = 9722,  // Updated port
    private val scope: CoroutineScope
) {
    private var socket: MulticastSocket? = null
    private var decoder: MediaCodec? = null
    private var receiveJob: Job? = null
    private var isRunning = false
    private var multicastGroup: InetAddress? = null

    companion object {
        private const val TAG = "UDP_VIDEO"
        private const val BUFFER_SIZE = 65536
        private const val VIDEO_WIDTH = 1920
        private const val VIDEO_HEIGHT = 1080
    }

    fun start() {
        if (isRunning) return

        isRunning = true
        receiveJob = scope.launch(Dispatchers.IO) {
            try {
                setupDecoder()
                startReceiving()
            } catch (e: Exception) {
                Log.e(TAG, "Error in video receiver: ${e.message}")
            }
        }
    }

    private fun setupDecoder() {
        try {
            // Create H.264 decoder
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, VIDEO_WIDTH, VIDEO_HEIGHT)
            decoder = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(format, surface, null, 0)
                start()
            }
            Log.d(TAG, "Video decoder initialized for ${VIDEO_WIDTH}x${VIDEO_HEIGHT}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to setup decoder: ${e.message}")
        }
    }

    private suspend fun startReceiving() {
        withContext(Dispatchers.IO) {
            try {
                // Create multicast socket
                socket = MulticastSocket(port)
                socket?.reuseAddress = true

                // Join multicast group
                multicastGroup = InetAddress.getByName(multicastAddress)
                socket?.joinGroup(multicastGroup)

                Log.d(TAG, "Joined multicast group $multicastAddress:$port")

                val buffer = ByteArray(BUFFER_SIZE)
                val packet = DatagramPacket(buffer, buffer.size)

                var nalBuffer = ByteArray(0)

                while (isRunning && isActive) {
                    try {
                        socket?.receive(packet)

                        if (packet.length > 0) {
                            // For H.264 streams, we need to handle NAL units
                            val receivedData = ByteArray(packet.length)
                            System.arraycopy(packet.data, packet.offset, receivedData, 0, packet.length)

                            // Accumulate data and look for NAL units
                            nalBuffer = nalBuffer + receivedData
                            processNalUnits(nalBuffer)
                        }
                    } catch (timeout: SocketTimeoutException) {
                        // Normal timeout, continue
                    } catch (e: Exception) {
                        if (isRunning) {
                            Log.e(TAG, "Error receiving packet: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in UDP receiver: ${e.message}")
            } finally {
                try {
                    multicastGroup?.let { socket?.leaveGroup(it) }
                    socket?.close()
                } catch (e: Exception) {
                    Log.e(TAG, "Error closing socket: ${e.message}")
                }
            }
        }
    }

    private fun processNalUnits(data: ByteArray) {
        // Look for NAL unit start codes (0x00 0x00 0x00 0x01 or 0x00 0x00 0x01)
        var i = 0
        var nalStart = -1

        while (i < data.size - 3) {
            if (data[i] == 0x00.toByte() && data[i + 1] == 0x00.toByte()) {
                if ((data[i + 2] == 0x01.toByte()) ||
                    (data[i + 2] == 0x00.toByte() && i < data.size - 4 && data[i + 3] == 0x01.toByte())) {

                    if (nalStart >= 0) {
                        // Found end of previous NAL unit
                        val nalUnit = data.sliceArray(nalStart until i)
                        processVideoData(nalUnit, nalUnit.size)
                    }

                    nalStart = i
                    i += if (data[i + 2] == 0x01.toByte()) 3 else 4
                    continue
                }
            }
            i++
        }

        // Process last NAL unit if exists
        if (nalStart >= 0 && nalStart < data.size) {
            val nalUnit = data.sliceArray(nalStart until data.size)
            processVideoData(nalUnit, nalUnit.size)
        }
    }

    private fun processVideoData(data: ByteArray, length: Int) {
        decoder?.let { codec ->
            try {
                val inputBufferIndex = codec.dequeueInputBuffer(10000)
                if (inputBufferIndex >= 0) {
                    val inputBuffer = codec.getInputBuffer(inputBufferIndex)
                    inputBuffer?.let { buffer ->
                        buffer.clear()
                        buffer.put(data, 0, length)

                        codec.queueInputBuffer(
                            inputBufferIndex,
                            0,
                            length,
                            System.nanoTime() / 1000,
                            0
                        )
                    }
                }

                val bufferInfo = MediaCodec.BufferInfo()
                var outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 0)

                while (outputBufferIndex >= 0) {
                    codec.releaseOutputBuffer(outputBufferIndex, true)
                    outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 0)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing video data: ${e.message}")
            }
        }
    }

    fun stop() {
        Log.d(TAG, "Stopping video receiver...")
        isRunning = false

        receiveJob?.cancel()
        receiveJob = null

        try {
            decoder?.stop()
            decoder?.release()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping decoder: ${e.message}")
        }
        decoder = null

        try {
            multicastGroup?.let { socket?.leaveGroup(it) }
            socket?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing socket: ${e.message}")
        }
        socket = null

        Log.d(TAG, "Video receiver stopped")
    }
}