package tv.omatv

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView

/**
 * Spielt einen Sender ab. Fällt eine Adresse aus (Fehler, kein Start nach 20 s,
 * Hänger über 10 s), kommt automatisch die nächste. Sind alle durch: onAllSourcesFailed.
 */
@OptIn(UnstableApi::class)
class PlayerController(private val context: Context, private val listener: Listener) {
    interface Listener {
        fun onLoading(channel: Channel)
        fun onPlaying(channel: Channel)
        fun onAllSourcesFailed(channel: Channel)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    var channel: Channel? = null
        private set
    private var sources: List<StreamSource> = emptyList()
    var sourceIndex = 0
        private set
    private var forceHls = false
    private var wasReady = false
    val isPlaying: Boolean get() = wasReady && player?.playbackState == Player.STATE_READY

    private val watchdog = Runnable { fail("timeout") }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            val ch = channel ?: return
            when (state) {
                Player.STATE_READY -> {
                    handler.removeCallbacks(watchdog)
                    if (!wasReady) Log.i(TAG, "READY id=${ch.id} src=$sourceIndex")
                    wasReady = true
                    listener.onPlaying(ch)
                }
                Player.STATE_BUFFERING -> if (wasReady) {
                    handler.removeCallbacks(watchdog)
                    handler.postDelayed(watchdog, STALL_TIMEOUT_MS)
                }
                Player.STATE_ENDED -> fail("ended")
                else -> Unit
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0) Log.i(TAG, "VIDEO id=${channel?.id} ${videoSize.width}x${videoSize.height}")
        }

        override fun onPlayerError(error: PlaybackException) {
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                player?.run { seekToDefaultPosition(); prepare() }
                return
            }
            val parse = error.errorCode in PARSE_ERRORS
            fail("${error.errorCodeName}${error.cause?.let { " ($it)" } ?: ""}", parse)
        }
    }

    fun attach(view: PlayerView) {
        if (player != null) return
        val tracks = DefaultTrackSelector(context).apply {
            setParameters(buildUponParameters().setMaxVideoSize(1920, 1080))
        }
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 30_000, 1_500, 3_000)
            .setTargetBufferBytes(16 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        player = ExoPlayer.Builder(context)
            .setTrackSelector(tracks)
            .setLoadControl(load)
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                    true,
                )
                addListener(playerListener)
            }
        view.player = player
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        wasReady = false
    }

    /** extraFirst: nur zum Testen, eine absichtlich kaputte Adresse vorneweg. */
    fun play(ch: Channel, extraFirst: StreamSource? = null) {
        channel = ch
        sources = listOfNotNull(extraFirst) + ch.streams
        sourceIndex = 0
        forceHls = false
        open()
    }

    fun stop() {
        handler.removeCallbacks(watchdog)
        player?.stop()
        wasReady = false
    }

    private fun open() {
        val p = player ?: return
        val ch = channel ?: return
        val src = sources.getOrNull(sourceIndex) ?: return
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, START_TIMEOUT_MS)
        wasReady = false
        Log.i(TAG, "PLAY id=${ch.id} src=$sourceIndex/${sources.size} hls=$forceHls url=${src.url}")
        p.setMediaSource(buildSource(src))
        p.prepare()
        p.playWhenReady = true
        listener.onLoading(ch)
    }

    private fun fail(reason: String, parseError: Boolean = false) {
        val ch = channel ?: return
        handler.removeCallbacks(watchdog)
        val src = sources.getOrNull(sourceIndex)
        Log.w(TAG, "ERROR id=${ch.id} src=$sourceIndex reason=$reason")
        // Adresse ohne Endung, die doch HLS ist: einmal als HLS versuchen
        if (parseError && !forceHls && src?.type == "auto") {
            forceHls = true
            open()
            return
        }
        if (sourceIndex + 1 < sources.size) {
            sourceIndex++
            forceHls = false
            open()
        } else {
            player?.stop()
            wasReady = false
            Log.w(TAG, "PAUSED id=${ch.id}")
            listener.onAllSourcesFailed(ch)
        }
    }

    private fun buildSource(src: StreamSource): MediaSource {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(src.ua ?: DEFAULT_UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(15_000)
        src.ref?.let { http.setDefaultRequestProperties(mapOf("Referer" to it)) }
        val item = MediaItem.fromUri(src.url)
        return when {
            forceHls || src.type == "hls" -> HlsMediaSource.Factory(http).setAllowChunklessPreparation(true).createMediaSource(item)
            src.type == "ts" -> ProgressiveMediaSource.Factory(http).createMediaSource(item)
            else -> DefaultMediaSourceFactory(http).createMediaSource(item)
        }
    }

    companion object {
        const val START_TIMEOUT_MS = 20_000L
        const val STALL_TIMEOUT_MS = 10_000L
        const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 14; Google TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36"
        private val PARSE_ERRORS = setOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        )
    }
}
