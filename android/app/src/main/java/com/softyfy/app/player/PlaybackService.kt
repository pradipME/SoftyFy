package com.softyfy.app.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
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
        private const val PREFETCH_WINDOW_MS = 30_000L
        private const val PREFETCH_START_DELAY_MS = 4_000L
    }

    private val repository = MusicRepository()

    private lateinit var prefs: PrefsDataStore
    private lateinit var queue: QueueManager
    private lateinit var player: Player
    private lateinit var cache: SimpleCache
    private lateinit var cacheDataSourceFactory: CacheDataSource.Factory
    private lateinit var audioPrefetcher: AudioPrefetcher
    private lateinit var streamResolver: StreamResolver
    private var session: MediaSession? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Volatile
    private var preferLowQuality = false
    private var prefetchJob: Job? = null
    private var selectionResolveJob: Job? = null
    private var selectionGeneration = 0
    private var lastErrorMediaId: String? = null
    private var restoredPlayback = false

    override fun onCreate() {
        super.onCreate()

        prefs = PrefsDataStore(applicationContext)
        queue = QueueManager()
        streamResolver = StreamResolver(
            fetch = { id -> repository.resolveStreamBlocking(id) },
            preferLowProvider = { preferLowQuality || !NetworkMonitor.isWifi(applicationContext) },
        )

        serviceScope.launch {
            prefs.preferLowQuality.collect { preferLowQuality = it }
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(
                mapOf(TUNNEL_SKIP_HEADER to TUNNEL_SKIP_VALUE),
            )
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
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

        cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(resolvingFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR or CacheDataSource.FLAG_BLOCK_ON_CACHE)

        audioPrefetcher = AudioPrefetcher(
            cacheDataSourceFactory = cacheDataSourceFactory,
            placeholderUri = { id -> Uri.parse("$PLACEHOLDER_SCHEME://$PLACEHOLDER_HOST/$id") },
            cacheKey = { id, preferLow -> streamResolver.cacheKey(id, preferLow) },
            preferLow = { preferLowQuality || !NetworkMonitor.isWifi(applicationContext) },
        )

        // Tapping the media notification opens the app/Now Playing.
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                data = Uri.parse(DEEP_LINK_NOW_PLAYING)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA)
                        .build(),
                    true, // audio focus: calls/notifications pause and resume playback
                )
                setWakeMode(C.WAKE_MODE_NETWORK)
                setHandleAudioBecomingNoisy(true)

                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) playNext()
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) startPrefetchLoop()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        handlePlayerError(error)
                    }
                })
            }

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelName(R.string.playback_channel_name)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_notification)
        setMediaNotificationProvider(notificationProvider)

        session = MediaSession.Builder(this, player)
            .setId(PLAYBACK_SESSION_ID)
            .setSessionActivity(sessionActivity)
            .setCallback(SessionCallback())
            .build()

        addSession(session!!)
        startPlaybackPersistenceLoop()
        restorePlaybackIfNeeded()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Deliberately keep playback alive when the app is swiped from Recents.
        persistPlayback()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        persistPlayback()
        prefetchJob?.cancel()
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
            // Tapping Play on a song that failed with a stream error retries
            // with a fresh /get-stream instead of replaying the stale failure.
            if (playerCommand == Player.COMMAND_PLAY_PAUSE && !player.isPlaying) {
                player.currentMediaItem?.mediaId?.let { mediaId ->
                    if (lastErrorMediaId == mediaId) {
                        lastErrorMediaId = null
                        invalidateStream(mediaId)
                    }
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
                    queue.toggleShuffle()
                    syncQueueModes()
                }

                COMMAND_CYCLE_REPEAT -> {
                    queue.cycleRepeat()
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
                        if (!args.getBoolean(EXTRA_PLAYING, true)) player.pause()
                    }
                }

                COMMAND_MOVE_QUEUE -> {
                    queue.move(
                        from = args.getInt(EXTRA_FROM_INDEX, -1),
                        to = args.getInt(EXTRA_TO_INDEX, -1),
                    )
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

        val url = try {
            streamResolver.resolvedUrl(videoId)
        } catch (e: Exception) {
            throw IOException("Could not resolve stream for $videoId", e)
        }
        return dataSpec.withUri(Uri.parse(url))
    }

    private fun buildMediaItem(song: Song): MediaItem {
        val preferLow = preferLowQuality || !NetworkMonitor.isWifi(applicationContext)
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
            preferLowQuality || !NetworkMonitor.isWifi(applicationContext),
        )
        return runCatching { cache.isCached(key, 0L, 1L) }.getOrDefault(false)
    }

    private fun invalidateStream(videoId: String) {
        streamResolver.invalidate(videoId)
        if (::cache.isInitialized) {
            val preferLow = preferLowQuality || !NetworkMonitor.isWifi(applicationContext)
            runCatching {
                cache.getCachedSpans(streamResolver.cacheKey(videoId, preferLow))
                    .forEach { cache.removeSpan(it) }
            }
        }
    }

    private fun resolveAndPlay(song: Song) {
        selectionGeneration += 1
        val generation = selectionGeneration
        selectionResolveJob?.cancel()
        prefetchJob?.cancel()
        lastErrorMediaId = null
        PendingPlayerSelection.song = song

        // A cached song needs no /get-stream call at all: CacheDataSource can
        // serve it straight from disk with the stable customCacheKey.
        if (isAudioCached(song.videoId)) {
            PendingPlayerSelection.song = null
            restoredPlayback = true
            player.setMediaItem(buildMediaItem(song))
            player.prepare()
            player.play()
            startPrefetchLoop()
            return
        }

        // Keep the current ExoPlayer item audible while the newly selected
        // track's short-lived URL is fetched, matching the PWA's load-then-swap flow.
        selectionResolveJob = serviceScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                runCatching { streamResolver.resolvedUrl(song.videoId) }
            }
            if (generation != selectionGeneration) return@launch
            if (resolved.isFailure) {
                PendingPlayerSelection.song = null
                lastErrorMediaId = song.videoId
                showStreamError(song.videoId)
                return@launch
            }
            PendingPlayerSelection.song = null
            lastErrorMediaId = null
            restoredPlayback = true
            player.setMediaItem(buildMediaItem(song))
            player.prepare()
            player.play()
            startPrefetchLoop()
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
        PlayerQueueModeUi.update(queue.shuffle, queue.repeat)
        player.shuffleModeEnabled = queue.shuffle
        // The service owns repeat/queue advancement because ExoPlayer holds one
        // item at a time; expose the mode through PlayerQueueModeUi for controls.
        player.repeatMode = Player.REPEAT_MODE_OFF
    }

    private var radioPendingFor: String? = null

    private fun playNext(userInitiated: Boolean = false) {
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
            player.seekTo(0)
            return
        }
        val index = queue.previousIndex() ?: return
        queue.moveTo(index)
        queue.current()?.let(::resolveAndPlay)
    }

    private fun startPrefetchLoop() {
        prefetchJob?.cancel()
        prefetchJob = serviceScope.launch {
            // Start warming the next song's audio right away, not just 30s
            // before the end, so track switches have no buffering gap.
            delay(PREFETCH_START_DELAY_MS)
            prefetchNext(force = false)
            while (isActive) {
                delay(2_000L)
                val duration = player.duration
                if (!player.isPlaying || duration == C.TIME_UNSET || duration <= 0L) continue

                if (duration - player.currentPosition <= PREFETCH_WINDOW_MS) {
                    prefetchNext(force = true)
                    break
                }
            }
        }
    }

    private suspend fun prefetchNext(force: Boolean = false) {
        val index = queue.nextIndex(userInitiated = true) ?: return
        val next = queue.snapshot().getOrNull(index) ?: return
        if (!force && isAudioCached(next.videoId)) return
        audioPrefetcher.prefetch(next.videoId)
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
            if (state?.playing == true) player.play() else player.pause()
            restoredPlayback = true
            if (player.isPlaying) startPrefetchLoop()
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
        val recoverable = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
        if (!recoverable) return
        val mediaId = player.currentMediaItem?.mediaId ?: return

        if (lastErrorMediaId != mediaId) {
            lastErrorMediaId = mediaId
            invalidateStream(mediaId)
            player.prepare()
            player.play()
        } else {
            showStreamError(mediaId)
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
            .setArtist("Stream unavailable — tap play to retry")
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
        player.pause()
    }
}
