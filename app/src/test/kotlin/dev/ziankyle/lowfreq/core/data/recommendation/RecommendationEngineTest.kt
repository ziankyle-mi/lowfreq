package dev.ziankyle.lowfreq.core.data.recommendation

import dev.ziankyle.lowfreq.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RecommendationEngineTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        durationMs: Long = 210_000L,
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        durationMs = durationMs,
    )

    @Test
    fun fiveFrankOceanPlaysYieldMiddleGroundBlendAndNonAdjacentArtists() {
        val now = 1_750_000_000_000L
        val playedFrank = listOf(
            track("fo_1", "Nights", "Frank Ocean"),
            track("fo_2", "Seigfried", "Frank Ocean"),
            track("fo_3", "Self Control", "Frank Ocean"),
            track("fo_4", "Ivy", "Frank Ocean"),
            track("fo_5", "White Ferrari", "Frank Ocean"),
        )
        val knownMap = playedFrank.associateBy { it.id }
        val events = playedFrank.mapIndexed { idx, t ->
            PlayEvent(trackId = t.id, artist = t.artist, playedAt = now - (idx * 60_000L))
        }

        val profile = RecommendationEngine.buildTasteProfile(
            playEvents = events,
            knownTracks = knownMap,
            likedTracks = emptyList(),
            playlistTracks = emptyList(),
            nowMs = now,
        )

        assertEquals("frank ocean", profile.dominantArtist)
        assertTrue(profile.dominanceRatio > 0.9)
        assertEquals(3, profile.seedTracks.size)
        assertTrue(profile.seedTracks.all { it.artist == "Frank Ocean" })

        // Radio buckets returning other Frank Ocean cuts + same-vibe artists + junk uploads
        val bucket1 = listOf(
            track("fo_1", "Nights", "Frank Ocean"), // already played, should be excluded
            track("fo_6", "Pyramids", "Frank Ocean"),
            track("fo_7", "Pink + White", "Frank Ocean"),
            track("dc_1", "Get You", "Daniel Caesar"),
            track("bo_1", "Charcoal Baby", "Blood Orange"),
            track("sza_1", "Drew Barrymore", "SZA"),
            track("sl_1", "Dark Red", "Steve Lacy"),
            track("junk_1", "Frank Ocean Slowed + Reverb 1 Hour", "LoFi Channel", durationMs = 3_600_000L),
            track("fo_8", "Lost", "Frank Ocean"),
            track("fo_9", "Chanel", "Frank Ocean"),
            track("fo_10", "Novacane", "Frank Ocean"),
        )
        val bucket2 = listOf(
            track("dc_1", "Get You", "Daniel Caesar"), // multi-seed consensus!
            track("dij_1", "The Dress", "Dijon"),
            track("sam_1", "Blood On Me", "Sampha"),
            track("sol_1", "Cranes in the Sky", "Solange"),
            track("bf_1", "Gravity", "Brent Faiyaz"),
            track("ku_1", "Melting", "Kali Uchis"),
            track("ty_1", "See You Again", "Tyler, The Creator"),
            track("fo_6", "Pyramids", "Frank Ocean"), // multi-seed consensus!
            track("bo_2", "Jewelry", "Blood Orange"),
            track("sza_2", "Good Days", "SZA"),
        )

        val picks = RecommendationEngine.rankCandidates(
            radioBuckets = listOf(bucket1, bucket2),
            profile = profile,
            limit = 12,
        )

        assertEquals(12, picks.size)

        // None of the 5 just-played Frank Ocean tracks should repeat
        val playedIds = playedFrank.map { it.id }.toSet()
        assertTrue(picks.none { it.id in playedIds })

        // Junk slowed+reverb / 1-hour mix must be rejected
        assertTrue(picks.none { it.id == "junk_1" })

        // Middle-ground artist cap: max 4 Frank Ocean tracks, rest are same-feel artists
        val frankCount = picks.count { it.artist == "Frank Ocean" }
        assertTrue("Expected 1..4 Frank Ocean tracks, got $frankCount", frankCount in 1..4)
        val otherArtistCount = picks.size - frankCount
        assertTrue("Expected at least 8 same-feel tracks, got $otherArtistCount", otherArtistCount >= 8)

        // Multi-seed consensus tracks should rank near the very top
        val topFourIds = picks.take(4).map { it.id }.toSet()
        assertTrue("Expected consensus track dc_1 in top 4", "dc_1" in topFourIds)
        assertTrue("Expected consensus track fo_6 in top 4", "fo_6" in topFourIds)

        // No two adjacent tracks should share the same primary artist
        for (i in 1 until picks.size) {
            val prev = RecommendationEngine.primaryArtistNormalized(picks[i - 1].artist)
            val curr = RecommendationEngine.primaryArtistNormalized(picks[i].artist)
            assertFalse("Adjacent duplicate artist at index $i: $curr", prev == curr)
        }
    }

    @Test
    fun contextMatchingBoostsHistoricalTracksForCurrentTimeOfDay() {
        val lateCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 23, 1, 30, 0) // 1:30 AM -> LATE
        }
        val workoutCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 22, 13, 30, 0) // 1:30 PM -> WORKOUT
        }
        val prevLateCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 22, 1, 30, 0) // previous 1:30 AM -> LATE
        }

        assertEquals(ListeningContext.LATE, ListeningContext.fromEpochMillis(lateCal.timeInMillis))
        assertEquals(ListeningContext.WORKOUT, ListeningContext.fromEpochMillis(workoutCal.timeInMillis))
        assertEquals(ListeningContext.COMMUTE, ListeningContext.fromHourOfDay(8))
        assertEquals(ListeningContext.RELAX, ListeningContext.fromHourOfDay(20))

        // Same timestamp age comparison using identical event counts in LATE vs WORKOUT
        val lateTrack = track("aphex_1", "Alberto Balsalm", "Aphex Twin")
        val workoutTrack = track("pusha_1", "If You Know You Know", "Pusha T")
        val known = mapOf(lateTrack.id to lateTrack, workoutTrack.id to workoutTrack)

        val nowAtLate = lateCal.timeInMillis
        val lateProfile = RecommendationEngine.buildTasteProfile(
            playEvents = listOf(
                PlayEvent(lateTrack.id, lateTrack.artist, prevLateCal.timeInMillis),
                PlayEvent(lateTrack.id, lateTrack.artist, prevLateCal.timeInMillis - 60_000L),
                PlayEvent(workoutTrack.id, workoutTrack.artist, workoutCal.timeInMillis),
            ),
            knownTracks = known,
            likedTracks = emptyList(),
            playlistTracks = emptyList(),
            nowMs = nowAtLate,
        )

        assertEquals(ListeningContext.LATE, lateProfile.context)
        assertTrue(lateProfile.seedTracks.any { it.id == lateTrack.id })
    }

    @Test
    fun rejectsGenericMixesAndKeepsLongAmbientTracks() {
        assertTrue(RecommendationEngine.isQualityTrack(track("ok1", "Stone In Focus", "Aphex Twin", 611_000L)))
        assertFalse(RecommendationEngine.isQualityTrack(track("bad1", "Best Workout Mix 2026", "Gym Beats", 240_000L)))
        assertFalse(RecommendationEngine.isQualityTrack(track("bad2", "Nights (Slowed + Reverb)", "Random", 250_000L)))
        assertFalse(RecommendationEngine.isQualityTrack(track("bad3", "Late Night Chill Playlist 1 Hour", "LoFi", 3_600_000L)))
        assertFalse(RecommendationEngine.isQualityTrack(track("bad4", "Short Skit", "Artist", 25_000L)))
    }

    @Test
    fun curatedSeedsReturnDistinctHighTasteSeedsPerContext() {
        for (ctx in ListeningContext.entries) {
            val seeds = CuratedSeeds.forContext(ctx, count = 3)
            assertEquals(3, seeds.size)
            assertEquals(3, seeds.map { it.artist.lowercase() }.distinct().size)
        }
    }

    @Test
    fun focusedModesIsolateSeedsForCodingAndReading() {
        val now = 1_750_000_000_000L
        val codingTrack = track("cod_1", "Xtal", "Aphex Twin")
        val workoutTrack = track("wrk_1", "DNA.", "Kendrick Lamar")
        val readingTrack = track("rd_1", "Avril 14th", "Aphex Twin")
        val known = mapOf(
            codingTrack.id to codingTrack,
            workoutTrack.id to workoutTrack,
            readingTrack.id to readingTrack,
        )
        val events = listOf(
            PlayEvent(workoutTrack.id, workoutTrack.artist, now - 10_000L, mode = HomeMode.WORKOUT.label),
            PlayEvent(codingTrack.id, codingTrack.artist, now - 60_000L, mode = HomeMode.CODING.label),
            PlayEvent(readingTrack.id, readingTrack.artist, now - 120_000L, mode = HomeMode.READING.label),
        )

        val codingProfile = RecommendationEngine.buildTasteProfile(
            playEvents = events,
            knownTracks = known,
            likedTracks = emptyList(),
            playlistTracks = emptyList(),
            mode = HomeMode.CODING,
            nowMs = now,
        )
        assertEquals(ListeningContext.CODING, codingProfile.context)
        assertEquals(listOf(codingTrack), codingProfile.seedTracks)

        val readingProfile = RecommendationEngine.buildTasteProfile(
            playEvents = events,
            knownTracks = known,
            likedTracks = emptyList(),
            playlistTracks = emptyList(),
            mode = HomeMode.READING,
            nowMs = now,
        )
        assertEquals(ListeningContext.READING, readingProfile.context)
        assertEquals(listOf(readingTrack), readingProfile.seedTracks)
    }

    @Test
    fun recentRecommendationsSuppressSkipsBoostConsensusAndRespectExclusions() {
        val now = 1_750_000_000_000L
        val fullTrack1 = track("fo_1", "Seigfried", "Frank Ocean", 335_000L)
        val fullTrack2 = track("bo_1", "Charcoal Baby", "Blood Orange", 242_000L)
        val skippedTrack = track("sk_1", "Random Track", "Skipped Artist", 210_000L)
        val known = listOf(fullTrack1, fullTrack2, skippedTrack).associateBy { it.id }

        val events = listOf(
            PlayEvent(
                trackId = skippedTrack.id,
                artist = skippedTrack.artist,
                playedAt = now - 60_000L,
                listenMs = 6_000L,
                durationMs = 210_000L,
                skipped = true,
            ),
            PlayEvent(
                trackId = skippedTrack.id,
                artist = skippedTrack.artist,
                playedAt = now - 120_000L,
                listenMs = 5_000L,
                durationMs = 210_000L,
                skipped = true,
            ),
            PlayEvent(
                trackId = fullTrack1.id,
                artist = fullTrack1.artist,
                playedAt = now - 180_000L,
                listenMs = 320_000L,
                durationMs = 335_000L,
                skipped = false,
            ),
            PlayEvent(
                trackId = fullTrack2.id,
                artist = fullTrack2.artist,
                playedAt = now - 480_000L,
                listenMs = 230_000L,
                durationMs = 242_000L,
                skipped = false,
            ),
        )

        val plan = RecommendationEngine.buildRecentRecommendationPlan(
            playEvents = events,
            knownTracks = known,
            likedTracks = listOf(fullTrack1),
            nowMs = now,
        )

        assertTrue(plan.hasAnchors)
        assertTrue("Skipped track must not become an anchor", plan.anchors.none { it.track.id == skippedTrack.id })
        assertTrue("Skipped artist should carry a penalty", (plan.skippedArtistPenalties["skipped artist"] ?: 0.0) > 0.0)
        assertTrue("Co-occurring artist should have signal", (plan.artistCoOccurrence["blood orange"] ?: 0.0) > 0.0)

        val sharedTrack = track("dij_1", "The Dress", "Dijon")
        val alreadyInQuickPicks = track("qp_dup", "Already In Quick Picks", "Daniel Caesar")
        val skippedArtistCand = track("sk_2", "Another Cut", "Skipped Artist")

        val bucketA = listOf(
            skippedTrack,
            alreadyInQuickPicks,
            sharedTrack,
            skippedArtistCand,
            track("sam_1", "Blood On Me", "Sampha"),
            track("sol_1", "Cranes in the Sky", "Solange"),
            track("fo_2", "White Ferrari", "Frank Ocean"),
            track("fo_3", "Self Control", "Frank Ocean"),
            track("fo_4", "Ivy", "Frank Ocean"),
        )
        val bucketB = listOf(
            sharedTrack,
            track("fka_1", "Cellophane", "FKA twigs"),
            track("jb_1", "Retrograde", "James Blake"),
            track("ku_1", "Melting", "Kali Uchis"),
            track("sl_1", "Dark Red", "Steve Lacy"),
        )

        val recs = RecommendationEngine.rankRecentRecommendations(
            anchorBuckets = listOf(plan.anchors[0] to bucketA, plan.anchors[1] to bucketB),
            plan = plan,
            excludeTrackIds = setOf(alreadyInQuickPicks.id),
            limit = 8,
        )

        assertEquals(8, recs.size)
        assertTrue("Excluded Quick Picks track must not appear", recs.none { it.track.id == alreadyInQuickPicks.id })
        assertTrue("Skipped track must not appear", recs.none { it.track.id == skippedTrack.id })
        assertEquals("Multi-anchor consensus track should lead", sharedTrack.id, recs.first().track.id)
        assertEquals("shared vibe", recs.first().reason)

        for (i in 1 until recs.size) {
            val prev = RecommendationEngine.primaryArtistNormalized(recs[i - 1].track.artist)
            val curr = RecommendationEngine.primaryArtistNormalized(recs[i].track.artist)
            assertFalse("Adjacent duplicate artist at index $i: $curr", prev == curr)
        }
    }
}
