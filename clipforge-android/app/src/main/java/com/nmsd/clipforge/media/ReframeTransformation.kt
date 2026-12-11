package com.nmsd.clipforge.media

import android.graphics.Matrix
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation

/** Shared clock that converts the frame timestamps Media3 hands to effects into seconds from clip start. */
class ClipClock {
    @Volatile private var baseUs = Long.MIN_VALUE
    fun seconds(presentationTimeUs: Long): Double {
        if (baseUs == Long.MIN_VALUE) baseUs = if (presentationTimeUs < 1_000_000) 0 else presentationTimeUs
        return ((presentationTimeUs - baseUs).coerceAtLeast(0)) / 1_000_000.0
    }
}

/**
 * Crops the source to the target aspect ratio around a (time-varying) subject centre, and applies zoom punches.
 * Works in normalised device coordinates; changes the output size to the crop size.
 */
@UnstableApi
class ReframeTransformation(
    private val targetAspect: Float,          // width / height of the output (e.g. 9/16)
    private val keys: List<FaceTracker.Key>,
    private val punches: List<Double>,
    private val zoomEnabled: Boolean,
    private val clock: ClipClock,
) : MatrixTransformation {
    private var inAspect = 16f / 9f
    private val m = Matrix()

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        inAspect = inputWidth.toFloat() / inputHeight
        return if (inAspect > targetAspect) Size(Math.round(inputHeight * targetAspect).let { it - it % 2 }, inputHeight)
        else Size(inputWidth, Math.round(inputWidth / targetAspect).let { it - it % 2 })
    }

    override fun getMatrix(presentationTimeUs: Long): Matrix {
        val t = clock.seconds(presentationTimeUs)
        val zoom = MotionGraphicsPainter.zoomAt(t, punches, zoomEnabled)
        m.reset()
        if (inAspect > targetAspect) {
            // Horizontal crop: crop width fraction wf of the source, centred at cx.
            val wf = targetAspect / inAspect
            val cx = FaceTracker.centerAt(keys, t).coerceIn(wf / 2, 1 - wf / 2)
            val sx = 1f / wf
            val tx = (1f - 2f * cx) / wf
            m.setScale(sx * zoom, zoom)
            m.postTranslate(tx * zoom, 0f)
        } else {
            val hf = inAspect / targetAspect
            m.setScale(zoom, zoom / hf)
        }
        return m
    }
}
