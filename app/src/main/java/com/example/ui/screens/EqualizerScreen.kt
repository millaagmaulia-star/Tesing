package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EqPreset
import com.example.model.EqualizerDefaults
import com.example.model.EqualizerState
import com.example.ui.components.GlassCard
import com.example.ui.theme.DeepSlateGlass
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGlassBorder
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSaveDialog by remember { mutableStateOf(false) }
    var renamingPreset by remember { mutableStateOf<EqPreset?>(null) }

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
                .verticalScroll(rememberScrollState())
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
                        .height(250.dp)
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                ) {
                    // Frequency response curve canvas behind sliders
                    FrequencyResponseCurve(
                        bandGainsDb = eqState.bandGainsDb,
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
                            val gainDb = eqState.bandGainsDb.getOrElse(index) { 0f }
                            VerticalEqBandSlider(
                                freqLabel = label,
                                gainDb = gainDb,
                                enabled = eqState.isEnabled,
                                accentColor = accentColor,
                                onValueChanged = { onBandChanged(index, it) },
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
                        valueText = "${eqState.subwooferPercent.roundToInt()}%",
                        normalizedValue = (eqState.subwooferPercent / 100f).coerceIn(0f, 1f),
                        accentColor = accentColor,
                        enabled = eqState.isEnabled,
                        onNormalizedChange = { norm ->
                            onSubwooferChanged((norm * 100f).coerceIn(0f, 100f))
                        },
                        modifier = Modifier.testTag("eq_subwoofer_knob")
                    )

                    RotaryKnobControl(
                        title = "Pre-Amp / Gain",
                        valueText = "${if (eqState.preAmpDb >= 0f) "+" else ""}${eqState.preAmpDb.roundToInt()} dB",
                        normalizedValue = ((eqState.preAmpDb + 12f) / 24f).coerceIn(0f, 1f),
                        accentColor = Color(0xFF14B8A6),
                        enabled = eqState.isEnabled,
                        onNormalizedChange = { norm ->
                            onPreAmpChanged((norm * 24f - 12f).coerceIn(-12f, 12f))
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
        // Reference 0dB center line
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
    onValueChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTint = if (enabled) accentColor else PureWhite.copy(alpha = 0.4f)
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
                        onValueChanged((fraction * 24f - 12f).coerceIn(-12f, 12f))
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val fraction = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChanged((fraction * 24f - 12f).coerceIn(-12f, 12f))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val fraction = ((gainDb + 12f) / 24f).coerceIn(0f, 1f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackX = size.width / 2f
                val thumbY = (1f - fraction) * size.height
                val zeroY = size.height / 2f

                // Track background
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(trackX, 0f),
                    end = Offset(trackX, size.height),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )

                // Active segment from 0dB center to thumb
                drawLine(
                    color = activeTint,
                    start = Offset(trackX, zeroY),
                    end = Offset(trackX, thumbY),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )

                // Thumb glow + dot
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
    onNormalizedChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = if (enabled) accentColor else PureWhite.copy(alpha = 0.4f)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .pointerInput(enabled, normalizedValue) {
                    if (!enabled) return@pointerInput
                    var working = normalizedValue
                    detectVerticalDragGestures(
                        onDragStart = { working = normalizedValue },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            working = (working - dragAmount / 220f).coerceIn(0f, 1f)
                            onNormalizedChange(working)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 10f
                val inset = 14f
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val startAngle = 135f
                val totalSweep = 270f

                // Outer track arc
                drawArc(
                    color = Color.White.copy(alpha = 0.16f),
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Active value arc
                drawArc(
                    color = activeColor,
                    startAngle = startAngle,
                    sweepAngle = totalSweep * normalizedValue,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Inner knob circle
                val center = Offset(size.width / 2f, size.height / 2f)
                val innerRadius = (size.minDimension / 2f) - 22f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF1F2A44), Color(0xFF0B101D))
                    ),
                    radius = innerRadius,
                    center = center
                )

                // Pointer dot on inner knob
                val angleRad = Math.toRadians((startAngle + totalSweep * normalizedValue).toDouble())
                val dotR = innerRadius - 10f
                val dotPos = Offset(
                    x = center.x + (dotR * cos(angleRad)).toFloat(),
                    y = center.y + (dotR * sin(angleRad)).toFloat()
                )
                drawCircle(
                    color = activeColor,
                    radius = 6f,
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
