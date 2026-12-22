package dev.ziankyle.lowfreq

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ziankyle.lowfreq.core.model.ThemePolarity
import dev.ziankyle.lowfreq.ui.LowfreqViewModel
import dev.ziankyle.lowfreq.ui.components.AddToPlaylistSheet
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
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqTheme
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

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

            LaunchedEffect(uiState.polarity) {
                val style = if (uiState.polarity == ThemePolarity.VOID) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            LowfreqTheme(polarity = uiState.polarity) {
                LowfreqRoot(
                    viewModel = viewModel,
                    uiState = uiState,
                    playback = playback,
                )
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
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var playerExpanded by rememberSaveable { mutableStateOf(false) }
    var showLaunchIntro by rememberSaveable { mutableStateOf(true) }

    val openPlaylist = uiState.openPlaylistId?.let { id ->
        uiState.playlists.firstOrNull { it.id == id }
    }

    BackHandler(enabled = playerExpanded || openPlaylist != null) {
        when {
            playerExpanded -> playerExpanded = false
            openPlaylist != null -> viewModel.openPlaylist(null)
        }
    }

    val bottomClearance = if (playback.currentTrack != null) 144.dp else 72.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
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
                    contentBottomPadding = bottomClearance,
                )
            } else {
                Crossfade(
                    targetState = activeTab,
                    animationSpec = tween(180, easing = LowfreqMotion.EaseOut),
                    label = "rootTabs",
                ) { tab ->
                    when (tab) {
                        0 -> HomeScreen(
                            uiState = uiState,
                            activeTrackId = playback.currentTrack?.id,
                            onSelectMood = viewModel::selectMood,
                            onRefresh = viewModel::refreshHome,
                            onTogglePolarity = viewModel::togglePolarity,
                            onPlayTrack = viewModel::playTrack,
                            onTrackMore = viewModel::openTrackActions,
                            contentBottomPadding = bottomClearance,
                        )

                        1 -> SearchScreen(
                            uiState = uiState,
                            activeTrackId = playback.currentTrack?.id,
                            onQueryChange = viewModel::onSearchQueryChange,
                            onSubmitSearch = viewModel::submitSearch,
                            onDeleteHistory = viewModel::deleteSearchHistoryItem,
                            onPlayTrack = viewModel::playTrack,
                            onTrackMore = viewModel::openTrackActions,
                            contentBottomPadding = bottomClearance,
                        )

                        2 -> LibraryScreen(
                            uiState = uiState,
                            activeTrackId = playback.currentTrack?.id,
                            onCreatePlaylist = viewModel::openCreatePlaylistDialog,
                            onOpenPlaylist = viewModel::openPlaylist,
                            onPlayTrack = viewModel::playTrack,
                            onTrackMore = viewModel::openTrackActions,
                            contentBottomPadding = bottomClearance,
                        )
                    }
                }
            }
        }

        // Bottom dock: floating rounded Mini-Player + refined 3-tab bottom bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(colors.ground.copy(alpha = 0.96f))
                .navigationBarsPadding(),
        ) {
            AnimatedVisibility(
                visible = playback.currentTrack != null,
                enter = fadeIn(tween(200, easing = LowfreqMotion.EaseOut)) +
                    expandVertically(tween(220, easing = LowfreqMotion.EaseOut)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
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
                thickness = 0.75.dp,
                color = colors.hairline.copy(alpha = 0.75f),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomNavItem(
                    icon = LowfreqIcons.Home,
                    label = "home",
                    selected = activeTab == 0 && openPlaylist == null,
                    onClick = {
                        viewModel.openPlaylist(null)
                        activeTab = 0
                    },
                    modifier = Modifier.weight(1f),
                )
                BottomNavItem(
                    icon = LowfreqIcons.Search,
                    label = "search",
                    selected = activeTab == 1 && openPlaylist == null,
                    onClick = {
                        viewModel.openPlaylist(null)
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
            }
        }

        // Full-screen Now Playing overlay
        AnimatedVisibility(
            visible = playerExpanded && playback.currentTrack != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(LowfreqMotion.SettleMs, easing = LowfreqMotion.EaseOut),
            ),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(LowfreqMotion.SettleMs, easing = LowfreqMotion.EaseOut),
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
                onAddToPlaylist = viewModel::startAddToPlaylist,
            )
        }

        // Track action sheet
        uiState.actionSheetTrack?.let { track ->
            TrackActionSheet(
                track = track,
                onDismiss = viewModel::dismissTrackActions,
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
    val interactionSource = remember { MutableInteractionSource() }
    val tint by animateColorAsState(
        targetValue = if (selected) colors.inkPrimary else colors.inkMuted,
        animationSpec = tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "navTint",
    )
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "navIndicator",
    )

    Column(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(14.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(colors.inkPrimary.copy(alpha = indicatorAlpha)),
        )
    }
}
