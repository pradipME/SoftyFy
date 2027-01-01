package com.softyfy.app.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.softyfy.app.MainActivity
import com.softyfy.app.R
import com.softyfy.app.data.api.ApiClient
import com.softyfy.app.data.local.PersistedPlayback
import com.softyfy.app.data.local.PrefsDataStore
import com.softyfy.app.data.local.StreamingQuality
import com.softyfy.app.data.model.Song
import com.softyfy.app.data.repository.MusicRepository
import com.softyfy.app.ui.player.PendingPlayerSelection
import com.softyfy.app.ui.player.PlayerQueueModeUi
import com.softyfy.app.util.Constants.DEEP_LINK_NOW_PLAYING
import com.softyfy.app.util.Constants.PLAYBACK_SESSION_ID
import com.softyfy.app.util.Constants.TUNNEL_SKIP_HEADER
import com.softyfy.app.util.Constants.TUNNEL_SKIP_VALUE
import com.softyfy.app.util.NetworkMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.IOException

@UnstableApi
class PlaybackService : MediaSessionService() {

    companion object {
        const val COMMAND_PLAY_SONG = "softyfy.PLAY_SONG"
        const val COMMAND_TOGGLE_SHUFFLE = "softyfy.TOGGLE_SHUFFLE"
        const val COMMAND_CYCLE_REPEAT = "softyfy.CYCLE_REPEAT"
        const val COMMAND_GET_QUEUE = "softyfy.GET_QUEUE"
        const val COMMAND_PLAY_AT = "softyfy.PLAY_AT"
        const val COMMAND_APPLY_ROOM_PLAYBACK = "softyfy.APPLY_ROOM_PLAYBACK"
        const val COMMAND_MOVE_QUEUE = "softyfy.MOVE_QUEUE"
        const val COMMAND_NEXT_TRACK = "softyfy.NEXT_TRACK"
        const val COMMAND_PREVIOUS_TRACK = "softyfy.PREVIOUS_TRACK"

        const val EXTRA_VIDEO_ID = "videoId"
        const val EXTRA_QUEUE_JSON = "queueJson"
        const val EXTRA_START_INDEX = "startIndex"
        const val EXTRA_INDEX = "index"
        const val EXTRA_FROM_INDEX = "fromIndex"
        const val EXTRA_TO_INDEX = "toIndex"
        const val EXTRA_POSITION_MS = "positionMs"
        const val EXTRA_PLAYING = "playing"
        const val EXTRA_RECOMMENDATION_QUEUE = "recommendationQueue"
        const val EXTRA_SHUFFLE = "shuffle"
        const val EXTRA_REPEAT = "repeat"

        private const val PLACEHOLDER_SCHEME = "softyfy"
        private const val PLACEHOLDER_HOST = "track"
        private const val CACHE_SIZE_BYTES = 300L * 1024L * 1024L
        // /get-stream can take up to ~55 s on the Termux backend. Start URL
        // resolution early and pre-buffer the next song well before the end so
        // lock-screen track changes never wait on a fresh extraction.
        private const val PREFETCH_WINDOW_MS = 45_000L
        private const val PREFETCH_URL_DELAY_MS = 2_000L
        private const val CROSSFADE_MS = 6_000L
        private const val CROSSFADE_STEP_MS = 100L
        private const val CROSSFADE_READY_TIMEOUT_MS = 2_500L
        private const val HIGH_QUALITY_BUFFER_FALLBACK_MS = 5_000L
        private const val STALL_RECOVERY_MS = 12_000L
        private const val MAX_STALL_RECOVERIES = 2

        private const val TAG = "SoftyFyPlayback"
        private const val FOREGROUND_NOTIFICATION_ID = 202605
        private const val PLAYBACK_CHANNEL_ID = "softyfy_playback"
        private const val ACTION_TOGGLE_PLAY = "softyfy.NOTIFICATION_TOGGLE_PLAY"
        private const val ACTION_NEXT = "softyfy.NOTIFICATION_NEXT"
        private const val ACTION_PREVIOUS = "softyfy.NOTIFICATION_PREVIOUS"
        private const val DUCK_VOLUME = 0.25f
        private const val FOCUS_RETRY_DELAY_MS = 1_500L
        private const val FOREGROUND_KEEP_ALIVE_MS = 3_000L
        private const val MAX_AUTO_ERROR_RETRIES = 2
        private const val MAX_UNAVAILABLE_TRACK_SKIPS = 5
    }

    private val repository = MusicRepository()

