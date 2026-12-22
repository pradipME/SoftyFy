package com.softyfy.app.ui.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.softyfy.app.data.local.PrefsDataStore
import com.softyfy.app.data.model.Song
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PrefsDataStore(application.applicationContext)

    val favorites: StateFlow<List<Song>> = prefs.favoriteSongs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    val history: StateFlow<List<Song>> = prefs.history.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    fun toggleFavorite(song: Song) {
        viewModelScope.launch { prefs.toggleFavorite(song) }
    }

    fun clearHistory() {
        viewModelScope.launch { prefs.clearHistory() }
    }

    fun recordPlay(song: Song) {
        viewModelScope.launch { prefs.recordPlay(song) }
    }
}
