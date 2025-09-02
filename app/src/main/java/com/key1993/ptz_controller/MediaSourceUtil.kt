package com.key1993.ptz_controller

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaItem.LiveConfiguration
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.UdpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory

object MediaSourceUtil {

    private fun httpFactory(context: Context): DataSource.Factory =
        DefaultDataSource.Factory(context, DefaultHttpDataSource.Factory())

    private fun udpFactory(): DataSource.Factory =
        DataSource.Factory { UdpDataSource() }

    private fun liveItem(uri: Uri, targetOffsetMs: Int): MediaItem =
        MediaItem.Builder()
            .setUri(uri)
            .setLiveConfiguration(
                LiveConfiguration.Builder()
                    .setTargetOffsetMs(targetOffsetMs.toLong())
                    .setMinPlaybackSpeed(0.97f)
                    .setMaxPlaybackSpeed(1.25f)  // allow fast catch-up at start
                    .build()
            )
            .build()

    fun build(context: Context, uri: Uri, forceRtspTcp: Boolean, targetLiveOffsetMs: Int): MediaSource {
        val scheme = uri.scheme?.lowercase()
        val item = liveItem(uri, targetLiveOffsetMs)

        return when {
            scheme == "rtsp" ->
                RtspMediaSource.Factory().setForceUseRtpTcp(forceRtspTcp).createMediaSource(item)
            scheme == "udp" ->
                ProgressiveMediaSource.Factory(udpFactory(), DefaultExtractorsFactory()).createMediaSource(item)
            uri.toString().endsWith(".m3u8", true) ->
                HlsMediaSource.Factory(httpFactory(context)).createMediaSource(item)
            uri.toString().endsWith(".mpd", true) ->
                DashMediaSource.Factory(httpFactory(context)).createMediaSource(item)
            else ->
                ProgressiveMediaSource.Factory(httpFactory(context)).createMediaSource(item)
        }
    }
}
