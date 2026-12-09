package com.example.engine

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.ExportResult as Media3ExportResult
import com.example.domain.model.ExportAspectRatio
import com.example.domain.model.PlannedRealScene
import com.example.domain.model.RealVideoMusicMood
import com.example.domain.model.RealVideoQuality
import com.example.domain.model.StockMediaClip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Downloads matched stock video/image clips for each scene, standardizes every clip
 * to the exact user-chosen resolution & aspect ratio using Jetpack Media3 Transformer,
 * trims/sequences them to hit target scene durations, mixes optional procedural BGM,
 * and outputs a single playable MP4 saved into Device Gallery (Movies/ToonMotion Studio).
 */
@OptIn(UnstableApi::class)
object RealVideoAssemblerEngine {

    private const val TAG = "RealVideoAssembler"

    data class DownloadedSlot(
        val file: File,
        val clip: StockMediaClip,
        val trimDurationMs: Long
    )

    suspend fun assembleAndExportRealVideo(
        context: Context,
        scenes: List<PlannedRealScene>,
        quality: RealVideoQuality,
        aspectRatio: ExportAspectRatio,
        musicMood: RealVideoMusicMood,
        projectTitle: String,
        onProgress: (Float, String) -> Unit
    ): ExportResult {
        val (outW, outH) = quality.dimensionsFor(aspectRatio)
        val cacheDir = File(context.cacheDir, "stock_media").apply { mkdirs() }
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = projectTitle.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "RealStory" }
        val outFile = File(exportDir, "${safeName}_real_${System.currentTimeMillis()}.mp4")

        val slots = mutableListOf<DownloadedSlot>()
        var totalAssembledMs = 0L

        // 1. Download and fit stock clips for each planned scene cleanly
        withContext(Dispatchers.IO) {
            scenes.forEachIndexed { idx, scene ->
                coroutineContext.ensureActive()
                onProgress(
                    0.05f + 0.38f * (idx.toFloat() / scenes.size.coerceAtLeast(1)),
                    "দৃশ্য ${idx + 1}/${scenes.size} (${scene.title}) ডাউনলোড হচ্ছে..."
                )
                val orderedCandidates = buildList {
                    scene.selectedClip?.let { add(it) }
                    scene.candidates.forEach { if (it !in this) add(it) }
                }
                if (orderedCandidates.isEmpty()) return@forEachIndexed

                val localCacheList = mutableListOf<Pair<StockMediaClip, File>>()
                for (cand in orderedCandidates.take(5)) {
                    val file = StockVideoRepository.downloadClipToCache(cand, cacheDir)
                    if (file != null && isPlayableMediaFile(file, cand.isImage)) {
                        localCacheList += cand to file
                        if (localCacheList.size >= 3 && !cand.isImage) break
                    } else if (file != null) {
                        runCatching { file.delete() }
                    }
                }
                if (localCacheList.isEmpty()) return@forEachIndexed

                var remainingMs = scene.targetDurationMs.coerceAtLeast(3_000L)
                var slotRound = 0
                while (remainingMs > 1_200L && slotRound < 16) {
                    val (clip, file) = localCacheList[slotRound % localCacheList.size]
                    val sourceDurMs = if (clip.isImage) {
                        remainingMs.coerceAtMost(10_000L)
                    } else {
                        measureVideoDurationMs(file)
                            ?: (clip.durationSec * 1000L).coerceAtLeast(4_000L)
                    }
                    val clipUseMs = minOf(remainingMs, sourceDurMs.coerceAtLeast(2_500L))
                    slots += DownloadedSlot(file = file, clip = clip, trimDurationMs = clipUseMs)
                    totalAssembledMs += clipUseMs
                    remainingMs -= clipUseMs
                    slotRound++
                }
            }
        }

        if (slots.isEmpty()) {
            throw IllegalStateException("অনলাইন থেকে কোনো ব্যবহারযোগ্য ফ্রি ভিডিও ক্লিপ ডাউনলোড করা যায়নি। ইন্টারনেট সংযোগ বা দৃশ্যের বর্ণনা পরীক্ষা করুন।")
        }

