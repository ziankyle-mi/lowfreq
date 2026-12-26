package dev.ziankyle.lowfreq.core.data.recommendation

import dev.ziankyle.lowfreq.core.model.Track
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackTest {
    private val song = Track("a", "夜空", "Luna", "Night", 180000)
    private val entry = Dismissal(song).copy(neighbors = setOf("b"))
    private val feedback = Feedback(listOf(entry))

    @Test
    fun savedFeedbackDistinguishesAlternateUploadsFromUnrelatedSongs() {
        val restored = Feedback(Json.decodeFromString(Json.encodeToString(feedback.entries)))
        assertTrue(restored.rejects(song.copy(id = "other", title = "夜空 (Official Audio)")))
        val other = song.copy(id = "new", title = "星")
        assertFalse(restored.rejects(other))
        assertTrue(restored.penalty(other) > restored.penalty(other.copy(album = "Day")))
        assertFalse(Feedback().excluded(song))
    }

    @Test
    fun startsAndDismissedTracksDoNotSeedRecommendations() {
        val event = PlayEvent("a", "Luna", 100L)
        assertFalse(Feedback().accepts(event, emptyMap()))
        assertTrue(Feedback().accepts(event.copy(skipped = true), emptyMap()))
        assertFalse(feedback.accepts(event.copy(listenMs = 170000), emptyMap()))
        assertTrue(feedback.accepts(event.copy(trackId = "c", listenMs = 170000), emptyMap()))
    }

    @Test
    fun bothFeedsExcludeDismissalsAndNearbyRadioResults() {
        val seed = Track("s", "Morning", "Dawn", durationMs = 180000)
        val events = listOf(PlayEvent("s", "Dawn", System.currentTimeMillis(), listenMs = 140000))
        val known = mapOf("s" to seed)
        val bucket = listOf(
            song,
            Track("b", "Neighbor", "Twilight", durationMs = 180000),
            Track("c", "Distance", "River", durationMs = 180000),
        )
        val profile = RecommendationEngine.buildTasteProfile(events, known, emptyList(), emptyList())
        val picks = RecommendationEngine.rankCandidates(listOf(bucket), profile, feedback = feedback)
        assertEquals(listOf("c"), picks.map { it.id })
        val plan = RecommendationEngine.buildRecentRecommendationPlan(events, known, emptyList())
        val recent = RecommendationEngine.rankRecentRecommendations(
            plan.anchors.map { it to bucket }, plan, feedback = feedback,
        )
        assertEquals(listOf("c"), recent.map { it.track.id })
    }
}
