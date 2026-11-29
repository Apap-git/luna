package com.luna.hifi

import android.media.AudioManager
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        val audioPrefs = getSharedPreferences("luna_audio", MODE_PRIVATE)
        audioPrefs.edit().putInt("audio_session_id", 0).apply()
        AudioFormatInfo.clear(applicationContext)
        val audioSessionId = runCatching { audioManager.generateAudioSessionId() }.getOrDefault(0)

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        if (audioSessionId > 0) {
            player.setAudioSessionId(audioSessionId)
            audioPrefs
                .edit()
                .putInt("audio_session_id", audioSessionId)
                .apply()
            LunaEqualizer.obtain(applicationContext, audioSessionId)
        }

        player.addAnalyticsListener(LunaAudioAnalyticsListener(applicationContext))
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        mediaSession?.let { session ->
            session.player.release()
            session.release()
        }
        mediaSession = null
        LunaEqualizer.release()
        getSharedPreferences("luna_audio", MODE_PRIVATE).edit().putInt("audio_session_id", 0).apply()
        AudioFormatInfo.clear(applicationContext)
        super.onDestroy()
    }
}