        // 2. Synthesize optional background music WAV loop
        val bgmAsset = musicMood.assetId?.let { SoundLibraryCatalog.findById(it) }
        val bgmWavFile: File? = if (bgmAsset != null) {
            onProgress(0.45f, "ব্যাকগ্রাউন্ড মিউজিক প্রস্তুত হচ্ছে...")
            withContext(Dispatchers.IO) {
                runCatching {
                    val pcm = ProceduralSoundSynthesizer.synthesizeSamples(bgmAsset)
                    val scaledPcm = ShortArray(pcm.size) { i ->
                        (pcm[i].toFloat() * 0.24f).toInt().coerceIn(-32767, 32767).toShort()
                    }
                    File(cacheDir, "bgm_${musicMood.name.lowercase()}.wav").also { f ->
                        writePcm16WavFile(f, scaledPcm, ProceduralSoundSynthesizer.SAMPLE_RATE)
                    }
                }.getOrNull()
            }
        } else null

        // 3. Build Jetpack Media3 Composition & run Transformer with H.264/AAC + automatic 480p fallback
        var finalW = outW
        var finalH = outH
        onProgress(0.48f, "${slots.size}টি রিয়েল ক্লিপ একসাথে H.264 অটো-এডিট ও জোড়া লাগানো হচ্ছে (${finalW}×${finalH})...")
        try {
            runMedia3CompositionExport(
                context = context,
                slots = slots,
                bgmWavFile = bgmWavFile,
                outW = finalW,
                outH = finalH,
                outputFile = outFile,
                onProgress = onProgress
            )
        } catch (primaryErr: Exception) {
            if (primaryErr is CancellationException) throw primaryErr
            val (fbW, fbH) = RealVideoQuality.SD_480P.dimensionsFor(aspectRatio)
            Log.w(TAG, "Primary Media3 export (${finalW}x${finalH}) failed, retrying SD fallback (${fbW}x${fbH}): ${primaryErr.message}")
            onProgress(0.55f, "ডিভাইস কোডেক সামঞ্জস্যের জন্য ${fbW}×${fbH} H.264 মোডে পুনরায় চেষ্টা হচ্ছে...")
            finalW = fbW
            finalH = fbH
            runMedia3CompositionExport(
                context = context,
                slots = slots,
                bgmWavFile = bgmWavFile,
                outW = fbW,
                outH = fbH,
                outputFile = outFile,
                onProgress = onProgress
            )
        }

        onProgress(0.98f, "ডিভাইস গ্যালারিতে সেভ করা হচ্ছে...")
        val galleryUri = withContext(Dispatchers.IO) {
            VideoExportEngine.saveMp4ToDeviceGallery(context, outFile)
        }
        onProgress(1.0f, "রিয়েল ভিডিও তৈরি সম্পন্ন!")

