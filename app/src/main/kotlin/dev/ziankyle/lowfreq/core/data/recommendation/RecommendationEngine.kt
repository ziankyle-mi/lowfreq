package dev.ziankyle.lowfreq.core.data.recommendation

import dev.ziankyle.lowfreq.core.model.Track
import java.util.Calendar
import java.util.Locale
import kotlin.math.exp
import kotlin.random.Random

/**
 * Automatic time-of-day listening context — drives cold-start curation and subtle
 * context matching without requiring manual mood pills in the UI.
 */
enum class ListeningContext {
    COMMUTE,
    WORKOUT,
    RELAX,
    LATE;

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
)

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
    val context: ListeningContext,
) {
    val hasHistory: Boolean get() = seedTracks.isNotEmpty()
}

/**
 * Curated, non-generic reference seeds per context for cold-start and thin-history blending.
 * Chosen for strong sonic identity so YouTube Music's RDAMVM radio branches into genuinely
 * cohesive, high-taste catalogs rather than generic stock mixes.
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
        }
        return pool.shuffled(random)
            .distinctBy { it.artist.lowercase(Locale.US) }
            .take(count)
    }
}

/**
 * Local-first Quick Picks recommendation engine:
 * 1. Builds a time-decayed, context-aware TasteProfile from SQLite play events, likes & playlists.
 * 2. Selects 3 seed tracks that reflect both current session momentum (e.g. a 5-song Frank Ocean run)
 *    and time-of-day context (commute / workout / relax / late).
 * 3. Scores multi-seed radio candidates using consensus overlap, artist affinity, quality/anti-generic
 *    filtering, recency suppression, and middle-ground artist diversity spacing.
 */
object RecommendationEngine {

