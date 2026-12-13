package com.shortsgen.offline

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.shortsgen.offline.model.AspectRatioOption
import com.shortsgen.offline.model.AudienceNiche
import com.shortsgen.offline.model.ClipDurationPreset
import com.shortsgen.offline.model.GeneratedShort
import com.shortsgen.offline.model.PipelineStage
import com.shortsgen.offline.ui.OfflineShortsUiState
import com.shortsgen.offline.ui.OfflineShortsViewModel
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val vm: OfflineShortsViewModel = viewModel()
                LaunchedEffect(intent) {
                    if (intent?.action == Intent.ACTION_SEND) {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let {
                            vm.setLocalVideoUri(it, "Shared Video")
                        }
                    }
                }
                OfflineShortsApp(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineShortsApp(vm: OfflineShortsViewModel) {
    val state by vm.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Shorts Studio Offline", fontWeight = FontWeight.Bold)
                        Text(
                            "Zero API • Multi-Signal Ranker • On-Device Media3",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = state.selectedTab == 0,
                    onClick = { vm.selectTab(0) },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                    label = { Text("Create") }
                )
                NavigationBarItem(
                    selected = state.selectedTab == 1,
                    onClick = { vm.selectTab(1) },
                    icon = {
                        BadgedBox(badge = {
                            if (state.generatedShorts.isNotEmpty()) {
                                Badge { Text("${state.generatedShorts.size}") }
                            }
                        }) {
                            Icon(Icons.Default.VideoLibrary, contentDescription = null)
                        }
                    },
                    label = { Text("Clips") }
                )
                NavigationBarItem(
                    selected = state.selectedTab == 2,
                    onClick = { vm.selectTab(2) },
                    icon = { Icon(Icons.Default.VerifiedUser, contentDescription = null) },
                    label = { Text("Trust") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (state.selectedTab) {
                0 -> CreateScreen(state, vm)
                1 -> ClipsScreen(state, vm)
                2 -> TrustScreen()
            }
        }
    }
}

@Composable
fun CreateScreen(state: OfflineShortsUiState, vm: OfflineShortsViewModel) {
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.setLocalVideoUri(uri, uri.lastPathSegment ?: "Selected Video")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("1. Pick Video (Runs 100% Offline)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Button(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.VideoFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (state.sourceUri == null) "Choose Video from Device" else "Selected: ${state.sourceLabel}")
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("2. Self-Audience & Scoring Niche", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AudienceNiche.entries) { niche ->
                            FilterChip(
                                selected = state.audienceNiche == niche,
                                onClick = { vm.updateAudienceNiche(niche) },
                                label = { Text(niche.label) }
                            )
                        }
                    }
                    Text(state.audienceNiche.description, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("3. Clip & Aspect Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Number of Ranked Clips: ${state.numClips}")
                    Slider(
                        value = state.numClips.toFloat(),
                        onValueChange = { vm.updateNumClips(it.toInt()) },
                        valueRange = 1f..5f,
                        steps = 3
                    )

                    Text("Target Duration", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClipDurationPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = state.durationPreset == preset,
                                onClick = { vm.updateDurationPreset(preset) },
                                label = { Text(preset.label.substringBefore(" ")) }
                            )
                        }
                    }

                    Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AspectRatioOption.entries.forEach { ratio ->
                            FilterChip(
                                selected = state.aspectRatio == ratio,
                                onClick = { vm.updateAspectRatio(ratio) },
                                label = { Text(ratio.label.substringBefore(" ")) }
                            )
                        }
                    }
                }
            }
        }

        if (state.stage != PipelineStage.IDLE) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(state.stage.title, fontWeight = FontWeight.Bold)
                        Text(state.statusMessage, style = MaterialTheme.typography.bodySmall)
                        if (state.stage != PipelineStage.COMPLETED && state.stage != PipelineStage.FAILED) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        state.errorMessage?.let { err ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        item {
            Button(
                onClick = vm::startOfflineGeneration,
                enabled = state.stage == PipelineStage.IDLE ||
                    state.stage == PipelineStage.COMPLETED ||
                    state.stage == PipelineStage.FAILED,
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Default.MovieCreation, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Analyze, Rank & Render Offline")
            }
        }
    }
}

@Composable
fun ClipsScreen(state: OfflineShortsUiState, vm: OfflineShortsViewModel) {
    if (state.generatedShorts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No clips yet. Pick a video in the Create tab!")
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.generatedShorts, key = { it.id }) { clip ->
            ClipResultCard(
                clip = clip,
                isPreviewing = state.previewingClipId == clip.id,
                onTogglePreview = { vm.togglePreview(clip.id) },
                onTrimStart = { delta -> vm.retrimClip(clip, delta, 0.0) },
                onTrimEnd = { delta -> vm.retrimClip(clip, 0.0, delta) },
                onShare = { vm.shareClip(clip) },
                onSave = { vm.saveClipToGallery(clip) }
            )
        }
    }
}

@Composable
fun ClipResultCard(
    clip: GeneratedShort,
    isPreviewing: Boolean,
    onTogglePreview: () -> Unit,
    onTrimStart: (Double) -> Unit,
    onTrimEnd: (Double) -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "#${clip.rank} ${clip.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                AssistChip(onClick = {}, label = { Text("Score ${clip.viralScore}/100") })
            }

            Text(clip.peakReason, style = MaterialTheme.typography.bodySmall)

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { AssistChip(onClick = {}, label = { Text("Hook ${clip.breakdown.hookScore}") }) }
                item { AssistChip(onClick = {}, label = { Text("Energy ${clip.breakdown.energyScore}") }) }
                item { AssistChip(onClick = {}, label = { Text("Pacing ${clip.breakdown.pacingScore}") }) }
                item { AssistChip(onClick = {}, label = { Text("Motion ${clip.breakdown.motionScore}") }) }
            }

            Text(
                "Window: ${"%.1f".format(clip.startTimeSec)}s – ${"%.1f".format(clip.endTimeSec)}s",
                style = MaterialTheme.typography.labelSmall
            )

            if (isPreviewing) {
                InlineExoPreview(mp4Path = clip.outputMp4Path)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { onTrimStart(-2.0) }) { Text("-2s Start") }
                TextButton(onClick = { onTrimStart(2.0) }) { Text("+2s Start") }
                TextButton(onClick = { onTrimEnd(-2.0) }) { Text("-2s End") }
                TextButton(onClick = { onTrimEnd(2.0) }) { Text("+2s End") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onTogglePreview, modifier = Modifier.weight(1f)) {
                    Icon(if (isPreviewing) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPreviewing) "Hide" else "Preview")
                }
                OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
                Button(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }
            }
        }
    }
}

@Composable
fun InlineExoPreview(mp4Path: String) {
    val context = LocalContext.current
    val player = remember(mp4Path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(mp4Path))))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(mp4Path) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = true
            }
        },
        modifier = Modifier.fillMaxWidth().height(260.dp)
    )
}

@Composable
fun TrustScreen() {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("100% Offline & Multi-Signal Accuracy", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("• No INTERNET permission in AndroidManifest.xml — zero data leaves your phone.", style = MaterialTheme.typography.bodySmall)
                    Text("• Zero API keys, zero usage caps, zero subscriptions, zero watermarks.", style = MaterialTheme.typography.bodySmall)
                    Text("• Combines 4 offline signals: 3s Hook Delta, Vocal Energy, Active Pacing, and Visual Motion + Silence-Valley Boundary Snapping.", style = MaterialTheme.typography.bodySmall)
                    Text("• Self-Audience Niche presets tune weights for Podcast, Comedy, Gaming, or Facts.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
