package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AudioFormatDiagnostics
import com.example.model.AudioQualityTier
import com.example.model.EqualizerPreset
import com.example.model.HdAudioConfig
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HdSoundStudioSheet(
    hdConfig: HdAudioConfig,
    diagnostics: AudioFormatDiagnostics,
    selectedQuality: AudioQualityTier,
    onUpdateHdConfig: (HdAudioConfig) -> Unit,
    onSelectQuality: (AudioQualityTier) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("hd_sound_studio_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Master Full HD Engine Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HighQuality,
                            contentDescription = "Full HD Sound Studio",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "HD Sound Studio",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (hdConfig.hdAudioEnabled) {
                                "32-bit Float PCM + Spatial DSP active"
                            } else {
                                "Direct bypass audio output"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = hdConfig.hdAudioEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateHdConfig(hdConfig.copy(hdAudioEnabled = enabled))
                    },
                    modifier = Modifier.testTag("hd_master_switch")
                )
            }

            // Live Audio Format Telemetry Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hd_diagnostics_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "LIVE OUTPUT ENGINE",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (diagnostics.dspActive && hdConfig.hdAudioEnabled) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = if (diagnostics.floatOutputActive) "32-BIT FLOAT" else "16-BIT PCM",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TelemetryBadge("CODEC", diagnostics.codec.substringBefore(" /"))
                        TelemetryBadge(
                            "SAMPLE RATE",
                            String.format(Locale.US, "%.1f kHz", diagnostics.sampleRateHz / 1000f)
                        )
                        TelemetryBadge(
                            "CHANNELS",
                            if (diagnostics.channelCount >= 2) "Stereo (${diagnostics.channelCount}ch)" else "Mono"
                        )
                        TelemetryBadge("BITRATE", "${diagnostics.bitrateKbps} kbps")
                    }
                }
            }

            // Streaming Quality Tier Selector
            Text(
                text = "Streaming Quality",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AudioQualityTier.entries.forEach { tier ->
                    val isSelected = selectedQuality == tier
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectQuality(tier) }
                            .testTag("hd_quality_${tier.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tier.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    tier.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = tier.badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Equalizer Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Equalizer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "5-Band Equalizer",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
                TextButton(
                    onClick = {
                        onUpdateHdConfig(HdAudioConfig())
                    },
                    modifier = Modifier.testTag("hd_reset_btn")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("HD Default")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EqualizerPreset.entries.forEach { preset ->
                    val selected = !hdConfig.useCustomBands && hdConfig.preset == preset
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdateHdConfig(
                                hdConfig.copy(
                                    hdAudioEnabled = true,
                                    preset = preset,
                                    useCustomBands = false
                                )
                            )
                        },
                        label = { Text(preset.title, style = MaterialTheme.typography.labelSmall) },
                        shape = CircleShape,
                        modifier = Modifier.testTag("eq_preset_${preset.name.lowercase()}")
                    )
                }
            }

            // 5-Band Custom Graphic EQ Sliders
            val bandFreqs = diagnostics.bandCenterFreqHz.ifEmpty { listOf(60, 230, 910, 3600, 14000) }
            val activeLevels = if (hdConfig.useCustomBands && hdConfig.customBandsMb.size == bandFreqs.size) {
                hdConfig.customBandsMb
            } else {
                bandFreqs.indices.map { idx ->
                    hdConfig.preset.bandLevelsMb.getOrElse(idx) { 0 }.toInt()
                }
            }
            val minMb = diagnostics.bandMinMb.toFloat()
            val maxMb = diagnostics.bandMaxMb.toFloat().coerceAtLeast(minMb + 100f)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    bandFreqs.forEachIndexed { index, freqHz ->
                        val levelMb = activeLevels.getOrElse(index) { 0 }
                        val freqLabel = if (freqHz >= 1000) {
                            String.format(Locale.US, "%.1f kHz", freqHz / 1000f)
                        } else {
                            "$freqHz Hz"
                        }
                        val dbLabel = String.format(Locale.US, "%+.1f dB", levelMb / 100f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = freqLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(62.dp)
                            )
                            Slider(
                                value = levelMb.toFloat().coerceIn(minMb, maxMb),
                                onValueChange = { newVal ->
                                    val updated = activeLevels.toMutableList()
                                    if (index in updated.indices) {
                                        updated[index] = newVal.roundToInt()
                                        onUpdateHdConfig(
                                            hdConfig.copy(
                                                hdAudioEnabled = true,
                                                useCustomBands = true,
                                                customBandsMb = updated
                                            )
                                        )
                                    }
                                },
                                valueRange = minMb..maxMb,
                                enabled = hdConfig.hdAudioEnabled,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("eq_band_slider_$index")
                            )
                            Text(
                                text = dbLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(58.dp)
                            )
                        }
                    }
                }
            }

            // Dedicated Bass, Mids, Treble Tone Controls
            Text(
                text = "Tone Controls (Bass / Mids / Treble)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val toneControls = listOf(
                        Triple("Bass", hdConfig.bassMb, { v: Int -> onUpdateHdConfig(hdConfig.copy(hdAudioEnabled = true, bassMb = v)) }),
                        Triple("Mids", hdConfig.midsMb, { v: Int -> onUpdateHdConfig(hdConfig.copy(hdAudioEnabled = true, midsMb = v)) }),
                        Triple("Treble", hdConfig.trebleMb, { v: Int -> onUpdateHdConfig(hdConfig.copy(hdAudioEnabled = true, trebleMb = v)) })
                    )
                    toneControls.forEachIndexed { idx, (label, levelMb, onChange) ->
                        val dbLabel = String.format(Locale.US, "%+.1f dB", levelMb / 100f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(62.dp)
                            )
                            Slider(
                                value = levelMb.toFloat().coerceIn(minMb, maxMb),
                                onValueChange = { newVal ->
                                    onChange(newVal.roundToInt())
                                },
                                valueRange = minMb..maxMb,
                                enabled = hdConfig.hdAudioEnabled,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("eq_tone_slider_$idx")
                            )
                            Text(
                                text = dbLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(58.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Bass Boost, 3D Spatial Virtualizer, HD Loudness Clarity
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.SurroundSound,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Spatial & Mastering DSP",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            StudioEffectSlider(
                label = "Deep Bass Boost",
                valueText = "${(hdConfig.bassBoostStrength / 10)}%",
                value = hdConfig.bassBoostStrength.toFloat(),
                range = 0f..1000f,
                enabled = hdConfig.hdAudioEnabled,
                testTag = "hd_bass_slider",
                onValueChange = {
                    onUpdateHdConfig(hdConfig.copy(hdAudioEnabled = true, bassBoostStrength = it.roundToInt()))
                }
            )

            StudioEffectSlider(
                label = "3D Spatial Surround",
                valueText = "${(hdConfig.virtualizerStrength / 10)}%",
                value = hdConfig.virtualizerStrength.toFloat(),
                range = 0f..1000f,
                enabled = hdConfig.hdAudioEnabled,
                testTag = "hd_virtualizer_slider",
                onValueChange = {
                    onUpdateHdConfig(hdConfig.copy(hdAudioEnabled = true, virtualizerStrength = it.roundToInt()))
                }
            )

            StudioEffectSlider(
                label = "HD Loudness Clarity",
                valueText = String.format(Locale.US, "+%.1f dB", hdConfig.loudnessGainMb / 100f),
                value = hdConfig.loudnessGainMb.toFloat(),
                range = 0f..1000f,
                enabled = hdConfig.hdAudioEnabled,
                testTag = "hd_loudness_slider",
                onValueChange = {
                    onUpdateHdConfig(hdConfig.copy(hdAudioEnabled = true, loudnessGainMb = it.roundToInt()))
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Skip Silent Gaps", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Automatically trim dead air between intros & outros",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = hdConfig.skipSilence,
                    onCheckedChange = { skip ->
                        onUpdateHdConfig(hdConfig.copy(skipSilence = skip))
                    },
                    modifier = Modifier.testTag("hd_skip_silence_switch")
                )
            }
        }
    }
}

@Composable
private fun TelemetryBadge(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun StudioEffectSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}
