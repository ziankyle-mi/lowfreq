package dev.ziankyle.lowfreq.core.data.stream

import dev.ziankyle.lowfreq.core.model.CatalogItem
import dev.ziankyle.lowfreq.core.model.CatalogPage
import dev.ziankyle.lowfreq.core.model.PageKind
import dev.ziankyle.lowfreq.core.model.ResolvedStream
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonObjectBuilder
import java.io.IOException
import dev.ziankyle.lowfreq.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Lightweight anonymous YouTube Music InnerTube client:
 * - WEB_REMIX for fast song search & RDAMVM song-radio recommendations
 * - VISIONOS audio-only HLS VOD (itag 234/233) for primary playback & offline download
 *   (returns HTTP 200 across 0%-100% of every song, immune to YouTube's 512KB PO-token 403 block)
 * - Automatic cascade fallback to IOS / ANDROID_VR adaptive streams if HLS is absent
 */
class InnerTubeClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    private var cachedVisitorData: String? = null

    @Volatile
    private var visitorFetchedAtMs: Long = 0L

    private fun catalogRequest(path: String, fields: JsonObjectBuilder.() -> Unit): JsonObject? {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", WEB_REMIX_VERSION)
                    put("hl", "en")
                    put("gl", "US")
                }
            }
            fields()
        }
        return postInnerTube(
            url = "https://music.youtube.com/youtubei/v1/$path?prettyPrint=false",
            jsonBody = body.toString(),
            origin = "https://music.youtube.com",
            clientNameHeader = "67",
            clientVersion = WEB_REMIX_VERSION,
        )
    }

    suspend fun searchSongs(query: String): List<Track> = withContext(Dispatchers.IO) {
        val root = catalogRequest("search") {
            put("query", query)
            put("params", SONGS_FILTER_PARAMS)
        } ?: return@withContext emptyList()
        extractTracksFromElement(root).distinctBy { it.id }
    }

    suspend fun searchCatalog(query: String, kind: PageKind) = withContext(Dispatchers.IO) {
        val filter = when (kind) {
            PageKind.ARTIST -> "Ig"
            PageKind.ALBUM -> "IY"
            else -> error("Unsupported search type")
        }
        val root = catalogRequest("search") {
            put("query", query)
            put("params", "EgWKAQ${filter}AWoMEA4QChADEAQQCRAF")
        } ?: throw IOException("Search unavailable")
        CatalogParser.results(root, kind)
    }

    suspend fun browse(item: CatalogItem): CatalogPage = withContext(Dispatchers.IO) {
        var root = catalogRequest("browse") {
            put("browseId", item.id)
            item.params?.let { put("params", it) }
        } ?: throw IOException("Page unavailable")
        val page = CatalogParser.page(root, item)
        val tracks = page.tracks.toMutableList()
        val releases = page.shelves.firstOrNull()?.releases.orEmpty().toMutableList()
        val visited = mutableSetOf<String>()
        while (item.kind != PageKind.ARTIST) {
            val token = CatalogParser.continuation(root)?.takeIf { it.isNotBlank() } ?: break
            if (!visited.add(token)) break
            ensureActive()
            root = catalogRequest("browse") { put("continuation", token) }
                ?: throw IOException("Incomplete track list")
            val next = CatalogParser.page(root, page.item)
            tracks.addAll(next.tracks)
            releases.addAll(next.shelves.firstOrNull()?.releases.orEmpty())
        }
        if (tracks.isEmpty() && releases.isEmpty()) throw IOException("Empty page")
        page.copy(
            tracks = tracks,
            shelves = if (item.kind == PageKind.RELEASES) page.shelves.map {
                it.copy(releases = releases.distinctBy { release -> release.id })
            } else page.shelves,
        )
    }

    /**
     * Fetches YouTube Music's Song Radio ("Up Next" / RDAMVM automix) for a given seed videoId.
     * Returns sonically matched tracks from the same artist and vibe-adjacent artists.
     */
    suspend fun getRelatedTracks(videoId: String): List<Track> = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", WEB_REMIX_VERSION)
                    put("hl", "en")
                    put("gl", "US")
                }
            }
            put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
            put("isAudioOnly", true)
        }.toString()

        val root = postInnerTube(
            url = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false",
            jsonBody = body,
            origin = "https://music.youtube.com",
            clientNameHeader = "67",
            clientVersion = WEB_REMIX_VERSION,
        ) ?: return@withContext emptyList()

        extractRadioTracksFromElement(root)
            .filter { it.id != videoId }
            .distinctBy { it.id }
    }

    suspend fun resolveAudioStream(videoId: String): ResolvedStream? = withContext(Dispatchers.IO) {
        val visitorData = getVisitorData()

        // 1. Primary: VISIONOS audio-only HLS VOD (100% seekable 0%..100%, zero 403 cutoff)
        val hlsStream = runCatching { requestVisionOsHlsAudio(videoId, visitorData) }.getOrNull()
        if (hlsStream != null) return@withContext hlsStream

        // 2. Fallback: direct adaptive audio formats
        for (profile in FALLBACK_PLAYER_CLIENTS) {
            val stream = runCatching { requestPlayerStream(videoId, profile, visitorData) }.getOrNull()
            if (stream != null) return@withContext stream
        }
        null
    }

    private fun getVisitorData(): String? {
        val now = System.currentTimeMillis()
        cachedVisitorData?.let { existing ->
            if (now - visitorFetchedAtMs < 30L * 60L * 1000L) return existing
        }
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", WEB_REMIX_VERSION)
                    put("hl", "en")
                    put("gl", "US")
                }
            }
        }.toString()

        val root = postInnerTube(
            url = "https://music.youtube.com/youtubei/v1/visitor_id?prettyPrint=false",
            jsonBody = body,
            origin = "https://music.youtube.com",
            clientNameHeader = "67",
            clientVersion = WEB_REMIX_VERSION,
        )
        val vd = root?.get("responseContext")?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull
        if (!vd.isNullOrBlank()) {
            cachedVisitorData = vd
            visitorFetchedAtMs = now
        }
        return vd ?: cachedVisitorData
    }

    private fun requestVisionOsHlsAudio(videoId: String, visitorData: String?): ResolvedStream? {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "VISIONOS")
                    put("clientVersion", VISIONOS_VERSION)
                    put("deviceMake", "Apple")
                    put("deviceModel", "RealityDevice14,1")
                    put("osName", "visionOS")
                    put("osVersion", "25.6.0.23O471")
                    if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                    put("hl", "en")
                    put("gl", "US")
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }.toString()

        val root = postInnerTube(
            url = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            jsonBody = body,
            origin = "https://www.youtube.com",
            clientNameHeader = "101",
            clientVersion = VISIONOS_VERSION,
            userAgent = VISIONOS_UA,
            visitorData = visitorData,
        ) ?: return null

        val status = root["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
        if (status != "OK") return null

        val streamingData = root["streamingData"]?.jsonObject ?: return null
        val expiresSec = streamingData["expiresInSeconds"]?.jsonPrimitive?.longOrNull ?: 18_000L
        val masterHlsUrl = streamingData["hlsManifestUrl"]?.jsonPrimitive?.contentOrNull ?: return null

        val masterReq = Request.Builder()
            .url(masterHlsUrl)
            .header("User-Agent", VISIONOS_UA)
            .build()

        val masterText = httpClient.newCall(masterReq).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }

        // Prefer highest-quality audio-only HLS playlist (itag 234 ~128kbps AAC over itag 233 ~48kbps)
        val audioUris = HLS_AUDIO_URI_REGEX.findAll(masterText)
            .map { it.groupValues[1] }
            .toList()
        val chosenAudioPlaylist = audioUris.firstOrNull { it.contains("/itag/234/") }
            ?: audioUris.lastOrNull()
            ?: return null

        return ResolvedStream(
            url = chosenAudioPlaylist,
            mimeType = "application/x-mpegURL",
            bitrateKbps = if (chosenAudioPlaylist.contains("/itag/234/")) 128 else 64,
            source = "innertube:visionos-hls",
            expiresAtMs = System.currentTimeMillis() + (expiresSec * 1000L) - 300_000L,
            userAgent = VISIONOS_UA,
            contentLength = -1L,
        )
    }

    private fun requestPlayerStream(
        videoId: String,
        profile: ClientProfile,
        visitorData: String?,
    ): ResolvedStream? {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", profile.name)
                    put("clientVersion", profile.version)
                    if (profile.deviceMake != null) put("deviceMake", profile.deviceMake)
                    if (profile.osName != null) put("osName", profile.osName)
                    if (profile.osVersion != null) put("osVersion", profile.osVersion)
                    if (profile.deviceModel != null) put("deviceModel", profile.deviceModel)
                    if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                    put("hl", "en")
                    put("gl", "US")
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }.toString()

        val root = postInnerTube(
            url = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            jsonBody = body,
            origin = "https://www.youtube.com",
            clientNameHeader = profile.headerId,
            clientVersion = profile.version,
            userAgent = profile.userAgent,
            visitorData = visitorData,
        ) ?: return null

        val status = root["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
        if (status != "OK") return null

        val streamingData = root["streamingData"]?.jsonObject ?: return null
        val expiresSec = streamingData["expiresInSeconds"]?.jsonPrimitive?.longOrNull ?: 18_000L
        val adaptive = streamingData["adaptiveFormats"]?.jsonArray ?: return null

        val audioFormats = adaptive.mapNotNull { elem ->
            val obj = elem.jsonObject
            val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (!mime.startsWith("audio/")) return@mapNotNull null
            val bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 0
            val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
            val contentLength = obj["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
            AudioCandidate(url, mime, bitrate, itag, contentLength)
        }

        val best = audioFormats.maxByOrNull { c ->
            val preferenceBonus = when {
                c.itag == 251 -> 500_000
                c.itag == 140 -> 450_000
                c.mime.contains("opus") -> 300_000
                c.mime.contains("mp4a") -> 250_000
                else -> 0
            }
            preferenceBonus + c.bitrate
        } ?: return null

        return ResolvedStream(
            url = best.url,
            mimeType = best.mime.substringBefore(';'),
            bitrateKbps = (best.bitrate / 1000).coerceAtLeast(64),
            source = "innertube:${profile.name.lowercase()}",
            expiresAtMs = System.currentTimeMillis() + (expiresSec * 1000L) - 300_000L,
            userAgent = profile.userAgent,
            contentLength = best.contentLength,
        )
    }

    private fun postInnerTube(
        url: String,
        jsonBody: String,
        origin: String,
        clientNameHeader: String,
        clientVersion: String,
        userAgent: String = DEFAULT_WEB_UA,
        visitorData: String? = null,
    ): JsonObject? {
        val builder = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(jsonMediaType))
            .header("User-Agent", userAgent)
            .header("Origin", origin)
            .header("Referer", "$origin/")
            .header("X-YouTube-Client-Name", clientNameHeader)
            .header("X-YouTube-Client-Version", clientVersion)
        if (!visitorData.isNullOrBlank()) {
            builder.header("X-Goog-Visitor-Id", visitorData)
        }

        return runCatching {
            httpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string() ?: return@use null
                json.parseToJsonElement(raw).jsonObject
            }
        }.getOrNull()
    }

    private fun extractTracksFromElement(element: JsonElement): List<Track> {
        val tracks = mutableListOf<Track>()
        walkJson(element) { obj ->
            val renderer = obj["musicResponsiveListItemRenderer"]?.jsonObject ?: return@walkJson
            parseMusicListItem(renderer)?.let { tracks += it }
        }
        return tracks
    }

    private fun parseMusicListItem(renderer: JsonObject): Track? {
        val videoId = findFirstVideoId(renderer) ?: return null
        val flexColumns = renderer["flexColumns"]?.jsonArray ?: return null
        if (flexColumns.isEmpty()) return null

        val title = flexColumns.getOrNull(0)
            ?.let { extractRunsText(it) }
            ?.takeIf { it.isNotBlank() } ?: return null

        val subtitleRuns = flexColumns.getOrNull(1)
            ?.let { extractRunsList(it) }
            .orEmpty()
            .filter { it.isNotBlank() && it != " • " && it != "•" && it.trim() != "Song" && it.trim() != "Video" }

        var durationMs = 0L
        val nonDurationParts = mutableListOf<String>()
        for (part in subtitleRuns) {
            val trimmed = part.trim()
            val parsedDuration = parseDurationText(trimmed)
            if (parsedDuration != null && durationMs == 0L) {
                durationMs = parsedDuration
            } else if (!trimmed.endsWith("plays", ignoreCase = true) && !trimmed.endsWith("views", ignoreCase = true)) {
                nonDurationParts += trimmed
            }
        }

        val artist = nonDurationParts.firstOrNull().orEmpty().ifBlank { "Unknown artist" }
        val album = nonDurationParts.getOrNull(1).orEmpty()

        val thumbUrl = extractBestThumbnail(renderer["thumbnail"]) ?: defaultThumbUrl(videoId)
        val isExplicit = renderer.toString().contains("MUSIC_EXPLICIT_BADGE")

        return Track(
            id = videoId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            thumbnailUrl = upgradeThumbSize(thumbUrl),
            isExplicit = isExplicit,
        )
    }

    private fun findFirstVideoId(element: JsonElement): String? {
        var found: String? = null
        walkJson(element) { obj ->
            if (found != null) return@walkJson
            val vid = obj["videoId"]?.jsonPrimitive?.contentOrNull
            if (!vid.isNullOrBlank() && vid.length in 8..16) {
                found = vid
            }
        }
        return found
    }

    private fun extractRunsText(element: JsonElement): String =
        extractRunsList(element).joinToString("")

    private fun extractRunsList(element: JsonElement): List<String> {
        val runs = mutableListOf<String>()
        walkJson(element) { obj ->
            val arr = obj["runs"] as? JsonArray ?: return@walkJson
            for (item in arr) {
                val text = (item as? JsonObject)?.get("text") as? JsonPrimitive
                text?.contentOrNull?.let { runs += it }
            }
        }
        return runs
    }

    private fun extractBestThumbnail(element: JsonElement?): String? {
        if (element == null) return null
        var bestUrl: String? = null
        var bestWidth = -1
        walkJson(element) { obj ->
            val arr = obj["thumbnails"] as? JsonArray ?: return@walkJson
            for (item in arr) {
                val tObj = item as? JsonObject ?: continue
                val url = tObj["url"]?.jsonPrimitive?.contentOrNull ?: continue
                val w = tObj["width"]?.jsonPrimitive?.intOrNull ?: 0
                if (w >= bestWidth) {
                    bestWidth = w
                    bestUrl = url
                }
            }
        }
        return bestUrl
    }

    internal fun extractRadioTracksFromElement(element: JsonElement): List<Track> {
        val tracks = mutableListOf<Track>()
        walkJsonSkipping(element, skipKeys = setOf("counterpart")) { obj ->
            val panel = obj["playlistPanelVideoRenderer"]?.jsonObject
            if (panel != null) {
                parsePlaylistPanelVideo(panel)?.let { tracks += it }
                return@walkJsonSkipping
            }
            val listItem = obj["musicResponsiveListItemRenderer"]?.jsonObject
            if (listItem != null) {
                parseMusicListItem(listItem)?.let { tracks += it }
            }
        }
        return tracks
    }

    private fun parsePlaylistPanelVideo(renderer: JsonObject): Track? {
        val videoId = renderer["videoId"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.length in 8..16 }
            ?: findFirstVideoId(renderer)
            ?: return null

        val title = renderer["title"]
            ?.let { extractRunsText(it).trim() }
            ?.takeIf { it.isNotBlank() } ?: return null

        val shortByline = renderer["shortBylineText"]
            ?.let { extractRunsText(it).trim() }
            .orEmpty()

        val longBylineParts = renderer["longBylineText"]
            ?.let { extractRunsList(it) }
            .orEmpty()
            .map { it.trim() }
            .filter { part ->
                part.isNotBlank() &&
                    part != "•" &&
                    part != "·" &&
                    !part.endsWith("plays", ignoreCase = true) &&
                    !part.endsWith("views", ignoreCase = true) &&
                    !YEAR_REGEX.matches(part)
            }

        val artist = shortByline
            .ifBlank { longBylineParts.firstOrNull().orEmpty() }
            .ifBlank { "Unknown artist" }

        val album = longBylineParts.getOrNull(1)
            ?.takeIf { !it.equals(artist, ignoreCase = true) }
            .orEmpty()

        val durationText = renderer["lengthText"]?.let { extractRunsText(it).trim() }.orEmpty()
        val durationMs = parseDurationText(durationText) ?: 0L

        val thumbUrl = extractBestThumbnail(renderer["thumbnail"]) ?: defaultThumbUrl(videoId)
        val isExplicit = renderer["badges"]?.toString()?.contains("MUSIC_EXPLICIT_BADGE") == true

        return Track(
            id = videoId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            thumbnailUrl = upgradeThumbSize(thumbUrl),
            isExplicit = isExplicit,
        )
    }

    private fun walkJson(element: JsonElement, onObject: (JsonObject) -> Unit) {
        when (element) {
            is JsonObject -> {
                onObject(element)
                for (value in element.values) walkJson(value, onObject)
            }
            is JsonArray -> {
                for (item in element) walkJson(item, onObject)
            }
            else -> Unit
        }
    }

    private fun walkJsonSkipping(
        element: JsonElement,
        skipKeys: Set<String>,
        onObject: (JsonObject) -> Unit,
    ) {
        when (element) {
            is JsonObject -> {
                onObject(element)
                for ((key, value) in element) {
                    if (key in skipKeys) continue
                    walkJsonSkipping(value, skipKeys, onObject)
                }
            }
            is JsonArray -> {
                for (item in element) walkJsonSkipping(item, skipKeys, onObject)
            }
            else -> Unit
        }
    }

    private data class AudioCandidate(
        val url: String,
        val mime: String,
        val bitrate: Int,
        val itag: Int,
        val contentLength: Long,
    )

    private data class ClientProfile(
        val name: String,
        val version: String,
        val headerId: String,
        val userAgent: String,
        val deviceMake: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val deviceModel: String? = null,
    )

    companion object {
        private const val WEB_REMIX_VERSION = "1.20260301.01.00"
        private const val VISIONOS_VERSION = "1.02"
        const val VISIONOS_UA =
            "com.google.ios.youtube/1.02 (RealityDevice14,1; U; CPU visionOS 25_6_0 like Mac OS X;)"
        private const val SONGS_FILTER_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        private const val DEFAULT_WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"

        private val HLS_AUDIO_URI_REGEX = Regex("""#EXT-X-MEDIA:[^\r\n]*URI="([^"]+)"[^\r\n]*TYPE=AUDIO""")
        private val YEAR_REGEX = Regex("^\\d{4}$")

        private val FALLBACK_PLAYER_CLIENTS = listOf(
            ClientProfile(
                name = "IOS",
                version = "21.03.2",
                headerId = "5",
                userAgent = "com.google.ios.youtube/21.03.2 (iPhone16,2; U; CPU iOS 18_7_2 like Mac OS X;)",
                deviceMake = "Apple",
                osName = "iOS",
                osVersion = "18.7.2.22H124",
                deviceModel = "iPhone16,2",
            ),
            ClientProfile(
                name = "ANDROID_VR",
                version = "1.65.10",
                headerId = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                deviceMake = "Oculus",
                osName = "Android",
                osVersion = "12L",
                deviceModel = "Quest 3",
            ),
        )

        fun defaultThumbUrl(videoId: String): String =
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        fun upgradeThumbSize(url: String): String =
            url.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")

        fun parseDurationText(raw: String): Long? {
            val parts = raw.split(":")
            if (parts.size !in 2..3) return null
            val nums = parts.map { it.toLongOrNull() ?: return null }
            val seconds = when (nums.size) {
                2 -> nums[0] * 60 + nums[1]
                3 -> nums[0] * 3600 + nums[1] * 60 + nums[2]
                else -> return null
            }
            return seconds * 1000L
        }
    }
}
