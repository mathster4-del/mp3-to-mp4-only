package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AudioBitrateOption
import com.example.model.BackgroundMode
import com.example.model.ConversionState
import com.example.model.ConverterUiState
import com.example.model.FormatUtils
import com.example.model.OutputResolution
import com.example.model.SolidColorPreset
import com.example.ui.components.BackgroundPreviewFrame
import com.example.ui.components.MonoBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioFooterCredit
import com.example.ui.components.WaveformProgressVisualizer

@Composable
fun StudioScreen(
    uiState: ConverterUiState,
    onAudioPicked: (Uri) -> Unit,
    onBackgroundModeChanged: (BackgroundMode) -> Unit,
    onCustomImagePicked: (Uri) -> Unit,
    onSolidColorSelected: (SolidColorPreset) -> Unit,
    onResolutionSelected: (OutputResolution) -> Unit,
    onBitrateSelected: (AudioBitrateOption) -> Unit,
    onFilenameChanged: (String) -> Unit,
    onStartConversion: () -> Unit,
    onCancelConversion: () -> Unit,
    onResetBanner: () -> Unit,
    onOpenVideo: (Uri) -> Unit,
    onShareVideo: (Uri, String) -> Unit,
    onOpenCredits: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // OpenDocument with audio/* and common container fallbacks for FLAC/OGG/WMA/OPUS support
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onAudioPicked(uri)
    }

    // Zero-permission Android Photo Picker
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onCustomImagePicked(uri)
    }

    val isBusy = uiState.conversionState is ConversionState.Preparing ||
        uiState.conversionState is ConversionState.Converting

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Studio Hero Banner
            item(key = "hero") {
                StudioHeroBanner()
            }

            // 2. Active Conversion / Completed / Error Status Card
            item(key = "status") {
                AnimatedVisibility(
                    visible = uiState.conversionState !is ConversionState.Idle,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    ConversionStatusPanel(
                        state = uiState.conversionState,
                        onCancel = onCancelConversion,
                        onReset = onResetBanner,
                        onOpen = onOpenVideo,
                        onShare = onShareVideo,
                    )
                }
            }

            // 3. Pick Audio Card
            item(key = "audio_picker") {
                AudioSourceCard(
                    uiState = uiState,
                    enabled = !isBusy,
                    onPickAudio = {
                        audioPickerLauncher.launch(
                            arrayOf(
                                "audio/*",
                                "application/ogg",
                                "application/x-flac",
                                "video/mp4",
                            )
                        )
                    },
                )
            }

            // 4. Background Selection Card
            item(key = "background") {
                BackgroundSelectionCard(
                    uiState = uiState,
                    enabled = !isBusy,
                    onModeSelected = onBackgroundModeChanged,
                    onPickCustomImage = {
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onSolidColorSelected = onSolidColorSelected,
                )
            }

            // 5. Quick Settings Card
            item(key = "settings") {
                QuickSettingsCard(
                    uiState = uiState,
                    enabled = !isBusy,
                    onResolutionSelected = onResolutionSelected,
                    onBitrateSelected = onBitrateSelected,
                    onFilenameChanged = onFilenameChanged,
                )
            }

            // 6. Primary Convert Button
            item(key = "convert_action") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onStartConversion,
                        enabled = uiState.selectedTrack != null && !isBusy && !uiState.isInspectingAudio,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("convert_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.converting_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MovieCreation,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.convert_cta),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }

                    if (uiState.selectedTrack != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = if (uiState.willUseStreamCopy) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (uiState.willUseStreamCopy) {
                                    "Turbo mode: -c:a copy + stillimage ultrafast"
                                } else {
                                    "Fast mode: AAC ${uiState.bitrateOption.kbps ?: 192}k + stillimage ultrafast"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 7. Creator Footer Credit
            item(key = "footer") {
                Spacer(modifier = Modifier.height(4.dp))
                StudioFooterCredit(onClick = onOpenCredits)
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun StudioHeroBanner() {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_hero_1798699219450)
    } else {
        null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp),
        ) {
            AsyncImage(
                model = R.drawable.img_studio_hero_1798699219450,
                contentDescription = "Audio mastering studio banner",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                0.58f to MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                1.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.18f),
                            )
                        )
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                MonoBadge(
                    text = stringResource(R.string.hero_badge),
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    showBolt = true,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.hero_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(0.86f),
                )
            }
        }
    }
}

