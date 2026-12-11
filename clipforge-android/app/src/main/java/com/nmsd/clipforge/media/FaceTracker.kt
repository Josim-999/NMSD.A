package com.nmsd.clipforge.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Smart reframing for vertical video, a lightweight on-device take on ClipsAI's resizer:
 * sample frames, detect faces (ML Kit), keep the crop still while the subject stays in frame
 * and glide to a new position only when they move out of the safe zone (no jittery panning).
 */
object FaceTracker {
    /** Keyframe: time (sec, relative to clip start) -> normalised horizontal centre (0..1) of the crop. */
    data class Key(val t: Double, val cx: Float)

    suspend fun track(source: File, startSec: Double, endSec: Double, cropWidthFrac: Float, stepSec: Double = 0.5): List<Key> =
        withContext(Dispatchers.Default) {
            if (cropWidthFrac >= 0.98f) return@withContext emptyList()
            val detector = FaceDetection.getClient(
                FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                    .setMinFaceSize(0.08f)
                    .build()
            )
            val r = MediaMetadataRetriever()
            val raw = mutableListOf<Pair<Double, Float?>>()
            try {
                r.setDataSource(source.absolutePath)
                var t = 0.0
                val dur = endSec - startSec
                while (t <= dur) {
                    val us = ((startSec + t) * 1_000_000).toLong()
                    val bmp: Bitmap? = runCatching {
                        r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 480)
                    }.getOrNull()
                    var cx: Float? = null
                    if (bmp != null) {
                        val faces = runCatching { detector.process(InputImage.fromBitmap(bmp, 0)).await() }.getOrDefault(emptyList())
                        // Largest face = most likely the speaker in frame.
                        val best = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                        if (best != null) cx = best.boundingBox.exactCenterX() / bmp.width
                        bmp.recycle()
                    }
                    raw += t to cx
                    t += stepSec
                }
            } finally {
                r.release(); detector.close()
            }
            smooth(raw, cropWidthFrac)
        }

    private fun smooth(raw: List<Pair<Double, Float?>>, cropW: Float): List<Key> {
        val firstFace = raw.firstNotNullOfOrNull { it.second } ?: return emptyList()
        val half = cropW / 2
        fun clamp(x: Float) = x.coerceIn(half, 1 - half)
        val keys = mutableListOf(Key(0.0, clamp(firstFace)))
        var current = clamp(firstFace)
        var pendingSince = -1.0
        for ((t, cx) in raw) {
            if (cx == null) { pendingSince = -1.0; continue }
            val target = clamp(cx)
            // Dead zone: subject may move within 22% of the crop width before we re-centre.
            if (abs(target - current) > cropW * 0.22f) {
                if (pendingSince < 0) pendingSince = t
                // require the move to persist ~0.5s (ignores momentary head turns / mis-detections)
                if (t - pendingSince >= 0.49) {
                    keys += Key(t, current)            // hold until now
                    keys += Key(t + 0.45, target)      // then glide over 0.45s
                    current = target
                    pendingSince = -1.0
                }
            } else pendingSince = -1.0
        }
        return keys
    }

    fun centerAt(keys: List<Key>, t: Double): Float {
        if (keys.isEmpty()) return 0.5f
        if (t <= keys.first().t) return keys.first().cx
        for (i in 1 until keys.size) {
            val a = keys[i - 1]; val b = keys[i]
            if (t <= b.t) {
                val f = ((t - a.t) / (b.t - a.t).coerceAtLeast(1e-3)).toFloat()
                val e = f * f * (3 - 2 * f)
                return a.cx + (b.cx - a.cx) * e
            }
        }
        return keys.last().cx
    }
}