    private lateinit var prefs: PrefsDataStore
    private lateinit var queue: QueueManager
    private lateinit var player: ExoPlayer
    private lateinit var cache: SimpleCache
    private lateinit var cacheDataSourceFactory: CacheDataSource.Factory
    private lateinit var streamResolver: StreamResolver
    private val haptics by lazy { HapticsController(applicationContext) }
    private var session: MediaSession? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var audioManager: AudioManager
    private val focusPolicy = AudioFocusPolicy {
        audioManager.mode == AudioManager.MODE_IN_CALL ||
            audioManager.mode == AudioManager.MODE_RINGTONE
    }
    private val focusRequest: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(::onAudioFocusChange, mainHandler)
            .build()
    }

    @Volatile
    private var streamingQuality = StreamingQuality.AUTO
    @Volatile
    private var autoLowFallbackFor: String? = null
    private var transitionJob: Job? = null
    private var preloadedNextFor: String? = null
    private var crossfadeJob: Job? = null
    private var crossfadePlayer: ExoPlayer? = null
    private var crossfadeCandidate: Song? = null
    private var crossfadeTarget: Song? = null
    private var crossfadeBaseVolume = 1f
    private var crossfadeActive = false
    @Volatile
    private var focusVolumeScale = 1f
    private var bufferingFallbackJob: Job? = null
    private var stallRecoveryJob: Job? = null
    private var lastStallMediaId: String? = null
    private var stallRecoveryCount = 0
    private var selectionResolveJob: Job? = null
    private var focusRetryJob: Job? = null
    private var selectionGeneration = 0
    private var lastErrorMediaId: String? = null
    private var autoRetryCount = 0
    private var unavailableTrackSkips = 0
    private var restoredPlayback = false
    private lateinit var sessionActivity: PendingIntent

    override fun onCreate() {
        super.onCreate()

        prefs = PrefsDataStore(applicationContext)
        audioManager = getSystemService(AudioManager::class.java)
        queue = QueueManager()
        streamResolver = StreamResolver(
            fetch = { id -> repository.resolveStreamBlocking(id) },
            preferLowProvider = { streamingQuality == StreamingQuality.LOW },
        )

        serviceScope.launch {
            prefs.streamingQuality.collect { selectedQuality ->
                val changed = streamingQuality != selectedQuality
                streamingQuality = selectedQuality
                autoLowFallbackFor = null
                if (changed && ::player.isInitialized && restoredPlayback) {
                    val song = queue.current()
                    if (song != null && player.currentMediaItem?.mediaId == song.videoId) {
                        val wasPlaying = player.isPlaying
                        val position = player.currentPosition.coerceAtLeast(0L)
                        player.setMediaItem(buildMediaItem(song), position)
                        player.prepare()
                        appendNextMediaItem()
                        if (wasPlaying) playWithFocus()
                    }
                }
            }
        }
        serviceScope.launch {
            prefs.musicHapticsEnabled.collect(haptics::setEnabled)
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(
                mapOf(TUNNEL_SKIP_HEADER to TUNNEL_SKIP_VALUE),
            )
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)

        val audioCacheDir = File(cacheDir, "audio-cache").apply { mkdirs() }
        cache = SimpleCache(
            audioCacheDir,
            LeastRecentlyUsedCacheEvictor(CACHE_SIZE_BYTES),
            StandaloneDatabaseProvider(this),
        )

        // CacheDataSource is outermost: the MediaItem's stable customCacheKey
        // (videoId + quality) is checked BEFORE any /get-stream call. Cached
        // songs play instantly with no network or signed-URL refresh; on a miss,
        // ResolvingDataSource fetches a fresh URL right before the HTTP request.
        val resolvingFactory = ResolvingDataSource.Factory(httpFactory) { dataSpec ->
            resolveDataSpec(dataSpec)
        }

        // FLAG_BLOCK_ON_CACHE makes ExoPlayer wait on the cache region lock while
        // another download (e.g. prefetch) holds it, which shows up as endless
        // buffering on mobile networks. IGNORE_CACHE_ON_ERROR alone keeps cache
        // hits fast without ever blocking the playback loader thread.
        cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(resolvingFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        // Tapping the media notification opens the app/Now Playing.
        sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                data = Uri.parse(DEEP_LINK_NOW_PLAYING)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        player = createExoPlayer()
        haptics.attach(player.audioSessionId)

        session = MediaSession.Builder(this, player)
            .setId(PLAYBACK_SESSION_ID)
            .setSessionActivity(sessionActivity)
            .setCallback(SessionCallback())
            .build()

        val notificationManager = getSystemService(NotificationManager::class.java)
        if (notificationManager.getNotificationChannel(PLAYBACK_CHANNEL_ID) == null) {
            notificationManager.createNotificationChannel(
                NotificationChannel(
                    PLAYBACK_CHANNEL_ID,
                    getString(R.string.playback_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }

        addSession(session!!)
        // Enter foreground immediately while the app is visible. We own the
        // media notification for the whole service lifetime so Media3 never
        // demotes us between tracks (Android 12+ blocks FGS restart while the
        // screen is locked) and Spotify cannot take over the lock-screen sheet.
        reassertForeground()
        startForegroundKeepAlive()
        startPlaybackPersistenceLoop()
        serviceScope.launch {
            val savedShuffle = prefs.shuffleEnabled.first()
            val savedRepeat = runCatching {
                QueueManager.RepeatMode.valueOf(prefs.repeatModeName.first().orEmpty())
            }.getOrDefault(QueueManager.RepeatMode.OFF)
            queue.setModes(savedShuffle, savedRepeat)
            syncQueueModes()
            restorePlaybackIfNeeded()
        }
    }

    /**
     * Both crossfade players share the same cache, wake lock and audio policy so
     * either one can take over as the session player without reloading the
     * stream (critical when the screen is locked and the network is constrained).
     */
    private fun createExoPlayer(): ExoPlayer {
        val holder = arrayOfNulls<ExoPlayer>(1)
        val hapticProcessor = PlaybackHapticAudioProcessor { level ->
            // Only the active session player should drive fallback vibration.
            val exo = holder[0]
            if (::player.isInitialized && exo != null && player === exo) {
                haptics.onAudioLevel(level)
            }
        }
        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(hapticProcessor))
                    .build()
            }
        }.setEnableAudioTrackPlaybackParams(true)

        val exo = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
            // DefaultLoadControl waits for ~50 s of audio before starting and
            // ~5 s after a stall. On weak mobile data that reads as endless
            // buffering. Start after ~1 s of audio and keep a lean 12-45 s window.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(12_000, 45_000, 1_000, 1_500)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build(),
            )
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA)
                        .setHapticChannelsMuted(false)
                        .build(),
                    false, // audio focus managed by focusPolicy (duck instead of pausing on lock screen)
                )
                setWakeMode(C.WAKE_MODE_NETWORK)
                setHandleAudioBecomingNoisy(true)
                addListener(playerListener(this))
            }
        holder[0] = exo
        return exo
    }

    /**
     * Listener events from the inactive spare player must never cancel the
     * active player's buffering watchdogs or advance the queue.
     */
    private fun playerListener(exo: ExoPlayer): Player.Listener = object : Player.Listener {
        private fun isActive(): Boolean = ::player.isInitialized && player === exo

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (isActive()) haptics.attach(audioSessionId)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (!isActive() || mediaItem == null || !::queue.isInitialized) return
            val current = queue.current() ?: return
            // resolveAndPlay()/recoverStalledTrack() move the queue before
            // setting the item; only preloaded transitions advance it here.
            if (mediaItem.mediaId == current.videoId) return
            val newIndex = queue.snapshot().indexOfFirst { it.videoId == mediaItem.mediaId }
            if (newIndex < 0 || newIndex == queue.currentIndex) return
            queue.moveTo(newIndex)
            onTrackAdvanced()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!isActive()) return
            if (playbackState == Player.STATE_ENDED) {
                // During a crossfade the next song is already audible on the
                // spare player; finish at the exact natural end of this song.
                if (crossfadeActive) finishCrossfade() else playNext()
            }
            if (playbackState == Player.STATE_BUFFERING) {
                cancelBufferingWatchdogs()
                if (crossfadeActive) return
                val bufferingMediaId = exo.currentMediaItem?.mediaId.orEmpty()
                // Slow/high-bitrate stream: switch to the low variant quickly.
                bufferingFallbackJob = serviceScope.launch {
                    delay(HIGH_QUALITY_BUFFER_FALLBACK_MS)
                    if (stillBuffering(bufferingMediaId) && streamingQuality == StreamingQuality.AUTO) {
                        switchCurrentTrackToLow(bufferingMediaId)
                    }
                }
                // Stalled stream (expired/IP-bound URL or dead CDN edge):
                // refresh the signed URL and restart at the same position.
                stallRecoveryJob = serviceScope.launch {
                    delay(STALL_RECOVERY_MS)
                    if (stillBuffering(bufferingMediaId)) recoverStalledTrack(bufferingMediaId)
                }
            } else {
                cancelBufferingWatchdogs()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isActive()) return
            haptics.setPlaying(isPlaying)
            if (!isPlaying) return
            cancelBufferingWatchdogs()
            lastStallMediaId = null
            stallRecoveryCount = 0
            lastErrorMediaId = null
            autoRetryCount = 0
            unavailableTrackSkips = 0
            startTransitionLoop()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (isActive()) {
                handlePlayerError(error)
            } else if (crossfadePlayer === exo) {
                cancelCrossfade()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY -> togglePlayFromNotification()
            ACTION_NEXT -> playNext(userInitiated = true)
            ACTION_PREVIOUS -> playPrevious()
            else -> super.onStartCommand(intent, flags, startId)
        }
        reassertForeground()
        return START_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * Intentionally do NOT call super: Media3's MediaNotificationManager calls
     * stopForeground(true) and cancels the notification whenever playbackState
     * becomes ENDED/IDLE between tracks. Its later attempt to re-enter
     * foreground is blocked on Android 12+ once the screen is locked, which
     * stops playback after a few songs. We keep our own linked media
     * notification and foreground state continuously instead.
     */
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        reassertForeground()
    }

    private fun reassertForeground() {
        if (!::player.isInitialized) return
        val notification = buildMediaNotification()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                @Suppress("DEPRECATION")
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
        }.onFailure { Log.e(TAG, "Failed to keep playback foreground", it) }
    }

    private fun startForegroundKeepAlive() {
        serviceScope.launch {
            while (isActive) {
                delay(FOREGROUND_KEEP_ALIVE_MS)
                reassertForeground()
            }
        }
    }

    private fun buildMediaNotification(): Notification {
        val metadata = player.currentMediaItem?.mediaMetadata
        val title = metadata?.title?.toString()?.takeIf { it.isNotBlank() }
            ?: getString(R.string.app_name)
        val artist = metadata?.artist?.toString()?.takeIf { it.isNotBlank() }
            ?: getString(R.string.playback_channel_name)
        val playing = player.isPlaying
        val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        fun actionIntent(action: String, requestCode: Int): PendingIntent =
            PendingIntent.getService(
                this,
                requestCode,
                Intent(this, PlaybackService::class.java).setAction(action),
                pendingIntentFlags,
            )

        fun action(icon: Int, label: String, intent: PendingIntent): Notification.Action =
            Notification.Action.Builder(Icon.createWithResource(this, icon), label, intent).build()

        val builder = Notification.Builder(this, PLAYBACK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(sessionActivity)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(action(R.drawable.ic_skip_back, "Previous", actionIntent(ACTION_PREVIOUS, 1)))
            .addAction(
                action(
                    if (playing) R.drawable.ic_pause else R.drawable.ic_play,
                    if (playing) "Pause" else "Play",
                    actionIntent(ACTION_TOGGLE_PLAY, 2),
                ),
            )
            .addAction(action(R.drawable.ic_skip_forward, "Next", actionIntent(ACTION_NEXT, 3)))

        val token = session?.platformToken
        if (token is android.media.session.MediaSession.Token) {
            builder.setStyle(
                Notification.MediaStyle()
                    .setMediaSession(token)
                    .setShowActionsInCompactView(0, 1, 2),
            )
        }
        return builder.build()
    }

    private fun togglePlayFromNotification() {
        if (player.isPlaying) {
            cancelCrossfade()
            applyFocusAction(focusPolicy.onUserPauseKeepFocus())
            player.pause()
        } else {
            player.currentMediaItem?.mediaId?.let { mediaId ->
                if (lastErrorMediaId == mediaId) {
                    lastErrorMediaId = null
                    autoRetryCount = 0
                    invalidateStream(mediaId)
                }
            }
            playWithFocus()
        }
    }

    private fun playWithFocus() {
        applyFocusAction(focusPolicy.onUserPlay())
        if (focusPolicy.wantsPlayback && !focusPolicy.pausedByFocus &&
            player.playbackState != Player.STATE_IDLE && !player.isPlaying
        ) {
            player.play()
        }
    }

    private fun pauseWithFocusAbandon() {
        cancelCrossfade()
        applyFocusAction(focusPolicy.onUserPauseKeepFocus())
        if (player.isPlaying) player.pause()
    }

    private fun requestAudioFocus(): Boolean = runCatching {
        audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }.getOrDefault(false)

    private fun onAudioFocusChange(focusChange: Int) {
        val action = when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE -> focusPolicy.onFocusGranted()

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> focusPolicy.onFocusLostTransient(
                focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            )

            AudioManager.AUDIOFOCUS_LOSS -> focusPolicy.onFocusLost()

            else -> AudioFocusPolicy.Action.NONE
        }
        applyFocusAction(action)
    }

    /**
     * Focus churn on the lock screen (keyguard sounds, transient GAIN/LOSS)
     * must NOT throw away a prepared or in-progress crossfade. Only an actual
     * pause abandons the overlap; ducking is applied on top of both players.
     */
    private fun setFocusVolumeScale(scale: Float) {
        focusVolumeScale = scale
        if (!crossfadeActive) player.setVolume(scale)
    }

    private fun applyFocusAction(action: AudioFocusPolicy.Action) {
        if (action == AudioFocusPolicy.Action.PAUSE ||
            action == AudioFocusPolicy.Action.ABANDON
        ) {
            cancelCrossfade()
        }
        when (action) {
            AudioFocusPolicy.Action.NONE -> Unit
            AudioFocusPolicy.Action.REQUEST_FOCUS -> {
                focusRetryJob?.cancel()
                if (!requestAudioFocus() && focusPolicy.wantsPlayback) {
                    // Another app or the keyguard briefly holds focus. Stay
                    // playing ducked and keep retrying instead of pausing.
                    setFocusVolumeScale(DUCK_VOLUME)
                    focusRetryJob = serviceScope.launch {
                        while (isActive && focusPolicy.wantsPlayback && !focusPolicy.focusHeld) {
                            delay(FOCUS_RETRY_DELAY_MS)
                            if (requestAudioFocus()) break
                            applyFocusAction(focusPolicy.onFocusRetryDenied())
                        }
                    }
                } else {
                    setFocusVolumeScale(1f)
                }
            }
            AudioFocusPolicy.Action.DUCK -> setFocusVolumeScale(DUCK_VOLUME)
            AudioFocusPolicy.Action.RESTORE,
            AudioFocusPolicy.Action.RESUME -> {
                setFocusVolumeScale(1f)
                if (focusPolicy.wantsPlayback && !focusPolicy.pausedByFocus &&
                    player.playbackState != Player.STATE_IDLE && !player.isPlaying
                ) {
                    player.play()
                }
            }
            AudioFocusPolicy.Action.PAUSE -> {
                setFocusVolumeScale(1f)
                if (player.isPlaying) player.pause()
            }
            AudioFocusPolicy.Action.ABANDON -> {
                focusRetryJob?.cancel()
                setFocusVolumeScale(1f)
                runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Deliberately keep playback alive when the app is swiped from Recents.
        persistPlayback()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        persistPlayback()
        haptics.release()
        focusRetryJob?.cancel()
        runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
        transitionJob?.cancel()
        crossfadeJob?.cancel()
        crossfadePlayer?.release()
        crossfadePlayer = null
        serviceScope.cancel()
        if (::cache.isInitialized) cache.release()
        if (::streamResolver.isInitialized) streamResolver.clear()
        session?.release()
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }

    private inner class SessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(COMMAND_PLAY_SONG, Bundle()))
                .add(SessionCommand(COMMAND_TOGGLE_SHUFFLE, Bundle()))
                .add(SessionCommand(COMMAND_CYCLE_REPEAT, Bundle()))
                .add(SessionCommand(COMMAND_GET_QUEUE, Bundle()))
                .add(SessionCommand(COMMAND_PLAY_AT, Bundle()))
                .add(SessionCommand(COMMAND_APPLY_ROOM_PLAYBACK, Bundle()))
                .add(SessionCommand(COMMAND_MOVE_QUEUE, Bundle()))
                .add(SessionCommand(COMMAND_NEXT_TRACK, Bundle()))
                .add(SessionCommand(COMMAND_PREVIOUS_TRACK, Bundle()))
                .build()

            // DEFAULT_PLAYER_COMMANDS only exposes *MEDIA_ITEM seek commands;
            // MediaController.seekToNext/Previous and system media buttons send
            // COMMAND_SEEK_TO_NEXT / COMMAND_SEEK_TO_PREVIOUS instead.
            val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                .buildUpon()
                .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .build()

            // ExoPlayer intentionally holds one item while QueueManager owns
            // the real queue, so its native timeline cannot advertise next.
            // Media session custom buttons route lock-screen taps through the
            // same queue commands as the in-app controls.
            val notificationLayout = listOf(
                CommandButton.Builder()
                    .setSessionCommand(SessionCommand(COMMAND_PREVIOUS_TRACK, Bundle()))
                    .setCustomIconResId(R.drawable.ic_skip_back)
                    .setDisplayName("Previous")
                    .build(),
                CommandButton.Builder()
                    .setSessionCommand(SessionCommand(COMMAND_NEXT_TRACK, Bundle()))
                    .setCustomIconResId(R.drawable.ic_skip_forward)
                    .setDisplayName("Next")
                    .build(),
            )

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .setCustomLayout(notificationLayout)
                .build()
        }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int,
        ): Int {
            // Explicit play/pause from the app, notification or lock screen.
            // Track user intent so a transient system focus loss cannot pause
            // a song the user still wants to hear.
            // System lock-screen transport controls send SEEK_TO_NEXT /
            // SEEK_TO_PREVIOUS (not our custom commands). Route them through
            // QueueManager + crossfade so they reuse the pre-buffered song
            // instead of calling player.seekToNext() on a 1-item timeline.
            if (playerCommand == Player.COMMAND_SEEK_TO_NEXT) {
                playNext(userInitiated = true)
                return SessionResult.RESULT_SUCCESS
            }
            if (playerCommand == Player.COMMAND_SEEK_TO_PREVIOUS) {
                playPrevious()
                return SessionResult.RESULT_SUCCESS
            }
            if (playerCommand == Player.COMMAND_PLAY_PAUSE) {
                if (player.isPlaying) {
                    cancelCrossfade()
                    applyFocusAction(focusPolicy.onUserPauseKeepFocus())
                } else {
                    player.currentMediaItem?.mediaId?.let { mediaId ->
                        if (lastErrorMediaId == mediaId) {
                            lastErrorMediaId = null
                            autoRetryCount = 0
                            invalidateStream(mediaId)
                        }
                    }
                    playWithFocus()
                }
            }
            return super.onPlayerCommandRequest(session, controller, playerCommand)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                COMMAND_PLAY_SONG -> {
                    val videoId = args.getString(EXTRA_VIDEO_ID).orEmpty()
                    val startIndex = args.getInt(EXTRA_START_INDEX, 0)
                    val songs = runCatching {
                        ApiClient.json.decodeFromString<List<Song>>(
                            args.getString(EXTRA_QUEUE_JSON).orEmpty(),
                        )
                    }.getOrDefault(emptyList())

                    val selected = songs.getOrNull(startIndex)
                        ?: songs.firstOrNull { it.videoId == videoId }

                    if (selected != null) {
                        val radioQueue = args.getBoolean(EXTRA_RECOMMENDATION_QUEUE, false)
                        queue.setQueue(if (radioQueue) listOf(selected) else songs, if (radioQueue) 0 else startIndex, radioQueue)
                        syncQueueModes()
                        resolveAndPlay(selected)
                    }
                }

                COMMAND_TOGGLE_SHUFFLE -> {
                    cancelCrossfade()
                    queue.toggleShuffle()
                    // Discard the old preloaded next track so the new order wins.
                    if (player.mediaItemCount > 1) player.removeMediaItems(1, player.mediaItemCount)
                    preloadedNextFor = null
                    syncQueueModes()
                }

                COMMAND_CYCLE_REPEAT -> {
                    cancelCrossfade()
                    queue.cycleRepeat()
                    if (player.mediaItemCount > 1) player.removeMediaItems(1, player.mediaItemCount)
                    preloadedNextFor = null
                    syncQueueModes()
                }

                COMMAND_NEXT_TRACK -> playNext(userInitiated = true)

                COMMAND_PREVIOUS_TRACK -> playPrevious()

                COMMAND_PLAY_AT -> {
                    queue.moveTo(args.getInt(EXTRA_INDEX, 0))
                    queue.current()?.let(::resolveAndPlay)
                }

                COMMAND_APPLY_ROOM_PLAYBACK -> {
                    val songs = runCatching {
                        ApiClient.json.decodeFromString<List<Song>>(
                            args.getString(EXTRA_QUEUE_JSON).orEmpty(),
                        )
                    }.getOrDefault(emptyList())
                    val startIndex = args.getInt(EXTRA_START_INDEX, 0)
                    val selected = songs.getOrNull(startIndex) ?: songs.firstOrNull()

                    if (selected != null) {
                        queue.setQueue(songs, startIndex)
                        syncQueueModes()
                        resolveAndPlay(selected)
                        val positionMs = args.getLong(EXTRA_POSITION_MS, 0L)
                        if (positionMs > 0L) player.seekTo(positionMs)
                        if (!args.getBoolean(EXTRA_PLAYING, true)) {
                            pauseWithFocusAbandon()
                        } else {
                            playWithFocus()
                        }
                    }
                }

                COMMAND_MOVE_QUEUE -> {
                    cancelCrossfade()
                    queue.move(
                        from = args.getInt(EXTRA_FROM_INDEX, -1),
                        to = args.getInt(EXTRA_TO_INDEX, -1),
                    )
                    if (player.mediaItemCount > 1) player.removeMediaItems(1, player.mediaItemCount)
                    preloadedNextFor = null
                    appendNextMediaItem()
                }

                COMMAND_GET_QUEUE -> {
                    val extras = Bundle().apply {
                        putString(EXTRA_QUEUE_JSON, ApiClient.json.encodeToString(queue.snapshot()))
                        putInt(EXTRA_START_INDEX, queue.currentIndex)
                        putBoolean(EXTRA_SHUFFLE, queue.shuffle)
                        putInt(EXTRA_REPEAT, queue.repeat.ordinal)
                    }
                    return Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, extras),
                    )
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        val videoId = if (uri.scheme == PLACEHOLDER_SCHEME && uri.host == PLACEHOLDER_HOST) {
            uri.lastPathSegment.orEmpty()
        } else {
            uri.getQueryParameter("id").orEmpty()
        }

        if (videoId.isBlank()) throw IOException("Missing videoId in stream request")

        val preferLow = shouldPreferLow(videoId)
        val url = try {
            streamResolver.resolvedUrl(videoId, preferLow)
        } catch (e: Exception) {
            throw IOException("Could not resolve stream for $videoId", e)
        }
        return dataSpec.withUri(Uri.parse(url))
    }

    private fun buildMediaItem(song: Song): MediaItem {
        val preferLow = shouldPreferLow(song.videoId)
        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            // Android's lock-screen transport seek bar needs duration in the
            // MediaSession metadata. The placeholder URI does not expose it to
            // the session even after the stream resolves.
            .setDurationMs(song.durationSec.takeIf { it > 0 }?.times(1_000L))
            .setArtworkUri(song.coverUrl?.let(Uri::parse))
            .build()

        // No expiring URL in the MediaItem: only a placeholder plus videoId.
        return MediaItem.Builder()
            .setUri(Uri.parse("$PLACEHOLDER_SCHEME://$PLACEHOLDER_HOST/${song.videoId}"))
            .setMediaId(song.videoId)
            .setCustomCacheKey(streamResolver.cacheKey(song.videoId, preferLow))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun isAudioCached(videoId: String): Boolean {
        if (!::cache.isInitialized || videoId.isBlank()) return false
        val key = streamResolver.cacheKey(
            videoId,
            shouldPreferLow(videoId),
        )
        return runCatching { cache.isCached(key, 0L, 1L) }.getOrDefault(false)
    }

    private fun invalidateStream(videoId: String) {
        streamResolver.invalidate(videoId)
        if (::cache.isInitialized) {
            val preferLow = shouldPreferLow(videoId)
            runCatching {
                cache.getCachedSpans(streamResolver.cacheKey(videoId, preferLow))
                    .forEach { cache.removeSpan(it) }
            }
        }
    }

    private fun resolveAndPlay(song: Song) {
        cancelCrossfade()
        selectionGeneration += 1
        val generation = selectionGeneration
        selectionResolveJob?.cancel()
        transitionJob?.cancel()
        preloadedNextFor = null
        lastErrorMediaId = null
        PendingPlayerSelection.song = song
        autoLowFallbackFor = null

        // A cached song needs no /get-stream call at all: CacheDataSource can
        // serve it straight from disk with the stable customCacheKey.
        if (isAudioCached(song.videoId)) {
            PendingPlayerSelection.song = null
            restoredPlayback = true
            player.setMediaItem(buildMediaItem(song))
            player.prepare()
            playWithFocus()
            startTransitionLoop()
            return
        }

        // Keep the current ExoPlayer item audible while the newly selected
        // track's short-lived URL is fetched, matching the PWA's load-then-swap flow.
        selectionResolveJob = serviceScope.launch {
            val (resolved, usedLowFallback) = withContext(Dispatchers.IO) {
                val selected = runCatching {
                    streamResolver.resolvedUrl(song.videoId, shouldPreferLow(song.videoId))
                }
                if (selected.isFailure && streamingQuality == StreamingQuality.AUTO) {
                    runCatching { streamResolver.resolvedUrl(song.videoId, true) } to true
                } else {
                    selected to false
                }
            }
            if (generation != selectionGeneration) return@launch
            if (resolved.isFailure) {
                PendingPlayerSelection.song = null
                lastErrorMediaId = song.videoId
                if (!skipUnavailableTrack(song.videoId)) showStreamError(song.videoId)
                return@launch
            }
            PendingPlayerSelection.song = null
            lastErrorMediaId = null
            autoLowFallbackFor = if (usedLowFallback) song.videoId else null
            restoredPlayback = true
            player.setMediaItem(buildMediaItem(song))
            player.prepare()
            playWithFocus()
            startTransitionLoop()
        }
        if (queue.recommendationQueue) loadRelatedSongs(song)
    }

    private fun loadRelatedSongs(song: Song) {
        serviceScope.launch(Dispatchers.IO) {
            val related = runCatching { repository.radio(song.videoId) }.getOrNull().orEmpty()
            if (related.isEmpty()) return@launch
            withContext(Dispatchers.Main) {
                if (queue.recommendationQueue && queue.current()?.videoId == song.videoId) {
                    queue.appendUnique(related, limit = 40)
                }
            }
        }
    }

    private fun syncQueueModes() {
        val shuffleNow = queue.shuffle
        val repeatNow = queue.repeat
        PlayerQueueModeUi.update(shuffleNow, repeatNow)
        player.shuffleModeEnabled = shuffleNow
        // The service owns repeat/queue advancement because ExoPlayer's repeat
        // mode is OFF; expose the real mode through PlayerQueueModeUi for controls.
        player.repeatMode = Player.REPEAT_MODE_OFF
        serviceScope.launch(Dispatchers.IO) {
            runCatching { prefs.savePlaybackModes(shuffleNow, repeatNow.name) }
        }
        // Changing repeat ONE -> OFF/ALL may make a preloaded next track valid.
        if (repeatNow == QueueManager.RepeatMode.ONE) {
            cancelCrossfade()
            if (player.mediaItemCount > 1) player.removeMediaItems(1, player.mediaItemCount)
        } else {
            appendNextMediaItem()
        }
    }

    private var radioPendingFor: String? = null

    private fun playNext(userInitiated: Boolean = false) {
        // If the overlapping song is already audible (including from a
        // lock-screen Next tap), swap onto it instead of resolving and
        // re-buffering the same track from scratch.
        if (crossfadeActive && crossfadeTarget != null) {
            finishCrossfade()
            return
        }
        // If the next song is already buffered on the secondary player, swap to
        // it instantly (manual Next/Previous or natural end when crossfade did
        // not start because duration/ready timing was missed).
        if (!crossfadeActive && crossfadeCandidate != null) {
            val secondary = crossfadePlayer
            if (secondary != null &&
                (secondary.playbackState == Player.STATE_READY || secondary.playbackState == Player.STATE_BUFFERING)
            ) {
                crossfadeTarget = crossfadeCandidate
                crossfadeBaseVolume = 1f
                secondary.setVolume(crossfadeBaseVolume * focusVolumeScale)
                if (secondary.playbackState == Player.STATE_READY) {
                    secondary.seekTo(0)
                    secondary.play()
                } else {
                    secondary.playWhenReady = true
                }
                finishCrossfade()
                return
            }
        }
        val index = queue.nextIndex(userInitiated)
        if (index != null) {
            queue.moveTo(index)
            queue.current()?.let(::resolveAndPlay)
            return
        }
        // Natural end of a Home/Search queue: fetch related songs and keep
        // playing (one attempt only, so a failed /radio call cannot loop).
        val current = queue.current()
        if (!userInitiated && queue.repeat == QueueManager.RepeatMode.OFF &&
            current != null && radioPendingFor != current.videoId
        ) {
            radioPendingFor = current.videoId
            serviceScope.launch(Dispatchers.IO) {
                val related = runCatching { repository.radio(current.videoId) }.getOrNull().orEmpty()
                withContext(Dispatchers.Main) {
                    radioPendingFor = null
                    val added = queue.appendUnique(related, limit = 40)
                    if (added > 0 && queue.current()?.videoId == current.videoId) {
                        playNext(userInitiated = false)
                    } else {
                        player.stop()
                    }
                }
            }
            return
        }
        player.stop()
    }

    private fun playPrevious() {
        if (player.currentPosition > 3_000L) {
            cancelCrossfade()
            player.seekTo(0)
            return
        }
        val index = queue.previousIndex() ?: return
        queue.moveTo(index)
        queue.current()?.let(::resolveAndPlay)
    }

    private fun cancelBufferingWatchdogs() {
        bufferingFallbackJob?.cancel()
        stallRecoveryJob?.cancel()
    }

    private fun stillBuffering(mediaId: String): Boolean =
        ::player.isInitialized &&
            player.playbackState == Player.STATE_BUFFERING &&
            player.playWhenReady &&
            player.currentMediaItem?.mediaId == mediaId &&
            !streamResolver.isResolving(mediaId)

    private fun scheduleBufferingWatchdogsIfNeeded() {
        if (!::player.isInitialized) return
        val exo = player
        if (exo.playbackState != Player.STATE_BUFFERING || !exo.playWhenReady) return
        val bufferingMediaId = exo.currentMediaItem?.mediaId.orEmpty()
        if (bufferingMediaId.isBlank() || streamResolver.isResolving(bufferingMediaId)) return
        cancelBufferingWatchdogs()
        bufferingFallbackJob = serviceScope.launch {
            delay(HIGH_QUALITY_BUFFER_FALLBACK_MS)
            if (stillBuffering(bufferingMediaId) && streamingQuality == StreamingQuality.AUTO) {
                switchCurrentTrackToLow(bufferingMediaId)
            }
        }
        stallRecoveryJob = serviceScope.launch {
            delay(STALL_RECOVERY_MS)
            if (stillBuffering(bufferingMediaId)) recoverStalledTrack(bufferingMediaId)
        }
    }

    private fun recoverStalledTrack(mediaId: String) {
        if (mediaId.isBlank()) return
        if (lastStallMediaId != mediaId) {
            lastStallMediaId = mediaId
            stallRecoveryCount = 1
        } else {
            stallRecoveryCount += 1
        }
        if (stallRecoveryCount >= MAX_STALL_RECOVERIES) {
            if (streamingQuality == StreamingQuality.AUTO && !shouldPreferLow(mediaId)) {
                switchCurrentTrackToLow(mediaId)
            } else if (!skipUnavailableTrack(mediaId)) {
                showStreamError(mediaId)
            }
            return
        }
        // Force a fresh /get-stream resolution; the cached signed URL may have
        // expired or been signed for the backend's IP. Keep already-downloaded
        // cache spans so we never restart a slow stream from byte zero.
        cancelCrossfade()
        streamResolver.invalidate(mediaId)
        val song = queue.current()?.takeIf { it.videoId == mediaId } ?: return
        player.setMediaItem(buildMediaItem(song), player.currentPosition.coerceAtLeast(0L))
        player.prepare()
        appendNextMediaItem()
        playWithFocus()
    }

    private fun onTrackAdvanced() {
        transitionJob?.cancel()
        cancelCrossfade()
        preloadedNextFor = null
        PendingPlayerSelection.song = null
        lastErrorMediaId = null
        autoLowFallbackFor = null
        autoRetryCount = 0
        unavailableTrackSkips = 0
        radioPendingFor = null
        cancelBufferingWatchdogs()
        // Timeline is now [previous, current]; drop the old item and preload
        // the following one so playback never hits an empty timeline.
        while (player.mediaItemCount > 1 && player.currentMediaItemIndex > 0) {
            player.removeMediaItem(0)
        }
        appendNextMediaItem()
        startTransitionLoop()
        scheduleBufferingWatchdogsIfNeeded()
    }

    /** WebM/Opus often reports TIME_UNSET; catalog duration keeps timing accurate. */
    private fun currentDurationMs(): Long =
        player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
            ?: queue.current()?.durationSec?.takeIf { it > 0 }?.times(1_000L)
            ?: 0L

    private fun startTransitionLoop() {
        transitionJob?.cancel()
        preloadedNextFor = null
        transitionJob = serviceScope.launch {
            // Apple Music-style overlapping crossfade:
            // 1) resolve the next song's /get-stream URL shortly after playback
            //    starts (the backend can take up to ~55 s); do it once, and once
            //    more when we enter the preload window if the URL was never cached;
            // 2) 45 s before the end, prepare a second ExoPlayer with the next
            //    song (paused, muted) so its audio buffers into the shared cache;
            // 3) ~6 s before the current song ends, start the second player
            //    and cross-fade both volumes. The current song keeps playing
            //    all the way to its natural end â€” never cut or skipped.
            var earlyPrefetchDone = false
            var windowPrefetchDone = false
            while (isActive) {
                delay(1_000L)
                if (!player.isPlaying) continue
                val durationMs = currentDurationMs()
                val positionMs = player.currentPosition.coerceAtLeast(0L)
                val remainingMs = if (durationMs > 0L) durationMs - positionMs else Long.MAX_VALUE
                if (!earlyPrefetchDone && positionMs >= PREFETCH_URL_DELAY_MS) {
                    earlyPrefetchDone = true
                    prefetchNextUrl()
                }
                val currentId = queue.current()?.videoId
                if (preloadedNextFor != currentId && remainingMs <= PREFETCH_WINDOW_MS) {
                    preloadedNextFor = currentId
                    if (!windowPrefetchDone) {
                        windowPrefetchDone = true
                        prefetchNextUrl()
                    }
                    val canCrossfade = durationMs > CROSSFADE_MS + 5_000L &&
                        queue.repeat != QueueManager.RepeatMode.ONE
                    if (!canCrossfade || !preloadCrossfadeCandidate()) appendNextMediaItem()
                }
                // Repeat ONE plays the full song and replays it at natural end.
                if (crossfadeCandidate != null && queue.repeat != QueueManager.RepeatMode.ONE &&
                    remainingMs <= CROSSFADE_MS && !crossfadeActive
                ) {
                    startCrossfade()
                    break
                }
            }
        }
    }

    private fun appendNextMediaItem() {
        if (!::player.isInitialized || player.currentMediaItem == null) return
        if (player.mediaItemCount > 1 || queue.repeat == QueueManager.RepeatMode.ONE) return
        // A crossfade candidate owns the next song; appending it to the primary
        // timeline would make ExoPlayer transition before STATE_ENDED and cut the
        // current song instead of overlapping to its natural end.
        if (crossfadeCandidate != null || crossfadeActive) return
        val nextIndex = queue.nextPreloadIndex() ?: return
        val nextSong = queue.snapshot().getOrNull(nextIndex) ?: return
        if (nextSong.videoId == queue.current()?.videoId) return
        player.addMediaItem(buildMediaItem(nextSong))
    }

    private fun ensureCrossfadePlayer(): ExoPlayer {
        crossfadePlayer?.let { return it }
        val secondary = createExoPlayer().apply { volume = 0f }
        crossfadePlayer = secondary
        return secondary
    }

    /** Prepares the next song on the secondary player so it is buffered before the overlap. */
    private fun preloadCrossfadeCandidate(): Boolean {
        val next = nextQueueSong() ?: return false
        if (next.videoId == queue.current()?.videoId) return false
        val existing = crossfadePlayer
        if (crossfadeCandidate?.videoId == next.videoId && existing != null) {
            // If preparation errored, retry once instead of staying stuck.
            if (existing.playerError != null) {
                existing.setMediaItem(buildMediaItem(next))
                existing.prepare()
                existing.volume = 0f
                existing.playWhenReady = false
            }
            return true
        }
        cancelCrossfade()
        // Primary must have only the current item so it reports STATE_ENDED at
        // the exact natural end of the song (no automatic timeline transition).
        if (player.mediaItemCount > 1) player.removeMediaItems(1, player.mediaItemCount)
        val secondary = ensureCrossfadePlayer()
        crossfadeCandidate = next
        secondary.setMediaItem(buildMediaItem(next))
        secondary.prepare()
        secondary.volume = 0f
        secondary.playWhenReady = false
        return true
    }

    private fun cancelCrossfade() {
        val wasActive = crossfadeActive
        crossfadeJob?.cancel()
        crossfadeJob = null
        crossfadeActive = false
        crossfadeTarget = null
        crossfadeCandidate = null
        if (wasActive && ::player.isInitialized) {
            player.setVolume(crossfadeBaseVolume * focusVolumeScale)
        }
        crossfadePlayer?.let { secondary ->
            secondary.pause()
            secondary.setVolume(0f)
            secondary.clearMediaItems()
        }
    }

    private fun startCrossfade() {
        val next = crossfadeCandidate ?: return
        val secondary = crossfadePlayer ?: return
        val exactDuration = currentDurationMs()
        if (crossfadeActive || exactDuration <= CROSSFADE_MS) {
            cancelCrossfade()
            appendNextMediaItem()
            return
        }
        crossfadeActive = true
        crossfadeTarget = next
        crossfadeBaseVolume = player.volume
        secondary.setVolume(0f)
        secondary.play()
        crossfadeJob = serviceScope.launch {
            var waited = 0L
            while (isActive && crossfadeActive &&
                secondary.playbackState == Player.STATE_BUFFERING &&
                waited < CROSSFADE_READY_TIMEOUT_MS
            ) {
                delay(100L)
                waited += 100L
            }
            if (!isActive || !crossfadeActive) return@launch
            // If the next song is not ready, keep the current song playing to
            // its natural end; never cut it for an unready crossfade.
            if (secondary.playbackState != Player.STATE_READY &&
                secondary.playbackState != Player.STATE_ENDED
            ) {
                cancelCrossfade()
                appendNextMediaItem()
                return@launch
            }
            // Drive the fade from playback position (not wall clock) so volume
            // reaches 0/1 at the exact natural end of the current song.
            val fadeStartPosition = player.currentPosition.coerceAtLeast(0L)
            val fadeSpan = (exactDuration - fadeStartPosition).coerceIn(1_000L, CROSSFADE_MS)
            while (isActive && crossfadeActive && player.isPlaying &&
                (secondary.isPlaying || secondary.playbackState == Player.STATE_ENDED)
            ) {
                val progress = ((player.currentPosition - fadeStartPosition).toFloat() / fadeSpan)
                    .coerceIn(0f, 1f)
                player.setVolume(crossfadeBaseVolume * focusVolumeScale * (1f - progress))
                secondary.setVolume(crossfadeBaseVolume * focusVolumeScale * progress)
                if (progress >= 1f) break
                delay(CROSSFADE_STEP_MS)
            }
            if (isActive && crossfadeActive) {
                val remaining = exactDuration - player.currentPosition
                if (remaining <= 250L &&
                    (secondary.isPlaying || secondary.playbackState == Player.STATE_ENDED)
                ) {
                    finishCrossfade()
                } else if (secondary.playbackState != Player.STATE_READY &&
                    secondary.playbackState != Player.STATE_ENDED
                ) {
                    // Secondary stalled mid-overlap: keep current audible and
                    // fall back to native timeline preloading.
                    cancelCrossfade()
                    appendNextMediaItem()
                }
            }
        }
    }

    /**
     * Hands the MediaSession to the already-prepared/buffered next song without
     * reloading its MediaItem. Swapping the session player avoids a fresh
     * /get-stream + prepare() on lock-screen/manual track changes.
     */
    private fun finishCrossfade() {
        val next = crossfadeTarget ?: return
        val secondary = crossfadePlayer ?: run { cancelCrossfade(); return }
        if (secondary.playerError != null || secondary.playbackState == Player.STATE_IDLE) {
            cancelCrossfade()
            playNext()
            return
        }
        val oldPlayer = player
        val nextPosition = secondary.currentPosition.coerceAtLeast(0L)
        val baseVolume = crossfadeBaseVolume
        val secondaryReady = secondary.playbackState == Player.STATE_READY ||
            secondary.playbackState == Player.STATE_ENDED
        crossfadeJob?.cancel()
        crossfadeJob = null
        crossfadeActive = false
        crossfadeTarget = null
        crossfadeCandidate = null

        val swapped = runCatching {
            secondary.setVolume(baseVolume * focusVolumeScale)
            session?.setPlayer(secondary)
            true
        }.getOrDefault(false)

        if (swapped) {
            player = secondary
            haptics.attach(player.audioSessionId)
            crossfadePlayer = oldPlayer
            oldPlayer.pause()
            oldPlayer.setVolume(0f)
            oldPlayer.clearMediaItems()
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            if (!player.isPlaying) {
                player.playWhenReady = true
                playWithFocus()
            }
            reassertForeground()
        } else {
            // Rare fallback if the session swap is rejected: resume the old
            // player from the secondary's position instead of losing audio.
            cancelCrossfade()
            oldPlayer.setMediaItem(buildMediaItem(next), nextPosition)
            oldPlayer.prepare()
            oldPlayer.setVolume(baseVolume * focusVolumeScale)
            playWithFocus()
        }

        val nextIndex = queue.snapshot().indexOfFirst { it.videoId == next.videoId }
        if (nextIndex >= 0) queue.moveTo(nextIndex)
        onTrackAdvanced()
    }

    private fun nextQueueSong(): Song? {
        val index = queue.nextPreloadIndex() ?: return null
        return queue.snapshot().getOrNull(index)
    }

    private suspend fun prefetchNextUrl() {
        val next = nextQueueSong() ?: return
        if (isAudioCached(next.videoId)) return
        withContext(Dispatchers.IO) {
            runCatching {
                streamResolver.prefetch(next.videoId, shouldPreferLow(next.videoId))
            }
        }
    }

    private fun shouldPreferLow(videoId: String): Boolean =
        streamingQuality == StreamingQuality.LOW ||
            (streamingQuality == StreamingQuality.AUTO && autoLowFallbackFor == videoId)

    private fun switchCurrentTrackToLow(videoId: String) {
        if (videoId.isBlank() || streamingQuality != StreamingQuality.AUTO || autoLowFallbackFor == videoId) return
        cancelCrossfade()
        autoLowFallbackFor = videoId
        autoRetryCount = 0
        streamResolver.invalidate(videoId)
        val song = queue.current()?.takeIf { it.videoId == videoId } ?: return
        player.setMediaItem(buildMediaItem(song), player.currentPosition.coerceAtLeast(0L))
        player.prepare()
        appendNextMediaItem()
        playWithFocus()
    }

    private fun skipUnavailableTrack(videoId: String): Boolean {
        if (unavailableTrackSkips >= MAX_UNAVAILABLE_TRACK_SKIPS) return false
        val nextIndex = queue.nextIndex(userInitiated = true) ?: return false
        val nextSong = queue.snapshot().getOrNull(nextIndex) ?: return false
        if (nextSong.videoId == videoId) return false
        unavailableTrackSkips += 1
        queue.moveTo(nextIndex)
        resolveAndPlay(nextSong)
        return true
    }

    private fun startPlaybackPersistenceLoop() {
        serviceScope.launch {
            while (isActive) {
                delay(10_000L)
                runCatching { persistPlaybackSuspend() }
            }
        }
    }

    private fun restorePlaybackIfNeeded() {
        if (restoredPlayback) return
        serviceScope.launch {
            val state = runCatching { prefs.lastPlayback.first() }.getOrNull()
            if (restoredPlayback) return@launch
            val songs = state?.queue.orEmpty()
            val index = state?.index ?: -1
            val song = songs.getOrNull(index) ?: return@launch

            queue.setQueue(songs, index)
            player.setMediaItem(buildMediaItem(song))
            player.seekTo(state?.positionMs?.coerceAtLeast(0L) ?: 0L)
            player.prepare()
            appendNextMediaItem()
            if (state?.playing == true) playWithFocus() else pauseWithFocusAbandon()
            restoredPlayback = true
            if (player.isPlaying) startTransitionLoop()
        }
    }

    private fun currentPlaybackState(): PersistedPlayback? {
        if (!::player.isInitialized || !::queue.isInitialized) return null
        val mediaId = player.currentMediaItem?.mediaId ?: return null
        val songs = queue.snapshot()
        val index = songs.indexOfFirst { it.videoId == mediaId }.takeIf { it >= 0 } ?: return null
        return PersistedPlayback(
            queue = songs,
            index = index,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            playing = player.isPlaying,
            savedAtMs = System.currentTimeMillis(),
        )
    }

    private suspend fun persistPlaybackSuspend() {
        val state = currentPlaybackState() ?: return
        withContext(Dispatchers.IO) {
            runCatching { prefs.savePlayback(state) }
        }
    }

    private fun persistPlayback() {
        val state = currentPlaybackState() ?: return
        // onDestroy()/onTaskRemoved() may tear down the service scope, so persist on IO directly.
        kotlinx.coroutines.runBlocking(Dispatchers.IO) {
            runCatching { prefs.savePlayback(state) }
        }
    }

    private fun handlePlayerError(error: PlaybackException) {
        cancelCrossfade()
        val mediaId = player.currentMediaItem?.mediaId ?: return
        // High streams can fail as parser/container errors as well as network
        // errors. Auto must try the low variant for either kind of failure.
        if (streamingQuality == StreamingQuality.AUTO && autoLowFallbackFor != mediaId) {
            switchCurrentTrackToLow(mediaId)
            return
        }

        // Any error gets a fresh URL + retry; if it keeps failing, skip instead
        // of leaving the player stuck buffering/errored forever.
        if (lastErrorMediaId != mediaId) {
            lastErrorMediaId = mediaId
            autoRetryCount = 1
            invalidateStream(mediaId)
            player.prepare()
            playWithFocus()
        } else if (autoRetryCount < MAX_AUTO_ERROR_RETRIES) {
            autoRetryCount += 1
            invalidateStream(mediaId)
            player.prepare()
            playWithFocus()
        } else {
            if (!skipUnavailableTrack(mediaId)) showStreamError(mediaId)
        }
    }

    private fun showStreamError(mediaId: String) {
        val index = player.currentMediaItemIndex
        if (index < 0) return
        val current = runCatching { player.getMediaItemAt(index) }.getOrNull() ?: return
        if (current.mediaId != mediaId) return
        val old = current.mediaMetadata

        val errorMetadata = MediaMetadata.Builder()
            .setTitle(old.title ?: "SoftyFy")
            .setArtist("Stream unavailable â€” tap play to retry")
            .setAlbumTitle(old.albumTitle)
            .setArtworkUri(old.artworkUri)
            .build()

        val errorItem = MediaItem.Builder()
            .setUri(Uri.parse("$PLACEHOLDER_SCHEME://$PLACEHOLDER_HOST/$mediaId"))
            .setMediaId(mediaId)
            .setCustomCacheKey(current.localConfiguration?.customCacheKey)
            .setMediaMetadata(errorMetadata)
            .build()

        player.replaceMediaItem(index, errorItem)
        pauseWithFocusAbandon()
    }
}

