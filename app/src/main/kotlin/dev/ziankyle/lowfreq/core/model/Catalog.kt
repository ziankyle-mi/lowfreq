package dev.ziankyle.lowfreq.core.model

enum class SearchFilter(val label: String) {
    ALL("all"), ARTISTS("artists"), SONGS("songs"), ALBUMS("albums"),
}

enum class PageKind { ARTIST, ALBUM, RELEASES, SONGS }

data class CatalogItem(
    val id: String,
    val kind: PageKind,
    val title: String,
    val artwork: String = "",
    val artist: String = "",
    val year: String = "",
    val params: String? = null,
)

data class ReleaseShelf(
    val title: String,
    val releases: List<CatalogItem>,
    val more: CatalogItem? = null,
)

data class CatalogPage(
    val item: CatalogItem,
    val tracks: List<Track> = emptyList(),
    val shelves: List<ReleaseShelf> = emptyList(),
    val moreSongs: CatalogItem? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
)
