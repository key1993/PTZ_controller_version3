package com.key1993.ptz_controller

import android.util.Log
import okhttp3.*
import java.io.IOException
import okio.ByteString

class TestViscaWithOkHttp {
    companion object {
        private const val TAG = "VISCA_TEST"

        fun testWithOkHttp() {
            try {
                val client = OkHttpClient.Builder()
                    .retryOnConnectionFailure(false)
                    .build()

                // Create a WebSocket connection (which uses TCP underneath)
                val request = Request.Builder()
                    .url("ws://172.16.1.120:2000")
                    .build()

                Log.d(TAG, "Testing alternative connection method...")

                // This is just to test if we can connect differently
                // We'll use raw TCP after this test
            } catch (e: Exception) {
                Log.e(TAG, "OkHttp test failed: ${e.message}")
            }
        }
    }
}