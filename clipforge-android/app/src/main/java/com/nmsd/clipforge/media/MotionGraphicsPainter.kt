package com.nmsd.clipforge.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import com.nmsd.clipforge.data.CaptionLine
import com.nmsd.clipforge.data.EmojiMoment
import com.nmsd.clipforge.data.Languages
import com.nmsd.clipforge.data.ProjectSettings
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Everything the painter needs for one clip. Shared by the export renderer and the in-app live preview. */
data class GraphicsSpec(
    val lines: List<CaptionLine>,
    val emojis: List<EmojiMoment>,
    val hook: String,
    val durationSec: Double,
    val settings: ProjectSettings,
    val style: CaptionStyle,
    val language: String,
)

/**
 * Draws captions + motion graphics for a given time onto a canvas of the output frame size.
 * Uses StaticLayout so Arabic/Urdu/Hebrew (RTL + shaping), Devanagari, Bengali, Tamil, Thai, CJK… all render correctly.
 */
class MotionGraphicsPainter(private val spec: GraphicsSpec) {
    private val cs = spec.style
    private val cased = spec.language !in setOf("ar", "ur", "fa", "he", "hi", "mr", "bn", "ta", "te", "gu", "pa", "th", "zh", "ja", "ko")
    private val joiner = if (Languages.isUnspaced(spec.language)) "" else " "
    private val locale = Locale.forLanguageTag(spec.language.ifBlank { "en" })
    private val typeface: Typeface = Typeface.create(cs.font, Typeface.BOLD)
    private val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val emojiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    // Layout cache: rebuilding StaticLayout every frame is the expensive part.
    private var cacheKey = ""
    private var cachedFill: StaticLayout? = null
    private var cachedStroke: StaticLayout? = null

    fun draw(canvas: Canvas, w: Int, h: Int, t: Double) {
        val s = spec.settings
        if (s.captionsEnabled) drawCaption(canvas, w, h, t)
        if (s.emojis) drawEmoji(canvas, w, h, t)
        if (s.hookTitle && spec.hook.isNotBlank()) drawHook(canvas, w, h, t)
        if (s.endCta && s.ctaText.isNotBlank()) drawCta(canvas, w, h, t)
        if (s.watermark.isNotBlank()) drawWatermark(canvas, w, h)
        if (s.progressBar) drawProgress(canvas, w, h, t)
    }

    // ---------- captions ----------
    private fun activeLine(t: Double): CaptionLine? =
        spec.lines.firstOrNull { t >= it.start - 0.02 && t < it.end + 0.15 }

