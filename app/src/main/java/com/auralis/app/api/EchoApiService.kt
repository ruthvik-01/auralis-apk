package com.auralis.app.api

import com.auralis.app.api.models.LoginRequest
import com.auralis.app.api.models.LoginResponse
import com.auralis.app.api.models.TrackPlayRequest
import com.auralis.app.api.models.TrackPlayResponse
import com.auralis.app.api.models.UserStatsResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * Retrofit service interface for the Echo backend API.
 */
interface EchoApiService {

    /** Authenticate the user and receive a JWT. */
    @POST("login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    /** Report a song play (called after 30 s of playback). */
    @POST("track-play")
    suspend fun trackPlay(@Body request: TrackPlayRequest): Response<TrackPlayResponse>

    /** Fetch the user's Sound Capsule listening statistics. */
    @GET("user/stats")
    suspend fun getUserStats(): Response<UserStatsResponse>
}
