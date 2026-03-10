package com.auralis.app.playback.listener

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import dev.brahmkshatriya.echo.common.models.ImageHolder
import com.auralis.app.playback.MediaItemUtils.track
import com.auralis.app.playback.PlayerState
import com.auralis.app.soundcapsule.PlayTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Player.Listener that bridges Media3 playback events to the Sound
 * Capsule [PlayTracker], which reports 30-second plays to Supabase.
 *
 * Observes [PlayerState.Current] to detect track changes and
 * start/stop the 30-second timer accordingly.
 */
class SoundCapsuleListener(
    context: Context,
    private val scope: CoroutineScope,
    private val currentFlow: MutableStateFlow<PlayerState.Current?>
) : Player.Listener {

    private val playTracker = PlayTracker(context)

    init {
        // React to current track changes
        scope.launch {
            currentFlow
                .map { it?.mediaItem?.takeIf { _ -> it.isLoaded } }
                .distinctUntilChanged()
                .collectLatest { mediaItem ->
                    if (mediaItem != null) {
                        startTracking(mediaItem)
                    } else {
                        playTracker.stopTracking()
                    }
                }
        }
    }

    private fun startTracking(mediaItem: MediaItem) {
        try {
            val track = mediaItem.track
            val songId = track.id
            val songTitle = track.title
            val artist = track.artists.joinToString(", ") { it.name }
            val imageUrl = when (val cover = track.cover) {
                is ImageHolder.NetworkRequestImageHolder -> cover.request.url
                else -> ""
            }
            playTracker.startTracking(songId, songTitle, artist, imageUrl)
        } catch (_: Exception) {
            // Metadata not available yet; ignore
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (!isPlaying) {
            // Don't stop tracking on pause — PlayTracker's handler will
            // fire if 30s were already reached. A pause doesn't invalidate it.
            // Only stopTracking when the track actually changes (handled by flow).
        }
    }
}
