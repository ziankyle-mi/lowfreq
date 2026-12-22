package dev.ziankyle.lowfreq.core.playback

import android.content.Context
import dev.ziankyle.lowfreq.core.data.db.LowfreqDatabase
import dev.ziankyle.lowfreq.core.data.lyrics.LrcLibClient
import dev.ziankyle.lowfreq.core.data.stream.StreamResolver
import dev.ziankyle.lowfreq.core.model.DownloadStatus
import dev.ziankyle.lowfreq.core.model.ResolvedStream
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.security.SecurityGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Security-hardened offline audio download manager:
 * - Downloads complete HLS AAC audio playlists (0%..100% HTTP 200 segments) into `<videoId>.aac`
 *   or falls back to bounded Range chunks for progressive WebM/M4A
 * - Validates track IDs, canonical path boundaries, HTTPS allowlist, max file size cap,
 *   and real audio container magic bytes
 * - Pre-caches LRCLIB synced lyrics for offline airplane-mode listening
 */
class OfflineDownloadManager(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val streamResolver: StreamResolver,
    private val lrcLibClient: LrcLibClient,
    private val database: LowfreqDatabase,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<Track>(Channel.UNLIMITED)
    private val pendingCount = AtomicInteger(0)

    private val _activeLabel = MutableStateFlow<String?>(null)
    val activeLabel: StateFlow<String?> = _activeLabel.asStateFlow()

    private val downloadsDir: File
        get() = File(context.filesDir, "downloads").apply { mkdirs() }

    init {
        scope.launch {
            for (track in queue) {
                downloadTrackInternal(track)
                if (pendingCount.decrementAndGet() <= 0) {
                    pendingCount.set(0)
                    _activeLabel.value = null
                }
            }
        }
    }

    fun enqueue(track: Track) {
        if (!SecurityGuard.isValidVideoId(track.id)) return
        scope.launch {
            val existing = database.getTrack(track.id)
            if (existing?.isOfflineReady == true &&
                SecurityGuard.isWithinDirectory(downloadsDir, existing.localPath!!) &&
                File(existing.localPath).exists()
            ) {
                return@launch
            }
            database.upsertTrack(track)
            database.updateDownloadState(track.id, DownloadStatus.QUEUED, progress = 0)
            pendingCount.incrementAndGet()
            _activeLabel.value = "queued: ${track.title}"
            DownloadForegroundService.start(context)
            queue.send(track)
        }
    }

    fun enqueueAll(tracks: List<Track>) {
        tracks.forEach { enqueue(it) }
    }

    fun deleteDownload(trackId: String) {
        if (!SecurityGuard.isValidVideoId(trackId)) return
        scope.launch {
            val existing = database.getTrack(trackId)
            existing?.localPath?.let { path ->
                if (SecurityGuard.isWithinDirectory(downloadsDir, path)) {
                    runCatching { File(path).delete() }
                }
            }
            database.updateDownloadState(
                trackId = trackId,
                status = DownloadStatus.NONE,
                progress = 0,
                localPath = null,
                fileSizeBytes = 0L,
            )
            streamResolver.invalidate(trackId)
        }
    }

    private suspend fun downloadTrackInternal(track: Track) {
        _activeLabel.value = "downloading ${track.title}"
        database.updateDownloadState(track.id, DownloadStatus.DOWNLOADING, progress = 1)

        var partFile: File? = null
        val result = runCatching {
            val resolved = streamResolver.resolveStream(track.id, localPath = null)
                ?: error("Could not resolve audio stream")
            require(SecurityGuard.isAllowedRemoteUrl(resolved.url)) { "Blocked untrusted stream URL" }

            val isHls = resolved.mimeType.equals("application/x-mpegURL", ignoreCase = true)
            val ext = when {
                isHls -> "aac"
                resolved.mimeType.contains("mp4") || resolved.mimeType.contains("m4a") -> "m4a"
                else -> "webm"
            }

            val finalFile = SecurityGuard.safeOfflineFile(downloadsDir, track.id, ext)
            val tempPart = File(finalFile.parentFile, "${finalFile.name}.part")
            partFile = tempPart

            if (isHls) {
                downloadHlsAudio(track, resolved, tempPart)
            } else {
                downloadProgressiveChunked(track, resolved, tempPart)
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempPart.renameTo(finalFile)) {
                tempPart.copyTo(finalFile, overwrite = true)
                tempPart.delete()
            }

            database.updateDownloadState(
                trackId = track.id,
                status = DownloadStatus.COMPLETE,
                progress = 100,
                localPath = finalFile.absolutePath,
                fileSizeBytes = finalFile.length(),
            )

            runCatching { lrcLibClient.getLyrics(track) }
        }

        if (result.isFailure) {
            runCatching { partFile?.delete() }
            database.updateDownloadState(track.id, DownloadStatus.FAILED, progress = 0)
        }
    }

    private fun downloadHlsAudio(track: Track, resolved: ResolvedStream, outFile: File) {
        val playlistReq = Request.Builder()
            .url(resolved.url)
            .header("User-Agent", resolved.userAgent)
            .build()

        val playlistBody = httpClient.newCall(playlistReq).execute().use { resp ->
            if (!resp.isSuccessful) error("HLS playlist HTTP ${resp.code}")
            resp.body?.string() ?: error("Empty HLS playlist")
        }

        val segmentUrls = playlistBody.lines()
            .map { it.trim() }
            .filter { it.startsWith("https://") }
        if (segmentUrls.isEmpty()) error("No audio segments in HLS playlist")

        var downloadedBytes = 0L
        var magicVerified = false
        var lastReportedPct = 1

        FileOutputStream(outFile).use { output ->
            val buffer = ByteArray(16 * 1024)
            segmentUrls.forEachIndexed { idx, segUrl ->
                require(SecurityGuard.isAllowedRemoteUrl(segUrl)) { "Blocked untrusted segment host" }
                val segReq = Request.Builder()
                    .url(segUrl)
                    .header("User-Agent", resolved.userAgent)
                    .build()

                httpClient.newCall(segReq).execute().use { resp ->
                    if (!resp.isSuccessful) error("Segment $idx HTTP ${resp.code}")
                    val body = resp.body ?: error("Empty segment $idx")
                    body.byteStream().use { input ->
                        var firstChunk = true
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (firstChunk && !magicVerified) {
                                firstChunk = false
                                if (!SecurityGuard.hasValidAudioMagicBytes(buffer, read)) {
                                    error("Invalid HLS audio segment signature")
                                }
                                magicVerified = true
                            }
                            downloadedBytes += read
                            if (downloadedBytes > SecurityGuard.MAX_AUDIO_DOWNLOAD_BYTES) {
                                error("Download exceeded max size cap")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }

                val pct = (((idx + 1) * 98) / segmentUrls.size).coerceIn(1, 99)
                if (pct >= lastReportedPct + 4 || idx == segmentUrls.lastIndex) {
                    lastReportedPct = pct
                    _activeLabel.value = "${track.title} · $pct%"
                    database.updateDownloadState(
                        trackId = track.id,
                        status = DownloadStatus.DOWNLOADING,
                        progress = pct,
                    )
                }
            }
            output.flush()
        }

        if (!magicVerified || downloadedBytes < 1024L) {
            error("Downloaded HLS audio failed integrity check")
        }
    }

    private fun downloadProgressiveChunked(track: Track, resolved: ResolvedStream, outFile: File) {
        var totalBytes = resolved.contentLength
        if (totalBytes > SecurityGuard.MAX_AUDIO_DOWNLOAD_BYTES) {
            error("Track exceeds maximum allowed download size")
        }

        var downloadedBytes = 0L
        var lastReportedPct = 1
        var magicVerified = false
        val headerProbe = ByteArray(16)
        var headerProbeLen = 0
        val chunkSize = 512L * 1024L

        FileOutputStream(outFile).use { output ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                if (totalBytes > 0L && downloadedBytes >= totalBytes) break
                val chunkEnd = if (totalBytes > 0L) {
                    minOf(downloadedBytes + chunkSize - 1L, totalBytes - 1L)
                } else {
                    downloadedBytes + chunkSize - 1L
                }

                val req = Request.Builder()
                    .url(resolved.url)
                    .header("User-Agent", resolved.userAgent)
                    .header("Range", "bytes=$downloadedBytes-$chunkEnd")
                    .build()

                var hitEof = false
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 416) {
                        hitEof = true
                        return@use
                    }
                    if (resp.code != 200 && resp.code != 206) error("HTTP ${resp.code}")

                    resp.header("Content-Range")?.substringAfter('/', "")?.toLongOrNull()?.let {
                        if (it > SecurityGuard.MAX_AUDIO_DOWNLOAD_BYTES) error("Exceeds size cap")
                        if (it > 0L) totalBytes = it
                    }

                    val body = resp.body ?: error("Empty response body")
                    var chunkRead = 0L
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break

                            if (!magicVerified) {
                                val take = minOf(read, headerProbe.size - headerProbeLen)
                                System.arraycopy(buffer, 0, headerProbe, headerProbeLen, take)
                                headerProbeLen += take
                                if (headerProbeLen >= 8) {
                                    if (!SecurityGuard.hasValidAudioMagicBytes(headerProbe, headerProbeLen)) {
                                        error("Invalid audio file header signature")
                                    }
                                    magicVerified = true
                                }
                            }

                            downloadedBytes += read
                            if (downloadedBytes > SecurityGuard.MAX_AUDIO_DOWNLOAD_BYTES) {
                                error("Download exceeded size cap")
                            }
                            output.write(buffer, 0, read)
                            chunkRead += read

                            if (totalBytes > 0L) {
                                val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(1, 99)
                                if (pct >= lastReportedPct + 4) {
                                    lastReportedPct = pct
                                    _activeLabel.value = "${track.title} · $pct%"
                                    database.updateDownloadState(
                                        trackId = track.id,
                                        status = DownloadStatus.DOWNLOADING,
                                        progress = pct,
                                    )
                                }
                            }
                        }
                    }
                    if (chunkRead == 0L || resp.code == 200) hitEof = true
                }
                if (hitEof) break
            }
            output.flush()
        }

        if (!magicVerified || downloadedBytes < 1024L) {
            error("Downloaded payload failed integrity check")
        }
    }
}
