package dev.ziankyle.lowfreq.core.data.stream

import dev.ziankyle.lowfreq.core.model.ResolvedStream
import dev.ziankyle.lowfreq.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Community-maintained NewPipeExtractor fallback for resilient YouTube stream deciphering
 * and search whenever direct InnerTube clients rotate.
 */
class NewPipeFallback(private val httpClient: OkHttpClient) {

    private fun ensureInitialized() {
        if (initialized.compareAndSet(false, true)) {
            NewPipe.init(OkHttpNewPipeDownloader(httpClient))
        }
    }

    suspend fun resolveAudioStream(videoId: String): ResolvedStream? = withContext(Dispatchers.IO) {
        ensureInitialized()
        runCatching {
            val url = "https://www.youtube.com/watch?v=$videoId"
            val extractor = ServiceList.YouTube.getStreamExtractor(url)
            extractor.fetchPage()
            val audioStreams = extractor.audioStreams
                .filter { !it.content.isNullOrBlank() }

            val best = audioStreams.maxByOrNull { stream ->
                val fmt = stream.format?.mimeType.orEmpty()
                val bonus = when {
                    fmt.contains("webm") -> 200
                    fmt.contains("mp4") || fmt.contains("m4a") -> 150
                    else -> 0
                }
                bonus + stream.averageBitrate
            } ?: return@runCatching null

            ResolvedStream(
                url = best.content,
                mimeType = best.format?.mimeType ?: "audio/webm",
                bitrateKbps = best.averageBitrate.coerceAtLeast(96),
                source = "newpipe",
                expiresAtMs = System.currentTimeMillis() + 4L * 3600L * 1000L,
            )
        }.getOrNull()
    }

    suspend fun searchSongs(query: String): List<Track> = withContext(Dispatchers.IO) {
        ensureInitialized()
        runCatching {
            val service = ServiceList.YouTube
            val handler = service.searchQHFactory.fromQuery(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                "",
            )
            val extractor = service.getSearchExtractor(handler)
            extractor.fetchPage()
            extractor.initialPage.items.mapNotNull { item ->
                val stream = item as? StreamInfoItem ?: return@mapNotNull null
                val videoId = extractVideoIdFromUrl(stream.url) ?: return@mapNotNull null
                val thumb = stream.thumbnails.maxByOrNull { it.width }?.url
                    ?: InnerTubeClient.defaultThumbUrl(videoId)
                Track(
                    id = videoId,
                    title = stream.name.orEmpty(),
                    artist = stream.uploaderName.orEmpty().ifBlank { "Unknown artist" },
                    durationMs = (stream.duration.coerceAtLeast(0L)) * 1000L,
                    thumbnailUrl = InnerTubeClient.upgradeThumbSize(thumb),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun extractVideoIdFromUrl(url: String): String? {
        val vMatch = Regex("[?&]v=([A-Za-z0-9_-]{8,16})").find(url)
        if (vMatch != null) return vMatch.groupValues[1]
        val shortMatch = Regex("youtu\\.be/([A-Za-z0-9_-]{8,16})").find(url)
        return shortMatch?.groupValues?.get(1)
    }

    private class OkHttpNewPipeDownloader(
        private val client: OkHttpClient,
    ) : Downloader() {
        override fun execute(request: NpRequest): NpResponse {
            val body = request.dataToSend()?.toRequestBody()
            val builder = Request.Builder()
                .url(request.url())
                .method(request.httpMethod(), body)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36",
                )

            for ((headerName, values) in request.headers()) {
                builder.removeHeader(headerName)
                for (value in values) {
                    builder.addHeader(headerName, value)
                }
            }

            client.newCall(builder.build()).execute().use { response ->
                if (response.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", request.url())
                }
                val responseBody = response.body?.string().orEmpty()
                return NpResponse(
                    response.code,
                    response.message,
                    response.headers.toMultimap(),
                    responseBody,
                    response.request.url.toString(),
                )
            }
        }
    }

    companion object {
        private val initialized = AtomicBoolean(false)
    }
}
