package com.auralis.app.extensions.builtin.lyrics

import com.auralis.app.BuildConfig
import dev.brahmkshatriya.echo.common.clients.ExtensionClient
import dev.brahmkshatriya.echo.common.clients.LyricsClient
import dev.brahmkshatriya.echo.common.helpers.PagedData
import dev.brahmkshatriya.echo.common.models.ExtensionType
import dev.brahmkshatriya.echo.common.models.Feed
import dev.brahmkshatriya.echo.common.models.Feed.Companion.toFeed
import dev.brahmkshatriya.echo.common.models.ImportType
import dev.brahmkshatriya.echo.common.models.Lyrics
import dev.brahmkshatriya.echo.common.models.Metadata
import dev.brahmkshatriya.echo.common.models.Track
import dev.brahmkshatriya.echo.common.settings.Setting
import dev.brahmkshatriya.echo.common.settings.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/**
 * Built-in lyrics extension that fetches lyrics from LRCLIB (https://lrclib.net).
 * LRCLIB is a free, open-source lyrics API that requires no API key.
 * Supports both synced (timed) and plain lyrics.
 */
class LrcLibLyricsExtension : ExtensionClient, LyricsClient {

    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }
    private var settings: Settings? = null

    companion object {
        private const val BASE_URL = "https://lrclib.net/api"

        val metadata = Metadata(
            className = "LrcLibLyricsExtension",
            path = "",
            importType = ImportType.BuiltIn,
            type = ExtensionType.LYRICS,
            id = "echo-lrclib-lyrics",
            name = "LrcLib Lyrics",
            description = "Fetches synced and plain lyrics from LRCLIB.",
            version = "v${BuildConfig.VERSION_CODE}",
            author = "Auralis",
            icon = null,
        )
    }

    override suspend fun getSettingItems(): List<Setting> = emptyList()
    override fun setSettings(settings: Settings) {
        this.settings = settings
    }

    override suspend fun searchTrackLyrics(clientId: String, track: Track): Feed<Lyrics> {
        val title = track.title.trim()
        val artist = track.artists.firstOrNull()?.name?.trim().orEmpty()

        val results = mutableListOf<Lyrics>()

        // Try exact match first (by track name + artist + duration)
        val durationSecs = (track.duration?.div(1000))?.takeIf { it > 0 }
        if (artist.isNotEmpty() && durationSecs != null) {
            try {
                val getUrl = "$BASE_URL/get?" +
                        "track_name=${encode(title)}" +
                        "&artist_name=${encode(artist)}" +
                        "&duration=$durationSecs"
                val response = fetch(getUrl)
                if (response != null) {
                    parseLyricsResult(response)?.let { results.add(it) }
                }
            } catch (_: Exception) { }
        }

        // Also search broadly
        try {
            val query = if (artist.isNotEmpty()) "$title $artist" else title
            val searchUrl = "$BASE_URL/search?q=${encode(query)}"
            val response = fetch(searchUrl)
            if (response != null) {
                val array = json.decodeFromString<JsonArray>(response)
                for (element in array) {
                    val obj = element.jsonObject
                    parseLyricsResult(obj)?.let { parsed ->
                        // Avoid duplicates from exact match
                        if (results.none { it.id == parsed.id }) {
                            results.add(parsed)
                        }
                    }
                }
            }
        } catch (_: Exception) { }

        return results.toFeed()
    }

    override suspend fun loadLyrics(lyrics: Lyrics): Lyrics {
        // If lyrics already have content, return as-is
        if (lyrics.lyrics != null) return lyrics

        // Fetch by ID
        try {
            val url = "$BASE_URL/get/${lyrics.id}"
            val response = fetch(url)
            if (response != null) {
                val obj = json.decodeFromString<JsonObject>(response)
                return parseLyricsResult(obj) ?: lyrics
            }
        } catch (_: Exception) { }

        return lyrics
    }

    private fun parseLyricsResult(jsonString: String): Lyrics? {
        return try {
            val obj = json.decodeFromString<JsonObject>(jsonString)
            parseLyricsResult(obj)
        } catch (_: Exception) { null }
    }

    private fun parseLyricsResult(obj: JsonObject): Lyrics? {
        val id = obj["id"]?.jsonPrimitive?.content ?: return null
        val trackName = obj["trackName"]?.jsonPrimitive?.content ?: "Unknown"
        val artistName = obj["artistName"]?.jsonPrimitive?.content
        val syncedLyrics = obj["syncedLyrics"]?.jsonPrimitive?.content
        val plainLyrics = obj["plainLyrics"]?.jsonPrimitive?.content

        val lyric = when {
            !syncedLyrics.isNullOrBlank() -> parseSyncedLyrics(syncedLyrics)
            !plainLyrics.isNullOrBlank() -> Lyrics.Simple(plainLyrics)
            else -> null
        }

        return Lyrics(
            id = id,
            title = trackName,
            subtitle = artistName,
            lyrics = lyric
        )
    }

    /**
     * Parses LRC-format synced lyrics into timed lyric items.
     * Format: [mm:ss.xx] lyrics text
     */
    private fun parseSyncedLyrics(lrc: String): Lyrics.Timed {
        val lines = lrc.lines()
        val items = mutableListOf<Lyrics.Item>()
        val timeRegex = Regex("""\[(\d{2}):(\d{2})\.(\d{2,3})](.*)""")

        for (line in lines) {
            val match = timeRegex.matchEntire(line.trim()) ?: continue
            val (mins, secs, millis, text) = match.destructured
            val startMs = mins.toLong() * 60_000 +
                    secs.toLong() * 1_000 +
                    millis.padEnd(3, '0').toLong()
            items.add(Lyrics.Item(text = text.trim(), startTime = startMs, endTime = 0))
        }

        // Fill end times: each line's endTime = next line's startTime
        for (i in 0 until items.size - 1) {
            items[i] = items[i].copy(endTime = items[i + 1].startTime)
        }
        // Last item gets a generous end time
        if (items.isNotEmpty()) {
            items[items.lastIndex] = items.last().copy(endTime = items.last().startTime + 10_000)
        }

        return Lyrics.Timed(list = items, fillTimeGaps = true)
    }

    private fun fetch(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Auralis/${BuildConfig.VERSION_NAME}")
            .get()
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) return null
        return response.body?.string()
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8")
}
