package dev.ziankyle.lowfreq.ui

import android.content.Context
import dev.ziankyle.lowfreq.core.data.recommendation.Dismissal
import dev.ziankyle.lowfreq.core.data.recommendation.Feedback
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.ziankyle.lowfreq.LowfreqApp
import dev.ziankyle.lowfreq.core.data.recommendation.CuratedSeeds
import dev.ziankyle.lowfreq.core.data.recommendation.HomeMode
import dev.ziankyle.lowfreq.core.data.recommendation.PlayEvent
import dev.ziankyle.lowfreq.core.data.recommendation.RecentRecommendation
import dev.ziankyle.lowfreq.core.data.recommendation.RecommendationEngine
import dev.ziankyle.lowfreq.core.model.AppTheme
import dev.ziankyle.lowfreq.core.model.CatalogItem
import dev.ziankyle.lowfreq.core.model.CatalogPage
import dev.ziankyle.lowfreq.core.model.PageKind
import dev.ziankyle.lowfreq.core.model.SearchFilter
import kotlinx.coroutines.ensureActive
import dev.ziankyle.lowfreq.core.model.LyricsData
import dev.ziankyle.lowfreq.core.model.PlaybackUiState
import dev.ziankyle.lowfreq.core.model.Playlist
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.security.SecurityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@Immutable
data class AppSnackbarState(
    val message: String,
    val actionLabel: String? = null,
    val id: Long = 0L,
)

@Immutable
data class LowfreqUiState(
    val feedback: Feedback = Feedback(),
    val theme: AppTheme = AppTheme.VOID,
    val hapticsEnabled: Boolean = true,
    val selectedMode: HomeMode = HomeMode.ALL,
    val quickPicks: List<Track> = emptyList(),
    val recentRecommendations: List<RecentRecommendation> = emptyList(),
    val recentRecommendationLabel: String = "",
    val recentTracks: List<Track> = emptyList(),
    val isLoadingHome: Boolean = true,
    val homeError: String? = null,
    val searchQuery: String = "",
    val searchResults: List<Track> = emptyList(),
    val artists: List<CatalogItem> = emptyList(),
    val albums: List<CatalogItem> = emptyList(),
    val searchFilter: SearchFilter = SearchFilter.ALL,
    val pages: List<CatalogPage> = emptyList(),
    val failedFilters: Set<SearchFilter> = emptySet(),
    val searchHistory: List<String> = emptyList(),
    val isSearching: Boolean = false,
    val likedTracks: List<Track> = emptyList(),
    val downloadedTracks: List<Track> = emptyList(),
    val totalOfflineBytes: Long = 0L,
    val playlists: List<Playlist> = emptyList(),
    val openPlaylistId: Long? = null,
    val openPlaylistTracks: List<Track> = emptyList(),
    val lyrics: LyricsData? = null,
    val isLoadingLyrics: Boolean = false,
    val actionSheetTrack: Track? = null,
    val showCreatePlaylistDialog: Boolean = false,
    val trackPendingPlaylistAdd: Track? = null,
    val snackbar: AppSnackbarState? = null,
)

class LowfreqViewModel(private val app: LowfreqApp) : ViewModel() {

    private val _ui = MutableStateFlow(LowfreqUiState())
    val ui: StateFlow<LowfreqUiState> = _ui.asStateFlow()

    val playback: StateFlow<PlaybackUiState> = app.playerController.state

    private var searchJob: Job? = null
    private var pageJob: Job? = null
    private val themeDispatcher = Dispatchers.IO.limitedParallelism(1)
    @Volatile private var themeChosen = false
    private var homeJob: Job? = null
    private var recentRecsJob: Job? = null
    private var lyricsJob: Job? = null
    private var noticeJob: Job? = null
    private val snackbarSeq = AtomicLong(0L)
    private val refreshCounter = AtomicInteger(0)
    @Volatile
    private var pendingUndoAction: (() -> Unit)? = null
    private val modeFeedCache = ConcurrentHashMap<HomeMode, List<Track>>()
    private val curatedSeedCache = ConcurrentHashMap<String, Track>()
    private val relatedRadioCache = ConcurrentHashMap<String, List<Track>>()
    @Volatile
    private var lastFeedPlayTimestamp: Long = 0L
    @Volatile
    private var lastRecentRecsPlayTimestamp: Long = 0L
    @Volatile
    private var playsSinceLastFeed: Int = 0
    @Volatile
    private var lastFeedDominantArtist: String? = null
    @Volatile
    private var lastFeedHadHistory: Boolean = false

