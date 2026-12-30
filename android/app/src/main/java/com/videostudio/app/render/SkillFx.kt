package com.videostudio.app.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 3.44: techniques from three free skill libraries the owner picked, redrawn natively for the phone renderer
 * (Canvas only: nothing is decoded, every texture is a tiny tile made in code, so renders stay safe and light).
 *
 *  - Pixel bursts — after pixelfx (MIT, Patch & Hugo Duprez, github.com/patch-gg/pixelfx): chunky pixel particles
 *    (coins, confetti, fireworks, comic POW, flames, smoke, level-up rings, sparkles) on the words that call for them.
 *  - Shot moves — after video-shotcraft (Apache-2.0, github.com/Vincentwei1021/video-shotcraft): a spotlight sweep
 *    over the hook, a slam-entrance impact on frame 1, L-shaped scan brackets that land on each burst.
 *  - Film finishes — inspired by the style families of Lemo-Opuscar by Lemomo (LemoLab), github.com/lemomo-ai/lemo-opuscar
 *    (risograph, newsreel, CRT terminal, blueprint, halftone, warm film). Original code; none of its docs are copied.
 *
 * Everything is a pure function of the frame time, so a resumed render draws exactly the same frames.
 */
object SkillFx {

    enum class Burst { COINS, CONFETTI, FIREWORK, POW, FLAME, SMOKE, LEVEL_UP, SPARKLE }
    enum class Finish { NONE, RISO, NEWSREEL, CRT, BLUEPRINT, HALFTONE, WARM_FILM }

    data class Cue(val t: Double, val burst: Burst, val x: Float, val y: Float, val seed: Int)

    private val CUE_WORDS: List<Pair<Burst, Set<String>>> = listOf(
        Burst.COINS to setOf("money", "dollar", "dollars", "cash", "rich", "richest", "price", "cost", "costs", "billion", "billions",
            "million", "millions", "salary", "profit", "earn", "earns", "paid", "pay", "worth", "coins", "gold"),
        Burst.SMOKE to setOf("explode", "exploded", "explosion", "bomb", "blast", "volcano", "destroyed", "destroy", "smoke", "collapse"),
        Burst.FLAME to setOf("fire", "fires", "hot", "hottest", "burn", "burns", "burning", "heat", "flame", "flames", "lava", "sun"),
        Burst.POW to setOf("hit", "hits", "crash", "crashed", "punch", "boom", "smash", "slam", "attack", "war", "fight", "impact"),
        Burst.FIREWORK to setOf("record", "win", "won", "winner", "best", "biggest", "largest", "first", "launch", "launched", "celebrate"),
        Burst.LEVEL_UP to setOf("grow", "grows", "grew", "rise", "rises", "faster", "stronger", "double", "doubled", "boost", "upgrade", "level"),
        Burst.SPARKLE to setOf("secret", "secrets", "magic", "hidden", "discover", "discovered", "diamond", "diamonds", "star", "stars", "shine"),
        Burst.CONFETTI to setOf("percent", "%", "times", "x"),
    )

    /** Which burst a spoken word calls for, if any. */
    fun burstFor(word: String): Burst? {
        val raw = word.trim()
        if (raw.startsWith("$") || raw.startsWith("€") || raw.startsWith("£")) return Burst.COINS
        val w = raw.lowercase(Locale.ROOT).trim { !it.isLetterOrDigit() && it != '%' }
        if (w.isEmpty()) return null
        if (w.endsWith("%")) return Burst.CONFETTI
        if (com.videostudio.app.ai.Bangla.has(raw)) { val en = com.videostudio.app.ai.Bangla.hints(raw); return CUE_WORDS.firstOrNull { c -> en.any { it in c.second } }?.first }
        return CUE_WORDS.firstOrNull { w in it.second }?.first
    }