        return ExportResult(
            localFile = outFile,
            galleryUri = galleryUri,
            width = finalW,
            height = finalH,
            fps = 24,
            durationMs = totalAssembledMs.coerceAtLeast(3_000L),
            fileSizeBytes = outFile.length()
        )
    }

    private suspend fun runMedia3CompositionExport(
        context: Context,
        slots: List<DownloadedSlot>,
        bgmWavFile: File?,
        outW: Int,
        outH: Int,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) = withContext(Dispatchers.Main) {
        if (outputFile.exists()) outputFile.delete()
        val presentation = Presentation.createForWidthAndHeight(
            outW,
            outH,
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        )
        val editedItems = slots.map { slot ->
            val uri = Uri.fromFile(slot.file)
            if (slot.clip.isImage) {
                val mediaItem = MediaItem.Builder()
                    .setUri(uri)
                    .setImageDurationMs(slot.trimDurationMs)
                    .build()
                EditedMediaItem.Builder(mediaItem)
                    .setFrameRate(24)
                    .setEffects(Effects(emptyList(), listOf(presentation)))
                    .build()
            } else {
                val mediaItem = MediaItem.Builder()
                    .setUri(uri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(0L)
                            .setEndPositionMs(slot.trimDurationMs)
                            .build()
                    )
                    .build()
                EditedMediaItem.Builder(mediaItem)
                    .setRemoveAudio(true)
                    .setEffects(Effects(emptyList(), listOf(presentation)))
                    .build()
            }
        }

        val videoSequence = EditedMediaItemSequence.Builder(editedItems).build()
        val sequences: List<EditedMediaItemSequence> = buildList {
            add(videoSequence)
            if (bgmWavFile != null && bgmWavFile.exists()) {
                val bgmItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(bgmWavFile)))
                    .setRemoveVideo(true)
                    .build()
                val bgmSeq = EditedMediaItemSequence.Builder(listOf(bgmItem))
                    .setIsLooping(true)
                    .build()
                add(bgmSeq)
            }
        }
        val composition = Composition.Builder(sequences)
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()

        suspendCancellableCoroutine<Unit> { cont ->
            val handler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var finished = false
            var transformerRef: Transformer? = null

            val pollRunnable = object : Runnable {
                override fun run() {
                    if (finished) return
                    val t = transformerRef ?: return
                    val state = t.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        val pct = 0.48f + 0.48f * (progressHolder.progress / 100f)
                        onProgress(pct.coerceIn(0.48f, 0.96f), "ভিডিও জোড়া লাগানো হচ্ছে (${progressHolder.progress}%)...")
                    }
                    if (state != Transformer.PROGRESS_STATE_NOT_STARTED && !finished) {
                        handler.postDelayed(this, 350L)
                    }
                }
            }

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: Media3ExportResult) {
                    finished = true
                    handler.removeCallbacks(pollRunnable)
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: Media3ExportResult,
                    exportException: ExportException
                ) {
                    finished = true
                    handler.removeCallbacks(pollRunnable)
                    Log.e(TAG, "Media3 Transformer failed", exportException)
                    if (cont.isActive) {
                        cont.resumeWithException(
                            IllegalStateException("ভিডিও জোড়া লাগাতে সমস্যা হয়েছে: ${exportException.localizedMessage ?: "অসমর্থিত ক্লিপ ফরম্যাট"}")
                        )
                    }
                }
            }

            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setEnableFallback(true)
                .build()

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .addListener(listener)
                .build()
            transformerRef = transformer

            cont.invokeOnCancellation {
                finished = true
                handler.removeCallbacks(pollRunnable)
                handler.post {
                    runCatching { transformer.cancel() }
                }
            }

            try {
                transformer.start(composition, outputFile.absolutePath)
                handler.postDelayed(pollRunnable, 350L)
            } catch (e: CancellationException) {
                finished = true
                handler.removeCallbacks(pollRunnable)
                throw e
            } catch (e: Exception) {
                finished = true
                handler.removeCallbacks(pollRunnable)
                if (cont.isActive) cont.resumeWithException(e)
            }
        }
    }

    private fun isPlayableMediaFile(file: File, isImage: Boolean): Boolean {
        if (!file.exists() || file.length() < 8_192L) return false
        if (isImage) {
            return try {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                opts.outWidth > 16 && opts.outHeight > 16
            } catch (_: Exception) {
                false
            }
        }
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var hasVideo = false
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    hasVideo = true
                    break
                }
            }
            hasVideo
        } catch (_: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun measureVideoDurationMs(file: File): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    internal fun writePcm16WavFile(outFile: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // AudioFormat = PCM
            putShort(1) // NumChannels = Mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // ByteRate
            putShort(2) // BlockAlign
            putShort(16) // BitsPerSample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            samples.forEach { putShort(it) }
        }.array()

        FileOutputStream(outFile).use { fos ->
            fos.write(header)
            fos.write(pcmBytes)
        }
    }
}
