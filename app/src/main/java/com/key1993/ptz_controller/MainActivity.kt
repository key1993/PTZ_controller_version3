package com.key1993.ptz_controller

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.MenuItem
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.key1993.ptz_controller.onvif.OnvifClient
import com.key1993.ptz_controller.onvif.OnvifConfig
import com.key1993.ptz_controller.ptz.PtzController
import com.key1993.ptz_controller.ui.LiveIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

class MainActivity : AppCompatActivity() {

    // UI
    private lateinit var playerView: PlayerView
    private lateinit var urlInput: EditText
    private lateinit var playButton: MaterialButton
    private lateinit var joystick: SimpleJoystickView
    private lateinit var zoomInBtn: MaterialButton
    private lateinit var zoomOutBtn: MaterialButton
    private lateinit var zoomStopBtn: MaterialButton

    // Helpers
    private lateinit var multicastHelper: MulticastHelper
    private lateinit var wifiPerf: WifiPerformanceLock

    // Player & jobs
    private var player: ExoPlayer? = null
    private var startupTurboJob: Job? = null
    private var steadyChaseJob: Job? = null
    private var startupGateJob: Job? = null
    private var liveIndicatorJob: Job? = null
    private var desiredBacklogMs: Long = 150
    private var isBuffering = false
    private var lastSeekLiveAtMs = 0L

    // LIVE badge
    private var liveIndicator: LiveIndicator? = null

    // PTZ
    private var ptz: PtzController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        multicastHelper = MulticastHelper(this)
        wifiPerf = WifiPerformanceLock(this)

        findViewById<MaterialToolbar>(R.id.toolbar).setOnMenuItemClickListener(::onToolbarMenu)
        playerView = findViewById(R.id.playerView)
        urlInput = findViewById(R.id.urlInput)
        playButton = findViewById(R.id.playButton)
        joystick = findViewById(R.id.joystick)
        zoomInBtn = findViewById(R.id.zoomInBtn)
        zoomOutBtn = findViewById(R.id.zoomOutBtn)
        zoomStopBtn = findViewById(R.id.zoomStopBtn)

        playerView.resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
        playButton.setOnClickListener { startPlayback() }