    /**
     * The bursts of one video: at most [max], at least [gap] s apart, never in the first second (the hook has its own
     * impact) nor the last ([duration] − 1 s, where the loop fades).
     */
    fun cues(words: List<TimedWord>, duration: Double, anchorY: Float, w: Float = 1080f, max: Int = 6, gap: Double = 2.4): List<Cue> {
        val out = ArrayList<Cue>()
        var last = -99.0
        for ((i, tw) in words.withIndex()) {
            if (out.size >= max) break
            if (tw.start < 1.0 || tw.start > duration - 1.0 || tw.start - last < gap) continue
            val b = burstFor(tw.text) ?: continue
            val seed = (tw.text.hashCode() * 31 + i) and 0x7fffffff
            val x = w / 2 + ((seed % 5) - 2) * w * 0.09f
            out += Cue(tw.start, b, x, anchorY - 150f - (seed % 3) * 40f, seed)
            last = tw.start
        }
        return out
    }

    /** The film finish of one video: the topic picks it when it clearly fits, otherwise it rotates with the seed. */
    fun finishFor(text: String, seed: Int): Finish {
        val s = text.lowercase(Locale.ROOT)
        fun has(vararg k: String) = k.any { Regex("(?<![\\p{L}])$it").containsMatchIn(s) }
        return when {
            has("history", "ancient", "century", "war", "empire", "king", "1[0-9]{3}s?") -> Finish.NEWSREEL
            has("hacker", "computer", "code", "software", "internet", "ai ", "robot") -> Finish.CRT
            has("engineer", "invent", "machine", "design", "bridge", "rocket", "patent") -> Finish.BLUEPRINT
            has("money", "price", "brand", "ad ", "market") -> Finish.RISO
            else -> listOf(Finish.NONE, Finish.WARM_FILM, Finish.HALFTONE, Finish.RISO, Finish.NONE, Finish.CRT)[Math.floorMod(seed, 6)]
        }
    }

