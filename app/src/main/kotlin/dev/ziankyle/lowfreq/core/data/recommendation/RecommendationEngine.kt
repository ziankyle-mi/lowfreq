package dev.ziankyle.lowfreq.core.data.recommendation

import dev.ziankyle.lowfreq.core.model.Track
import java.util.Calendar
import java.util.Locale
import kotlin.math.exp
import kotlin.random.Random

/**
 * Home feed modes — displayed as minimal plain text tabs (no pills).
 * `ALL` adapts automatically to listening history + time of day; specific modes
 * run the same multi-seed radio + consensus algorithm tailored to that vibe.
 */
enum class HomeMode(val label: String) {
    ALL("all"),
    RELAX("relax"),
    COMMUTE("commute"),
    WORKOUT("workout"),
    LATE("late"),
    CODING("coding"),
    READING("reading");

    fun toListeningContextOrNull(): ListeningContext? = when (this) {
        ALL -> null
        RELAX -> ListeningContext.RELAX
        COMMUTE -> ListeningContext.COMMUTE
        WORKOUT -> ListeningContext.WORKOUT
        LATE -> ListeningContext.LATE
        CODING -> ListeningContext.CODING
        READING -> ListeningContext.READING
    }

    companion object {
        fun fromLabel(raw: String): HomeMode =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) } ?: ALL
    }
}

/**
 * Listening context used both for automatic time-of-day curation (in `all` mode)
 * and for explicit text-tab modes (`relax`, `commute`, `workout`, `late`, `coding`, `reading`).
 */
enum class ListeningContext {
    COMMUTE,
    WORKOUT,
    RELAX,
    LATE,
    CODING,
    READING;

    companion object {
        fun fromEpochMillis(epochMs: Long): ListeningContext {
            val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
            return fromHourOfDay(cal.get(Calendar.HOUR_OF_DAY))
        }

        fun fromHourOfDay(hour: Int): ListeningContext = when (hour) {
            in 6..10, in 16..18 -> COMMUTE
            in 11..15 -> WORKOUT
            in 19..21 -> RELAX
            else -> LATE // 22..23, 0..5
        }
    }
}

