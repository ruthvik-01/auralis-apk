package com.auralis.app.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Manages JWT token and user session via SharedPreferences.
 *
 * Sessions remain valid for [SESSION_EXPIRY_DAYS] days (60) without any
 * activity.  Each time [getToken] or [touchSession] is called the
 * "last active" timestamp is refreshed, effectively keeping the session
 * alive as long as the user opens the app within the window.
 */
class TokenManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Save JWT token after successful login */
    fun saveToken(token: String) {
        prefs.edit {
            putString(KEY_TOKEN, token)
            putLong(KEY_LAST_ACTIVE, System.currentTimeMillis())
        }
    }

    /**
     * Retrieve stored JWT token, or null if not logged in / session expired.
     * Also refreshes the "last active" timestamp on every successful read.
     */
    fun getToken(): String? {
        val token = prefs.getString(KEY_TOKEN, null) ?: return null
        if (isSessionExpired()) {
            logout()
            return null
        }
        touchSession()
        return token
    }

    /** Save user ID */
    fun saveUserId(userId: String) {
        prefs.edit { putString(KEY_USER_ID, userId) }
    }

    /** Retrieve user ID */
    fun getUserId(): String? = prefs.getString(KEY_USER_ID, null)

    /** Save user email */
    fun saveEmail(email: String) {
        prefs.edit { putString(KEY_EMAIL, email) }
    }

    /** Retrieve user email */
    fun getEmail(): String? = prefs.getString(KEY_EMAIL, null)

    /** Save display name */
    fun saveUsername(name: String) {
        prefs.edit { putString(KEY_USERNAME, name) }
    }

    /** Retrieve display name */
    fun getUsername(): String? = prefs.getString(KEY_USERNAME, null)

    /** Check if user is logged in (has a valid, non-expired token) */
    fun isLoggedIn(): Boolean = getToken() != null

    /** Refresh the last-active timestamp to extend the session */
    fun touchSession() {
        prefs.edit { putLong(KEY_LAST_ACTIVE, System.currentTimeMillis()) }
    }

    /** Clear all auth data — effectively a logout */
    fun logout() {
        prefs.edit {
            remove(KEY_TOKEN)
            remove(KEY_USER_ID)
            remove(KEY_EMAIL)
            remove(KEY_USERNAME)
            remove(KEY_LAST_ACTIVE)
        }
    }

    /** Returns true when the session has been inactive beyond the allowed window */
    private fun isSessionExpired(): Boolean {
        val lastActive = prefs.getLong(KEY_LAST_ACTIVE, 0L)
        if (lastActive == 0L) return false          // legacy — never tracked
        val elapsed = System.currentTimeMillis() - lastActive
        return elapsed > SESSION_EXPIRY_MS
    }

    companion object {
        private const val PREFS_NAME = "echo_auth_prefs"
        private const val KEY_TOKEN = "jwt_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "user_email"
        private const val KEY_USERNAME = "user_display_name"
        private const val KEY_LAST_ACTIVE = "last_active_timestamp"

        /** Session stays valid for 50 days without activity */
        private const val SESSION_EXPIRY_DAYS = 50L
        private const val SESSION_EXPIRY_MS = SESSION_EXPIRY_DAYS * 24 * 60 * 60 * 1000L
    }
}
