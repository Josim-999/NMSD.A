package com.nmsd.clipforge.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Draws the motion graphics layer per frame. Two alternating bitmaps so Media3 always re-uploads a fresh texture. */
@UnstableApi
class GraphicsOverlay(private val painter: MotionGraphicsPainter, private val clock: ClipClock) : BitmapOverlay() {
    private var bitmaps: Array<Bitmap>? = null
    private var flip = 0
    private var size = Size(1080, 1920)

    override fun configure(videoSize: Size) {
        size = videoSize
        bitmaps?.forEach { it.recycle() }
        bitmaps = Array(2) { Bitmap.createBitmap(videoSize.width, videoSize.height, Bitmap.Config.ARGB_8888) }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val pair = bitmaps ?: Array(2) { Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888) }.also { bitmaps = it }
        flip = 1 - flip
        val bmp = pair[flip]
        bmp.eraseColor(Color.TRANSPARENT)
        painter.draw(Canvas(bmp), bmp.width, bmp.height, clock.seconds(presentationTimeUs))
        return bmp
    }

    override fun release() {
        super.release()
        bitmaps?.forEach { it.recycle() }
        bitmaps = null
    }
}

@UnstableApi
object ClipRenderer {

    fun outputSize(aspect: String): Pair<Int, Int> = when (aspect) {
        "1:1" -> 1080 to 1080
        "16:9" -> 1920 to 1080
        "4:5" -> 1080 to 1350
        else -> 1080 to 1920
    }

    /** Exports only the audio of a segment (m4a) – tiny upload for transcription. */
    suspend fun exportAudio(context: Context, source: File, startSec: Double, endSec: Double, out: File) {
        val item = EditedMediaItem.Builder(mediaItem(source, startSec, endSec)).setRemoveVideo(true).build()
        run(context, Composition.Builder(androidx.media3.transformer.EditedMediaItemSequence.Builder(item).build()).build(), out, null) {}
    }

    suspend fun renderClip(
        context: Context,
        source: File,
        startSec: Double,
        endSec: Double,
        aspect: String,
        faceKeys: List<FaceTracker.Key>,
        punches: List<Double>,
        zoom: Boolean,
        graphics: GraphicsSpec?,
        out: File,
        onProgress: (Float) -> Unit,
    ) {
        val (w, h) = outputSize(aspect)
        val clock = ClipClock()
        val effects = mutableListOf<Effect>(
            ReframeTransformation(w.toFloat() / h, faceKeys, punches, zoom, clock),
            Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP),
        )
        if (graphics != null) effects += OverlayEffect(listOf(GraphicsOverlay(MotionGraphicsPainter(graphics), clock)))
        val item = EditedMediaItem.Builder(mediaItem(source, startSec, endSec))
            .setEffects(Effects(emptyList(), effects))
            .build()
        val composition = Composition.Builder(androidx.media3.transformer.EditedMediaItemSequence.Builder(item).build()).build()
        run(context, composition, out, w * h, onProgress)
    }

    private fun mediaItem(source: File, startSec: Double, endSec: Double) = MediaItem.Builder()
        .setUri(android.net.Uri.fromFile(source))
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs((startSec * 1000).toLong())
                .setEndPositionMs((endSec * 1000).toLong())
                .build()
        ).build()

    private suspend fun run(context: Context, composition: Composition, out: File, pixels: Int?, onProgress: (Float) -> Unit) =
        withContext(Dispatchers.Main) {
            out.parentFile?.mkdirs(); out.delete()
            coroutineScope {
                lateinit var transformer: Transformer
                val poll = launch {
                    val holder = ProgressHolder()
                    while (true) {
                        delay(400)
                        if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                    }
                }
                try {
                    suspendCancellableCoroutine<Unit> { cont ->
                        val builder = Transformer.Builder(context)
                            .setVideoMimeType(MimeTypes.VIDEO_H264)
                            .setAudioMimeType(MimeTypes.AUDIO_AAC)
                            .addListener(object : Transformer.Listener {
                                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                    if (cont.isActive) cont.resume(Unit)
                                }
                                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                    if (cont.isActive) cont.resumeWithException(exportException)
                                }
                            })
                        if (pixels != null) {
                            // ~10 Mbps for 1080x1920: crisp text edges after platform re-encoding.
                            val bitrate = (pixels * 5L).coerceIn(4_000_000L, 12_000_000L).toInt()
                            builder.setEncoderFactory(
                                DefaultEncoderFactory.Builder(context.applicationContext)
                                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
                                    .setEnableFallback(true)
                                    .build()
                            )
                        }
                        transformer = builder.build()
                        cont.invokeOnCancellation { runCatching { transformer.cancel() } }
                        transformer.start(composition, out.absolutePath)
                    }
                } finally {
                    poll.cancel()
                }
            }
        }
}
