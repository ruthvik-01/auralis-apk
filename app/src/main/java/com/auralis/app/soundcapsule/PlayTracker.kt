package com.auralis.app.soundcapsule

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.auralis.app.api.FirebaseProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Tracks song playback and reports to Firebase once a song
 * has been playing for at least [THRESHOLD_MS] milliseconds (30 s).
 *
 * Usage:
 *   1. Call [startTracking] when a new song begins playback.
 *   2. Call [stopTracking] when playback stops or the song changes.
 *
 * The tracker uses a Handler-based timer rather than a coroutine delay
 * so it can be trivially cancelled without scope management.
 */
class PlayTracker(private val context: Context) {

    companion object {
        private const val TAG = "PlayTracker"
        private const val THRESHOLD_MS = 30_000L   // 30 seconds
        private const val REPORT_DURATION = 30      // seconds sent to database
    }

    private val handler = Handler(Looper.getMainLooper())
    private var pendingRunnable: Runnable? = null

    // state
    private var currentSongId: String? = null
    private var currentSongTitle: String? = null
    private var currentArtist: String? = null
    private var currentImageUrl: String? = null
    private var reported = false

    /**
     * Begin tracking a new song.
     *
     * @param songId    Unique ID for the song.
     * @param songTitle Display title of the song.
     * @param artist    Artist name.
     * @param imageUrl  Cover image URL (optional).
     */
    fun startTracking(songId: String, songTitle: String, artist: String, imageUrl: String = "") {
        // If same song is already being tracked, do nothing
        if (songId == currentSongId && !reported) return

        stopTracking()

        currentSongId = songId
        currentSongTitle = songTitle
        currentArtist = artist
        currentImageUrl = imageUrl
        reported = false

        val runnable = Runnable { reportPlay() }
        pendingRunnable = runnable
        handler.postDelayed(runnable, THRESHOLD_MS)

        Log.d(TAG, "Tracking started for $songId — \"$songTitle\" by $artist")
    }

    /** Cancel any pending report (e.g. song changed before 30 s). */
    fun stopTracking() {
        pendingRunnable?.let { handler.removeCallbacks(it) }
        pendingRunnable = null
        currentSongId = null
        currentSongTitle = null
        currentArtist = null
        currentImageUrl = null
        reported = false
    }

    private fun reportPlay() {
        val songId = currentSongId ?: return
        val songTitle = currentSongTitle ?: ""
        val artist = currentArtist ?: return
        val imageUrl = currentImageUrl ?: ""
        if (reported) return

        reported = true

        CoroutineScope(Dispatchers.IO).launch {
            try {
                FirebaseProvider.trackPlay(context, songId, songTitle, artist, REPORT_DURATION, imageUrl)
                Log.d(TAG, "Play reported for $songId")
            } catch (e: Exception) {
                Log.e(TAG, "Report error", e)
            }
        }
    }
}
