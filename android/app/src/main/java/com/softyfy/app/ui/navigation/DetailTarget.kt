package com.softyfy.app.ui.navigation

sealed class DetailTarget {
    data class Artist(val browseId: String, val title: String = "") : DetailTarget()
    data class Album(val browseId: String, val title: String = "") : DetailTarget()
    data class Playlist(val browseId: String, val title: String = "") : DetailTarget()

    val label: String
        get() = when (this) {
            is Artist -> title.ifBlank { "Artist" }
            is Album -> title.ifBlank { "Album" }
            is Playlist -> title.ifBlank { "Playlist" }
        }
}