data class PlayEvent(
    val trackId: String,
    val artist: String,
    val playedAt: Long,
    val mode: String = HomeMode.ALL.label,
    val listenMs: Long = 0L,
    val durationMs: Long = 0L,
    val skipped: Boolean = false,
) {
    val completionRatio: Double
        get() = if (durationMs > 0L) {
            (listenMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

    /** Engagement multiplier: penalizes early skips and rewards deep/full listens. */
    val engagementMultiplier: Double
        get() = when {
            skipped -> -0.65
            durationMs > 0L && completionRatio >= 0.75 -> 1.45
            listenMs >= 120_000L -> 1.35
            durationMs > 0L && listenMs in 1L..19_999L && completionRatio < 0.25 -> -0.50
            else -> 1.0
        }

    val isNegativeSignal: Boolean
        get() = skipped || (durationMs > 0L && listenMs in 1L..19_999L && completionRatio < 0.25)
}

data class RecentAnchor(
    val track: Track,
    val weight: Double,
)

data class RecentRecommendation(
    val track: Track,
    val reason: String,
    val score: Double,
)

data class RecentRecommendationPlan(
    val anchors: List<RecentAnchor>,
    val artistAffinity: Map<String, Double>,
    val artistCoOccurrence: Map<String, Double>,
    val skippedTrackIds: Set<String>,
    val skippedArtistPenalties: Map<String, Double>,
    val recentTrackIds: Set<String>,
    val recentTitleArtistKeys: Set<String>,
    val likedTrackIds: Set<String>,
    val anchorSummary: String,
) {
    val hasAnchors: Boolean get() = anchors.isNotEmpty()
}

data class CuratedSeed(
    val artist: String,
    val title: String,
) {
    val searchQuery: String get() = "$artist $title"
}

data class TasteProfile(
    val seedTracks: List<Track>,
    val artistAffinity: Map<String, Double>,
    val dominantArtist: String?,
    val dominanceRatio: Double,
    val recentTrackIds: Set<String>,
    val recentTitleArtistKeys: Set<String>,
    val likedTrackIds: Set<String>,
    val skippedTrackIds: Set<String> = emptySet(),
    val context: ListeningContext,
    val mode: HomeMode = HomeMode.ALL,
) {
    val hasHistory: Boolean get() = seedTracks.isNotEmpty()
}

/**
 * Curated, non-generic reference seeds per context for cold-start and mode-focused radios.
 * Chosen for strong sonic identity so YouTube Music's RDAMVM radio branches into cohesive,
 * high-taste catalogs rather than generic stock playlists.
 */
object CuratedSeeds {

    private val lateSeeds = listOf(
        CuratedSeed("Frank Ocean", "Seigfried"),
        CuratedSeed("Frank Ocean", "Nights"),
        CuratedSeed("Aphex Twin", "Alberto Balsalm"),
        CuratedSeed("Burial", "Archangel"),
        CuratedSeed("Blood Orange", "Charcoal Baby"),
        CuratedSeed("Radiohead", "Nude"),
        CuratedSeed("James Blake", "Retrograde"),
        CuratedSeed("Sampha", "Blood On Me"),
        CuratedSeed("Beach House", "Space Song"),
        CuratedSeed("FKA twigs", "Cellophane"),
    )

    private val commuteSeeds = listOf(
        CuratedSeed("Freddie Gibbs", "1985"),
        CuratedSeed("Madvillain", "Accordion"),
        CuratedSeed("Kendrick Lamar", "Money Trees"),
        CuratedSeed("Kaytranada", "10%"),
        CuratedSeed("Tame Impala", "Let It Happen"),
        CuratedSeed("Tyler, The Creator", "911 Mr. Lonely"),
        CuratedSeed("SZA", "Drew Barrymore"),
        CuratedSeed("Nujabes", "Feather"),
        CuratedSeed("Anderson .Paak", "Come Down"),
        CuratedSeed("A Tribe Called Quest", "Electric Relaxation"),
    )

    private val workoutSeeds = listOf(
        CuratedSeed("Pusha T", "If You Know You Know"),
        CuratedSeed("Denzel Curry", "Walkin"),
        CuratedSeed("Kendrick Lamar", "DNA."),
        CuratedSeed("Fred again..", "Rumble"),
        CuratedSeed("Travis Scott", "90210"),
        CuratedSeed("Justice", "Genesis"),
        CuratedSeed("Baby Keem", "Family Ties"),
        CuratedSeed("Gesaffelstein", "Pursuit"),
        CuratedSeed("JID", "Dance Now"),
        CuratedSeed("Vince Staples", "Big Fish"),
    )

    private val relaxSeeds = listOf(
        CuratedSeed("Frank Ocean", "Pink + White"),
        CuratedSeed("Daniel Caesar", "Get You"),
        CuratedSeed("Khruangbin", "White Gloves"),
        CuratedSeed("Sade", "Kiss of Life"),
        CuratedSeed("Men I Trust", "Show Me How"),
        CuratedSeed("Steve Lacy", "Dark Red"),
        CuratedSeed("Erykah Badu", "Didn't Cha Know"),
        CuratedSeed("Cleo Sol", "When I'm in Your Arms"),
        CuratedSeed("Dijon", "The Dress"),
        CuratedSeed("Solange", "Cranes in the Sky"),
    )

    private val codingSeeds = listOf(
        CuratedSeed("Aphex Twin", "Xtal"),
        CuratedSeed("Boards of Canada", "Roygbiv"),
        CuratedSeed("Four Tet", "Two Thousand and Seventeen"),
        CuratedSeed("Floating Points", "Bias"),
        CuratedSeed("Bicep", "Glue"),
        CuratedSeed("Jon Hopkins", "Open Eye Signal"),
        CuratedSeed("Rival Consoles", "Untravel"),
        CuratedSeed("Nils Frahm", "Says"),
        CuratedSeed("Tycho", "Awake"),
        CuratedSeed("Caribou", "Odessa"),
    )

    private val readingSeeds = listOf(
        CuratedSeed("Brian Eno", "An Ending (Ascent)"),
        CuratedSeed("Ryuichi Sakamoto", "Merry Christmas Mr. Lawrence"),
        CuratedSeed("Aphex Twin", "Avril 14th"),
        CuratedSeed("Hiroshi Yoshimura", "Green"),
        CuratedSeed("Nils Frahm", "Ambre"),
        CuratedSeed("Max Richter", "On the Nature of Daylight"),
        CuratedSeed("Ichiko Aoba", "Porcelain"),
        CuratedSeed("Olafur Arnalds", "Near Light"),
        CuratedSeed("Grouper", "Headache"),
        CuratedSeed("Harold Budd", "Balthus Bemused by Color"),
    )

    fun forContext(
        context: ListeningContext,
        count: Int = 3,
        random: Random = Random.Default,
    ): List<CuratedSeed> {
        val pool = when (context) {
            ListeningContext.LATE -> lateSeeds
            ListeningContext.COMMUTE -> commuteSeeds
            ListeningContext.WORKOUT -> workoutSeeds
            ListeningContext.RELAX -> relaxSeeds
            ListeningContext.CODING -> codingSeeds
            ListeningContext.READING -> readingSeeds
        }
        return pool.shuffled(random)
            .distinctBy { it.artist.lowercase(Locale.US) }
            .take(count)
    }
}

/**
 * Local-first Quick Picks recommendation engine:
 * 1. Builds a time-decayed, context-aware TasteProfile from SQLite play events, likes & playlists.
 * 2. In `all` mode: selects 3 seed tracks driven by session momentum (e.g. a 5-song Frank Ocean run)
 *    plus automatic time-of-day context matching.
 * 3. In specific modes (`relax`, `commute`, `workout`, `late`, `coding`, `reading`): prioritizes
 *    the user's own history recorded in that mode and blends with curated non-generic seeds.
 * 4. Scores multi-seed radio candidates using consensus overlap, artist affinity, quality/anti-generic
 *    filtering, recency suppression, and middle-ground artist diversity spacing.
 */
object RecommendationEngine {

    const val TARGET_QUICK_PICKS = 12
    const val TARGET_RECENT_RECOMMENDATIONS = 10
    private const val HALF_LIFE_MS = 18.0 * 60.0 * 60.0 * 1000.0 // 18 hours
    private const val RECENT_HALF_LIFE_MS = 6.0 * 60.0 * 60.0 * 1000.0 // 6 hours for recent-play shelf
    private const val SESSION_GAP_MS = 35L * 60L * 1000L // 35 min co-occurrence window
    private const val LN2 = 0.6931471805599453
    private const val MIN_DURATION_MS = 60_000L // skip tiny skits / shorts
    private const val MAX_DURATION_MS = 12L * 60L * 1000L // allow long ambient cuts while dropping 1hr loops

    private val JUNK_TITLE_PATTERNS = listOf(
        Regex("\\b1\\s*hour\\b", RegexOption.IGNORE_CASE),
        Regex("\\b2\\s*hours?\\b", RegexOption.IGNORE_CASE),
        Regex("\\bslowed\\s*(\\+|and|&)?\\s*reverb\\b", RegexOption.IGNORE_CASE),
        Regex("\\bsped\\s*up\\b", RegexOption.IGNORE_CASE),
        Regex("\\bnightcore\\b", RegexOption.IGNORE_CASE),
        Regex("\\bkaraoke\\b", RegexOption.IGNORE_CASE),
        Regex("\\b8d\\s*audio\\b", RegexOption.IGNORE_CASE),
        Regex("\\blyrics?\\s*video\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(full\\s+album|playlist|compilation|megamix|nonstop\\s+mix)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(workout|study|sleep|chill|commute|coding|reading)\\s+(mix|music|playlist|beats)\\b", RegexOption.IGNORE_CASE),
        Regex("\\binstrumental\\s+(version|beat|loop)\\b", RegexOption.IGNORE_CASE),
        Regex("\\btiktok\\s+(version|remix|mix)\\b", RegexOption.IGNORE_CASE),
    )

    private val ARTIST_SPLIT_REGEX = Regex("\\s*(?:,|&|\\bx\\b|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)\\s*", RegexOption.IGNORE_CASE)
    private val TITLE_PARENS_REGEX = Regex("\\s*[\\(\\[](?:feat\\.?|ft\\.?|official|audio|video|remaster(?:ed)?|explicit|single|album|hq|hd)[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

    private data class ScoredCandidate(
        val track: Track,
        val primaryArtist: String,
        val dedupeKey: String,
        var seedHits: Int = 0,
        var score: Double = 0.0,
    )

    fun buildTasteProfile(
        playEvents: List<PlayEvent>,
        knownTracks: Map<String, Track>,
        likedTracks: List<Track>,
        playlistTracks: List<Track>,
        mode: HomeMode = HomeMode.ALL,
        nowMs: Long = System.currentTimeMillis(),
        maxSeeds: Int = 3,
        seedRotation: Int = 0,
    ): TasteProfile {
        val activeContext = mode.toListeningContextOrNull() ?: ListeningContext.fromEpochMillis(nowMs)
        val sortedEvents = playEvents.sortedByDescending { it.playedAt }

        // In a specific mode (e.g. coding / reading / workout), seed primarily from plays recorded
        // in that mode so switching to `reading` doesn't pull your `workout` bangers.
        val seedEvents = if (mode == HomeMode.ALL) {
            sortedEvents
        } else {
            sortedEvents.filter { it.mode.equals(mode.label, ignoreCase = true) }
        }

        val trackScores = LinkedHashMap<String, Double>()
        val artistScores = LinkedHashMap<String, Double>()
        val skippedTrackIds = HashSet<String>()

        // 1. Play events: strong exponential time decay + session burst + engagement + context match
        seedEvents.forEachIndexed { idx, event ->
            val ageMs = (nowMs - event.playedAt).coerceAtLeast(0L).toDouble()
            val decay = exp(-LN2 * ageMs / HALF_LIFE_MS)
            val sessionBoost = when {
                idx < 5 -> 2.4
                idx < 10 -> 1.5
                idx < 20 -> 1.1
                else -> 1.0
            }
            val eventContext = ListeningContext.fromEpochMillis(event.playedAt)
            val contextBoost = if (mode == HomeMode.ALL && eventContext == activeContext) 1.35 else 1.0
            val engagement = event.engagementMultiplier
            val weight = 2.0 * decay * sessionBoost * contextBoost * engagement

            if (event.isNegativeSignal) {
                skippedTrackIds += event.trackId
                trackScores[event.trackId] = (trackScores[event.trackId] ?: 0.0) + weight
            } else {
                trackScores[event.trackId] = (trackScores[event.trackId] ?: 0.0) + weight
                val artists = extractNormalizedArtists(event.artist)
                artists.forEachIndexed { aIdx, artist ->
                    val share = if (aIdx == 0) 1.0 else 0.55
                    artistScores[artist] = (artistScores[artist] ?: 0.0) + (weight * share)
                }
            }
        }

        // 2. Liked & playlist tracks anchor `ALL` seeds directly; in focused modes they add gentle artist affinity
        val likeTrackWeight = if (mode == HomeMode.ALL) 1.8 else 0.0
        val likeArtistWeight = if (mode == HomeMode.ALL) 1.4 else 0.35
        for (track in likedTracks) {
            if (likeTrackWeight > 0.0) {
                trackScores[track.id] = (trackScores[track.id] ?: 0.0) + likeTrackWeight
            }
            extractNormalizedArtists(track.artist).forEachIndexed { aIdx, artist ->
                val share = if (aIdx == 0) 1.0 else 0.5
                artistScores[artist] = (artistScores[artist] ?: 0.0) + (likeArtistWeight * share)
            }
        }

        val playlistTrackWeight = if (mode == HomeMode.ALL) 0.6 else 0.0
        val playlistArtistWeight = if (mode == HomeMode.ALL) 0.5 else 0.15
        for (track in playlistTracks) {
            if (playlistTrackWeight > 0.0) {
                trackScores[track.id] = (trackScores[track.id] ?: 0.0) + playlistTrackWeight
            }
            extractNormalizedArtists(track.artist).forEachIndexed { aIdx, artist ->
                val share = if (aIdx == 0) 1.0 else 0.45
                artistScores[artist] = (artistScores[artist] ?: 0.0) + (playlistArtistWeight * share)
            }
        }

        val totalArtistScore = artistScores.values.sum().coerceAtLeast(1e-6)
        val sortedArtists = artistScores.entries.sortedByDescending { it.value }
        val topArtistEntry = sortedArtists.firstOrNull()
        val maxArtistScore = topArtistEntry?.value?.coerceAtLeast(1e-6) ?: 1.0
        val normalizedAffinity = sortedArtists.associate { (k, v) -> k to (v / maxArtistScore) }
        val dominanceRatio = if (topArtistEntry != null && (mode == HomeMode.ALL || seedEvents.isNotEmpty())) {
            (topArtistEntry.value / totalArtistScore).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        val candidateTrackPool = trackScores.entries
            .filter { it.value > 0.0 }
            .sortedByDescending { it.value }
            .mapNotNull { knownTracks[it.key] }

        val seeds = selectSeedTracks(
            rankedTracks = candidateTrackPool,
            dominantArtist = if (seedEvents.isNotEmpty() || mode == HomeMode.ALL) topArtistEntry?.key else null,
            dominanceRatio = dominanceRatio,
            maxSeeds = maxSeeds,
            rotation = seedRotation,
        )

        val recentTrackIds = sortedEvents.take(12).map { it.trackId }.toSet()
        val recentTitleArtistKeys = sortedEvents.take(12)
            .mapNotNull { knownTracks[it.trackId] }
            .map { normalizedTrackKey(it) }
            .toSet()

        return TasteProfile(
            seedTracks = seeds,
            artistAffinity = normalizedAffinity,
            dominantArtist = if (seedEvents.isNotEmpty() || mode == HomeMode.ALL) topArtistEntry?.key else null,
            dominanceRatio = dominanceRatio,
            recentTrackIds = recentTrackIds,
            recentTitleArtistKeys = recentTitleArtistKeys,
            likedTrackIds = likedTracks.map { it.id }.toSet(),
            skippedTrackIds = skippedTrackIds,
            context = activeContext,
            mode = mode,
        )
    }

    private fun selectSeedTracks(
        rankedTracks: List<Track>,
        dominantArtist: String?,
        dominanceRatio: Double,
        maxSeeds: Int,
        rotation: Int,
    ): List<Track> {
        if (rankedTracks.isEmpty() || maxSeeds <= 0) return emptyList()

        val rotatedPool = if (rotation > 0 && rankedTracks.size > maxSeeds) {
            val topWindow = rankedTracks.take(minOf(rankedTracks.size, 8))
            val shift = rotation % topWindow.size
            topWindow.drop(shift) + topWindow.take(shift) + rankedTracks.drop(topWindow.size)
        } else {
            rankedTracks
        }

        val chosen = mutableListOf<Track>()
        val chosenIds = HashSet<String>()

        if (dominantArtist != null && dominanceRatio >= 0.45) {
            val dominantTracks = rotatedPool.filter { primaryArtistNormalized(it.artist) == dominantArtist }
            val dominantQuota = if (dominanceRatio >= 0.78) maxSeeds else (maxSeeds - 1).coerceAtLeast(1)
            for (t in dominantTracks) {
                if (chosen.size >= dominantQuota) break
                if (chosenIds.add(t.id)) chosen += t
            }
            for (t in rotatedPool) {
                if (chosen.size >= maxSeeds) break
                if (primaryArtistNormalized(t.artist) != dominantArtist && chosenIds.add(t.id)) {
                    chosen += t
                }
            }
        } else {
            val usedArtists = HashSet<String>()
            for (t in rotatedPool) {
                if (chosen.size >= maxSeeds) break
                val artist = primaryArtistNormalized(t.artist)
                if (artist.isNotBlank() && usedArtists.add(artist) && chosenIds.add(t.id)) {
                    chosen += t
                }
            }
        }

        for (t in rotatedPool) {
            if (chosen.size >= maxSeeds) break
            if (chosenIds.add(t.id)) chosen += t
        }
        return chosen
    }

    fun rankCandidates(
        radioBuckets: List<List<Track>>,
        profile: TasteProfile,
        limit: Int = TARGET_QUICK_PICKS,
        randomJitter: Double = 0.0,
        random: Random = Random.Default,
        feedback: Feedback = Feedback(),
    ): List<Track> {
        if (radioBuckets.isEmpty() || limit <= 0) return emptyList()

        val candidatesById = LinkedHashMap<String, ScoredCandidate>()
        val seedTrackIds = profile.seedTracks.map { it.id }.toSet()

        radioBuckets.forEachIndexed { bucketIndex, bucket ->
            val bucketWeight = when (bucketIndex) {
                0 -> 1.15
                1 -> 1.00
                else -> 0.88
            }
            val seenInBucket = HashSet<String>()
            bucket.forEachIndexed { rankIndex, track ->
                if (feedback.excluded(track) || !isQualityTrack(track)) return@forEachIndexed
                if (track.id in seedTrackIds) return@forEachIndexed
                if (track.id in profile.skippedTrackIds) return@forEachIndexed
                if (!seenInBucket.add(track.id)) return@forEachIndexed

                val dedupeKey = normalizedTrackKey(track)
                val primaryArtist = primaryArtistNormalized(track.artist)
                val positionScore = (1.0 / (1.0 + rankIndex * 0.14)) * bucketWeight

                val existing = candidatesById[track.id]
                if (existing == null) {
                    candidatesById[track.id] = ScoredCandidate(
                        track = track,
                        primaryArtist = primaryArtist,
                        dedupeKey = dedupeKey,
                        seedHits = 1,
                        score = positionScore,
                    )
                } else {
                    existing.seedHits += 1
                    existing.score += positionScore
                }
            }
        }

        if (candidatesById.isEmpty()) return emptyList()

        val deduped = LinkedHashMap<String, ScoredCandidate>()
        for (cand in candidatesById.values) {
            val prev = deduped[cand.dedupeKey]
            if (prev == null || cand.score > prev.score) {
                deduped[cand.dedupeKey] = cand
            }
        }

        val scoredList = deduped.values.map { cand ->
            var finalScore = cand.score - feedback.penalty(cand.track)

            if (cand.seedHits >= 2) {
                finalScore += 1.45 * (cand.seedHits - 1)
            }

            val artistWeights = extractNormalizedArtists(cand.track.artist)
                .mapNotNull { profile.artistAffinity[it] }
            val bestAffinity = artistWeights.maxOrNull() ?: 0.0
            finalScore += bestAffinity * 0.95

            if (profile.dominantArtist != null &&
                cand.primaryArtist != profile.dominantArtist &&
                cand.seedHits >= 2
            ) {
                finalScore += 0.35
            }

            val isVeryRecent = cand.track.id in profile.recentTrackIds ||
                cand.dedupeKey in profile.recentTitleArtistKeys
            if (isVeryRecent) {
                finalScore -= 3.2
            }

            if (!isVeryRecent && cand.track.id in profile.likedTrackIds) {
                finalScore += 0.25
            }

            if (randomJitter > 0.0) {
                finalScore += random.nextDouble(-randomJitter, randomJitter)
            }

            cand.copy(score = finalScore)
        }.sortedByDescending { it.score }

        val dominantArtistCap = when {
            profile.dominantArtist != null && profile.dominanceRatio >= 0.50 -> 4
            profile.dominantArtist != null -> 3
            else -> 2
        }
        val otherArtistCap = 2

        val selected = mutableListOf<Track>()
        val artistCounts = HashMap<String, Int>()
        val remaining = scoredList.toMutableList()

        pickWithDiversity(
            remaining = remaining,
            selected = selected,
            artistCounts = artistCounts,
            limit = limit,
            dominantArtist = profile.dominantArtist,
            dominantCap = dominantArtistCap,
            otherCap = otherArtistCap,
            avoidRecent = true,
            profile = profile,
            enforceNonAdjacent = true,
        )

        if (selected.size < limit) {
            pickWithDiversity(
                remaining = remaining,
                selected = selected,
                artistCounts = artistCounts,
                limit = limit,
                dominantArtist = profile.dominantArtist,
                dominantCap = dominantArtistCap + 1,
                otherCap = otherArtistCap + 1,
                avoidRecent = true,
                profile = profile,
                enforceNonAdjacent = false,
            )
        }

        if (selected.size < limit) {
            pickWithDiversity(
                remaining = remaining,
                selected = selected,
                artistCounts = artistCounts,
                limit = limit,
                dominantArtist = profile.dominantArtist,
                dominantCap = limit,
                otherCap = limit,
                avoidRecent = false,
                profile = profile,
                enforceNonAdjacent = false,
            )
        }

        return selected
    }

    /**
     * Builds a dedicated recommendation plan anchored strictly on recently played tracks.
     * Uses a tight 6-hour half-life, engagement weighting (skip suppression + full-listen boost),
     * repeat-burst amplification, and session artist co-occurrence graph edges.
     */
    fun buildRecentRecommendationPlan(
        playEvents: List<PlayEvent>,
        knownTracks: Map<String, Track>,
        likedTracks: List<Track>,
        nowMs: Long = System.currentTimeMillis(),
        maxAnchors: Int = 4,
        rotation: Int = 0,
    ): RecentRecommendationPlan {
        val sortedEvents = playEvents.sortedByDescending { it.playedAt }
        if (sortedEvents.isEmpty()) {
            return RecentRecommendationPlan(
                anchors = emptyList(),
                artistAffinity = emptyMap(),
                artistCoOccurrence = emptyMap(),
                skippedTrackIds = emptySet(),
                skippedArtistPenalties = emptyMap(),
                recentTrackIds = emptySet(),
                recentTitleArtistKeys = emptySet(),
                likedTrackIds = likedTracks.map { it.id }.toSet(),
                anchorSummary = "",
            )
        }

        val likedIds = likedTracks.map { it.id }.toSet()
        val trackWeights = LinkedHashMap<String, Double>()
        val trackPlayCounts = HashMap<String, Int>()
        val artistWeights = LinkedHashMap<String, Double>()
        val skippedTrackIds = HashSet<String>()
        val skippedArtistCounts = HashMap<String, Int>()

        // Track consecutive non-skipped session events for artist co-occurrence edges
        val positiveSessionEvents = mutableListOf<PlayEvent>()

        sortedEvents.take(60).forEachIndexed { idx, event ->
            val ageMs = (nowMs - event.playedAt).coerceAtLeast(0L).toDouble()
            val decay = exp(-LN2 * ageMs / RECENT_HALF_LIFE_MS)
            val recencyTier = when {
                idx < 3 -> 2.6
                idx < 8 -> 1.75
                idx < 16 -> 1.15
                else -> 0.85
            }

            if (event.isNegativeSignal) {
                skippedTrackIds += event.trackId
                val primary = primaryArtistNormalized(event.artist)
                if (primary.isNotBlank()) {
                    skippedArtistCounts[primary] = (skippedArtistCounts[primary] ?: 0) + 1
                }
                // Damp any earlier score on this skipped track
                trackWeights[event.trackId] = (trackWeights[event.trackId] ?: 0.0) - (1.8 * decay)
            } else {
                positiveSessionEvents += event
                val likedBoost = if (event.trackId in likedIds) 1.2 else 1.0
                val weight = 2.2 * decay * recencyTier * event.engagementMultiplier * likedBoost
                trackPlayCounts[event.trackId] = (trackPlayCounts[event.trackId] ?: 0) + 1
                val repeatBonus = if ((trackPlayCounts[event.trackId] ?: 1) >= 2) 0.55 * decay else 0.0
                trackWeights[event.trackId] = (trackWeights[event.trackId] ?: 0.0) + weight + repeatBonus

                extractNormalizedArtists(event.artist).forEachIndexed { aIdx, artist ->
                    val share = if (aIdx == 0) 1.0 else 0.55
                    artistWeights[artist] = (artistWeights[artist] ?: 0.0) + (weight * share)
                }
            }
        }

        // Build session co-occurrence scores: artists played within 35 minutes of the latest anchor artist
        val latestPositiveArtist = positiveSessionEvents.firstOrNull()?.let { primaryArtistNormalized(it.artist) }
        val coOccurrenceRaw = HashMap<String, Double>()
        for (i in 0 until positiveSessionEvents.lastIndex) {
            val a = positiveSessionEvents[i]
            val b = positiveSessionEvents[i + 1]
            val gap = kotlin.math.abs(a.playedAt - b.playedAt)
            if (gap <= SESSION_GAP_MS) {
                val artistA = primaryArtistNormalized(a.artist)
                val artistB = primaryArtistNormalized(b.artist)
                if (artistA.isNotBlank() && artistB.isNotBlank() && artistA != artistB) {
                    val proximity = 1.0 - (gap.toDouble() / SESSION_GAP_MS.toDouble()) * 0.5
                    if (artistA == latestPositiveArtist) {
                        coOccurrenceRaw[artistB] = (coOccurrenceRaw[artistB] ?: 0.0) + proximity
                    }
                    if (artistB == latestPositiveArtist) {
                        coOccurrenceRaw[artistA] = (coOccurrenceRaw[artistA] ?: 0.0) + proximity
                    }
                    // General session neighborhood signal
                    coOccurrenceRaw[artistA] = (coOccurrenceRaw[artistA] ?: 0.0) + (proximity * 0.35)
                    coOccurrenceRaw[artistB] = (coOccurrenceRaw[artistB] ?: 0.0) + (proximity * 0.35)
                }
            }
        }

        val maxArtist = artistWeights.values.maxOrNull()?.coerceAtLeast(1e-6) ?: 1.0
        val normalizedAffinity = artistWeights.mapValues { (_, v) -> (v / maxArtist).coerceIn(0.0, 1.0) }

        val maxCoOccur = coOccurrenceRaw.values.maxOrNull()?.coerceAtLeast(1e-6) ?: 1.0
        val normalizedCoOccur = coOccurrenceRaw.mapValues { (_, v) -> (v / maxCoOccur).coerceIn(0.0, 1.0) }

        // Only penalize an artist if skipped 2+ times without strong positive affinity
        val skippedArtistPenalties = skippedArtistCounts.mapNotNull { (artist, count) ->
            val posAffinity = normalizedAffinity[artist] ?: 0.0
            if (count >= 2 && posAffinity < 0.35) {
                artist to (count.coerceAtMost(4) * 0.45)
            } else {
                null
            }
        }.toMap()

        val rankedAnchors = trackWeights.entries
            .filter { (id, score) -> score > 0.0 && id !in skippedTrackIds }
            .sortedByDescending { it.value }
            .mapNotNull { (id, score) -> knownTracks[id]?.let { RecentAnchor(it, score) } }

        val rotatedAnchors = if (rotation > 0 && rankedAnchors.size > maxAnchors) {
            val window = rankedAnchors.take(minOf(rankedAnchors.size, 8))
            val shift = rotation % window.size
            window.drop(shift) + window.take(shift) + rankedAnchors.drop(window.size)
        } else {
            rankedAnchors
        }

        // Select up to maxAnchors preferring distinct artists first, then filling by weight
        val selectedAnchors = mutableListOf<RecentAnchor>()
        val usedArtists = HashSet<String>()
        val usedIds = HashSet<String>()
        for (anchor in rotatedAnchors) {
            if (selectedAnchors.size >= maxAnchors) break
            val artist = primaryArtistNormalized(anchor.track.artist)
            if (artist.isNotBlank() && usedArtists.add(artist) && usedIds.add(anchor.track.id)) {
                selectedAnchors += anchor
            }
        }
        for (anchor in rotatedAnchors) {
            if (selectedAnchors.size >= maxAnchors) break
            if (usedIds.add(anchor.track.id)) {
                selectedAnchors += anchor
            }
        }

        val recentWindow = sortedEvents.take(18)
        val recentIds = recentWindow.map { it.trackId }.toSet()
        val recentKeys = recentWindow
            .mapNotNull { knownTracks[it.trackId] }
            .map { normalizedTrackKey(it) }
            .toSet()

        val primaryAnchorTitle = selectedAnchors.firstOrNull()?.track?.title?.take(22)
        val summary = when {
            primaryAnchorTitle == null -> ""
            selectedAnchors.size == 1 -> "from $primaryAnchorTitle"
            else -> "from $primaryAnchorTitle +${selectedAnchors.size - 1}"
        }

        return RecentRecommendationPlan(
            anchors = selectedAnchors,
            artistAffinity = normalizedAffinity,
            artistCoOccurrence = normalizedCoOccur,
            skippedTrackIds = skippedTrackIds,
            skippedArtistPenalties = skippedArtistPenalties,
            recentTrackIds = recentIds,
            recentTitleArtistKeys = recentKeys,
            likedTrackIds = likedIds,
            anchorSummary = summary,
        )
    }

    /**
     * Ranks fresh recommendations across recent-anchor radio buckets using:
     * - Recency/engagement-weighted anchor gravity
     * - Multi-anchor consensus intersection
     * - Session artist co-occurrence + affinity
     * - Skip/recency/duplicate exclusion
     * - Maximal Marginal Relevance (MMR) diversity spacing
     */
    fun rankRecentRecommendations(
        anchorBuckets: List<Pair<RecentAnchor, List<Track>>>,
        plan: RecentRecommendationPlan,
        excludeTrackIds: Set<String> = emptySet(),
        limit: Int = TARGET_RECENT_RECOMMENDATIONS,
        randomJitter: Double = 0.0,
        random: Random = Random.Default,
        feedback: Feedback = Feedback(),
    ): List<RecentRecommendation> {
        if (anchorBuckets.isEmpty() || limit <= 0) return emptyList()

        data class RecentScored(
            val track: Track,
            val primaryArtist: String,
            val dedupeKey: String,
            var anchorHits: Int = 0,
            var baseScore: Double = 0.0,
            var strongestAnchor: Track,
            var strongestAnchorContribution: Double = 0.0,
        )

        val maxAnchorWeight = anchorBuckets.maxOfOrNull { it.first.weight }?.coerceAtLeast(1e-6) ?: 1.0
        val anchorIds = plan.anchors.map { it.track.id }.toSet()
        val anchorArtists = plan.anchors.map { primaryArtistNormalized(it.track.artist) }.toSet()
        val candidatesById = LinkedHashMap<String, RecentScored>()

        anchorBuckets.forEachIndexed { bucketIdx, (anchor, tracks) ->
            val anchorNorm = (anchor.weight / maxAnchorWeight).coerceIn(0.45, 1.0)
            val recencyDecay = when (bucketIdx) {
                0 -> 1.25
                1 -> 1.05
                2 -> 0.90
                else -> 0.78
            }
            val bucketScale = anchorNorm * recencyDecay
            val seenInBucket = HashSet<String>()

            tracks.forEachIndexed { rankIdx, track ->
                if (feedback.excluded(track) || !isQualityTrack(track)) return@forEachIndexed
                if (track.id in anchorIds) return@forEachIndexed
                if (track.id in plan.skippedTrackIds) return@forEachIndexed
                if (track.id in excludeTrackIds) return@forEachIndexed
                if (!seenInBucket.add(track.id)) return@forEachIndexed

                val dedupeKey = normalizedTrackKey(track)
                val primaryArtist = primaryArtistNormalized(track.artist)
                val contribution = (1.0 / (1.0 + rankIdx * 0.13)) * bucketScale

                val existing = candidatesById[track.id]
                if (existing == null) {
                    candidatesById[track.id] = RecentScored(
                        track = track,
                        primaryArtist = primaryArtist,
                        dedupeKey = dedupeKey,
                        anchorHits = 1,
                        baseScore = contribution,
                        strongestAnchor = anchor.track,
                        strongestAnchorContribution = contribution,
                    )
                } else {
                    existing.anchorHits += 1
                    existing.baseScore += contribution
                    if (contribution > existing.strongestAnchorContribution) {
                        existing.strongestAnchor = anchor.track
                        existing.strongestAnchorContribution = contribution
                    }
                }
            }
        }

        if (candidatesById.isEmpty()) return emptyList()

        // Deduplicate alternate uploads/remasters by normalized artist::title
        val deduped = LinkedHashMap<String, RecentScored>()
        for (cand in candidatesById.values) {
            val prev = deduped[cand.dedupeKey]
            if (prev == null || cand.baseScore > prev.baseScore) {
                deduped[cand.dedupeKey] = cand
            }
        }

        val scoredPool = deduped.values.map { cand ->
            var score = cand.baseScore - feedback.penalty(cand.track)

            // Strong graph intersection bonus when a track bridges 2+ recent songs
            if (cand.anchorHits >= 2) {
                score += 1.65 * (cand.anchorHits - 1)
            }

            val artists = extractNormalizedArtists(cand.track.artist)
            val bestAffinity = artists.mapNotNull { plan.artistAffinity[it] }.maxOrNull() ?: 0.0
            val bestCoOccur = artists.mapNotNull { plan.artistCoOccurrence[it] }.maxOrNull() ?: 0.0
            score += bestAffinity * 0.85
            score += bestCoOccur * 0.70

            // Reward fresh discovery artists bridged by multiple anchors
            if (cand.primaryArtist !in anchorArtists && cand.anchorHits >= 2) {
                score += 0.45
            }

            // Penalize artists the user repeatedly skipped
            val skipPenalty = plan.skippedArtistPenalties[cand.primaryArtist] ?: 0.0
            score -= skipPenalty

            val isRecent = cand.track.id in plan.recentTrackIds || cand.dedupeKey in plan.recentTitleArtistKeys
            if (isRecent) {
                score -= 3.6
            }

            if (!isRecent && cand.track.id in plan.likedTrackIds) {
                score += 0.20
            }

            if (randomJitter > 0.0) {
                score += random.nextDouble(-randomJitter, randomJitter)
            }

            cand.copy(baseScore = score)
        }.toMutableList()

        // Maximal Marginal Relevance (MMR) greedy selection:
        // Balances relevance against artist redundancy, zero adjacent duplicates, max 2 per artist
        val selected = mutableListOf<RecentRecommendation>()
        val artistCounts = HashMap<String, Int>()
        val lambda = 0.78

        fun selectPass(avoidRecent: Boolean, maxPerArtist: Int, enforceNonAdjacent: Boolean) {
            while (selected.size < limit && scoredPool.isNotEmpty()) {
                val lastArtist = selected.lastOrNull()?.let { primaryArtistNormalized(it.track.artist) }
                var bestIdx = -1
                var bestMmr = Double.NEGATIVE_INFINITY

                for (i in scoredPool.indices) {
                    val cand = scoredPool[i]
                    val isRecent = cand.track.id in plan.recentTrackIds || cand.dedupeKey in plan.recentTitleArtistKeys
                    if (avoidRecent && isRecent) continue

                    val artistCount = artistCounts[cand.primaryArtist] ?: 0
                    if (artistCount >= maxPerArtist) continue
                    if (enforceNonAdjacent && lastArtist != null && cand.primaryArtist == lastArtist) continue

                    // Redundancy penalty proportional to how often this artist already appears
                    val redundancy = when {
                        artistCount == 0 -> 0.0
                        artistCount == 1 -> 0.55
                        else -> 0.90
                    }
                    val mmr = lambda * cand.baseScore - (1.0 - lambda) * redundancy * 2.5
                    if (mmr > bestMmr) {
                        bestMmr = mmr
                        bestIdx = i
                    }
                }

                if (bestIdx < 0) break
                val picked = scoredPool.removeAt(bestIdx)
                artistCounts[picked.primaryArtist] = (artistCounts[picked.primaryArtist] ?: 0) + 1

                val reason = when {
                    picked.anchorHits >= 2 -> "shared vibe"
                    picked.primaryArtist == primaryArtistNormalized(picked.strongestAnchor.artist) ->
                        "more ${picked.strongestAnchor.artist.lowercase(Locale.US)}"
                    else -> "like ${picked.strongestAnchor.title.lowercase(Locale.US)}"
                }
                selected += RecentRecommendation(
                    track = picked.track,
                    reason = reason,
                    score = picked.baseScore,
                )
            }
        }

        selectPass(avoidRecent = true, maxPerArtist = 2, enforceNonAdjacent = true)
        if (selected.size < limit) {
            selectPass(avoidRecent = true, maxPerArtist = 3, enforceNonAdjacent = false)
        }
        if (selected.size < limit) {
            selectPass(avoidRecent = false, maxPerArtist = limit, enforceNonAdjacent = false)
        }

        return selected
    }

    private fun pickWithDiversity(
        remaining: MutableList<ScoredCandidate>,
        selected: MutableList<Track>,
        artistCounts: HashMap<String, Int>,
        limit: Int,
        dominantArtist: String?,
        dominantCap: Int,
        otherCap: Int,
        avoidRecent: Boolean,
        profile: TasteProfile,
        enforceNonAdjacent: Boolean,
    ) {
        while (selected.size < limit) {
            val lastArtist = selected.lastOrNull()?.let { primaryArtistNormalized(it.artist) }
            val nextIdx = remaining.indexOfFirst { cand ->
                val isRecent = cand.track.id in profile.recentTrackIds ||
                    cand.dedupeKey in profile.recentTitleArtistKeys
                if (avoidRecent && isRecent) return@indexOfFirst false

                val cap = if (dominantArtist != null && cand.primaryArtist == dominantArtist) {
                    dominantCap
                } else {
                    otherCap
                }
                val currentCount = artistCounts[cand.primaryArtist] ?: 0
                if (currentCount >= cap) return@indexOfFirst false

                if (enforceNonAdjacent && lastArtist != null && cand.primaryArtist == lastArtist) {
                    return@indexOfFirst false
                }
                true
            }
            if (nextIdx < 0) break
            val picked = remaining.removeAt(nextIdx)
            selected += picked.track
            artistCounts[picked.primaryArtist] = (artistCounts[picked.primaryArtist] ?: 0) + 1
        }
    }

    fun isQualityTrack(track: Track): Boolean {
        if (track.id.isBlank() || track.title.isBlank()) return false
        if (track.artist.equals("Unknown artist", ignoreCase = true)) return false
        if (track.durationMs > 0L && (track.durationMs < MIN_DURATION_MS || track.durationMs > MAX_DURATION_MS)) {
            return false
        }
        val title = track.title
        if (JUNK_TITLE_PATTERNS.any { it.containsMatchIn(title) }) return false
        val artist = track.artist
        if (JUNK_TITLE_PATTERNS.any { it.containsMatchIn(artist) }) return false
        return true
    }

    fun extractNormalizedArtists(rawArtist: String): List<String> {
        if (rawArtist.isBlank()) return emptyList()
        return ARTIST_SPLIT_REGEX.split(rawArtist)
            .map { normalizeToken(it) }
            .filter { it.isNotBlank() && it != "various artists" && it != "unknown artist" }
            .distinct()
    }

    fun primaryArtistNormalized(rawArtist: String): String =
        extractNormalizedArtists(rawArtist).firstOrNull() ?: normalizeToken(rawArtist)

    fun normalizedTrackKey(track: Track): String {
        val cleanTitle = TITLE_PARENS_REGEX.replace(track.title, "")
        val t = normalizeToken(cleanTitle)
        val a = primaryArtistNormalized(track.artist)
        return "$a::$t"
    }

    private fun normalizeToken(raw: String): String =
        NON_ALNUM_REGEX.replace(raw.lowercase(Locale.US), " ").trim()
}
