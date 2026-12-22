package dev.ziankyle.lowfreq.core.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.ziankyle.lowfreq.LowfreqApp
import dev.ziankyle.lowfreq.MainActivity
import dev.ziankyle.lowfreq.core.data.stream.InnerTubeClient
import dev.ziankyle.lowfreq.core.security.SecurityGuard
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Background & screen-off audio playback service powered by Media3 (HLS + local Progressive).
 * - Resolves `lowfreq://track/<videoId>` lazily on ExoPlayer's background loader thread to
 *   VISIONOS audio-only HLS VOD playlists (full 0%..100% seekability, zero 403 cutoff).
 * - Plays offline downloaded `.aac` / `.webm` / `.m4a` tracks directly via FileDataSource.
 * - Retries transient slow-network errors cleanly with DefaultLoadErrorHandlingPolicy.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as LowfreqApp

        val okHttpFactory = OkHttpDataSource.Factory(app.httpClient)
            .setUserAgent(InnerTubeClient.VISIONOS_UA)
        val upstreamFactory = DefaultDataSource.Factory(this, okHttpFactory)

        val resolvingFactory = ResolvingDataSource.Factory(upstreamFactory) { dataSpec: DataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme == SCHEME_LOWFREQ && uri.host == HOST_TRACK) {
                val videoId = uri.lastPathSegment
                    ?.takeIf { SecurityGuard.isValidVideoId(it) }
                    ?: throw IOException("Invalid track id in $uri")

                val localPath = app.database.getTrack(videoId)?.localPath
                val resolved = runBlocking {
                    app.streamResolver.resolveStream(videoId = videoId, localPath = localPath)
                } ?: throw IOException("Could not resolve audio stream for $videoId")

                val targetUri = Uri.parse(resolved.url)
                if (targetUri.scheme != "file" && !SecurityGuard.isAllowedRemoteUrl(resolved.url)) {
                    throw IOException("Blocked untrusted stream host")
                }

                dataSpec.buildUpon()
                    .setUri(targetUri)
                    .setHttpRequestHeaders(mapOf("User-Agent" to resolved.userAgent))
                    .build()
            } else {
                dataSpec
            }
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(resolvingFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(/* minimumLoadableRetryCount = */ 4))

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 25_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 2_000,
                /* bufferForPlaybackAfterRebufferMs = */ 3_000,
            )
            .setBackBuffer(10_000, /* retainBackBufferFromKeyframe = */ false)
            .build()

        // Native-rate matched PCM AudioSink:
        // 1. Queries device native HAL sample rate (typically 48000 Hz) and resamples cleanly via
        //    SonicAudioProcessor BEFORE AudioTrack, eliminating AudioFlinger's 44.1->48kHz mixer resampling.
        // 2. Applies a 12ms raised-cosine PCM ramp + -0.5 dB headroom to eliminate start/seek/clip pops.
        // 3. Uses a deep 1.0s-2.0s AudioTrack ring buffer to absorb OS/HAL scheduling jitter.
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val nativeSampleRate = audioManager
            ?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
            ?.toIntOrNull()
            ?.takeIf { it in 44_100..192_000 }
            ?: 48_000

        val bufferSizeProvider = DefaultAudioTrackBufferSizeProvider.Builder()
            .setMinPcmBufferDurationUs(1_000_000) // 1.0s AudioTrack PCM buffer
            .setMaxPcmBufferDurationUs(2_000_000) // 2.0s cap
            .setPcmBufferMultiplicationFactor(4)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val resampler = SonicAudioProcessor().apply {
                    setOutputSampleRateHz(nativeSampleRate)
                }
                val clickFreeRamp = ClickFreeRampAudioProcessor()
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(false)
                    .setAudioTrackBufferSizeProvider(bufferSizeProvider)
                    .setAudioProcessors(arrayOf(resampler, clickFreeRamp))
                    .build()
            }
        }.setEnableDecoderFallback(true)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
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
