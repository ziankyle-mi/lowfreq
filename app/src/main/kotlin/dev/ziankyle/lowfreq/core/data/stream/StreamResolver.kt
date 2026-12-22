package dev.ziankyle.lowfreq.core.data.stream

import dev.ziankyle.lowfreq.core.model.ResolvedStream
import dev.ziankyle.lowfreq.core.model.Track
import java.io.File
import java.util.concurrent.ConcurrentHashMap

interface StreamResolver {
    suspend fun resolveStream(videoId: String, localPath: String? = null): ResolvedStream?
    suspend fun searchMusic(query: String): List<Track>
    suspend fun browseMood(mood: String): List<Track>
    fun invalidate(videoId: String)
}

/**
 * Local-first -> cached -> InnerTube primary -> NewPipeExtractor fallback resolver.
 */
class HybridStreamResolver(
    private val primary: InnerTubeClient,
    private val fallback: NewPipeFallback,
    private val clock: () -> Long = System::currentTimeMillis,
) : StreamResolver {

    private val streamCache = ConcurrentHashMap<String, ResolvedStream>()

    override suspend fun resolveStream(videoId: String, localPath: String?): ResolvedStream? {
        if (!localPath.isNullOrBlank()) {
            val file = File(localPath)
            if (file.exists() && file.length() > 0L) {
                return ResolvedStream(
                    url = file.toURI().toString(),
                    mimeType = if (localPath.endsWith(".m4a")) "audio/mp4" else "audio/webm",
                    bitrateKbps = 160,
                    source = "offline",
                    expiresAtMs = Long.MAX_VALUE,
                )
            }
        }

        val now = clock()
        streamCache[videoId]?.let { cached ->
            if (cached.expiresAtMs > now) return cached
            streamCache.remove(videoId)
        }

        val resolved = primary.resolveAudioStream(videoId)
            ?: fallback.resolveAudioStream(videoId)

        if (resolved != null) {
            streamCache[videoId] = resolved
        }
        return resolved
    }

    override suspend fun searchMusic(query: String): List<Track> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val primaryResults = primary.searchSongs(trimmed)
        return if (primaryResults.isNotEmpty()) primaryResults else fallback.searchSongs(trimmed)
    }

    override suspend fun browseMood(mood: String): List<Track> {
        val primaryFeed = primary.browseMoodFeed(mood)
        return if (primaryFeed.isNotEmpty()) primaryFeed else fallback.searchSongs("$mood music")
    }

    override fun invalidate(videoId: String) {
        streamCache.remove(videoId)
    }
}
