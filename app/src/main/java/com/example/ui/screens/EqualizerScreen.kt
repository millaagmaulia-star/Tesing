package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.example.media.AuraPlayMediaService
import com.example.model.EqPreset
import com.example.model.EqualizerDefaults
import com.example.model.EqualizerState
import com.example.ui.components.GlassCard
import com.example.ui.theme.DeepSlateGlass
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGlassBorder
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerBottomSheet(
    eqState: EqualizerState,
    accentColor: Color,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onBandChanged: (bandIndex: Int, gainDb: Float) -> Unit,
    onSubwooferChanged: (Float) -> Unit,
    onPreAmpChanged: (Float) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onRenamePreset: (EqPreset, String) -> Unit,
    onDeletePreset: (EqPreset) -> Unit
) {
    var activeControlDrags by remember { mutableIntStateOf(0) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            !(target == SheetValue.Hidden && activeControlDrags > 0)
        }
    )

    var showSaveDialog by remember { mutableStateOf(false) }
    var renamingPreset by remember { mutableStateOf<EqPreset?>(null) }

    // 60-120fps immediate visual UI state separated from DataStore persistence
    val localBands = remember {
        mutableStateListOf<Float>().apply {
            repeat(10) { idx -> add(eqState.bandGainsDb.getOrElse(idx) { 0f }) }
        }
    }
    var localSubwoofer by remember { mutableFloatStateOf(eqState.subwooferPercent) }
    var localPreAmp by remember { mutableFloatStateOf(eqState.preAmpDb) }

    // Sync external preset/reset updates back to local UI state only when not actively dragging
    LaunchedEffect(eqState.activePresetId, eqState.bandGainsDb, eqState.subwooferPercent, eqState.preAmpDb) {
        if (activeControlDrags == 0) {
            eqState.bandGainsDb.forEachIndexed { idx, v ->
                if (idx < localBands.size && abs(localBands[idx] - v) > 0.01f) {
                    localBands[idx] = v
                }
            }
            if (abs(localSubwoofer - eqState.subwooferPercent) > 0.05f) {
                localSubwoofer = eqState.subwooferPercent
            }
            if (abs(localPreAmp - eqState.preAmpDb) > 0.05f) {
                localPreAmp = eqState.preAmpDb
            }
        }
    }

    // Stream local UI values straight to @Volatile / AtomicReference DSP without parent recomposition
    LaunchedEffect(Unit) {
        snapshotFlow { localBands.toList() }
            .collectLatest { bands ->
                val proc = AuraPlayMediaService.sharedEqualizerProcessor
                bands.forEachIndexed { idx, gain -> proc.setBandGainRealtime(idx, gain) }
            }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { localSubwoofer }
            .collectLatest { sub ->
                AuraPlayMediaService.sharedEqualizerProcessor.setSubwooferRealtime(sub)
            }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { localPreAmp }
            .collectLatest { pre ->
                AuraPlayMediaService.sharedEqualizerProcessor.setPreAmpRealtime(pre)
            }
    }

    val antiSheetDragNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset = if (activeControlDrags > 0) available else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity =
                if (activeControlDrags > 0) available else Velocity.Zero
        }
    }

    if (showSaveDialog) {
        PresetNameDialog(
            title = "Simpan Preset Equalizer",
            initialName = "",
            confirmLabel = "Simpan",
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                onSaveCustomPreset(name)
                showSaveDialog = false
            }
        )
    }

    renamingPreset?.let { target ->
        PresetNameDialog(
            title = "Ubah Nama Preset",
            initialName = target.name,
            confirmLabel = "Simpan",
            onDismiss = { renamingPreset = null },
            onConfirm = { newName ->
                onRenamePreset(target, newName)
                renamingPreset = null
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeepSlateGlass,
        contentColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(antiSheetDragNestedScroll)
                .verticalScroll(
                    state = rememberScrollState(),
                    enabled = activeControlDrags == 0
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = null,
                            tint = accentColor
                        )
                    }
                    Column {
                        Text(
                            text = "10-Band DSP Equalizer",
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite
                        )
                        Text(
                            text = if (eqState.isEnabled) "Aktif (${eqState.activePresetName}) • Anti-Mute PCM" else "Bypassed",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (eqState.isEnabled) accentColor else PureWhite.copy(alpha = 0.6f)
                        )
                    }
                }
                Switch(
                    checked = eqState.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("eq_master_switch")
                )
            }

            // Preset Chips + Save Preset button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Preset Suara", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.2f))
                        .border(1.dp, accentColor.copy(alpha = 0.7f), CircleShape)
                        .clickable { showSaveDialog = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("eq_save_preset_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                    Text("Simpan Preset", style = MaterialTheme.typography.labelLarge, color = PureWhite)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                eqState.savedPresets.forEach { preset ->
                    val selected = eqState.activePresetId == preset.id
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (selected) accentColor.copy(alpha = 0.28f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                1.dp,
                                if (selected) accentColor.copy(alpha = 0.85f) else SubtleGlassBorder,
                                CircleShape
                            )
                            .clickable { onSelectPreset(preset) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) PureWhite else PureWhite.copy(alpha = 0.78f),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        if (!preset.isBuiltIn) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Ubah Nama Preset",
                                tint = PureWhite.copy(alpha = 0.75f),
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable { renamingPreset = preset }
                            )
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus Preset",
                                tint = Color(0xFFFF6B81),
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable { onDeletePreset(preset) }
                            )
                        }
                    }
                }
                if (eqState.activePresetId == "preset_custom") {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.28f))
                            .border(1.dp, accentColor.copy(alpha = 0.85f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Custom",
                            style = MaterialTheme.typography.labelLarge,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 10-Band Vertical Sliders with Real-Time Frequency Response Curve Behind
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                tintColor = Color.White.copy(alpha = 0.06f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(255.dp)
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                ) {
                    FrequencyResponseCurve(
                        bandGainsDb = localBands,
                        accentColor = if (eqState.isEnabled) accentColor else PureWhite.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 22.dp, bottom = 24.dp, start = 14.dp, end = 14.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EqualizerDefaults.BAND_LABELS.forEachIndexed { index, label ->
                            VerticalEqBandSlider(
                                freqLabel = label,
                                gainDb = localBands.getOrElse(index) { 0f },
                                enabled = eqState.isEnabled,
                                accentColor = accentColor,
                                onDragStateChange = { dragging ->
                                    activeControlDrags = (activeControlDrags + if (dragging) 1 else -1).coerceAtLeast(0)
                                },
                                onLiveChange = { gain ->
                                    if (index in localBands.indices) localBands[index] = gain
                                },
                                onCommitChange = { gain ->
                                    if (index in localBands.indices) localBands[index] = gain
                                    onBandChanged(index, gain)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2 Rotary Knobs: Subwoofer Boost (0%-100%) + Pre-Amp / Gain (-12dB..+12dB)
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                tintColor = Color.White.copy(alpha = 0.06f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RotaryKnobControl(
                        title = "Subwoofer Boost",
                        valueText = "${localSubwoofer.roundToInt()}%",
                        normalizedValue = (localSubwoofer / 100f).coerceIn(0f, 1f),
                        accentColor = accentColor,
                        enabled = eqState.isEnabled,
                        onDragStateChange = { dragging ->
                            activeControlDrags = (activeControlDrags + if (dragging) 1 else -1).coerceAtLeast(0)
                        },
                        onLiveNormalizedChange = { norm ->
                            localSubwoofer = (norm * 100f).coerceIn(0f, 100f)
                        },
                        onCommitNormalizedChange = { norm ->
                            val finalVal = (norm * 100f).coerceIn(0f, 100f)
                            localSubwoofer = finalVal
                            onSubwooferChanged(finalVal)
                        },
                        modifier = Modifier.testTag("eq_subwoofer_knob")
                    )

                    RotaryKnobControl(
                        title = "Pre-Amp / Gain",
                        valueText = "${if (localPreAmp >= 0f) "+" else ""}${localPreAmp.roundToInt()} dB",
                        normalizedValue = ((localPreAmp + 12f) / 24f).coerceIn(0f, 1f),
                        accentColor = Color(0xFF14B8A6),
                        enabled = eqState.isEnabled,
                        onDragStateChange = { dragging ->
                            activeControlDrags = (activeControlDrags + if (dragging) 1 else -1).coerceAtLeast(0)
                        },
                        onLiveNormalizedChange = { norm ->
                            localPreAmp = (norm * 24f - 12f).coerceIn(-12f, 12f)
                        },
                        onCommitNormalizedChange = { norm ->
                            val finalVal = (norm * 24f - 12f).coerceIn(-12f, 12f)
                            localPreAmp = finalVal
                            onPreAmpChanged(finalVal)
                        },
                        modifier = Modifier.testTag("eq_preamp_knob")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FrequencyResponseCurve(
    bandGainsDb: List<Float>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        drawLine(
            color = Color.White.copy(alpha = 0.14f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.5f
        )

        if (bandGainsDb.isEmpty()) return@Canvas
        val points = bandGainsDb.mapIndexed { idx, db ->
            val x = if (bandGainsDb.size == 1) size.width / 2f
            else (idx.toFloat() / (bandGainsDb.size - 1)) * size.width
            val normalized = (12f - db.coerceIn(-12f, 12f)) / 24f
            val y = normalized * size.height
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.size - 1) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val cx = (p0.x + p1.x) / 2f
                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.30f),
                    Color.Transparent
                )
            )
        )
        drawPath(
            path = linePath,
            color = accentColor.copy(alpha = 0.9f),
            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun VerticalEqBandSlider(
    freqLabel: String,
    gainDb: Float,
    enabled: Boolean,
    accentColor: Color,
    onDragStateChange: (Boolean) -> Unit,
    onLiveChange: (Float) -> Unit,
    onCommitChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val activeTint = if (enabled) accentColor else PureWhite.copy(alpha = 0.4f)
    var latestGain by remember { mutableFloatStateOf(gainDb) }
    latestGain = gainDb
    var lastHapticDb by remember { mutableIntStateOf(gainDb.roundToInt()) }

    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "${if (gainDb >= 0.5f) "+" else ""}${gainDb.roundToInt()}",
            fontSize = 10.sp,
            color = activeTint,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val fraction = 1f - (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val newDb = (fraction * 24f - 12f).coerceIn(-12f, 12f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCommitChange(newDb)
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            onDragStateChange(true)
                            val fraction = 1f - (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val newDb = (fraction * 24f - 12f).coerceIn(-12f, 12f)
                            latestGain = newDb
                            onLiveChange(newDb)
                        },
                        onDragEnd = {
                            onDragStateChange(false)
                            onCommitChange(latestGain)
                        },
                        onDragCancel = {
                            onDragStateChange(false)
                            onCommitChange(latestGain)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val fraction = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val newDb = (fraction * 24f - 12f).coerceIn(-12f, 12f)
                            latestGain = newDb
                            val rounded = newDb.roundToInt()
                            if (rounded != lastHapticDb && rounded % 2 == 0) {
                                lastHapticDb = rounded
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onLiveChange(newDb)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val fraction = ((gainDb + 12f) / 24f).coerceIn(0f, 1f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackX = size.width / 2f
                val thumbY = (1f - fraction) * size.height
                val zeroY = size.height / 2f

                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(trackX, 0f),
                    end = Offset(trackX, size.height),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )

                drawLine(
                    color = activeTint,
                    start = Offset(trackX, zeroY),
                    end = Offset(trackX, thumbY),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )

                drawCircle(
                    color = activeTint.copy(alpha = 0.35f),
                    radius = 16f,
                    center = Offset(trackX, thumbY)
                )
                drawCircle(
                    color = PureWhite,
                    radius = 9f,
                    center = Offset(trackX, thumbY)
                )
            }
        }

        Text(
            text = freqLabel,
            fontSize = 9.sp,
            color = PureWhite.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun RotaryKnobControl(
    title: String,
    valueText: String,
    normalizedValue: Float,
    accentColor: Color,
    enabled: Boolean,
    onDragStateChange: (Boolean) -> Unit,
    onLiveNormalizedChange: (Float) -> Unit,
    onCommitNormalizedChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val activeColor = if (enabled) accentColor else PureWhite.copy(alpha = 0.4f)
    var workingNorm by remember { mutableFloatStateOf(normalizedValue) }
    var isDragging by remember { mutableStateOf(false) }
    if (!isDragging) {
        workingNorm = normalizedValue
    }
    var lastHapticBucket by remember { mutableIntStateOf((normalizedValue * 20f).roundToInt()) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    var prevAngleDeg = 0f
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            isDragging = true
                            onDragStateChange(true)
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            prevAngleDeg = Math.toDegrees(
                                atan2((startOffset.y - cy).toDouble(), (startOffset.x - cx).toDouble())
                            ).toFloat()
                        },
                        onDragEnd = {
                            isDragging = false
                            onDragStateChange(false)
                            onCommitNormalizedChange(workingNorm)
                        },
                        onDragCancel = {
                            isDragging = false
                            onDragStateChange(false)
                            onCommitNormalizedChange(workingNorm)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val currentAngle = Math.toDegrees(
                                atan2((change.position.y - cy).toDouble(), (change.position.x - cx).toDouble())
                            ).toFloat()

                            var angleDelta = currentAngle - prevAngleDeg
                            if (angleDelta > 180f) angleDelta -= 360f
                            if (angleDelta < -180f) angleDelta += 360f
                            prevAngleDeg = currentAngle

                            val radialDist = kotlin.math.hypot(change.position.x - cx, change.position.y - cy)
                            // Blend smooth vertical drag + rotational circular drag for natural feel
                            val verticalContrib = -dragAmount.y / 170f
                            val angularContrib = if (radialDist > 16f) angleDelta / 270f else 0f
                            val delta = if (abs(verticalContrib) > abs(angularContrib)) verticalContrib else angularContrib

                            workingNorm = (workingNorm + delta).coerceIn(0f, 1f)
                            val bucket = (workingNorm * 20f).roundToInt()
                            if (bucket != lastHapticBucket) {
                                lastHapticBucket = bucket
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onLiveNormalizedChange(workingNorm)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val displayNorm = if (isDragging) workingNorm else normalizedValue
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 11f
                val inset = 14f
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val startAngle = 135f
                val totalSweep = 270f

                drawArc(
                    color = Color.White.copy(alpha = 0.16f),
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                drawArc(
                    color = activeColor,
                    startAngle = startAngle,
                    sweepAngle = totalSweep * displayNorm,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                val center = Offset(size.width / 2f, size.height / 2f)
                val innerRadius = (size.minDimension / 2f) - 24f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF1F2A44), Color(0xFF0B101D))
                    ),
                    radius = innerRadius,
                    center = center
                )

                val angleRad = Math.toRadians((startAngle + totalSweep * displayNorm).toDouble())
                val dotR = innerRadius - 10f
                val dotPos = Offset(
                    x = center.x + (dotR * cos(angleRad)).toFloat(),
                    y = center.y + (dotR * sin(angleRad)).toFloat()
                )
                drawCircle(
                    color = activeColor,
                    radius = 6.5f,
                    center = dotPos
                )
            }

            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = PureWhite
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = PureWhite.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun PresetNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSlateGlass,
        titleContentColor = PureWhite,
        textContentColor = PureWhite,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 32) name = it },
                label = { Text("Nama Preset") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
