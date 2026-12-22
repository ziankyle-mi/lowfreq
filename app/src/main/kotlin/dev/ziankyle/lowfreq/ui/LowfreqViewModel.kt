package dev.ziankyle.lowfreq.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.ziankyle.lowfreq.LowfreqApp
import dev.ziankyle.lowfreq.core.model.LyricsData
import dev.ziankyle.lowfreq.core.model.PlaybackUiState
import dev.ziankyle.lowfreq.core.model.Playlist
import dev.ziankyle.lowfreq.core.model.ThemePolarity
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.security.SecurityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Immutable
data class AppSnackbarState(
    val message: String,
    val actionLabel: String? = null,
    val id: Long = 0L,
)

@Immutable
data class LowfreqUiState(
    val polarity: ThemePolarity = ThemePolarity.VOID,
    val selectedMood: String = "all",
    val quickPicks: List<Track> = emptyList(),
    val recentTracks: List<Track> = emptyList(),
    val isLoadingHome: Boolean = true,
    val homeError: String? = null,
    val searchQuery: String = "",
    val searchResults: List<Track> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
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
    private val searchSeq = AtomicLong(0L)
    private var homeJob: Job? = null
    private var lyricsJob: Job? = null
    private var noticeJob: Job? = null
    private val snackbarSeq = AtomicLong(0L)
    @Volatile
    private var pendingUndoAction: (() -> Unit)? = null
    private val moodFeedCache = ConcurrentHashMap<String, List<Track>>()

    init {
        app.playerController.connect()
        observeDatabase()
        observeActiveTrackForLyrics()
        loadHomeFeed("all")
    }

    private fun observeDatabase() {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.changes.collect {
                val knownMap = app.database.getAllKnownTracksMap()
                val recent = app.database.getRecentTracks(20)
                val liked = app.database.getLikedTracks()
                val downloaded = app.database.getDownloadedTracks()
                val bytes = app.database.getTotalDownloadedBytes()
                val playlists = app.database.getPlaylists()
                val polarity = app.database.getPolarity()
                val history = app.database.getSearchHistory(10)
                val openId = _ui.value.openPlaylistId
                val openTracks = openId?.let { app.database.getPlaylistTracks(it) }.orEmpty()

                _ui.update { state ->
                    state.copy(
                        polarity = polarity,
                        recentTracks = recent,
                        likedTracks = liked,
                        downloadedTracks = downloaded,
                        totalOfflineBytes = bytes,
                        playlists = playlists,
                        searchHistory = history,
                        openPlaylistTracks = openTracks,
                        quickPicks = state.quickPicks.map { knownMap[it.id] ?: it },
                        searchResults = state.searchResults.map { knownMap[it.id] ?: it },
                        actionSheetTrack = state.actionSheetTrack?.let { knownMap[it.id] ?: it },
                    )
                }
            }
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

    fun togglePolarity() {
        val next = if (_ui.value.polarity == ThemePolarity.VOID) {
            ThemePolarity.PAPER
        } else {
            ThemePolarity.VOID
        }
        _ui.update { it.copy(polarity = next) }
        viewModelScope.launch(Dispatchers.IO) {
            app.database.setPolarity(next)
        }
    }

    fun selectMood(mood: String) {
        if (_ui.value.selectedMood == mood && _ui.value.quickPicks.isNotEmpty()) return
        val cached = moodFeedCache[mood]
        if (!cached.isNullOrEmpty()) {
            _ui.update { it.copy(selectedMood = mood, quickPicks = cached, isLoadingHome = false, homeError = null) }
            return
        }
        _ui.update { it.copy(selectedMood = mood) }
        loadHomeFeed(mood, forceRefresh = false)
    }

    fun refreshHome() {
        loadHomeFeed(_ui.value.selectedMood, forceRefresh = true)
    }

    private fun loadHomeFeed(mood: String, forceRefresh: Boolean = false) {
        if (!forceRefresh) {
            moodFeedCache[mood]?.takeIf { it.isNotEmpty() }?.let { cached ->
                _ui.update { it.copy(quickPicks = cached, isLoadingHome = false, homeError = null) }
                return
            }
        }
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _ui.update { it.copy(isLoadingHome = true, homeError = null) }
            val result = runCatching { app.streamResolver.browseMood(mood) }
            val knownMap = app.database.getAllKnownTracksMap()
            result.fold(
                onSuccess = { tracks ->
                    val merged = tracks.map { knownMap[it.id] ?: it }
                    if (merged.isNotEmpty()) {
                        moodFeedCache[mood] = merged
                        _ui.update {
                            it.copy(quickPicks = merged, isLoadingHome = false, homeError = null)
                        }
                    } else {
                        val offlineFallback = app.database.getDownloadedTracks()
                        _ui.update {
                            it.copy(
                                quickPicks = offlineFallback,
                                isLoadingHome = false,
                                homeError = if (offlineFallback.isEmpty()) "no connection — search or play offline tracks" else null,
                            )
                        }
                    }
                },
                onFailure = {
                    val offlineFallback = app.database.getDownloadedTracks()
                    _ui.update {
                        it.copy(
                            quickPicks = offlineFallback,
                            isLoadingHome = false,
                            homeError = if (offlineFallback.isEmpty()) "offline — downloaded tracks will appear here" else null,
                        )
                    }
                },
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        val safeQuery = query.take(SecurityGuard.MAX_SEARCH_QUERY_LEN)
        _ui.update { it.copy(searchQuery = safeQuery, searchError = null) }
        searchJob?.cancel()
        if (safeQuery.isBlank()) {
            _ui.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        val reqId = searchSeq.incrementAndGet()
        searchJob = viewModelScope.launch {
            delay(280L)
            executeSearch(SecurityGuard.sanitizeText(safeQuery, SecurityGuard.MAX_SEARCH_QUERY_LEN), reqId, saveHistory = false)
        }
    }

    fun submitSearch(query: String = _ui.value.searchQuery) {
        val trimmed = SecurityGuard.sanitizeText(query, SecurityGuard.MAX_SEARCH_QUERY_LEN)
        if (trimmed.isBlank()) return
        _ui.update { it.copy(searchQuery = trimmed, searchError = null) }
        searchJob?.cancel()
        val reqId = searchSeq.incrementAndGet()
        searchJob = viewModelScope.launch {
            executeSearch(trimmed, reqId, saveHistory = true)
        }
    }

    private suspend fun executeSearch(query: String, reqId: Long, saveHistory: Boolean) {
        _ui.update { it.copy(isSearching = true, searchError = null) }
        if (saveHistory) {
            launchIO { app.database.addSearchQuery(query) }
        }
        val result = runCatching { app.streamResolver.searchMusic(query) }
        if (searchSeq.get() != reqId) return
        val knownMap = app.database.getAllKnownTracksMap()
        result.fold(
            onSuccess = { list ->
                val merged = list.map { knownMap[it.id] ?: it }
                _ui.update {
                    it.copy(
                        searchResults = merged,
                        isSearching = false,
                        searchError = if (merged.isEmpty()) "nothing matched \"$query\"" else null,
                    )
                }
            },
            onFailure = {
                _ui.update {
                    it.copy(
                        isSearching = false,
                        searchError = "search failed — check connection",
                    )
                }
            },
        )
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
        app.playerController.playTrack(track, queue, sourceLabel)
    }

    fun playNext(track: Track) {
        app.playerController.playNext(track)
        showSnackbar("playing next")
    }

    fun togglePlayPause() = app.playerController.togglePlayPause()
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
