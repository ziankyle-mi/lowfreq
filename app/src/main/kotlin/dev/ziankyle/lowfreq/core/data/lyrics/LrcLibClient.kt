package dev.ziankyle.lowfreq.core.data.lyrics

import dev.ziankyle.lowfreq.core.data.db.LowfreqDatabase
import dev.ziankyle.lowfreq.core.model.LyricsData
import dev.ziankyle.lowfreq.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class LrcLibClient(
    private val httpClient: OkHttpClient,
    private val db: LowfreqDatabase,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun getLyrics(track: Track): LyricsData = withContext(Dispatchers.IO) {
        db.getCachedLyrics(track.id)?.let { (syncedRaw, plainRaw, source) ->
            return@withContext LyricsData(
                trackId = track.id,
                syncedLines = LrcParser.parse(syncedRaw),
                plainLyrics = plainRaw,
                source = source,
            )
        }

        val cleanTitle = cleanQueryPiece(track.title)
        val cleanArtist = cleanQueryPiece(track.artist.substringBefore(',').substringBefore('&'))

        val exact = fetchGetEndpoint(cleanTitle, cleanArtist, track.album, track.durationMs)
        val result = exact ?: fetchSearchEndpoint(cleanTitle, cleanArtist)

        if (result != null) {
            val (synced, plain) = result
            db.saveLyrics(track.id, synced, plain, "lrclib")
            LyricsData(
                trackId = track.id,
                syncedLines = LrcParser.parse(synced),
                plainLyrics = plain,
                source = "lrclib",
            )
        } else {
            LyricsData(trackId = track.id)
        }
    }

    private fun fetchGetEndpoint(
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
    ): Pair<String, String>? {
        val urlBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
        if (album.isNotBlank()) urlBuilder.addQueryParameter("album_name", album)
        if (durationMs > 0L) urlBuilder.addQueryParameter("duration", (durationMs / 1000L).toString())

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", "lowfreq/1.0.0 (Android)")
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = json.parseToJsonElement(resp.body?.string() ?: return@use null) as? JsonObject
                    ?: return@use null
                extractLyricsPair(obj)
            }
        }.getOrNull()
    }

    private fun fetchSearchEndpoint(title: String, artist: String): Pair<String, String>? {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $title".trim())
            .build()

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "lowfreq/1.0.0 (Android)")
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = json.parseToJsonElement(resp.body?.string() ?: return@use null) as? JsonArray
                    ?: return@use null
                val candidates = arr.mapNotNull { it as? JsonObject }
                val syncedHit = candidates.firstOrNull {
                    !it["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
                }
                val chosen = syncedHit ?: candidates.firstOrNull() ?: return@use null
                extractLyricsPair(chosen)
            }
        }.getOrNull()
    }

    private fun extractLyricsPair(obj: JsonObject): Pair<String, String>? {
        val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return if (synced.isNotBlank() || plain.isNotBlank()) synced to plain else null
    }

    private fun cleanQueryPiece(raw: String): String = raw
        .replace(Regex("""\s*\((?:feat\.|ft\.|official|audio|video|lyrics).*?\)""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*\[.*?]"""), "")
        .trim()
}
