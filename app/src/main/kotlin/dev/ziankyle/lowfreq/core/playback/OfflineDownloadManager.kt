package dev.ziankyle.lowfreq.core.playback

import android.content.Context
import dev.ziankyle.lowfreq.core.data.db.LowfreqDatabase
import dev.ziankyle.lowfreq.core.data.lyrics.LrcLibClient
import dev.ziankyle.lowfreq.core.data.stream.StreamResolver
import dev.ziankyle.lowfreq.core.model.DownloadStatus
import dev.ziankyle.lowfreq.core.model.Track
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

/**
 * Offline audio download manager storing compact Opus/M4A files in app-private storage
 * and pre-caching synced lyrics so downloaded songs work 100% offline in airplane mode.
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

    private val _activeLabel = MutableStateFlow<String?>(null)
    val activeLabel: StateFlow<String?> = _activeLabel.asStateFlow()

    private val downloadsDir: File
        get() = File(context.filesDir, "downloads").apply { mkdirs() }

    private val pendingCount = java.util.concurrent.atomic.AtomicInteger(0)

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
        scope.launch {
            val existing = database.getTrack(track.id)
            if (existing?.isOfflineReady == true && File(existing.localPath!!).exists()) {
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
        scope.launch {
            val existing = database.getTrack(trackId)
            existing?.localPath?.let { path ->
                runCatching { File(path).delete() }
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

        val result = runCatching {
            val resolved = streamResolver.resolveStream(track.id, localPath = null)
                ?: error("Could not resolve audio stream")

            val ext = if (resolved.mimeType.contains("mp4") || resolved.mimeType.contains("m4a")) {
                "m4a"
            } else {
                "webm"
            }
            val finalFile = File(downloadsDir, "${track.id}.$ext")
            val partFile = File(downloadsDir, "${track.id}.$ext.part")

            val req = Request.Builder()
                .url(resolved.url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36",
                )
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty response body")
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastReportedPct = 1

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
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
                        output.flush()
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            database.updateDownloadState(
                trackId = track.id,
                status = DownloadStatus.COMPLETE,
                progress = 100,
                localPath = finalFile.absolutePath,
                fileSizeBytes = finalFile.length(),
            )

            // Pre-cache lyrics silently so offline playback includes synced lyrics.
            runCatching { lrcLibClient.getLyrics(track) }
        }

        if (result.isFailure) {
            database.updateDownloadState(track.id, DownloadStatus.FAILED, progress = 0)
        }
    }
}
