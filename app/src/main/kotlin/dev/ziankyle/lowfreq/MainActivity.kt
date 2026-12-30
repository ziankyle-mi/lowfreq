package dev.ziankyle.lowfreq

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.feedback.ProvideTactileEngine
import dev.ziankyle.lowfreq.ui.AppSnackbarState
import dev.ziankyle.lowfreq.ui.LowfreqViewModel
import dev.ziankyle.lowfreq.ui.components.AddToPlaylistSheet
import dev.ziankyle.lowfreq.ui.components.AndroidSnackbar
import dev.ziankyle.lowfreq.ui.components.CreatePlaylistDialog
import dev.ziankyle.lowfreq.ui.components.LaunchIntroOverlay
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.TrackActionSheet
import dev.ziankyle.lowfreq.ui.home.HomeScreen
import dev.ziankyle.lowfreq.ui.library.LibraryScreen
import dev.ziankyle.lowfreq.ui.player.MiniPlayerBar
import dev.ziankyle.lowfreq.ui.player.NowPlayingOverlay
import dev.ziankyle.lowfreq.ui.playlist.PlaylistDetailScreen
import dev.ziankyle.lowfreq.ui.search.SearchScreen
import dev.ziankyle.lowfreq.ui.settings.SettingsScreen
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqTheme
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: LowfreqViewModel by viewModels {
        LowfreqViewModel.Factory(application as LowfreqApp)
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()

        setContent {
            val uiState by viewModel.ui.collectAsStateWithLifecycle()
            val playback by viewModel.playback.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.theme.isDark) {
                val style = if (uiState.theme.isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            LowfreqTheme(theme = uiState.theme) {
                ProvideTactileEngine(
                    isMusicPlaying = { playback.isPlaying },
                    enabled = uiState.hapticsEnabled,
                ) {
                    LowfreqRoot(
                        viewModel = viewModel,
                        uiState = uiState,
                        playback = playback,
                    )
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun LowfreqRoot(
    viewModel: LowfreqViewModel,
    uiState: dev.ziankyle.lowfreq.ui.LowfreqUiState,
    playback: dev.ziankyle.lowfreq.core.model.PlaybackUiState,
) {
    val colors = lowfreqColors
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val homeListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var playerExpanded by rememberSaveable { mutableStateOf(false) }
    var showLaunchIntro by rememberSaveable { mutableStateOf(true) }
    var lastSnackbar by remember { mutableStateOf<AppSnackbarState?>(null) }

    // Android Predictive Back live animation states
    val playerBackProgress = remember { Animatable(0f) }
    val playlistBackProgress = remember { Animatable(0f) }
    var playlistBackFromLeft by remember { mutableStateOf(true) }

    LaunchedEffect(uiState.snackbar) {
        uiState.snackbar?.let { lastSnackbar = it }
    }

    val openPlaylist = uiState.openPlaylistId?.let { id ->
        uiState.playlists.firstOrNull { it.id == id }
    }

    BackHandler(enabled = activeTab == 1 && uiState.pages.isNotEmpty() && !playerExpanded && openPlaylist == null) {
        viewModel.closeCatalog(all = false)
    }

    // Native Android Predictive Back for Playlist Detail (reveals Archive underneath)
    PredictiveBackHandler(enabled = !playerExpanded && openPlaylist != null) { progressFlow ->
        try {
            progressFlow.collect { event ->
                playlistBackFromLeft = event.swipeEdge == BackEventCompat.EDGE_LEFT
                playlistBackProgress.snapTo(event.progress)
            }
            viewModel.openPlaylist(null)
            playlistBackProgress.snapTo(0f)
        } catch (_: CancellationException) {
            playlistBackProgress.animateTo(
                targetValue = 0f,
                animationSpec = if (reducedMotion) snap() else LowfreqMotion.StandardSpring,
            )
        }
    }

    // Native Android Predictive Back for Now Playing sheet (live shrink + round)
    PredictiveBackHandler(enabled = playerExpanded) { progressFlow ->
        try {
            progressFlow.collect { event ->
                playerBackProgress.snapTo(event.progress)
            }
            playerExpanded = false
            playerBackProgress.snapTo(0f)
        } catch (_: CancellationException) {
            playerBackProgress.animateTo(
                targetValue = 0f,
                animationSpec = if (reducedMotion) snap() else LowfreqMotion.StandardSpring,
            )
        }
    }

    LaunchedEffect(playback.currentTrack?.id) {
        if (playback.currentTrack == null) playerExpanded = false
    }

    val threshold = with(LocalDensity.current) { 12.dp.toPx() }
    var navVisible by remember(activeTab, openPlaylist?.id, uiState.pages.size) { mutableStateOf(true) }
    LaunchedEffect(uiState.searchQuery, uiState.searchFilter, uiState.selectedMode) {
        navVisible = true
    }
    // Settings keeps the dock stable so its final rows remain reachable.
    val scroll = remember(activeTab, openPlaylist?.id, uiState.pages.size, threshold) {
        object : NestedScrollConnection {
            private var distance = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (activeTab != 3 && source == NestedScrollSource.UserInput && available.y > 0f) {
                    distance = 0f
                    navVisible = true
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (activeTab != 3 && source == NestedScrollSource.UserInput && consumed.y < 0f) {
                    distance -= consumed.y
                    if (distance >= threshold) navVisible = false
                }
                return Offset.Zero
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(scroll)
                    .statusBarsPadding()
                    .clipToBounds(),
            ) {
                Crossfade(
                    targetState = activeTab,
                    animationSpec = tween(
                        durationMillis = if (reducedMotion) 0 else 180,
                        easing = LowfreqMotion.EaseOut,
                    ),
                    label = "rootTabs",
                ) { tab ->
                    when (tab) {
                        0 -> HomeScreen(
                            uiState = uiState,
                            activeTrackId = playback.currentTrack?.id,
                            onSelectMode = viewModel::selectMode,
                            onRefresh = viewModel::refreshHome,
                            onTogglePolarity = viewModel::togglePolarity,
                            onPlayTrack = viewModel::playTrack,
                            onTrackMore = viewModel::openTrackActions,
                            contentBottomPadding = 0.dp,
                            listState = homeListState,
                        )

                        1 -> SearchScreen(
                            uiState = uiState,
                            activeTrackId = playback.currentTrack?.id,
                            onQueryChange = viewModel::onSearchQueryChange,
                            onFilter = viewModel::selectSearchFilter,
                            onOpen = viewModel::openCatalog,
                            onBack = { viewModel.closeCatalog(all = false) },
                            onSubmitSearch = viewModel::submitSearch,
                            onDeleteHistory = viewModel::deleteSearchHistoryItem,
                            onPlayTrack = viewModel::playTrack,
                            onTrackMore = viewModel::openTrackActions,
                            contentBottomPadding = 0.dp,
                        )

                        2 -> LibraryScreen(
                            uiState = uiState,
                            activeTrackId = playback.currentTrack?.id,
                            onCreatePlaylist = viewModel::openCreatePlaylistDialog,
                            onOpenPlaylist = viewModel::openPlaylist,
                            onPlayTrack = viewModel::playTrack,
                            onTrackMore = viewModel::openTrackActions,
                            contentBottomPadding = 0.dp,
                        )

                        3 -> SettingsScreen(
                            uiState = uiState,
                            onSelectTheme = viewModel::selectTheme,
                            onToggleHaptics = viewModel::toggleHaptics,
                            onClearSearchHistory = viewModel::clearSearchHistory,
                            contentBottomPadding = 0.dp,
                            listState = settingsListState,
                            sleepRemainingMs = playback.sleepRemainingMs,
                            currentTrackId = playback.currentTrack?.id,
                            onSetSleepTimer = viewModel::setSleepTimer,
                            onDeleteDownload = viewModel::deleteDownload,
                        )
                    }
                }

                if (openPlaylist != null) {
                    PlaylistDetailScreen(
                        playlist = openPlaylist,
                        tracks = uiState.openPlaylistTracks,
                        activeTrackId = playback.currentTrack?.id,
                        onBack = { viewModel.openPlaylist(null) },
                        onDeletePlaylist = { viewModel.deletePlaylist(openPlaylist.id) },
                        onPlayTrack = viewModel::playTrack,
                        onShufflePlay = {
                            val shuffled = uiState.openPlaylistTracks.shuffled()
                            shuffled.firstOrNull()?.let { viewModel.playTrack(it, shuffled, openPlaylist.name) }
                        },
                        onDownloadAll = { viewModel.downloadAll(uiState.openPlaylistTracks) },
                        onMoveTrack = { from, to -> viewModel.moveTrackInPlaylist(openPlaylist.id, from, to) },
                        onRemoveTrack = { trackId -> viewModel.removeTrackFromPlaylist(openPlaylist.id, trackId) },
                        contentBottomPadding = 0.dp,
                        predictiveBackProgress = playlistBackProgress.value,
                        predictiveBackSwipeFromLeft = playlistBackFromLeft,
                    )
                }
            }

            // Bottom dock: Android M3 undoable Snackbar + floating Mini-Player + M3 Navigation Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(
                    visible = uiState.snackbar != null,
                    enter = fadeIn(tween(if (reducedMotion) 0 else 180, easing = LowfreqMotion.EaseOut)) +
                        slideInVertically(
                            initialOffsetY = { it / 2 },
                            animationSpec = tween(if (reducedMotion) 0 else 180, easing = LowfreqMotion.EaseOut),
                        ),
                    exit = fadeOut(tween(if (reducedMotion) 0 else 140)),
                    modifier = Modifier.padding(bottom = 10.dp),
                ) {
                    val active = uiState.snackbar ?: lastSnackbar
                    if (active != null) {
                        AndroidSnackbar(
                            message = active.message,
                            actionLabel = active.actionLabel,
                            onAction = if (active.actionLabel != null) viewModel::performSnackbarAction else null,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.ground)
                        .navigationBarsPadding(),
                ) {
                    AnimatedVisibility(
                        visible = playback.currentTrack != null,
                        enter = fadeIn(tween(if (reducedMotion) 0 else 200, easing = LowfreqMotion.EaseOut)) +
                            expandVertically(tween(if (reducedMotion) 0 else 220, easing = LowfreqMotion.EaseOut)),
                        exit = fadeOut(tween(if (reducedMotion) 0 else 150)) +
                            shrinkVertically(tween(if (reducedMotion) 0 else 180)),
                    ) {
                        MiniPlayerBar(
                            playback = playback,
                            onExpand = { playerExpanded = true },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSkipNext = viewModel::skipNext,
                            onSkipPrevious = viewModel::skipPrevious,
                            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colors.hairline.copy(alpha = 0.8f),
                    )

                    AnimatedVisibility(
                        visible = activeTab == 3 || navVisible,
                        enter = expandVertically(tween(if (reducedMotion) 0 else 180)),
                        exit = shrinkVertically(tween(if (reducedMotion) 0 else 160)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BottomNavItem(
                                icon = LowfreqIcons.Home,
                                label = "home",
                                selected = activeTab == 0 && openPlaylist == null,
                                onClick = {
                                    if (activeTab == 0 && openPlaylist == null) {
                                        scope.launch {
                                            if (reducedMotion) {
                                                homeListState.scrollToItem(0)
                                            } else {
                                                homeListState.animateScrollToItem(0)
                                            }
                                        }
                                    } else {
                                        viewModel.openPlaylist(null)
                                        activeTab = 0
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            BottomNavItem(
                                icon = LowfreqIcons.Search,
                                label = "search",
                                selected = activeTab == 1 && openPlaylist == null,
                                onClick = {
                                    viewModel.openPlaylist(null)
                                    if (activeTab == 1) viewModel.closeCatalog()
                                    activeTab = 1
                                },
                                modifier = Modifier.weight(1f),
                            )
                            BottomNavItem(
                                icon = LowfreqIcons.Library,
                                label = "archive",
                                selected = activeTab == 2 || openPlaylist != null,
                                onClick = {
                                    viewModel.openPlaylist(null)
                                    activeTab = 2
                                },
                                modifier = Modifier.weight(1f),
                            )
                            BottomNavItem(
                                icon = LowfreqIcons.Sliders,
                                label = "settings",
                                selected = activeTab == 3 && openPlaylist == null,
                                onClick = {
                                    if (activeTab == 3 && openPlaylist == null) {
                                        scope.launch {
                                            if (reducedMotion) {
                                                settingsListState.scrollToItem(0)
                                            } else {
                                                settingsListState.animateScrollToItem(0)
                                            }
                                        }
                                    } else {
                                        viewModel.openPlaylist(null)
                                        activeTab = 3
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Full-screen Now Playing overlay
        AnimatedVisibility(
            visible = playerExpanded && playback.currentTrack != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(
                    durationMillis = if (reducedMotion) 0 else LowfreqMotion.SettleMs,
                    easing = LowfreqMotion.EaseOut,
                ),
            ),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(
                    durationMillis = if (reducedMotion) 0 else LowfreqMotion.SettleMs,
                    easing = LowfreqMotion.EaseOut,
                ),
            ),
        ) {
            NowPlayingOverlay(
                playback = playback,
                lyrics = uiState.lyrics,
                isLoadingLyrics = uiState.isLoadingLyrics,
                onCollapse = { playerExpanded = false },
                onTogglePlayPause = viewModel::togglePlayPause,
                onSkipNext = viewModel::skipNext,
                onSkipPrevious = viewModel::skipPrevious,
                onSeek = viewModel::seekTo,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeatMode,
                onToggleLike = viewModel::toggleLike,
                onDownload = viewModel::downloadTrack,
                onDeleteDownload = viewModel::deleteDownload,
                onJumpToQueue = viewModel::jumpToQueueIndex,
                onRemoveFromQueue = viewModel::removeFromQueue,
                onTrackMore = viewModel::openTrackActions,
                predictiveBackProgress = playerBackProgress.value,
                onRetryPlayback = viewModel::retryPlayback,
            )
        }

        // Track action sheet
        uiState.actionSheetTrack?.let { track ->
            TrackActionSheet(
                track = track,
                onDismiss = viewModel::dismissTrackActions,
                dismissed = uiState.feedback.rejects(track),
                onToggleInterest = { viewModel.toggleInterest(track) },
                onPlayNext = { viewModel.playNext(track) },
                onToggleLike = { viewModel.toggleLike(track) },
                onDownload = { viewModel.downloadTrack(track) },
                onDeleteDownload = { viewModel.deleteDownload(track.id) },
                onAddToPlaylist = { viewModel.startAddToPlaylist(track) },
            )
        }

        // Add-to-playlist picker sheet
        uiState.trackPendingPlaylistAdd?.let { pendingTrack ->
            AddToPlaylistSheet(
                playlists = uiState.playlists,
                onDismiss = viewModel::dismissAddToPlaylist,
                onSelectPlaylist = { plId -> viewModel.addTrackToPlaylist(plId, pendingTrack) },
                onCreateNew = { viewModel.openCreatePlaylistDialog() },
            )
        }

        // Create playlist dialog
        if (uiState.showCreatePlaylistDialog) {
            CreatePlaylistDialog(
                onDismiss = viewModel::dismissCreatePlaylistDialog,
                onConfirm = { name ->
                    viewModel.createPlaylist(name, initialTrack = uiState.trackPendingPlaylistAdd)
                },
            )
        }

        // Subtle logo launch animation (cold start only)
        if (showLaunchIntro) {
            LaunchIntroOverlay(
                onFinished = { showLaunchIntro = false },
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val duration = if (reducedMotion) 0 else LowfreqMotion.MicroMs

    val tint by animateColorAsState(
        targetValue = if (selected) colors.inkPrimary else colors.inkMuted,
        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
        label = "navTint",
    )
    // Material 3 Navigation Bar active pill indicator behind the icon
    val pillWidth by animateDpAsState(
        targetValue = if (selected) 56.dp else 32.dp,
        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
        label = "navPillWidth",
    )
    val pillBg by animateColorAsState(
        targetValue = if (selected) colors.surfaceElevated else ComposeColor.Transparent,
        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
        label = "navPillBg",
    )
    val pillBorder by animateColorAsState(
        targetValue = if (selected) colors.hairline.copy(alpha = 0.7f) else ComposeColor.Transparent,
        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
        label = "navPillBorder",
    )

    Column(
        modifier = modifier
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 44.dp),
                role = Role.Tab,
                onClick = {
                    tactile?.tick()
                    onClick()
                },
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .width(pillWidth)
                .height(30.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(width = 0.5.dp, color = pillBorder, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
        )
    }
}
