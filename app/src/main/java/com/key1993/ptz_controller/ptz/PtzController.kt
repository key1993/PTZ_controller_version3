package com.key1993.ptz_controller.ptz

interface PtzController {
    suspend fun connect()
    suspend fun disconnect()
    suspend fun panTilt(nx: Float, ny: Float, speed: Float)
    suspend fun stopPanTilt()
    suspend fun zoomIn(speed: Float = 1f)
    suspend fun zoomOut(speed: Float = 1f)
    suspend fun zoomStop()
}
