package com.auralis.app.extensions.builtin.test

import android.content.Context
import android.os.Environment
import dev.brahmkshatriya.echo.common.MusicExtension
import dev.brahmkshatriya.echo.common.clients.AlbumClient
import dev.brahmkshatriya.echo.common.clients.DownloadClient
import dev.brahmkshatriya.echo.common.clients.PlaylistClient
import dev.brahmkshatriya.echo.common.clients.RadioClient
import dev.brahmkshatriya.echo.common.models.Album
import dev.brahmkshatriya.echo.common.models.DownloadContext
import dev.brahmkshatriya.echo.common.models.EchoMediaItem
import dev.brahmkshatriya.echo.common.models.ExtensionType
import dev.brahmkshatriya.echo.common.models.Feed.Companion.loadAll
import dev.brahmkshatriya.echo.common.models.ImportType
import dev.brahmkshatriya.echo.common.models.Metadata
import dev.brahmkshatriya.echo.common.models.Playlist
import dev.brahmkshatriya.echo.common.models.Progress
import dev.brahmkshatriya.echo.common.models.Radio
import dev.brahmkshatriya.echo.common.models.Streamable
import dev.brahmkshatriya.echo.common.models.Track
import dev.brahmkshatriya.echo.common.providers.MusicExtensionsProvider
import dev.brahmkshatriya.echo.common.settings.Setting
import dev.brahmkshatriya.echo.common.settings.Settings
import com.auralis.app.extensions.ExtensionUtils.getAs
import com.auralis.app.utils.ContextUtils.SETTINGS_NAME
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class DownloadExtension(
    val context: Context
) : DownloadClient, MusicExtensionsProvider {

    companion object {
        val metadata = Metadata(
            "EchoDownExtension",
            "",
            ImportType.BuiltIn,
            ExtensionType.MISC,
            "echo_download",
            "EchoDown",
            "1.0.0",
            "Built-in download extension for Auralis",
            "Auralis",
        )
        const val DOWNLOAD_QUALITY = "download_quality"
    }

    override val concurrentDownloads = 2

    override suspend fun selectServer(context: DownloadContext): Streamable {
        // Pick the highest-quality streamable server
        return context.track.servers.maxByOrNull { it.quality } ?: context.track.servers.first()
    }

    override suspend fun selectSources(
        context: DownloadContext, server: Streamable.Media.Server
    ): List<Streamable.Source> {
        if (server.sources.isEmpty()) return emptyList()
        // Read quality preference
        val prefs = this.context.getSharedPreferences(SETTINGS_NAME, Context.MODE_PRIVATE)
        val quality = prefs.getString(DOWNLOAD_QUALITY, "highest") ?: "highest"
        val selected = when (quality) {
            "highest" -> server.sources.maxByOrNull { it.quality }
            "medium" -> server.sources.sortedBy { it.quality }.let { it[it.size / 2] }
            "lowest" -> server.sources.minByOrNull { it.quality }
            else -> server.sources.maxByOrNull { it.quality }
        }
        return listOfNotNull(selected ?: server.sources.first())
    }

    override suspend fun download(
        progressFlow: MutableStateFlow<Progress>,
        context: DownloadContext,
        source: Streamable.Source
    ): File = withContext(Dispatchers.IO) {
        val downloadDir = this@DownloadExtension.context
            .getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            ?: this@DownloadExtension.context.filesDir
        downloadDir.mkdirs()

        val safeTitle = (context.track.title ?: context.track.id)
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .take(100)
        val fileName = "${safeTitle}_${source.id.hashCode()}"
        val outputFile = File(downloadDir, fileName)

        when (source) {
            is Streamable.Source.Http -> {
                val conn = URL(source.request.url).openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = source.request.method.name
                    source.request.headers.forEach { (key, value) ->
                        conn.setRequestProperty(key, value)
                    }
                    conn.connectTimeout = 30_000
                    conn.readTimeout = 60_000
                    conn.connect()

                    val responseCode = conn.responseCode
                    if (responseCode !in 200..299) {
                        throw Exception("Download failed with HTTP $responseCode")
                    }

                    val totalBytes = conn.contentLength.toLong()
                    progressFlow.value = Progress(
                        if (totalBytes > 0) totalBytes else 100L, 0
                    )

                    conn.inputStream.use { input ->
                        outputFile.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var downloaded = 0L
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                output.write(buffer, 0, read)
                                downloaded += read
                                progressFlow.value = Progress(
                                    if (totalBytes > 0) totalBytes else downloaded + 1,
                                    downloaded
                                )
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }

            is Streamable.Source.Raw -> {
                val provider = source.streamProvider
                    ?: throw Exception("No stream provider available")
                val (stream, length) = provider.provide(0, -1)
                val totalBytes = if (length > 0) length else 100L
                progressFlow.value = Progress(totalBytes, 0)

                stream.use { input ->
                    outputFile.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var downloaded = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            progressFlow.value = Progress(
                                if (length > 0) totalBytes else downloaded + 1,
                                downloaded
                            )
                        }
                    }
                }
            }
        }

        outputFile
    }

    override suspend fun merge(
        progressFlow: MutableStateFlow<Progress>,
        context: DownloadContext,
        files: List<File>
    ): File {
        progressFlow.value = Progress(files.size.toLong(), 0)
        if (files.size == 1) {
            progressFlow.value = Progress(1, 1)
            return files.first()
        }
        // Multiple files: concatenate into a single output
        val downloadDir = this.context
            .getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: this.context.filesDir
        val safeTitle = (context.track.title ?: context.track.id)
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .take(100)
        val merged = File(downloadDir, "${safeTitle}_merged")

        withContext(Dispatchers.IO) {
            merged.outputStream().use { out ->
                files.forEachIndexed { index, file ->
                    file.inputStream().use { it.copyTo(out) }
                    progressFlow.value = Progress(files.size.toLong(), (index + 1).toLong())
                }
            }
        }
        return merged
    }

    override suspend fun tag(
        progressFlow: MutableStateFlow<Progress>,
        context: DownloadContext,
        file: File
    ): File {
        progressFlow.value = Progress(1, 0)
        // Rename to a proper music file extension if missing
        val finalFile = if (!file.name.contains('.')) {
            val renamed = File(file.parent, "${file.name}.m4a")
            file.renameTo(renamed)
            renamed
        } else file
        progressFlow.value = Progress(1, 1)
        return finalFile
    }

    override suspend fun getDownloadTracks(
        extensionId: String,
        item: EchoMediaItem,
        context: EchoMediaItem?
    ): List<DownloadContext> {
        return when (item) {
            is Track -> listOf(DownloadContext(extensionId, item))
            is EchoMediaItem.Lists -> {
                val ext = exts.first { it.id == extensionId }
                val tracks = when (item) {
                    is Album -> ext.getAs<AlbumClient, List<Track>> {
                        val album = loadAlbum(item)
                        val tracks = loadTracks(album)!!.loadAll()
                        tracks
                    }

                    is Playlist -> ext.getAs<PlaylistClient, List<Track>> {
                        val album = loadPlaylist(item)
                        val tracks = loadTracks(album).loadAll()
                        tracks
                    }

                    is Radio -> ext.getAs<RadioClient, List<Track>> {
                        val radio = loadRadio(item)
                        loadTracks(radio).loadAll()
                    }

                }.getOrThrow()
                tracks.mapIndexed { index, track ->
                    DownloadContext(extensionId, track, index, item)
                }
            }

            else -> listOf()
        }
    }

    override suspend fun getSettingItems() = listOf<Setting>()
    override fun setSettings(settings: Settings) {}
    override val requiredMusicExtensions = listOf<String>()

    private lateinit var exts: List<MusicExtension>
    override fun setMusicExtensions(extensions: List<MusicExtension>) {
        exts = extensions
    }
}