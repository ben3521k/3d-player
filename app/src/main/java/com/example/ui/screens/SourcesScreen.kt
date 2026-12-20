package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.StereoFormat
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticEmerald
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanDim
import com.example.ui.theme.OutlineStrong
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import com.example.viewmodel.StereoUiState

@Composable
fun SourcesScreen(
    state: StereoUiState,
    onPickSbs: () -> Unit,
    onPickOverUnder: () -> Unit,
    onPickDualLeft: () -> Unit,
    onPickDualRight: () -> Unit,
    onLaunchDual: (Uri, Uri, String) -> Unit,
    onLaunchDepth: (Uri, Uri, String) -> Unit,
    onClearStaged: () -> Unit,
    onLoadRemoteUrl: (leftUrl: String, rightUrl: String?, format: StereoFormat) -> Unit,
    modifier: Modifier = Modifier
) {
    var remoteFormat by remember { mutableStateOf(StereoFormat.SBS) }
    var leftUrlText by remember(state.lastRemoteUrl) { mutableStateOf(state.lastRemoteUrl) }
    var rightUrlText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Media Sources",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Load local files via Android's zero-permission document picker or stream remote stereo URLs.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Single-file Stereo Pickers
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Single Stereo Video File",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    SourcePickRow(
                        icon = Icons.Rounded.ViewColumn,
                        accent = OpticalCyan,
                        title = "Side-by-Side (SBS)",
                        subtitle = "Crops Left [0.0..0.5] and Right [0.5..1.0]",
                        onClick = onPickSbs,
                        testTag = "sources_pick_sbs"
                    )
                    HorizontalDivider(color = OutlineSubtle)
                    SourcePickRow(
                        icon = Icons.Rounded.Splitscreen,
                        accent = WarmAmber,
                        title = "Over-Under (Top-Bottom)",
                        subtitle = "Crops Top (Left eye) and Bottom (Right eye)",
                        onClick = onPickOverUnder,
                        testTag = "sources_pick_ou"
                    )
                }
            }
        }

        // Dual Independent Streams & 2D+Depth Staging Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = OpticalCyan)
                        Text(
                            text = "Dual Stream & 2D + Depth",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "Synchronized via master clock with soft rate nudging and 40ms hard seek resync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StagedFileSlot(
                            label = "Left / 2D Color",
                            fileName = state.pendingLeftName,
                            onClick = onPickDualLeft,
                            modifier = Modifier.weight(1f)
                        )
                        StagedFileSlot(
                            label = "Right / Depth Map",
                            fileName = state.pendingRightName,
                            onClick = onPickDualRight,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val canLaunch = state.pendingLeftUri != null && state.pendingRightUri != null
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val l = state.pendingLeftUri?.let(Uri::parse) ?: return@Button
                                val r = state.pendingRightUri?.let(Uri::parse) ?: return@Button
                                onLaunchDual(l, r, state.pendingLeftName ?: "Dual Stream 3D")
                            },
                            enabled = canLaunch,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OpticalCyan,
                                contentColor = ObsidianVoid
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play Dual")
                        }
                        OutlinedButton(
                            onClick = {
                                val l = state.pendingLeftUri?.let(Uri::parse) ?: return@OutlinedButton
                                val d = state.pendingRightUri?.let(Uri::parse) ?: return@OutlinedButton
                                onLaunchDepth(l, d, "${state.pendingLeftName ?: "Video"} (Depth)")
                            },
                            enabled = canLaunch,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.BlurOn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("2D+Depth")
                        }
                    }

                    if (state.pendingLeftUri != null || state.pendingRightUri != null) {
                        Text(
                            text = "Clear staged files",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmAmber,
                            modifier = Modifier
                                .align(Alignment.End)
                                .clickable { onClearStaged() }
                                .padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Remote URL Loader
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CloudQueue, contentDescription = null, tint = OpticalCyan)
                        Text(
                            text = "Remote Stream URL",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(StereoFormat.SBS, StereoFormat.OVER_UNDER, StereoFormat.DUAL, StereoFormat.DEPTH_2D).forEach { fmt ->
                            val selected = remoteFormat == fmt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) OpticalCyanDim else SurfaceHigh)
                                    .border(
                                        1.dp,
                                        if (selected) OpticalCyan else OutlineSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { remoteFormat = fmt },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = fmt.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) OpticalCyan else TextSecondary
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = leftUrlText,
                        onValueChange = { leftUrlText = it },
                        label = {
                            Text(
                                if (remoteFormat == StereoFormat.DUAL) "Left eye video URL"
                                else if (remoteFormat == StereoFormat.DEPTH_2D) "2D color video URL"
                                else "Direct MP4 / HLS stream URL"
                            )
                        },
                        placeholder = { Text("https://example.com/stereo-sbs.mp4") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = OpticalCyan,
                            unfocusedBorderColor = OutlineStrong,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remote_url_input")
                    )

                    if (remoteFormat == StereoFormat.DUAL || remoteFormat == StereoFormat.DEPTH_2D) {
                        OutlinedTextField(
                            value = rightUrlText,
                            onValueChange = { rightUrlText = it },
                            label = {
                                Text(
                                    if (remoteFormat == StereoFormat.DEPTH_2D) "Depth-map video URL"
                                    else "Right eye video URL"
                                )
                            },
                            placeholder = { Text("https://example.com/right-eye.mp4") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = WarmAmber,
                                unfocusedBorderColor = OutlineStrong,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        onClick = { onLoadRemoteUrl(leftUrlText, rightUrlText, remoteFormat) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OpticalCyan,
                            contentColor = ObsidianVoid
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("load_remote_url_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Load & Stream Stereo Video")
                    }

                    Text(
                        text = "Note: Direct H.264/HEVC MP4 or HLS URLs work best. Servers should allow standard HTTP range requests (and CORS headers for web-based exports).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }

        // Hardware Pipeline Diagnostics
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = OpticEmerald,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Render Pipeline: ${state.syncMetrics.rendererBackend}",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (state.isOpenGlSupported) {
                                "Hardware SurfaceTexture zero-copy video decoding active."
                            } else {
                                "Using 2D Canvas fallback renderer."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourcePickRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Icon(Icons.Rounded.FolderOpen, contentDescription = "Pick $title", tint = TextSecondary)
    }
}

@Composable
private fun StagedFileSlot(
    label: String,
    fileName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isReady = !fileName.isNullOrBlank()
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (isReady) OpticalCyanDim.copy(alpha = 0.3f) else SurfaceHigh,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isReady) OpticalCyan else OutlineSubtle
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = if (isReady) OpticEmerald else TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Text(
                text = fileName ?: "Tap to choose",
                style = MaterialTheme.typography.bodySmall,
                color = if (isReady) TextPrimary else TextMuted,
                maxLines = 1
            )
        }
    }
}
