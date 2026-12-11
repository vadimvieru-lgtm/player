package com.musicplayer.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var exo: ExoPlayer? = null
    private var viz: Visualizer? = null
    private var vizSession = -1

    override fun onCreate() {
        super.onCreate()
        val p = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA).build(), true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exo = p
        p.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) { ensureViz(audioSessionId) }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) ensureViz(p.audioSessionId)
                try { viz?.setEnabled(isPlaying) } catch (_: Exception) {}
            }
        })
        session = MediaSession.Builder(this, p).setBitmapLoader(IconBitmapLoader(this)).build()
    }

    private fun ensureViz(id: Int) {
        if (id == C.AUDIO_SESSION_ID_UNSET || (viz != null && vizSession == id)) return
        releaseViz()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) return
        try {
            val v = Visualizer(id)
            v.setEnabled(false)
            v.setCaptureSize(Visualizer.getCaptureSizeRange()[1])
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vz: Visualizer?, w: ByteArray?, r: Int) {}
                override fun onFftDataCapture(vz: Visualizer?, fft: ByteArray?, r: Int) {
                    if (fft != null) AudioBus.feed(fft, r)
                }
            }, Visualizer.getMaxCaptureRate() / 2, false, true)
            v.setEnabled(exo?.isPlaying == true)
            viz = v; vizSession = id
        } catch (_: Exception) { viz = null; vizSession = -1 }
    }

    private fun releaseViz() {
        try { viz?.setEnabled(false); viz?.release() } catch (_: Exception) {}
        viz = null; vizSession = -1
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        releaseViz()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
