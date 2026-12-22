package dev.ziankyle.lowfreq.core.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.ziankyle.lowfreq.LowfreqApp
import dev.ziankyle.lowfreq.MainActivity
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Background & screen-off audio playback service powered by Media3.
 * Holds a network/CPU wake lock during playback, handles audio focus & headphone unplug,
 * exposes lock-screen/Bluetooth/notification controls, and lazily resolves track streams.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as LowfreqApp

        val okHttpFactory = OkHttpDataSource.Factory(app.httpClient)
            .setUserAgent(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36",
            )
        val upstreamFactory = DefaultDataSource.Factory(this, okHttpFactory)

        val resolvingFactory = ResolvingDataSource.Factory(upstreamFactory) { dataSpec: DataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme == SCHEME_LOWFREQ && uri.host == HOST_TRACK) {
                val videoId = uri.lastPathSegment
                    ?: throw IOException("Missing track id in $uri")
                val localPath = app.database.getTrack(videoId)?.localPath
                val resolved = runBlocking {
                    app.streamResolver.resolveStream(videoId = videoId, localPath = localPath)
                } ?: throw IOException("Could not resolve audio stream for $videoId")

                dataSpec.withUri(Uri.parse(resolved.url))
            } else {
                dataSpec
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        player = exoPlayer
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(sessionActivityIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = player
        if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        player = null
        super.onDestroy()
    }

    companion object {
        const val SCHEME_LOWFREQ = "lowfreq"
        const val HOST_TRACK = "track"

        fun trackUri(videoId: String): Uri = Uri.parse("$SCHEME_LOWFREQ://$HOST_TRACK/$videoId")
    }
}
