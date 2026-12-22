package com.softyfy.app.ui.together

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.softyfy.app.data.api.ApiException
import com.softyfy.app.data.api.ListeningRoomDto
import com.softyfy.app.data.api.RoomPlaybackDto
import com.softyfy.app.data.local.PrefsDataStore
import com.softyfy.app.data.repository.MusicRepository
import com.softyfy.app.data.room.RoomPlaybackSnapshot
import com.softyfy.app.data.room.RoomSyncRules
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RoomViewModel(application: Application) : AndroidViewModel(application) {

    data class RoomUiState(
        val room: ListeningRoomDto? = null,
        val loading: Boolean = false,
        val connected: Boolean = false,
        val memberId: String = "",
        val error: String? = null,
    )

    data class RoomRemoteEvent(
        val playback: RoomPlaybackDto,
        val serverTimeMs: Long,
    )

    private val prefs = PrefsDataStore(application.applicationContext)
    private val repository = MusicRepository()

    private val _state = MutableStateFlow(RoomUiState())
    val state: StateFlow<RoomUiState> = _state.asStateFlow()

    private val _remoteEvents = MutableSharedFlow<RoomRemoteEvent>(replay = 1, extraBufferCapacity = 4)
    val remoteEvents: SharedFlow<RoomRemoteEvent> = _remoteEvents.asSharedFlow()

    private var pollJob: Job? = null
    @Volatile private var appForeground = true
    @Volatile private var lastAppliedVersion = 0
    @Volatile private var lastEcho: RoomSyncRules.LocalEcho? = null

    init {
        viewModelScope.launch {
            val member = memberId()
            _state.update { it.copy(memberId = member) }
            val savedCode = prefs.getActiveRoomCode()?.let(RoomSyncRules::normalizeCode).orEmpty()
            if (savedCode.length != 5) return@launch
            _state.update { it.copy(loading = true) }
            runCatching { repository.fetchRoom(savedCode, member) }
                .onSuccess { room ->
                    _state.update { it.copy(room = room, loading = false, connected = true, error = null) }
                    startPolling(room.code)
                    room.playback?.let { playback ->
                        lastAppliedVersion = playback.version
                        _remoteEvents.tryEmit(RoomRemoteEvent(playback, room.serverTime))
                    }
                }
                .onFailure { error ->
                    prefs.setActiveRoomCode(null)
                    _state.update { it.copy(room = null, loading = false, connected = false, error = error.message) }
                }
        }
    }

    fun createRoom() = changeRoom { repository.createRoom(memberId()) }

    fun joinRoom(rawCode: String) {
        val code = RoomSyncRules.normalizeCode(rawCode)
        if (code.length != 5) {
            _state.update { it.copy(error = "Enter a 5-digit room code") }
            return
        }
        changeRoom {
            val member = memberId()
            val previousCode = _state.value.room?.code ?: prefs.getActiveRoomCode()
            if (!previousCode.isNullOrBlank() && previousCode != code) {
                runCatching { repository.leaveRoom(previousCode, member) }
            }
            repository.joinRoom(code, member)
        }
    }

    fun setAppForeground(foreground: Boolean) {
        if (appForeground == foreground) return
        appForeground = foreground
        _state.value.room?.code?.let(::startPolling)
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun leaveRoom() {
        val code = _state.value.room?.code
        stopPolling()
        _state.value = RoomUiState()
        viewModelScope.launch {
            prefs.setActiveRoomCode(null)
            if (code.isNullOrBlank()) return@launch
            runCatching { repository.leaveRoom(code, memberId()) }
                .onFailure {
                    _state.update { state -> state.copy(error = it.message ?: "Could not leave room") }
                }
        }
    }

    fun publish(snapshot: RoomPlaybackSnapshot) {
        val code = _state.value.room?.code ?: return
        viewModelScope.launch {
            val member = memberId()
            runCatching { repository.publishRoomPlayback(code, member, snapshot) }
                .onSuccess { room ->
                    room.playback?.let { lastAppliedVersion = maxOf(lastAppliedVersion, it.version) }
                    _state.update { it.copy(room = room, error = null) }
                }
                .onFailure { error ->
                    _state.update { it.copy(connected = false, error = error.message ?: "Could not sync playback") }
                }
        }
    }

    /** Call right before applying a remote change so its player echo is ignored. */
    fun markRemoteApplied(event: RoomRemoteEvent) {
        val expected = RoomSyncRules.expectedPosition(event.playback, event.serverTimeMs)
        lastEcho = RoomSyncRules.LocalEcho(
            trackId = event.playback.track?.id.orEmpty(),
            playing = event.playback.playing,
            position = expected,
            appliedAtMs = System.currentTimeMillis(),
        )
    }

    fun shouldSuppressPublish(trackId: String, playing: Boolean, position: Double): Boolean =
        RoomSyncRules.isEcho(lastEcho, trackId, playing, position, System.currentTimeMillis())

    private suspend fun memberId(): String = prefs.getOrCreateMemberId()

    private fun changeRoom(block: suspend () -> ListeningRoomDto) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val member = memberId()
            runCatching { block() }
                .onSuccess { room ->
                    lastAppliedVersion = 0
                    lastEcho = null
                    _state.update { it.copy(room = room, loading = false, error = null) }
                    prefs.setActiveRoomCode(room.code)
                    _state.update { it.copy(connected = true, memberId = member) }
                    startPolling(room.code)
                    room.playback?.let { playback ->
                        lastAppliedVersion = playback.version
                        _remoteEvents.tryEmit(RoomRemoteEvent(playback, room.serverTime))
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(loading = false, error = error.message ?: "Room request failed") }
                }
        }
    }

    private fun startPolling(code: String) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            val member = memberId()
            while (isActive) {
                delay(if (appForeground) 2_500L else RoomSyncRules.POLL_INTERVAL_MS)
                runCatching { repository.fetchRoom(code, member) }
                    .onSuccess { room ->
                        _state.update { it.copy(room = room, connected = true, error = null) }
                        val playback = room.playback ?: return@onSuccess
                        val initial = lastAppliedVersion == 0
                        if (RoomSyncRules.shouldApply(playback, member, lastAppliedVersion, initial)) {
                            lastAppliedVersion = playback.version
                            _remoteEvents.tryEmit(RoomRemoteEvent(playback, room.serverTime))
                        } else if (playback.version > lastAppliedVersion) {
                            // Our own publish came back; just advance the marker.
                            lastAppliedVersion = playback.version
                        }
                    }
                    .onFailure { error ->
                        _state.update { it.copy(connected = false, error = error.message ?: "Room sync failed") }
                        if (error is ApiException && error.code == 404) {
                            stopPolling()
                            prefs.setActiveRoomCode(null)
                            _state.update { it.copy(room = null, connected = false) }
                        }
                    }
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
        lastAppliedVersion = 0
        lastEcho = null
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }
}
