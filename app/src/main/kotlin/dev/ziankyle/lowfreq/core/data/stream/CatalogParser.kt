package dev.ziankyle.lowfreq.core.data.stream

import dev.ziankyle.lowfreq.core.model.CatalogItem
import dev.ziankyle.lowfreq.core.model.CatalogPage
import dev.ziankyle.lowfreq.core.model.PageKind
import dev.ziankyle.lowfreq.core.model.ReleaseShelf
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.security.SecurityGuard
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object CatalogParser {
    private val year = Regex("""(19|20)\d{2}""")

    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.obj(key: String) = get(key) as? JsonObject
    private fun JsonObject.rows(key: String) = (get(key) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    private fun JsonObject.endpoint() = obj("navigationEndpoint")?.obj("browseEndpoint")
    private fun JsonObject.runs(key: String) = obj(key)?.rows("runs").orEmpty()
    private fun List<JsonObject>.text() = joinToString("") { it.str("text") }.trim()
    private fun JsonObject.columns() = rows("flexColumns").map {
        it.obj("musicResponsiveListItemFlexColumnRenderer")?.runs("text").orEmpty()
    }

    // Stop at the requested renderer. Nested menus and recommendations aren't catalog entries.
    private fun JsonElement.find(vararg keys: String): List<JsonObject> = buildList {
        fun visit(node: JsonElement) {
            when (node) {
                is JsonArray -> node.forEach(::visit)
                is JsonObject -> {
                    val match = keys.firstNotNullOfOrNull { node.obj(it) }
                    if (match != null) add(match) else node.values.forEach(::visit)
                }
                else -> Unit
            }
        }
        visit(this@find)
    }

    private fun JsonObject.artwork(): String {
        val image = get("thumbnail") ?: get("thumbnailRenderer") ?: return ""
        val url = image.find("musicThumbnailRenderer", "croppedSquareThumbnailRenderer")
            .flatMap { it.obj("thumbnail")?.rows("thumbnails").orEmpty() }
            .maxByOrNull { it.str("width").toIntOrNull() ?: 0 }?.str("url").orEmpty()
        return InnerTubeClient.upgradeThumbSize(url)
    }

    private fun List<JsonObject>.artists() = filter {
        it.endpoint()?.str("browseId")?.removePrefix("MPLA")?.startsWith("UC") == true
    }.joinToString(", ") { it.str("text") }

    private fun entry(row: JsonObject, kind: PageKind, fallbackArtist: String = ""): CatalogItem? {
        val columns = row.columns()
        val title = columns.firstOrNull() ?: row.runs("title")
        val endpoint = row.endpoint() ?: title.firstOrNull()?.endpoint() ?: return null
        val id = endpoint.str("browseId").removePrefix("MPLA")
        if (!id.startsWith(if (kind == PageKind.ARTIST) "UC" else "MPRE") || title.text().isBlank()) return null
        val subtitle = columns.getOrNull(1) ?: row.runs("subtitle")
        val parts = subtitle.map { it.str("text").trim() }
        val artist = if (kind == PageKind.ARTIST) "" else subtitle.artists().ifEmpty {
            fallbackArtist.ifEmpty { parts.firstOrNull {
                it.isNotBlank() && it !in listOf("Album", "Single", "EP", "•") && !year.matches(it)
            }.orEmpty() }
        }
        return CatalogItem(id, kind, title.text(), row.artwork(), artist, parts.firstOrNull(year::matches).orEmpty())
    }

    fun results(root: JsonObject, kind: PageKind) =
        root.find("musicResponsiveListItemRenderer", "musicTwoRowItemRenderer")
            .mapNotNull { entry(it, kind) }.distinctBy { it.id }

    private fun more(title: List<JsonObject>, parent: CatalogItem, kind: PageKind): CatalogItem? {
        val endpoint = title.firstOrNull()?.endpoint() ?: return null
        val id = endpoint.str("browseId").ifBlank { return null }
        return CatalogItem(id, kind, title.text(), parent.artwork, parent.title, params = endpoint.str("params").ifBlank { null })
    }

    private fun track(row: JsonObject, parent: CatalogItem): Track? {
        if (row.str("musicItemRendererDisplayPolicy").endsWith("GREY_OUT")) return null
        val columns = row.columns()
        val title = columns.firstOrNull()?.text()?.takeIf { it.isNotEmpty() } ?: return null
        val id = row.obj("playlistItemData")?.str("videoId")
            ?: columns.first().firstOrNull()?.obj("navigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
            ?: row["overlay"]?.find("watchEndpoint")?.firstOrNull()?.str("videoId") ?: return null
        if (!SecurityGuard.isValidVideoId(id)) return null
        val artist = columns.getOrNull(1).orEmpty()
        val album = parent.kind == PageKind.ALBUM
        val duration = row.rows("fixedColumns").firstOrNull()
            ?.obj("musicResponsiveListItemFixedColumnRenderer")?.runs("text")?.text().orEmpty()
        return Track(
            id = id, title = title,
            artist = artist.artists().ifBlank { artist.text() }.ifBlank { parent.artist.ifBlank { parent.title } },
            album = if (album) parent.title else columns.flatten()
                .firstOrNull { it.endpoint()?.str("browseId")?.startsWith("MPRE") == true }?.str("text").orEmpty(),
            durationMs = InnerTubeClient.parseDurationText(duration) ?: 0L,
            thumbnailUrl = row.artwork().ifBlank { if (album) parent.artwork else InnerTubeClient.defaultThumbUrl(id) },
            isExplicit = row["badges"].toString().contains("MUSIC_EXPLICIT_BADGE"),
        )
    }

    fun page(root: JsonObject, requested: CatalogItem): CatalogPage {
        val albumHeader = if (requested.kind == PageKind.ALBUM)
            root.find("musicResponsiveHeaderRenderer", "musicDetailHeaderRenderer").firstOrNull() else null
        val parent = albumHeader?.let { header ->
            requested.copy(
                year = header.runs("subtitle").map { it.str("text") }.firstOrNull(year::matches) ?: requested.year,
                artist = header.runs("straplineTextOne").text().ifBlank { requested.artist },
                artwork = header.artwork().ifBlank { requested.artwork },
            )
        } ?: requested
        val shelf = root.find("musicShelfRenderer", "musicPlaylistShelfRenderer", "musicShelfContinuation",
            "musicPlaylistShelfContinuation").firstOrNull()
        val rows = shelf?.rows("contents") ?: root.find("appendContinuationItemsAction")
            .flatMap { it.rows("continuationItems") }
        val tracks = rows.mapNotNull { it.obj("musicResponsiveListItemRenderer")?.let { row -> track(row, parent) } }
        val shelves = when (parent.kind) {
            PageKind.ARTIST -> root.find("musicCarouselShelfRenderer").mapNotNull { carousel ->
                val title = carousel.obj("header")?.obj("musicCarouselShelfBasicHeaderRenderer")?.runs("title").orEmpty()
                if (title.text().lowercase() !in listOf("albums", "singles & eps", "singles", "eps")) return@mapNotNull null
                val entries = carousel.rows("contents").mapNotNull {
                    it.obj("musicTwoRowItemRenderer")?.let { row -> entry(row, PageKind.ALBUM, parent.title) }
                }.distinctBy { it.id }
                if (entries.isEmpty()) null else ReleaseShelf(title.text().lowercase(), entries, more(title, parent, PageKind.RELEASES))
            }
            PageKind.RELEASES -> {
                val entries = root.find("musicTwoRowItemRenderer").mapNotNull { entry(it, PageKind.ALBUM, parent.artist) }
                if (entries.isEmpty()) emptyList() else listOf(ReleaseShelf(parent.title, entries.distinctBy { it.id }))
            }
            else -> emptyList()
        }
        val moreSongs = if (parent.kind == PageKind.ARTIST) more(shelf?.runs("title").orEmpty(), parent, PageKind.SONGS) else null
        return CatalogPage(parent, tracks, shelves, moreSongs)
    }

    fun continuation(root: JsonObject): String? {
        val shelf = root.find("musicShelfRenderer", "musicShelfContinuation", "musicPlaylistShelfRenderer",
            "musicPlaylistShelfContinuation", "gridRenderer", "gridContinuation", "appendContinuationItemsAction").firstOrNull()
        return shelf?.rows("continuations")?.firstOrNull()?.obj("nextContinuationData")?.str("continuation")
            ?: shelf?.find("continuationItemRenderer")?.firstOrNull()?.find("continuationCommand")?.firstOrNull()?.str("token")
    }
}
