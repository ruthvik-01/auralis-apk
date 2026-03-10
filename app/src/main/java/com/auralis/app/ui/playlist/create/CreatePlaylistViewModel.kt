package com.auralis.app.ui.playlist.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.brahmkshatriya.echo.common.clients.PlaylistEditClient
import dev.brahmkshatriya.echo.common.models.Playlist
import com.auralis.app.di.App
import com.auralis.app.extensions.ExtensionLoader
import com.auralis.app.extensions.ExtensionUtils.getIf
import com.auralis.app.extensions.ExtensionUtils.isClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class CreatePlaylistViewModel(
    val app: App,
    val extensionLoader: ExtensionLoader,
) : ViewModel() {
    val createPlaylistStateFlow =
        MutableStateFlow<CreateState>(CreateState.CreatePlaylist)
    fun createPlaylist(title: String, desc: String?) {
        val currentExt = extensionLoader.current.value ?: return
        createPlaylistStateFlow.value = CreateState.Creating
        viewModelScope.launch(Dispatchers.IO) {
            // Use current extension (UnifiedExtension) which delegates to its own DB
            val supportsEdit = currentExt.isClient<PlaylistEditClient>()
            if (supportsEdit) {
                val playlist = currentExt.getIf<PlaylistEditClient, Playlist>(app.throwFlow) {
                    createPlaylist(title, desc)
                }
                createPlaylistStateFlow.value = CreateState.PlaylistCreated(currentExt.id, playlist)
            } else {
                createPlaylistStateFlow.value = CreateState.PlaylistCreated(currentExt.id, null)
            }
        }
    }
}