    private fun drawCaption(canvas: Canvas, w: Int, h: Int, t: Double) {
        val line = activeLine(t) ?: return
        val lineIdx = spec.lines.indexOf(line)
        val active = line.words.indexOfLast { t >= it.start }.coerceAtLeast(0)
        val texts = line.words.map { if (cs.uppercase && cased) it.text.uppercase(locale) else it.text }
        val full = texts.joinToString(joiner)
        val starts = IntArray(texts.size)
        var off = 0
        texts.forEachIndexed { i, s -> starts[i] = off; off += s.length + joiner.length }

        val textSize = w * cs.sizeFrac * (if (Languages.isUnspaced(spec.language)) 0.9f else 1f)
        val width = (w * 0.86f).toInt()
        val key = "$lineIdx|$active|$w"
        if (key != cacheKey) {
            cacheKey = key
            val fillText = SpannableString(full)
            val strokeText = SpannableString(full)
            texts.forEachIndexed { i, s ->
                val a = starts[i]; val b = a + s.length
                if (b <= a) return@forEachIndexed
                val word = line.words[i]
                val color = when {
                    cs.mode == HighlightMode.KARAOKE && i <= active -> cs.highlightColor
                    cs.mode == HighlightMode.KARAOKE -> cs.textColor
                    cs.mode == HighlightMode.PILL -> cs.textColor
                    i == active && cs.mode == HighlightMode.COLOR -> cs.highlightColor
                    word.emphasis -> cs.emphasisColor
                    else -> cs.textColor
                }
                fillText.setSpan(ForegroundColorSpan(color), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (cs.wordPop && i == active) {
                    fillText.setSpan(RelativeSizeSpan(1.14f), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    strokeText.setSpan(RelativeSizeSpan(1.14f), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            fillPaint.apply {
                typeface = this@MotionGraphicsPainter.typeface; this.textSize = textSize; color = cs.textColor
                style = Paint.Style.FILL
                if (cs.shadowRadiusFrac > 0f)
                    setShadowLayer(textSize * cs.shadowRadiusFrac, 0f,
                        if (cs.glow) 0f else textSize * 0.05f, cs.shadowColor)
                else clearShadowLayer()
            }
            strokePaint.apply {
                typeface = this@MotionGraphicsPainter.typeface; this.textSize = textSize; color = cs.strokeColor
                style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND
                strokeWidth = textSize * cs.strokeFrac
            }
            cachedFill = layout(fillText, fillPaint, width)
            cachedStroke = if (cs.strokeFrac > 0f) layout(strokeText, strokePaint, width) else null
        }
        val fill = cachedFill ?: return

        val cy = h * spec.settings.captionPosition
        val top = cy - fill.height / 2f
        val left = (w - width) / 2f

        // Entry pop: scale 0.8 -> 1.06 -> 1.0 in ~180ms on each new line.
        val since = (t - line.start).coerceAtLeast(0.0)
        val pop = if (cs.wordPop || cs.mode == HighlightMode.BOX) popCurve(since, 0.18) else 1f
        val fade = min(1.0, since / 0.08).toFloat()

        canvas.save()
        canvas.scale(pop, pop, w / 2f, cy)

        if (cs.mode == HighlightMode.PILL) {
            var maxW = 0f
            for (i in 0 until fill.lineCount) maxW = maxOf(maxW, fill.getLineWidth(i))
            val padX = textSize * 0.5f; val padY = textSize * 0.25f
            rect.set(w / 2f - maxW / 2 - padX, top - padY, w / 2f + maxW / 2 + padX, top + fill.height + padY)
            shapePaint.color = cs.boxColor; shapePaint.alpha = (Color.alpha(cs.boxColor) * fade).toInt()
            canvas.drawRoundRect(rect, textSize * 0.35f, textSize * 0.35f, shapePaint)
        }
        if (cs.mode == HighlightMode.BOX && active < texts.size) {
            val a = starts[active]; val b = a + texts[active].length
            val ln = fill.getLineForOffset(a)
            val x1 = fill.getPrimaryHorizontal(a); val x2 = fill.getPrimaryHorizontal(b.coerceAtMost(full.length))
            val xl = minOf(x1, x2); val xr = if (abs(x2 - x1) < 1f) fill.getLineRight(ln) else maxOf(x1, x2)
            val pad = textSize * 0.14f
            rect.set(left + xl - pad, top + fill.getLineTop(ln) + pad * 0.3f, left + xr + pad, top + fill.getLineBottom(ln) - pad * 0.3f)
            val wordPop = popCurve(t - line.words[active].start, 0.12)
            canvas.save(); canvas.scale(wordPop, wordPop, rect.centerX(), rect.centerY())
            canvas.rotate(-2f, rect.centerX(), rect.centerY())
            shapePaint.color = cs.boxColor
            canvas.drawRoundRect(rect, textSize * 0.22f, textSize * 0.22f, shapePaint)
            canvas.restore()
        }

        canvas.translate(left, top)
        cachedStroke?.let { s -> strokePaint.alpha = (255 * fade).toInt(); s.draw(canvas) }
        fillPaint.alpha = (255 * fade).toInt()
        fill.draw(canvas)
        canvas.restore()
    }

    private fun layout(text: CharSequence, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .setLineSpacing(0f, 0.95f)
            .setMaxLines(3)
            .build()

    // ---------- hook title card ----------
    private fun drawHook(canvas: Canvas, w: Int, h: Int, t: Double) {
        val showFor = 3.2
        if (t > showFor + 0.3) return
        val inP = easeOutBack((t / 0.35).coerceIn(0.0, 1.0))
        val outP = if (t > showFor) ((t - showFor) / 0.3).coerceIn(0.0, 1.0) else 0.0
        val text = if (cased) spec.hook.uppercase(locale) else spec.hook
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            textSize = w * 0.062f
            color = if (isLight(cs.accent)) Color.BLACK else Color.WHITE
        }
        val lay = layout(text, tp, (w * 0.78f).toInt())
        var maxW = 0f
        for (i in 0 until lay.lineCount) maxW = maxOf(maxW, lay.getLineWidth(i))
        val padX = tp.textSize * 0.6f; val padY = tp.textSize * 0.4f
        val cy = h * 0.17f + ((1 - inP) * -h * 0.12f).toFloat()
        canvas.save()
        canvas.rotate(-3f, w / 2f, cy)
        val alpha = ((1 - outP) * 255).toInt()
        rect.set(w / 2f - maxW / 2 - padX, cy - lay.height / 2f - padY, w / 2f + maxW / 2 + padX, cy + lay.height / 2f + padY)
        // drop shadow card
        shapePaint.shader = null
        shapePaint.color = Color.argb((alpha * 0.45f).toInt(), 0, 0, 0)
        canvas.drawRoundRect(RectF(rect).apply { offset(10f, 14f) }, 28f, 28f, shapePaint)
        shapePaint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
            cs.accent, shade(cs.accent, 0.75f), Shader.TileMode.CLAMP)
        shapePaint.alpha = alpha
        canvas.drawRoundRect(rect, 28f, 28f, shapePaint)
        shapePaint.shader = null
        tp.alpha = alpha
        canvas.translate(w / 2f - lay.width / 2f, cy - lay.height / 2f)
        lay.draw(canvas)
        canvas.restore()
    }

    // ---------- emoji pops ----------
    private fun drawEmoji(canvas: Canvas, w: Int, h: Int, t: Double) {
        val m = spec.emojis.lastOrNull { t >= it.time && t < it.time + 1.3 } ?: return
        val p = t - m.time
        val scale = popCurve(p, 0.25) * 1.0f
        val alpha = if (p > 1.0) ((1.3 - p) / 0.3).coerceIn(0.0, 1.0) else 1.0
        val bob = sin(p * PI * 2).toFloat() * w * 0.008f
        emojiPaint.textSize = w * 0.13f
        emojiPaint.textAlign = Paint.Align.CENTER
        emojiPaint.alpha = (alpha * 255).toInt()
        val idx = spec.emojis.indexOf(m)
        val x = if (idx % 2 == 0) w * 0.78f else w * 0.22f
        val y = h * spec.settings.captionPosition - w * 0.17f + bob
        canvas.save()
        canvas.scale(scale, scale, x, y)
        canvas.rotate(if (idx % 2 == 0) 12f else -12f, x, y)
        canvas.drawText(m.emoji, x, y, emojiPaint)
        canvas.restore()
    }

    // ---------- end call-to-action ----------
    private fun drawCta(canvas: Canvas, w: Int, h: Int, t: Double) {
        val startAt = spec.durationSec - 2.8
        if (t < startAt || spec.durationSec < 8) return
        val p = t - startAt
        val inP = easeOutBack((p / 0.35).coerceIn(0.0, 1.0)).toFloat()
        val pulse = 1f + 0.04f * sin(p * PI * 3).toFloat()
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD); textSize = w * 0.05f; color = Color.WHITE
        }
        val label = "▶  " + spec.settings.ctaText
        val tw = tp.measureText(label)
        val cx = w / 2f; val cy = h * 0.86f
        canvas.save()
        canvas.scale(inP * pulse, inP * pulse, cx, cy)
        rect.set(cx - tw / 2 - tp.textSize * 0.8f, cy - tp.textSize * 1.0f, cx + tw / 2 + tp.textSize * 0.8f, cy + tp.textSize * 0.65f)
        shapePaint.color = Color.parseColor("#FF0033")
        canvas.drawRoundRect(rect, rect.height() / 2, rect.height() / 2, shapePaint)
        tp.textAlign = Paint.Align.CENTER
        canvas.drawText(label, cx, cy, tp)
        canvas.restore()
    }

    private fun drawWatermark(canvas: Canvas, w: Int, h: Int) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); textSize = w * 0.034f
            color = Color.argb(170, 255, 255, 255); setShadowLayer(6f, 0f, 2f, Color.argb(160, 0, 0, 0))
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(spec.settings.watermark, w * 0.95f, h * 0.06f, tp)
    }