    const val TARGET_QUICK_PICKS = 12
    private const val HALF_LIFE_MS = 18.0 * 60.0 * 60.0 * 1000.0 // 18 hours
    private const val LN2 = 0.6931471805599453
    private const val MIN_DURATION_MS = 60_000L // skip tiny skits / shorts
    private const val MAX_DURATION_MS = 12L * 60L * 1000L // allow long ambient cuts (e.g. Aphex Twin) while dropping 1hr loops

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
        Regex("\\b(workout|study|sleep|chill|commute)\\s+(mix|music|playlist|beats)\\b", RegexOption.IGNORE_CASE),
        Regex("\\binstrumental\\s+(version|beat|loop)\\b", RegexOption.IGNORE_CASE),
        Regex("\\btiktok\\s+(version|remix|mix)\\b", RegexOption.IGNORE_CASE),
    )

    private val ARTIST_SPLIT_REGEX = Regex("\\s*(?:,|&|\\bx\\b|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)\\s*", RegexOption.IGNORE_CASE)
    private val TITLE_PARENS_REGEX = Regex("\\s*[\\(\\[](?:feat\\.?|ft\\.?|official|audio|video|remaster(?:ed)?|explicit|single|album|hq|hd)[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

    fun buildTasteProfile(
        playEvents: List<PlayEvent>,
        knownTracks: Map<String, Track>,
        likedTracks: List<Track>,
        playlistTracks: List<Track>,
        nowMs: Long = System.currentTimeMillis(),
        maxSeeds: Int = 3,
        seedRotation: Int = 0,
    ): TasteProfile {
        val currentContext = ListeningContext.fromEpochMillis(nowMs)
        val trackScores = LinkedHashMap<String, Double>()
        val artistScores = LinkedHashMap<String, Double>()

        // 1. Play events: strong exponential time decay + current-session burst + time-of-day match
        val sortedEvents = playEvents.sortedByDescending { it.playedAt }
        sortedEvents.forEachIndexed { idx, event ->
            val ageMs = (nowMs - event.playedAt).coerceAtLeast(0L).toDouble()
            val decay = exp(-LN2 * ageMs / HALF_LIFE_MS)
            val sessionBoost = when {
                idx < 5 -> 2.4
                idx < 10 -> 1.5
                idx < 20 -> 1.1
                else -> 1.0
            }
            val eventContext = ListeningContext.fromEpochMillis(event.playedAt)
            val contextBoost = if (eventContext == currentContext) 1.35 else 1.0
            val weight = 2.0 * decay * sessionBoost * contextBoost

            trackScores[event.trackId] = (trackScores[event.trackId] ?: 0.0) + weight
            val artists = extractNormalizedArtists(event.artist)
            artists.forEachIndexed { aIdx, artist ->
                val share = if (aIdx == 0) 1.0 else 0.55
                artistScores[artist] = (artistScores[artist] ?: 0.0) + (weight * share)
            }
        }

        // 2. Liked tracks: durable taste anchor
        for (track in likedTracks) {
            trackScores[track.id] = (trackScores[track.id] ?: 0.0) + 1.8
            extractNormalizedArtists(track.artist).forEachIndexed { aIdx, artist ->
                val share = if (aIdx == 0) 1.0 else 0.5
                artistScores[artist] = (artistScores[artist] ?: 0.0) + (1.4 * share)
            }
        }

        // 3. Playlist tracks: gentle background signal
        for (track in playlistTracks) {
            trackScores[track.id] = (trackScores[track.id] ?: 0.0) + 0.6
            extractNormalizedArtists(track.artist).forEachIndexed { aIdx, artist ->
                val share = if (aIdx == 0) 1.0 else 0.45
                artistScores[artist] = (artistScores[artist] ?: 0.0) + (0.5 * share)
            }
        }

        // Normalize artist scores to 0.0..1.0 relative to top artist
        val totalArtistScore = artistScores.values.sum().coerceAtLeast(1e-6)
        val sortedArtists = artistScores.entries.sortedByDescending { it.value }
        val topArtistEntry = sortedArtists.firstOrNull()
        val maxArtistScore = topArtistEntry?.value?.coerceAtLeast(1e-6) ?: 1.0
        val normalizedAffinity = sortedArtists.associate { (k, v) -> k to (v / maxArtistScore) }
        val dominanceRatio = if (topArtistEntry != null) {
            (topArtistEntry.value / totalArtistScore).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        // Select up to 3 distinct seed tracks
        val candidateTrackPool = trackScores.entries
            .sortedByDescending { it.value }
            .mapNotNull { knownTracks[it.key] }

        val seeds = selectSeedTracks(
            rankedTracks = candidateTrackPool,
            dominantArtist = topArtistEntry?.key,
            dominanceRatio = dominanceRatio,
            maxSeeds = maxSeeds,
            rotation = seedRotation,
        )

        // Exclude the most recently played songs so Quick Picks recommends fresh songs & cuts
        val recentTrackIds = sortedEvents.take(12).map { it.trackId }.toSet()
        val recentTitleArtistKeys = sortedEvents.take(12)
            .mapNotNull { knownTracks[it.trackId] }
            .map { normalizedTrackKey(it) }
            .toSet()

        return TasteProfile(
            seedTracks = seeds,
            artistAffinity = normalizedAffinity,
            dominantArtist = topArtistEntry?.key,
            dominanceRatio = dominanceRatio,
            recentTrackIds = recentTrackIds,
            recentTitleArtistKeys = recentTitleArtistKeys,
            likedTrackIds = likedTracks.map { it.id }.toSet(),
            context = currentContext,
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

        // Slight rotation on manual pull-to-refresh among top pool so refresh feels alive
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
            // Strong session focus (e.g. 5 Frank Ocean songs): take up to 2 distinct dominant-artist seeds
            // plus 1 secondary seed (if available) to anchor same-vibe expansion without being monotone.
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
            // Diverse listening: prefer seeds from distinct primary artists first
            val usedArtists = HashSet<String>()
            for (t in rotatedPool) {
                if (chosen.size >= maxSeeds) break
                val artist = primaryArtistNormalized(t.artist)
                if (artist.isNotBlank() && usedArtists.add(artist) && chosenIds.add(t.id)) {
                    chosen += t
                }
            }
        }

        // Fill any remaining seed slots from top ranked pool
        for (t in rotatedPool) {
            if (chosen.size >= maxSeeds) break
            if (chosenIds.add(t.id)) chosen += t
        }
        return chosen
    }

    private data class ScoredCandidate(
        val track: Track,
        val primaryArtist: String,
        val dedupeKey: String,
        var seedHits: Int = 0,
        var score: Double = 0.0,
    )

    /**
     * Ranks candidate tracks returned from multiple parallel seed radios.
     *
     * Key behaviors:
     * - Rejects generic / low-quality uploads (1-hour mixes, slowed+reverb, karaoke, etc.).
     * - Strongly rewards multi-seed consensus (tracks appearing across 2+ seed radios).
     * - Enforces middle-ground artist balance: up to 4 tracks for a dominant artist (e.g. Frank Ocean
     *   during a 5-song run) and 2-3 for other artists, so ~4 same-artist + ~8 same-feel artists fill 12 picks.
     * - Interleaves artists so two tracks by the same artist never sit back-to-back.
     */
    fun rankCandidates(
        radioBuckets: List<List<Track>>,
        profile: TasteProfile,
        limit: Int = TARGET_QUICK_PICKS,
        randomJitter: Double = 0.0,
        random: Random = Random.Default,
    ): List<Track> {
        if (radioBuckets.isEmpty() || limit <= 0) return emptyList()

        val candidatesById = LinkedHashMap<String, ScoredCandidate>()
        val seedTrackIds = profile.seedTracks.map { it.id }.toSet()

        radioBuckets.forEachIndexed { bucketIndex, bucket ->
            val bucketWeight = when (bucketIndex) {
                0 -> 1.15 // strongest seed radio
                1 -> 1.00
                else -> 0.88
            }
            val seenInBucket = HashSet<String>()
            bucket.forEachIndexed { rankIndex, track ->
                if (!isQualityTrack(track)) return@forEachIndexed
                if (track.id in seedTrackIds) return@forEachIndexed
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

        // Deduplicate alternate uploads of the same song (same normalized title + artist), keeping higher score
        val deduped = LinkedHashMap<String, ScoredCandidate>()
        for (cand in candidatesById.values) {
            val prev = deduped[cand.dedupeKey]
            if (prev == null || cand.score > prev.score) {
                deduped[cand.dedupeKey] = cand
            }
        }

        // Compute final composite score
        val scoredList = deduped.values.map { cand ->
            var finalScore = cand.score

            // 1. Multi-seed consensus bonus: tracks shared by 2+ seed radios sit right in the vibe core
            if (cand.seedHits >= 2) {
                finalScore += 1.45 * (cand.seedHits - 1)
            }

            // 2. Artist affinity from user's taste profile
            val artistWeights = extractNormalizedArtists(cand.track.artist)
                .mapNotNull { profile.artistAffinity[it] }
            val bestAffinity = artistWeights.maxOrNull() ?: 0.0
            finalScore += bestAffinity * 0.95

            // 3. Same-feel discovery nudge: gently lift strong consensus tracks from *other* artists
            //    so the middle-ground blend stays rich and fresh alongside the dominant artist.
            if (profile.dominantArtist != null &&
                cand.primaryArtist != profile.dominantArtist &&
                cand.seedHits >= 2
            ) {
                finalScore += 0.35
            }

            // 4. Recency suppression: push down tracks played very recently (keep Quick Picks fresh)
            val isVeryRecent = cand.track.id in profile.recentTrackIds ||
                cand.dedupeKey in profile.recentTitleArtistKeys
            if (isVeryRecent) {
                finalScore -= 3.2
            }

            // 5. Mild nudge for older liked favorites that weren't just played
            if (!isVeryRecent && cand.track.id in profile.likedTrackIds) {
                finalScore += 0.25
            }

            // 6. Optional controlled jitter on pull-to-refresh
            if (randomJitter > 0.0) {
                finalScore += random.nextDouble(-randomJitter, randomJitter)
            }

            cand.copy(score = finalScore)
        }.sortedByDescending { it.score }

        // Middle-ground artist caps:
        // - Dominant artist during a strong binge (e.g. 5 Frank Ocean songs): up to 4 of 12 tracks
        //   (~4 Frank Ocean + ~8 same-feel artists like Daniel Caesar, SZA, Steve Lacy, Blood Orange, Dijon).
        // - Dominant artist during mixed listening: up to 3 of 12 tracks.
        // - Any other artist: up to 2 of 12 tracks so no single side artist hijacks the feed.
        val dominantArtistCap = when {
            profile.dominantArtist != null && profile.dominanceRatio >= 0.50 -> 4
            profile.dominantArtist != null -> 3
            else -> 2
        }
        val otherArtistCap = 2

        val selected = mutableListOf<Track>()
        val artistCounts = HashMap<String, Int>()
        val remaining = scoredList.toMutableList()

        // Pass 1: strict non-adjacent interleaving + artist caps + exclude very recent plays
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

        // Pass 2: if still short of limit (e.g. tiny radio pool), relax non-adjacent first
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

        // Pass 3: last resort, allow recent tracks if radio pool was unusually sparse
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
