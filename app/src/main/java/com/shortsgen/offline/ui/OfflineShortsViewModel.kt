package com.shortsgen.offline.ui

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shortsgen.offline.model.AspectRatioOption
import com.shortsgen.offline.model.ClipDurationPreset
import com.shortsgen.offline.model.GeneratedShort
import com.shortsgen.offline.model.PipelineStage
import com.shortsgen.offline.pipeline.OfflineAudioAnalyzer
import com.shortsgen.offline.pipeline.OfflineHighlightScorer
import com.shortsgen.offline.pipeline.OnDeviceMediaProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class OfflineShortsUiState(
    val selectedTab: Int = 0,
    val sourceUri: Uri? = null,
    val sourceLabel: String = "",
    val numClips: Int = 3,
    val durationPreset: ClipDurationPreset = ClipDurationPreset.MEDIUM_35S,
    val aspectRatio: AspectRatioOption = AspectRatioOption.VERTICAL_9_16,
    val stage: PipelineStage = PipelineStage.IDLE,
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val generatedShorts: List<GeneratedShort> = emptyList()
)

class OfflineShortsViewModel(application: Application) : AndroidViewModel(application) {
    private val audioAnalyzer = OfflineAudioAnalyzer(application)
    private val mediaProcessor = OnDeviceMediaProcessor(application)

    private val _uiState = MutableStateFlow(OfflineShortsUiState())
    val uiState: StateFlow<OfflineShortsUiState> = _uiState.asStateFlow()

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
    }

    fun setLocalVideoUri(uri: Uri, label: String) {
        _uiState.update { it.copy(sourceUri = uri, sourceLabel = label, errorMessage = null) }
    }

    fun updateNumClips(count: Int) {
        _uiState.update { it.copy(numClips = count.coerceIn(1, 5)) }
    }

    fun updateDurationPreset(preset: ClipDurationPreset) {
        _uiState.update { it.copy(durationPreset = preset) }
    }

    fun updateAspectRatio(ratio: AspectRatioOption) {
        _uiState.update { it.copy(aspectRatio = ratio) }
    }

    fun startOfflineGeneration() {
        val state = _uiState.value
        val videoUri = state.sourceUri ?: run {
            _uiState.update { it.copy(errorMessage = "Pick a video from your device first.") }
            return
        }

        viewModelScope.launch {
            runCatching {
                val app = getApplication<Application>()
                val workDir = File(app.filesDir, "shorts").apply { mkdirs() }

                _uiState.update {
                    it.copy(
                        stage = PipelineStage.SCANNING_AUDIO,
                        statusMessage = "Analyzing audio energy peaks locally (0 API calls)...",
                        errorMessage = null
                    )
                }
                val (durationSec, buckets) = audioAnalyzer.analyzeEnergyBuckets(videoUri)

                _uiState.update {
                    it.copy(
                        stage = PipelineStage.SCORING_CLIPS,
                        statusMessage = "Scoring hooks, vocal energy & pacing..."
                    )
                }
                val highlights = OfflineHighlightScorer.selectHighlights(
                    buckets = buckets,
                    totalDurationSec = durationSec,
                    clipDurationSec = state.durationPreset.seconds,
                    numClips = state.numClips
                )
                if (highlights.isEmpty()) error("Video is too short or silent.")

                val rendered = mutableListOf<GeneratedShort>()
                highlights.forEachIndexed { idx, h ->
                    _uiState.update {
                        it.copy(
                            stage = PipelineStage.RENDERING_CLIPS,
                            statusMessage = "Rendering clip ${idx + 1}/${highlights.size}: ${h.title}"
                        )
                    }
                    val outFile = File(workDir, "short_${idx + 1}_${System.currentTimeMillis()}.mp4")
                    mediaProcessor.renderVerticalClip(
                        sourceUri = videoUri,
                        startTimeSec = h.startTimeSec,
                        endTimeSec = h.endTimeSec,
                        aspectRatio = state.aspectRatio,
                        outputFile = outFile
                    )
                    rendered.add(
                        GeneratedShort(
                            id = UUID.randomUUID().toString(),
                            title = h.title,
                            startTimeSec = h.startTimeSec,
                            endTimeSec = h.endTimeSec,
                            viralScore = h.score,
                            peakReason = h.peakReason,
                            outputMp4Path = outFile.absolutePath
                        )
                    )
                }

                _uiState.update {
                    it.copy(
                        stage = PipelineStage.COMPLETED,
                        statusMessage = "Created ${rendered.size} Shorts 100% offline!",
                        generatedShorts = rendered,
                        selectedTab = 1
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        stage = PipelineStage.FAILED,
                        errorMessage = err.message ?: "Offline processing failed."
                    )
                }
            }
        }
    }

    fun shareClip(short: GeneratedShort) {
        val app = getApplication<Application>()
        val file = File(short.outputMp4Path)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, short.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(Intent.createChooser(intent, "Share Short").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun saveClipToGallery(short: GeneratedShort) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val src = File(short.outputMp4Path)
                    val safeName = short.title.replace(Regex("[^A-Za-z0-9_-]"), "_").take(30)
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, "${safeName}.mp4")
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/AIShortsOffline")
                        }
                    }
                    val resolver = app.contentResolver
                    val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("MediaStore insert failed")
                    resolver.openOutputStream(destUri)?.use { out ->
                        src.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    true
                }.getOrElse { false }
            }
            _uiState.update {
                it.copy(
                    statusMessage = if (saved) "Saved '${short.title}' to Movies/AIShortsOffline" else "Failed to save to gallery."
                )
            }
        }
    }
}