    private val preferences = app.getSharedPreferences("recommendations", Context.MODE_PRIVATE)

    init {
        app.playerController.connect()
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    Json.decodeFromString<List<Dismissal>>(preferences.getString("dismissals", null) ?: "[]")
                }.getOrDefault(emptyList())
            }
            _ui.update { it.copy(feedback = Feedback(saved)) }
            observeDatabase()
            observeActiveTrackForLyrics()
            loadQuickPicks(mode = HomeMode.ALL, forceRefresh = false, silent = false)
            loadRecentRecommendations(forceRefresh = false, debounceMs = 150L)
        }
    }

    private fun observeDatabase() {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.changes.collect {
                val knownMap = app.database.getAllKnownTracksMap()
                val recent = app.database.getRecentTracks(20)
                val playEvents = app.database.getRecentPlayEvents(120).filter { _ui.value.feedback.accepts(it, knownMap) }
                val liked = app.database.getLikedTracks()
                val downloaded = app.database.getDownloadedTracks()
                val bytes = app.database.getTotalDownloadedBytes()
                val playlists = app.database.getPlaylists()
                val theme = app.database.getTheme()
                val hapticsEnabled = app.database.isHapticsEnabled()
                val history = app.database.getSearchHistory(10)
                val openId = _ui.value.openPlaylistId
                val openTracks = openId?.let { app.database.getPlaylistTracks(it) }.orEmpty()

                _ui.update { state ->
                    state.copy(
                        theme = if (themeChosen) state.theme else theme,
                        hapticsEnabled = hapticsEnabled,
                        recentTracks = recent.filterNot(state.feedback::rejects),
                        likedTracks = liked,
                        downloadedTracks = downloaded,
                        totalOfflineBytes = bytes,
                        playlists = playlists,
                        searchHistory = history,
                        openPlaylistTracks = openTracks,
                        quickPicks = state.quickPicks.map { knownMap[it.id] ?: it },
                        recentRecommendations = state.recentRecommendations.map { rec ->
                            rec.copy(track = knownMap[rec.track.id] ?: rec.track)
                        },
                        searchResults = state.searchResults.map { knownMap[it.id] ?: it },
                        pages = state.pages.map { page ->
                            page.copy(tracks = page.tracks.map { knownMap[it.id] ?: it })
                        },
                        actionSheetTrack = state.actionSheetTrack?.let { knownMap[it.id] ?: it },
                    )
                }

                maybeRefreshQuickPicksForNewPlays(playEvents)
                maybeRefreshRecentRecommendations(playEvents)
            }
        }
    }

    private fun maybeRefreshRecentRecommendations(playEvents: List<PlayEvent>) {
        val latestPositiveTs = playEvents.firstOrNull { !it.isNegativeSignal }?.playedAt ?: return
        if (latestPositiveTs <= lastRecentRecsPlayTimestamp && _ui.value.recentRecommendations.isNotEmpty()) return
        loadRecentRecommendations(forceRefresh = false, debounceMs = 650L)
    }

    private fun maybeRefreshQuickPicksForNewPlays(playEvents: List<PlayEvent>) {
        val latestTs = playEvents.firstOrNull()?.playedAt ?: return
        if (latestTs <= lastFeedPlayTimestamp) return

        val newEventsCount = playEvents.count { it.playedAt > lastFeedPlayTimestamp }
        playsSinceLastFeed = newEventsCount

        val recentTopArtist = playEvents.take(5)
            .map { RecommendationEngine.primaryArtistNormalized(it.artist) }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        val transitionedFromColdStart = !lastFeedHadHistory && playEvents.isNotEmpty()
        val artistShifted = recentTopArtist != null && recentTopArtist != lastFeedDominantArtist

        if (transitionedFromColdStart || artistShifted || playsSinceLastFeed >= 2) {
            val activeMode = _ui.value.selectedMode
            modeFeedCache.remove(HomeMode.ALL)
            modeFeedCache.remove(activeMode)
            loadQuickPicks(mode = activeMode, forceRefresh = false, silent = true, debounceMs = 900L)
        }
    }

    private fun observeActiveTrackForLyrics() {
        viewModelScope.launch {
            playback
                .map { it.currentTrack }
                .distinctUntilChanged { old, new -> old?.id == new?.id }
                .collect { track ->
                    if (track == null) {
                        _ui.update { it.copy(lyrics = null, isLoadingLyrics = false) }
                    } else {
                        fetchLyrics(track)
                    }
                }
        }
    }

    private fun fetchLyrics(track: Track) {
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _ui.update { it.copy(isLoadingLyrics = true, lyrics = null) }
            val result = runCatching { app.lrcLibClient.getLyrics(track) }.getOrNull()
            _ui.update { it.copy(lyrics = result, isLoadingLyrics = false) }
        }
    }

    fun selectTheme(theme: AppTheme) {
        if (_ui.value.theme == theme) return
        themeChosen = true
        _ui.update { it.copy(theme = theme) }
        viewModelScope.launch(themeDispatcher) {
            app.database.setTheme(theme)
        }
    }

    fun togglePolarity() {
        themeChosen = true
        viewModelScope.launch(themeDispatcher) {
            val wantDark = !_ui.value.theme.isDark
            val target = app.database.getLastThemeForPolarity(isDark = wantDark)
            _ui.update { it.copy(theme = target) }
            app.database.setTheme(target)
        }
    }

    fun toggleHaptics() {
        val next = !_ui.value.hapticsEnabled
        _ui.update { it.copy(hapticsEnabled = next) }
        viewModelScope.launch(Dispatchers.IO) {
            app.database.setHapticsEnabled(next)
        }
    }

    fun clearSearchHistory() {
        val previous = _ui.value.searchHistory
        if (previous.isEmpty()) return
        launchIO { app.database.clearSearchHistory() }
        showSnackbar(
            message = "cleared search history",
            actionLabel = "undo",
            onAction = {
                launchIO {
                    previous.asReversed().forEach { app.database.addSearchQuery(it) }
                }
            },
        )
    }

    fun selectMode(mode: HomeMode) {
        if (_ui.value.selectedMode == mode && _ui.value.quickPicks.isNotEmpty()) return
        app.playerController.setActiveListeningMode(mode.label)
        val cached = modeFeedCache[mode]
        if (!cached.isNullOrEmpty()) {
            _ui.update { it.copy(selectedMode = mode, quickPicks = cached, isLoadingHome = false, homeError = null) }
            return
        }
        _ui.update { it.copy(selectedMode = mode) }
        loadQuickPicks(mode = mode, forceRefresh = false, silent = false)
    }

    fun refreshHome() {
        loadQuickPicks(mode = _ui.value.selectedMode, forceRefresh = true, silent = false)
        loadRecentRecommendations(forceRefresh = true, debounceMs = 0L)
    }

    private fun loadRecentRecommendations(
        forceRefresh: Boolean,
        debounceMs: Long = 0L,
    ) {
        recentRecsJob?.cancel()
        recentRecsJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val result = runCatching { buildRecentBasedRecommendations(forceRefresh) }
            val knownMap = withContext(Dispatchers.IO) { app.database.getAllKnownTracksMap() }
            result.onSuccess { (label, recs) ->
                val merged = recs.map { rec -> rec.copy(track = knownMap[rec.track.id] ?: rec.track) }
                _ui.update { state ->
                    state.copy(
                        recentRecommendations = merged.filterNot { state.feedback.excluded(it.track) },
                        recentRecommendationLabel = label,
                    )
                }
            }
        }
    }

    private suspend fun fetchRelatedCached(track: Track, bypassCache: Boolean = false): List<Track> {
        if (!bypassCache) {
            relatedRadioCache[track.id]?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        val related = runCatching { app.streamResolver.getRelatedTracks(track.id) }
            .getOrDefault(emptyList())
        val resolved = if (related.isNotEmpty()) {
            related
        } else {
            runCatching { app.streamResolver.searchMusic(track.artist) }
                .getOrDefault(emptyList())
        }
        if (resolved.isNotEmpty()) {
            if (relatedRadioCache.size > 48) {
                relatedRadioCache.clear()
            }
            relatedRadioCache[track.id] = resolved
        }
        return resolved
    }

    private suspend fun buildRecentBasedRecommendations(
        forceRefresh: Boolean,
    ): Pair<String, List<RecentRecommendation>> = withContext(Dispatchers.IO) {
        val knownMap = app.database.getAllKnownTracksMap()
        val playEvents = app.database.getRecentPlayEvents(120).filter { _ui.value.feedback.accepts(it, knownMap) }
        val likedTracks = app.database.getLikedTracks().filterNot(_ui.value.feedback::rejects)

        val latestPositiveTs = playEvents.firstOrNull { !it.isNegativeSignal }?.playedAt ?: 0L
        if (latestPositiveTs > 0L) {
            lastRecentRecsPlayTimestamp = latestPositiveTs
        }

        val rotation = if (forceRefresh) refreshCounter.get() else 0
        val plan = RecommendationEngine.buildRecentRecommendationPlan(
            playEvents = playEvents,
            knownTracks = knownMap,
            likedTracks = likedTracks,
            maxAnchors = 4,
            rotation = rotation,
        )
        if (!plan.hasAnchors) return@withContext "" to emptyList()

        val anchorBuckets = coroutineScope {
            plan.anchors.map { anchor ->
                async {
                    val tracks = fetchRelatedCached(anchor.track, bypassCache = forceRefresh)
                    anchor to tracks
                }
            }.awaitAll().filter { it.second.isNotEmpty() }
        }

        val excludeIds = _ui.value.quickPicks.map { it.id }.toSet()
        val ranked = RecommendationEngine.rankRecentRecommendations(
            anchorBuckets = anchorBuckets,
            plan = plan,
            excludeTrackIds = excludeIds,
            limit = RecommendationEngine.TARGET_RECENT_RECOMMENDATIONS,
            feedback = _ui.value.feedback,
            randomJitter = if (forceRefresh) 0.35 else 0.0,
        )

        if (ranked.isNotEmpty()) {
            return@withContext plan.anchorSummary to ranked
        }

        // Fallback if excluding Quick Picks left too few candidates: allow overlap with Quick Picks
        val relaxed = RecommendationEngine.rankRecentRecommendations(
            anchorBuckets = anchorBuckets,
            plan = plan,
            excludeTrackIds = emptySet(),
            limit = RecommendationEngine.TARGET_RECENT_RECOMMENDATIONS,
            feedback = _ui.value.feedback,
            randomJitter = if (forceRefresh) 0.35 else 0.0,
        )
        plan.anchorSummary to relaxed
    }

    private fun loadQuickPicks(
        mode: HomeMode,
        forceRefresh: Boolean,
        silent: Boolean,
        debounceMs: Long = 0L,
    ) {
        if (!forceRefresh && !silent) {
            modeFeedCache[mode]?.takeIf { it.isNotEmpty() }?.let { cached ->
                _ui.update { it.copy(quickPicks = cached, isLoadingHome = false, homeError = null) }
                return
            }
        }
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            if (!silent) {
                _ui.update { it.copy(isLoadingHome = true, homeError = null) }
            }

            val result = runCatching { buildPersonalizedQuickPicks(mode, forceRefresh) }
            val knownMap = withContext(Dispatchers.IO) { app.database.getAllKnownTracksMap() }
            if (_ui.value.selectedMode != mode) return@launch

            val feedback = _ui.value.feedback
            val merged = result.getOrNull().orEmpty().map { knownMap[it.id] ?: it }.filterNot(feedback::excluded)
            if (merged.isNotEmpty()) {
                modeFeedCache[mode] = merged
                _ui.update { it.copy(quickPicks = merged, isLoadingHome = false, homeError = null) }
            } else if (!silent || _ui.value.quickPicks.isEmpty()) {
                val offline = withContext(Dispatchers.IO) {
                    app.database.getDownloadedTracks().filterNot(feedback::excluded)
                }
                _ui.update {
                    it.copy(
                        quickPicks = offline,
                        isLoadingHome = false,
                        homeError = if (offline.isEmpty()) "no picks available — search or refresh" else null,
                    )
                }
            } else {
                _ui.update { it.copy(isLoadingHome = false) }
            }
        }
    }

    private suspend fun buildPersonalizedQuickPicks(mode: HomeMode, forceRefresh: Boolean): List<Track> = withContext(Dispatchers.IO) {
        val knownMap = app.database.getAllKnownTracksMap()
        val playEvents = app.database.getRecentPlayEvents(120).filter { _ui.value.feedback.accepts(it, knownMap) }
        val likedTracks = app.database.getLikedTracks().filterNot(_ui.value.feedback::rejects)
        val playlistTracks = app.database.getAllPlaylistTracks().filterNot(_ui.value.feedback::rejects)

        val rotation = if (forceRefresh) refreshCounter.incrementAndGet() else 0
        val profile = RecommendationEngine.buildTasteProfile(
            playEvents = playEvents,
            knownTracks = knownMap,
            likedTracks = likedTracks,
            playlistTracks = playlistTracks,
            mode = mode,
            seedRotation = rotation,
        )

        lastFeedPlayTimestamp = playEvents.firstOrNull()?.playedAt ?: lastFeedPlayTimestamp
        playsSinceLastFeed = 0
        if (mode == HomeMode.ALL) {
            lastFeedDominantArtist = profile.dominantArtist
            lastFeedHadHistory = profile.hasHistory
        }

        // Gather up to 3 seeds:
        // - In ALL mode: user history first; blend curated context seeds on cold-start or thin history.
        // - In focused modes (coding, reading, workout, commute, relax, late): up to 2 user history seeds
        //   from that mode + curated non-generic seeds for that mode's exact sonic feel.
        val activeSeeds = if (mode == HomeMode.ALL) {
            profile.seedTracks.toMutableList()
        } else {
            profile.seedTracks.take(2).toMutableList()
        }
        val targetSeedCount = 3
        val needsCurated = if (mode == HomeMode.ALL) activeSeeds.size < 2 else activeSeeds.size < targetSeedCount
        if (needsCurated) {
            val needed = if (mode == HomeMode.ALL) {
                if (activeSeeds.isEmpty()) 3 else 1
            } else {
                targetSeedCount - activeSeeds.size
            }
            val curated = CuratedSeeds.forContext(profile.context, count = needed)
            val resolvedCurated = coroutineScope {
                curated.map { seed ->
                    async { resolveCuratedSeed(seed.searchQuery, seed.artist) }
                }.awaitAll().filterNotNull()
            }
            for (seedTrack in resolvedCurated) {
                if (!_ui.value.feedback.excluded(seedTrack) && activeSeeds.none { it.id == seedTrack.id }) {
                    activeSeeds += seedTrack
                }
            }
        }

        if (activeSeeds.isEmpty()) return@withContext emptyList()

        // Fetch RDAMVM Song Radio for all active seeds in parallel (sharing in-session radio cache)
        val radioBuckets = coroutineScope {
            activeSeeds.map { seed ->
                async { fetchRelatedCached(seed, bypassCache = forceRefresh) }
            }.awaitAll()
        }

        val ranked = RecommendationEngine.rankCandidates(
            radioBuckets = radioBuckets,
            profile = profile,
            limit = RecommendationEngine.TARGET_QUICK_PICKS,
            feedback = _ui.value.feedback,
            randomJitter = if (forceRefresh) 0.45 else 0.0,
        )

        if (ranked.isNotEmpty()) return@withContext ranked

        // Last-resort fallback if radio results were completely stripped by filtering
        radioBuckets.flatten()
            .filterNot(_ui.value.feedback::excluded)
            .distinctBy { it.id }
            .take(RecommendationEngine.TARGET_QUICK_PICKS)
    }

    private suspend fun resolveCuratedSeed(query: String, expectedArtist: String): Track? {
        curatedSeedCache[query]?.let { return it }
        val results = runCatching { app.streamResolver.searchMusic(query) }.getOrDefault(emptyList())
        val expectedNorm = RecommendationEngine.primaryArtistNormalized(expectedArtist)
        val best = results.firstOrNull { track ->
            RecommendationEngine.isQualityTrack(track) &&
                RecommendationEngine.extractNormalizedArtists(track.artist).any { it == expectedNorm }
        } ?: results.firstOrNull { RecommendationEngine.isQualityTrack(it) }
            ?: results.firstOrNull()
        if (best != null) {
            curatedSeedCache[query] = best
        }
        return best
    }

    fun onSearchQueryChange(query: String) = search(query, submit = false)

    fun submitSearch(query: String = _ui.value.searchQuery) = search(query, submit = true)

    fun selectSearchFilter(filter: SearchFilter) {
        _ui.update { it.copy(searchFilter = filter) }
    }

    private fun search(raw: String, submit: Boolean) {
        val query = SecurityGuard.sanitizeText(raw, SecurityGuard.MAX_SEARCH_QUERY_LEN)
        searchJob?.cancel()
        closeCatalog()
        _ui.update {
            it.copy(
                searchQuery = if (submit) query else raw.take(SecurityGuard.MAX_SEARCH_QUERY_LEN),
                searchResults = emptyList(), artists = emptyList(), albums = emptyList(),
                isSearching = query.isNotEmpty(), failedFilters = emptySet(),
                searchFilter = if (query.isEmpty()) SearchFilter.ALL else it.searchFilter,
            )
        }
        if (query.isEmpty()) return
        if (submit) launchIO { app.database.addSearchQuery(query) }
        searchJob = viewModelScope.launch {
            if (!submit) delay(280L)
            coroutineScope {
                // One slow or unavailable category mustn't block the others.
                for (filter in listOf(SearchFilter.ARTISTS, SearchFilter.ALBUMS, SearchFilter.SONGS)) {
                    launch {
                        try {
                            if (filter == SearchFilter.SONGS) {
                                val songs = app.streamResolver.searchMusic(query)
                                val known = withContext(Dispatchers.IO) { app.database.getAllKnownTracksMap() }
                                _ui.update { it.copy(searchResults = songs.map { song -> known[song.id] ?: song }) }
                            } else {
                                val artists = filter == SearchFilter.ARTISTS
                                val results = app.innerTubeClient.searchCatalog(query, if (artists) PageKind.ARTIST else PageKind.ALBUM)
                                _ui.update { if (artists) it.copy(artists = results) else it.copy(albums = results) }
                            }
                        } catch (e: Exception) {
                            ensureActive()
                            _ui.update { it.copy(failedFilters = it.failedFilters + filter) }
                        }
                    }
                }
            }
            _ui.update { it.copy(isSearching = false) }
        }
    }

    fun openCatalog(item: CatalogItem) {
        pageJob?.cancel()
        val stack = _ui.value.pages.let { if (it.lastOrNull()?.item == item) it.dropLast(1) else it }
        val pending = CatalogPage(item, loading = true)
        _ui.update { it.copy(pages = stack + pending) }
        pageJob = viewModelScope.launch {
            val page = try {
                val result = app.innerTubeClient.browse(item)
                val known = withContext(Dispatchers.IO) { app.database.getAllKnownTracksMap() }
                result.copy(tracks = result.tracks.map { known[it.id] ?: it })
            } catch (e: Exception) {
                ensureActive()
                CatalogPage(item, failed = true)
            }
            _ui.update { it.copy(pages = it.pages.dropLast(1) + page) }
        }
    }

    fun closeCatalog(all: Boolean = true) {
        pageJob?.cancel()
        _ui.update { it.copy(pages = if (all) emptyList() else it.pages.dropLast(1)) }
    }

    fun deleteSearchHistoryItem(query: String) {
        launchIO { app.database.deleteSearchQuery(query) }
        showSnackbar(
            message = "removed \"$query\"",
            actionLabel = "undo",
            onAction = { launchIO { app.database.addSearchQuery(query) } },
        )
    }

    fun playTrack(track: Track, queue: List<Track>, sourceLabel: String) {
        val feedback = _ui.value.feedback
        val suggestions = sourceLabel == "quick picks" || sourceLabel == "based on recent"
        val filtered = queue.filter { item ->
            item.id == track.id || !(if (suggestions) feedback.excluded(item) else feedback.rejects(item))
        }
        app.playerController.playTrack(track, filtered, sourceLabel)
    }

    fun playNext(track: Track) {
        app.playerController.playNext(track)
        showSnackbar("playing next")
    }

    fun togglePlayPause() = app.playerController.togglePlayPause()
    fun retryPlayback() = app.playerController.retryPlayback()
    fun setSleepTimer(minutes: Int) = app.playerController.setSleepTimer(minutes)
    fun skipNext() = app.playerController.skipNext()
    fun skipPrevious() = app.playerController.skipPrevious()
    fun seekTo(ms: Long) = app.playerController.seekTo(ms)
    fun toggleShuffle() = app.playerController.toggleShuffle()
    fun cycleRepeatMode() = app.playerController.cycleRepeatMode()
    fun jumpToQueueIndex(index: Int) = app.playerController.jumpToQueueIndex(index)
    fun removeFromQueue(index: Int) {
        val removed = playback.value.queue.getOrNull(index)
        app.playerController.removeFromQueue(index)
        if (removed != null) {
            showSnackbar(
                message = "removed from queue",
                actionLabel = "undo",
                onAction = { app.playerController.playNext(removed) },
            )
        }
    }
    fun clearPlaybackError() = app.playerController.clearError()

    fun toggleLike(track: Track) {
        launchIO {
            val liked = app.database.toggleLike(track)
            if (liked) {
                showSnackbar("saved to liked")
            } else {
                showSnackbar(
                    message = "removed from liked",
                    actionLabel = "undo",
                    onAction = { launchIO { app.database.toggleLike(track) } },
                )
            }
        }
    }

    fun downloadTrack(track: Track) {
        app.downloadManager.enqueue(track)
        showSnackbar("downloading offline")
    }

    fun downloadAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        app.downloadManager.enqueueAll(tracks)
        showSnackbar("downloading ${tracks.size} tracks")
    }

    fun deleteDownload(trackId: String) {
        if (playback.value.currentTrack?.id == trackId) {
            showSnackbar("switch tracks before removing this offline file")
            return
        }
        app.downloadManager.deleteDownload(trackId)
        showSnackbar("removed offline file")
    }

    fun openPlaylist(playlistId: Long?) {
        _ui.update { it.copy(openPlaylistId = playlistId) }
        if (playlistId != null) {
            launchIO {
                val tracks = app.database.getPlaylistTracks(playlistId)
                _ui.update { it.copy(openPlaylistTracks = tracks) }
            }
        }
    }

    fun createPlaylist(name: String, initialTrack: Track? = null) {
        val trimmed = SecurityGuard.sanitizeText(name, SecurityGuard.MAX_PLAYLIST_NAME_LEN)
        if (trimmed.isBlank()) return
        launchIO {
            val id = app.database.createPlaylist(trimmed)
            if (initialTrack != null) {
                app.database.addTrackToPlaylist(id, initialTrack)
            }
        }
        _ui.update { it.copy(showCreatePlaylistDialog = false, trackPendingPlaylistAdd = null) }
        showSnackbar("created $trimmed")
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = SecurityGuard.sanitizeText(newName, SecurityGuard.MAX_PLAYLIST_NAME_LEN)
        if (trimmed.isBlank()) return
        launchIO { app.database.renamePlaylist(playlistId, trimmed) }
    }

    fun deletePlaylist(playlistId: Long) {
        launchIO { app.database.deletePlaylist(playlistId) }
        if (_ui.value.openPlaylistId == playlistId) {
            _ui.update { it.copy(openPlaylistId = null, openPlaylistTracks = emptyList()) }
        }
        showSnackbar("playlist deleted")
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        val targetName = _ui.value.playlists.firstOrNull { it.id == playlistId }?.name ?: "playlist"
        launchIO { app.database.addTrackToPlaylist(playlistId, track) }
        _ui.update { it.copy(trackPendingPlaylistAdd = null) }
        showSnackbar("added to $targetName")
    }

    fun performSnackbarAction() {
        val action = pendingUndoAction
        dismissSnackbar()
        action?.invoke()
    }

    fun dismissSnackbar() {
        noticeJob?.cancel()
        pendingUndoAction = null
        _ui.update { it.copy(snackbar = null) }
    }

    private fun showSnackbar(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        noticeJob?.cancel()
        pendingUndoAction = onAction
        val seq = snackbarSeq.incrementAndGet()
        _ui.update { it.copy(snackbar = AppSnackbarState(message = message, actionLabel = actionLabel, id = seq)) }
        noticeJob = viewModelScope.launch {
            delay(if (actionLabel != null) 4_000L else 2_400L)
            if (_ui.value.snackbar?.id == seq) {
                pendingUndoAction = null
                _ui.update { it.copy(snackbar = null) }
            }
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        val removed = _ui.value.openPlaylistTracks.firstOrNull { it.id == trackId }
        launchIO { app.database.removeTrackFromPlaylist(playlistId, trackId) }
        if (removed != null) {
            showSnackbar(
                message = "removed from playlist",
                actionLabel = "undo",
                onAction = { launchIO { app.database.addTrackToPlaylist(playlistId, removed) } },
            )
        }
    }

    fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        launchIO { app.database.moveTrackInPlaylist(playlistId, fromIndex, toIndex) }
    }

    private fun updateFeedback(entries: List<Dismissal>) {
        val feedback = Feedback(entries)
        preferences.edit().putString("dismissals", Json.encodeToString(entries)).apply()
        modeFeedCache.clear()
        _ui.update { state ->
            state.copy(
                feedback = feedback,
                quickPicks = state.quickPicks.filterNot(feedback::excluded),
                recentTracks = state.recentTracks.filterNot(feedback::rejects),
                recentRecommendations = state.recentRecommendations.filterNot { feedback.excluded(it.track) },
            )
        }
        loadQuickPicks(_ui.value.selectedMode, forceRefresh = false, silent = true, debounceMs = 350L)
        loadRecentRecommendations(forceRefresh = false, debounceMs = 350L)
    }

    fun toggleInterest(track: Track) {
        val feedback = _ui.value.feedback
        if (feedback.rejects(track)) {
            updateFeedback(feedback.entries.filterNot { it.matches(track) })
            showSnackbar("recommendations restored")
            return
        }
        val entry = Dismissal(track)
        updateFeedback(feedback.entries + entry)
        app.playerController.dismissTracks(entry::matches)
        showSnackbar("won’t recommend this song", "undo") {
            updateFeedback(_ui.value.feedback.entries.filterNot { it.matches(track) })
        }
        viewModelScope.launch {
            // Use actual song radio neighbors only. Artist search is too broad.
            val radio = runCatching { app.streamResolver.getRelatedTracks(track.id) }.getOrNull() ?: return@launch
            val entries = _ui.value.feedback.entries
            if (entries.none { it === entry }) return@launch
            val closest = radio.filterNot(entry::matches).map { it.id }.distinct().take(6).toSet()
            if (closest.isNotEmpty()) {
                updateFeedback(entries.map { if (it === entry) entry.copy(neighbors = closest) else it })
                val player = playback.value
                if (player.sourceLabel == "quick picks" || player.sourceLabel == "based on recent") {
                    app.playerController.dismissTracks { it.id in closest && it.id != player.currentTrack?.id }
                }
            }
        }
    }

    fun openTrackActions(track: Track) {
        _ui.update { it.copy(actionSheetTrack = track) }
    }

    fun dismissTrackActions() {
        _ui.update { it.copy(actionSheetTrack = null) }
    }

    fun startAddToPlaylist(track: Track) {
        _ui.update { it.copy(actionSheetTrack = null, trackPendingPlaylistAdd = track) }
    }

    fun dismissAddToPlaylist() {
        _ui.update { it.copy(trackPendingPlaylistAdd = null) }
    }

    fun openCreatePlaylistDialog() {
        _ui.update { it.copy(showCreatePlaylistDialog = true) }
    }

    fun dismissCreatePlaylistDialog() {
        _ui.update { it.copy(showCreatePlaylistDialog = false) }
    }

    private fun launchIO(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    class Factory(private val app: LowfreqApp) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LowfreqViewModel(app) as T
    }
}
