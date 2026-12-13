package com.shortsgen.offline.pipeline

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.shortsgen.offline.model.AspectRatioOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OnDeviceMediaProcessor(private val context: Context) {

    @OptIn(UnstableApi::class)
    suspend fun renderVerticalClip(
        sourceUri: Uri,
        startTimeSec: Double,
        endTimeSec: Double,
        aspectRatio: AspectRatioOption,
        outputFile: File
    ): File = withContext(Dispatchers.Main) {
        if (outputFile.exists()) outputFile.delete()

        val clippingConfig = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs((startTimeSec * 1000).toLong().coerceAtLeast(0L))
            .setEndPositionMs((endTimeSec * 1000).toLong())
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(sourceUri)
            .setClippingConfiguration(clippingConfig)
            .build()

        val presentation = Presentation.createForWidthAndHeight(
            aspectRatio.width,
            aspectRatio.height,
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        )
        val effects = Effects(emptyList(), listOf<Effect>(presentation))

        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(effects)
            .build()

        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(outputFile)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                .build()

            transformer.start(editedItem, outputFile.absolutePath)
            cont.invokeOnCancellation { transformer.cancel() }
        }
    }
}