    private fun drawProgress(canvas: Canvas, w: Int, h: Int, t: Double) {
        val frac = (t / spec.durationSec).coerceIn(0.0, 1.0).toFloat()
        val bh = h * 0.0065f
        shapePaint.shader = null
        shapePaint.color = Color.argb(70, 255, 255, 255)
        canvas.drawRect(0f, h - bh, w.toFloat(), h.toFloat(), shapePaint)
        shapePaint.shader = LinearGradient(0f, 0f, w * frac + 1, 0f, shade(cs.accent, 0.8f), cs.accent, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h - bh, w * frac, h.toFloat(), shapePaint)
        shapePaint.shader = null
    }

    // ---------- helpers ----------
    private fun popCurve(sec: Double, dur: Double): Float {
        if (sec >= dur * 2.5) return 1f
        val x = (sec / dur).coerceAtLeast(0.0)
        return if (x < 1) (0.8 + 0.26 * easeOut(x)).toFloat() else (1.06 - 0.06 * min(1.0, (x - 1) / 1.5)).toFloat()
    }
    private fun easeOut(x: Double) = 1 - (1 - x) * (1 - x)
    private fun easeOutBack(x: Double): Double { val c1 = 1.70158; val c3 = c1 + 1; return 1 + c3 * Math.pow(x - 1, 3.0) + c1 * Math.pow(x - 1, 2.0) }
    private fun isLight(c: Int) = (Color.red(c) * 0.299 + Color.green(c) * 0.587 + Color.blue(c) * 0.114) > 160
    private fun shade(c: Int, f: Float) = Color.rgb((Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())

    companion object {
        /** Zoom punch curve used by the reframe transform (subtle push-ins every ~3s + punches on emphasis words). */
        fun zoomAt(t: Double, punches: List<Double>, enabled: Boolean): Float {
            if (!enabled) return 1f
            val block = (t / 3.0).toInt()
            val within = (t % 3.0) / 3.0
            val ease = within * within * (3 - 2 * within)
            val base = if (block % 2 == 0) 1.0 + 0.035 * ease else 1.035 - 0.035 * ease
            var punch = 0.0
            for (p in punches) if (t >= p && t - p < 1.2) punch = maxOf(punch, 0.07 * exp(-(t - p) / 0.28))
            return (base + punch).toFloat()
        }
    }
}
