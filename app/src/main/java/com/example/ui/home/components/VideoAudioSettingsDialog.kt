package com.example.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.DubLanguage
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayCoralOrb
import com.example.ui.theme.clayPlayerWhiteTile
import com.example.ui.theme.clayPuffy

data class PlayerAudioTrack(
    val id: String,
    val label: String,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isDub: Boolean = false,
    val dubSubjectId: String = "",
    val dubDetailPath: String = "",
    val lanCode: String = "",
    val isOriginal: Boolean = false,
    val dub: DubLanguage? = null
)

/**
 * Claymorphism Video and Audio Settings Dialog matching Flutter ClayShortsSettingsSheet:
 * - Pastel Lavender (light) / SurfaceElevated (dark) surface with top drag pill
 * - Inset Quality | Audio tab pair with CoralPink active pill
 * - Inset well listing resolutions / audio dub tracks with CoralPink selected items
 * - Clay CANCEL & OK action buttons always visible even in landscape fullscreen
 */
@Composable
fun VideoAudioSettingsDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    videoResolutionOptions: List<String>,
    currentVideoQuality: String,
    onVideoQualitySelected: (String) -> Unit,
    availableAudioTracks: List<PlayerAudioTrack>,
    currentAudioTrackId: String,
    onAudioTrackSelected: (PlayerAudioTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!show) return

    val clay = ClayTheme.colors
    val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
    val wellBg = if (clay.isDark) clay.canvasDeep else ClayPalette.PlayerLavenderDeep
    val handleColor = if (clay.isDark) clay.textMuted.copy(alpha = 0.45f) else Color(0xFFB7AEDF)
    val fgColor = if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum

    val filteredResolutions = remember(videoResolutionOptions) {
        videoResolutionOptions.filter {
            it.isNotBlank() && !it.equals("None", ignoreCase = true) && !it.equals("Auto", ignoreCase = true)
        }
    }

    var activeTab by remember { mutableStateOf("VIDEO") }
    var tempSelectedQuality by remember(currentVideoQuality, filteredResolutions, show) {
        val initial = if (filteredResolutions.isEmpty()) {
            ""
        } else if (currentVideoQuality.equals("Auto", ignoreCase = true) || currentVideoQuality.equals("None", ignoreCase = true)) {
            filteredResolutions.firstOrNull().orEmpty()
        } else {
            val matching = filteredResolutions.firstOrNull { opt ->
                val optClean = opt.filter { it.isDigit() }
                val curClean = currentVideoQuality.filter { it.isDigit() }
                opt.equals(currentVideoQuality, ignoreCase = true) ||
                    (optClean.isNotBlank() && curClean.isNotBlank() && (optClean.contains(curClean) || curClean.contains(optClean)))
            }
            matching ?: filteredResolutions.firstOrNull().orEmpty()
        }
        mutableStateOf(initial)
    }
    var tempSelectedAudioTrackId by remember(currentAudioTrackId, show) {
        val initial = if (availableAudioTracks.any { it.id == currentAudioTrackId }) {
            currentAudioTrackId
        } else {
            val firstDub = availableAudioTracks.firstOrNull { it.isDub }
            firstDub?.id ?: availableAudioTracks.firstOrNull()?.id ?: currentAudioTrackId
        }
        mutableStateOf(initial)
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = sheetBg,
            shadowElevation = 18.dp,
            modifier = modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = 310.dp)
                .padding(horizontal = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Drag Pill
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(handleColor)
                )

                Spacer(Modifier.height(14.dp))

                // Inset Quality | Audio Tab Pair
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(wellBg)
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val qualitySelected = activeTab == "VIDEO"
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .then(
                                if (qualitySelected) Modifier.clayCoralOrb(radius = 6.dp)
                                else Modifier.clip(RoundedCornerShape(6.dp))
                            )
                            .clickable { activeTab = "VIDEO" },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HighQuality,
                            contentDescription = null,
                            tint = if (qualitySelected) ClayPalette.PlayerPlum else fgColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Quality",
                            color = if (qualitySelected) ClayPalette.PlayerPlum else fgColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    val audioSelected = activeTab == "AUDIO"
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .then(
                                if (audioSelected) Modifier.clayCoralOrb(radius = 6.dp)
                                else Modifier.clip(RoundedCornerShape(6.dp))
                            )
                            .clickable { activeTab = "AUDIO" },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = if (audioSelected) ClayPalette.PlayerPlum else fgColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Audio",
                            color = if (audioSelected) ClayPalette.PlayerPlum else fgColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Inset Well Options List
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(8.dp))
                        .background(wellBg)
                        .padding(6.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeTab == "VIDEO") {
                        if (filteredResolutions.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No qualities available",
                                    color = fgColor.copy(alpha = 0.7f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            filteredResolutions.forEach { opt ->
                                val optDigits = opt.filter { it.isDigit() }
                                val tempDigits = tempSelectedQuality.filter { it.isDigit() }
                                val isSelected = tempSelectedQuality.equals(opt, ignoreCase = true) ||
                                    (optDigits.isNotBlank() && tempDigits.isNotBlank() && (optDigits.contains(tempDigits) || tempDigits.contains(optDigits)))

                                val tileModifier = if (isSelected) {
                                    Modifier.clayCoralOrb(radius = 6.dp)
                                } else if (clay.isDark) {
                                    Modifier.clayPuffy(clay, clay.surface, radius = 6.dp, depth = 0.55f)
                                } else {
                                    Modifier.clayPlayerWhiteTile(radius = 6.dp)
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                        .then(tileModifier)
                                        .clickable { tempSelectedQuality = opt }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = opt,
                                        color = if (isSelected) ClayPalette.PlayerPlum else fgColor,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        val tracks = if (availableAudioTracks.isEmpty()) {
                            listOf(PlayerAudioTrack("auto", "Default Audio"))
                        } else availableAudioTracks

                        tracks.forEach { audio ->
                            val isSelected = tempSelectedAudioTrackId == audio.id
                            val tileModifier = if (isSelected) {
                                Modifier.clayCoralOrb(radius = 6.dp)
                            } else if (clay.isDark) {
                                Modifier.clayPuffy(clay, clay.surface, radius = 6.dp, depth = 0.55f)
                            } else {
                                Modifier.clayPlayerWhiteTile(radius = 6.dp)
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .then(tileModifier)
                                    .clickable { tempSelectedAudioTrackId = audio.id }
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = audio.label,
                                    color = if (isSelected) ClayPalette.PlayerPlum else fgColor,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (audio.isDub) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(
                                                if (isSelected) ClayPalette.PlayerPlum.copy(alpha = 0.14f)
                                                else ClayPalette.CoralPink.copy(alpha = 0.25f)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "DUB",
                                            color = if (isSelected) ClayPalette.PlayerPlum else fgColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Bottom Action Buttons: CANCEL & OK
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .then(
                                if (clay.isDark) {
                                    Modifier.clayPuffy(clay, clay.surface, radius = 8.dp, depth = 0.6f)
                                } else {
                                    Modifier.clayPlayerWhiteTile(radius = 8.dp)
                                }
                            )
                            .clickable(onClick = onDismissRequest),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CANCEL",
                            color = fgColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clayCoralOrb(radius = 8.dp)
                            .clickable {
                                if (tempSelectedQuality.isNotBlank()) {
                                    onVideoQualitySelected(tempSelectedQuality)
                                }
                                if (tempSelectedAudioTrackId != currentAudioTrackId) {
                                    val selectedTrack = availableAudioTracks.firstOrNull { it.id == tempSelectedAudioTrackId }
                                        ?: PlayerAudioTrack(tempSelectedAudioTrackId, tempSelectedAudioTrackId)
                                    onAudioTrackSelected(selectedTrack)
                                }
                                onDismissRequest()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "OK",
                            color = ClayPalette.PlayerPlum,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}