    private fun hash(i: Int, salt: Int): Float {
        var h = i * 374761393 + salt * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xffff) / 65535f
    }

    private fun clamp01(x: Double) = x.coerceIn(0.0, 1.0)
    private fun outCubic(x: Double) = 1 - (1 - clamp01(x)).let { it * it * it }
    private fun outBack(x: Double): Double { val c = clamp01(x) - 1; return 1 + 2.70158 * c * c * c + 1.70158 * c * c }

    /** Draws the bursts, shot moves and film finish of one video. Built once per render. */
    class Painter(
        private val w: Float,
        private val h: Float,
        /** Effects stay above this line (the split screen keeps the 3D half clean, 3.34). */
        private val clipBottom: Float,
        private val cues: List<Cue>,
        val finish: Finish,
        private val hookCenterY: Float,
    ) {
        private val px = 12f
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val multiply = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }
        private val tile = Paint()
        private val sweep = Paint()
        private var tileReady = false

        private fun pixel(c: Canvas, x: Float, y: Float, color: Int, size: Float = px) {
            if (y > clipBottom) return
            val sx = floor(x / px) * px
            val sy = floor(y / px) * px
            fill.color = color
            c.drawRect(sx, sy, sx + size, sy + size, fill)
        }

        private fun withAlpha(color: Int, a: Float) = Color.argb((a.coerceIn(0f, 1f) * Color.alpha(color)).toInt(), Color.red(color), Color.green(color), Color.blue(color))

        /** Pixel bursts on their words. */
        fun drawBursts(c: Canvas, t: Double) {
            for (q in cues) {
                val a = t - q.t
                if (a < 0 || a > 1.3) continue
                c.save()
                c.clipRect(0f, 0f, w, clipBottom)
                when (q.burst) {
                    Burst.COINS -> coins(c, q, a)
                    Burst.CONFETTI -> confetti(c, q, a)
                    Burst.FIREWORK -> firework(c, q, a)
                    Burst.POW -> pow(c, q, a)
                    Burst.FLAME -> flame(c, q, a)
                    Burst.SMOKE -> smoke(c, q, a)
                    Burst.LEVEL_UP -> levelUp(c, q, a)
                    Burst.SPARKLE -> sparkle(c, q, a)
                }
                brackets(c, q, a)
                c.restore()
            }
        }

        private val GOLD = intArrayOf(0xFF5C3008.toInt(), 0xFFD48E18.toInt(), 0xFFF5B92C.toInt(), 0xFFFFDE5E.toInt(), 0xFFFFF4BC.toInt())

        private fun coins(c: Canvas, q: Cue, a: Double) {
            val life = (1 - a / 1.3).toFloat()
            for (i in 0 until 9) {
                val s = (i / 8f) * 2 - 1
                val vx = s * 260f + (hash(i, q.seed) - 0.5f) * 80f
                val vy = -(620f + hash(i, q.seed + 1) * 360f)
                val x = q.x + vx * a.toFloat()
                val y = q.y + vy * a.toFloat() + 0.5f * 1500f * (a * a).toFloat()
                val turn = abs(cos(a * 12 + i)).toFloat().coerceAtLeast(0.2f)
                val r = 3
                for (yy in -r..r) for (xx in -r..r) {
                    val u = xx / (r * turn + 0.01f)
                    if (u * u + (yy * yy) / (r * r).toFloat() > 1f) continue
                    val shade = when { yy < -1 -> 4; xx < 0 -> 3; yy > 1 -> 1; else -> 2 }
                    pixel(c, x + xx * px, y + yy * px, withAlpha(GOLD[shade], life))
                }
            }
        }

        private val CONF = intArrayOf(0xFFFF4D6D.toInt(), 0xFFFFD23F.toInt(), 0xFF3BCEAC.toInt(), 0xFF5E8BFF.toInt(), 0xFFFFFFFF.toInt())

        private fun confetti(c: Canvas, q: Cue, a: Double) {
            val life = (1 - a / 1.3).toFloat()
            for (i in 0 until 46) {
                val ang = hash(i, q.seed) * 2 * PI
                val sp = 380f + hash(i, q.seed + 7) * 520f
                val drag = (1 - exp(-a * 3.2)).toFloat() / 3.2f
                val x = q.x + cos(ang).toFloat() * sp * drag + sin(a * 9 + i).toFloat() * 18f
                val y = q.y + sin(ang).toFloat() * sp * drag + 260f * (a * a).toFloat()
                pixel(c, x, y, withAlpha(CONF[i % CONF.size], life), if (i % 3 == 0) px * 2 else px)
            }
        }

        private fun firework(c: Canvas, q: Cue, a: Double) {
            val ring = outCubic(a / 0.7).toFloat() * 300f
            val life = (1 - a / 1.3).toFloat()
            for (i in 0 until 28) {
                val ang = i / 28.0 * 2 * PI
                val tw = if (a > 0.6 && hash(i, (a * 20).toInt()) > 0.5f) 1f else 0.6f
                for (k in 0 until 3) {
                    val rr = ring - k * 26f
                    if (rr <= 0) continue
                    pixel(c, q.x + cos(ang).toFloat() * rr, q.y + sin(ang).toFloat() * rr + 120f * (a * a).toFloat(),
                        withAlpha(if (k == 0) Color.WHITE else CONF[(i + k) % 4], life * tw * (1 - k * 0.3f)))
                }
            }
        }

        private fun pow(c: Canvas, q: Cue, a: Double) {
            val k = outBack(a / 0.25).toFloat()
            val life = if (a < 0.9) 1f else (1 - (a - 0.9) / 0.4).toFloat()
            val spikes = 12
            val path = android.graphics.Path()
            for (i in 0..spikes * 2) {
                val ang = i / (spikes * 2.0) * 2 * PI - PI / 2
                val r = (if (i % 2 == 0) 190f else 105f) * k * (1 + 0.08f * hash(i, q.seed))
                val x = q.x + cos(ang).toFloat() * r
                val y = q.y + sin(ang).toFloat() * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            fill.color = withAlpha(0xFFFFD23F.toInt(), life)
            c.drawPath(path, fill)
            stroke.color = withAlpha(0xFF1A1A1A.toInt(), life); stroke.strokeWidth = 10f
            c.drawPath(path, stroke)
            stroke.color = withAlpha(Color.WHITE, life * 0.8f); stroke.strokeWidth = 8f
            for (i in 0 until 8) { // speed lines
                val ang = i / 8.0 * 2 * PI + 0.2
                val r0 = 230f * k; val r1 = r0 + 90f
                c.drawLine(q.x + cos(ang).toFloat() * r0, q.y + sin(ang).toFloat() * r0, q.x + cos(ang).toFloat() * r1, q.y + sin(ang).toFloat() * r1, stroke)
            }
        }

        private val FIRE = intArrayOf(0xFFFFF4BC.toInt(), 0xFFFFD23F.toInt(), 0xFFFF8C1A.toInt(), 0xFFE0401A.toInt(), 0xFF7A1A10.toInt())

        private fun flame(c: Canvas, q: Cue, a: Double) {
            val life = if (a < 1.0) min(1f, (a / 0.15).toFloat()) else (1 - (a - 1.0) / 0.3).toFloat()
            val f = (a * 14).toInt()
            for (i in 0 until 60) {
                val age = ((hash(i, q.seed) + a * 1.6) % 1.0).toFloat()
                val x = q.x + (hash(i, q.seed + 3) - 0.5f) * 170f * (1 - age) + sin(age * 9 + i).toFloat() * 10f
                val y = q.y + 140f - age * 300f
                val shade = min(4, (age * 5).toInt())
                if (hash(i, f) < 0.12f) continue // flicker
                pixel(c, x, y, withAlpha(FIRE[shade], life * (1 - age * 0.6f)), if (age < 0.3f) px * 2 else px)
            }
        }

        private fun smoke(c: Canvas, q: Cue, a: Double) {
            if (a < 0.18) { // flash first
                fill.color = withAlpha(0xFFFFF4BC.toInt(), (1 - a / 0.18).toFloat())
                c.drawCircle(q.x, q.y, (a / 0.18).toFloat() * 160f, fill)
            }
            val life = (1 - a / 1.3).toFloat()
            for (i in 0 until 14) {
                val ang = hash(i, q.seed) * 2 * PI
                val d = outCubic(a / 0.9).toFloat() * (150f + hash(i, q.seed + 2) * 120f)
                val cx = q.x + cos(ang).toFloat() * d
                val cy = q.y + sin(ang).toFloat() * d - 90f * a.toFloat()
                val r = ((2 + 3 * a) * px).toFloat()
                val g = if (i % 2 == 0) 0xFF8A8A8A.toInt() else 0xFFBDBDBD.toInt()
                var yy = -r
                while (yy <= r) { var xx = -r; while (xx <= r) { if (xx * xx + yy * yy <= r * r) pixel(c, cx + xx, cy + yy, withAlpha(g, life * 0.85f)); xx += px }; yy += px }
            }
        }

        private fun levelUp(c: Canvas, q: Cue, a: Double) {
            val life = (1 - a / 1.3).toFloat()
            for (ring in 0..1) {
                val k = outCubic((a - ring * 0.18) / 0.8).toFloat()
                if (k <= 0f) continue
                val r = 40f + k * 230f
                val n = (r / 9f).toInt().coerceAtLeast(12)
                for (i in 0 until n) {
                    val ang = i * 2 * PI / n
                    pixel(c, q.x + cos(ang).toFloat() * r, q.y + sin(ang).toFloat() * r * 0.45f, withAlpha(0xFF3BCEAC.toInt(), life * (1 - k * 0.5f)))
                }
            }
            for (i in 0 until 10) { // rising sparks
                val age = ((hash(i, q.seed) + a * 1.2) % 1.0).toFloat()
                pixel(c, q.x + (hash(i, q.seed + 5) - 0.5f) * 300f, q.y + 60f - age * 340f, withAlpha(if (i % 2 == 0) Color.WHITE else 0xFF9BFFDF.toInt(), life * (1 - age)))
            }
        }

        private fun sparkle(c: Canvas, q: Cue, a: Double) {
            for (i in 0 until 9) {
                val local = a - hash(i, q.seed) * 0.6
                if (local < 0 || local > 0.6) continue
                val k = sin(local / 0.6 * PI).toFloat()
                val x = q.x + (hash(i, q.seed + 1) - 0.5f) * 460f
                val y = q.y + (hash(i, q.seed + 2) - 0.5f) * 260f
                val arm = (1 + (k * 3).toInt())
                for (j in -arm..arm) {
                    val col = withAlpha(if (abs(j) <= 1) Color.WHITE else 0xFFFFDE5E.toInt(), k)
                    pixel(c, x + j * px, y, col); pixel(c, x, y + j * px, col)
                }
            }
        }

        /** Scan brackets (shotcraft): four L-shaped corners land, one after another, around the burst. */
        private fun brackets(c: Canvas, q: Cue, a: Double) {
            if (a > 0.8) return
            val fade = if (a < 0.6) 1f else (1 - (a - 0.6) / 0.2).toFloat()
            stroke.color = withAlpha(Color.WHITE, 0.9f * fade); stroke.strokeWidth = 6f
            val half = 240f; val arm = 54f
            for (i in 0 until 4) {
                val k = outBack((a - i * 0.022) / 0.055).toFloat()
                if (k <= 0f) continue
                val sx = if (i % 2 == 0) -1 else 1
                val sy = if (i < 2) -1 else 1
                val off = (1 - k) * 30f
                val cx = q.x + sx * (half + off); val cy = q.y + sy * (half * 0.7f + off)
                c.drawLine(cx, cy, cx - sx * arm, cy, stroke)
                c.drawLine(cx, cy, cx, cy - sy * arm, stroke)
            }
        }

        /** Hook moves (shotcraft): a slam impact on frame 1, then a soft spotlight sweeps across the picture. */
        fun drawShots(c: Canvas, t: Double) {
            if (t > 1.6) return
            c.save()
            c.clipRect(0f, 0f, w, clipBottom)
            if (t < 0.45) {
                val k = outCubic(t / 0.45).toFloat()
                stroke.color = withAlpha(Color.WHITE, (1 - k) * 0.85f)
                stroke.strokeWidth = 14f * (1 - k) + 2f
                c.drawCircle(w / 2, hookCenterY, 60f + k * 520f, stroke)
                c.drawCircle(w / 2, hookCenterY, 30f + k * 320f, stroke)
                for (i in 0 until 10) {
                    val ang = i / 10.0 * 2 * PI
                    val r0 = 140f + k * 300f
                    c.drawLine(w / 2 + cos(ang).toFloat() * r0, hookCenterY + sin(ang).toFloat() * r0,
                        w / 2 + cos(ang).toFloat() * (r0 + 120f), hookCenterY + sin(ang).toFloat() * (r0 + 120f), stroke)
                }
            }
            if (t in 0.2..1.5) {
                val k = ((t - 0.2) / 1.3).toFloat()
                val x = -w * 0.6f + k * w * 2.2f
                sweep.shader = LinearGradient(x - 260f, 0f, x + 260f, 0f,
                    intArrayOf(0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
                c.save()
                c.skew(-0.35f, 0f)
                c.drawRect(-w, 0f, w * 2, clipBottom, sweep)
                c.restore()
            }
            c.restore()
        }

        /** A small repeating texture made in code for this video's finish (64×64, never decoded from a file). */
        private fun makeTile(): Bitmap? {
            val size = 64
            val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val tc = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            when (finish) {
                Finish.CRT -> { p.color = 0x40000000; for (y in 0 until size step 4) tc.drawRect(0f, y.toFloat(), size.toFloat(), y + 1.5f, p) }
                Finish.BLUEPRINT -> { p.color = 0x22FFFFFF; p.strokeWidth = 1f; tc.drawLine(0f, 0f, size.toFloat(), 0f, p); tc.drawLine(0f, 0f, 0f, size.toFloat(), p)
                    p.color = 0x12FFFFFF; tc.drawLine(0f, 32f, size.toFloat(), 32f, p); tc.drawLine(32f, 0f, 32f, size.toFloat(), p) }
                Finish.HALFTONE -> { p.color = 0x26000000; for (y in 0 until 4) for (x in 0 until 4) tc.drawCircle(x * 16f + 8f + (y % 2) * 8f, y * 16f + 8f, 3.2f, p) }
                Finish.RISO -> { p.color = 0x2AFF48B0; for (y in 0 until 5) for (x in 0 until 5) tc.drawCircle(x * 13f + 6f + (y % 2) * 6f, y * 13f + 6f, 2.4f, p) }
                else -> return null
            }
            return b
        }

        /** The film finish over the picture (top half only in the split screen). */
        fun drawFinish(c: Canvas, t: Double) {
            if (finish == Finish.NONE) return
            if (!tileReady) { tileReady = true; makeTile()?.let { tile.shader = BitmapShader(it, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) } }
            c.save()
            c.clipRect(0f, 0f, w, clipBottom)
            when (finish) {
                Finish.NEWSREEL -> {
                    multiply.color = 0xFFF2E2C2.toInt(); c.drawRect(0f, 0f, w, clipBottom, multiply)
                    val f = (t * 24).toInt()
                    fill.color = Color.argb((14 + 22 * hash(f, 7)).toInt(), 0, 0, 0); c.drawRect(0f, 0f, w, clipBottom, fill)
                    stroke.color = 0x55F3E7CF; stroke.strokeWidth = 2f
                    for (i in 0 until 2) if (hash(f, i) > 0.45f) { val x = hash(f, i + 9) * w; c.drawLine(x, 0f, x + 6f, clipBottom, stroke) }
                }
                Finish.WARM_FILM -> { multiply.color = 0xFFFFF6EC.toInt(); c.drawRect(0f, 0f, w, clipBottom, multiply) }
                Finish.BLUEPRINT -> { multiply.color = 0xFFE8F0FF.toInt(); c.drawRect(0f, 0f, w, clipBottom, multiply); c.drawRect(0f, 0f, w, clipBottom, tile) }
                Finish.CRT -> {
                    c.drawRect(0f, 0f, w, clipBottom, tile)
                    val y = ((t * 0.35) % 1.0).toFloat() * (clipBottom + 200f) - 100f
                    sweep.shader = LinearGradient(0f, y - 90f, 0f, y + 90f, intArrayOf(0x00FFFFFF, 0x14FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
                    c.drawRect(0f, y - 90f, w, y + 90f, sweep)
                }
                Finish.RISO -> {
                    c.save(); c.translate(3f, 2f); c.drawRect(-3f, -2f, w, clipBottom, tile); c.restore() // misregistered second ink
                    c.drawRect(0f, 0f, w, clipBottom, tile)
                }
                Finish.HALFTONE -> c.drawRect(0f, 0f, w, clipBottom, tile)
                Finish.NONE -> {}
            }
            c.restore()
        }
    }

    /** Builds this video's effects from its timed words (cues), its whole script (finish) and its layout. */
    fun painter(words: List<TimedWord>, script: String, duration: Double, split3d: Boolean, captionY: Float, w: Float = 1080f, h: Float = 1920f): Painter {
        val clip = if (split3d) h / 2 else h
        val anchor = min(captionY, clip - 40f)
        return Painter(w, h, clip, cues(words, duration, max(anchor, 400f), w), finishFor(script, script.hashCode()), if (split3d) h * 0.22f else h * 0.32f)
    }
}
