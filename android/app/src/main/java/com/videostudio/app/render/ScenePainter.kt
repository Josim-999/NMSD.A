package com.videostudio.app.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import com.videostudio.app.ai.Logo
import com.videostudio.app.data.Scene
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Draws one frame of the video on a 1080x1920 canvas. */
class ScenePainter(
    context: Context,
    private val scenes: List<Scene>,
    private val timeline: Timeline,
    palette: Palette,
    private val seriesName: String,
    /** Stock photo or video clip per photo scene, loaded only while its scene is on screen. */
    private val media: Map<Int, SceneMedia.Lazy>,
    /** Brand logos by scene index: the logo scene's subject, or a badge on any scene naming a brand. */
    private val logos: Map<Int, Logo> = emptyMap(),
    /** This video's style (captions, transition, background). */
    private val look: Look = Look(0, 0, 0),
    /** Times (s) of the emphasis words: zoom punch and coloured caption. */
    private val emphasisTimes: List<Double> = emptyList(),
    /** Animated versions of the emoji in this video (Noto, Lottie), by emoji. */
    animated: Map<String, com.airbnb.lottie.LottieComposition> = emptyMap(),
    /** Subject cut-outs of photo scenes, by scene index: the text goes behind the subject. */
    private val cutouts: Map<Int, Cutout> = emptyMap(),
    /** Animate graphics at 12 fps inside the video (handmade, documentary feel). */
    stutter12: Boolean = false,
    /** Which motion techniques each scene uses; made from the scenes when not given. */
    motionPlan: MotionPlan? = null,
    /** 3D split screen: pictures and motion graphics on top, a 3D animation for each scene below. */
    private val split3d: Boolean = false,
    /** 3.22: real 3D-rendered animation clips for the bottom half (by scene), found and checked before rendering. */
    private val stage: Map<Int, SceneMedia.Lazy> = emptyMap(),
    /** 3.24: material, camera, stage and entrance of each scene's 3D (planned with the look history). */
    stageLooks: List<StageLook>? = null,
    /** 3.27: the logos of every other company or tool a scene names (shown as a row under the main badge). */
    private val extraLogos: Map<Int, List<Logo>> = emptyMap(),
    /** 3.31: a funny skit (Fun Video Studio): its header banner and cast; null for an explainer. */
    private val skit: Skit? = null,
) {
    /** 3.31: what a funny skit needs on screen: the white header banner and the characters. */
    class Skit(val header: String, val cast: List<com.videostudio.app.ai.FunSkit.Character>, val stick: Boolean = false)

    private val looks: List<StageLook> = stageLooks ?: StageLooks.plan(scenes, scenes.joinToString { it.say }.hashCode().toLong())
    private val scene3d = Scene3D()
    /** Captions sit on the seam between the two halves in the split screen (3.20), lower down otherwise. */
    private val captionY = if (skit != null) FUN_CAPTION_Y else if (split3d) SPLIT_CAPTION_Y else CAPTION_Y
    /** 3.32: a funny skit is one full-screen 2D cartoon scene (no picture half, no 3D half). */
    private val toon: Toon2D? = skit?.let { Toon2D(scenes, timeline, it.cast, it.stick) }
    /**
     * The 3D shot of every scene: relevant to its words, logo and numbers (3.20), not used yet in the video (3.21);
     * the same plan the pipeline used to find real 3D clips (3.22).
     */
    private val shots: IntArray = Scene3D.planShots(scenes) { logos[it] != null }
    private val motion: MotionPlan = motionPlan ?: MotionPlan(scenes.joinToString { it.say }.hashCode(), scenes.map { it.type.lowercase(Locale.ROOT) }, look)
    /** The scene being drawn and its local time (for text entrances). */
    private var curScene = -1
    private var curLt = 0.0
    private val stutter = stutter12 || look.paper
    private val world: WorldMap? by lazy { WorldMap.load(context.applicationContext) }
    private val appContext = context.applicationContext
    private val animoji: Map<String, Animoji> = animated.mapValues { Animoji(it.value) }
    private val basePalette = palette
    /** The colours in use right now: in the glass look they switch between light and dark per scene. */
    private var palette: Palette = when {
        look.glass -> Palettes.GLASS_LIGHT
        look.paper -> Palettes.PAPER
        look.background == 11 -> Palettes.GLASS_LIGHT
        look.light -> Palettes.PAPER
        else -> palette
    }

    /** Glass look: problems, myths, questions and data scenes go dark; the rest stay light. */
    private fun darkScene(index: Int) = look.glass &&
        scenes.getOrNull(index)?.type?.lowercase(Locale.ROOT) in setOf("compare", "question", "chart", "timeline", "logo", "quote")

    private fun paletteFor(index: Int): Palette = when {
        look.paper -> Palettes.PAPER
        look.background == 11 -> Palettes.GLASS_LIGHT
        look.light -> Palettes.PAPER
        !look.glass -> basePalette
        darkScene(index) -> Palettes.GLASS_DARK
        else -> Palettes.GLASS_LIGHT
    }
    /** The time of the frame being drawn, for animated emoji. */
    private var now = 0.0

    private val black: Typeface = runCatching { Typeface.createFromAsset(context.assets, "fonts/Inter-Black.otf") }
        .getOrElse { Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    /** Headline and caption lettering: a different free (OFL) display font for each caption style. */
    private val display: Typeface = runCatching {
        Typeface.createFromAsset(context.assets, "fonts/" + if (look.paper) "PermanentMarker-Regular.ttf" else DISPLAY_FONTS[look.captions % DISPLAY_FONTS.size])
    }.getOrElse { black }
    private val bold: Typeface = runCatching { Typeface.createFromAsset(context.assets, "fonts/Inter-ExtraBold.otf") }
        .getOrElse { Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val emojiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bgPaint = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, H, palette.bgTop, palette.bgBottom, Shader.TileMode.CLAMP)
    }
    private val blob1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 620f, withAlpha(palette.accent2, 70), 0, Shader.TileMode.CLAMP)
    }
    private val blob2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 560f, withAlpha(palette.accent, 55), 0, Shader.TileMode.CLAMP)
    }
    private val layouts = HashMap<String, StaticLayout>()

    // Finishing layers drawn over every frame: soft vignette and fine film grain (hides gradient
    // banding after the platforms re-encode and gives flat colour a filmic texture).
    private val vignette = Paint().apply {
        shader = RadialGradient(W / 2, H * 0.45f, H * 0.72f, intArrayOf(0, 0, Color.argb(120, 0, 0, 0)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    }
    private val grainBitmap: Bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
        val rnd = java.util.Random(7)
        val px = IntArray(256 * 256) { val v = rnd.nextInt(256); Color.argb(rnd.nextInt(22), v, v, v) }
        setPixels(px, 0, 256, 0, 0, 256, 256)
    }
    private val grainPaint = Paint().apply {
        shader = android.graphics.BitmapShader(grainBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    private val grainShift = android.graphics.Matrix()
    private var finishBitmap: Bitmap? = null
    private var grainOnlyBitmap: Bitmap? = null
    private fun finish(grainOnly: Boolean = false): Bitmap {
        (if (grainOnly) grainOnlyBitmap else finishBitmap)?.let { return it }
        val b = Bitmap.createBitmap((W + FINISH_PAD).toInt(), (H + FINISH_PAD).toInt(), Bitmap.Config.ARGB_8888)
        val fc = Canvas(b)
        if (!grainOnly) {
            fc.translate(FINISH_PAD / 2, FINISH_PAD / 2)
            fc.drawRect(-FINISH_PAD, -FINISH_PAD, W + FINISH_PAD, H + FINISH_PAD, vignette)
            fc.setMatrix(null)
        }
        fc.drawRect(0f, 0f, W + FINISH_PAD, H + FINISH_PAD, grainPaint)
        if (grainOnly) grainOnlyBitmap = b else finishBitmap = b
        return b
    }
    private val scrim = Paint()
    private val rect = RectF()
    private val path = Path()
    private val zoneMid = (ZONE_TOP + ZONE_BOTTOM) / 2f
    private val zoneW = W - 2 * SIDE
    private val numberRe = Regex("^([^0-9]*)([0-9][0-9,]*\\.?[0-9]*)(.*)$")

    private fun clamp(x: Double) = x.coerceIn(0.0, 1.0)
    private fun outCubic(x: Double) = 1 - (1 - clamp(x)).pow(3)
    private fun outBack(x: Double): Double {
        val c = clamp(x) - 1
        return 1 + 2.70158 * c * c * c + 1.70158 * c * c
    }

    /** Damped spring from 0 to 1: overshoots a little and settles, like real objects. */
    private fun spring(x: Double): Double {
        val t = x.coerceAtLeast(0.0)
        if (t >= 1.6) return 1.0
        return 1 - kotlin.math.exp(-6.5 * t) * cos(11.0 * t)
    }

    private fun withAlpha(color: Int, a: Int) = Color.argb(a.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    /** Upper-case Latin text; leave scripts without case (Bangla, Hindi, Arabic...) alone. */
    private fun upper(s: String): String = if (s.any { it.code > 767 }) s else s.uppercase(Locale.getDefault())

    /** A text block that fits [maxWidth] x [maxHeight], shrinking the font until it does. */
    private fun block(
        key: String,
        text: CharSequence,
        face: Typeface,
        startSize: Float,
        maxWidth: Float,
        maxHeight: Float,
        color: Int = palette.text,
    ): StaticLayout {
        val cacheKey = "$key|$text|$startSize|$maxWidth|$maxHeight|$color"
        layouts[cacheKey]?.let { return it }
        var size = startSize
        var layout: StaticLayout
        while (true) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = face
                textSize = size
                this.color = readable(color)
                // Soft drop shadow: text stays readable over photos, video and bright colours.
                if (luminance(readable(color)) < 0.4) setShadowLayer(size * 0.10f, 0f, size * 0.03f, Color.argb(110, 255, 255, 255))
                else setShadowLayer(size * 0.12f, 0f, size * 0.05f, Color.argb(150, 0, 0, 0))
            }
            layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 0.98f)
                .setIncludePad(false)
                .build()
            val widest = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: 0f
            // A line that breaks inside a word means the font is too big.
            val cleanBreaks = (0 until layout.lineCount).all {
                val end = layout.getLineEnd(it)
                !(end < text.length && end > 0 && !text[end - 1].isWhitespace() && !text[end].isWhitespace())
            }
            if ((layout.height > maxHeight || widest > maxWidth || !cleanBreaks) && size >= 26f) size *= 0.92f else break
        }
        layouts[cacheKey] = layout
        return layout
    }

    /** How bright the screen behind the text is (0 black .. 1 white). */
    private fun backgroundLuminance(): Double = when {
        look.kinetic -> 0.01
        look.paper -> 0.85
        else -> (luminance(palette.bgTop) + luminance(palette.bgBottom)) / 2
    }

    /** [color] if it reads well on this background, else white or near-black (never dark grey on dark red again). */
    private fun readable(color: Int): Int {
        val bg = when {
            look.kinetic -> relLum(Color.rgb(9, 9, 14))
            look.paper -> relLum(Color.rgb(244, 237, 222))
            else -> (relLum(palette.bgTop) + relLum(palette.bgBottom)) / 2
        }
        val fg = relLum(color)
        // WCAG contrast; 4.5:1 is the standard for readable text.
        val ratio = (maxOf(fg, bg) + 0.05) / (minOf(fg, bg) + 0.05)
        if (ratio >= 4.5) return color
        return if (bg < 0.18) Color.WHITE else Color.rgb(20, 20, 28)
    }

    /** WCAG relative luminance (gamma-correct). */
    private fun relLum(c: Int): Double {
        fun ch(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch(Color.red(c)) + 0.7152 * ch(Color.green(c)) + 0.0722 * ch(Color.blue(c))
    }

    /** Draws [layout] with each line centred on [cx], the block centred on [cy]. */
    private fun drawBlock(c: Canvas, layout: StaticLayout, cx: Float, cy: Float, alpha: Float = 1f, scale: Float = 1f) {
        if (alpha <= 0.01f) return
        c.save()
        c.translate(cx, cy)
        c.scale(scale, scale)
        val h = layout.height.toFloat()
        val faded = alpha < 0.99f
        if (faded) c.saveLayerAlpha(-W, -h / 2 - 40, W, h / 2 + 40, (alpha * 255).toInt())
        val ent = if (curScene <= 0) 0 else motion.entrance.getOrElse(curScene) { 0 }
        for (i in 0 until layout.lineCount) {
            val lw = layout.getLineWidth(i)
            val ep = if (ent == 0) 1f else clamp((curLt - 0.04 - i * 0.07) / ENTRANCE_DUR).toFloat()
            if (ent != 0 && ep <= 0f && ent != 8) continue
            c.save()
            if (ent != 0 && ep < 1f) {
                val lineMidY = (layout.getLineTop(i) + layout.getLineBottom(i)) / 2f - h / 2f
                if (!entranceTransform(c, ent, ep, lw, lineMidY, (layout.getLineBottom(i) - layout.getLineTop(i)).toFloat())) { c.restore(); continue }
            }
            c.translate(-lw / 2 - layout.getLineLeft(i), -h / 2)
            // Clip to this line only: neighbouring lines must not bleed in. Extra room above the
            // first and below the last line keeps shadows and descenders whole.
            val last = layout.lineCount - 1
            c.clipRect(
                layout.getLineLeft(i) - 40, layout.getLineTop(i) - if (i == 0) 40f else 0f,
                layout.getLineRight(i) + 40, layout.getLineBottom(i) + if (i == last) 40f else 0f
            )
            layout.draw(c)
            c.restore()
        }
        if (faded) c.restore()
        c.restore()
    }

    private fun highlighted(text: String, word: String, base: Int, hi: Int): CharSequence {
        val s = SpannableString(text)
        s.setSpan(ForegroundColorSpan(base), 0, text.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        if (word.isNotBlank()) {
            var at = text.indexOf(word, 0, ignoreCase = true)
            while (at >= 0) {
                s.setSpan(ForegroundColorSpan(hi), at, at + word.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
                at = text.indexOf(word, at + word.length, ignoreCase = true)
            }
        }
        return s
    }

    private fun emoji(c: Canvas, e: String, cx: Float, cy: Float, size: Float, alpha: Float = 1f) {
        if (e.isBlank()) return
        animoji[e.trim()]?.let { it.draw(c, cx, cy, size * 1.15f, now, alpha); return }
        emojiPaint.textSize = size
        emojiPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        val fm = emojiPaint.fontMetrics
        c.drawText(e, cx, cy - (fm.ascent + fm.descent) / 2, emojiPaint)
    }

    private fun card(c: Canvas, l: Float, t: Float, r: Float, b: Float, color: Int, radius: Float = 44f) {
        // Neutral cards become frosted glass in the glass look.
        if (look.paper && (color and 0xFFFFFF) == (palette.card and 0xFFFFFF)) {
            sketchCard(c, l, t, r, b, Color.alpha(color) / Color.alpha(palette.card).coerceAtLeast(1).toFloat())
            return
        }
        if (look.glass && (color and 0xFFFFFF) == (palette.card and 0xFFFFFF)) {
            glassCard(c, l, t, r, b, radius, Color.alpha(color) / Color.alpha(palette.card).coerceAtLeast(1).toFloat())
            return
        }
        fill.shader = null
        fill.color = color
        rect.set(l, t, r, b)
        c.drawRoundRect(rect, radius, radius, fill)
    }

    var profiling = false
    val prof = HashMap<String, Long>()
    private var pt0 = 0L
    fun draw(c: Canvas, t: Double, captions: Boolean = true) {
        now = t
        if (toon != null) { drawSkit(c, t, captions); return }
        if (profiling) pt0 = System.nanoTime()
        background(c, t)
        if (profiling) { val nt = System.nanoTime(); prof["background"] = (prof["background"] ?: 0L) + nt - pt0; pt0 = nt }
        val span = timeline.sceneAt(t)
        manageMedia(span.index, t - span.start)
        val lt = t - span.start
        motifLayer(c, t)
        if (profiling) { val nt = System.nanoTime(); prof["motif"] = (prof["motif"] ?: 0L) + nt - pt0; pt0 = nt }
        hookBackdrop(c, t)
        if (profiling) { val nt = System.nanoTime(); prof["hookBackdrop"] = (prof["hookBackdrop"] ?: 0L) + nt - pt0; pt0 = nt }
        // Impact shake in the opening (and on early punch words).
        val (sx, sy) = shake(t)
        c.save()
        c.translate(sx, sy)
        emphasisTransform(c, t)
        if (t in GLITCH_A || (timeline.spans.size > 1 && t - timeline.spans[1].start in GLITCH_CUT)) glitch(c, span.index, lt, span.end - span.start, t)
        if (span.index > 0 && lt < TRANSITION) {
            val k = outCubic(lt / TRANSITION).toFloat()
            val prev = timeline.spans[span.index - 1]
            val pt = t - prev.start
            val pd = prev.end - prev.start
            val cd = span.end - span.start
            when (motion.transition.getOrElse(span.index) { look.transition }) {
                in 4..20 -> moreTransitions(c, motion.transition[span.index], k, prev.index, pt, pd, span.index, lt, cd, t)
                1 -> { // slide-up: the new scene pushes the old one up
                    drawScene(c, prev.index, pt, pd, t, alpha = 1f - 0.6f * k, scale = 1f, dy = -H * 0.45f * k)
                    drawScene(c, span.index, lt, cd, t, alpha = 1f, scale = 1f, dy = H * 0.45f * (1 - k))
                }
                2 -> { // whip-pan: fast sideways move with a motion-blur ghost
                    drawScene(c, prev.index, pt, pd, t, alpha = 1f - k, scale = 1f, dx = -W * 0.7f * k)
                    drawScene(c, span.index, lt, cd, t, alpha = 0.35f * (1 - k), scale = 1f, dx = W * 0.7f * (1 - k) + 60f)
                    drawScene(c, span.index, lt, cd, t, alpha = k, scale = 1f, dx = W * 0.7f * (1 - k))
                }
                3 -> { // iris: the new scene opens in a growing circle
                    drawScene(c, prev.index, pt, pd, t, alpha = 1f, scale = 1f + 0.05f * k)
                    c.save()
                    path.reset()
                    path.addCircle(W / 2, H * 0.42f, 40f + k * H * 0.75f, Path.Direction.CW)
                    c.clipPath(path)
                    background(c, t)
                    drawScene(c, span.index, lt, cd, t, alpha = 1f, scale = 1.06f - 0.06f * k)
                    c.restore()
                }
                else -> { // 3D push-blur: the camera flies through the old scene into the new one, with motion-blur trails
                    for (g in 2 downTo 0) {
                        val ga = if (g == 0) 1f else 0.28f / g
                        drawScene(c, prev.index, pt, pd, t, alpha = (1f - k) * ga, scale = 1f + 0.65f * k * (1 + 0.12f * g))
                    }
                    for (g in 2 downTo 0) {
                        val ga = if (g == 0) 1f else 0.25f / g
                        drawScene(c, span.index, lt, cd, t, alpha = k * ga, scale = (0.55f + 0.45f * k) * (1 - 0.06f * g * (1 - k)))
                    }
                }
            }
        } else {
            drawScene(c, span.index, lt, span.end - span.start, t, alpha = 1f, scale = 1f)
        }
        // Seamless loop: the last moments fade into the very first frame, so a replay feels continuous.
        val loopK = clamp((t - (timeline.duration - LOOP)) / LOOP).toFloat()
        if (loopK > 0f && scenes.isNotEmpty()) {
            c.saveLayerAlpha(0f, 0f, W, H, (outCubic(loopK.toDouble()) * 255).toInt())
            background(c, 0.0)
            hookBackdrop(c, 0.0)
            drawScene(c, 0, 0.0, timeline.spans[0].end - timeline.spans[0].start, 0.0, alpha = 1f, scale = 1f)
            c.restore()
        }
        c.restore()
        if (profiling) { val nt = System.nanoTime(); prof["scenes"] = (prof["scenes"] ?: 0L) + nt - pt0; pt0 = nt }
        emphasisOverlay(c, t)
        hookOverlay(c, t)
        palette = paletteFor(span.index)
        chrome(c, t, span.index)
        if (skit != null) {
            if (scenes[span.index].cut && lt < MOMENTS_CARD) momentsLater(c, lt)
            headerBanner(c, t)
        }
        if (profiling) { val nt = System.nanoTime(); prof["overlays+chrome"] = (prof["overlays+chrome"] ?: 0L) + nt - pt0; pt0 = nt }
        if (!look.paper && !look.light && (!look.glass || darkScene(span.index))) {
            // Vignette and grain baked into one picture; a small jitter keeps the grain alive.
            val f = finish()
            c.drawBitmap(f, -((t * 97) % FINISH_PAD).toFloat(), -((t * 61) % FINISH_PAD).toFloat(), null)
        } else {
            c.drawBitmap(finish(grainOnly = true), -((t * 97) % FINISH_PAD).toFloat(), -((t * 61) % FINISH_PAD).toFloat(), null)
        }
        if (profiling) { val nt = System.nanoTime(); prof["vignette"] = (prof["vignette"] ?: 0L) + nt - pt0; pt0 = nt }
        if (profiling) { val nt = System.nanoTime(); prof["grain"] = (prof["grain"] ?: 0L) + nt - pt0; pt0 = nt }
        val kineticNow = look.kinetic && scenes[span.index].type.lowercase(Locale.ROOT) in KINETIC_TYPES
        val cardNow = skit != null && scenes[span.index].cut && lt < MOMENTS_CARD
        if (captions && loopK < 0.5f && !kineticNow && !cardNow) {
            when {
                look.glass -> glassCaptions(c, t)
                look.paper -> markerCaptions(c, t)
                else -> captions(c, t)
            }
        }
    }

    /**
     * 3.32 (Fun Video Studio): the whole frame is the 2D cartoon (place, characters, camera, marks); on top only the
     * white header banner, the "Moments later..." card and the word captions, like the reference reels.
     */
    private fun drawSkit(c: Canvas, t: Double, captions: Boolean) {
        val span = timeline.sceneAt(t)
        val lt = t - span.start
        toon!!.draw(c, t)
        val card = scenes[span.index].cut && lt < MOMENTS_CARD
        if (card) momentsLater(c, lt)
        headerBanner(c, t)
        if (captions && !card) captions(c, t)
    }

    /** Zoom punch on emphasis words: a quick push-in that eases back. */
    private fun emphasisPunch(t: Double): Float {
        var k = 0.0
        for (e in emphasisTimes) {
            val x = t - e
            if (x < 0 || x > 0.6) continue
            k = max(k, if (x < 0.07) x / 0.07 else kotlin.math.exp(-(x - 0.07) * 7))
        }
        return (1 + 0.065 * k).toFloat()
    }

    /** "Cut-in" every 2 s inside long scenes: the frame steps between wide and close, like an editor's cut. */
    private fun cutIn(lt: Double, dur: Double): Float {
        if (dur < 2.6) return 1f
        val seg = (lt / 2.0).toInt()
        val level = { n: Int -> if (n % 2 == 1) 1.075f else 1f }
        if (seg == 0) return 1f
        val e = outCubic((lt - seg * 2.0) / 0.12).toFloat()
        return level(seg - 1) + (level(seg) - level(seg - 1)) * e
    }

    /** One scene, with a slow push-in "camera" over its whole length. */
    private fun drawScene(
        c: Canvas, index: Int, ltIn: Double, durRaw: Double, t: Double,
        alpha: Float, scale: Float, dy: Float = 0f, dx: Float = 0f,
    ) {
        if (alpha <= 0.01f) return
        // 12 fps "stutter": graphics move in deliberate steps while the camera and captions stay smooth.
        val lt = if (stutter) kotlin.math.floor(ltIn * 12) / 12 else ltIn
        val scene = scenes[index]
        val dur = durRaw.coerceAtLeast(0.3)
        val savedPalette = palette
        palette = paletteFor(index)
        val drift = (1f + 0.035f * clamp(lt / dur).toFloat()) * emphasisPunch(t) *
            (if (scene.type == "logo") 1f else cutIn(lt, dur))
        // An offscreen layer only when the scene is fading (it is the costliest thing on a frame).
        if (alpha >= 0.995f) c.save() else c.saveLayerAlpha(0f, 0f, W, H, (alpha * 255).toInt())
        c.translate(dx, dy)
        if (split3d) {
            // 3.20: exact halves. Top half: the scene itself at full size and full width (pictures, text, motion
            // graphics); its content zone (850 px) is centred in the 960 px half, so nothing is shrunk.
            c.save()
            c.clipRect(SPLIT_INFO)
            c.translate(0f, SPLIT_INFO.centerY() - zoneMid)
        }
        c.scale(scale * drift, scale * drift, W / 2, H * 0.42f)
        cameraMove(c, motion.camera.getOrElse(index) { 0 }, lt, dur)
        val savedScene = curScene; val savedLt = curLt
        curScene = index; curLt = lt
        val type = scene.type.lowercase(Locale.ROOT)
        if ((index > 0 || type == "hook") && wantsBackdrop(type)) backdrop(c, index, lt, dur)
        if (look.kinetic && type in KINETIC_TYPES) kineticScene(c, index, lt)
        else when (type) {
            "tier" -> tier(c, scene, lt, dur)
            "document" -> document(c, scene, lt)
            "map" -> mapScene(c, scene, lt)
            "hook" -> hook(c, scene, lt)
            "stat" -> stat(c, scene, lt)
            "list" -> list(c, scene, lt, dur, numbered = false)
            "steps" -> list(c, scene, lt, dur, numbered = true)
            "compare" -> compare(c, scene, lt, dur)
            "emoji" -> emojiScene(c, scene, lt)
            "question" -> question(c, scene, lt)
            "photo" -> photo(c, scene, index, lt, dur)
            "logo" -> logoScene(c, scene, index, lt)
            "chart" -> chart(c, scene, lt, dur)
            "timeline" -> timelineScene(c, scene, lt, dur)
            "quote" -> quote(c, scene, index, lt)
            "outro" -> outro(c, scene, lt)
            "skit" -> skitTop(c, scene, index, lt, dur)
            "laugh" -> laughTop(c, scene, index, lt, dur)
            else -> statement(c, scene, lt)
        }
        badge(c, scene, index, lt)
        sceneOverlay(c, motion.overlay.getOrElse(index) { 0 }, lt, dur)
        if (split3d) {
            c.restore()
            split3dPanel(c, index, lt, dur)
        }
        curScene = savedScene; curLt = savedLt
        c.restore()
        palette = savedPalette
    }

    /** Keeps only the clips of the scene on screen (and the one leaving) in memory. */
    private fun manageMedia(index: Int, lt: Double) {
        val keep = if (index > 0 && lt < TRANSITION + 0.05) setOf(index, index - 1) else setOf(index)
        for ((i, m) in media) if (i !in keep) m.release(this)
        for ((i, m) in stage) if (i !in keep) m.release(this)
    }

    /** Frees every clip; call when rendering is finished. */
    fun release() {
        media.values.forEach { it.release(this) }
        stage.values.forEach { it.release(this) }
        logoBitmaps.values.forEach { it?.recycle() }
        grainBitmap.recycle()
        bgLow?.recycle(); bgLow = null
        finishBitmap?.recycle(); finishBitmap = null
        grainOnlyBitmap?.recycle(); grainOnlyBitmap = null
    }

    // Smooth backgrounds (gradients, light blobs) are drawn at half size and scaled up: 4x fewer pixels,
    // no visible difference under the grain. The grid and paper looks have fine lines, so stay full size.
    private val lowResBackground = !look.paper && look.background !in setOf(1, 6, 7, 8, 12, 13)
    private var bgLow: Bitmap? = null
    private var bgLowCanvas: Canvas? = null
    private var bgLowT = Double.NaN
    private var bgLowPalette: Any? = null
    private val bgLowPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bgLowDst = RectF(0f, 0f, W, H)

    private fun background(c: Canvas, t: Double) {
        if (!lowResBackground) { backgroundFull(c, t); return }
        val bmp = bgLow ?: Bitmap.createBitmap((W / 2).toInt(), (H / 2).toInt(), Bitmap.Config.ARGB_8888).also { bgLow = it; bgLowCanvas = Canvas(it) }
        if (t != bgLowT || bgLowPalette !== palette) {
            val lc = bgLowCanvas!!
            lc.save(); lc.scale(0.5f, 0.5f); backgroundFull(lc, t); lc.restore()
            bgLowT = t; bgLowPalette = palette
        }
        c.drawBitmap(bmp, null, bgLowDst, bgLowPaint)
    }

    private fun backgroundFull(c: Canvas, t: Double) {
        if (look.background >= 6) { styleBackground(c, t); return }
        if (look.glass) { glassBackground(c, t); return }
        if (look.paper) { paperBackground(c, t); return }
        if (look.kinetic) { kineticBackground(c, t); return }
        c.drawRect(0f, 0f, W, H, bgPaint)
        when (look.background) {
            1 -> { gridBackground(c, t); return }
            2 -> { auroraBackground(c, t); return }
        }
        val a = 0.35 * t
        c.save()
        c.translate((260 * sin(a) + W * 0.25).toFloat(), (180 * cos(0.8 * a) + H * 0.28).toFloat())
        c.drawCircle(0f, 0f, 620f, blob1)
        c.restore()
        c.save()
        c.translate((220 * cos(0.9 * a) + W * 0.8).toFloat(), (200 * sin(a * 0.7) + H * 0.72).toFloat())
        c.drawCircle(0f, 0f, 560f, blob2)
        c.restore()
        // Slowly drifting dot grid.
        fill.shader = null
        fill.color = Color.argb(14, 255, 255, 255)
        var y = ((t * 12) % 90).toFloat() - 90f
        while (y < H) {
            var x = 45f
            while (x < W) {
                c.drawCircle(x, y, 2.4f, fill)
                x += 90f
            }
            y += 90f
        }
    }

    /** The 8 extra style families (3.14): each looks clearly different from the others. */
    private fun styleBackground(c: Canvas, t: Double) {
        fill.shader = null; stroke.shader = null
        when (look.background) {
            6 -> { // Blueprint: navy paper, fine and bold grid, drifting dimension marks
                fill.shader = LinearGradient(0f, 0f, 0f, H, Color.rgb(12, 38, 82), Color.rgb(7, 24, 56), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, fill); fill.shader = null
                val off = ((t * 10) % 60).toFloat()
                stroke.strokeWidth = 1.5f; stroke.color = Color.argb(40, 200, 225, 255)
                var x = -off; while (x < W) { c.drawLine(x, 0f, x, H, stroke); x += 60f }
                var y = -off; while (y < H) { c.drawLine(0f, y, W, y, stroke); y += 60f }
                stroke.strokeWidth = 3f; stroke.color = Color.argb(70, 200, 225, 255)
                x = -off; while (x < W) { c.drawLine(x, 0f, x, H, stroke); x += 300f }
                y = -off; while (y < H) { c.drawLine(0f, y, W, y, stroke); y += 300f }
                stroke.color = Color.argb(110, 255, 255, 255); stroke.strokeWidth = 2.5f
                c.drawLine(80f, 220f, W - 80f, 220f, stroke); c.drawLine(80f, 205f, 80f, 235f, stroke); c.drawLine(W - 80f, 205f, W - 80f, 235f, stroke)
                c.drawCircle(W - 150f, H - 330f, 90f + 6f * sin(t).toFloat(), stroke)
            }
            7 -> { // Synthwave: magenta sky, striped sun, neon grid floor rushing forward
                val horizon = H * 0.62f
                fill.shader = LinearGradient(0f, 0f, 0f, horizon, Color.rgb(32, 6, 52), Color.rgb(255, 46, 136), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, horizon, fill)
                fill.shader = LinearGradient(0f, horizon, 0f, H, Color.rgb(28, 4, 40), Color.rgb(8, 2, 16), Shader.TileMode.CLAMP); c.drawRect(0f, horizon, W, H, fill); fill.shader = null
                fill.shader = LinearGradient(0f, horizon - 520f, 0f, horizon, Color.rgb(255, 214, 90), Color.rgb(255, 70, 140), Shader.TileMode.CLAMP)
                c.save(); path.reset(); path.addCircle(W / 2, horizon - 40f, 300f, Path.Direction.CW); c.clipPath(path)
                var sy = horizon - 340f; var gap = 6f
                while (sy < horizon) { c.drawRect(0f, sy, W, sy + 34f, fill); sy += 34f + gap; gap += 3f }
                c.restore(); fill.shader = null
                stroke.strokeWidth = 3f; stroke.color = Color.argb(200, 255, 70, 200)
                val off = ((t * 0.6) % 1.0).toFloat()
                for (i in 0 until 12) { val f = (i + off) / 12f; val yy = horizon + (H - horizon) * f * f; c.drawLine(0f, yy, W, yy, stroke) }
                for (i in -8..8) c.drawLine(W / 2 + i * 30f, horizon, W / 2 + i * 220f, H, stroke)
            }
            8 -> { // Newsprint: off-white paper, halftone shading, column rules and a masthead line
                fill.color = Color.rgb(243, 239, 230); c.drawRect(0f, 0f, W, H, fill)
                var y = 0f
                while (y < H) { var x = if ((y / 22).toInt() % 2 == 0) 0f else 11f; val r = 1f + 4.5f * (y / H)
                    fill.color = Color.argb(34, 40, 40, 40); while (x < W) { c.drawCircle(x, y, r, fill); x += 22f }; y += 22f }
                stroke.strokeWidth = 2f; stroke.color = Color.argb(70, 30, 30, 30)
                c.drawLine(60f, 150f, W - 60f, 150f, stroke); c.drawLine(60f, 162f, W - 60f, 162f, stroke)
                c.drawLine(W / 3, 200f, W / 3, H - 120f, stroke); c.drawLine(W * 2 / 3, 200f, W * 2 / 3, H - 120f, stroke)
            }
            9 -> { // Chalkboard: green slate, chalk dust clouds, wooden frame
                fill.shader = RadialGradient(W / 2, H * 0.45f, H * 0.8f, Color.rgb(44, 82, 62), Color.rgb(20, 44, 32), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, fill); fill.shader = null
                for (i in 0 until 6) { val x = (i * 313 % 1000 + 40).toFloat() + (20 * sin(t * 0.2 + i)).toFloat(); val y = (i * 571 % 1800 + 60).toFloat()
                    fill.shader = RadialGradient(x, y, 180f + i * 20, intArrayOf(Color.argb(26, 255, 255, 255), 0), null, Shader.TileMode.CLAMP); c.drawCircle(x, y, 180f + i * 20, fill) }
                fill.shader = null; fill.color = Color.rgb(120, 78, 44)
                c.drawRect(0f, 0f, W, 26f, fill); c.drawRect(0f, H - 26f, W, H, fill); c.drawRect(0f, 0f, 26f, H, fill); c.drawRect(W - 26f, 0f, W, H, fill)
            }
            10 -> { // Cinema: black stage, warm spotlight, letterbox bars, anamorphic flare
                fill.color = Color.rgb(6, 6, 8); c.drawRect(0f, 0f, W, H, fill)
                fill.shader = RadialGradient(W / 2 + (60 * sin(t * 0.3)).toFloat(), H * 0.4f, H * 0.6f, intArrayOf(Color.argb(120, 255, 190, 120), Color.argb(30, 255, 150, 80), 0), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, W, H, fill); fill.shader = null
                val fy = H * 0.4f
                fill.shader = LinearGradient(0f, fy - 3f, W, fy + 3f, intArrayOf(0, Color.argb(90, 120, 190, 255), 0), null, Shader.TileMode.CLAMP); c.drawRect(0f, fy - 3f, W, fy + 3f, fill); fill.shader = null
                fill.color = Color.BLACK; c.drawRect(0f, 0f, W, 110f, fill); c.drawRect(0f, H - 110f, W, H, fill)
            }
            11 -> { // Minimal light: clean off-white, one soft accent shape and long shadow
                fill.shader = LinearGradient(0f, 0f, 0f, H, Color.rgb(250, 249, 246), Color.rgb(232, 232, 236), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, fill); fill.shader = null
                val x = W * 0.78f + (30 * sin(t * 0.25)).toFloat(); val y = H * 0.2f
                fill.shader = RadialGradient(x, y, 420f, intArrayOf(withAlpha(palette.accent, 60), 0), null, Shader.TileMode.CLAMP); c.drawCircle(x, y, 420f, fill); fill.shader = null
                stroke.strokeWidth = 2f; stroke.color = Color.argb(40, 0, 0, 0); c.drawLine(110f, H - 260f, W - 110f, H - 260f, stroke)
            }
            12 -> { // Comic pop: yellow burst rays and halftone dots
                fill.color = Color.rgb(255, 214, 51); c.drawRect(0f, 0f, W, H, fill)
                c.save(); c.rotate((t * 6).toFloat(), W / 2, H * 0.42f)
                for (i in 0 until 16) { path.reset(); val a0 = Math.toRadians(i * 22.5); val a1 = Math.toRadians(i * 22.5 + 11)
                    path.moveTo(W / 2, H * 0.42f); path.lineTo(W / 2 + (2000 * cos(a0)).toFloat(), H * 0.42f + (2000 * sin(a0)).toFloat()); path.lineTo(W / 2 + (2000 * cos(a1)).toFloat(), H * 0.42f + (2000 * sin(a1)).toFloat()); path.close()
                    fill.color = Color.argb(70, 255, 120, 30); c.drawPath(path, fill) }
                c.restore()
                var y = 0f; while (y < H) { var x = if ((y / 28).toInt() % 2 == 0) 0f else 14f; fill.color = Color.argb(40, 220, 40, 40); while (x < W) { c.drawCircle(x, y, 4f, fill); x += 28f }; y += 28f }
            }
            13 -> { // Tech HUD: dark teal, rotating rings, tick marks and a scan line
                fill.shader = RadialGradient(W / 2, H * 0.42f, H * 0.75f, Color.rgb(8, 40, 46), Color.rgb(3, 10, 14), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, fill); fill.shader = null
                val cx = W / 2; val cy = H * 0.42f
                for ((k, r) in listOf(380f, 460f, 540f).withIndex()) {
                    stroke.strokeWidth = if (k == 1) 6f else 2f; stroke.color = Color.argb(60 + 30 * k, 80, 230, 220)
                    rect.set(cx - r, cy - r, cx + r, cy + r); val start = (t * (20 + 15 * k) * (if (k % 2 == 0) 1 else -1)).toFloat()
                    c.drawArc(rect, start, 110f, false, stroke); c.drawArc(rect, start + 180f, 70f, false, stroke)
                }
                stroke.strokeWidth = 2f; stroke.color = Color.argb(70, 80, 230, 220)
                for (i in 0 until 60) { val a = Math.toRadians(i * 6.0); val r0 = 590f; val r1 = if (i % 5 == 0) 625f else 605f
                    c.drawLine(cx + (r0 * cos(a)).toFloat(), cy + (r0 * sin(a)).toFloat(), cx + (r1 * cos(a)).toFloat(), cy + (r1 * sin(a)).toFloat(), stroke) }
                val sy = ((t * 260) % H).toFloat()
                fill.shader = LinearGradient(0f, sy - 60f, 0f, sy, intArrayOf(0, Color.argb(50, 80, 230, 220)), null, Shader.TileMode.CLAMP); c.drawRect(0f, sy - 60f, W, sy, fill); fill.shader = null
            }
        }
    }

    /** Fine perspective grid drifting towards the viewer, with one soft light. */
    private fun gridBackground(c: Canvas, t: Double) {
        c.save()
        c.translate((180 * sin(0.3 * t) + W * 0.5).toFloat(), (140 * cos(0.25 * t) + H * 0.35).toFloat())
        c.drawCircle(0f, 0f, 700f, blob1)
        c.restore()
        stroke.shader = null
        stroke.strokeWidth = 2f
        val horizon = H * 0.18f
        val off = ((t * 0.35) % 1.0).toFloat()
        for (i in 0 until 14) {
            val f = ((i + off) / 14f)
            val y = horizon + (H - horizon) * f * f
            stroke.color = Color.argb((10 + 40 * f).toInt(), 255, 255, 255)
            c.drawLine(0f, y, W, y, stroke)
        }
        for (i in -6..6) {
            stroke.color = Color.argb(22, 255, 255, 255)
            c.drawLine(W / 2 + i * 40f, horizon, W / 2 + i * 260f, H, stroke)
        }
    }

    /** Slow aurora ribbons in the palette's two accents. */
    private fun auroraBackground(c: Canvas, t: Double) {
        for (band in 0 until 3) {
            path.reset()
            val base = H * (0.25f + 0.22f * band)
            val amp = 120f + 40f * band
            path.moveTo(0f, H)
            var x = 0f
            while (x <= W) {
                val y = base + amp * sin(x / 260.0 + t * (0.4 + 0.15 * band) + band).toFloat()
                path.lineTo(x, y)
                x += 30f
            }
            path.lineTo(W, H)
            path.close()
            val color = if (band % 2 == 0) palette.accent2 else palette.accent
            fill.shader = LinearGradient(0f, base - amp, 0f, base + 500f, withAlpha(color, 46), 0, Shader.TileMode.CLAMP)
            c.drawPath(path, fill)
        }
        fill.shader = null
    }

    private fun chrome(c: Canvas, t: Double, sceneIndex: Int) {
        val progress = clamp(t / timeline.duration).toFloat()
        fill.shader = null
        fill.color = withAlpha(palette.text, 40)
        c.drawRect(0f, 0f, W, 12f, fill)
        fill.color = palette.accent
        c.drawRect(0f, 0f, progress * W, 12f, fill)
        if (seriesName.isBlank() || sceneIndex != 0) return
        val s = (0.92 + 0.08 * spring(t / 0.5)).toFloat()
        tp.typeface = black
        tp.textSize = 40f
        tp.color = Color.BLACK
        val label = upper(seriesName).take(28)
        val w = tp.measureText(label) + 64f
        c.save()
        c.translate(W / 2, 230f)
        c.scale(s, s)
        card(c, -w / 2, -38f, w / 2, 38f, palette.accent, 38f)
        c.drawText(label, -w / 2 + 32f, 14f, tp)
        c.restore()
    }

    /**
     * Word-by-word captions in this video's style:
     * 0 chip (spoken word on an accent chip), 1 colour-pop (spoken word coloured and bigger),
     * 2 boxed (the group on a dark box), 3 glow (soft glow, underline under the spoken word).
     * The emphasis word always gets the second accent colour.
     */
    private fun captions(c: Canvas, t: Double) {
        val g = timeline.captionAt(t) ?: return
        val style = if (skit != null) 1 else motion.captionVariant.takeIf { it in 0..5 } ?: look.captions
        val pop = outBack((t - g.start) / 0.18).toFloat()
        tp.typeface = display
        tp.textSize = if (style == 1) 86f else 82f
        val texts = g.words.map { upper(it.text.trim()) }
        val space = tp.measureText(" ")
        var widths = texts.map { tp.measureText(it) }
        var total = widths.sum() + (texts.size - 1) * space
        if (total > CAP_W) {
            tp.textSize = tp.textSize * (CAP_W / total)
            widths = texts.map { tp.measureText(it) }
            total = widths.sum() + (texts.size - 1) * space
        }
        val size = tp.textSize
        c.save()
        c.translate(CAP_CX, captionY)
        val sc = 0.85f + 0.15f * pop
        c.scale(sc, sc)
        if (style == 2) {
            fill.shader = null
            fill.color = Color.argb(175, 8, 9, 16)
            rect.set(-total / 2 - 34f, -size * 1.05f, total / 2 + 34f, size * 0.45f)
            c.drawRoundRect(rect, 28f, 28f, fill)
        }
        // 3.34: Arabic and Urdu skits read right to left: the first spoken word sits on the right.
        val rtl = texts.any { w -> w.any { it in '\u0590'..'\u08FF' } }
        var x = -total / 2
        var run = 0f
        texts.forEachIndexed { i, word ->
            x = if (rtl) total / 2 - run - widths[i] else -total / 2 + run
            run += widths[i] + space
            val start = g.words[i].start
            val nextStart = g.words.getOrNull(i + 1)?.start ?: g.end
            val active = t >= start && t < nextStart
            val emph = emphasisTimes.any { kotlin.math.abs(it - start) < 1e-6 }
            val hot = if (skit != null) FUN_YELLOW else if (emph) palette.accent2 else palette.accent
            val wordPop = if (active) 1f + 0.12f * (1f - spring((t - start) / 0.25).toFloat()).coerceAtLeast(-0.2f) else 1f
            c.save()
            val grow = if (active && style == 1) 1.14f * wordPop else wordPop
            c.scale(grow, grow, x + widths[i] / 2, -0.28f * size)
            when (style) {
                0 -> {
                    if (active) card(c, x - 18f, -0.86f * size, x + widths[i] + 18f, size * 0.3f, hot, 22f) else outline(c, word, x)
                    tp.style = Paint.Style.FILL
                    tp.color = if (active) Color.BLACK else if (emph) palette.accent2 else Color.WHITE
                    c.drawText(word, x, 0f, tp)
                }
                1 -> {
                    outline(c, word, x)
                    tp.style = Paint.Style.FILL
                    tp.color = if (active) hot else Color.WHITE
                    c.drawText(word, x, 0f, tp)
                }
                2 -> {
                    tp.style = Paint.Style.FILL
                    tp.color = if (active) hot else Color.WHITE
                    c.drawText(word, x, 0f, tp)
                }
                4 -> { // karaoke fill: each word fills with colour from left to right as it is spoken
                    outline(c, word, x)
                    tp.style = Paint.Style.FILL
                    tp.color = Color.WHITE
                    c.drawText(word, x, 0f, tp)
                    val f = when { t >= nextStart -> 1f; active -> clamp((t - start) / (nextStart - start).coerceAtLeast(0.05)).toFloat(); else -> 0f }
                    if (f > 0f) {
                        c.save(); c.clipRect(x - 4f, -size * 1.2f, x + widths[i] * f, size * 0.5f)
                        tp.color = hot; c.drawText(word, x, 0f, tp); c.restore()
                    }
                }
                5 -> { // bounce word: the spoken word jumps up and lands
                    val jump = if (active) (-0.35f * size * sin(Math.PI * clamp((t - start) / 0.28)).toFloat()) else 0f
                    c.save(); c.translate(0f, jump)
                    outline(c, word, x)
                    tp.style = Paint.Style.FILL
                    tp.color = if (active) hot else Color.WHITE
                    c.drawText(word, x, 0f, tp)
                    c.restore()
                }
                else -> {
                    tp.style = Paint.Style.FILL
                    tp.setShadowLayer(26f, 0f, 0f, if (active) withAlpha(hot, 220) else Color.argb(170, 0, 0, 0))
                    tp.color = Color.WHITE
                    c.drawText(word, x, 0f, tp)
                    tp.clearShadowLayer()
                    if (active) {
                        val w = widths[i] * outCubic((t - start) / 0.18).toFloat()
                        fill.shader = null
                        fill.color = hot
                        c.drawRoundRect(x, size * 0.16f, x + w, size * 0.16f + 12f, 6f, 6f, fill)
                    }
                }
            }
            c.restore()
            x += widths[i] + space
        }
        c.restore()
    }

    private fun outline(c: Canvas, word: String, x: Float) {
        tp.style = Paint.Style.STROKE
        tp.strokeWidth = 14f
        tp.strokeJoin = Paint.Join.ROUND
        tp.color = Color.argb(200, 0, 0, 0)
        c.drawText(word, x, 0f, tp)
    }

    /** The hook is fully readable on the very first frame (the feed preview), then comes alive. */
    private fun hook(c: Canvas, s: Scene, lt: Double) {
        val words = upper(s.text.ifBlank { s.say }).trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val hasEmoji = s.emoji.isNotBlank()
        if (hasEmoji) emoji(c, s.emoji, W / 2, 480f + (sin(4 * lt) * 12).toFloat(), (0.85 + 0.15 * spring(lt / 0.6)).toFloat() * 230f)
        val full = block(
            "hook", highlighted(words.joinToString(" "), words.lastOrNull() ?: "", palette.text, palette.accent),
            display, 150f, zoneW, if (hasEmoji) 600f else 820f
        )
        val pop = (0.96 + 0.04 * spring(lt / 0.5)).toFloat()
        val cy = zoneMid + if (hasEmoji) 150f else 0f
        if (look.glass) {
            // The hook sits in a frosted card; a cursor glides in and taps "send" (a UI micro-event).
            val h = full.height + 140f
            val k = spring(lt / 0.55).toFloat()
            c.save()
            c.scale(0.94f + 0.06f * k, 0.94f + 0.06f * k, W / 2, cy)
            glassCard(c, SIDE - 30f, cy - h / 2, W - SIDE + 30f, cy + h / 2, 56f)
            val bx = W - SIDE - 40f
            val by = cy + h / 2 - 50f
            fill.shader = LinearGradient(bx - 44f, by - 44f, bx + 44f, by + 44f, palette.accent, palette.accent2, Shader.TileMode.CLAMP)
            c.drawCircle(bx, by, 44f, fill)
            fill.shader = null
            tp.typeface = black; tp.textSize = 50f; tp.color = Color.WHITE; tp.textAlign = Paint.Align.CENTER
            c.drawText("↑", bx, by + 18f, tp)
            tp.textAlign = Paint.Align.LEFT
            c.restore()
            drawBlock(c, full, W / 2, cy - 20f, 1f, pop)
            cursorTo(c, lt, W * 0.9f, H * 0.95f, bx + 10f, by + 16f, HOOK_CLICK)
            return
        }
        drawBlock(c, full, W / 2, cy, 1f, pop)
    }

    private fun stat(c: Canvas, s: Scene, lt: Double) {
        val final = s.value.ifBlank { s.text }.trim()
        var shown = final
        numberRe.find(final)?.let { m ->
            val raw = m.groupValues[2].replace(",", "")
            val target = raw.toDoubleOrNull() ?: 0.0
            val decimals = raw.substringAfter('.', "").length
            // A year never counts up (it showed "1926" on the way to 2010): it appears as it is.
            val isYear = decimals == 0 && !m.groupValues[2].contains(',') && target in 1000.0..2100.0 && !m.groupValues[3].trimStart().startsWith("%")
            val v = if (isYear) target else target * outCubic(lt / 0.9)
            val num = when {
                decimals > 0 -> String.format(Locale.US, "%.${decimals}f", v)
                m.groupValues[2].contains(',') -> String.format(Locale.US, "%,d", v.toLong())
                else -> v.toLong().toString()
            }
            shown = m.groupValues[1] + num + m.groupValues[3]
        }
        val cy = zoneMid - 90f
        val r = 330f
        stroke.shader = null
        stroke.strokeWidth = 30f
        if (look.paper) {
            scribbleCircle(c, W / 2, cy, r, outCubic(lt / 0.9).toFloat())
        } else {
            stroke.color = withAlpha(palette.text, 34)
            c.drawCircle(W / 2, cy, r, stroke)
            stroke.color = palette.accent
            rect.set(W / 2 - r, cy - r, W / 2 + r, cy + r)
            c.drawArc(rect, -90f, (360 * outCubic(lt / 1.0)).toFloat(), false, stroke)
        }
        // Size the counting number by the final value so it does not jump while counting.
        val size = block("statfinal", final, display, 220f, r * 1.6f, r * 1.1f, palette.accent).paint.textSize
        drawBlock(c, block("stat", shown, display, size, r * 1.8f, r * 1.3f, palette.accent), W / 2, cy, 1f, outBack(lt / 0.4).toFloat())
        if (s.label.isBlank()) return
        val a = clamp((lt - 0.35) / 0.3).toFloat()
        drawBlock(c, block("statlabel", s.label, bold, 64f, zoneW, 220f), W / 2, cy + r + 140f - 30f * a, a)
        // Glass look: a percentage also fills a frosted progress bar, like a UI meter.
        val pct = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*%").find(final)?.groupValues?.get(1)?.toDoubleOrNull()
        if (look.glass && pct != null && pct <= 100) {
            val k = outCubic((lt - 0.5) / 0.9).toFloat()
            val top = cy + r + 178f
            glassCard(c, SIDE, top, W - SIDE, top + 56f, 28f, clamp((lt - 0.4) / 0.25).toFloat())
            val fillW = (zoneW - 16f) * (pct / 100.0).toFloat() * k
            if (fillW > 4f) {
                fill.color = Color.WHITE
                fill.shader = LinearGradient(SIDE + 8f, 0f, W - SIDE - 8f, 0f, palette.accent, palette.accent2, Shader.TileMode.CLAMP)
                rect.set(SIDE + 8f, top + 8f, SIDE + 8f + fillW, top + 48f)
                c.drawRoundRect(rect, 20f, 20f, fill)
                fill.shader = null
            }
        }
    }

    private fun list(c: Canvas, s: Scene, lt: Double, dur: Double, numbered: Boolean) {
        val items = s.items.take(4).ifEmpty { listOf(s.text.ifBlank { s.say }) }
        var top = ZONE_TOP + 20f
        if (s.text.isNotBlank() && s.items.isNotEmpty()) {
            val title = block("listtitle", upper(s.text), display, 84f, zoneW, 210f, palette.accent)
            drawBlock(c, title, W / 2, top + title.height / 2f, outCubic(lt / 0.3).toFloat())
            top += title.height + 50f
        }
        val gap = 34f
        val room = ZONE_BOTTOM - top
        val rowH = min((room - (items.size - 1) * gap) / items.size, 230f)
        val y0 = top + (room - (items.size * rowH + (items.size - 1) * gap)) / 2
        val delays = itemDelays(items.size, dur)
        items.forEachIndexed { i, item ->
            val delay = delays[i]
            val a = outCubic((lt - delay) / 0.35).toFloat()
            if (a <= 0f) return@forEachIndexed
            val bounce = spring((lt - delay) / 0.45).toFloat()
            val y = y0 + i * (rowH + gap)
            c.save()
            c.translate(-(1 - bounce) * 160f, 0f)
            card(c, SIDE, y, W - SIDE, y + rowH, withAlpha(palette.card, (Color.alpha(palette.card) * a).toInt()))
            val cy = y + rowH / 2
            val alpha = (255 * a).toInt()
            fill.color = palette.accent
            fill.alpha = alpha
            c.drawCircle(170f, cy, 44f, fill)
            tp.typeface = black
            tp.textSize = 50f
            tp.color = Color.BLACK
            tp.alpha = alpha
            tp.textAlign = Paint.Align.CENTER
            c.drawText(if (numbered) "${i + 1}" else "✓", 170f, cy + 18f, tp)
            tp.textAlign = Paint.Align.LEFT
            val text = block("item$i", item, bold, 60f, 700f, rowH - 40f)
            c.save()
            c.translate(250f, cy - text.height / 2f)
            text.paint.alpha = alpha
            text.draw(c)
            text.paint.alpha = 255
            c.restore()
            c.restore()
        }
        // Glass look: a cursor hops to each item as it appears and clicks it.
        if (look.glass) {
            val shown = delays.indexOfLast { lt >= it }
            if (shown >= 0) {
                val y = y0 + shown * (rowH + gap) + rowH / 2
                val fromY = if (shown == 0) H else y0 + (shown - 1) * (rowH + gap) + rowH / 2
                cursorTo(c, lt - delays[shown], W - SIDE - 30f, fromY + 40f, W - SIDE - 90f, y + 20f, 0.3)
            }
        }
    }

    private fun compare(c: Canvas, s: Scene, lt: Double, dur: Double) {
        val second = (dur * 0.42).coerceIn(0.5, 2.2)
        val gap = 50f
        val h = (ZONE_BOTTOM - ZONE_TOP - gap) / 2
        compareHalf(c, lt, h, second, ZONE_TOP, s.left.ifBlank { "Myth" }, s.leftText, palette.bad, "✕", 0.0, strike = true)
        compareHalf(c, lt, h, second, ZONE_TOP + h + gap, s.right.ifBlank { "Fact" }, s.rightText, palette.good, "✓", second, strike = false)
        if (look.glass) toggle(c, W / 2, ZONE_TOP - 70f, outCubic((lt - second) / 0.25).toFloat(), clamp(lt / 0.3).toFloat())
    }

    private fun compareHalf(
        c: Canvas, lt: Double, h: Float, second: Double, top: Float,
        title: String, body: String, color: Int, mark: String, delay: Double, strike: Boolean,
    ) {
        val s = outBack((lt - delay) / 0.4).toFloat()
        if (s <= 0f) return
        c.save()
        val cy = top + h / 2
        c.translate(W / 2, cy)
        c.scale(s, s)
        c.translate(-W / 2, -cy)
        card(c, SIDE, top, W - SIDE, top + h, withAlpha(color, 40))
        stroke.strokeWidth = 6f
        stroke.color = color
        stroke.shader = null
        rect.set(SIDE, top, W - SIDE, top + h)
        c.drawRoundRect(rect, 44f, 44f, stroke)
        tp.typeface = black
        tp.textSize = 54f
        tp.color = color
        tp.textAlign = Paint.Align.LEFT
        c.drawText("$mark  ${upper(title)}", 140f, top + 90f, tp)
        drawBlock(c, block("cmp$title", body, bold, 70f, zoneW - 100f, h - 160f), W / 2, top + 110f + (h - 110f) / 2)
        // Cross out the myth once the fact appears.
        if (strike && lt > second + 0.2) {
            val a = outCubic((lt - second - 0.2) / 0.3).toFloat()
            stroke.strokeWidth = 12f
            stroke.color = color
            val y = top + 0.62f * h
            c.drawLine(130f, y, 130f + (zoneW - 80f) * a, y, stroke)
        }
        c.restore()
    }

    private fun statement(c: Canvas, s: Scene, lt: Double) {
        val a = outCubic(lt / 0.4).toFloat()
        val text = block(
            "stmt", highlighted(upper(s.text.ifBlank { s.say }), upper(s.highlight), palette.text, palette.accent),
            display, 118f, zoneW, 760f
        )
        fill.shader = null
        fill.color = palette.accent2
        val top = zoneMid - text.height / 2f
        if (look.paper) wavyLine(c, SIDE + 40f, W - SIDE - 40f, top + text.height + 40f, outCubic((lt - 0.2) / 0.5).toFloat())
        else c.drawRect(60f, top, 74f, top + text.height * a, fill)
        drawBlock(c, text, W / 2, zoneMid + (1 - a) * 60f, a)
    }

    private fun emojiScene(c: Canvas, s: Scene, lt: Double) {
        val cy = zoneMid - 120f
        for (i in 0 until 3) {
            val ph = (0.8 * lt + i / 3.0) % 1.0
            stroke.strokeWidth = 8f
            stroke.shader = null
            stroke.color = withAlpha(palette.accent2, (120 * (1 - ph)).toInt())
            c.drawCircle(W / 2, cy, (180 + 260 * ph).toFloat(), stroke)
        }
        val pop = outBack(lt / 0.45).toFloat()
        val wobble = 1f + sin(6 * lt).toFloat() * 0.04f
        emoji(c, s.emoji.ifBlank { "💡" }, W / 2, cy, pop * 300f * wobble)
        if (s.text.isBlank()) return
        drawBlock(c, block("emo", upper(s.text), display, 100f, zoneW, 300f), W / 2, cy + 360f, clamp((lt - 0.2) / 0.3).toFloat())
    }

    private fun question(c: Canvas, s: Scene, lt: Double) {
        // Mid-video judge moment (3.16): two answers become an A/B poll the viewer settles in the comments.
        if (s.items.size >= 2) { abCards(c, s, lt, "🤔", "You be the judge 👀", "judgeq"); return }
        val pop = outBack(lt / 0.45).toFloat()
        c.save()
        c.translate(W / 2, 560f)
        c.rotate((sin(3 * lt) * 6).toFloat())
        c.scale(pop, pop)
        tp.typeface = black
        tp.textSize = 400f
        tp.color = palette.accent
        tp.textAlign = Paint.Align.CENTER
        c.drawText("?", 0f, 140f, tp)
        tp.textAlign = Paint.Align.LEFT
        c.restore()
        val a = clamp((lt - 0.15) / 0.3).toFloat()
        drawBlock(c, block("q", upper(s.text.ifBlank { s.say }), display, 104f, zoneW, 360f), W / 2, 950f, a)
    }

    /** Full-screen stock video (or photo) with a slow zoom, a dark scrim for legibility, and its text. */
    private fun photo(c: Canvas, s: Scene, index: Int, lt: Double, dur: Double) {
        val m = media[index]?.get(this)
        if (m == null) {
            // No picture found: the brand's logo if there is one, else clean typography (never a stock emoji).
            when {
                logos[index] != null -> logoScene(c, s, index, lt)
                s.emoji.isNotBlank() -> emojiScene(c, s, lt)
                else -> statement(c, s.copy(text = s.text.ifBlank { s.say }), lt)
            }
            return
        }
        val frame = m.frameAt(lt)
        if (look.glass) { phoneMockup(c, s, frame, lt); return }
        // Slideshows change picture every couple of seconds with a quick crossfade.
        val prevFrame = (m as? SceneMedia.Slideshow)?.previousFrame(lt)
        val zoom = max(W / frame.width, H / frame.height) * (1.04f + 0.08f * clamp(lt / dur.coerceAtLeast(1.0)).toFloat())
        val w = frame.width * zoom
        val h = frame.height * zoom
        val left = (W - w) / 2 - (6 * lt).toFloat()
        val top = (H - h) / 2
        fill.shader = null
        fill.alpha = 255
        fill.isFilterBitmap = true
        if (prevFrame != null) {
            val (pf, fade) = prevFrame
            val pz = max(W / pf.width, H / pf.height) * 1.08f
            val pw = pf.width * pz
            val ph = pf.height * pz
            c.drawBitmap(pf, Rect(0, 0, pf.width, pf.height), RectF((W - pw) / 2, (H - ph) / 2, (W + pw) / 2, (H + ph) / 2), fill)
            fill.alpha = (255 * fade).toInt() // the new picture fades in over the old one
        }
        c.drawBitmap(frame, Rect(0, 0, frame.width, frame.height), RectF(left, top, left + w, top + h), fill)
        fill.alpha = 255
        // Darken top and bottom so the progress bar, text and captions read on any footage.
        scrim.shader = LinearGradient(
            0f, 0f, 0f, H,
            intArrayOf(Color.argb(150, 0, 0, 0), Color.argb(40, 0, 0, 0), Color.argb(60, 0, 0, 0), Color.argb(190, 0, 0, 0)),
            floatArrayOf(0f, 0.3f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, W, H, scrim)
        if (s.text.isBlank()) return
        val a = clamp((lt - 0.2) / 0.3).toFloat()
        val pop = spring((lt - 0.2) / 0.5).toFloat()
        // Pop-out: big text behind the subject, the subject lifted in front (only on the first picture).
        val cut = cutouts[index]
        val firstPicture = m is SceneMedia.Photo || (m is SceneMedia.Slideshow && prevFrame == null && frame === m.frameAt(0.0))
        val dst = RectF(left, top, left + w, top + h)
        val popLayout = if (cut != null && firstPicture) block("popout", upper(s.text), display, 130f, zoneW + 40f, 330f, palette.accent) else null
        // Only the bottom fifth of the letters tucks behind the subject's head, so the words stay readable.
        val ty = if (cut != null && popLayout != null) dst.top + cut.bounds.top * dst.height() - popLayout.height * 0.28f else 0f
        if (cut != null && popLayout != null && ty >= 190f + popLayout.height / 2f) {
            drawBlock(c, popLayout, W / 2, ty, a, 0.9f + 0.1f * pop)
            val lift = 1f + 0.025f * pop
            c.save()
            c.scale(lift, lift, dst.centerX(), dst.top + cut.bounds.bottom * dst.height())
            fill.alpha = (150 * a).toInt()
            c.drawBitmap(cut.shadow, Rect(0, 0, cut.shadow.width, cut.shadow.height), RectF(dst.left, dst.top + 14f, dst.right, dst.bottom + 14f), fill)
            fill.alpha = 255
            c.drawBitmap(cut.bitmap, Rect(0, 0, cut.bitmap.width, cut.bitmap.height), dst, fill)
            c.restore()
            return
        }
        drawBlock(c, block("photo", upper(s.text), display, 96f, zoneW, 300f), W / 2, ZONE_TOP + 160f, a, 0.85f + 0.15f * pop)
    }

    // ---------------- Logos ----------------

    private val logoPaths = HashMap<String, Path?>()
    private val logoBitmaps = HashMap<String, Bitmap?>()
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun luminance(c: Int) = (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255.0

    private fun shade(c: Int, f: Float) = Color.rgb(
        (Color.red(c) * f).toInt().coerceIn(0, 255), (Color.green(c) * f).toInt().coerceIn(0, 255), (Color.blue(c) * f).toInt().coerceIn(0, 255)
    )

    private fun brandColor(logo: Logo) = (logo as? Logo.Vector)?.color ?: palette.accent

    /**
     * An app-icon style tile: brand-colour gradient with the logo in white (dark logo on light
     * brands), a soft glow behind it and a light sweep across it. [shineT] runs 0..1 for the sweep.
     */
    private fun drawLogoTile(c: Canvas, logo: Logo, cx: Float, cy: Float, size: Float, shineT: Float, alpha: Int = 255) {
        val r = size * 0.24f
        val half = size / 2
        val brand = brandColor(logo)
        // Glow.
        glow.shader = RadialGradient(cx, cy, size * 0.95f, withAlpha(brand, (alpha * 0.55).toInt()), 0, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, size * 0.95f, glow)
        // Tile.
        rect.set(cx - half, cy - half, cx + half, cy + half)
        val raster = logo is Logo.Raster
        val top = if (raster) Color.WHITE else if (luminance(brand) < 0.12) Color.rgb(48, 50, 64) else shade(brand, 1.15f)
        val bottom = if (raster) Color.rgb(232, 234, 240) else if (luminance(brand) < 0.12) Color.rgb(14, 15, 22) else shade(brand, 0.62f)
        fill.shader = LinearGradient(cx, cy - half, cx, cy + half, top, bottom, Shader.TileMode.CLAMP)
        fill.alpha = alpha
        c.drawRoundRect(rect, r, r, fill)
        fill.shader = null
        stroke.shader = null
        stroke.strokeWidth = size * 0.012f
        stroke.color = Color.argb((alpha * 0.35).toInt(), 255, 255, 255)
        c.drawRoundRect(rect, r, r, stroke)
        // Mark.
        val inner = size * 0.58f
        when (logo) {
            is Logo.Vector -> {
                val path = logoPaths.getOrPut(logo.pathData) {
                    runCatching { androidx.core.graphics.PathParser.createPathFromPathData(logo.pathData) }.getOrNull()
                }
                if (path != null) {
                    c.save()
                    c.translate(cx - inner / 2, cy - inner / 2)
                    c.scale(inner / 24f, inner / 24f)
                    fill.color = if (luminance(top) > 0.62) Color.rgb(17, 17, 17) else Color.WHITE
                    fill.alpha = alpha
                    c.drawPath(path, fill)
                    c.restore()
                }
            }
            is Logo.Raster -> {
                val bmp = logoBitmaps.getOrPut(logo.file.absolutePath) { runCatching { BitmapFactory.decodeFile(logo.file.absolutePath) }.getOrNull() }
                if (bmp != null) {
                    val sc = inner / max(bmp.width, bmp.height)
                    val w = bmp.width * sc
                    val h = bmp.height * sc
                    fill.alpha = alpha
                    fill.isFilterBitmap = true
                    c.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), fill)
                }
            }
        }
        fill.alpha = 255
        // Light sweep, clipped to the tile.
        if (shineT in 0f..1f) {
            c.save()
            path.reset()
            path.addRoundRect(rect, r, r, Path.Direction.CW)
            c.clipPath(path)
            val x = cx - size + 2 * size * shineT
            shine.shader = LinearGradient(x - size * 0.25f, cy - half, x + size * 0.25f, cy + half,
                intArrayOf(0, Color.argb((alpha * 0.45).toInt(), 255, 255, 255), 0), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(rect, shine)
            c.restore()
        }
    }

    /** A brand takes the stage: tile pops in on a spring, tilts upright, rings pulse, light sweeps. */
    private fun logoScene(c: Canvas, s: Scene, index: Int, lt: Double) {
        val logo = logos[index]
        if (logo == null) {
            statement(c, s.copy(text = s.text.ifBlank { s.brand.ifBlank { s.say } }), lt)
            return
        }
        val cy = zoneMid - 120f
        val brand = brandColor(logo)
        for (i in 0 until 3) {
            val ph = (0.6 * lt + i / 3.0) % 1.0
            stroke.strokeWidth = 5f
            stroke.shader = null
            stroke.color = withAlpha(if (luminance(brand) < 0.12) palette.accent2 else brand, (110 * (1 - ph)).toInt())
            c.drawCircle(W / 2, cy, (300 + 260 * ph).toFloat(), stroke)
        }
        val pop = spring(lt / 0.7).toFloat()
        val tilt = (-10 * (1 - outCubic(lt / 0.6))).toFloat()
        c.save()
        c.rotate(tilt, W / 2, cy)
        c.scale(pop, pop, W / 2, cy)
        drawLogoTile(c, logo, W / 2, cy + (sin(2.2 * lt) * 6).toFloat(), 470f, ((lt - 0.45) / 0.8).toFloat())
        c.restore()
        val name = s.brand.ifBlank { logo.title }
        val a = clamp((lt - 0.3) / 0.3).toFloat()
        drawBlock(c, block("logoname", upper(name), display, 108f, zoneW, 160f), W / 2, cy + 400f, a)
        if (s.text.isNotBlank() && !s.text.equals(name, true)) {
            val b = clamp((lt - 0.5) / 0.3).toFloat()
            drawBlock(c, block("logotext", s.text, bold, 60f, zoneW, 170f, palette.muted), W / 2, cy + 540f, b)
        }
    }

    /** Bottom panel: the scene's 3D animation, on a floor grid, with a soft light. */
    // ---------------- 3.31: Fun Video Studio skits ----------------

    /** Top half of a skit line: its pictures (a slideshow, one every ~1.9 s); a cartoon place card when none came. */
    private fun skitTop(c: Canvas, s: Scene, index: Int, lt: Double, dur: Double) {
        if (media[index]?.get(this) != null) { photo(c, s.copy(text = ""), index, lt, dur); return }
        val (top, bottom) = SET_COLORS[s.setting] ?: SET_COLORS.getValue("home")
        fill.shader = LinearGradient(0f, 0f, 0f, H, top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, fill); fill.shader = null
        val bob = (14 * sin(lt * 2.4)).toFloat()
        emoji(c, SET_EMOJI[s.setting] ?: "🏠", W / 2, zoneMid + bob, 330f * spring(lt / 0.5).toFloat().coerceAtLeast(0.01f))
    }

    /** Top half of the laugh ending: a big laughing emoji and HA HA HA on a sunburst (the reels' laughing payoff). */
    private fun laughTop(c: Canvas, s: Scene, index: Int, lt: Double, dur: Double) {
        if (media[index]?.get(this) != null) photo(c, s.copy(text = ""), index, lt, dur)
        else { fill.shader = null; fill.color = Color.rgb(255, 205, 40); c.drawRect(0f, 0f, W, H, fill) }
        // Sunburst rays.
        c.save(); c.rotate((lt * 25).toFloat(), W / 2, zoneMid)
        fill.shader = null; fill.color = Color.argb(70, 255, 255, 255)
        for (k in 0 until 16) { path.reset(); path.moveTo(W / 2, zoneMid)
            val a0 = k * PI.toFloat() / 8; val a1 = a0 + PI.toFloat() / 16
            path.lineTo(W / 2 + 1400f * cos(a0), zoneMid + 1400f * sin(a0)); path.lineTo(W / 2 + 1400f * cos(a1), zoneMid + 1400f * sin(a1)); path.close(); c.drawPath(path, fill) }
        c.restore()
        val pop = spring(lt / 0.45).toFloat().coerceAtLeast(0.01f)
        val shakeX = (10 * sin(lt * 31)).toFloat()
        emoji(c, "😂", W / 2 + shakeX, zoneMid - 70f, 300f * pop)
        tp.typeface = black; tp.textSize = 150f * pop; tp.textAlign = Paint.Align.CENTER
        val ty = zoneMid + 230f
        tp.style = Paint.Style.STROKE; tp.strokeWidth = 18f; tp.color = Color.BLACK; c.drawText("HA HA HA", W / 2 - shakeX, ty, tp)
        tp.style = Paint.Style.FILL; tp.color = Color.WHITE; c.drawText("HA HA HA", W / 2 - shakeX, ty, tp)
        tp.textAlign = Paint.Align.LEFT; tp.strokeWidth = 0f
    }

    /** The 3D room behind the skit's characters: back wall, a floor in perspective and the place's own props. */
    private fun skitRoom(c: Canvas, r: RectF, setting: String, lt: Double) {
        val (wallTop, wallBottom) = SET_COLORS[setting] ?: SET_COLORS.getValue("home")
        val floorY = r.top + r.height() * 0.62f
        fill.shader = LinearGradient(0f, r.top, 0f, floorY, wallTop, wallBottom, Shader.TileMode.CLAMP)
        c.drawRect(r.left, r.top, r.right, floorY, fill)
        fill.shader = LinearGradient(0f, floorY, 0f, r.bottom, shade(wallBottom, 0.72f), shade(wallBottom, 0.45f), Shader.TileMode.CLAMP)
        c.drawRect(r.left, floorY, r.right, r.bottom, fill); fill.shader = null
        // Floor boards / tiles running to a vanishing point: the room reads as 3D.
        stroke.shader = null; stroke.strokeWidth = 3f; stroke.color = Color.argb(45, 0, 0, 0)
        for (k in -6..6) c.drawLine(W / 2 + k * 40f, floorY, W / 2 + k * 260f, r.bottom, stroke)
        var y = floorY; var gap = 16f; while (y < r.bottom) { c.drawLine(r.left, y, r.right, y, stroke); y += gap; gap *= 1.35f }
        stroke.color = Color.argb(90, 0, 0, 0); stroke.strokeWidth = 5f; c.drawLine(r.left, floorY, r.right, floorY, stroke)
        // The place's prop on the back wall, flat and bold like the reels' cartoon sets.
        val ink = Color.rgb(24, 24, 30)
        val wy = r.top + 150f
        stroke.color = ink; stroke.strokeWidth = 6f
        when (setting) {
            "classroom", "school" -> { fill.color = Color.rgb(40, 92, 70); rect.set(W / 2 - 300f, wy - 40f, W / 2 + 300f, wy + 170f); c.drawRoundRect(rect, 10f, 10f, fill); c.drawRoundRect(rect, 10f, 10f, stroke)
                tp.typeface = bold; tp.textSize = 52f; tp.color = Color.argb(220, 255, 255, 255); tp.textAlign = Paint.Align.CENTER; c.drawText("2 + 2 = ?", W / 2, wy + 80f, tp); tp.textAlign = Paint.Align.LEFT }
            "store", "restaurant", "kitchen" -> for (row in 0..1) { fill.color = Color.rgb(170, 120, 80); rect.set(r.left + 40f, wy - 30f + row * 120f, r.right - 40f, wy - 14f + row * 120f); c.drawRect(rect, fill)
                for (k in 0 until 9) { fill.color = listOf(Color.rgb(235, 87, 87), Color.rgb(242, 201, 76), Color.rgb(47, 128, 237), Color.rgb(39, 174, 96))[(k + row) % 4]
                    rect.set(r.left + 70f + k * 106f, wy - 110f + row * 120f, r.left + 140f + k * 106f, wy - 30f + row * 120f); c.drawRect(rect, fill); c.drawRect(rect, stroke) } }
            "office", "police", "court" -> { fill.color = Color.rgb(250, 250, 250); rect.set(W / 2 - 120f, wy - 50f, W / 2 + 120f, wy + 130f); c.drawRect(rect, fill); c.drawRect(rect, stroke)
                emoji(c, if (setting == "court") "⚖️" else if (setting == "police") "🚓" else "📈", W / 2, wy + 40f, 120f) }
            "doctor", "hospital" -> { emoji(c, "🩺", W / 2 - 220f, wy + 40f, 120f); fill.color = Color.rgb(250, 250, 250); rect.set(W / 2 - 40f, wy - 40f, W / 2 + 160f, wy + 160f); c.drawRect(rect, fill); c.drawRect(rect, stroke)
                fill.color = Color.rgb(235, 87, 87); c.drawRect(W / 2 + 40f, wy + 10f, W / 2 + 80f, wy + 110f, fill); c.drawRect(W / 2 + 10f, wy + 40f, W / 2 + 110f, wy + 80f, fill) }
            "plane", "car" -> for (k in 0 until 3) { fill.color = Color.rgb(160, 210, 245); rect.set(r.left + 120f + k * 300f, wy - 40f, r.left + 300f + k * 300f, wy + 120f); c.drawRoundRect(rect, 70f, 70f, fill); c.drawRoundRect(rect, 70f, 70f, stroke)
                fill.color = Color.WHITE; c.drawCircle(rect.centerX() + (((lt * 120) + k * 80) % 160 - 80).toFloat(), rect.centerY(), 22f, fill) }
            "park", "street" -> { fill.color = Color.rgb(120, 190, 240); c.drawRect(r.left, r.top, r.right, floorY, fill)
                for (k in 0 until 4) { val x = r.left + 130f + k * 270f; fill.color = Color.rgb(120, 82, 50); c.drawRect(x - 16f, floorY - 220f, x + 16f, floorY, fill); fill.color = Color.rgb(46, 160, 80); c.drawCircle(x, floorY - 250f, 90f, fill); c.drawCircle(x, floorY - 250f, 90f, stroke) } }
            else -> { fill.color = Color.rgb(250, 240, 220); rect.set(W / 2 - 150f, wy - 40f, W / 2 + 150f, wy + 130f); c.drawRect(rect, fill); c.drawRect(rect, stroke)
                emoji(c, SET_EMOJI[setting] ?: "🖼️", W / 2, wy + 45f, 110f) }
        }
        stroke.strokeWidth = 2f
    }

    /** The white rounded header banner on top of the whole skit, with its laughing emoji (the reels' signature). */
    private fun headerBanner(c: Canvas, t: Double) {
        val text = skit?.header?.trim().orEmpty()
        if (text.isBlank()) return
        val pop = spring(t / 0.4).toFloat().coerceIn(0.01f, 1.2f)
        tp.typeface = black; tp.textSize = 54f; tp.textAlign = Paint.Align.LEFT; tp.style = Paint.Style.FILL
        var size = 54f
        while (tp.measureText(text) > W - 150f && size > 30f) { size -= 2f; tp.textSize = size }
        val w = tp.measureText(text) + 72f; val h = size + 50f
        val cy = 92f + h / 2
        c.save(); c.scale(pop, pop, W / 2, cy)
        fill.shader = null; fill.color = Color.argb(70, 0, 0, 0); rect.set(W / 2 - w / 2 + 6f, cy - h / 2 + 8f, W / 2 + w / 2 + 6f, cy + h / 2 + 8f); c.drawRoundRect(rect, h / 2, h / 2, fill)
        fill.color = Color.WHITE; rect.set(W / 2 - w / 2, cy - h / 2, W / 2 + w / 2, cy + h / 2); c.drawRoundRect(rect, h / 2, h / 2, fill)
        stroke.shader = null; stroke.color = Color.rgb(20, 20, 26); stroke.strokeWidth = 4f; c.drawRoundRect(rect, h / 2, h / 2, stroke); stroke.strokeWidth = 2f
        tp.color = Color.rgb(20, 20, 26); c.drawText(text, W / 2 - w / 2 + 36f, cy + size * 0.36f, tp)
        c.restore()
    }

    /** "Moments later..." time card between the setup and the twist (an original card, not a TV show's). */
    private fun momentsLater(c: Canvas, lt: Double) {
        val a = when { lt < 0.12 -> lt / 0.12; lt > MOMENTS_CARD - 0.2 -> (MOMENTS_CARD - lt) / 0.2; else -> 1.0 }.coerceIn(0.0, 1.0)
        c.saveLayerAlpha(0f, 0f, W, H, (a * 255).toInt())
        fill.shader = RadialGradient(W / 2, H / 2, H * 0.7f, Color.rgb(60, 140, 255), Color.rgb(20, 40, 140), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, fill); fill.shader = null
        tp.typeface = display; tp.textAlign = Paint.Align.CENTER
        val wob = (6 * sin(lt * 14)).toFloat()
        for ((k, line) in listOf("MOMENTS", "LATER...").withIndex()) {
            val y = H / 2 - 40f + k * 190f
            c.save(); c.rotate(if (k == 0) -4f + wob * 0.3f else 3f - wob * 0.3f, W / 2, y)
            tp.textSize = 170f; tp.style = Paint.Style.STROKE; tp.strokeWidth = 22f; tp.color = Color.rgb(20, 20, 30); c.drawText(line, W / 2, y, tp)
            tp.style = Paint.Style.FILL; tp.color = Color.rgb(255, 214, 40); c.drawText(line, W / 2, y, tp)
            c.restore()
        }
        tp.textAlign = Paint.Align.LEFT; tp.strokeWidth = 0f
        c.restore()
    }

    private fun split3dPanel(c: Canvas, index: Int, lt: Double, dur: Double = 4.0) {
        // Bottom half: a 3D stage. Dark studio gradient, a floor grid sliding towards the viewer, and the scene's 3D shot,
        // centred in the part of the half that YouTube's buttons and title never cover.
        val r = SPLIT_3D
        c.save()
        c.clipRect(r)
        val look = looks.getOrElse(index) { StageLook(0, 0, 0, 0) }
        stageBackdrop(c, r, look.stage, lt)
        val sc = scenes[index]
        val progress = clamp(lt / dur.coerceAtLeast(0.5)).toFloat()
        val clip = stage[index]?.get(this)
        if (clip != null) {
            // 3.22: a real 3D-rendered animation (Zach D Films-style), cover-cropped with a slow cinematic push-in.
            val frame = clip.frameAt(lt)
            val zoom = max(r.width() / frame.width, r.height() / frame.height) * (1.03f + 0.07f * progress)
            val w = frame.width * zoom; val h = frame.height * zoom
            val left = r.centerX() - w / 2 + (10f * progress - 5f); val top = r.centerY() - h / 2
            fill.shader = null; fill.alpha = (255 * clamp(lt / 0.2)).toInt().coerceAtLeast(80); fill.isFilterBitmap = true
            c.drawBitmap(frame, Rect(0, 0, frame.width, frame.height), RectF(left, top, left + w, top + h), fill)
            fill.alpha = 255
        } else {
            // Built-in 3D with a cinematic look: soft bokeh behind, a slow dolly-in, a contact shadow on the floor.
            for (k in 0 until 9) {
                val bx = ((k * 211 + lt * (14 + k * 3)) % (W + 200)).toFloat() - 100f
                val by = r.top + 90f + ((k * 137) % 520)
                val br = 26f + (k * 17) % 46
                fill.shader = RadialGradient(bx, by, br, withAlpha(if (k % 3 == 0) palette.accent2 else palette.accent, 38), 0, Shader.TileMode.CLAMP)
                c.drawCircle(bx, by, br, fill); fill.shader = null
            }
            val shadowY = STAGE_Y + STAGE_SIZE * 1.18f
            fill.shader = RadialGradient(W / 2, shadowY, STAGE_SIZE * 1.3f, Color.argb(150, 0, 0, 0), 0, Shader.TileMode.CLAMP)
            c.save(); c.scale(1f, 0.22f, W / 2, shadowY); c.drawCircle(W / 2, shadowY, STAGE_SIZE * 1.3f, fill); c.restore(); fill.shader = null
            val dolly = 1f + 0.07f * progress
            val values = (sc.items + sc.value + sc.text).mapNotNull { Regex("(\\d+(?:\\.\\d+)?)").find(it.replace(",", ""))?.groupValues?.get(1)?.toDoubleOrNull() }
            val logo = logos[index]
            scene3d.material = look.material
            fun drawShot() {
                c.save(); c.scale(dolly, dolly, W / 2, STAGE_Y)
                if (skit != null && sc.type in SKIT_TYPES) {
                    // 3.31: the skit's cast acts the line in a 3D room (no entrance tricks: it is one continuous scene).
                    skitRoom(c, r, sc.setting, lt)
                    scene3d.skit(c, skit.cast, sc.speaker, sc.pose, lt, W / 2, STAGE_Y + 70f, SKIT_SIZE, sc.type == "laugh", talking = true)
                    c.restore(); return
                }
                stageCamera(c, look.camera, lt, progress)
                stageEntrance(c, look.entrance, lt)
                stageMotion(c, look.motion, lt)
                scene3d.shot(c, shots.getOrElse(index) { 10 }, lt, W / 2, STAGE_Y, STAGE_SIZE,
                    palette.accent, palette.accent2, values, sc.items.size.coerceAtLeast(3), label3d(sc),
                    face = logo?.let { l -> { cv: Canvas, x: Float, y: Float, size: Float -> drawLogoTile(cv, l, x, y, size, -1f) } })
                c.restore()
            }
            if (look.stage == 6) {
                // Mirror floor: the shot reflected below, fading into the floor.
                val floorY = STAGE_Y + STAGE_SIZE * 1.25f
                c.saveLayerAlpha(r.left, floorY, r.right, r.bottom, 70)
                c.scale(1f, -1f, W / 2, floorY); drawShot()
                c.restore()
            }
            drawShot()
            scene3d.material = 0
            stageLight(c, r, look.light, lt)
            if (look.material == 5) { // hologram scan lines over the whole stage
                stroke.strokeWidth = 2f; stroke.color = Color.argb(26, 120, 230, 255)
                var y = r.top + ((lt * 60) % 8).toFloat(); while (y < r.bottom) { c.drawLine(r.left, y, r.right, y, stroke); y += 8f }
            }
        }
        // Cinematic grade for both: a vignette and a soft fade into the seam.
        fill.shader = RadialGradient(W / 2, STAGE_Y, 760f, 0, Color.argb(150, 0, 0, 0), Shader.TileMode.CLAMP)
        c.drawRect(r, fill)
        fill.shader = LinearGradient(0f, r.top, 0f, r.top + 120f, Color.argb(140, 0, 0, 0), 0, Shader.TileMode.CLAMP)
        c.drawRect(r.left, r.top, r.right, r.top + 120f, fill); fill.shader = null
        c.restore()
        // The seam: a thin glowing line between the two halves.
        fill.shader = LinearGradient(0f, r.top - 3f, W, r.top + 3f, withAlpha(palette.accent, 0), palette.accent, Shader.TileMode.MIRROR)
        c.drawRect(0f, r.top - 3f, W, r.top + 3f, fill); fill.shader = null
    }

    /** 3.24: the stage behind the 3D (8 kinds; 0 is the original floor grid). */
    private fun stageBackdrop(c: Canvas, r: RectF, kind: Int, lt: Double) {
        val acc = palette.accent; val acc2 = palette.accent2
        fill.shader = LinearGradient(0f, r.top, 0f, r.bottom, Color.rgb(10, 12, 24), Color.rgb(2, 3, 8), Shader.TileMode.CLAMP)
        c.drawRect(r, fill); fill.shader = null
        fill.shader = RadialGradient(W / 2, STAGE_Y, 520f, withAlpha(acc, 46), 0, Shader.TileMode.CLAMP)
        c.drawRect(r, fill); fill.shader = null
        val t = lt.toFloat()
        when (kind) {
            1 -> { // studio cyclorama: a soft lit backdrop curving into the floor
                fill.shader = LinearGradient(0f, r.top, 0f, r.bottom, Color.rgb(46, 50, 66), Color.rgb(14, 15, 22), Shader.TileMode.CLAMP); c.drawRect(r, fill)
                fill.shader = RadialGradient(W / 2, STAGE_Y - 120f, 640f, Color.argb(90, 255, 255, 255), 0, Shader.TileMode.CLAMP); c.drawRect(r, fill); fill.shader = null
            }
            2 -> { // deep space starfield, slowly drifting
                fill.color = Color.rgb(3, 4, 10); c.drawRect(r, fill)
                for (k in 0 until 90) { val x = ((k * 397 + t * (6 + k % 5) * 4) % W); val y = r.top + (k * 211) % r.height()
                    fill.color = Color.argb((90 + 120 * kotlin.math.abs(sin(t * 2 + k))).toInt(), 255, 255, 255); c.drawCircle(x, y, 1.2f + (k % 3), fill) }
                fill.shader = RadialGradient(W * 0.3f, r.top + 200f, 380f, withAlpha(acc2, 40), 0, Shader.TileMode.CLAMP); c.drawRect(r, fill); fill.shader = null
            }
            3 -> { // light rays sweeping down from above
                for (k in 0 until 7) { val a = -0.6f + k * 0.2f + 0.08f * sin(t * 0.7f + k)
                    path.reset(); path.moveTo(W / 2 + (k - 3) * 40f, r.top)
                    path.lineTo(W / 2 + kotlin.math.tan(a) * 900f - 60f, r.bottom); path.lineTo(W / 2 + kotlin.math.tan(a) * 900f + 60f, r.bottom); path.close()
                    fill.shader = LinearGradient(0f, r.top, 0f, r.bottom, withAlpha(if (k % 2 == 0) acc else Color.WHITE, 46), 0, Shader.TileMode.CLAMP); c.drawPath(path, fill) }
                fill.shader = null
            }
            4 -> { // glowing pedestal under the subject
                val py = STAGE_Y + STAGE_SIZE * 1.3f
                fill.shader = RadialGradient(W / 2, py, 330f, withAlpha(acc, 120), 0, Shader.TileMode.CLAMP)
                c.save(); c.scale(1f, 0.22f, W / 2, py); c.drawCircle(W / 2, py, 330f, fill); c.restore(); fill.shader = null
                stroke.strokeWidth = 3f; stroke.color = withAlpha(acc, 200); c.save(); c.scale(1f, 0.22f, W / 2, py); c.drawCircle(W / 2, py, 250f, stroke); c.restore()
            }
            5 -> { // floating dust in the light, near and far
                for (k in 0 until 60) { val depth = 0.4f + (k % 5) * 0.15f
                    val x = ((k * 173 + t * 18 * depth) % (W + 40)) - 20; val y = r.top + ((k * 257 - t * 10 * depth) % r.height() + r.height()) % r.height()
                    fill.color = withAlpha(if (k % 4 == 0) acc else Color.WHITE, (40 + 90 * depth).toInt()); c.drawCircle(x, y, 1.5f + 3f * depth, fill) }
            }
            6 -> { // mirror floor (the reflection is drawn with the shot): a polished floor line
                val fy = STAGE_Y + STAGE_SIZE * 1.25f
                fill.shader = LinearGradient(0f, fy, 0f, r.bottom, Color.rgb(20, 24, 36), Color.rgb(4, 5, 9), Shader.TileMode.CLAMP); c.drawRect(r.left, fy, r.right, r.bottom, fill); fill.shader = null
                stroke.strokeWidth = 2f; stroke.color = withAlpha(acc, 110); c.drawLine(r.left, fy, r.right, fy, stroke)
            }
            7 -> { // hex tech pattern, pulsing
                stroke.strokeWidth = 1.4f
                val hs = 46f; val hh = hs * 1.732f
                var row = 0; var y = r.top
                while (y < r.bottom + hh) { var x = if (row % 2 == 0) 0f else hs * 1.5f
                    while (x < W + hs * 3) { val d = kotlin.math.hypot(x - W / 2, y - STAGE_Y)
                        stroke.color = withAlpha(acc, (14 + 40 * kotlin.math.max(0f, sin(t * 2f - d / 120f))).toInt())
                        path.reset(); for (q in 0..6) { val a = q * PI.toFloat() / 3; val px = x + hs * cos(a); val py = y + hs * sin(a); if (q == 0) path.moveTo(px, py) else path.lineTo(px, py) }
                        c.drawPath(path, stroke); x += hs * 3 }
                    y += hh / 2; row++ }
            }
            8 -> { // circuit board: copper traces with pulses of light running along them
                fill.color = Color.rgb(6, 22, 16); c.drawRect(r, fill)
                stroke.strokeWidth = 3f
                for (k in 0 until 14) {
                    val y0 = r.top + 40f + (k * 67) % (r.height() - 80f); val x0 = (k * 157) % 300f; val x1 = x0 + 260f + (k * 91) % 400; val y1 = y0 + (if (k % 2 == 0) 60f else -60f)
                    stroke.color = withAlpha(Color.rgb(200, 150, 60), 120)
                    c.drawLine(x0, y0, x1, y0, stroke); c.drawLine(x1, y0, x1 + 60f, y1, stroke); c.drawLine(x1 + 60f, y1, W, y1, stroke)
                    fill.color = withAlpha(Color.rgb(220, 170, 80), 200); c.drawCircle(x0, y0, 6f, fill)
                    val f = ((t * 0.5f + k * 0.13f) % 1f); fill.color = withAlpha(acc, 230); c.drawCircle(x0 + (x1 - x0) * f, y0, 5f, fill)
                }
            }
            9 -> { // code rain: columns of characters falling
                fill.color = Color.rgb(2, 8, 4); c.drawRect(r, fill)
                tp.typeface = android.graphics.Typeface.MONOSPACE; tp.textSize = 26f; tp.textAlign = Paint.Align.CENTER
                for (col in 0 until 30) { val x = 18f + col * 36f; val speed = 120f + (col * 37) % 160; val head = r.top + ((t * speed + col * 211) % (r.height() + 300f)) - 150f
                    for (k in 0 until 14) { val y = head - k * 28f; if (y < r.top || y > r.bottom) continue
                        tp.color = if (k == 0) Color.argb(230, 220, 255, 230) else withAlpha(Color.rgb(57, 255, 122), (200 * (1 - k / 14f)).toInt())
                        c.drawText(((col * 7 + k * 13 + (t * 8).toInt()) % 36).let { if (it < 10) ('0' + it).toString() else ('A' + it - 10).toString() }, x, y, tp) } }
                tp.textAlign = Paint.Align.LEFT; tp.typeface = bold
            }
            10 -> { // data tunnel: frames rushing towards the viewer
                fill.color = Color.rgb(2, 3, 10); c.drawRect(r, fill)
                stroke.strokeWidth = 2.5f
                for (k in 0 until 10) { val f = ((k / 10f + t * 0.35f) % 1f); val z = f * f
                    val hw = 40f + z * 640f; val hh = 26f + z * 420f
                    stroke.color = withAlpha(if (k % 2 == 0) acc else acc2, (30 + 200 * z).toInt())
                    c.drawRect(W / 2 - hw, STAGE_Y - hh, W / 2 + hw, STAGE_Y + hh, stroke) }
            }
            11 -> { // HUD rings: rotating dashed rings and ticks, like a heads-up display
                stroke.strokeWidth = 3f
                for (k in 0 until 4) { val rad = 210f + k * 70f
                    stroke.color = withAlpha(if (k % 2 == 0) acc else Color.WHITE, 90 - k * 12)
                    stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(18f + k * 10, 14f), t * (40f + k * 25) * (if (k % 2 == 0) 1 else -1))
                    c.drawCircle(W / 2, STAGE_Y, rad, stroke) }
                stroke.pathEffect = null
                for (k in 0 until 36) { val a = k * PI.toFloat() / 18 + t * 0.2f; val r1 = if (k % 3 == 0) 470f else 485f
                    stroke.color = withAlpha(acc, 80); c.drawLine(W / 2 + cos(a) * r1, STAGE_Y + sin(a) * r1, W / 2 + cos(a) * 500f, STAGE_Y + sin(a) * 500f, stroke) }
            }
            12 -> { // blueprint: deep blue paper with a fine technical grid
                fill.color = Color.rgb(14, 40, 92); c.drawRect(r, fill)
                stroke.strokeWidth = 1f
                var x = 0f; while (x < W) { stroke.color = Color.argb(if ((x / 30).toInt() % 5 == 0) 70 else 28, 200, 225, 255); c.drawLine(x, r.top, x, r.bottom, stroke); x += 30f }
                var y = r.top; while (y < r.bottom) { stroke.color = Color.argb(if (((y - r.top) / 30).toInt() % 5 == 0) 70 else 28, 200, 225, 255); c.drawLine(r.left, y, r.right, y, stroke); y += 30f }
            }
            else -> { // floor grid sliding towards the viewer (the original stage)
                stroke.strokeWidth = 1.5f
                val horizon = STAGE_Y + 140f
                val off = ((lt * 0.5) % 1.0).toFloat()
                for (k in 0 until 10) { val f = (k + off) / 10f; val y = horizon + (r.bottom - horizon) * f * f
                    stroke.color = withAlpha(acc, (18 + 55 * f).toInt()); c.drawLine(r.left, y, r.right, y, stroke) }
                for (k in -7..7) { stroke.color = withAlpha(acc, 30); c.drawLine(W / 2 + k * 34f, horizon, W / 2 + k * 190f, r.bottom, stroke) }
            }
        }
    }

    /** 3.24: the camera move on the 3D (8 kinds). */
    private fun stageCamera(c: Canvas, kind: Int, lt: Double, progress: Float) {
        val t = lt.toFloat()
        when (kind) {
            1 -> { val z = 0.9f + 0.25f * progress; c.scale(z, z, W / 2, STAGE_Y) }
            2 -> c.translate(0f, 70f - 90f * progress)
            3 -> c.rotate(8f * sin(t * 0.8f), W / 2, STAGE_Y)
            4 -> { val k = clamp(lt / 0.35).toFloat(); val z = 1.6f - 0.6f * (1 - (1 - k) * (1 - k)); c.scale(z, z, W / 2, STAGE_Y) }
            5 -> c.translate(-70f + 140f * progress, 0f)
            6 -> { c.scale(1f, 0.82f, W / 2, STAGE_Y); c.skew(0f, 0.04f * sin(t * 0.6f)) }
            7 -> { c.scale(1.32f, 1.32f, W / 2, STAGE_Y); c.translate(18f * sin(t * 0.5f), 10f * cos(t * 0.4f)) }
            else -> c.translate(30f * sin(t * 0.5f), 0f)
        }
    }

    /** 3.25: how the subject moves while the scene plays (steady, float, breathe, sway). */
    private fun stageMotion(c: Canvas, kind: Int, lt: Double) {
        val t = lt.toFloat()
        when (kind) {
            1 -> c.translate(0f, 16f * sin(t * 1.6f))
            2 -> { val z = 1f + 0.035f * sin(t * 2.4f); c.scale(z, z, W / 2, STAGE_Y) }
            3 -> c.rotate(3.5f * sin(t * 1.1f), W / 2, STAGE_Y + STAGE_SIZE)
        }
    }

    /** 3.25: the lighting mood: a coloured key light from the upper left and a rim light from the right (added light). */
    private fun stageLight(c: Canvas, r: RectF, kind: Int, lt: Double) {
        val (key, rim) = StageLooks.LIGHT_COLORS.getOrElse(kind) { StageLooks.LIGHT_COLORS[0] }
        val t = lt.toFloat()
        fill.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN)
        fill.shader = RadialGradient(W * 0.22f + 30f * sin(t * 0.3f), STAGE_Y - 260f, 620f, withAlpha(key, if (kind == 0) 30 else 64), 0, Shader.TileMode.CLAMP)
        c.drawRect(r, fill)
        fill.shader = RadialGradient(W * 0.92f, STAGE_Y + 60f, 460f, withAlpha(rim, if (kind == 0) 22 else 58), 0, Shader.TileMode.CLAMP)
        c.drawRect(r, fill)
        fill.shader = null; fill.xfermode = null
        if (kind == 6) { // noir: crush the colour and darken the edges
            fill.shader = RadialGradient(W / 2, STAGE_Y, 600f, 0, Color.argb(130, 0, 0, 0), Shader.TileMode.CLAMP); c.drawRect(r, fill); fill.shader = null
        }
    }

    /** 3.24: how the 3D arrives in the first 0.7 s (6 kinds). */
    private fun stageEntrance(c: Canvas, kind: Int, lt: Double) {
        val k = clamp(lt / 0.7).toFloat(); if (k >= 1f) return
        val e = 1 - (1 - k) * (1 - k) * (1 - k)
        when (kind) {
            1 -> { val z = outBack(lt / 0.7).toFloat().coerceAtLeast(0.01f); c.scale(z, z, W / 2, STAGE_Y) }
            2 -> { c.rotate(-90f * (1 - e), W / 2, STAGE_Y); c.scale(0.4f + 0.6f * e, 0.4f + 0.6f * e, W / 2, STAGE_Y) }
            3 -> { val b = if (k < 0.6f) -360f * (1 - k / 0.6f).let { it * it } else -40f * sin((k - 0.6f) / 0.4f * PI.toFloat()); c.translate(0f, b) }
            4 -> c.translate(-560f * (1 - e), 0f)
            5 -> c.scale(e.coerceAtLeast(0.02f), 1f, W / 2, STAGE_Y)
            else -> c.translate(0f, 240f * (1 - e))
        }
    }

    /** The word or number the 3D text shot shows: the stat's number, "?" for a question, the hook's key word. */
    private fun label3d(s: Scene): String = when (s.type.lowercase(Locale.ROOT)) {
        "question" -> "?"
        "stat" -> Regex("[$€£]?\\d[\\d.,]*\\s?[%KMBkmb+x]?").find(s.value.ifBlank { s.text })?.value?.trim() ?: "?"
        else -> (s.highlight.ifBlank { s.text.split(" ").maxByOrNull { it.length } ?: "" }).uppercase(Locale.ROOT).filter { it.isLetterOrDigit() || it in "%$+" }.ifBlank { "?" }
    }

    /** The viewer is the judge: the verdict question and two answer cards (A / B) to comment. */
    private fun verdictOutro(c: Canvas, s: Scene, lt: Double) = abCards(c, s, lt, "⚖️", "Comment A or B 👇", "verdictq")

    /** A question with two opposite answer cards (A / B): the mid-video judge poll and the verdict ending. */
    private fun abCards(c: Canvas, s: Scene, lt: Double, defaultEmoji: String, footer: String, key: String) {
        val e = s.emoji.ifBlank { defaultEmoji }
        emoji(c, e, W / 2, 430f + (sin(4 * lt) * 8).toFloat(), outBack(lt / 0.45).toFloat() * 170f)
        drawBlock(c, block(key, upper(s.text.ifBlank { s.say }), display, 96f, zoneW, 300f), W / 2, 680f, clamp((lt - 0.1) / 0.3).toFloat())
        val cols = listOf(palette.accent, palette.accent2)
        for (k in 0..1) {
            val a = clamp((lt - 0.45 - k * 0.2) / 0.3).toFloat()
            if (a <= 0f) continue
            val pop = spring((lt - 0.45 - k * 0.2) / 0.5).toFloat()
            val top = 860f + k * 150f
            c.save(); c.scale(pop, pop, W / 2, top + 55f)
            card(c, SIDE, top, W - SIDE, top + 116f, withAlpha(Color.rgb(20, 20, 28), (210 * a).toInt()), 30f)
            fill.shader = null; fill.color = withAlpha(cols[k], (255 * a).toInt())
            c.drawCircle(SIDE + 62f, top + 58f, 40f, fill)
            tp.typeface = black; tp.textSize = 52f; tp.textAlign = Paint.Align.CENTER; tp.color = withAlpha(Color.BLACK, (255 * a).toInt())
            c.drawText(if (k == 0) "A" else "B", SIDE + 62f, top + 76f, tp)
            tp.typeface = bold; tp.textSize = 50f; tp.textAlign = Paint.Align.LEFT; tp.color = withAlpha(Color.WHITE, (255 * a).toInt())
            c.drawText(TextUtils.ellipsize(s.items[k], tp, zoneW - 150f, TextUtils.TruncateAt.END).toString(), SIDE + 130f, top + 76f, tp)
            c.restore()
        }
        val b = clamp((lt - 1.0) / 0.3).toFloat()
        if (b > 0f) {
            tp.typeface = bold; tp.textSize = 44f; tp.textAlign = Paint.Align.CENTER; tp.color = withAlpha(readable(palette.text), (255 * b).toInt())
            c.drawText(footer, W / 2, if (split3d) 1158f else 1210f, tp)
            tp.textAlign = Paint.Align.LEFT
        }
    }

    /** A matching picture or clip behind a talking scene, toned into the look so the words stay readable. */
    private fun backdrop(c: Canvas, index: Int, lt: Double, dur: Double) {
        val m = media[index]?.get(this) ?: return
        val frame = m.frameAt(lt)
        val zoom = max(W / frame.width, H / frame.height) * (1.06f + 0.07f * clamp(lt / dur.coerceAtLeast(1.0)).toFloat())
        val w = frame.width * zoom
        val h = frame.height * zoom
        val left = (W - w) / 2 + (8 * lt).toFloat() - 16f
        val top = (H - h) / 2
        fill.shader = null
        fill.alpha = (255 * clamp(lt / 0.25)).toInt().coerceAtLeast(60)
        fill.isFilterBitmap = true
        c.drawBitmap(frame, Rect(0, 0, frame.width, frame.height), RectF(left, top, left + w, top + h), fill)
        fill.alpha = 255
        val base = if (look.paper) Color.rgb(244, 237, 222) else palette.bgTop
        scrim.shader = LinearGradient(
            0f, 0f, 0f, H,
            // 3.31 (owner: "I only see 1 or 2 pictures"): the wash hid 65-90% of every background picture, so they
            // did not read as pictures. Now the picture shows clearly in the middle; the text keeps its shadow.
            intArrayOf(withAlpha(base, BACKDROP_SCRIM[0]), withAlpha(base, BACKDROP_SCRIM[1]), withAlpha(base, BACKDROP_SCRIM[2]), withAlpha(base, BACKDROP_SCRIM[3])),
            floatArrayOf(0f, 0.32f, 0.62f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, W, H, scrim)
        scrim.shader = null
    }

    /** A glass pill with the logo and name, for scenes that mention a brand. */
    private fun badge(c: Canvas, s: Scene, index: Int, lt: Double) {
        if (s.type == "logo") return
        // 3.27: in the split screen the top half is moved up, so the badge sits lower (it was above the frame before).
        val cy = if (split3d) 345f else 244f
        val extras = extraLogos[index].orEmpty()
        if (extras.isNotEmpty()) logoRow(c, extras, cy + (if (logos[index] != null && !(split3d && shots.getOrNull(index) == 11)) 112f else 0f), lt)
        if (split3d && shots.getOrNull(index) == 11) return // the official logo turns on the 3D coin below instead
        if (s.brand.isBlank()) return
        if (index == 0 && seriesName.isNotBlank()) return // the series badge sits there
        if (s.type == "photo" && media[index]?.get(this) == null) return // that scene already became the logo scene
        val logo = logos[index] ?: return
        val pop = spring((lt - 0.15) / 0.6).toFloat()
        if (pop <= 0.01f) return
        tp.typeface = bold
        tp.textSize = 50f
        val name = s.brand.take(22)
        val tw = tp.measureText(name)
        val h = 124f
        val w = h + 20f + tw + 36f
        c.save()
        c.scale(pop, pop, W / 2, cy)
        fill.shader = null
        fill.color = Color.argb(150, 10, 12, 22)
        rect.set(W / 2 - w / 2, cy - h / 2, W / 2 + w / 2, cy + h / 2)
        c.drawRoundRect(rect, h / 2, h / 2, fill)
        stroke.shader = null
        stroke.strokeWidth = 2f
        stroke.color = Color.argb(70, 255, 255, 255)
        c.drawRoundRect(rect, h / 2, h / 2, stroke)
        drawLogoTile(c, logo, W / 2 - w / 2 + h / 2 + 6f, cy, h - 20f, -1f)
        tp.color = Color.WHITE
        tp.textAlign = Paint.Align.LEFT
        c.drawText(name, W / 2 - w / 2 + h + 20f, cy + 18f, tp)
        c.restore()
    }

    /** 3.27: a row of round logo tiles popping in one after another (every other company or tool in the line). */
    private fun logoRow(c: Canvas, row: List<Logo>, cy: Float, lt: Double) {
        val size = 92f; val gap = 22f
        val total = row.size * size + (row.size - 1) * gap
        row.forEachIndexed { k, logo ->
            val pop = spring((lt - 0.35 - k * 0.18) / 0.5).toFloat(); if (pop <= 0.01f) return@forEachIndexed
            val x = W / 2 - total / 2 + size / 2 + k * (size + gap)
            c.save(); c.scale(pop, pop, x, cy)
            fill.shader = null; fill.color = Color.argb(160, 10, 12, 22); c.drawCircle(x, cy, size / 2 + 10f, fill)
            stroke.shader = null; stroke.strokeWidth = 2f; stroke.color = Color.argb(70, 255, 255, 255); c.drawCircle(x, cy, size / 2 + 10f, stroke)
            drawLogoTile(c, logo, x, cy, size, -1f)
            c.restore()
        }
    }

    // ---------------- Data scenes ----------------

    /** "Label: number" -> label and number (commas and units allowed). */
    private fun parseItem(item: String): Pair<String, Double?> {
        val i = item.lastIndexOf(':')
        if (i <= 0) return item to null
        val num = Regex("-?[0-9][0-9,]*\\.?[0-9]*").find(item.substring(i + 1))?.value?.replace(",", "")?.toDoubleOrNull()
        return item.substring(0, i).trim() to num
    }

    /** Animated horizontal bar chart: bars grow one after another, numbers count up. */
    private fun chart(c: Canvas, s: Scene, lt: Double, dur: Double) {
        val parsed = s.items.take(5).map { parseItem(it) }
        val values = parsed.mapNotNull { it.second }
        if (values.size < 2) { list(c, s, lt, dur, numbered = false); return }
        // Variants: years on the labels -> line graph; shares adding up to ~100% -> donut.
        if (parsed.size >= 3 && parsed.all { Regex("\\b(1[5-9]|20)\\d\\d\\b").containsMatchIn(it.first) }) { lineGraph(c, s, parsed, lt, dur); return }
        if (parsed.size in 2..5 && values.all { it in 0.0..100.0 } && values.sum() in 85.0..115.0) { donut(c, s, parsed, lt, dur); return }
        var top = ZONE_TOP + 20f
        if (s.text.isNotBlank()) {
            val title = block("charttitle", upper(s.text), display, 80f, zoneW, 200f, palette.accent)
            drawBlock(c, title, W / 2, top + title.height / 2f, outCubic(lt / 0.3).toFloat())
            top += title.height + 60f
        }
        val maxV = values.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9)
        val rowH = min((ZONE_BOTTOM - top) / parsed.size, 240f)
        val delays = itemDelays(parsed.size, dur)
        val barLeft = SIDE
        val barMax = W - 2 * SIDE
        parsed.forEachIndexed { i, (label, v) ->
            val grow = outCubic((lt - delays[i]) / 0.7).toFloat()
            if (grow <= 0f) return@forEachIndexed
            val y = top + i * rowH
            tp.typeface = bold
            tp.textSize = 56f
            tp.color = withAlpha(Color.WHITE, (255 * min(1f, grow * 2)).toInt())
            tp.textAlign = Paint.Align.LEFT
            c.drawText(label.take(26), barLeft, y + 54f, tp)
            val frac = ((v ?: 0.0) / maxV).toFloat().coerceIn(0.03f, 1f)
            val bw = barMax * frac * grow
            val by = y + 76f
            val bh = (rowH - 104f).coerceIn(56f, 110f)
            fill.color = Color.WHITE // full opacity; earlier drawing may have left the paint translucent
            fill.shader = LinearGradient(barLeft, 0f, barLeft + barMax, 0f, palette.accent, palette.accent2, Shader.TileMode.CLAMP)
            rect.set(barLeft, by, barLeft + bw, by + bh)
            c.drawRoundRect(rect, 18f, 18f, fill)
            fill.shader = null
            val shown = (v ?: 0.0) * grow
            val txt = if ((v ?: 0.0) % 1.0 == 0.0) String.format(Locale.US, "%,d", shown.toLong()) else String.format(Locale.US, "%.1f", shown)
            tp.typeface = black
            tp.textSize = 58f
            tp.color = Color.WHITE
            val tw = tp.measureText(txt)
            val inside = bw > tw + 40f
            tp.color = if (inside) Color.BLACK else Color.WHITE
            c.drawText(txt, if (inside) barLeft + bw - tw - 20f else barLeft + bw + 16f, by + bh / 2 + 20f, tp)
        }
    }

    /** Vertical timeline drawn downwards; each event pops in on its dot. */
    private fun timelineScene(c: Canvas, s: Scene, lt: Double, dur: Double) {
        val items = s.items.take(4)
        if (items.isEmpty()) { statement(c, s, lt); return }
        var top = ZONE_TOP + 20f
        if (s.text.isNotBlank()) {
            val title = block("tltitle", upper(s.text), display, 80f, zoneW, 200f, palette.accent)
            drawBlock(c, title, W / 2, top + title.height / 2f, outCubic(lt / 0.3).toFloat())
            top += title.height + 60f
        }
        val step = min((ZONE_BOTTOM - top) / items.size, 230f)
        val lineX = SIDE + 50f
        val delays = itemDelays(items.size, dur)
        val lineEnd = top + step * (items.size - 1) * outCubic(lt / (delays.last() + 0.5)).toFloat()
        stroke.shader = null
        stroke.strokeWidth = 8f
        stroke.color = withAlpha(palette.accent2, 160)
        c.drawLine(lineX, top + 30f, lineX, lineEnd + 30f, stroke)
        items.forEachIndexed { i, item ->
            val k = spring((lt - delays[i]) / 0.5).toFloat()
            if (k <= 0.01f) return@forEachIndexed
            val y = top + i * step + 30f
            fill.shader = null
            fill.color = palette.accent
            c.drawCircle(lineX, y, 22f * k, fill)
            val parts = item.split(Regex("\\s+[—–-]\\s+|:\\s+"), limit = 2)
            val when_ = parts[0].trim()
            val what = parts.getOrElse(1) { "" }.trim()
            c.save()
            c.translate((1 - k) * 80f, 0f)
            tp.typeface = black
            tp.textSize = 70f
            tp.color = palette.accent
            tp.textAlign = Paint.Align.LEFT
            c.drawText(when_.take(16), lineX + 60f, y + 24f, tp)
            if (what.isNotBlank()) {
                val body = block("tl$i", what, bold, 62f, W - lineX - 60f - SIDE, step - 90f)
                c.save()
                c.translate(lineX + 60f, y + 50f)
                body.draw(c)
                c.restore()
            }
            c.restore()
        }
    }

    /** A quote card: big quote marks, the words, and the speaker with their photo in a ring. */
    private fun quote(c: Canvas, s: Scene, index: Int, lt: Double) {
        val m = media[index]?.get(this)
        val cy = zoneMid - 60f
        if (m != null) {
            val k = spring(lt / 0.6).toFloat()
            val r = 150f * k
            val f = m.frameAt(lt)
            c.save()
            path.reset()
            path.addCircle(W / 2, ZONE_TOP + 170f, r, Path.Direction.CW)
            c.clipPath(path)
            val sc = max(2 * r / f.width, 2 * r / f.height)
            val w = f.width * sc
            val h = f.height * sc
            fill.shader = null
            fill.alpha = 255
            fill.isFilterBitmap = true
            // Faces sit in the upper part of portraits: anchor a little above centre.
            c.drawBitmap(f, Rect(0, 0, f.width, f.height), RectF(W / 2 - w / 2, ZONE_TOP + 170f - h * 0.38f, W / 2 + w / 2, ZONE_TOP + 170f + h * 0.62f), fill)
            c.restore()
            stroke.shader = null
            stroke.strokeWidth = 8f
            stroke.color = palette.accent
            c.drawCircle(W / 2, ZONE_TOP + 170f, r + 6f, stroke)
        }
        tp.typeface = black
        tp.textSize = 260f
        tp.color = withAlpha(palette.accent, 90)
        tp.textAlign = Paint.Align.CENTER
        c.drawText("\u201C", W / 2, cy - 40f, tp)
        tp.textAlign = Paint.Align.LEFT
        val a = clamp((lt - 0.15) / 0.35).toFloat()
        val textCy = if (m != null) cy + 160f else cy + 60f
        drawBlock(c, block("quote", s.text.ifBlank { s.say }, black, 96f, zoneW, 440f), W / 2, textCy, a)
        if (s.label.isNotBlank()) {
            val b = clamp((lt - 0.45) / 0.3).toFloat()
            drawBlock(c, block("quoteby", "— " + s.label, bold, 52f, zoneW, 100f, palette.accent), W / 2, textCy + 270f, b)
        }
    }

    private fun outro(c: Canvas, s: Scene, lt: Double) {
        if (s.items.size >= 2) { verdictOutro(c, s, lt); return }
        if (look.glass) { glassOutro(c, s, lt); return }
        val e = s.emoji.ifBlank { scenes.firstOrNull()?.emoji ?: "" }.ifBlank { "💬" }
        emoji(c, e, W / 2, 490f + (sin(4 * lt) * 10).toFloat(), outBack(lt / 0.45).toFloat() * 220f)
        drawBlock(
            c, block("outro", upper(s.text.ifBlank { s.say }), display, 112f, zoneW, 520f),
            W / 2, zoneMid + 90f, clamp((lt - 0.1) / 0.3).toFloat()
        )
        val a = clamp((lt - 0.5) / 0.3).toFloat()
        if (a > 0f) {
            val label = "COMMENT BELOW 👇"
            tp.typeface = bold
            tp.textSize = 52f
            val half = (tp.measureText(label) + 80f) / 2
            val alpha = (255 * a).toInt()
            val pop = spring((lt - 0.5) / 0.5).toFloat()
            c.save()
            c.scale(pop, pop, W / 2, 1150f)
            card(c, W / 2 - half, 1100f, W / 2 + half, 1200f, withAlpha(palette.accent, alpha), 50f)
            tp.color = Color.BLACK
            tp.alpha = alpha
            tp.textAlign = Paint.Align.CENTER
            c.drawText(label, W / 2, 1168f, tp)
            tp.textAlign = Paint.Align.LEFT
            c.restore()
        }
    }

    // ---------------- Hook intro (first ~5 seconds) ----------------

    private val hookColors: List<Int> = run {
        val base = listOf(
            Color.rgb(255, 61, 113), Color.rgb(255, 214, 10), Color.rgb(0, 229, 255),
            Color.rgb(124, 255, 107), Color.rgb(179, 136, 255), Color.rgb(255, 138, 0),
        )
        val k = Math.floorMod(scenes.firstOrNull()?.say?.hashCode() ?: 0, base.size)
        base.drop(k) + base.take(k)
    }

    /** When the hook's key word is spoken (its emphasis word, else its last word). */
    private val hookWordAt: Double = run {
        val end = timeline.spans.firstOrNull()?.end ?: 0.0
        emphasisTimes.firstOrNull { it < end } ?: timeline.words.lastOrNull { it.scene == 0 }?.start ?: 0.6
    }

    private val hookWord: String = run {
        val w = timeline.words.firstOrNull { it.scene == 0 && kotlin.math.abs(it.start - hookWordAt) < 1e-6 }?.text
            ?: scenes.firstOrNull()?.emphasis ?: ""
        upper(w.trim(',', '.', '!', '?', ';', ':', '"'))
    }

    private data class Bit(val angle: Double, val speed: Double, val size: Float, val color: Int, val shape: Int, val spin: Double)

    private val confetti: List<Bit> = run {
        val r = java.util.Random((scenes.firstOrNull()?.say?.hashCode() ?: 1).toLong())
        List(42) {
            Bit(r.nextDouble() * 2 * Math.PI, 900 + r.nextDouble() * 1500, 14f + r.nextFloat() * 22f,
                hookColors[it % hookColors.size], it % 3, (r.nextDouble() - 0.5) * 14)
        }
    }

    private fun shake(t: Double): Pair<Float, Float> {
        var a = 0.0
        if (t in 0.03..0.5) a = 22 * kotlin.math.exp(-(t - 0.03) * 9)
        val w = t - hookWordAt
        if (w in 0.0..0.35) a = max(a, 14 * kotlin.math.exp(-w * 11))
        if (a < 0.3) return 0f to 0f
        return (a * sin(t * 97)).toFloat() to (a * cos(t * 83)).toFloat()
    }

    /** Vivid rotating sunburst behind the hook: loud colour in the first frames, fading out by ~5 s. */
    private fun hookBackdrop(c: Canvas, t: Double) {
        if (t > HOOK_FX_END) return
        val fade = (1 - clamp((t - 1.6) / (HOOK_FX_END - 1.6))).toFloat()
        val strength = (if (look.glass || look.paper) 0.55f else 0.75f) * fade
        if (strength <= 0.01f) return
        val cx = W / 2
        val cy = zoneMid - 60f
        val rays = 16
        val rot = (t * 22).toFloat()
        fill.shader = null
        for (i in 0 until rays) {
            val a0 = Math.toRadians((i * 360.0 / rays) + rot)
            val a1 = Math.toRadians(((i + 0.5) * 360.0 / rays) + rot)
            path.reset()
            path.moveTo(cx, cy)
            path.lineTo(cx + (2400 * kotlin.math.cos(a0)).toFloat(), cy + (2400 * sin(a0)).toFloat())
            path.lineTo(cx + (2400 * kotlin.math.cos(a1)).toFloat(), cy + (2400 * sin(a1)).toFloat())
            path.close()
            fill.color = withAlpha(hookColors[i % 3], (70 * strength).toInt())
            c.drawPath(path, fill)
        }
        // A soft colour bloom at the centre so the text stays readable.
        fill.shader = RadialGradient(cx, cy, 700f, intArrayOf(withAlpha(palette.bgTop, (230 * strength).toInt()), withAlpha(palette.bgTop, 0)), null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, 700f, fill)
        fill.shader = null
    }

    /** RGB split: the scene drawn again in red and cyan, offset sideways, for a few frames. */
    private fun glitch(c: Canvas, index: Int, lt: Double, dur: Double, t: Double) {
        val off = 16f
        for ((dx, matrix) in listOf(
            -off to floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.55f, 0f),
            off to floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 0.55f, 0f),
        )) {
            val p = Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(matrix)) }
            c.saveLayer(0f, 0f, W, H, p)
            c.translate(dx, 0f)
            drawScene(c, index, lt, dur, t, alpha = 1f, scale = 1f)
            c.restore()
        }
    }

    private fun hookOverlay(c: Canvas, t: Double) {
        if (t > HOOK_FX_END + 0.5) return
        val cx = W / 2
        val cy = zoneMid - 60f
        // Confetti burst.
        val ct = t - 0.05
        if (ct in 0.0..1.8) {
            val a = (1 - clamp((ct - 1.1) / 0.7)).toFloat()
            for (b in confetti) {
                val d = b.speed * (1 - kotlin.math.exp(-ct * 3.2)) / 3.2
                val x = cx + (d * kotlin.math.cos(b.angle)).toFloat()
                val y = cy + (d * sin(b.angle)).toFloat() + (380 * ct * ct).toFloat()
                fill.shader = null
                fill.color = withAlpha(b.color, (255 * a).toInt())
                c.save()
                c.translate(x, y)
                c.rotate((b.spin * ct * 60).toFloat())
                when (b.shape) {
                    0 -> c.drawCircle(0f, 0f, b.size / 2, fill)
                    1 -> c.drawRect(-b.size / 2, -b.size / 4, b.size / 2, b.size / 4, fill)
                    else -> { path.reset(); path.moveTo(0f, -b.size / 2); path.lineTo(b.size / 2, b.size / 2); path.lineTo(-b.size / 2, b.size / 2); path.close(); c.drawPath(path, fill) }
                }
                c.restore()
            }
        }
        // Shockwave rings: at the start and when the key word lands.
        for ((at, col) in listOf(0.05 to hookColors[0], hookWordAt to hookColors[1])) {
            val rt = t - at
            if (rt !in 0.0..0.6) continue
            val k = (rt / 0.6).toFloat()
            stroke.shader = null
            stroke.strokeWidth = 26f * (1 - k) + 2f
            stroke.color = withAlpha(col, (230 * (1 - k)).toInt())
            c.drawCircle(cx, cy, 120f + 900f * outCubic(k.toDouble()).toFloat(), stroke)
        }
        // Key-word sticker: slams in, tilted, in a loud colour, and stays through the hook.
        val st = t - hookWordAt
        val hookEnd = timeline.spans.firstOrNull()?.end ?: 0.0
        if (hookWord.isNotBlank() && st >= 0 && t < hookEnd + 0.1) {
            val k = outBack(st / 0.22).toFloat()
            tp.typeface = black
            tp.textSize = 96f
            tp.shader = null
            tp.clearShadowLayer()
            val w = tp.measureText(hookWord) + 70f
            val h = 140f
            c.save()
            c.translate(cx, ZONE_TOP + 40f)
            c.rotate(-7f + 3f * sin(t * 3).toFloat())
            val sc = 2.2f - 1.2f * k
            c.scale(sc, sc)
            shadowPaint.color = Color.argb(120, 0, 0, 0)
            rect.set(-w / 2 + 10f, -h / 2 + 14f, w / 2 + 10f, h / 2 + 14f)
            c.drawRoundRect(rect, 26f, 26f, shadowPaint)
            fill.shader = null
            fill.color = hookColors[1]
            rect.set(-w / 2, -h / 2, w / 2, h / 2)
            c.drawRoundRect(rect, 26f, 26f, fill)
            stroke.strokeWidth = 8f
            stroke.color = Color.rgb(20, 20, 20)
            c.drawRoundRect(rect, 26f, 26f, stroke)
            tp.color = Color.rgb(20, 20, 20)
            tp.textAlign = Paint.Align.CENTER
            c.drawText(hookWord, 0f, 34f, tp)
            tp.textAlign = Paint.Align.LEFT
            c.restore()
        }
        // Impact flash on the second frame (frame 1 stays clean for the feed preview).
        if (t in 0.03..0.2) {
            fill.shader = null
            fill.color = Color.argb((150 * (1 - (t - 0.03) / 0.17)).toInt(), 255, 255, 255)
            c.drawRect(0f, 0f, W, H, fill)
        }
        // Colour-stripe wipe across the cut from the hook to the next scene.
        if (timeline.spans.size > 1) {
            val wt = t - (timeline.spans[1].start - 0.14)
            val dur = 0.42
            if (wt in 0.0..dur) {
                val k = (wt / dur).toFloat()
                for (i in 0 until 3) {
                    val lag = i * 0.12f
                    val p = ((k - lag) / (1 - 0.24f)).coerceIn(0f, 1f)
                    if (p <= 0f || p >= 1f) continue
                    val x = -W * 1.2f + p * W * 3.2f
                    c.save()
                    c.rotate(-18f, W / 2, H / 2)
                    fill.shader = null
                    fill.color = hookColors[i + 2]
                    c.drawRect(x - 260f, -400f, x + 260f, H + 400f, fill)
                    c.restore()
                }
            }
        }
    }

    // ---------------- Motion library: entrances, cameras, overlays, transitions, motifs, emphasis ----------------

    /**
     * Text entrance for one line of a block (progress [p] 0..1), in coordinates centred on the block.
     * Returns false when the line should not be drawn yet.
     */
    private fun entranceTransform(c: Canvas, kind: Int, p: Float, lw: Float, midY: Float, lh: Float): Boolean {
        val e = outCubic(p.toDouble()).toFloat()
        val b = outBack(p.toDouble()).toFloat()
        when (kind) {
            1 -> c.translate(0f, 90f * (1 - e))                                  // slide-up
            2 -> c.translate(0f, -90f * (1 - e))                                 // slide-down
            3 -> c.translate(260f * (1 - e), 0f)                                 // slide-in-right
            4 -> c.translate(-260f * (1 - e), 0f)                                // slide-in-left
            5 -> { val sc = 2.2f - 1.2f * b; c.scale(sc, sc, 0f, midY) }          // slam
            6 -> { val sc = 4f - 3f * e; c.scale(sc, sc, 0f, midY) }              // giant-zoom-out
            7 -> { val sc = spring(p.toDouble()).toFloat(); c.scale(sc, sc, 0f, midY) } // pop
            8 -> c.clipRect(-lw / 2 - 20f, -10000f, -lw / 2 + (lw + 40f) * p, 10000f) // typewriter
            9 -> { c.clipRect(-10000f, midY - lh / 2 - 10f, 10000f, midY + lh / 2 + 30f); c.translate(0f, lh * (1 - e)) } // mask-reveal-up
            10 -> { c.clipRect(-lw / 2 - 20f, -10000f, -lw / 2 + (lw + 40f) * e, 10000f); c.translate(-60f * (1 - e), 0f) } // mask-reveal-left
            11 -> c.clipRect(-10000f, midY - lh * e / 2 - 4f, 10000f, midY + lh * e / 2 + 20f) // split-open
            12 -> { cam.save(); cam.rotateX(90f * (1 - e)); cam.getMatrix(camMatrix); cam.restore()
                    camMatrix.preTranslate(0f, -midY); camMatrix.postTranslate(0f, midY); c.concat(camMatrix) } // flip-x
            13 -> { cam.save(); cam.rotateY(90f * (1 - e)); cam.getMatrix(camMatrix); cam.restore(); c.concat(camMatrix) } // flip-y
            14 -> { val sp = spring(p.toDouble()).toFloat(); c.scale(1.6f - 0.6f * sp, 0.4f + 0.6f * sp, 0f, midY) } // elastic
            15 -> { val y = -300f * (1 - bounceOut(p)); c.translate(0f, y) }      // bounce-drop
            16 -> { c.translate(0f, 18f * (1 - e)); if (p < 0.5f) c.scale(1.04f, 1.04f, 0f, midY) } // blur-in (ghosting via alpha below)
            17 -> { if (p < 0.6f) c.translate(((sin(p * 90.0) * 40) * (1 - p)).toFloat(), 0f) } // glitch-in
            18 -> c.scale(1.45f - 0.45f * e, 1f, 0f, midY)                       // tracking-in
            19 -> { c.rotate(-24f * (1 - b), 0f, midY); val sc = 0.6f + 0.4f * b; c.scale(sc, sc, 0f, midY) } // rotate-in
        }
        return true
    }

    private fun bounceOut(p: Float): Float {
        val x = p.coerceIn(0f, 1f)
        return when {
            x < 1 / 2.75f -> 7.5625f * x * x
            x < 2 / 2.75f -> { val y = x - 1.5f / 2.75f; 7.5625f * y * y + 0.75f }
            x < 2.5 / 2.75f -> { val y = x - 2.25f / 2.75f; 7.5625f * y * y + 0.9375f }
            else -> { val y = x - 2.625f / 2.75f; 7.5625f * y * y + 0.984375f }
        }
    }

    /** Per-scene camera move on top of the slow push-in. */
    private fun cameraMove(c: Canvas, kind: Int, lt: Double, dur: Double) {
        val p = clamp(lt / dur).toFloat()
        when (kind) {
            1 -> { val sc = 1.07f - 0.07f * p; c.scale(sc, sc, W / 2, H * 0.45f) }                  // pull-out
            2 -> c.translate(40f - 80f * p, 0f)                                                     // pan-left
            3 -> c.translate(-40f + 80f * p, 0f)                                                    // pan-right
            4 -> c.rotate(2.5f * outCubic(lt / 0.5).toFloat(), W / 2, H * 0.45f)                     // dutch-tilt
            5 -> c.translate((6 * sin(lt * 2.3) + 3 * sin(lt * 5.1)).toFloat(), (5 * cos(lt * 1.9) + 2 * sin(lt * 4.3)).toFloat()) // handheld
            6 -> { cam.save(); cam.rotateY((6 * sin(lt * 0.9)).toFloat()); cam.getMatrix(camMatrix); cam.restore()
                   camMatrix.preTranslate(-W / 2, -H * 0.45f); camMatrix.postTranslate(W / 2, H * 0.45f); c.concat(camMatrix) } // orbit-sway
            7 -> { val sc = 1f + 0.22f * (1f - outCubic(lt / 0.22).toFloat()); c.scale(sc, sc, W / 2, H * 0.45f) } // crash-zoom
            8 -> c.translate(0f, (10 * sin(lt * 2.0)).toFloat())                                    // float-bob
            9 -> c.rotate(4f * (1f - outCubic(lt / 0.5).toFloat()), W / 2, H * 0.45f)                // rotate-settle
        }
    }

    /** Decorative overlay for a scene (drawn with the scene, so it moves with transitions). */
    private fun sceneOverlay(c: Canvas, kind: Int, lt: Double, dur: Double) {
        if (kind == 0) return
        // Never cover a logo badge (corner brackets and the timer ring sit in the same place).
        if ((kind == 1 || kind == 5) && logos[curScene] != null) return
        val a = clamp(lt / 0.3).toFloat()
        val col = palette.accent
        stroke.shader = null; fill.shader = null
        when (kind) {
            1 -> { // corner brackets that snap in
                val k = outBack(lt / 0.4).toFloat(); val m = 70f + 30f * (1 - k); val len = 90f
                stroke.strokeWidth = 8f; stroke.color = withAlpha(col, (230 * a).toInt())
                for ((x, y, sx, sy) in listOf(floatArrayOf(m, ZONE_TOP - 40f, 1f, 1f), floatArrayOf(W - m, ZONE_TOP - 40f, -1f, 1f), floatArrayOf(m, ZONE_BOTTOM + 20f, 1f, -1f), floatArrayOf(W - m, ZONE_BOTTOM + 20f, -1f, -1f)).map { it.toList() }) {
                    c.drawLine(x, y, x + len * sx, y, stroke); c.drawLine(x, y, x, y + len * sy, stroke)
                }
            }
            2 -> for (i in 0 until 9) { // sparkles twinkling around the centre
                val ang = i * 0.7 + lt * 0.4; val r = 330f + 60f * sin(i * 1.7).toFloat()
                val tw = (0.5 + 0.5 * sin(lt * 5 + i)).toFloat()
                star(c, W / 2 + (r * cos(ang)).toFloat(), zoneMid + (r * sin(ang)).toFloat() * 1.2f, 10f + 14f * tw, withAlpha(palette.accent2, (220 * a * tw).toInt()))
            }
            3 -> { // lens flare sweeping once
                val x = -300f + (W + 600f) * clamp((lt - 0.2) / 0.9).toFloat()
                fill.shader = RadialGradient(x, ZONE_TOP + 100f, 260f, intArrayOf(Color.argb(120, 255, 255, 255), 0), null, Shader.TileMode.CLAMP)
                c.drawCircle(x, ZONE_TOP + 100f, 260f, fill); fill.shader = null
                fill.color = Color.argb(60, 255, 255, 255); c.drawRect(x - 4f, 0f, x + 4f, H, fill)
            }
            4 -> for (i in 0 until 6) { // floating outline shapes
                val x = W * ((i * 0.37f + 0.1f) % 1f); val y = H * 0.2f + ((lt * 30 + i * 260) % (H * 0.7)).toFloat()
                stroke.strokeWidth = 5f; stroke.color = withAlpha(if (i % 2 == 0) col else palette.accent2, (110 * a).toInt())
                c.save(); c.rotate((lt * 40 + i * 50).toFloat(), x, y)
                if (i % 3 == 0) c.drawRect(x - 26f, y - 26f, x + 26f, y + 26f, stroke) else if (i % 3 == 1) c.drawCircle(x, y, 26f, stroke)
                else { path.reset(); path.moveTo(x, y - 30f); path.lineTo(x + 28f, y + 22f); path.lineTo(x - 28f, y + 22f); path.close(); c.drawPath(path, stroke) }
                c.restore()
            }
            5 -> { // timer ring counting the scene down, top right
                val cx = W - 120f; val cy = 200f
                stroke.strokeWidth = 10f; stroke.color = withAlpha(palette.text, (60 * a).toInt()); c.drawCircle(cx, cy, 40f, stroke)
                stroke.color = withAlpha(col, (255 * a).toInt()); rect.set(cx - 40f, cy - 40f, cx + 40f, cy + 40f)
                c.drawArc(rect, -90f, 360f * clamp(lt / dur).toFloat(), false, stroke)
            }
            6 -> { // arrow pointer bobbing towards the content
                val y = zoneMid + 260f; val x = 150f + (12 * sin(lt * 6)).toFloat()
                fill.color = withAlpha(palette.accent2, (240 * a).toInt())
                path.reset(); path.moveTo(x + 70f, y); path.lineTo(x, y - 40f); path.lineTo(x, y - 16f); path.lineTo(x - 60f, y - 16f)
                path.lineTo(x - 60f, y + 16f); path.lineTo(x, y + 16f); path.lineTo(x, y + 40f); path.close()
                c.save(); c.rotate(180f, x, y); c.drawPath(path, fill); c.restore()
            }
            7 -> { // highlight ring pulsing behind the content
                val ph = ((lt * 0.8) % 1.0).toFloat()
                stroke.strokeWidth = 6f; stroke.color = withAlpha(col, (150 * (1 - ph) * a).toInt())
                c.drawCircle(W / 2, zoneMid, 300f + 160f * ph, stroke)
            }
            8 -> if (lt < 0.6) { // light leak flash at the start
                val k = (1 - lt / 0.6).toFloat()
                fill.shader = RadialGradient(0f, 0f, 1100f, intArrayOf(Color.argb((150 * k).toInt(), 255, 170, 80), 0), null, Shader.TileMode.CLAMP)
                c.drawCircle(0f, 0f, 1100f, fill); fill.shader = null
            }
            9 -> { // scan band moving down
                val y = ((lt * 500) % (H + 200)).toFloat() - 100f
                fill.shader = LinearGradient(0f, y - 80f, 0f, y + 80f, intArrayOf(0, withAlpha(col, (60 * a).toInt()), 0), null, Shader.TileMode.CLAMP)
                c.drawRect(0f, y - 80f, W, y + 80f, fill); fill.shader = null
            }
            10 -> for (i in 0 until 3) { // dots orbiting the centre
                val ang = lt * 1.6 + i * 2.09
                fill.color = withAlpha(if (i == 0) col else palette.accent2, (230 * a).toInt())
                c.drawCircle(W / 2 + (380 * cos(ang)).toFloat(), zoneMid + (160 * sin(ang)).toFloat(), 14f, fill)
            }
            11 -> if (lt < 1.2) for (i in 0 until 18) { // mini confetti from the top
                val x = W * ((i * 0.53f + 0.05f) % 1f); val y = -40f + (lt * (600 + i * 25)).toFloat() + (120 * lt * lt).toFloat()
                fill.color = withAlpha(if (i % 2 == 0) col else palette.accent2, (230 * (1 - lt / 1.2)).toInt())
                c.save(); c.rotate((lt * 300 + i * 40).toFloat(), x, y); c.drawRect(x - 10f, y - 5f, x + 10f, y + 5f, fill); c.restore()
            }
        }
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill.shader = null; fill.color = color
        path.reset()
        for (i in 0 until 8) {
            val ang = Math.PI / 4 * i; val rr = if (i % 2 == 0) r else r * 0.28f
            val px = x + (rr * cos(ang)).toFloat(); val py = y + (rr * sin(ang)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close(); c.drawPath(path, fill)
    }

    /** Transitions 4-20 of the library (0-3 are drawn inline). */
    private fun moreTransitions(c: Canvas, kind: Int, k: Float, pi: Int, pt: Double, pd: Double, ci: Int, lt: Double, cd: Double, t: Double) {
        fun prev(alpha: Float = 1f, scale: Float = 1f, dx: Float = 0f, dy: Float = 0f) = drawScene(c, pi, pt, pd, t, alpha, scale, dy, dx)
        fun cur(alpha: Float = 1f, scale: Float = 1f, dx: Float = 0f, dy: Float = 0f) = drawScene(c, ci, lt, cd, t, alpha, scale, dy, dx)
        fun curOnBackground() { background(c, t); motifLayer(c, t); cur() }
        when (kind) {
            4 -> { prev(dx = -W * k); cur(dx = W * (1 - k)) }                                     // swipe-left
            5 -> { prev(dx = W * k); cur(dx = -W * (1 - k)) }                                     // swipe-right
            6 -> { prev(alpha = 1 - k, scale = 1f - 0.4f * k); for (g in 1 downTo 0) cur(alpha = k * (if (g == 0) 1f else 0.3f), scale = 1.3f - 0.3f * k + 0.05f * g) } // zoom-blur-out
            7 -> { if (k < 0.5f) prev() else cur(); fill.shader = null; fill.color = Color.argb((255 * (1 - kotlin.math.abs(k - 0.5f) * 2)).toInt(), 0, 0, 0); c.drawRect(0f, 0f, W, H, fill) } // dip-to-black
            8 -> { cur(); fill.shader = null; fill.color = Color.argb((235 * (1 - k)).toInt(), 255, 255, 255); c.drawRect(0f, 0f, W, H, fill) } // flash-white
            9 -> { cur(); c.save(); c.clipRect(0f, 0f, W / 2, H); c.translate(-W / 2 * k, 0f); background(c, t); prev(); c.restore()
                   c.save(); c.clipRect(W / 2, 0f, W, H); c.translate(W / 2 * k, 0f); background(c, t); prev(); c.restore() } // doors-vertical
            10 -> { cur(); c.save(); c.clipRect(0f, 0f, W, H / 2); c.translate(0f, -H / 2 * k); background(c, t); prev(); c.restore()
                    c.save(); c.clipRect(0f, H / 2, W, H); c.translate(0f, H / 2 * k); background(c, t); prev(); c.restore() } // doors-horizontal
            11 -> { cur(); val n = 9; val band = H / n
                    for (i in 0 until n) { c.save(); c.clipRect(0f, i * band, W, i * band + band * (1 - k)); background(c, t); prev(); c.restore() } } // blinds
            12 -> { prev(); c.save(); path.reset(); path.moveTo(W / 2, H / 2); path.arcTo(RectF(-H, -H / 2, W + H, H * 1.5f), -90f, 360f * k); path.close(); c.clipPath(path); curOnBackground(); c.restore() } // clock-wipe
            13 -> { prev(); c.save(); path.reset(); val x = -W + (W * 3) * k; path.moveTo(x - H * 0.4f, 0f); path.lineTo(x - W * 2, 0f); path.lineTo(x - W * 2, H); path.lineTo(x - H * 0.4f - H * 0.4f, H); path.close(); c.clipPath(path); curOnBackground(); c.restore() } // diagonal-wipe
            14 -> { prev(); c.save(); path.reset(); path.addCircle(W, H, 40f + k * (H * 1.2f), Path.Direction.CW); c.clipPath(path); curOnBackground(); c.restore() } // corner-circle
            15 -> { val bands = 7; val bh = H / bands
                    for (i in 0 until bands) { c.save(); c.clipRect(0f, i * bh, W, (i + 1) * bh); val off = ((sin(i * 12.9 + k * 30) * 80) * (1 - kotlin.math.abs(k - 0.5f) * 2)).toFloat()
                        c.translate(off, 0f); if (k < 0.5f) prev() else cur(); c.restore() } } // glitch-cut
            16 -> { c.save(); cam.save(); cam.rotateY(-90f * k); cam.getMatrix(camMatrix); cam.restore(); camMatrix.preTranslate(-W, -H / 2); camMatrix.postTranslate(W, H / 2); c.concat(camMatrix); prev(); c.restore()
                    c.save(); cam.save(); cam.rotateY(90f * (1 - k)); cam.getMatrix(camMatrix); cam.restore(); camMatrix.preTranslate(0f, -H / 2); camMatrix.postTranslate(0f, H / 2); c.concat(camMatrix); cur(); c.restore() } // cube-rotate
            17 -> { c.save(); cam.save(); cam.rotateY(if (k < 0.5f) 180f * k else -180f * (1 - k)); cam.getMatrix(camMatrix); cam.restore(); camMatrix.preTranslate(-W / 2, -H / 2); camMatrix.postTranslate(W / 2, H / 2); c.concat(camMatrix)
                    if (k < 0.5f) prev() else cur(); c.restore() } // card-flip
            18 -> { prev(scale = 1f - 0.08f * k); fill.shader = null; fill.color = Color.argb((120 * k).toInt(), 0, 0, 0); c.drawRect(0f, 0f, W, H, fill)
                    c.save(); c.translate(0f, H * (1 - k)); shadowPaint.color = Color.argb(140, 0, 0, 0); c.drawRect(0f, -30f, W, 30f, shadowPaint); c.clipRect(0f, 0f, W, H); background(c, t); cur(); c.restore() } // slide-over
            19 -> { c.save(); c.rotate(90f * k, W / 2, H / 2); prev(alpha = 1 - k, scale = 1f - 0.7f * k); c.restore()
                    c.save(); c.rotate(-90f * (1 - k), W / 2, H / 2); cur(alpha = k, scale = 0.3f + 0.7f * k); c.restore() } // spin-zoom
            20 -> { prev(); c.save(); path.reset(); val r = 40f + k * H
                    for (i in 0..36) { val ang = i * Math.PI * 2 / 36; val rr = r * (1 + 0.08f * sin(i * 3.1 + k * 6).toFloat())
                        val x = W / 2 + (rr * cos(ang)).toFloat(); val y = H * 0.45f + (rr * sin(ang)).toFloat(); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                    path.close(); c.clipPath(path); curOnBackground(); c.restore() } // ink-drop
        }
    }

    /** The video's background motif, softly over the background. */
    private fun motifLayer(c: Canvas, t: Double) {
        val m = motion.motif
        if (m == 0) return
        val light = luminance(palette.text) < 0.4
        val base = if (light) palette.accent else Color.WHITE
        fun col(a: Int) = withAlpha(base, if (light) (a * 0.8).toInt() else a)
        stroke.shader = null; fill.shader = null
        when (m) {
            1 -> for (i in 0 until 70) { val x = (i * 157 % 1080).toFloat(); val y = (i * 263 % 1920).toFloat(); val tw = (0.5 + 0.5 * sin(t * 2 + i)).toFloat()
                    fill.color = col((90 * tw).toInt()); c.drawCircle(x, y, 2f + 2f * tw, fill) } // starfield
            2 -> for (i in 0 until 40) { val x = (i * 211 % 1080).toFloat() + (20 * sin(t + i)).toFloat(); val y = H - ((t * (40 + i % 7 * 12) + i * 97) % (H + 40)).toFloat()
                    fill.color = col(60); c.drawCircle(x, y, 4f + i % 4, fill) } // drifting particles
            3 -> for (i in 0 until 9) { val x = (i * 389 % 1080).toFloat() + (40 * sin(t * 0.3 + i)).toFloat(); val y = (i * 541 % 1920).toFloat()
                    fill.shader = RadialGradient(x, y, 110f + i * 12, intArrayOf(withAlpha(if (i % 2 == 0) palette.accent else palette.accent2, 45), 0), null, Shader.TileMode.CLAMP)
                    c.drawCircle(x, y, 110f + i * 12, fill); fill.shader = null } // bokeh
            4 -> { stroke.strokeWidth = 34f; stroke.color = col(14); val off = ((t * 60) % 160).toFloat()
                    var x = -H + off; while (x < W) { c.drawLine(x, H, x + H, 0f, stroke); x += 160f } } // moving stripes
            5 -> { var y = 0f; while (y < H) { var x = if ((y / 46).toInt() % 2 == 0) 0f else 23f; val r = 2f + 5f * (y / H)
                    while (x < W) { fill.color = col(30); c.drawCircle(x, y, r, fill); x += 46f }; y += 46f } } // halftone
            6 -> for (i in 0 until 5) { val ph = ((t * 0.25 + i / 5.0) % 1.0).toFloat(); stroke.strokeWidth = 3f; stroke.color = col((50 * (1 - ph)).toInt())
                    c.drawCircle(W / 2, H * 0.45f, 120f + ph * 1100f, stroke) } // pulse rings
            7 -> for (j in 0 until 14) { path.reset(); var x = 0f; val baseY = j * 150f + (t * 8 % 150).toFloat()
                    while (x <= W) { val y = baseY + 30f * sin(x / 180.0 + j * 0.8 + t * 0.2).toFloat(); if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y); x += 30f }
                    stroke.strokeWidth = 2f; stroke.color = col(28); c.drawPath(path, stroke) } // topographic
            8 -> { val x = ((t * 180) % (W + 1200)).toFloat() - 600f
                    fill.shader = LinearGradient(x - 300f, 0f, x + 300f, 0f, intArrayOf(0, col(40), 0), null, Shader.TileMode.CLAMP)
                    c.save(); c.rotate(-20f, W / 2, H / 2); c.drawRect(x - 300f, -400f, x + 300f, H + 400f, fill); c.restore(); fill.shader = null } // light sweep
            9 -> for (j in 0 until 4) { path.reset(); var x = 0f; val baseY = H * (0.62f + j * 0.08f)
                    while (x <= W) { val y = baseY + 26f * sin(x / 150.0 + t * (1.0 + j * 0.3)).toFloat(); if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y); x += 24f }
                    stroke.strokeWidth = 3f; stroke.color = col(40 - j * 6); c.drawPath(path, stroke) } // wave lines
            10 -> for (i in 0 until 7) { val x = (i * 173 % 1000 + 40).toFloat(); val y = (i * 311 % 1800 + 60).toFloat() + (30 * sin(t * 0.6 + i)).toFloat()
                    stroke.strokeWidth = 4f; stroke.color = col(40); c.save(); c.rotate((t * 15 + i * 40).toFloat(), x, y)
                    if (i % 2 == 0) c.drawRect(x - 34f, y - 34f, x + 34f, y + 34f, stroke) else c.drawCircle(x, y, 32f, stroke); c.restore() } // floating shapes
            11 -> { fill.color = col(16); var y = (t * 30 % 8).toFloat(); while (y < H) { c.drawRect(0f, y, W, y + 2f, fill); y += 8f } } // scanlines
            12 -> for ((i, xy) in listOf(0f to 0f, W to H, W to 0f).withIndex()) { val pulse = (0.6 + 0.4 * sin(t * 0.8 + i * 2)).toFloat()
                    fill.shader = RadialGradient(xy.first, xy.second, 700f, intArrayOf(Color.argb((50 * pulse).toInt(), 255, 150, 60), 0), null, Shader.TileMode.CLAMP)
                    c.drawCircle(xy.first, xy.second, 700f, fill); fill.shader = null } // light leaks
        }
    }

    /** Which emphasis word is landing now: its index and how long ago (s), or null. */
    private fun activeEmphasis(t: Double): Pair<Int, Double>? {
        emphasisTimes.forEachIndexed { i, e -> val x = t - e; if (x in 0.0..0.6) return i to x }
        return null
    }

    /** Emphasis hits that move the whole frame (shake, jelly, wiggle, bounce). */
    private fun emphasisTransform(c: Canvas, t: Double) {
        val (n, x) = activeEmphasis(t) ?: return
        if (timeline.spans.isNotEmpty() && t < (timeline.spans.first().end)) return // the hook has its own intro
        val d = kotlin.math.exp(-x * 7).toFloat()
        when (motion.emphasis(n)) {
            1 -> c.translate((18 * d * sin(x * 90)).toFloat(), (12 * d * cos(x * 70)).toFloat())
            6 -> { val j = (0.06 * d * sin(x * 40)).toFloat(); c.scale(1 + j, 1 - j, W / 2, H * 0.45f) }
            7 -> c.rotate((3 * d * sin(x * 35)).toFloat(), W / 2, H * 0.45f)
            12 -> c.translate(0f, (-40 * d * kotlin.math.abs(sin(x * 18))).toFloat())
        }
    }

    /** Emphasis hits drawn over the frame. */
    private fun emphasisOverlay(c: Canvas, t: Double) {
        val (n, x) = activeEmphasis(t) ?: return
        if (timeline.spans.isNotEmpty() && t < (timeline.spans.first().end)) return
        val k = (x / 0.6).toFloat(); val a = 1f - k
        val cy = zoneMid
        fill.shader = null; stroke.shader = null
        when (motion.emphasis(n)) {
            2 -> { fill.color = withAlpha(palette.accent, (70 * a).toInt()); c.drawRect(0f, 0f, W, H, fill) } // colour flash
            3 -> { fill.shader = RadialGradient(W / 2, cy, 700f, intArrayOf(withAlpha(palette.accent, (110 * a).toInt()), 0), null, Shader.TileMode.CLAMP); c.drawCircle(W / 2, cy, 700f, fill); fill.shader = null } // glow pulse
            4 -> for (i in 0 until 12) { val ang = i * Math.PI / 6; val r = 120f + 420f * outCubic(k.toDouble()).toFloat()
                    star(c, W / 2 + (r * cos(ang)).toFloat(), cy + (r * sin(ang)).toFloat(), 18f * a + 4f, withAlpha(palette.accent2, (255 * a).toInt())) } // sparkle burst
            5 -> { val xx = -400f + (W + 800f) * k; fill.shader = LinearGradient(xx - 160f, 0f, xx + 160f, 0f, intArrayOf(0, Color.argb(110, 255, 255, 255), 0), null, Shader.TileMode.CLAMP)
                    c.save(); c.rotate(-25f, W / 2, cy); c.drawRect(xx - 160f, -300f, xx + 160f, H + 300f, fill); c.restore(); fill.shader = null } // shine sweep
            8 -> { stroke.strokeWidth = 18f * a + 2f; stroke.color = withAlpha(palette.accent2, (230 * a).toInt()); c.drawCircle(W / 2, cy, 140f + 700f * outCubic(k.toDouble()).toFloat(), stroke) } // ring burst
            9 -> for (i in 0 until 28) { val ang = i * Math.PI * 2 / 28; val r0 = 520f + 80f * (i % 3); val r1 = r0 + 260f * a
                    stroke.strokeWidth = 5f; stroke.color = withAlpha(Color.WHITE, (120 * a).toInt())
                    c.drawLine(W / 2 + (r0 * cos(ang)).toFloat(), cy + (r0 * sin(ang)).toFloat(), W / 2 + (r1 * cos(ang)).toFloat(), cy + (r1 * sin(ang)).toFloat(), stroke) } // speed lines
            10 -> { c.save(); c.rotate((x * 60).toFloat(), W / 2, cy); for (i in 0 until 12) { path.reset(); val a0 = Math.toRadians(i * 30.0); val a1 = Math.toRadians(i * 30.0 + 12)
                    path.moveTo(W / 2, cy); path.lineTo(W / 2 + (1400 * cos(a0)).toFloat(), cy + (1400 * sin(a0)).toFloat()); path.lineTo(W / 2 + (1400 * cos(a1)).toFloat(), cy + (1400 * sin(a1)).toFloat()); path.close()
                    fill.color = withAlpha(palette.accent, (55 * a).toInt()); c.drawPath(path, fill) }; c.restore() } // starburst
            11 -> for (i in 0 until 16) { val ang = i * Math.PI / 8; val r = 500f * outCubic(k.toDouble()).toFloat()
                    fill.color = withAlpha(if (i % 2 == 0) palette.accent else palette.accent2, (255 * a).toInt())
                    c.drawRect(W / 2 + (r * cos(ang)).toFloat() - 9f, cy + (r * sin(ang)).toFloat() + 200 * k * k - 5f, W / 2 + (r * cos(ang)).toFloat() + 9f, cy + (r * sin(ang)).toFloat() + 200 * k * k + 5f, fill) } // mini confetti
            13 -> if (x < 0.12) { fill.color = Color.argb(60, 255, 0, 60); c.drawRect(0f, 0f, W, H, fill); fill.color = Color.argb(40, 0, 220, 255); c.drawRect(14f, 0f, W + 14f, H, fill) } // rgb flash
            14 -> { val bar = 150f * (if (k < 0.2f) k / 0.2f else 1f) * a; fill.color = Color.BLACK; c.drawRect(0f, 0f, W, bar, fill); c.drawRect(0f, H - bar, W, H, fill) } // letterbox slam
        }
    }

    // ---------------- Chart variants ----------------

    private fun chartTitle(c: Canvas, s: Scene, lt: Double): Float {
        var top = ZONE_TOP + 20f
        if (s.text.isNotBlank()) {
            val title = block("charttitle", upper(s.text), display, 80f, zoneW, 200f, palette.accent)
            drawBlock(c, title, W / 2, top + title.height / 2f, outCubic(lt / 0.3).toFloat())
            top += title.height + 50f
        }
        return top
    }

    /** Shares that add up to about 100%: a donut that sweeps in segment by segment. */
    private fun donut(c: Canvas, s: Scene, parsed: List<Pair<String, Double?>>, lt: Double, dur: Double) {
        val top = chartTitle(c, s, lt)
        val values = parsed.map { it.second ?: 0.0 }
        val total = values.sum().coerceAtLeast(1e-6)
        val r = 215f; val cx = W / 2; val cy = top + r + 20f
        val colors = listOf(palette.accent, palette.accent2, Color.rgb(124, 255, 107), Color.rgb(255, 138, 0), Color.rgb(179, 136, 255))
        val sweep = outCubic(lt / 1.2).toFloat()
        stroke.shader = null; stroke.strokeWidth = 90f; stroke.strokeCap = Paint.Cap.BUTT
        rect.set(cx - r, cy - r, cx + r, cy + r)
        var start = -90f
        values.forEachIndexed { i, v ->
            val ang = (360f * (v / total).toFloat()) * sweep
            stroke.color = colors[i % colors.size]
            c.drawArc(rect, start, ang - 2f, false, stroke)
            start += ang
        }
        stroke.strokeCap = Paint.Cap.ROUND
        var y = cy + r + 95f
        parsed.forEachIndexed { i, (label, v) ->
            val a = clamp((lt - 0.4 - i * 0.15) / 0.3).toFloat()
            fill.shader = null; fill.color = withAlpha(colors[i % colors.size], (255 * a).toInt())
            c.drawRoundRect(SIDE, y - 34f, SIDE + 44f, y + 10f, 10f, 10f, fill)
            tp.typeface = bold; tp.textSize = 46f; tp.color = withAlpha(palette.text, (255 * a).toInt()); tp.textAlign = Paint.Align.LEFT
            c.drawText(TextUtils.ellipsize("$label  ${String.format(Locale.US, "%.0f%%", v ?: 0.0)}", tp, zoneW - 70f, TextUtils.TruncateAt.END).toString(), SIDE + 66f, y, tp)
            y += 64f
        }
    }

    /** Values over the years: a line that draws itself, with dots and the last value called out. */
    private fun lineGraph(c: Canvas, s: Scene, parsed: List<Pair<String, Double?>>, lt: Double, dur: Double) {
        val top = chartTitle(c, s, lt)
        val values = parsed.map { it.second ?: 0.0 }
        val minV = minOf(0.0, values.minOrNull() ?: 0.0); val maxV = (values.maxOrNull() ?: 1.0).coerceAtLeast(minV + 1e-6)
        val l = SIDE; val r = W - SIDE; val t0 = top + 40f; val b = ZONE_BOTTOM - 80f
        stroke.shader = null; stroke.strokeWidth = 2f; stroke.color = withAlpha(palette.text, 50)
        for (i in 0..3) { val y = b - (b - t0) * i / 3f; c.drawLine(l, y, r, y, stroke) }
        val pts = values.mapIndexed { i, v -> floatArrayOf(l + (r - l) * i / (values.size - 1).toFloat(), b - ((v - minV) / (maxV - minV)).toFloat() * (b - t0)) }
        val prog = outCubic(lt / 1.4).toFloat() * (pts.size - 1)
        path.reset(); path.moveTo(pts[0][0], pts[0][1])
        for (i in 1 until pts.size) {
            val f = (prog - (i - 1)).coerceIn(0f, 1f); if (f <= 0f) break
            path.lineTo(pts[i - 1][0] + (pts[i][0] - pts[i - 1][0]) * f, pts[i - 1][1] + (pts[i][1] - pts[i - 1][1]) * f)
        }
        stroke.strokeWidth = 12f; stroke.color = palette.accent; c.drawPath(path, stroke)
        tp.typeface = bold; tp.textSize = 38f; tp.textAlign = Paint.Align.CENTER
        pts.forEachIndexed { i, p ->
            if (prog < i - 0.05f) return@forEachIndexed
            fill.shader = null; fill.color = palette.accent2; c.drawCircle(p[0], p[1], 16f, fill)
            tp.color = palette.text
            c.drawText(Regex("\\b(1[5-9]|20)\\d\\d\\b").find(parsed[i].first)?.value ?: parsed[i].first.take(6), p[0], b + 56f, tp)
        }
        if (prog >= pts.size - 1.05f) {
            val last = pts.last(); val v = values.last()
            val txt = if (v % 1.0 == 0.0) String.format(Locale.US, "%,d", v.toLong()) else String.format(Locale.US, "%.1f", v)
            tp.textSize = 64f; tp.color = palette.accent2; tp.typeface = black
            c.drawText(txt, last[0] - 40f, last[1] - 40f, tp)
        }
        tp.textAlign = Paint.Align.LEFT
    }

    // ---------------- Paper sketch look ----------------

    /** Repeatable "hand" wobble: the same shape wobbles the same way every frame (no flicker). */
    private fun wob(seed: Int, i: Int, amp: Float): Float {
        val x = sin(seed * 12.9898 + i * 78.233) * 43758.5453
        return ((x - kotlin.math.floor(x)) * 2 - 1).toFloat() * amp
    }

    private fun paperBackground(c: Canvas, t: Double) {
        fill.color = Color.WHITE
        fill.shader = LinearGradient(0f, 0f, 0f, H, palette.bgTop, palette.bgBottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, fill)
        fill.shader = null
        stroke.shader = null
        stroke.strokeWidth = 2f
        stroke.color = Color.argb(38, 29, 78, 216)
        var y = 168f
        while (y < H) { c.drawLine(0f, y, W, y, stroke); y += 72f }
        stroke.color = Color.argb(70, 230, 57, 70)
        c.drawLine(92f, 0f, 92f, H, stroke)
    }

    /** A card drawn by hand: soft paper fill and a double, slightly wobbly ink outline. */
    private fun sketchCard(c: Canvas, l: Float, t: Float, r: Float, b: Float, k: Float = 1f) {
        if (k <= 0.01f) return
        val seed = (l * 7 + t * 13).toInt()
        fill.shader = null
        fill.color = Color.argb((170 * k).toInt(), 255, 255, 255)
        rect.set(l, t, r, b)
        c.drawRoundRect(rect, 18f, 18f, fill)
        stroke.shader = null
        stroke.strokeWidth = 4f
        stroke.strokeJoin = Paint.Join.ROUND
        for (pass in 0..1) {
            stroke.color = withAlpha(palette.text, ((if (pass == 0) 220 else 120) * k).toInt())
            path.reset()
            path.moveTo(l + wob(seed, pass * 8, 5f), t + wob(seed, pass * 8 + 1, 5f))
            path.lineTo(r + wob(seed, pass * 8 + 2, 5f), t + wob(seed, pass * 8 + 3, 5f))
            path.lineTo(r + wob(seed, pass * 8 + 4, 5f), b + wob(seed, pass * 8 + 5, 5f))
            path.lineTo(l + wob(seed, pass * 8 + 6, 5f), b + wob(seed, pass * 8 + 7, 5f))
            path.close()
            c.drawPath(path, stroke)
        }
    }

    /** A marker circle drawn on around a number, overlapping where it closes, like a real pen stroke. */
    private fun scribbleCircle(c: Canvas, cx: Float, cy: Float, r: Float, k: Float) {
        if (k <= 0f) return
        stroke.shader = null
        stroke.strokeWidth = 14f
        stroke.color = palette.accent
        path.reset()
        val steps = (72 * 1.12f * k).toInt().coerceAtLeast(2)
        for (i in 0..steps) {
            val a = -Math.PI / 2 + i * (2 * Math.PI / 72)
            val rr = r * (1 + 0.04f * sin(i * 0.35).toFloat() + i * 0.0009f)
            val x = cx + (rr * kotlin.math.cos(a)).toFloat()
            val y = cy + (rr * 0.92f * sin(a)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        c.drawPath(path, stroke)
    }

    /** A wavy marker underline drawn from left to right. */
    private fun wavyLine(c: Canvas, x0: Float, x1: Float, y: Float, k: Float) {
        if (k <= 0f) return
        stroke.shader = null
        stroke.strokeWidth = 10f
        stroke.color = palette.accent
        path.reset()
        var x = x0
        path.moveTo(x, y)
        while (x < x0 + (x1 - x0) * k) {
            x += 12f
            path.lineTo(x, y + 9f * sin((x - x0) / 34.0).toFloat())
        }
        c.drawPath(path, stroke)
    }

    /** Marker captions: ink words; the spoken word gets a yellow highlighter swipe, punch words go red. */
    private fun markerCaptions(c: Canvas, t: Double) {
        val g = timeline.captionAt(t) ?: return
        val texts = g.words.map { it.text.trim() }
        tp.typeface = display
        tp.textSize = 80f
        tp.style = Paint.Style.FILL
        tp.shader = null
        tp.clearShadowLayer()
        val space = tp.measureText(" ")
        var widths = texts.map { tp.measureText(it) }
        var total = widths.sum() + (texts.size - 1) * space
        if (total > CAP_W) {
            tp.textSize *= CAP_W / total
            widths = texts.map { tp.measureText(it) }
            total = widths.sum() + (texts.size - 1) * space
        }
        val size = tp.textSize
        var x = CAP_CX - total / 2
        texts.forEachIndexed { i, word ->
            val start = g.words[i].start
            val nextStart = g.words.getOrNull(i + 1)?.start ?: g.end
            val active = t >= start && t < nextStart
            val emph = emphasisTimes.any { kotlin.math.abs(it - start) < 1e-6 }
            if (active) {
                val k = outCubic((t - start) / 0.14).toFloat()
                fill.shader = null
                fill.color = Color.argb(185, 255, 224, 102)
                path.reset()
                val top = captionY - size * 0.72f
                val bot = captionY + size * 0.16f
                val right = x - 10f + (widths[i] + 20f) * k
                path.moveTo(x - 12f, top + 6f); path.lineTo(right, top); path.lineTo(right + 4f, bot - 4f); path.lineTo(x - 8f, bot)
                path.close()
                c.drawPath(path, fill)
            }
            tp.color = if (emph) palette.accent else palette.text
            c.drawText(word, x, captionY, tp)
            x += widths[i] + space
        }
    }

    // ---------------- Kinetic typography look ----------------

    private fun kineticBackground(c: Canvas, t: Double) {
        fill.shader = null
        fill.color = Color.rgb(9, 9, 14)
        c.drawRect(0f, 0f, W, H, fill)
        val x = W / 2 + (180 * sin(0.3 * t)).toFloat()
        fill.shader = RadialGradient(x, H * 0.42f, 900f, intArrayOf(withAlpha(palette.accent, 46), 0), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, H * 0.42f, 900f, fill)
        fill.shader = null
    }

    /** The spoken words of this scene stack up huge, one slamming in as it is said; older lines scroll up. */
    private fun kineticScene(c: Canvas, index: Int, lt: Double) {
        val span = timeline.spans[index]
        val t = span.start + lt
        val words = timeline.words.filter { it.scene == index }
        if (words.isEmpty()) { statement(c, scenes[index], lt); return }
        val spoken = words.filter { it.start <= t + 0.02 }.ifEmpty { words.take(1) }
        // Lines of 1-2 words; long words and punch words get a line of their own.
        val lines = ArrayList<MutableList<TimedWord>>()
        for (w in spoken) {
            val emph = emphasisTimes.any { kotlin.math.abs(it - w.start) < 1e-6 }
            val last = lines.lastOrNull()
            if (last == null || emph || last.size >= 2 || w.text.length > 8 ||
                emphasisTimes.any { e -> last.any { kotlin.math.abs(e - it.start) < 1e-6 } }) lines.add(mutableListOf(w)) else last.add(w)
        }
        tp.typeface = display
        tp.style = Paint.Style.FILL
        tp.shader = null
        tp.textAlign = Paint.Align.CENTER
        val layout = lines.mapIndexed { i, line ->
            val emph = line.any { w -> emphasisTimes.any { kotlin.math.abs(it - w.start) < 1e-6 } }
            val text = upper(line.joinToString(" ") { it.text.trim(',', '.', '!', '?', ';', ':') })
            var size = if (emph) 230f else if (i % 2 == 0) 170f else 130f
            tp.textSize = size
            val w = tp.measureText(text)
            if (w > zoneW) size *= zoneW / w
            Triple(text, size, emph)
        }
        val gap = 18f
        val heights = layout.map { it.second * 1.02f + gap }
        var total = heights.sum()
        // Keep the newest line inside the zone: older ones scroll up and fade out.
        var y = (zoneMid - total / 2).coerceAtMost(ZONE_BOTTOM - total)
        val newest = spoken.last()
        layout.forEachIndexed { i, (text, size, emph) ->
            val h = heights[i]
            val baseline = y + size * 0.82f
            y += h
            val fade = clamp(((baseline - ZONE_TOP + 120) / 220).toDouble()).toFloat()
            if (fade <= 0f) return@forEachIndexed
            val isNew = lines[i].contains(newest)
            val k = if (isNew) outBack((t - newest.start) / 0.16).toFloat() else 1f
            tp.textSize = size
            tp.color = withAlpha(if (emph) palette.accent else if (i % 2 == 0) Color.WHITE else palette.accent2, (255 * fade).toInt())
            c.save()
            c.translate(W / 2, baseline - size * 0.35f)
            val sc = if (isNew) 1.45f - 0.45f * k else 1f
            c.scale(sc, sc)
            if (isNew) c.rotate((1 - k) * -4f)
            c.drawText(text, 0f, size * 0.35f, tp)
            c.restore()
        }
        tp.textAlign = Paint.Align.LEFT
    }

    // ---------------- Document highlight pull ----------------

    private val serifPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL) }
    private val cam = android.graphics.Camera()
    private val camMatrix = android.graphics.Matrix()

    /** A real-looking article card, tilted in 3D with a shadow; a marker stroke sweeps across the key words. */
    private fun document(c: Canvas, s: Scene, lt: Double) {
        val text = s.text.ifBlank { s.say }
        val k = spring(lt / 0.6).toFloat()
        val cw = 860f
        serifPaint.textSize = 58f
        serifPaint.color = Color.rgb(28, 28, 32)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, serifPaint, (cw - 120).toInt())
            .setLineSpacing(10f, 1f).setIncludePad(false).build()
        val ch = layout.height + 420f
        val cx = W / 2
        val cy = zoneMid + (1 - k) * 500f
        c.save()
        // 3D tilt that settles a little: rotateX/Y through a camera, like a page laid on a desk.
        cam.save()
        cam.rotateX(14f * (1 - k) + 6f)
        cam.rotateY(-10f + 4f * sin(lt * 0.8).toFloat())
        cam.getMatrix(camMatrix)
        cam.restore()
        camMatrix.preTranslate(-cx, -cy)
        camMatrix.postTranslate(cx, cy)
        c.concat(camMatrix)
        c.rotate(-3f, cx, cy)
        val l = cx - cw / 2; val t = cy - ch / 2
        shadowPaint.color = Color.argb(110, 0, 0, 0)
        rect.set(l + 18f, t + 34f, l + cw + 18f, t + ch + 34f)
        c.drawRoundRect(rect, 22f, 22f, shadowPaint)
        fill.shader = null
        fill.color = Color.rgb(252, 251, 247)
        rect.set(l, t, l + cw, t + ch)
        c.drawRoundRect(rect, 22f, 22f, fill)
        // Source header.
        fill.color = palette.accent
        c.drawRect(l + 60f, t + 56f, l + 72f, t + 120f, fill)
        tp.typeface = bold; tp.textSize = 40f; tp.color = Color.rgb(60, 60, 70); tp.textAlign = Paint.Align.LEFT
        c.drawText(TextUtils.ellipsize(s.label.ifBlank { "Source" }.uppercase(Locale.ROOT), tp, cw - 160f, TextUtils.TruncateAt.END).toString(), l + 96f, t + 102f, tp)
        // Grey "other text" lines around the quote.
        fill.color = Color.rgb(222, 222, 226)
        for (i in 0 until 2) c.drawRoundRect(l + 60f, t + 160f + i * 34f, l + cw - 60f - i * 140f, t + 176f + i * 34f, 8f, 8f, fill)
        val textTop = t + 260f
        // Marker stroke under the highlighted words, sweeping in.
        val hl = s.highlight.trim()
        val start = if (hl.isNotEmpty()) text.indexOf(hl, ignoreCase = true) else -1
        val sweep = outCubic((lt - 0.55) / 0.6).toFloat()
        if (start >= 0 && sweep > 0f) {
            val end = start + hl.length
            fill.color = Color.argb(200, 255, 222, 60)
            for (line in layout.getLineForOffset(start)..layout.getLineForOffset(end)) {
                val ls = maxOf(start, layout.getLineStart(line)); val le = minOf(end, layout.getLineEnd(line))
                val x0 = layout.getPrimaryHorizontal(ls); val x1 = if (le >= layout.getLineEnd(line)) layout.getLineRight(line) else layout.getPrimaryHorizontal(le)
                val top = textTop + layout.getLineTop(line) + 6f; val bot = textTop + layout.getLineBottom(line) - 2f
                c.drawRect(l + 60f + x0 - 6f, top, l + 60f + x0 + (x1 - x0 + 12f) * sweep, bot, fill)
            }
        }
        c.save(); c.translate(l + 60f, textTop); layout.draw(c); c.restore()
        fill.color = Color.rgb(222, 222, 226)
        val below = textTop + layout.height + 50f
        for (i in 0 until 2) c.drawRoundRect(l + 60f, below + i * 34f, l + cw - 160f + i * 80f, below + 16f + i * 34f, 8f, 8f, fill)
        c.restore()
    }

    // ---------------- Animated map ----------------

    private val mapMatrix = android.graphics.Matrix()
    private val mapPath = Path()

    /** The world, then a zoom to the country; it lights up and a pin drops on the spot. */
    private fun mapScene(c: Canvas, s: Scene, lt: Double) {
        val w = world
        val country = w?.find(s.place.ifBlank { s.text })
        if (w == null || country == null) { statement(c, s.copy(text = s.text.ifBlank { s.place }), lt); return }
        val panel = RectF(SIDE - 50f, ZONE_TOP - 20f, W - SIDE + 50f, ZONE_BOTTOM - 60f)
        // Camera: from the whole world to the country box (padded), eased.
        val b = RectF(country.bounds)
        val pad = maxOf(b.width(), b.height()) * 0.35f + 4f
        b.inset(-pad, -pad)
        val worldBox = RectF(0f, 10f, 360f, 160f)
        val k = outCubic((lt - 0.25) / 1.1).toFloat()
        val view = RectF(
            worldBox.left + (b.left - worldBox.left) * k, worldBox.top + (b.top - worldBox.top) * k,
            worldBox.right + (b.right - worldBox.right) * k, worldBox.bottom + (b.bottom - worldBox.bottom) * k,
        )
        val sc = minOf(panel.width() / view.width(), panel.height() / view.height())
        mapMatrix.reset()
        mapMatrix.postTranslate(-view.centerX(), -view.centerY())
        mapMatrix.postScale(sc, sc)
        mapMatrix.postTranslate(panel.centerX(), panel.centerY())
        c.save()
        path.reset(); path.addRoundRect(panel, 40f, 40f, Path.Direction.CW)
        c.clipPath(path)
        val dark = luminance(palette.text) > 0.5
        fill.shader = null
        fill.color = if (dark) Color.rgb(16, 24, 44) else Color.rgb(214, 232, 247)
        c.drawRect(panel, fill)
        stroke.shader = null; stroke.strokeWidth = 1.5f
        stroke.color = if (dark) Color.argb(40, 255, 255, 255) else Color.argb(50, 40, 80, 140)
        for (lon in -180..180 step 30) { val p = floatArrayOf(lon + 180f, 0f, lon + 180f, 180f); mapMatrix.mapPoints(p); c.drawLine(p[0], p[1], p[2], p[3], stroke) }
        for (lat in -60..60 step 30) { val p = floatArrayOf(0f, 90f - lat, 360f, 90f - lat); mapMatrix.mapPoints(p); c.drawLine(p[0], p[1], p[2], p[3], stroke) }
        val lit = clamp((lt - 0.9) / 0.4).toFloat()
        for (ct in w.countries) {
            mapPath.reset(); ct.path.transform(mapMatrix, mapPath)
            val target = ct === country
            fill.color = when {
                target -> blend(if (dark) Color.rgb(52, 60, 84) else Color.rgb(236, 236, 230), palette.accent, lit)
                dark -> Color.rgb(52, 60, 84)
                else -> Color.rgb(236, 236, 230)
            }
            c.drawPath(mapPath, fill)
            stroke.strokeWidth = if (target) 4f else 1.4f
            stroke.color = if (target) withAlpha(palette.accent2, (255 * maxOf(lit, 0.3f)).toInt()) else if (dark) Color.argb(90, 255, 255, 255) else Color.argb(120, 90, 90, 90)
            c.drawPath(mapPath, stroke)
        }
        // Pin on the spot (or the middle of the country), dropping in with a bounce and a pulse.
        val px = if (s.lat != 0.0 || s.lon != 0.0) s.lon.toFloat() + 180f else country.bounds.centerX()
        val py = if (s.lat != 0.0 || s.lon != 0.0) 90f - s.lat.toFloat() else country.bounds.centerY()
        val pin = floatArrayOf(px, py); mapMatrix.mapPoints(pin)
        val drop = (lt - MAP_PIN).toFloat()
        if (drop >= 0f) {
            val bounce = outBack(drop / 0.35.toDouble()).toFloat()
            val pyS = pin[1] - 160f * (1 - bounce)
            for (r in 0 until 2) {
                val ph = ((lt * 0.9 + r * 0.5) % 1.0).toFloat()
                stroke.strokeWidth = 5f; stroke.color = withAlpha(palette.accent2, (200 * (1 - ph)).toInt())
                c.drawCircle(pin[0], pin[1], 20f + 70f * ph, stroke)
            }
            fill.color = palette.accent2
            path.reset()
            path.addCircle(pin[0], pyS - 46f, 30f, Path.Direction.CW)
            c.drawPath(path, fill)
            path.reset(); path.moveTo(pin[0] - 24f, pyS - 36f); path.lineTo(pin[0], pyS); path.lineTo(pin[0] + 24f, pyS - 36f); path.close()
            c.drawPath(path, fill)
            fill.color = Color.WHITE
            c.drawCircle(pin[0], pyS - 46f, 11f, fill)
        }
        c.restore()
        val label = s.text.ifBlank { country.name }
        val a = clamp((lt - 1.0) / 0.3).toFloat()
        val block = block("maplabel", upper(label), display, 84f, zoneW, 160f)
        card(c, W / 2 - zoneW / 2, panel.bottom - block.height - 70f, W / 2 + zoneW / 2, panel.bottom - 20f, withAlpha(palette.card, (Color.alpha(palette.card) * a).toInt()), 30f)
        drawBlock(c, block, W / 2, panel.bottom - 45f - block.height / 2f, a)
    }

    // ---------------- Tier list ----------------

    private val tierColors = mapOf(
        "S" to Color.rgb(255, 77, 77), "A" to Color.rgb(255, 159, 67), "B" to Color.rgb(255, 212, 59),
        "C" to Color.rgb(81, 207, 102), "D" to Color.rgb(77, 171, 247),
    )

    /** S/A/B/C/D rows; each item pops into its row in the order the script lists them. */
    private fun tier(c: Canvas, s: Scene, lt: Double, dur: Double) {
        val parsed = s.items.take(6).mapNotNull { item ->
            val i = item.indexOf(':')
            if (i <= 0) null else item.substring(0, i).trim().uppercase(Locale.ROOT).take(1) to item.substring(i + 1).trim()
        }.filter { it.first in tierColors && it.second.isNotBlank() }
        if (parsed.size < 2) { list(c, s, lt, dur, numbered = true); return }
        var top = ZONE_TOP + 10f
        if (s.text.isNotBlank()) {
            val title = block("tiertitle", upper(s.text), display, 80f, zoneW, 190f, palette.accent)
            drawBlock(c, title, W / 2, top + title.height / 2f, outCubic(lt / 0.3).toFloat())
            top += title.height + 40f
        }
        val tiers = listOf("S", "A", "B", "C", "D").filter { t -> t != "D" || parsed.any { it.first == "D" } }
        val rowH = min((ZONE_BOTTOM - top) / tiers.size - 14f, 170f)
        val delays = itemDelays(parsed.size, dur)
        val used = HashMap<String, Float>()
        tiers.forEachIndexed { r, t ->
            val y = top + r * (rowH + 14f)
            val a = outCubic((lt - r * 0.06) / 0.3).toFloat()
            card(c, SIDE - 40f, y, W - SIDE + 40f, y + rowH, withAlpha(palette.card, (Color.alpha(palette.card) * a).toInt()), 24f)
            fill.shader = null
            fill.color = withAlpha(tierColors.getValue(t), (255 * a).toInt())
            rect.set(SIDE - 40f, y, SIDE - 40f + rowH, y + rowH)
            c.drawRoundRect(rect, 24f, 24f, fill)
            tp.typeface = black; tp.textSize = rowH * 0.55f; tp.color = withAlpha(Color.rgb(20, 20, 20), (255 * a).toInt())
            tp.textAlign = Paint.Align.CENTER
            c.drawText(t, SIDE - 40f + rowH / 2, y + rowH / 2 + rowH * 0.2f, tp)
            tp.textAlign = Paint.Align.LEFT
            used[t] = SIDE - 40f + rowH + 20f
        }
        parsed.forEachIndexed { i, (t, name) ->
            val k = outBack((lt - delays[i]) / 0.35).toFloat()
            if (k <= 0f) return@forEachIndexed
            val r = tiers.indexOf(t)
            val y = top + r * (rowH + 14f)
            tp.typeface = bold
            tp.textSize = min(48f, rowH * 0.34f)
            val label = TextUtils.ellipsize(name, tp, 420f, TextUtils.TruncateAt.END).toString()
            val w = tp.measureText(label) + 44f
            val x = used.getValue(t)
            if (x + w > W - SIDE + 30f) return@forEachIndexed
            used[t] = x + w + 14f
            c.save()
            c.scale(k, k, x + w / 2, y + rowH / 2)
            fill.shader = null
            fill.color = withAlpha(tierColors.getValue(t), 60)
            rect.set(x, y + 18f, x + w, y + rowH - 18f)
            c.drawRoundRect(rect, 20f, 20f, fill)
            tp.color = palette.text
            c.drawText(label, x + 22f, y + rowH / 2 + tp.textSize * 0.35f, tp)
            c.restore()
        }
    }

    // ---------------- Liquid glass look ----------------

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = android.graphics.BlurMaskFilter(34f, android.graphics.BlurMaskFilter.Blur.NORMAL) }

    /** Frosted glass panel: soft shadow, translucent body with a top highlight, bright hairline border. */
    private fun glassCard(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float = 44f, k: Float = 1f) {
        if (k <= 0.01f) return
        val dark = luminance(palette.text) > 0.5
        shadowPaint.color = if (dark) Color.argb((110 * k).toInt(), 0, 0, 0) else Color.argb((46 * k).toInt(), 90, 60, 170)
        rect.set(l + 8f, t + 26f, r - 8f, b + 26f)
        c.drawRoundRect(rect, radius, radius, shadowPaint)
        rect.set(l, t, r, b)
        fill.color = Color.WHITE
        fill.shader = LinearGradient(
            0f, t, 0f, b,
            if (dark) Color.argb((52 * k).toInt(), 255, 255, 255) else Color.argb((215 * k).toInt(), 255, 255, 255),
            if (dark) Color.argb((16 * k).toInt(), 255, 255, 255) else Color.argb((130 * k).toInt(), 255, 255, 255),
            Shader.TileMode.CLAMP,
        )
        c.drawRoundRect(rect, radius, radius, fill)
        fill.shader = null
        stroke.shader = null
        stroke.strokeWidth = 2.5f
        stroke.color = if (dark) Color.argb((110 * k).toInt(), 200, 170, 255) else Color.argb((235 * k).toInt(), 255, 255, 255)
        c.drawRoundRect(rect, radius, radius, stroke)
    }

    private val glassBlobs = listOf(
        Color.rgb(232, 220, 255), Color.rgb(255, 214, 232), Color.rgb(208, 235, 255), Color.rgb(255, 243, 214),
    )

    private fun glassTheme(c: Canvas, t: Double, dark: Boolean) {
        val p = if (dark) Palettes.GLASS_DARK else Palettes.GLASS_LIGHT
        fill.color = Color.WHITE
        fill.shader = LinearGradient(0f, 0f, 0f, H, p.bgTop, p.bgBottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, fill)
        val colors = if (dark) listOf(Color.argb(90, 124, 77, 255), Color.argb(60, 255, 77, 141)) else glassBlobs
        colors.forEachIndexed { i, col ->
            val a = 0.25 * t + i * 1.7
            val x = (W * (0.2f + 0.6f * ((i % 2)))) + (160 * sin(a)).toFloat()
            val y = (H * (0.18f + 0.22f * i)) + (140 * cos(0.8 * a)).toFloat()
            val r = if (dark) 760f else 720f
            fill.shader = RadialGradient(x, y, r, intArrayOf(if (dark) col else withAlpha(col, 245), withAlpha(col, 0)), null, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, r, fill)
        }
        fill.shader = null
    }

    /** Pastel mesh (light) or midnight violet (dark); a theme change sweeps in as a radial wipe. */
    private fun glassBackground(c: Canvas, t: Double) {
        val span = timeline.sceneAt(t)
        val lt = t - span.start
        val dark = darkScene(span.index)
        val wipe = TRANSITION * 1.5
        if (span.index > 0 && lt < wipe && darkScene(span.index - 1) != dark) {
            glassTheme(c, t, !dark)
            c.save()
            path.reset()
            path.addCircle(W / 2, H * 0.45f, 20f + outCubic(lt / wipe).toFloat() * H * 1.1f, Path.Direction.CW)
            c.clipPath(path)
            glassTheme(c, t, dark)
            c.restore()
        } else glassTheme(c, t, dark)
    }

    /** A pointer that glides from (fx, fy) to (tx, ty), presses at [clickAt] seconds and leaves a ripple. */
    private fun cursorTo(c: Canvas, lt: Double, fx: Float, fy: Float, tx: Float, ty: Float, clickAt: Double) {
        if (lt < 0) return
        val k = outCubic(lt / clickAt).toFloat()
        val x = fx + (tx - fx) * k
        val y = fy + (ty - fy) * k
        val since = lt - clickAt
        if (since in 0.0..0.5) {
            val rk = (since / 0.5).toFloat()
            stroke.shader = null
            stroke.strokeWidth = 5f
            stroke.color = withAlpha(palette.accent, (200 * (1 - rk)).toInt())
            c.drawCircle(tx, ty, 20f + 70f * rk, stroke)
        }
        val press = if (since in 0.0..0.15) 0.82f else 1f
        c.save()
        c.translate(x, y)
        c.scale(press * 1.5f, press * 1.5f)
        path.reset()
        path.moveTo(0f, 0f); path.lineTo(0f, 44f); path.lineTo(11f, 34f); path.lineTo(19f, 52f)
        path.lineTo(27f, 48f); path.lineTo(19f, 31f); path.lineTo(33f, 31f); path.close()
        shadowPaint.color = Color.argb(70, 0, 0, 0)
        c.save(); c.translate(3f, 5f); c.drawPath(path, shadowPaint); c.restore()
        fill.shader = null
        fill.color = Color.WHITE
        c.drawPath(path, fill)
        stroke.strokeWidth = 2.5f
        stroke.color = Color.rgb(31, 26, 46)
        c.drawPath(path, stroke)
        c.restore()
    }

    /** iOS-style switch: [k] 0 = left (red), 1 = right (green), with a soft glow. */
    private fun toggle(c: Canvas, cx: Float, cy: Float, k: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        val w = 190f; val h = 92f
        val col = blend(palette.bad, palette.good, k)
        shadowPaint.color = withAlpha(col, (120 * alpha).toInt())
        rect.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        c.drawRoundRect(rect, h / 2, h / 2, shadowPaint)
        fill.shader = null
        fill.color = withAlpha(col, (255 * alpha).toInt())
        c.drawRoundRect(rect, h / 2, h / 2, fill)
        fill.color = withAlpha(Color.WHITE, (255 * alpha).toInt())
        c.drawCircle(cx - w / 2 + h / 2 + (w - h) * k, cy, h / 2 - 9f, fill)
    }

    private fun blend(a: Int, b: Int, k: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt(),
    )

    /** The photo plays inside a floating phone, with the text on a glass pill above it. */
    private fun phoneMockup(c: Canvas, s: Scene, frame: Bitmap, lt: Double) {
        val k = spring(lt / 0.6).toFloat()
        val pw = 500f; val ph = 880f
        val cx = W / 2
        val cy = 850f + (sin(2.2 * lt) * 14).toFloat() + (1 - k) * 260f
        c.save()
        c.rotate((sin(1.3 * lt) * 1.5).toFloat(), cx, cy)
        shadowPaint.color = Color.argb(80, 70, 40, 140)
        rect.set(cx - pw / 2 + 20f, cy - ph / 2 + 50f, cx + pw / 2 - 20f, cy + ph / 2 + 50f)
        c.drawRoundRect(rect, 90f, 90f, shadowPaint)
        fill.shader = null
        fill.color = Color.rgb(20, 18, 30)
        rect.set(cx - pw / 2, cy - ph / 2, cx + pw / 2, cy + ph / 2)
        c.drawRoundRect(rect, 90f, 90f, fill)
        val inset = 18f
        rect.set(cx - pw / 2 + inset, cy - ph / 2 + inset, cx + pw / 2 - inset, cy + ph / 2 - inset)
        c.save()
        path.reset()
        path.addRoundRect(rect, 74f, 74f, Path.Direction.CW)
        c.clipPath(path)
        val zoom = max(rect.width() / frame.width, rect.height() / frame.height) * (1.02f + 0.05f * clamp(lt / 3.0).toFloat())
        val w = frame.width * zoom; val h = frame.height * zoom
        fill.isFilterBitmap = true
        c.drawBitmap(frame, Rect(0, 0, frame.width, frame.height), RectF(cx - w / 2, rect.centerY() - h / 2, cx + w / 2, rect.centerY() + h / 2), fill)
        c.restore()
        fill.color = Color.rgb(20, 18, 30)
        rect.set(cx - 70f, cy - ph / 2 + 34f, cx + 70f, cy - ph / 2 + 70f)
        c.drawRoundRect(rect, 18f, 18f, fill)
        c.restore()
        if (s.text.isNotBlank()) {
            val text = block("phoneText", upper(s.text), display, 84f, zoneW - 60f, 220f)
            val a = clamp((lt - 0.15) / 0.3).toFloat()
            val top = 260f
            glassCard(c, SIDE - 20f, top, W - SIDE + 20f, top + text.height + 70f, 40f, a)
            drawBlock(c, text, W / 2, top + (text.height + 70f) / 2, a)
        }
    }

    /** Ending: a notification drops in, then a comment box gets typed and sent by the cursor. */
    private fun glassOutro(c: Canvas, s: Scene, lt: Double) {
        val e = s.emoji.ifBlank { scenes.firstOrNull()?.emoji ?: "" }.ifBlank { "💬" }
        emoji(c, e, W / 2, 600f + (sin(4 * lt) * 10).toFloat(), outBack((lt - 0.2) / 0.45).toFloat() * 190f)
        drawBlock(c, block("outro", upper(s.text.ifBlank { s.say }), display, 100f, zoneW, 300f), W / 2, 870f, clamp((lt - 0.25) / 0.3).toFloat())
        // Notification banner.
        val drop = spring((lt - OUTRO_BANNER) / 0.5).toFloat()
        if (lt >= OUTRO_BANNER) {
            val top = -200f + 350f * drop
            glassCard(c, 60f, top, W - 60f, top + 170f, 48f)
            fill.shader = LinearGradient(100f, top + 40f, 190f, top + 130f, palette.accent, palette.accent2, Shader.TileMode.CLAMP)
            rect.set(100f, top + 40f, 190f, top + 130f)
            c.drawRoundRect(rect, 24f, 24f, fill)
            fill.shader = null
            emoji(c, "💬", 145f, top + 85f, 54f)
            tp.typeface = bold; tp.textSize = 42f; tp.color = palette.text; tp.textAlign = Paint.Align.LEFT
            c.drawText("New comment", 220f, top + 78f, tp)
            tp.typeface = bold; tp.textSize = 34f; tp.color = palette.muted
            c.drawText("now", W - 170f, top + 78f, tp)
            tp.textSize = 38f; tp.color = palette.text
            c.drawText(TextUtils.ellipsize(s.text.ifBlank { s.say }, tp, W - 320f, TextUtils.TruncateAt.END).toString(), 220f, top + 128f, tp)
        }
        // Comment box with the cursor tapping send.
        val a = clamp((lt - 0.5) / 0.3).toFloat()
        if (a > 0f) {
            val top = 1070f
            glassCard(c, SIDE - 20f, top, W - SIDE + 20f, top + 110f, 55f, a)
            tp.typeface = bold; tp.textSize = 44f; tp.color = withAlpha(palette.muted, (Color.alpha(palette.muted) * a).toInt())
            c.drawText("Add a comment…", SIDE + 30f, top + 70f, tp)
            val bx = W - SIDE - 30f; val by = top + 55f
            fill.color = withAlpha(palette.accent, (255 * a).toInt())
            c.drawCircle(bx, by, 38f, fill)
            tp.typeface = black; tp.textSize = 44f; tp.color = Color.WHITE; tp.textAlign = Paint.Align.CENTER
            c.drawText("↑", bx, by + 16f, tp)
            tp.textAlign = Paint.Align.LEFT
            cursorTo(c, lt - 0.5, W * 0.6f, H * 0.98f, bx + 8f, by + 12f, OUTRO_CLICK - 0.5)
        }
    }

    /** Blur-in kinetic captions on a glass pill: words slide up out of a blur; punch words get a gradient. */
    private fun glassCaptions(c: Canvas, t: Double) {
        val g = timeline.captionAt(t) ?: return
        val texts = g.words.map { it.text.trim() }
        tp.typeface = bold
        tp.textSize = 76f
        tp.style = Paint.Style.FILL
        tp.clearShadowLayer()
        val space = tp.measureText(" ")
        var widths = texts.map { tp.measureText(it) }
        var total = widths.sum() + (texts.size - 1) * space
        if (total > CAP_W - 40f) {
            tp.textSize *= (CAP_W - 40f) / total
            widths = texts.map { tp.measureText(it) }
            total = widths.sum() + (texts.size - 1) * space
        }
        val size = tp.textSize
        val pillK = outCubic((t - g.start) / 0.2).toFloat()
        glassCard(c, CAP_CX - total / 2 - 44f, captionY - size * 1.05f, CAP_CX + total / 2 + 44f, captionY + size * 0.5f, 40f, pillK)
        var x = CAP_CX - total / 2
        texts.forEachIndexed { i, word ->
            val start = g.words[i].start
            val e = outCubic((t - start + 0.04) / 0.2).toFloat()
            val emph = emphasisTimes.any { kotlin.math.abs(it - start) < 1e-6 }
            val nextStart = g.words.getOrNull(i + 1)?.start ?: g.end
            val active = t >= start && t < nextStart
            if (e > 0f) {
                val y = captionY + 26f * (1 - e)
                if (e < 0.95f) { // motion-blur ghosts while the word arrives
                    tp.shader = null
                    tp.color = withAlpha(palette.text, (60 * (1 - e)).toInt())
                    c.drawText(word, x, y + 14f, tp)
                    c.drawText(word, x, y - 10f, tp)
                }
                if (emph || active) {
                    tp.color = Color.WHITE
                    tp.shader = LinearGradient(x, 0f, x + widths[i], 0f, intArrayOf(palette.accent, Color.rgb(255, 122, 89), palette.accent2), null, Shader.TileMode.CLAMP)
                } else {
                    tp.shader = null
                    tp.color = palette.text
                }
                tp.alpha = (255 * e).toInt()
                c.drawText(word, x, y, tp)
                tp.shader = null
            }
            x += widths[i] + space
        }
    }

    companion object {
        /** When each list, chart or timeline item appears (s into the scene); the sound design uses the same times. */
        /** Per caption style: chip, colour-pop, boxed, glow. All SIL Open Font License (licences in assets/fonts). */
        /**
         * Caption safe zone: clear of the right-side like/comment/share buttons (about the right 15%)
         * and above the bottom title/description area.
         */
        const val CAP_CX = 492f
        const val CAP_W = 780f

        /** Glass micro-event times (seconds into the scene); the sound mix puts a click on each. */
        const val HOOK_CLICK = 0.75
        /** Extra size of the baked vignette/grain picture, so it can jitter without showing an edge. */
        const val FINISH_PAD = 16f

        /** Split screen: the scene card on top, the 3D panel below; captions stay under both. */
        val SPLIT_INFO = RectF(0f, 0f, 1080f, 960f)
        val SPLIT_3D = RectF(0f, 960f, 1080f, 1920f)
        /** Centre and scale of the 3D stage: inside the bottom half, clear of YouTube's title and buttons (bottom ~300 px). */
        const val STAGE_Y = 1340f
        const val STAGE_SIZE = 195f
        const val SPLIT_CAPTION_Y = 1010f
        /** 3.32: skit captions sit on the floor under the characters' feet. */
        const val FUN_CAPTION_Y = 1700f
        val FUN_YELLOW = Color.rgb(255, 221, 0)

        /** Talking scenes that get a matching picture or clip behind the words. */
        /** 3.31: wall colours (top, bottom) of each skit place. */
        val SET_COLORS: Map<String, Pair<Int, Int>> = mapOf(
            "classroom" to (Color.rgb(250, 232, 190) to Color.rgb(236, 205, 150)), "school" to (Color.rgb(250, 232, 190) to Color.rgb(236, 205, 150)),
            "store" to (Color.rgb(232, 244, 250) to Color.rgb(200, 222, 236)), "office" to (Color.rgb(226, 232, 242) to Color.rgb(196, 206, 224)),
            "home" to (Color.rgb(255, 236, 214) to Color.rgb(240, 208, 176)), "street" to (Color.rgb(170, 215, 245) to Color.rgb(130, 190, 235)),
            "doctor" to (Color.rgb(222, 246, 240) to Color.rgb(186, 228, 218)), "hospital" to (Color.rgb(222, 246, 240) to Color.rgb(186, 228, 218)),
            "court" to (Color.rgb(214, 180, 140) to Color.rgb(170, 128, 90)), "plane" to (Color.rgb(236, 238, 244) to Color.rgb(206, 210, 222)),
            "park" to (Color.rgb(170, 215, 245) to Color.rgb(130, 190, 235)), "restaurant" to (Color.rgb(255, 226, 200) to Color.rgb(232, 180, 140)),
            "gym" to (Color.rgb(230, 230, 236) to Color.rgb(190, 190, 204)), "car" to (Color.rgb(200, 206, 220) to Color.rgb(160, 168, 190)),
            "party" to (Color.rgb(250, 210, 240) to Color.rgb(220, 160, 230)), "bedroom" to (Color.rgb(214, 220, 255) to Color.rgb(180, 188, 240)),
            "kitchen" to (Color.rgb(255, 244, 214) to Color.rgb(240, 220, 170)), "police" to (Color.rgb(214, 226, 250) to Color.rgb(170, 190, 236)),
        )
        val SET_EMOJI: Map<String, String> = mapOf(
            "classroom" to "🏫", "school" to "🏫", "store" to "🛒", "office" to "💼", "home" to "🏠", "street" to "🚦", "doctor" to "🩺",
            "hospital" to "🏥", "court" to "⚖️", "plane" to "✈️", "park" to "🌳", "restaurant" to "🍽️", "gym" to "🏋️", "car" to "🚗",
            "party" to "🎉", "bedroom" to "🛏️", "kitchen" to "🍳", "police" to "🚓",
        )
        /** 3.31: scene types of a funny skit. */
        val SKIT_TYPES = setOf("skit", "laugh")
        /** 3.31: size of the skit characters (pixels per world unit) and how long the "Moments later..." card shows. */
        const val SKIT_SIZE = 205f
        const val MOMENTS_CARD = 1.1
        /** 3.31: background-picture wash (alpha at top, upper middle, lower middle, bottom); was 225/170/165/230. */
        val BACKDROP_SCRIM = intArrayOf(170, 95, 95, 190)
        private val BACKDROP_TYPES = setOf("statement", "question", "stat", "emoji", "list", "steps", "compare", "outro", "", "hook", "timeline", "tier")
        fun wantsBackdrop(type: String) = type.lowercase(Locale.ROOT) in BACKDROP_TYPES

        /** How long a text entrance takes, in seconds. */
        const val ENTRANCE_DUR = 0.42

        /** When the map pin drops (the sound mix adds a click). */
        const val MAP_PIN = 1.35

        /** The hook intro effects run over the first seconds; frames 1+ get the impact glitch. */
        const val HOOK_FX_END = 5.0
        val GLITCH_A = 0.03..0.17
        val GLITCH_CUT = -0.05..0.08

        /** Scenes the kinetic look turns into slamming word stacks. */
        val KINETIC_TYPES = setOf("statement", "question", "emoji")
        const val OUTRO_BANNER = 0.35
        const val OUTRO_CLICK = 1.25

        val DISPLAY_FONTS = listOf("Poppins-ExtraBold.ttf", "Anton-Regular.ttf", "ArchivoBlack-Regular.ttf", "BebasNeue-Regular.ttf")

        fun itemDelays(n: Int, dur: Double): List<Double> {
            if (n <= 1) return List(n) { 0.0 }
            val spread = min(0.65 * dur, n * 0.9)
            return (0 until n).map { it * spread / (n - 1) * 0.9 }
        }

        /** Length of the fade from the last frame back into the first, for seamless loops. */
        const val LOOP = 0.45

        const val W = 1080f
        const val H = 1920f
        // Safe zones for TikTok, Reels and Shorts on 1080x1920: their buttons cover roughly the
        // right 120-180 px, the top 130-240 px and the bottom 320-660 px (caption, music, CTA).
        // Graphics live in 300-1150; captions sit around 1330, above the bottom overlay.
        const val SIDE = 110f
        const val ZONE_TOP = 300f
        const val ZONE_BOTTOM = 1150f
        const val CAPTION_Y = 1330f
        /** Length of the zoom-push between scenes, in seconds. */
        const val TRANSITION = 0.28
    }
}
