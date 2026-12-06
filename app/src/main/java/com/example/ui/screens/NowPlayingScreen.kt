package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.media.PlayerUiState
import com.example.model.MediaTrack
import com.example.model.PlaybackMode
import com.example.ui.components.DynamicMeshBackground
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassSegmentedToggle
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.components.shareTrackToSocial
import com.example.ui.theme.CoralHeart
import com.example.ui.theme.DynamicPaletteColors
import com.example.ui.theme.EmeraldOffline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGlassBorder
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun NowPlayingScreen(
    playerState: PlayerUiState,
    player: Player?,
    palette: DynamicPaletteColors,
    isFavorite: Boolean,
    isOfflineReady: Boolean,
    downloadFraction: Float?,
    isFullscreenVideo: Boolean,
    onSetFullscreenVideo: (Boolean) -> Unit,
    onCollapse: () -> Unit,
    onSelectMode: (PlaybackMode) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    val track = playerState.currentTrack ?: return
    val context = LocalContext.current
    val activity = context as? Activity

    val animatedVibrant by animateColorAsState(
        targetValue = palette.vibrant,
        animationSpec = tween(700),
        label = "np_vibrant"
    )

    // Gesture HUD state (Brightness / Volume / Seek)
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureHudKind by remember { mutableStateOf<String?>(null) }
    var brightnessLevel by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.55f
        )
    }

    LaunchedEffect(gestureHudLabel) {
        if (gestureHudLabel != null) {
            delay(1300L)
            gestureHudLabel = null
            gestureHudKind = null
        }
    }

    // Manage Fullscreen Landscape orientation and immersive system bars
    DisposableEffect(isFullscreenVideo) {
        if (activity != null) {
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreenVideo) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (activity != null && isFullscreenVideo) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val window = activity.window
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler {
        if (isFullscreenVideo) {
            onSetFullscreenVideo(false)
        } else {
            onCollapse()
        }
    }

    if (isFullscreenVideo) {
        FullscreenVideoOverlay(
            track = track,
            player = player,
            playerState = playerState,
            accentColor = animatedVibrant,
            gestureHudLabel = gestureHudLabel,
            gestureHudKind = gestureHudKind,
            onBrightnessDelta = { delta ->
                brightnessLevel = (brightnessLevel + delta).coerceIn(0.05f, 1.0f)
                activity?.window?.let { win ->
                    val lp = win.attributes
                    lp.screenBrightness = brightnessLevel
                    win.attributes = lp
                }
                gestureHudKind = "brightness"
                gestureHudLabel = "${(brightnessLevel * 100).roundToInt()}%"
            },
            onVolumeDelta = { delta ->
                val pct = adjustMediaVolume(context, delta)
                gestureHudKind = "volume"
                gestureHudLabel = "$pct%"
            },
            onDoubleTapSeek = { deltaMs ->
                onSeekBy(deltaMs)
                gestureHudKind = "seek"
                gestureHudLabel = if (deltaMs > 0) "+10s" else "-10s"
            },
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onExitFullscreen = { onSetFullscreenVideo(false) }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        DynamicMeshBackground(
            vibrantColor = palette.vibrant,
            darkMutedColor = palette.darkMuted,
            accentGlow = palette.accentGlow
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 10.dp)
                .widthIn(max = 720.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Collapse + Segmented Toggle (Video | Audio) + Share
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Minimize Now Playing",
                    onClick = onCollapse,
                    modifier = Modifier.testTag("now_playing_collapse_button")
                )

                GlassSegmentedToggle(
                    selectedMode = playerState.playbackMode,
                    hasVideo = track.hasVideo,
                    accentColor = animatedVibrant,
                    onSelectMode = onSelectMode,
                    modifier = Modifier.testTag("audio_video_segmented_toggle")
                )

                GlassIconButton(
                    icon = Icons.Rounded.Share,
                    contentDescription = "Share Track",
                    onClick = { shareTrackToSocial(context, track) },
                    modifier = Modifier.testTag("now_playing_share_button")
                )
            }

            // Center Stage: Full-width 16:9 Video Player <-> Album Art (Audio Mode)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = playerState.playbackMode,
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(240)) },
                    label = "audio_video_stage"
                ) { mode ->
                    if (mode == PlaybackMode.AUDIO) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AudioArtworkStage(
                                track = track,
                                isPlaying = playerState.isPlaying,
                                vibrantColor = animatedVibrant
                            )
                        }
                    } else {
                        VideoPlayerStage(
                            track = track,
                            player = player,
                            isPlaying = playerState.isPlaying,
                            isBuffering = playerState.isBuffering,
                            accentColor = animatedVibrant,
                            gestureHudLabel = gestureHudLabel,
                            gestureHudKind = gestureHudKind,
                            onBrightnessDelta = { delta ->
                                brightnessLevel = (brightnessLevel + delta).coerceIn(0.05f, 1.0f)
                                activity?.window?.let { win ->
                                    val lp = win.attributes
                                    lp.screenBrightness = brightnessLevel
                                    win.attributes = lp
                                }
                                gestureHudKind = "brightness"
                                gestureHudLabel = "${(brightnessLevel * 100).roundToInt()}%"
                            },
                            onVolumeDelta = { delta ->
                                val pct = adjustMediaVolume(context, delta)
                                gestureHudKind = "volume"
                                gestureHudLabel = "$pct%"
                            },
                            onTogglePlayPause = onTogglePlayPause,
                            onDoubleTapSeek = { deltaMs ->
                                onSeekBy(deltaMs)
                                gestureHudKind = "seek"
                                gestureHudLabel = if (deltaMs > 0) "+10s" else "-10s"
                            },
                            onFullscreenClick = { onSetFullscreenVideo(true) }
                        )
                    }
                }
            }

            // Metadata + Actions + Seekbar + Transport
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${track.artist} • ${track.album}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = PureWhite.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (downloadFraction != null) {
                            CircularProgressIndicator(
                                progress = { downloadFraction },
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .size(22.dp),
                                color = animatedVibrant,
                                strokeWidth = 2.5.dp
                            )
                        } else if (!track.isBundledOffline && !track.isLocalDeviceFile) {
                            IconButton(onClick = onToggleDownload) {
                                Icon(
                                    imageVector = if (isOfflineReady) Icons.Rounded.OfflinePin else Icons.Rounded.DownloadForOffline,
                                    contentDescription = "Offline Download",
                                    tint = if (isOfflineReady) EmeraldOffline else PureWhite.copy(alpha = 0.85f)
                                )
                            }
                        }
                        IconButton(onClick = onOpenEqualizer) {
                            Icon(
                                imageVector = Icons.Rounded.Equalizer,
                                contentDescription = "Open Equalizer",
                                tint = animatedVibrant
                            )
                        }
                        IconButton(onClick = onAddToPlaylist) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = "Add to Playlist",
                                tint = PureWhite.copy(alpha = 0.9f)
                            )
                        }
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.testTag("now_playing_favorite_button")
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFavorite) CoralHeart else PureWhite
                            )
                        }
                    }
                }

                // Seekbar
                Column {
                    val maxDur = playerState.durationMs.coerceAtLeast(1L).toFloat()
                    var isDragging by remember { mutableStateOf(false) }
                    var dragPos by remember { mutableFloatStateOf(0f) }

                    Slider(
                        value = if (isDragging) dragPos else playerState.positionMs.toFloat().coerceIn(0f, maxDur),
                        onValueChange = {
                            isDragging = true
                            dragPos = it
                        },
                        onValueChangeFinished = {
                            onSeekTo(dragPos.toLong())
                            isDragging = false
                        },
                        valueRange = 0f..maxDur,
                        colors = SliderDefaults.colors(
                            thumbColor = PureWhite,
                            activeTrackColor = animatedVibrant,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDuration(if (isDragging) dragPos.toLong() else playerState.positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite.copy(alpha = 0.72f)
                        )
                        Text(
                            text = formatDuration(playerState.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite.copy(alpha = 0.72f)
                        )
                    }
                }

                // Transport Bar inside frosted pill
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 32.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onToggleShuffle) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (playerState.shuffleEnabled) animatedVibrant else PureWhite.copy(alpha = 0.6f)
                            )
                        }
                        IconButton(onClick = onPrevious) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = PureWhite,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(animatedVibrant, PureWhite.copy(alpha = 0.9f))
                                    )
                                )
                                .testTag("now_playing_play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(onClick = onTogglePlayPause, modifier = Modifier.fillMaxSize()) {
                                if (playerState.isBuffering) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        color = Color.Black,
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                        tint = Color.Black,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }
                        IconButton(onClick = onNext) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = PureWhite,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        IconButton(onClick = onCycleRepeat) {
                            val icon = if (playerState.repeatMode == Player.REPEAT_MODE_ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = "Repeat Mode",
                                tint = if (playerState.repeatMode != Player.REPEAT_MODE_OFF) animatedVibrant else PureWhite.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioArtworkStage(
    track: MediaTrack,
    isPlaying: Boolean,
    vibrantColor: Color
) {
    val infiniteTransition = rememberInfiniteTransition(label = "art_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val scale = if (isPlaying) pulse else 0.95f

    Box(
        modifier = Modifier
            .fillMaxWidth(0.84f)
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 28.dp,
                shape = RoundedCornerShape(28.dp),
                ambientColor = vibrantColor,
                spotColor = vibrantColor
            )
            .border(1.dp, SubtleGlassBorder, RoundedCornerShape(28.dp))
    ) {
        TrackArtwork(
            track = track,
            cornerRadius = 28.dp,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerStage(
    track: MediaTrack,
    player: Player?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    accentColor: Color,
    gestureHudLabel: String?,
    gestureHudKind: String?,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onDoubleTapSeek: (Long) -> Unit,
    onFullscreenClick: () -> Unit
) {
    var showOverlayControls by remember { mutableStateOf(false) }

    LaunchedEffect(showOverlayControls, isPlaying) {
        if (showOverlayControls && isPlaying) {
            delay(2800L)
            showOverlayControls = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black)
            .pointerInput(track.id) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    val normalizedDelta = -dragAmount / size.height.coerceAtLeast(1)
                    if (change.position.x < size.width / 2f) {
                        onBrightnessDelta(normalizedDelta * 1.2f)
                    } else {
                        onVolumeDelta(normalizedDelta * 1.2f)
                    }
                }
            }
            .pointerInput(track.id) {
                detectTapGestures(
                    onTap = { showOverlayControls = !showOverlayControls },
                    onDoubleTap = { offset ->
                        if (offset.x < size.width / 2f) onDoubleTapSeek(-10_000L)
                        else onDoubleTapSeek(10_000L)
                    }
                )
            }
    ) {
        if (track.hasVideo && player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        keepScreenOn = true
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player !== player) {
                        view.player = player
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AudioSpectrumVisualizer(
                isPlaying = isPlaying,
                accentColor = accentColor,
                track = track
            )
        }

        if (showOverlayControls || isBuffering) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(1.dp, accentColor.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        color = accentColor,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp
                    )
                } else {
                    IconButton(onClick = onTogglePlayPause, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause Video",
                            tint = PureWhite,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tap: Kontrol • Double-tap: ±10s • Geser L/R: Cahaya/Vol",
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onFullscreenClick,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("video_fullscreen_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fullscreen,
                    contentDescription = "Fullscreen Landscape",
                    tint = PureWhite
                )
            }
        }

        if (gestureHudLabel != null) {
            GestureHudPill(
                kind = gestureHudKind,
                label = gestureHudLabel,
                accentColor = accentColor,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FullscreenVideoOverlay(
    track: MediaTrack,
    player: Player?,
    playerState: PlayerUiState,
    accentColor: Color,
    gestureHudLabel: String?,
    gestureHudKind: String?,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onDoubleTapSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onExitFullscreen: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(track.id) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    val normalizedDelta = -dragAmount / size.height.coerceAtLeast(1)
                    if (change.position.x < size.width / 2f) {
                        onBrightnessDelta(normalizedDelta * 1.2f)
                    } else {
                        onVolumeDelta(normalizedDelta * 1.2f)
                    }
                }
            }
            .pointerInput(track.id) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        if (offset.x < size.width / 2f) onDoubleTapSeek(-10_000L)
                        else onDoubleTapSeek(10_000L)
                    }
                )
            }
    ) {
        if (track.hasVideo && player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        keepScreenOn = true
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player !== player) {
                        view.player = player
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AudioSpectrumVisualizer(
                isPlaying = playerState.isPlaying,
                accentColor = accentColor,
                track = track
            )
        }

        // Top Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(track.title, style = MaterialTheme.typography.titleLarge, color = PureWhite)
                Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = PureWhite.copy(alpha = 0.72f))
            }
            GlassIconButton(
                icon = Icons.Rounded.FullscreenExit,
                contentDescription = "Exit Fullscreen",
                onClick = onExitFullscreen,
                modifier = Modifier.testTag("video_exit_fullscreen_button")
            )
        }

        // Bottom Controls
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(onClick = onTogglePlayPause) {
                Icon(
                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = PureWhite
                )
            }
            Text(formatDuration(playerState.positionMs), style = MaterialTheme.typography.labelSmall, color = PureWhite)
            val maxDur = playerState.durationMs.coerceAtLeast(1L).toFloat()
            Slider(
                value = playerState.positionMs.toFloat().coerceIn(0f, maxDur),
                onValueChange = { onSeekTo(it.toLong()) },
                valueRange = 0f..maxDur,
                colors = SliderDefaults.colors(
                    thumbColor = PureWhite,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                ),
                modifier = Modifier.weight(1f)
            )
            Text(formatDuration(playerState.durationMs), style = MaterialTheme.typography.labelSmall, color = PureWhite)
        }

        if (gestureHudLabel != null) {
            GestureHudPill(
                kind = gestureHudKind,
                label = gestureHudLabel,
                accentColor = accentColor,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
private fun GestureHudPill(
    kind: String?,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black.copy(alpha = 0.74f))
            .border(1.dp, accentColor.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (kind) {
            "brightness" -> Icon(Icons.Rounded.Brightness6, contentDescription = null, tint = accentColor)
            "volume" -> Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = accentColor)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = PureWhite
        )
    }
}

