package com.auralis.app.api.models

import com.google.gson.annotations.SerializedName

// ── Login ──

data class LoginRequest(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String
)

data class LoginResponse(
    @SerializedName("token") val token: String,
    @SerializedName("user_id") val userId: String
)

// ── Track Play ──

data class TrackPlayRequest(
    @SerializedName("song_id") val songId: String,
    @SerializedName("song_title") val songTitle: String,
    @SerializedName("artist") val artist: String,
    @SerializedName("duration") val duration: Int
)

data class TrackPlayResponse(
    @SerializedName("status") val status: String
)

// ── Sound Capsule / Stats ──

data class UserStatsResponse(
    @SerializedName("total_minutes") val totalMinutes: Int,
    @SerializedName("top_songs") val topSongs: List<TopSong>,
    @SerializedName("top_artists") val topArtists: List<TopArtist>
)

data class TopSong(
    @SerializedName("song") val song: String,
    @SerializedName("plays") val plays: Int
)

data class TopArtist(
    @SerializedName("artist") val artist: String,
    @SerializedName("plays") val plays: Int
)
