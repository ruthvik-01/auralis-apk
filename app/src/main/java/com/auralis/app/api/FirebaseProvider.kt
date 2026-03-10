package com.auralis.app.api

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Singleton wrapper around Firebase Auth and Realtime Database.
 *
 * Replaces the previous Supabase-based provider. All data is stored in
 * Firebase Realtime Database under the authenticated user's UID.
 *
 * Database structure:
 *   /listening_history/{uid}/{pushId}  — raw per-play records
 *   /song_stats/{uid}/{songId}         — aggregated play counts
 *   /user_playlists/{uid}/{pushId}     — playlist metadata
 *   /user_playlist_tracks/{uid}/{playlistId}/{pushId} — tracks in playlists
 */
object FirebaseProvider {

    private const val DB_URL = "https://auralis-dfd64-default-rtdb.firebaseio.com"

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val database: FirebaseDatabase get() = FirebaseDatabase.getInstance(DB_URL)

    // ── Auth helpers ──

    suspend fun signIn(context: Context, email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    suspend fun signUp(context: Context, email: String, password: String) {
        auth.createUserWithEmailAndPassword(email, password).await()
    }

    suspend fun signInWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential).await()
    }

    fun isLoggedIn(context: Context): Boolean {
        return auth.currentUser != null
    }

    fun getUserId(context: Context): String? {
        return auth.currentUser?.uid
    }

    fun getAccessToken(context: Context): String? {
        // Firebase handles token refresh internally; return uid as session identifier
        return auth.currentUser?.uid
    }

    suspend fun signOut(context: Context) {
        auth.signOut()
    }

    suspend fun resetPassword(context: Context, email: String) {
        auth.sendPasswordResetEmail(email).await()
    }

    fun reset() {
        // No client to tear down — Firebase SDK manages its own lifecycle
    }

    // ── Database helpers ──

    /**
     * Insert a row into listening_history and upsert song_stats.
     */
    suspend fun trackPlay(
        context: Context,
        songId: String,
        songTitle: String,
        artist: String,
        duration: Int,
        imageUrl: String = ""
    ) {
        val uid = getUserId(context) ?: return
        val db = database.reference

        // 1. Push to listening_history
        val historyRef = db.child("listening_history").child(uid).push()
        val historyData = mapOf(
            "song_id" to songId,
            "song_title" to songTitle,
            "artist" to artist,
            "duration" to duration,
            "created_at" to com.google.firebase.database.ServerValue.TIMESTAMP
        )
        historyRef.setValue(historyData).await()

        // 2. Upsert song_stats
        val statRef = db.child("song_stats").child(uid).child(songId)
        val snapshot = statRef.get().await()
        if (snapshot.exists()) {
            val currentCount = (snapshot.child("play_count").value as? Long)?.toInt() ?: 0
            val updates = mutableMapOf<String, Any>(
                "play_count" to (currentCount + 1),
                "song_title" to songTitle,
                "artist" to artist,
                "updated_at" to com.google.firebase.database.ServerValue.TIMESTAMP
            )
            if (imageUrl.isNotBlank()) updates["image_url"] = imageUrl
            statRef.updateChildren(updates).await()
        } else {
            statRef.setValue(
                mapOf(
                    "song_id" to songId,
                    "song_title" to songTitle,
                    "artist" to artist,
                    "image_url" to imageUrl,
                    "play_count" to 1,
                    "updated_at" to com.google.firebase.database.ServerValue.TIMESTAMP
                )
            ).await()
        }
    }

    /** Fetch Sound Capsule stats for the current user. */
    suspend fun getUserStats(context: Context): UserStats {
        val uid = getUserId(context) ?: throw IllegalStateException("Not logged in")
        val db = database.reference

        // Fetch listening history
        val historySnapshot = db.child("listening_history").child(uid).get().await()
        val historyRows = mutableListOf<ListeningHistoryRow>()
        for (child in historySnapshot.children) {
            historyRows.add(
                ListeningHistoryRow(
                    userId = uid,
                    songId = child.child("song_id").value?.toString() ?: "",
                    songTitle = child.child("song_title").value?.toString() ?: "",
                    artist = child.child("artist").value?.toString() ?: "",
                    duration = (child.child("duration").value as? Long)?.toInt() ?: 30,
                    createdAt = child.child("created_at").value?.toString()
                )
            )
        }

        val totalMinutes = historyRows.sumOf { it.duration } / 60

        // Unique listening days & streak
        val listeningDates = historyRows.mapNotNull { row ->
            try {
                row.createdAt?.toLongOrNull()?.let { ts ->
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                        .format(java.util.Date(ts))
                }
            } catch (_: Exception) { null }
        }.distinct().sorted()

        val uniqueListeningDays = listeningDates.size
        val currentStreak = calculateStreak(listeningDates)

        // Per-day minute totals
        val dailyMinutes = historyRows
            .groupBy { row ->
                row.createdAt?.toLongOrNull()?.let { ts ->
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                        .format(java.util.Date(ts))
                } ?: ""
            }
            .filterKeys { it.isNotBlank() }
            .mapValues { (_, rows) -> rows.sumOf { it.duration } / 60 }

        // Top songs from song_stats
        val statsSnapshot = db.child("song_stats").child(uid).get().await()
        val songStatRows = mutableListOf<SongStatRow>()
        for (child in statsSnapshot.children) {
            songStatRows.add(
                SongStatRow(
                    userId = uid,
                    songId = child.child("song_id").value?.toString() ?: child.key ?: "",
                    songTitle = child.child("song_title").value?.toString() ?: "",
                    artist = child.child("artist").value?.toString() ?: "",
                    imageUrl = child.child("image_url").value?.toString() ?: "",
                    playCount = (child.child("play_count").value as? Long)?.toInt() ?: 0
                )
            )
        }

        val topSongs = songStatRows
            .sortedByDescending { it.playCount }
            .take(10)
            .map { TopSongData(it.songTitle.ifBlank { it.songId }, it.playCount, it.imageUrl) }

        // Top artists
        val artistMap = mutableMapOf<String, Int>()
        val artistImageMap = mutableMapOf<String, String>()
        songStatRows.filter { it.artist.isNotBlank() }.forEach {
            artistMap[it.artist] = (artistMap[it.artist] ?: 0) + it.playCount
            if (it.imageUrl.isNotBlank() && !artistImageMap.containsKey(it.artist)) {
                artistImageMap[it.artist] = it.imageUrl
            }
        }
        val topArtists = artistMap.entries
            .sortedByDescending { it.value }
            .take(10)
            .map { TopArtistData(it.key, it.value, artistImageMap[it.key] ?: "") }

        return UserStats(totalMinutes, topSongs, topArtists, uniqueListeningDays, currentStreak, dailyMinutes, historyRows.sortedByDescending { it.createdAt?.toLongOrNull() ?: 0L }.take(200))
    }

    /**
     * Real-time observable version of [getUserStats].
     *
     * Attaches ValueEventListeners on both `listening_history/{uid}` and
     * `song_stats/{uid}`. Whenever either node changes (e.g. a new play is
     * recorded by [PlayTracker]), the stats are recomputed and emitted.
     *
     * The listeners are automatically removed when the Flow collector is
     * cancelled (i.e. when the Activity/lifecycle scope is destroyed).
     */
    fun observeUserStats(context: Context): Flow<UserStats> = callbackFlow {
        val uid = getUserId(context) ?: throw IllegalStateException("Not logged in")
        val dbRef = database.reference

        val historyRef = dbRef.child("listening_history").child(uid)
        val statsRef = dbRef.child("song_stats").child(uid)

        // Latest snapshots — rebuild UserStats when either changes
        var latestHistory: DataSnapshot? = null
        var latestStats: DataSnapshot? = null
        var debounceJob: Job? = null
        var historyReceived = false
        var statsReceived = false

        fun rebuild() {
            if (!historyReceived || !statsReceived) return
            val histSnap = latestHistory
            val statSnap = latestStats

            debounceJob?.cancel()
            debounceJob = launch(Dispatchers.Default) {
                delay(300L) // debounce rapid successive updates

            val historyRows = mutableListOf<ListeningHistoryRow>()
            for (child in histSnap?.children ?: emptyList()) {
                historyRows.add(
                    ListeningHistoryRow(
                        userId = uid,
                        songId = child.child("song_id").value?.toString() ?: "",
                        songTitle = child.child("song_title").value?.toString() ?: "",
                        artist = child.child("artist").value?.toString() ?: "",
                        duration = (child.child("duration").value as? Long)?.toInt() ?: 30,
                        createdAt = child.child("created_at").value?.toString()
                    )
                )
            }

            val totalMinutes = historyRows.sumOf { it.duration } / 60

            val listeningDates = historyRows.mapNotNull { row ->
                try {
                    row.createdAt?.toLongOrNull()?.let { ts ->
                        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                            .format(java.util.Date(ts))
                    }
                } catch (_: Exception) { null }
            }.distinct().sorted()

            val uniqueListeningDays = listeningDates.size
            val currentStreak = calculateStreak(listeningDates)

            val dailyMinutes = historyRows
                .groupBy { row ->
                    row.createdAt?.toLongOrNull()?.let { ts ->
                        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                            .format(java.util.Date(ts))
                    } ?: ""
                }
                .filterKeys { it.isNotBlank() }
                .mapValues { (_, rows) -> rows.sumOf { it.duration } / 60 }

            val songStatRows = mutableListOf<SongStatRow>()
            for (child in statSnap?.children ?: emptyList()) {
                songStatRows.add(
                    SongStatRow(
                        userId = uid,
                        songId = child.child("song_id").value?.toString() ?: child.key ?: "",
                        songTitle = child.child("song_title").value?.toString() ?: "",
                        artist = child.child("artist").value?.toString() ?: "",
                        imageUrl = child.child("image_url").value?.toString() ?: "",
                        playCount = (child.child("play_count").value as? Long)?.toInt() ?: 0
                    )
                )
            }

            val topSongs = songStatRows
                .sortedByDescending { it.playCount }
                .take(10)
                .map { TopSongData(it.songTitle.ifBlank { it.songId }, it.playCount, it.imageUrl) }

            val artistMap = mutableMapOf<String, Int>()
            val artistImageMap = mutableMapOf<String, String>()
            songStatRows.filter { it.artist.isNotBlank() }.forEach {
                artistMap[it.artist] = (artistMap[it.artist] ?: 0) + it.playCount
                if (it.imageUrl.isNotBlank() && !artistImageMap.containsKey(it.artist)) {
                    artistImageMap[it.artist] = it.imageUrl
                }
            }
            val topArtists = artistMap.entries
                .sortedByDescending { it.value }
                .take(10)
                .map { TopArtistData(it.key, it.value, artistImageMap[it.key] ?: "") }

            trySend(UserStats(totalMinutes, topSongs, topArtists, uniqueListeningDays, currentStreak, dailyMinutes, historyRows.sortedByDescending { it.createdAt?.toLongOrNull() ?: 0L }.take(200)))
            } // end launch
        }

        val historyListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                latestHistory = snapshot
                historyReceived = true
                rebuild()
            }
            override fun onCancelled(error: DatabaseError) { /* no-op */ }
        }

        val statsListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                latestStats = snapshot
                statsReceived = true
                rebuild()
            }
            override fun onCancelled(error: DatabaseError) { /* no-op */ }
        }

        historyRef.addValueEventListener(historyListener)
        statsRef.addValueEventListener(statsListener)

        awaitClose {
            historyRef.removeEventListener(historyListener)
            statsRef.removeEventListener(statsListener)
        }
    }

    private fun calculateStreak(sortedDates: List<String>): Int {
        if (sortedDates.isEmpty()) return 0

        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val today = sdf.format(java.util.Date())
        val dateSet = sortedDates.toHashSet()

        val cal = java.util.Calendar.getInstance()
        if (!dateSet.contains(today)) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
            val yesterday = sdf.format(cal.time)
            if (!dateSet.contains(yesterday)) return 0
        }

        var streak = 0
        cal.time = sdf.parse(today) ?: return 0
        if (!dateSet.contains(today)) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }

        while (dateSet.contains(sdf.format(cal.time))) {
            streak++
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }

        return streak
    }

    /** Recently played tracks (distinct, most recent first). */
    suspend fun getRecentlyPlayed(context: Context, limit: Int = 15): List<RecentTrack> {
        val uid = getUserId(context) ?: return emptyList()
        val db = database.reference

        val snapshot = db.child("song_stats").child(uid)
            .orderByChild("updated_at")
            .limitToLast(limit)
            .get().await()

        val rows = mutableListOf<SongStatRow>()
        for (child in snapshot.children) {
            rows.add(
                SongStatRow(
                    songId = child.child("song_id").value?.toString() ?: child.key ?: "",
                    songTitle = child.child("song_title").value?.toString() ?: "",
                    artist = child.child("artist").value?.toString() ?: "",
                    imageUrl = child.child("image_url").value?.toString() ?: ""
                )
            )
        }

        return rows.reversed().map {
            RecentTrack(it.songId, it.songTitle.ifBlank { it.songId }, it.artist, it.imageUrl)
        }
    }

    // ── Data classes ──

    data class ListeningHistoryRow(
        val userId: String = "",
        val songId: String = "",
        val songTitle: String = "",
        val artist: String = "",
        val duration: Int = 30,
        val createdAt: String? = null
    )

    data class SongStatRow(
        val userId: String = "",
        val songId: String = "",
        val songTitle: String = "",
        val artist: String = "",
        val imageUrl: String = "",
        val playCount: Int = 0
    )

    data class UserStats(
        val totalMinutes: Int,
        val topSongs: List<TopSongData>,
        val topArtists: List<TopArtistData>,
        val uniqueListeningDays: Int = 1,
        val currentStreak: Int = 0,
        val dailyMinutes: Map<String, Int> = emptyMap(),
        val playHistory: List<ListeningHistoryRow> = emptyList()
    )

    data class TopSongData(val name: String, val plays: Int, val imageUrl: String = "")
    data class TopArtistData(val name: String, val plays: Int, val imageUrl: String = "")

    data class RecentTrack(
        val songId: String,
        val songTitle: String,
        val artist: String,
        val imageUrl: String = ""
    )

    // ── Playlist sync helpers ──

    data class RemotePlaylistRow(
        val id: String = "",
        val userId: String = "",
        val name: String = "",
        val description: String = "",
        val coverUrl: String = "",
        val createdAt: Any? = null,
        val updatedAt: Any? = null
    )

    data class RemotePlaylistTrackRow(
        val id: String = "",
        val userId: String = "",
        val playlistId: String = "",
        val trackId: String = "",
        val extId: String = "",
        val trackTitle: String = "",
        val artist: String = "",
        val coverUrl: String = "",
        val trackData: String = "{}",
        val sortOrder: Int = 0
    )

    /** Create a playlist in the cloud. Returns the remote playlist key. */
    suspend fun createPlaylistRemote(
        context: Context, name: String, description: String = ""
    ): String? {
        val uid = getUserId(context) ?: return null
        val db = database.reference
        val ref = db.child("user_playlists").child(uid).push()
        ref.setValue(
            mapOf(
                "name" to name,
                "description" to description,
                "cover_url" to "",
                "created_at" to com.google.firebase.database.ServerValue.TIMESTAMP,
                "updated_at" to com.google.firebase.database.ServerValue.TIMESTAMP
            )
        ).await()
        return ref.key
    }

    /** Delete a playlist from the cloud by name. */
    suspend fun deletePlaylistRemote(context: Context, name: String) {
        val uid = getUserId(context) ?: return
        val db = database.reference
        val snapshot = db.child("user_playlists").child(uid)
            .orderByChild("name").equalTo(name).get().await()
        for (child in snapshot.children) {
            val playlistId = child.key ?: continue
            // Delete tracks for this playlist
            db.child("user_playlist_tracks").child(uid).child(playlistId).removeValue().await()
            // Delete playlist
            child.ref.removeValue().await()
        }
    }

    /** Update playlist metadata in the cloud. */
    suspend fun updatePlaylistRemote(
        context: Context, oldName: String, newName: String, description: String = ""
    ) {
        val uid = getUserId(context) ?: return
        val db = database.reference
        val snapshot = db.child("user_playlists").child(uid)
            .orderByChild("name").equalTo(oldName).get().await()
        for (child in snapshot.children) {
            child.ref.updateChildren(
                mapOf<String, Any>(
                    "name" to newName,
                    "description" to description,
                    "updated_at" to com.google.firebase.database.ServerValue.TIMESTAMP
                )
            ).await()
        }
    }

    /** Add tracks to a remote playlist. */
    suspend fun addTracksToPlaylistRemote(
        context: Context, playlistName: String,
        tracks: List<TrackSyncData>
    ) {
        val uid = getUserId(context) ?: return
        val db = database.reference
        // Find playlist by name
        val playlistSnapshot = db.child("user_playlists").child(uid)
            .orderByChild("name").equalTo(playlistName).get().await()
        val playlistId = playlistSnapshot.children.firstOrNull()?.key ?: return

        for (track in tracks) {
            val trackRef = db.child("user_playlist_tracks").child(uid).child(playlistId).push()
            trackRef.setValue(
                mapOf(
                    "track_id" to track.trackId,
                    "ext_id" to track.extId,
                    "track_title" to track.title,
                    "artist" to track.artist,
                    "cover_url" to track.coverUrl,
                    "track_data" to track.data,
                    "sort_order" to track.sortOrder
                )
            ).await()
        }
    }

    /** Remove specific tracks from a remote playlist. */
    suspend fun removeTracksFromPlaylistRemote(
        context: Context, playlistName: String, trackIds: List<String>
    ) {
        val uid = getUserId(context) ?: return
        val db = database.reference
        val playlistSnapshot = db.child("user_playlists").child(uid)
            .orderByChild("name").equalTo(playlistName).get().await()
        val playlistId = playlistSnapshot.children.firstOrNull()?.key ?: return

        val tracksSnapshot = db.child("user_playlist_tracks").child(uid).child(playlistId).get().await()
        for (child in tracksSnapshot.children) {
            val trackId = child.child("track_id").value?.toString()
            if (trackId in trackIds) {
                child.ref.removeValue().await()
            }
        }
    }

    /** Fetch all playlists for the current user from cloud. */
    suspend fun getPlaylistsRemote(context: Context): List<RemotePlaylistRow> {
        val uid = getUserId(context) ?: return emptyList()
        val db = database.reference
        val snapshot = db.child("user_playlists").child(uid)
            .orderByChild("created_at").get().await()

        return snapshot.children.map { child ->
            RemotePlaylistRow(
                id = child.key ?: "",
                userId = uid,
                name = child.child("name").value?.toString() ?: "",
                description = child.child("description").value?.toString() ?: "",
                coverUrl = child.child("cover_url").value?.toString() ?: "",
                createdAt = child.child("created_at").value?.toString(),
                updatedAt = child.child("updated_at").value?.toString()
            )
        }
    }

    /** Fetch tracks for a remote playlist. */
    suspend fun getPlaylistTracksRemote(
        context: Context, playlistId: String
    ): List<RemotePlaylistTrackRow> {
        val uid = getUserId(context) ?: return emptyList()
        val db = database.reference
        val snapshot = db.child("user_playlist_tracks").child(uid).child(playlistId)
            .orderByChild("sort_order").get().await()

        return snapshot.children.map { child ->
            RemotePlaylistTrackRow(
                id = child.key ?: "",
                userId = uid,
                playlistId = playlistId,
                trackId = child.child("track_id").value?.toString() ?: "",
                extId = child.child("ext_id").value?.toString() ?: "",
                trackTitle = child.child("track_title").value?.toString() ?: "",
                artist = child.child("artist").value?.toString() ?: "",
                coverUrl = child.child("cover_url").value?.toString() ?: "",
                trackData = child.child("track_data").value?.toString() ?: "{}",
                sortOrder = (child.child("sort_order").value as? Long)?.toInt() ?: 0
            )
        }
    }

    data class TrackSyncData(
        val trackId: String,
        val extId: String,
        val title: String,
        val artist: String,
        val coverUrl: String,
        val data: String,
        val sortOrder: Int
    )
}
