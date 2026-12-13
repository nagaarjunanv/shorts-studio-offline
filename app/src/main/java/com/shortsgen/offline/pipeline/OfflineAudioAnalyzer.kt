package com.shortsgen.offline.pipeline

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.shortsgen.offline.model.EnergyBucket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * 100% offline, zero-API audio energy & speech-activity analyzer using Android MediaExtractor + MediaCodec.
 * Scans 1-second buckets for RMS loudness, dynamic spikes, and active speech vs. dead air.
 */
class OfflineAudioAnalyzer(private val context: Context) {

    suspend fun analyzeEnergyBuckets(sourceUri: Uri): Pair<Double, List<EnergyBucket>> =
        withContext(Dispatchers.Default) {
            val extractor = MediaExtractor()
            extractor.setDataSource(context, sourceUri, null)

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                extractor.release()
                error("No audio track found in selected video.")
            }

            extractor.selectTrack(audioTrackIndex)
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val totalDurationSec = (durationUs / 1_000_000.0).coerceAtLeast(1.0)
            val sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            val channels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1

            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val bucketMap = HashMap<Int, DoubleArray>() // [sumSquares, sampleCount, maxAbs]
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime
                            codec.queueInputBuffer(inIndex, 0, sampleSize, pts, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIndex >= 0) {
                    val outBuf = codec.getOutputBuffer(outIndex)
                    if (outBuf != null && bufferInfo.size > 0) {
                        val bucketSec = (bufferInfo.presentationTimeUs / 1_000_000L).toInt().coerceAtLeast(0)
                        val stats = bucketMap.getOrPut(bucketSec) { doubleArrayOf(0.0, 0.0, 0.0) }
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        var i = 0
                        while (shortBuf.hasRemaining()) {
                            val sample = shortBuf.get() / 32768.0
                            if (i % channels == 0) {
                                stats[0] += sample * sample
                                stats[1] += 1.0
                                val absVal = kotlin.math.abs(sample)
                                if (absVal > stats[2]) stats[2] = absVal
                            }
                            i++
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            codec.stop()
            codec.release()
            extractor.release()

            val maxBucket = (bucketMap.keys.maxOrNull() ?: totalDurationSec.toInt())
            val buckets = (0..maxBucket).map { sec ->
                val stats = bucketMap[sec]
                val rms = if (stats != null && stats[1] > 0.0) sqrt(stats[0] / stats[1]) else 0.0
                val peak = stats?.get(2) ?: 0.0
                EnergyBucket(
                    startSec = sec.toDouble(),
                    endSec = (sec + 1).toDouble(),
                    rmsEnergy = rms,
                    peakEnergy = peak
                )
            }
            totalDurationSec to buckets
        }
}
