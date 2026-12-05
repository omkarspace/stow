package com.cleansaver.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.data.engine.StowFormatOption
import com.cleansaver.app.data.engine.StowMediaInfo
import com.cleansaver.app.data.engine.YtDlpEngine
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineElevated
import com.cleansaver.app.ui.theme.StowPineMuted

private object FormatPickerMemory {
    var lastTab: Int = 0 // 0 = VIDEO, 1 = AUDIO
    var lastEmbedSubs: Boolean = false
    var lastEmbedVideoThumb: Boolean = false
    var lastEmbedAudioThumb: Boolean = true
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormatPickerBottomSheet(
    mediaInfo: StowMediaInfo,
    defaultVideoContainer: String = "MP4",
    subtitleLang: String = "en",
    onDownload: (format: StowFormatOption, embedSubtitles: Boolean, embedThumbnail: Boolean, incognito: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    var activeTab by remember(mediaInfo.id) {
        mutableIntStateOf(if (mediaInfo.videoFormats.isEmpty()) 1 else FormatPickerMemory.lastTab)
    } // 0 = VIDEO, 1 = AUDIO
    var useMkvNative by remember(mediaInfo.id, defaultVideoContainer) {
        mutableStateOf(defaultVideoContainer.equals("MKV", ignoreCase = true) && mediaInfo.mkvVideoFormats.isNotEmpty())
    }
    var liveFromStart by remember(mediaInfo.id) { mutableStateOf(mediaInfo.isLive) }
    val videoPool = if (useMkvNative && mediaInfo.mkvVideoFormats.isNotEmpty()) {
        mediaInfo.mkvVideoFormats
    } else {
        mediaInfo.videoFormats
    }
    val options = if (activeTab == 0) videoPool else mediaInfo.audioFormats
    var selectedFormat by remember(activeTab, useMkvNative, mediaInfo.id) {
        mutableStateOf(
            if (activeTab == 0) {
                options.firstOrNull { it.id.endsWith("_1080") } ?: options.firstOrNull()
            } else {
                options.firstOrNull()
            }
        )
    }
    var embedSubtitles by remember { mutableStateOf(FormatPickerMemory.lastEmbedSubs) }
    var embedThumbnail by remember(activeTab) {
        mutableStateOf(
            if (activeTab == 0) FormatPickerMemory.lastEmbedVideoThumb else FormatPickerMemory.lastEmbedAudioThumb
        )
    }
    var incognito by remember { mutableStateOf(false) }
    var showTrim by remember { mutableStateOf(false) }
    var trimStart by remember { mutableStateOf("") }
    var trimEnd by remember { mutableStateOf("") }
    val hasSliderDuration = mediaInfo.durationSec > 10
    val maxDurationF = mediaInfo.durationSec.coerceAtLeast(10).toFloat()
    var trimRange by remember(mediaInfo.id, maxDurationF) {
        mutableStateOf(0f..maxDurationF)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 8.dp)
        ) {
            // Media Preview Header with overlaid duration pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(StowPineElevated)
                ) {
                    mediaInfo.thumbnailUrl?.let { thumb ->
                        AsyncImage(
                            model = thumb,
                            contentDescription = mediaInfo.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    val dur = mediaInfo.formattedDuration()
                    if (dur.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = StowPineDark.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = dur,
                                style = MaterialTheme.typography.labelSmall,
                                color = StowInkOnDark,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StowLavenderBadge(text = mediaInfo.platform.ifBlank { "MEDIA" })
                        if (mediaInfo.isLive) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = ErrorRedDark
                            ) {
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StowInkOnDark,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (mediaInfo.alreadyInLibrary) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = StowPineElevated,
                                border = BorderStroke(1.dp, StowLavender)
                            ) {
                                Text(
                                    text = "IN LIBRARY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StowLavender,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = mediaInfo.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = StowInkOnDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (mediaInfo.creator.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "@${mediaInfo.creator}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StowInkMutedOnDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // VIDEO / AUDIO Segmented Switcher
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StowPineElevated,
                border = BorderStroke(1.dp, StowPineMuted)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple(0, "VIDEO", Icons.Default.Videocam),
                        Triple(1, "AUDIO", Icons.Default.AudioFile)
                    ).forEach { (idx, label, icon) ->
                        val selected = activeTab == idx
                        val bg by animateColorAsState(
                            targetValue = if (selected) StowLavender else StowPineElevated,
                            animationSpec = tween(180),
                            label = "tab_bg_$idx"
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeTab = idx
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = bg
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) StowPineDark else StowInkMutedOnDark,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) StowPineDark else StowInkMutedOnDark
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Scrollable Format & File Size Pills
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 230.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { option ->
                    val isSelected = selectedFormat?.id == option.id
                    val cardBg by animateColorAsState(
                        targetValue = if (isSelected) StowLavender else StowPineElevated,
                        animationSpec = tween(160),
                        label = "opt_bg_${option.id}"
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedFormat = option
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = cardBg,
                        border = if (isSelected) null else BorderStroke(1.dp, StowPineMuted)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = StowPineDark,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Column {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isSelected) StowPineDark else StowInkOnDark
                                    )
                                    val qualityTag = when (option.id) {
                                        "v_1080" -> "RECOMMENDED"
                                        "v_480", "v_360" -> "DATA SAVER"
                                        else -> null
                                    }
                                    if (qualityTag != null) {
                                        Text(
                                            text = qualityTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) StowPineDark.copy(alpha = 0.72f) else StowLavender
                                        )
                                    }
                                }
                            }
                            Text(
                                text = option.sizeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) StowPineDark else StowInkMutedOnDark
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Option Chips (Codec/Container, Live-from-start, Subtitles, Embed Cover, Incognito, Trim, Subs/Thumb Only)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeTab == 0 && mediaInfo.mkvVideoFormats.isNotEmpty()) {
                    TogglePill(
                        label = if (useMkvNative) "MKV · VP9/AV1" else "MP4 · H.264",
                        checked = useMkvNative,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            useMkvNative = !useMkvNative
                        }
                    )
                }
                if (mediaInfo.isLive) {
                    TogglePill(
                        label = "Live from start",
                        checked = liveFromStart,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            liveFromStart = !liveFromStart
                        }
                    )
                }
                if (activeTab == 0) {
                    TogglePill(
                        label = "Subtitles",
                        checked = embedSubtitles,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            embedSubtitles = !embedSubtitles
                        }
                    )
                }
                TogglePill(
                    label = "Embed cover",
                    checked = embedThumbnail,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        embedThumbnail = !embedThumbnail
                    }
                )
                TogglePill(
                    label = "Incognito",
                    checked = incognito,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        incognito = !incognito
                    }
                )
                if (!mediaInfo.isLive) {
                    TogglePill(
                        label = "Trim",
                        checked = showTrim,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showTrim = !showTrim
                        }
                    )
                }
                TogglePill(
                    label = "Subs only (SRT)",
                    checked = false,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDownload(YtDlpEngine.subtitleOnlyFormat(subtitleLang), false, false, incognito)
                    }
                )
                TogglePill(
                    label = "Thumb only (JPG)",
                    checked = false,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDownload(YtDlpEngine.thumbnailOnlyFormat(), false, false, incognito)
                    }
                )
            }

            if (showTrim) {
                Spacer(modifier = Modifier.height(10.dp))
                if (hasSliderDuration) {
                    val startSec = trimRange.start.toInt()
                    val endSec = trimRange.endInclusive.toInt()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StowPineElevated,
                        border = BorderStroke(1.dp, StowPineMuted),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("TRIM CLIP", style = MaterialTheme.typography.labelSmall, color = StowInkMutedOnDark)
                                Text(
                                    text = "${formatTrimSec(startSec)} – ${formatTrimSec(endSec)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StowLavender
                                )
                            }
                            val clampedRange = trimRange.start.coerceIn(0f, maxDurationF)..trimRange.endInclusive.coerceIn(0f, maxDurationF)
                            RangeSlider(
                                value = clampedRange,
                                onValueChange = { trimRange = it.start.coerceIn(0f, maxDurationF)..it.endInclusive.coerceIn(0f, maxDurationF) },
                                valueRange = 0f..maxDurationF,
                                colors = SliderDefaults.colors(
                                    thumbColor = StowLavender,
                                    activeTrackColor = StowLavender,
                                    inactiveTrackColor = StowPineMuted
                                )
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = trimStart,
                            onValueChange = { trimStart = it },
                            placeholder = { Text("Start (0:00)", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = StowInkOnDark,
                                unfocusedTextColor = StowInkOnDark,
                                focusedBorderColor = StowLavender,
                                unfocusedBorderColor = StowPineMuted,
                                focusedContainerColor = StowPineElevated,
                                unfocusedContainerColor = StowPineElevated
                            )
                        )
                        OutlinedTextField(
                            value = trimEnd,
                            onValueChange = { trimEnd = it },
                            placeholder = { Text("End (1:30)", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = StowInkOnDark,
                                unfocusedTextColor = StowInkOnDark,
                                focusedBorderColor = StowLavender,
                                unfocusedBorderColor = StowPineMuted,
                                focusedContainerColor = StowPineElevated,
                                unfocusedContainerColor = StowPineElevated
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val baseFmt = selectedFormat ?: return@Button
                    val trim = if (showTrim) {
                        if (hasSliderDuration) {
                            YtDlpEngine.buildTrimSection(
                                formatTrimSec(trimRange.start.toInt()),
                                formatTrimSec(trimRange.endInclusive.toInt())
                            )
                        } else {
                            YtDlpEngine.buildTrimSection(trimStart, trimEnd)
                        }
                    } else null
                    val fmt = baseFmt.copy(
                        trimSection = trim,
                        liveFromStart = mediaInfo.isLive && liveFromStart
                    )
                    FormatPickerMemory.lastTab = activeTab
                    FormatPickerMemory.lastEmbedSubs = embedSubtitles
                    if (activeTab == 0) {
                        FormatPickerMemory.lastEmbedVideoThumb = embedThumbnail
                    } else {
                        FormatPickerMemory.lastEmbedAudioThumb = embedThumbnail
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDownload(fmt, embedSubtitles, embedThumbnail, incognito)
                },
                enabled = selectedFormat != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StowLavender,
                    contentColor = StowPineDark
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = selectedFormat?.let { "DOWNLOAD · ${it.label.substringBefore(" · ")}" } ?: "DOWNLOAD NOW",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun TogglePill(
    label: String,
    checked: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (checked) StowPineMuted else StowPineElevated,
        border = BorderStroke(1.dp, if (checked) StowLavender else StowPineMuted)
    ) {
        Text(
            text = if (checked) "✓ $label" else label,
            style = MaterialTheme.typography.labelSmall,
            color = if (checked) StowLavender else StowInkMutedOnDark,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
        )
    }
}

private fun formatTrimSec(sec: Int): String = FormatUtils.formatDurationSec(sec).ifBlank { "0:00" }
