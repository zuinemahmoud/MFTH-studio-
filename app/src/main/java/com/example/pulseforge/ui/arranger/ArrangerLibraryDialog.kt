package com.example.pulseforge.ui.arranger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.PatternData
import com.example.pulseforge.model.SampleItem
import com.example.pulseforge.model.TrackRole
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

@Composable
fun ProjectLibraryDialog(
    patterns: List<PatternData>,
    samples: List<SampleItem>,
    tracks: List<ArrangerTrack>,
    currentBar: Int,
    onDismiss: () -> Unit,
    onAddPatternClip: (pattern: PatternData, trackId: String, atBar: Int) -> Unit,
    onAddSampleClip: (sample: SampleItem, trackId: String, atBar: Int) -> Unit,
    onPickAudioFile: () -> Unit,
    onPickMidiFile: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var chosenBar by remember { mutableIntStateOf(currentBar) }
    var chosenTrackId by remember(tracks) { mutableStateOf(tracks.firstOrNull()?.id.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Bibliothèque du projet", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text("À M${chosenBar + 1}", style = MaterialTheme.typography.labelSmall, color = palette.primary, fontFamily = JetBrainsMonoFontFamily)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Target track selector
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Piste cible :", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        tracks.forEach { t ->
                            val active = t.id == chosenTrackId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) palette.primary.copy(alpha = 0.25f) else palette.surface)
                                    .clickable { chosenTrackId = t.id }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) { Text(t.name, style = MaterialTheme.typography.labelSmall, color = if (active) palette.primary else palette.textPrimary, maxLines = 1) }
                        }
                    }
                }

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = palette.surface,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(tabPositions[selectedTab]), color = palette.primary)
                    }
                ) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Patterns (${patterns.size})", style = MaterialTheme.typography.labelSmall) })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Samples (${samples.size})", style = MaterialTheme.typography.labelSmall) })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Importer", style = MaterialTheme.typography.labelSmall) })
                }

                when (selectedTab) {
                    0 -> {
                        LazyColumn(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(patterns, key = { it.id }) { pat ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = palette.surface,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        onAddPatternClip(pat, chosenTrackId.ifBlank { tracks.firstOrNull()?.id.orEmpty() }, chosenBar)
                                        onDismiss()
                                    }
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Filled.GridView, null, tint = palette.primary, modifier = Modifier.size(16.dp))
                                            Text(pat.name, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                                        }
                                        Text("${pat.barsCount()}m", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, fontFamily = JetBrainsMonoFontFamily)
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        LazyColumn(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(samples, key = { it.id }) { smp ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = palette.surface,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        onAddSampleClip(smp, chosenTrackId.ifBlank { tracks.firstOrNull { it.role == TrackRole.AUDIO }?.id ?: tracks.firstOrNull()?.id.orEmpty() }, chosenBar)
                                        onDismiss()
                                    }
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Filled.AudioFile, null, tint = palette.secondary, modifier = Modifier.size(16.dp))
                                            Column {
                                                Text(smp.name, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(smp.source.label, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, fontSize = 9.sp)
                                            }
                                        }
                                        Text("${(smp.durationMs / 1000.0).toString().take(4)}s", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, fontFamily = JetBrainsMonoFontFamily)
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        Column(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DialogActionButton(
                                icon = Icons.Filled.AudioFile,
                                label = "Importer un fichier WAV / MP3 / M4A",
                                detail = "Calé sur le tempo à la mesure ${chosenBar + 1}",
                                accent = palette.primary,
                                onClick = {
                                    onDismiss()
                                    onPickAudioFile()
                                },
                                testTag = "lib_import_audio_btn"
                            )
                            DialogActionButton(
                                icon = Icons.Filled.MusicNote,
                                label = "Importer un fichier MIDI (.mid)",
                                detail = "Calé sur les divisions à la mesure ${chosenBar + 1}",
                                accent = palette.secondary,
                                onClick = {
                                    onDismiss()
                                    onPickMidiFile()
                                },
                                testTag = "lib_import_midi_btn"
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer", color = palette.textSecondary) } }
    )
}
