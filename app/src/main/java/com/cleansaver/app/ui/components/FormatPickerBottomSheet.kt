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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.core.util.StowHaptics
import com.cleansaver.app.data.engine.StowFormatOption
import com.cleansaver.app.data.engine.StowMediaInfo
import com.cleansaver.app.data.engine.YtDlpEngine
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowCharcoal
import com.cleansaver.app.ui.theme.StowGraphite
import com.cleansaver.app.ui.theme.StowGunmetal
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowVermilion

private object FormatPickerMemory {
    var lastTab: Int = 0 // 0 = VIDEO, 1 = AUDIO
    var lastEmbedSubs: Boolean = false
    var lastEmbedVideoThumb: Boolean = false
    var lastEmbedAudioThumb: Boolean = true
}

/**
 * Visual "Quality Deck" Format Picker:
 * - Cinematic 16:9 thumbnail hero header
 * - Tactile 2-column quality grid (resolution, codec, file size, recommended badge)
 * - Compact icon pills for Trim, Subtitles, Cover, Incognito, Subs Only & Thumb Only
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormatPickerBottomSheet(
    mediaInfo: StowMediaInfo,
    defaultVideoContainer: String = "MP4",
    subtitleLang: String = "en",
    defaultIncognito: Boolean = false,
    onDownload: (format: StowFormatOption, embedSubtitles: Boolean, embedThumbnail: Boolean, incognito: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val view = LocalView.current
    var activeTab by remember(mediaInfo.id) {
        mutableIntStateOf(if (mediaInfo.videoFormats.isEmpty()) 1 else FormatPickerMemory.lastTab)
    }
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
    var incognito by remember(mediaInfo.id, defaultIncognito) { mutableStateOf(defaultIncognito) }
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
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        containerColor = StowCharcoal
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            // 1. Cinematic 16:9 Hero Preview Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(StowGraphite)
            ) {
                if (!mediaInfo.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = mediaInfo.thumbnailUrl,
                        contentDescription = mediaInfo.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = if (mediaInfo.videoFormats.isEmpty()) Icons.Default.AudioFile else Icons.Default.Videocam,
                        contentDescription = null,
                        tint = StowVermilion,
                        modifier = Modifier
                            .size(44.dp)
                            .align(Alignment.Center)
                    )
                }

                // Bottom dark gradient scrim
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    StowCharcoal.copy(alpha = 0.25f),
                                    Color.Transparent,
                                    StowCharcoal.copy(alpha = 0.92f)
                                )
                            )
                        )
                )

                // Top badges row (Platform + LIVE + IN VAULT + Duration)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        StowLavenderBadge(text = mediaInfo.platform.ifBlank { "MEDIA" })
                        if (mediaInfo.isLive) {
                            Surface(shape = RoundedCornerShape(6.dp), color = ErrorRedDark) {
                                Text(
                                    text = "● LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StowOnVermilion,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (mediaInfo.alreadyInLibrary) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = StowCharcoal.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, StowVermilion)
                            ) {
                                Text(
                                    text = "IN VAULT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StowVermilion,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    val dur = mediaInfo.formattedDuration()
                    if (dur.isNotBlank() && !mediaInfo.isLive) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = StowCharcoal.copy(alpha = 0.85f)
                        ) {
                            Text(
                                text = dur,
                                style = MaterialTheme.typography.labelSmall,
                                color = StowInkOnDark,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Bottom Hero Title + Creator
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Text(
                        text = mediaInfo.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = StowInkOnDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (mediaInfo.creator.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "@${mediaInfo.creator}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StowInkOnDark.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. VIDEO / AUDIO Switcher + Codec/Container Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = StowGraphite,
                    border = BorderStroke(1.dp, StowGunmetal)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val hasVideoTab = mediaInfo.videoFormats.isNotEmpty()
                        val tabs = if (hasVideoTab) {
                            listOf(
                                Triple(0, "VIDEO", Icons.Default.Videocam),
                                Triple(1, "AUDIO", Icons.Default.AudioFile)
                            )
                        } else {
                            listOf(Triple(1, "AUDIO", Icons.Default.AudioFile))
                        }
                        tabs.forEach { (idx, label, icon) ->
                            val selected = activeTab == idx
                            val bg by animateColorAsState(
                                targetValue = if (selected) StowVermilion else StowGraphite,
                                animationSpec = tween(160),
                                label = "tab_bg_$idx"
                            )
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable {
                                        StowHaptics.tick(view)
                                        activeTab = idx
                                    },
                                shape = RoundedCornerShape(9.dp),
                                color = bg
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) StowOnVermilion else StowInkMutedOnDark,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) StowOnVermilion else StowInkMutedOnDark
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeTab == 0 && mediaInfo.mkvVideoFormats.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                StowHaptics.tick(view)
                                useMkvNative = !useMkvNative
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (useMkvNative) StowVermilion.copy(alpha = 0.16f) else StowGraphite,
                        border = BorderStroke(1.dp, if (useMkvNative) StowVermilion else StowGunmetal)
                    ) {
                        Text(
                            text = if (useMkvNative) "MKV · VP9/AV1" else "MP4 · H.264",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (useMkvNative) StowVermilion else StowInkOnDark,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. Visual 2-Column Tactile Quality Deck Grid
            val rows = options.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { option ->
                            val isSelected = selectedFormat?.id == option.id
                            val cardBg by animateColorAsState(
                                targetValue = if (isSelected) StowVermilion else StowGraphite,
                                animationSpec = tween(150),
                                label = "deck_${option.id}"
                            )
                            val primaryTitle = option.label.substringBefore(" · ")
                            val codecMeta = option.label.substringAfter(" · ", if (option.isAudio) option.audioExt.uppercase() else option.container.uppercase())
                            val isRecommended = option.id.endsWith("_1080") || option.id == "a_m4a"

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        StowHaptics.tick(view)
                                        selectedFormat = option
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = cardBg,
                                border = BorderStroke(
                                    width = if (isSelected || isRecommended) 1.3.dp else 1.dp,
                                    color = when {
                                        isSelected -> StowVermilion
                                        isRecommended -> StowVermilion.copy(alpha = 0.55f)
                                        else -> StowGunmetal
                                    }
                                )
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isRecommended) "$primaryTitle ★" else primaryTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (isSelected) StowOnVermilion else StowInkOnDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = StowOnVermilion,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "$codecMeta · ${option.sizeLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) StowOnVermilion.copy(alpha = 0.85f) else StowInkMutedOnDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 4. Compact Icon Pills (Trim, Subtitles, Cover, Incognito, Live, Subs Only, Thumb Only)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (mediaInfo.isLive) {
                    IconTogglePill(
                        icon = Icons.Default.Videocam,
                        label = "Live from start",
                        checked = liveFromStart,
                        onClick = {
                            StowHaptics.tick(view)
                            liveFromStart = !liveFromStart
                        }
                    )
                }
                if (!mediaInfo.isLive) {
                    IconTogglePill(
                        icon = Icons.Default.ContentCut,
                        label = "Trim",
                        checked = showTrim,
                        onClick = {
                            StowHaptics.tick(view)
                            showTrim = !showTrim
                        }
                    )
                }
                if (activeTab == 0) {
                    IconTogglePill(
                        icon = Icons.Default.ClosedCaption,
                        label = "Subtitles",
                        checked = embedSubtitles,
                        onClick = {
                            StowHaptics.tick(view)
                            embedSubtitles = !embedSubtitles
                        }
                    )
                }
                IconTogglePill(
                    icon = Icons.Default.Image,
                    label = "Cover",
                    checked = embedThumbnail,
                    onClick = {
                        StowHaptics.tick(view)
                        embedThumbnail = !embedThumbnail
                    }
                )
                IconTogglePill(
                    icon = Icons.Default.VisibilityOff,
                    label = "Incognito",
                    checked = incognito,
                    onClick = {
                        StowHaptics.tick(view)
                        incognito = !incognito
                    }
                )
                IconTogglePill(
                    icon = Icons.Default.Subtitles,
                    label = "Subs Only",
                    checked = false,
                    onClick = {
                        StowHaptics.snap(view)
                        onDownload(YtDlpEngine.subtitleOnlyFormat(subtitleLang), false, false, incognito)
                    }
                )
                IconTogglePill(
                    icon = Icons.Default.Image,
                    label = "Thumb Only",
                    checked = false,
                    onClick = {
                        StowHaptics.snap(view)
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
                        color = StowGraphite,
                        border = BorderStroke(1.dp, StowGunmetal),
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
                                    color = StowVermilion
                                )
                            }
                            val clampedRange = trimRange.start.coerceIn(0f, maxDurationF)..trimRange.endInclusive.coerceIn(0f, maxDurationF)
                            RangeSlider(
                                value = clampedRange,
                                onValueChange = { trimRange = it.start.coerceIn(0f, maxDurationF)..it.endInclusive.coerceIn(0f, maxDurationF) },
                                valueRange = 0f..maxDurationF,
                                colors = SliderDefaults.colors(
                                    thumbColor = StowVermilion,
                                    activeTrackColor = StowVermilion,
                                    inactiveTrackColor = StowGunmetal
                                )
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val tfColors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = StowInkOnDark,
                            unfocusedTextColor = StowInkOnDark,
                            focusedBorderColor = StowVermilion,
                            unfocusedBorderColor = StowGunmetal,
                            focusedContainerColor = StowGraphite,
                            unfocusedContainerColor = StowGraphite
                        )
                        OutlinedTextField(
                            value = trimStart,
                            onValueChange = { trimStart = it },
                            placeholder = { Text("Start (0:00)", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = tfColors
                        )
                        OutlinedTextField(
                            value = trimEnd,
                            onValueChange = { trimEnd = it },
                            placeholder = { Text("End (1:30)", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = tfColors
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 5. Tactile Vermilion Primary CTA
            Button(
                onClick = {
                    val baseFmt = selectedFormat ?: return@Button
                    val trim = if (showTrim) {
                        if (hasSliderDuration) {
                            val s = trimRange.start.toInt()
                            val e = trimRange.endInclusive.toInt()
                            // Skip --download-sections if user didn't narrow the clip or set an invalid zero-length range
                            if (e > s && (s > 0 || e < mediaInfo.durationSec)) {
                                YtDlpEngine.buildTrimSection(formatTrimSec(s), formatTrimSec(e))
                            } else null
                        } else {
                            val timeRegex = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
                            val validStart = trimStart.trim().takeIf { it.isEmpty() || timeRegex.matches(it) } ?: ""
                            val validEnd = trimEnd.trim().takeIf { it.isEmpty() || timeRegex.matches(it) } ?: ""
                            YtDlpEngine.buildTrimSection(validStart, validEnd)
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
                    StowHaptics.snap(view)
                    onDownload(fmt, embedSubtitles, embedThumbnail, incognito)
                },
                enabled = selectedFormat != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StowVermilion,
                    contentColor = StowOnVermilion
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = selectedFormat?.let { "STOW · ${it.label.substringBefore(" · ").uppercase()}" } ?: "STOW NOW",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun IconTogglePill(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (checked) StowVermilion.copy(alpha = 0.16f) else StowGraphite,
        border = BorderStroke(1.dp, if (checked) StowVermilion else StowGunmetal)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) StowVermilion else StowInkMutedOnDark,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (checked) StowVermilion else StowInkOnDark
            )
        }
    }
}

private fun formatTrimSec(sec: Int): String = FormatUtils.formatDurationSec(sec).ifBlank { "0:00" }
