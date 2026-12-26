package dev.ziankyle.lowfreq.core.data.recommendation

import dev.ziankyle.lowfreq.core.model.Track
import kotlinx.serialization.Serializable

private fun Track.songKey(): String {
    val name = title.substringBefore(" (").substringBefore(" [").trim().lowercase()
    return if (name.isBlank() || artist.isBlank()) id else artist.trim().lowercase() + "\n" + name
}

@Serializable
data class Dismissal(
    val id: String,
    val key: String,
    val artist: String,
    val album: String,
    val neighbors: Set<String> = emptySet(),
) {
    constructor(track: Track) : this(track.id, track.songKey(), track.artist.trim().lowercase(), track.album.trim().lowercase())

    fun matches(track: Track) = id == track.id || key == track.songKey()
}

class Feedback(val entries: List<Dismissal> = emptyList()) {
    private val ids = entries.mapTo(hashSetOf()) { it.id }
    private val keys = entries.mapTo(hashSetOf()) { it.key }
    private val neighbors = entries.flatMapTo(hashSetOf()) { it.neighbors }
    private val artists = entries.groupBy { it.artist }

    fun rejects(track: Track) = track.id in ids || track.songKey() in keys
    fun excluded(track: Track) = track.id in neighbors || rejects(track)

    fun penalty(track: Track): Double {
        val sameArtist = artists[track.artist.trim().lowercase()] ?: return 0.0
        val album = track.album.trim().lowercase()
        return if (album.isNotEmpty() && sameArtist.any { it.album == album }) 4.0 else 0.8
    }

    fun accepts(event: PlayEvent, known: Map<String, Track>): Boolean =
        (event.listenMs > 0 || event.skipped) && event.trackId !in ids &&
            known[event.trackId]?.let(::rejects) != true
}