@Composable
private fun AudioSpectrumVisualizer(
    isPlaying: Boolean,
    accentColor: Color,
    track: MediaTrack
) {
    val infiniteTransition = rememberInfiniteTransition(label = "spectrum")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        TrackArtwork(
            track = track,
            cornerRadius = 0.dp,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(84.dp)
        ) {
            val barCount = 24
            val gap = size.width / (barCount * 1.8f)
            val barWidth = (size.width - gap * (barCount - 1)) / barCount
            for (i in 0 until barCount) {
                val factor = if (isPlaying) {
                    (0.28f + 0.68f * ((sin(phase + i * 0.55f) + 1f) * 0.5f))
                } else 0.2f
                val barHeight = size.height * factor
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.88f),
                    topLeft = Offset(x = i * (barWidth + gap), y = (size.height - barHeight) / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}

private fun adjustMediaVolume(context: Context, deltaFraction: Float): Int {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 50
    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    val stepDelta = (deltaFraction * maxVol).roundToInt()
    val updated = if (stepDelta != 0) {
        (currentVol + stepDelta).coerceIn(0, maxVol)
    } else if (deltaFraction > 0.04f) {
        (currentVol + 1).coerceAtMost(maxVol)
    } else if (deltaFraction < -0.04f) {
        (currentVol - 1).coerceAtLeast(0)
    } else {
        currentVol
    }
    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, updated, 0)
    return ((updated.toFloat() / maxVol.toFloat()) * 100f).roundToInt()
}
