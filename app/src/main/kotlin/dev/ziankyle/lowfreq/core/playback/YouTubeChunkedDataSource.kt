package dev.ziankyle.lowfreq.core.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import dev.ziankyle.lowfreq.core.data.db.LowfreqDatabase
import dev.ziankyle.lowfreq.core.data.stream.StreamResolver
import dev.ziankyle.lowfreq.core.model.ResolvedStream
import dev.ziankyle.lowfreq.core.security.SecurityGuard
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import kotlin.math.min

/**
 * Custom Media3 DataSource that:
 * 1. Plays local downloaded audio files directly via FileDataSource (zero internet).
 * 2. Resolves `lowfreq://track/<videoId>` lazily via StreamResolver.
 * 3. Fetches remote YouTube googlevideo.com audio using bounded 512 KB HTTP Range chunks
 *    with the exact client User-Agent (preventing HTTP 403 on unbounded GETs).
 */
@UnstableApi
class YouTubeChunkedDataSource(
    private val httpClient: OkHttpClient,
    private val streamResolver: StreamResolver,
    private val database: LowfreqDatabase,
) : BaseDataSource(/* isNetwork = */ true) {

    class Factory(
        private val httpClient: OkHttpClient,
        private val streamResolver: StreamResolver,
        private val database: LowfreqDatabase,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            YouTubeChunkedDataSource(httpClient, streamResolver, database)
    }

    private var fileDelegate: FileDataSource? = null
    private var activeUri: Uri? = null
    private var resolvedStream: ResolvedStream? = null

    private var currentPos: Long = 0L
    private var bytesRemainingInSpec: Long = C.LENGTH_UNSET.toLong()
    private var totalRemoteLength: Long = -1L

    private var activeResponse: Response? = null
    private var activeInputStream: InputStream? = null
    private var opened: Boolean = false

    private var activeVideoId: String? = null
    private var retriedAfter403: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        activeUri = dataSpec.uri
        retriedAfter403 = false

        val resolved: ResolvedStream = if (
            dataSpec.uri.scheme == PlaybackService.SCHEME_LOWFREQ &&
            dataSpec.uri.host == PlaybackService.HOST_TRACK
        ) {
            val videoId = dataSpec.uri.lastPathSegment
                ?.takeIf { SecurityGuard.isValidVideoId(it) }
                ?: throw IOException("Invalid track id in ${dataSpec.uri}")
            activeVideoId = videoId
            val localPath = database.getTrack(videoId)?.localPath
            runBlocking {
                streamResolver.resolveStream(videoId = videoId, localPath = localPath)
            } ?: throw IOException("Could not resolve audio stream for $videoId")
        } else {
            val directUrl = dataSpec.uri.toString()
            if (dataSpec.uri.scheme != "file" && !SecurityGuard.isAllowedRemoteUrl(directUrl)) {
                throw IOException("Blocked untrusted playback URL")
            }
            activeVideoId = null
            ResolvedStream(
                url = directUrl,
                mimeType = "audio/webm",
                bitrateKbps = 128,
                source = "direct",
                expiresAtMs = Long.MAX_VALUE,
            )
        }

        resolvedStream = resolved
        val targetUri = Uri.parse(resolved.url)

        // Offline local file -> delegate straight to FileDataSource
        if (targetUri.scheme == "file") {
            val delegate = FileDataSource()
            fileDelegate = delegate
            opened = true
            val len = delegate.open(dataSpec.withUri(targetUri))
            transferStarted(dataSpec)
            return len
        }

        if (!SecurityGuard.isAllowedRemoteUrl(resolved.url)) {
            throw IOException("Blocked untrusted stream host")
        }

        currentPos = dataSpec.position
        bytesRemainingInSpec = dataSpec.length
        totalRemoteLength = resolved.contentLength

        // Open first bounded Range chunk; auto-refresh once on expired 403 URL
        var ok = tryOpenChunkWithRefresh()
        if (!ok) {
            throw IOException("Empty stream or out-of-range at position $currentPos")
        }

        opened = true
        transferStarted(dataSpec)

        return when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            totalRemoteLength > 0L -> (totalRemoteLength - dataSpec.position).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }
    }

    private fun tryOpenChunkWithRefresh(): Boolean {
        return try {
            openNextChunk()
        } catch (e: IOException) {
            val vid = activeVideoId
            if (!retriedAfter403 && vid != null && e.message?.contains("HTTP 403") == true) {
                retriedAfter403 = true
                streamResolver.invalidate(vid)
                val refreshed = runBlocking { streamResolver.resolveStream(vid, localPath = null) }
                    ?: throw e
                resolvedStream = refreshed
                totalRemoteLength = refreshed.contentLength
                openNextChunk()
            } else {
                throw e
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0

        fileDelegate?.let { delegate ->
            val n = delegate.read(buffer, offset, length)
            if (n > 0) bytesTransferred(n)
            return n
        }

        if (bytesRemainingInSpec == 0L) return C.RESULT_END_OF_INPUT

        val maxToRead = if (bytesRemainingInSpec == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            min(length.toLong(), bytesRemainingInSpec).toInt()
        }

        while (true) {
            val stream = activeInputStream
            if (stream != null) {
                val read = stream.read(buffer, offset, maxToRead)
                if (read != -1) {
                    currentPos += read
                    if (bytesRemainingInSpec != C.LENGTH_UNSET.toLong()) {
                        bytesRemainingInSpec -= read
                    }
                    bytesTransferred(read)
                    return read
                }
                closeActiveChunk()
            }

            // Reached end of file?
            if (totalRemoteLength > 0L && currentPos >= totalRemoteLength) {
                return C.RESULT_END_OF_INPUT
            }

            if (!openNextChunk()) {
                return C.RESULT_END_OF_INPUT
            }
        }
    }

    private fun openNextChunk(): Boolean {
        closeActiveChunk()
        val stream = resolvedStream ?: return false
        if (totalRemoteLength > 0L && currentPos >= totalRemoteLength) return false

        val requestedEnd = currentPos + CHUNK_SIZE_BYTES - 1L
        val specEnd = if (bytesRemainingInSpec != C.LENGTH_UNSET.toLong()) {
            currentPos + bytesRemainingInSpec - 1L
        } else {
            Long.MAX_VALUE
        }
        val knownEnd = if (totalRemoteLength > 0L) totalRemoteLength - 1L else Long.MAX_VALUE
        val chunkEnd = minOf(requestedEnd, specEnd, knownEnd)
        if (chunkEnd < currentPos) return false

        val req = Request.Builder()
            .url(stream.url)
            .header("User-Agent", stream.userAgent)
            .header("Range", "bytes=$currentPos-$chunkEnd")
            .build()

        val resp = httpClient.newCall(req).execute()
        if (resp.code == 416) {
            resp.close()
            return false
        }
        if (resp.code != 200 && resp.code != 206) {
            val code = resp.code
            resp.close()
            throw IOException("HTTP $code while streaming ${stream.source}")
        }

        // Parse total length from Content-Range: bytes start-end/total
        resp.header("Content-Range")?.let { cr ->
            val totalPart = cr.substringAfter('/', missingDelimiterValue = "")
            totalPart.toLongOrNull()?.let { parsedTotal ->
                if (parsedTotal > 0L) totalRemoteLength = parsedTotal
            }
        }
        if (totalRemoteLength <= 0L && resp.code == 200) {
            val cl = resp.body?.contentLength() ?: -1L
            if (cl > 0L) totalRemoteLength = currentPos + cl
        }

        val body = resp.body
        if (body == null) {
            resp.close()
            return false
        }

        activeResponse = resp
        activeInputStream = body.byteStream()
        return true
    }

    private fun closeActiveChunk() {
        runCatching { activeInputStream?.close() }
        runCatching { activeResponse?.close() }
        activeInputStream = null
        activeResponse = null
    }

    override fun getUri(): Uri? = activeUri

    override fun close() {
        closeActiveChunk()
        fileDelegate?.let {
            runCatching { it.close() }
            fileDelegate = null
        }
        if (opened) {
            opened = false
            transferEnded()
        }
        activeUri = null
        resolvedStream = null
    }

    companion object {
        private const val CHUNK_SIZE_BYTES = 512L * 1024L
    }
}
