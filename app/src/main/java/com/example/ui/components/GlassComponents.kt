package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.MediaTrack
import com.example.model.PlaybackMode
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGlassBorder
import com.example.ui.theme.SubtleGlassBorderLow

@Composable
fun DynamicMeshBackground(
    vibrantColor: Color,
    darkMutedColor: Color,
    accentGlow: Color,
    modifier: Modifier = Modifier
) {
    val animatedVibrant by animateColorAsState(
        targetValue = vibrantColor,
        animationSpec = tween(durationMillis = 750),
        label = "vibrant_bg"
    )
    val animatedDarkMuted by animateColorAsState(
        targetValue = darkMutedColor,
        animationSpec = tween(durationMillis = 750),
        label = "muted_bg"
    )
    val animatedGlow by animateColorAsState(
        targetValue = accentGlow,
        animationSpec = tween(durationMillis = 750),
        label = "glow_bg"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            animatedDarkMuted.copy(alpha = 0.92f),
                            animatedVibrant.copy(alpha = 0.28f),
                            ObsidianVoid
                        )
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedVibrant.copy(alpha = 0.42f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.2f, size.height * 0.16f),
                        radius = size.maxDimension * 0.6f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedGlow.copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.55f),
                        radius = size.maxDimension * 0.55f
                    )
                )
            }
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    tintColor: Color = Color.White.copy(alpha = 0.08f),
    borderBrush: Brush = Brush.linearGradient(
        listOf(SubtleGlassBorder, SubtleGlassBorderLow)
    ),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                listOf(
                    tintColor,
                    Color.Black.copy(alpha = 0.26f)
                )
            )
        )
        .border(width = 1.dp, brush = borderBrush, shape = shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Box(modifier = baseModifier, content = content)
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = PureWhite,
    containerColor: Color = Color.White.copy(alpha = 0.12f),
    size: Dp = 48.dp
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, SubtleGlassBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun GlassSegmentedToggle(
    selectedMode: PlaybackMode,
    hasVideo: Boolean,
    accentColor: Color,
    onSelectMode: (PlaybackMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(450),
        label = "toggle_accent"
    )

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .border(1.dp, SubtleGlassBorder, CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SegmentChip(
            label = if (hasVideo) "Video" else "Visual",
            icon = Icons.Rounded.Videocam,
            selected = selectedMode == PlaybackMode.VIDEO,
            accentColor = animatedAccent,
            modifier = Modifier.testTag("toggle_mode_video"),
            onClick = { onSelectMode(PlaybackMode.VIDEO) }
        )
        SegmentChip(
            label = "Audio",
            icon = Icons.Rounded.MusicNote,
            selected = selectedMode == PlaybackMode.AUDIO,
            accentColor = animatedAccent,
            modifier = Modifier.testTag("toggle_mode_audio"),
            onClick = { onSelectMode(PlaybackMode.AUDIO) }
        )
    }
}

@Composable
private fun SegmentChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.28f) else Color.Transparent,
        animationSpec = tween(250),
        label = "chip_bg"
    )
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .then(
                if (selected) Modifier.border(1.dp, accentColor.copy(alpha = 0.7f), CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) PureWhite else PureWhite.copy(alpha = 0.65f),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) PureWhite else PureWhite.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun TrackArtwork(
    track: MediaTrack,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    if (!track.artworkUri.isNullOrBlank()) {
        AsyncImage(
            model = track.artworkUri,
            contentDescription = track.title,
            placeholder = track.artworkResId?.let { painterResource(id = it) },
            error = track.artworkResId?.let { painterResource(id = it) },
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape)
        )
    } else if (track.artworkResId != null) {
        Image(
            painter = painterResource(id = track.artworkResId),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape)
        )
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(Color.White.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = track.title,
                tint = PureWhite.copy(alpha = 0.7f)
            )
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

@Composable
fun AnimatedSoundwaveBars(
    accentColor: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave_bars")
    val animPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val phase = if (isPlaying) animPhase else 0f

    Canvas(modifier = modifier.size(width = 22.dp, height = 18.dp)) {
        val barCount = 4
        val gap = size.width * 0.12f
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        for (i in 0 until barCount) {
            val hRatio = if (isPlaying) {
                0.35f + 0.65f * ((kotlin.math.sin(phase + i * 1.15f) + 1f) * 0.5f)
            } else 0.35f
            val h = size.height * hRatio
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(i * (barWidth + gap), size.height - h),
                size = androidx.compose.ui.geometry.Size(barWidth, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