@Composable
private fun AudioSourceCard(
    uiState: ConverterUiState,
    enabled: Boolean,
    onPickAudio: () -> Unit,
) {
    val track = uiState.selectedTrack

    StudioCard(
        borderColor = if (track != null) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.outline
        },
    ) {
        SectionHeader(
            title = "Source Audio",
            trailing = {
                if (track != null) {
                    FilledTonalButton(
                        onClick = onPickAudio,
                        enabled = enabled,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("change_audio_button"),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.change_audio),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            },
        )

        Spacer(modifier = Modifier.height(12.dp))

        when {
            uiState.isInspectingAudio -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Inspecting audio stream & album art…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            track == null -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(enabled = enabled, onClick = onPickAudio)
                        .testTag("pick_audio_button"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = stringResource(R.string.pick_audio_title),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.pick_audio_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.pick_audio_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            listOf("MP3", "WAV", "FLAC", "M4A", "AAC", "OGG", "OPUS", "WMA").forEach { fmt ->
                                MonoBadge(
                                    text = fmt,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (track.embeddedArtBytes != null) {
                            AsyncImage(
                                model = track.embeddedArtBytes,
                                contentDescription = "Track cover art",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = track.title.ifBlank { track.displayName },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (track.artist.isNotBlank()) {
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${FormatUtils.formatDuration(track.durationMs)} • ${FormatUtils.formatFileSize(track.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MonoBadge(
                        text = track.formattedCodec,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.tertiary,
                    )
                    if (track.sampleRateHz > 0) {
                        MonoBadge(
                            text = "${track.sampleRateHz / 1000.0} kHz".replace(".0 ", " "),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (track.audioBitrateKbps > 0) {
                        MonoBadge(
                            text = "${track.audioBitrateKbps} kbps",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (track.isStreamCopyCompatible) {
                        MonoBadge(
                            text = "STREAM COPY READY",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.secondary,
                            showBolt = true,
                        )
                    }
                }
            }
        }

        if (uiState.inspectError != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = uiState.inspectError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun BackgroundSelectionCard(
    uiState: ConverterUiState,
    enabled: Boolean,
    onModeSelected: (BackgroundMode) -> Unit,
    onPickCustomImage: () -> Unit,
    onSolidColorSelected: (SolidColorPreset) -> Unit,
) {
    StudioCard {
        SectionHeader(title = stringResource(R.string.background_section))
        Spacer(modifier = Modifier.height(12.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            BackgroundMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = uiState.backgroundMode == mode,
                    onClick = { onModeSelected(mode) },
                    enabled = enabled,
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = BackgroundMode.entries.size,
                    ),
                    icon = {
                        SegmentedButtonDefaults.Icon(active = uiState.backgroundMode == mode) {
                            Icon(
                                imageVector = when (mode) {
                                    BackgroundMode.ALBUM_ART -> Icons.Rounded.Album
                                    BackgroundMode.CUSTOM_IMAGE -> Icons.Rounded.Image
                                    BackgroundMode.SOLID_COLOR -> Icons.Rounded.Palette
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    },
                    modifier = Modifier.testTag("bg_mode_${mode.name.lowercase()}"),
                ) {
                    Text(
                        text = when (mode) {
                            BackgroundMode.ALBUM_ART -> "Art"
                            BackgroundMode.CUSTOM_IMAGE -> "Image"
                            BackgroundMode.SOLID_COLOR -> "Color"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        BackgroundPreviewFrame(
            mode = uiState.backgroundMode,
            embeddedArtBytes = uiState.selectedTrack?.embeddedArtBytes,
            customImageUri = uiState.customImageUri,
            solidColorPreset = uiState.solidColorPreset,
            resolution = uiState.resolution,
        )

        Spacer(modifier = Modifier.height(12.dp))

        when (uiState.backgroundMode) {
            BackgroundMode.ALBUM_ART -> {
                val hasArt = uiState.selectedTrack?.embeddedArtBytes != null
                Text(
                    text = if (hasArt) {
                        "Using embedded album art with ambient studio framing."
                    } else {
                        stringResource(R.string.no_album_art_hint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            BackgroundMode.CUSTOM_IMAGE -> {
                FilledTonalButton(
                    onClick = onPickCustomImage,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pick_custom_image_button"),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.customImageUri != null) "Change Gallery Image" else stringResource(R.string.pick_image_cta),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            BackgroundMode.SOLID_COLOR -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SolidColorPreset.Presets.forEach { preset ->
                        val selected = uiState.solidColorPreset.id == preset.id
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(preset.colorLong))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                    shape = CircleShape,
                                )
                                .clickable(enabled = enabled) { onSolidColorSelected(preset) }
                                .testTag("swatch_${preset.id}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected ${preset.name}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSettingsCard(
    uiState: ConverterUiState,
    enabled: Boolean,
    onResolutionSelected: (OutputResolution) -> Unit,
    onBitrateSelected: (AudioBitrateOption) -> Unit,
    onFilenameChanged: (String) -> Unit,
) {
    StudioCard {
        SectionHeader(title = stringResource(R.string.settings_section))
        Spacer(modifier = Modifier.height(14.dp))

        // Resolution toggle
        Text(
            text = stringResource(R.string.resolution_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutputResolution.entries.forEach { res ->
                val selected = uiState.resolution == res
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(62.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = enabled) { onResolutionSelected(res) }
                        .testTag("resolution_${res.name.lowercase()}"),
                    shape = MaterialTheme.shapes.small,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = res.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Text(
                            text = res.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Bitrate chips
        Text(
            text = stringResource(R.string.bitrate_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AudioBitrateOption.entries.forEach { option ->
                val selected = uiState.bitrateOption == option
                FilterChip(
                    selected = selected,
                    onClick = { onBitrateSelected(option) },
                    enabled = enabled,
                    label = {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (option == AudioBitrateOption.AUTO_COPY) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        selectedLabelColor = if (option == AudioBitrateOption.AUTO_COPY) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("bitrate_${option.name.lowercase()}"),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Output filename field
        OutlinedTextField(
            value = uiState.outputFilename,
            onValueChange = onFilenameChanged,
            enabled = enabled,
            singleLine = true,
            label = { Text(stringResource(R.string.filename_label)) },
            placeholder = { Text("my_converted_audio") },
            suffix = {
                Text(
                    text = ".mp4",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            },
            supportingText = {
                Text(
                    text = stringResource(R.string.filename_helper) +
                        FormatUtils.sanitizeFilename(uiState.outputFilename, "audio_export") + ".mp4",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedLabelColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("output_filename_input"),
        )
    }
}

@Composable
private fun ConversionStatusPanel(
    state: ConversionState,
    onCancel: () -> Unit,
    onReset: () -> Unit,
    onOpen: (Uri) -> Unit,
    onShare: (Uri, String) -> Unit,
) {
    when (state) {
        is ConversionState.Preparing -> {
            StudioCard(
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        is ConversionState.Converting -> {
            val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
            StudioCard(
                borderColor = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.converting_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = if (state.totalMs > 0L) "$pct%" else "LIVE",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                WaveformProgressVisualizer(progress = state.progress)
                Spacer(modifier = Modifier.height(10.dp))

                if (state.totalMs > 0L) {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "ELAPSED ${FormatUtils.formatElapsed(state.elapsedMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val speedLabel = if (state.speedMultiplier > 0.0) {
                            " • ${"%.1f".format(state.speedMultiplier)}x"
                        } else ""
                        Text(
                            text = "${state.audioStrategyLabel}$speedLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cancel_conversion_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.cancel_cta))
                    }
                }
            }
        }

        is ConversionState.Completed -> {
            StudioCard(
                borderColor = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.done_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = state.outputFileName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MonoBadge(
                        text = FormatUtils.formatElapsed(state.elapsedMs),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                    MonoBadge(
                        text = FormatUtils.formatFileSize(state.outputSizeBytes),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                    MonoBadge(
                        text = if (state.usedStreamCopy) "STREAM COPY" else state.resolutionLabel,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.secondary,
                        showBolt = state.usedStreamCopy,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onOpen(state.outputUri) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_output_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.open_cta))
                    }
                    FilledTonalButton(
                        onClick = { onShare(state.outputUri, state.outputFileName) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_output_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.share_cta))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("convert_another_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.convert_another))
                }
            }
        }

        is ConversionState.Cancelled -> {
            StudioCard(
                borderColor = MaterialTheme.colorScheme.outline,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Conversion cancelled.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onReset,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Dismiss")
                    }
                }
            }
        }

        is ConversionState.Error -> {
            StudioCard(
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Conversion Failed",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("Dismiss")
                }
            }
        }

        ConversionState.Idle -> Unit
    }
}
