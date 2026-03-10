package com.auralis.app.ui.playlist.save

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.auralis.app.R
import dev.brahmkshatriya.echo.common.Extension
import dev.brahmkshatriya.echo.common.clients.AlbumClient
import dev.brahmkshatriya.echo.common.clients.PlaylistClient
import dev.brahmkshatriya.echo.common.clients.PlaylistEditClient
import dev.brahmkshatriya.echo.common.clients.PlaylistEditorListenerClient
import dev.brahmkshatriya.echo.common.clients.RadioClient
import dev.brahmkshatriya.echo.common.models.Album
import dev.brahmkshatriya.echo.common.models.EchoMediaItem
import dev.brahmkshatriya.echo.common.models.Feed.Companion.loadAll
import dev.brahmkshatriya.echo.common.models.Message
import dev.brahmkshatriya.echo.common.models.Playlist
import dev.brahmkshatriya.echo.common.models.Radio
import dev.brahmkshatriya.echo.common.models.Track
import com.auralis.app.di.App
import com.auralis.app.extensions.ExtensionLoader
import com.auralis.app.extensions.ExtensionUtils.getAs
import com.auralis.app.extensions.ExtensionUtils.getExtension
import com.auralis.app.extensions.ExtensionUtils.getExtensionOrThrow
import com.auralis.app.extensions.ExtensionUtils.isClient
import com.auralis.app.extensions.builtin.offline.OfflineExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SaveToPlaylistViewModel(
    private val extensionId: String,
    private val item: EchoMediaItem,
    private val app: App,
    extensionLoader: ExtensionLoader,
) : ViewModel() {

    private val extensions = extensionLoader.music
    private val extensionFlow = MutableStateFlow<Extension<*>?>(null)

    sealed class SaveState {
        data object Initial : SaveState()
        data object LoadingTracks : SaveState()
        data class LoadingPlaylist(val playlist: Playlist) : SaveState()
        data class Saving(val playlist: Playlist, val tracks: List<Track>) : SaveState()
        data class Saved(val success: Boolean) : SaveState()
    }

    val saveFlow = MutableStateFlow<SaveState>(SaveState.Initial)
    fun saveTracks() = viewModelScope.launch(Dispatchers.IO) {
        saveFlow.value = SaveState.LoadingTracks
        val result = runCatching {
            val extension = extensionFlow.value!!
            val playlists = when (val state = playlistsFlow.value) {
                is PlaylistState.Loaded -> state.list!!.mapNotNull { if (it.second) it.first else null }
                else -> throw IllegalStateException("Playlists not loaded")
            }
            if (playlists.isEmpty()) return@runCatching false
            saveFlow.value = SaveState.LoadingTracks
            val tracks = when (item) {
                is Album ->
                    extension.getAs<AlbumClient, List<Track>> { loadTracks(item)?.loadAll().orEmpty() }

                is Playlist ->
                    extension.getAs<PlaylistClient, List<Track>> { loadTracks(item).loadAll() }

                is Radio ->
                    extension.getAs<RadioClient, List<Track>> { loadTracks(item).loadAll() }

                is Track -> Result.success(listOf(item))
                else -> null
            }?.getOrThrow().orEmpty()
            if (tracks.isEmpty()) return@runCatching false

            playlists.forEach { playlist ->
                extension.getAs<PlaylistEditClient, Unit> {
                    saveFlow.value = SaveState.LoadingPlaylist(playlist)
                    val loaded = loadPlaylist(playlist)
                    check(loaded.isEditable)
                    val playlistTracks = loadTracks(loaded).loadAll()
                    saveFlow.value = SaveState.Saving(loaded, tracks)
                    val listener = this as? PlaylistEditorListenerClient
                    listener?.onEnterPlaylistEditor(loaded, playlistTracks)
                    addTracksToPlaylist(loaded, playlistTracks, playlistTracks.size, tracks)
                    listener?.onExitPlaylistEditor(loaded, playlistTracks + tracks)
                }.getOrThrow()
            }
            val message =
                if (playlists.size != 1) app.context.getString(R.string.saved_to_playlists)
                else app.context.getString(R.string.saved_to_x, playlists.first().title)
            app.messageFlow.emit(Message(message))
            true
        }.getOrElse {
            app.throwFlow.emit(it)
            false
        }
        saveFlow.value = SaveState.Saved(result)
    }

    sealed class PlaylistState {
        data object Initial : PlaylistState()
        data object Loading : PlaylistState()
        data class Loaded(val list: List<Pair<Playlist, Boolean>>?) : PlaylistState()
    }

    val playlistsFlow = MutableStateFlow<PlaylistState>(PlaylistState.Initial)
    private suspend fun loadPlaylists(): List<Pair<Playlist, Boolean>> {
        val extension = extensions.getExtensionOrThrow(extensionId)
        val track = item as? Track
        // Fall back to OfflineExtension when current extension doesn't support PlaylistEditClient
        if (!extension.isClient<PlaylistEditClient>()) {
            val offlineExt = extensions.value.find { it.id == OfflineExtension.metadata.id }
            if (offlineExt != null) {
                extensionFlow.value = offlineExt
                return offlineExt.getAs<PlaylistEditClient, List<Pair<Playlist, Boolean>>> {
                    listEditablePlaylists(track)
                }.getOrThrow()
            }
        }
        extensionFlow.value = extension
        return extension.getAs<PlaylistEditClient, List<Pair<Playlist, Boolean>>> {
            listEditablePlaylists(track)
        }.getOrThrow()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            playlistsFlow.value = PlaylistState.Loading
            val result = runCatching { loadPlaylists() }.getOrElse {
                app.throwFlow.emit(it)
                null
            }
            playlistsFlow.value = PlaylistState.Loaded(result)
        }
    }

    fun togglePlaylist(playlist: Playlist) {
        val state = playlistsFlow.value
        if (state !is PlaylistState.Loaded) return
        val newList = state.list?.toMutableList() ?: return
        val index = newList.indexOfFirst { it.first.id == playlist.id }
        if (index == -1) return
        newList[index] = newList[index].copy(second = !newList[index].second)
        playlistsFlow.value = PlaylistState.Loaded(newList)
    }

    fun toggleAll(selected: Boolean) {
        val state = playlistsFlow.value
        if (state !is PlaylistState.Loaded) return
        val newList = state.list?.map { it.copy(second = selected) } ?: return
        playlistsFlow.value = PlaylistState.Loaded(newList)
    }

    init {
        viewModelScope.launch {
            extensions.collectLatest {
                extensionFlow.value = extensions.getExtension(extensionId)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            refresh()
        }
    }
}