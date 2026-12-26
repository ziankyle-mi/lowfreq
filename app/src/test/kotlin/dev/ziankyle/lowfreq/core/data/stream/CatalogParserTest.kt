package dev.ziankyle.lowfreq.core.data.stream

import dev.ziankyle.lowfreq.core.model.CatalogItem
import dev.ziankyle.lowfreq.core.model.PageKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogParserTest {
    private fun parse(json: String) = Json.parseToJsonElement(json).jsonObject
    private fun link(id: String) = """"navigationEndpoint":{"browseEndpoint":{"browseId":"$id"}}"""
    private fun row(title: String, fields: String) = """
        {"musicResponsiveListItemRenderer":{
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}}],
            $fields
        }}
    """
    private val artist = CatalogItem("UCtest", PageKind.ARTIST, "Atlas")
    private val album = CatalogItem("MPREabc", PageKind.ALBUM, "North", "cover", artist.title)

    @Test fun separatesArtistsAndAlbumsByDestination() {
        val a = row("Atlas", link("MPLAUCtest"))
        val b = row("North", link(album.id))
        val root = parse("""{"contents":[$a,$b,$a]}""")
        assertEquals(listOf(artist), CatalogParser.results(root, PageKind.ARTIST))
        assertEquals(listOf(album.id), CatalogParser.results(root, PageKind.ALBUM).map { it.id })
    }

    @Test fun separatesArtistReleasesFromSuggestedMusic() {
        fun carousel(label: String) = """
            {"musicCarouselShelfRenderer":{
                "header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"$label",${link("MPAD123")}}]}}},
                "contents":[{"musicTwoRowItemRenderer":{${link(album.id)},"title":{"runs":[{"text":"North"}]},
                    "subtitle":{"runs":[{"text":"2025"}]}}}]
            }}
        """
        val page = CatalogParser.page(parse("""{"contents":[${carousel("Albums")},${carousel("Fans might also like")}]}"""), artist)
        val shelf = page.shelves.single()
        assertEquals("MPAD123", shelf.more?.id)
        assertEquals("2025", shelf.releases.single().year)
        assertEquals("Atlas", shelf.releases.single().artist)
        assertTrue(page.tracks.isEmpty())
    }

    @Test fun albumKeepsTrackOrderUsesHeaderAndIgnoresUnplayableRows() {
        fun track(title: String, id: String) = row(title, """
            "playlistItemData":{"videoId":"$id"},
            "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"3:21"}]}}}]
        """)
        val root = parse("""
            {"musicResponsiveHeaderRenderer":{"subtitle":{"runs":[{"text":"Album"},{"text":"2024"}]}},
             "contents":[{"musicShelfRenderer":{"contents":[
                ${track("Second", "second_0001")},${track("Missing", "")},${track("First", "first_00002")}
             ],"continuations":[{"nextContinuationData":{"continuation":"next"}}]}},
             {"musicCarouselShelfRenderer":{"contents":[${track("Other", "other_00003")}]}}]}
        """)
        val page = CatalogParser.page(root, album)
        assertEquals("next", CatalogParser.continuation(root))
        assertEquals("2024", page.item.year)
        assertEquals(listOf("Second", "First"), page.tracks.map { it.title })
        assertTrue(page.tracks.all {
            it.artist == "Atlas" && it.album == "North" && it.durationMs == 201000L && it.thumbnailUrl == "cover"
        })
    }
}