        // PTZ joystick + zoom
        joystick.listener = object : SimpleJoystickView.Listener {
            private var lastSent = 0L
            override fun onMove(nx: Float, ny: Float) {
                val now = System.currentTimeMillis()
                if (now - lastSent >= 60) {
                    lastSent = now
                    lifecycleScope.launch {
                        ensurePtzConnected()
                        val speed = (abs(nx) + abs(ny)).coerceIn(0f, 1f)
                        ptz?.panTilt(nx, ny, speed)
                    }
                }
            }
            override fun onRelease() {
                lifecycleScope.launch { ensurePtzConnected(); ptz?.stopPanTilt() }
            }
        }
        zoomInBtn.setOnClickListener { lifecycleScope.launch { ensurePtzConnected(); ptz?.zoomIn(1f) } }
        zoomOutBtn.setOnClickListener { lifecycleScope.launch { ensurePtzConnected(); ptz?.zoomOut(1f) } }
        zoomStopBtn.setOnClickListener { lifecycleScope.launch { ensurePtzConnected(); ptz?.zoomStop() } }
    }

    // ─────────────────────────────────────────────────────────────────────────────

    private fun buildPlayer(): ExoPlayer {
        val cfg = PlaybackConfig.fromPrefs(this)

        val renderersFactory = DefaultRenderersFactory(this)
            .setAllowedVideoJoiningTimeMs(0)

        val loadControl = DefaultLoadControl.Builder()
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBufferDurationsMs(
                cfg.minBufferMs,
                cfg.maxBufferMs,
                cfg.bufferForPlaybackMs,
                cfg.bufferForPlaybackAfterRebufferMs
            )
            .setBackBuffer(0, false)
            .build()

        return ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setLoadControl(loadControl)
            .build().apply {
                playerView.player = this
                setForegroundMode(true)

                addListener(object : Player.Listener {
                    private var lastState = Player.STATE_IDLE
                    private var bufferingStart = 0L

                    override fun onPlaybackStateChanged(state: Int) {
                        isBuffering = (state == Player.STATE_BUFFERING)

                        if (state == Player.STATE_BUFFERING && lastState == Player.STATE_READY) {
                            bufferingStart = SystemClock.elapsedRealtime()
                        }
                        if (state == Player.STATE_READY && lastState == Player.STATE_BUFFERING) {
                            val stallMs = SystemClock.elapsedRealtime() - bufferingStart
                            if (stallMs > 2500) seekToLiveGuarded()
                        }
                        lastState = state
                    }
                })
            }
    }

    private fun startPlayback() {
        val raw = urlInput.text?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) return

        try {
            val uri = normalizeUri(raw)

            // Network hints
            try {
                if (uri.scheme == "udp" || uri.scheme == "rtsp") wifiPerf.acquire() else wifiPerf.release()
            } catch (_: Throwable) {}
            if (uri.scheme == "udp") multicastHelper.acquireIfMulticast(uri.host) else multicastHelper.release()

            if (player == null) player = buildPlayer() else {
                stopStartupTurbo()
                stopSteadyChase()
                stopStartupGate()
                stopLiveIndicatorLoop()
                player!!.stop(); player!!.clearMediaItems()
            }

            val cfg = PlaybackConfig.fromPrefs(this)
            desiredBacklogMs = if (cfg.targetLiveOffsetMs == 0) 150L else cfg.targetLiveOffsetMs.toLong()
            lastSeekLiveAtMs = 0

            val mediaSource = MediaSourceUtil.build(this, uri, cfg.forceRtspTcp, cfg.targetLiveOffsetMs)
            player!!.setMediaSource(mediaSource)
            player!!.prepare()
            player!!.seekToDefaultPosition()

            // Optional: force an IDR via ONVIF
            maybeForceKeyframeOnStart()

            // LIVE badge
            if (liveIndicator == null) liveIndicator = LiveIndicator(playerView)
            startLiveIndicatorLoop()

            // Start-only-when-live gate (uses prefs; defaults to enabled @ 500ms)
            val prefs = PreferenceManager.getDefaultSharedPreferences(this)
            val gateEnabled = prefs.getBoolean("pref_start_when_live", true)
            val liveThresholdMs = prefs.getString("pref_start_live_threshold_ms", "500")?.toLongOrNull() ?: 500L
            if (gateEnabled) {
                startWhenLiveGate(liveThresholdMs)   // holds play until near live
            } else {
                player!!.playWhenReady = true
            }

            // Fast catch-up for first ~10s, then steady chaser
            startStartupTurbo()
            startSteadyChase()

        } catch (t: Throwable) {
            Toast.makeText(this, "Play failed: ${t.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ── Start-when-live gate ─────────────────────────────────────────────────────

    private fun startWhenLiveGate(thresholdMs: Long, maxWaitMs: Long = 12_000L) {
        val p = player ?: return
        p.playWhenReady = false
        startupGateJob?.cancel()
        startupGateJob = lifecycleScope.launch {
            val t0 = SystemClock.elapsedRealtime()
            var lastSeek = 0L
            while (true) {
                val off = currentLiveOffsetMs()
                val ready = (p.playbackState == Player.STATE_READY)

                if (off > thresholdMs + 800 && SystemClock.elapsedRealtime() - lastSeek > 900) {
                    lastSeek = SystemClock.elapsedRealtime()
                    seekToLiveGuarded()
                }

                if (ready && off <= thresholdMs) break
                if (SystemClock.elapsedRealtime() - t0 > maxWaitMs) break
                delay(150)
            }
            p.playWhenReady = true
            startupGateJob = null
        }
    }

    private fun stopStartupGate() {
        startupGateJob?.cancel()
        startupGateJob = null
    }

    // ── Live indicator ───────────────────────────────────────────────────────────

    private fun currentLiveOffsetMs(): Long {
        val p = player ?: return Long.MAX_VALUE
        val live = p.currentLiveOffset
        return if (live != C.TIME_UNSET) live else (p.bufferedPosition - p.currentPosition).coerceAtLeast(0L)
    }

    private fun startLiveIndicatorLoop() {
        liveIndicatorJob?.cancel()
        liveIndicatorJob = lifecycleScope.launch {
            while (true) {
                val offset = currentLiveOffsetMs()
                val atLive = (offset <= 600L) && (player?.playbackState == Player.STATE_READY)
                liveIndicator?.update(atLive, offset, isBuffering)
                delay(250)
            }
        }
    }

    private fun stopLiveIndicatorLoop() {
        liveIndicatorJob?.cancel()
        liveIndicatorJob = null
        liveIndicator?.remove()
        liveIndicator = null
    }

    // ── Turbo start + steady chaser ──────────────────────────────────────────────

    /** Startup turbo: ~10s of aggressive catch-up (1.1×–1.5×) + guarded seeks to live. */
    private fun startStartupTurbo() {
        stopStartupTurbo()
        startupTurboJob = lifecycleScope.launch {
            val p = player ?: return@launch
            val start = SystemClock.elapsedRealtime()
            var lastGuardedSeek = 0L
            while (SystemClock.elapsedRealtime() - start < 10_000) {
                val off = currentLiveOffsetMs()
                val desiredWindow = 7000f
                val extra = (off / desiredWindow).coerceIn(0.10f, 0.50f)
                val speed = (1f + extra).coerceAtMost(1.50f)
                p.setPlaybackParameters(PlaybackParameters(speed))

                if (off > 1500 && SystemClock.elapsedRealtime() - lastGuardedSeek > 900) {
                    lastGuardedSeek = SystemClock.elapsedRealtime()
                    seekToLiveGuarded()
                }

                if (off <= 600) break
                delay(180)
            }
            p.setPlaybackParameters(PlaybackParameters(1.0f))
        }
    }

    private fun stopStartupTurbo() {
        startupTurboJob?.cancel()
        startupTurboJob = null
    }

    /** After turbo, keep us near live with gentle adjustments. */
    private fun startSteadyChase() {
        stopSteadyChase()
        steadyChaseJob = lifecycleScope.launch {
            val p = player ?: return@launch
            var aggressiveUntilStable = true
            while (true) {
                val off = currentLiveOffsetMs()
                val desired = desiredBacklogMs.coerceIn(120L, 1000L)
                val speed = when {
                    off > desired + 800 -> 1.15f
                    off > desired + 150 || aggressiveUntilStable -> 1.06f
                    else -> 1.0f
                }
                p.setPlaybackParameters(PlaybackParameters(speed))
                if (speed == 1.0f) aggressiveUntilStable = false
                if (off < desired - 120) desiredBacklogMs = max(120L, desiredBacklogMs - 40)
                delay(220)
            }
        }
    }

    private fun stopSteadyChase() {
        steadyChaseJob?.cancel()
        steadyChaseJob = null
        player?.setPlaybackParameters(PlaybackParameters(1.0f))
    }

    /** Cheap jump to live, guarded so we never spam or flicker. */
    private fun seekToLiveGuarded() {
        val p = player ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastSeekLiveAtMs < 900) return
        lastSeekLiveAtMs = now
        try {
            p.seekToDefaultPosition()
            p.playWhenReady = true
        } catch (_: Throwable) {}
    }

    // ── ONVIF force keyframe ─────────────────────────────────────────────────────

    private fun maybeForceKeyframeOnStart() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        if (!prefs.getBoolean("pref_onvif_force_iframe", false)) return

        val url = prefs.getString("pref_onvif_device_url", "")!!.trim()
        val user = prefs.getString("pref_onvif_user", "")!!.trim()
        val pass = prefs.getString("pref_onvif_pass", "")!!.trim()
        val idx = prefs.getString("pref_onvif_profile_index", "0")!!.toIntOrNull() ?: 0
        if (url.isEmpty() || user.isEmpty()) return

        lifecycleScope.launch(Dispatchers.IO) {
            val ok = OnvifClient(OnvifConfig(url, user, pass, idx)).forceKeyframe()
            if (ok) launch(Dispatchers.Main) { seekToLiveGuarded() }
        }
    }

    // ── Utilities / lifecycle ────────────────────────────────────────────────────

    private fun normalizeUri(raw: String): Uri {
        var s = raw
        if (s.matches(Regex("^\\d{2,5}\$"))) s = "udp://@:${s}"
        if (!s.contains("://")) s = "rtsp://$s"
        if (s.startsWith("udp://") && !s.startsWith("udp://@")) s = s.replaceFirst("udp://", "udp://@")
        return Uri.parse(s)
    }

    private fun onToolbarMenu(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_settings -> { startActivity(Intent(this, SettingsActivity::class.java)); true }
            else -> false
        }
    }

    private suspend fun ensurePtzConnected() {
        if (ptz != null) return
        ptz = PtzManager(this).build()
        repeat(3) {
            try { withContext(Dispatchers.IO) { ptz?.connect() }; return }
            catch (_: Exception) { delay(300) }
        }
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopStartupTurbo()
        stopSteadyChase()
        stopStartupGate()
        stopLiveIndicatorLoop()
        player?.release(); player = null
        multicastHelper.release()
        wifiPerf.release()
        lifecycleScope.launch { withContext(Dispatchers.IO) { runCatching { ptz?.disconnect() } } }
    }
}
