package com.videostudio.app.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.videostudio.app.ai.FunSkit
import com.videostudio.app.data.Scene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 3.32, owner: "full-screen 2D animation with characters talking, exactly like the reference reels (Laugh & Repeat);
 * forget the pictures and the 3D section". The whole 1080x1920 frame is one flat 2D cartoon scene: an everyday place
 * drawn in bold outlines, and the cast (round white heads, dot eyes, flat coloured clothes) acting every line.
 *
 * The animation rules come from the three skills the owner picked, re-made for Android Canvas (their code is web/JS):
 * - Lemo-Opuscar (character rigs): every pose change goes through damped springs; the body arrives first, forearms
 *   later with a little overshoot; anticipation (a dip before a jump); breathing and sway on each character's own phase.
 * - PixelFX (acting): wind-up, a freeze on the hit, the target rocks back, then recovers; cartoon marks that sell a feeling.
 * - Video Shotcraft (shots): a camera grammar (wide two-shot, close-up on the punch line, crash zoom with a 3-frame
 *   impact frame and a decaying shake on the twist), hard cuts on the line changes like an editor.
 * Everything is a pure function of time (no state between frames), so any frame renders the same, in any order.
 */
class Toon2D(
    private val scenes: List<Scene>, private val timeline: Timeline, cast: List<FunSkit.Character>,
    /** 3.33: stick figures (like the reference page Stickman Laughs) instead of the clothed cartoon look. */
    private val stick: Boolean = false,
) {
    private val cast = cast.ifEmpty { listOf(FunSkit.Character("Sam", false, "adult", 0xFF2F80ED.toInt()), FunSkit.Character("Mia", true, "adult", 0xFFF2C94C.toInt())) }
    private val n = this.cast.size
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER }
    private val path = Path()
    private val rect = RectF()

    /** The line where the joke flips (crash zoom + impact frame): the one before the first big reaction. */
    val twist: Int = twistOf(scenes)

    /** Stage x of each character (2: facing each other; 3: a row). */
    private val xs: List<Float> = when (n) { 1 -> listOf(540f); 2 -> listOf(310f, 770f); else -> listOf(215f, 540f, 865f) }

    fun draw(c: Canvas, t: Double) {
        val span = timeline.sceneAt(t)
        val i = span.index
        val lt = t - span.start
        val dur = (span.end - span.start).coerceAtLeast(0.3)
        val scene = scenes[i]
        c.save()
        // Camera (shake, then the shot's framing), the world, the cast and the cartoon marks.
        val shake = shake(i, lt)
        c.translate(shake.first, shake.second)
        camera(c, i, lt, dur)
        background(c, scene.setting, t)
        // Back to front: the listeners first, the speaker last (in front).
        val order = cast.indices.sortedBy { if (it == speaker(i)) 1 else 0 }
        for (k in order) character(c, k, i, lt, t)
        if (scene.setting == "jail") jailBars(c)
        if (scene.type == "laugh") haPops(c, lt)
        sfxMarks(c, i, lt, dur, t)
        c.restore()
        moodLight(c, scene.sfx, lt, dur)
        if (i == twist && lt < IMPACT) impactFrame(c, lt)
    }

    private fun speaker(i: Int) = scenes.getOrNull(i)?.speaker?.coerceIn(0, n - 1) ?: 0

    // ---------------------------------------------------------------- camera

    private fun camera(c: Canvas, i: Int, lt: Double, dur: Double) {
        val scene = scenes[i]
        val sx = xs[speaker(i)]
        val headY = FLOOR - 640f * scale(speaker(i))
        val drift = (0.035 * min(1.0, lt / dur)).toFloat()
        var s: Float; var fx: Float; var fy: Float
        when {
            scene.type == "laugh" -> { s = 1.02f + drift; fx = W / 2; fy = H / 2 + 40f }
            i == twist -> { // crash zoom: a tiny pull back, then a fast push onto the speaker
                val k = if (lt < 0.06) -0.03f * (lt / 0.06).toFloat() else (1 - exp(-(lt - 0.06) * 16)).toFloat()
                s = 1.12f + 0.42f * k + drift; fx = sx; fy = headY + 210f
            }
            scene.sfx == "sting" -> { // fake-dramatic push onto the face, one step per "dun"
                val step = min(3, 1 + (lt / 0.34).toInt())
                s = 1.1f + 0.16f * step + drift; fx = sx; fy = headY + 200f
            }
            scene.sfx in setOf("crickets", "silence") -> { s = 1.08f + (0.12 * min(1.0, lt / dur)).toFloat(); fx = sx; fy = headY + 300f } // the awkward slow push-in
            scene.sfx in setOf("aww", "violin") -> { s = 1.2f + drift; fx = W / 2 + (sx - W / 2) * 0.5f; fy = headY + 320f } // soft, warm two-shot
            i == 0 -> { s = 1.0f + drift * 1.6f; fx = W / 2; fy = H / 2 }
            scene.pose in REACTIONS -> { s = 1.36f + drift; fx = sx; fy = headY + 260f }
            i % 3 == 1 -> { s = 1.32f + drift; fx = sx; fy = headY + 280f }
            i % 3 == 2 -> { s = 1.14f + drift; fx = W / 2 + (sx - W / 2) * 0.35f; fy = H / 2 + 60f }
            else -> { s = 1.0f + drift; fx = W / 2; fy = H / 2 }
        }
        s = max(1f, s)
        val hw = W / (2 * s); val hh = H / (2 * s)
        fx = fx.coerceIn(hw, W - hw); fy = fy.coerceIn(hh, H - hh)
        c.translate(W / 2, H / 2); c.scale(s, s); c.translate(-fx, -fy)
    }

    private fun shake(i: Int, lt: Double): Pair<Float, Float> {
        val scene = scenes[i]
        val amp = when {
            i == twist && lt > IMPACT -> 16.0 * exp(-(lt - IMPACT) * 9)
            scene.type == "laugh" -> 5.0 * (0.6 + 0.4 * sin(lt * 9))
            scene.pose == "shock" && lt < 0.6 -> 10.0 * exp(-lt * 7)
            scene.pose == "angry" && lt < 0.5 -> 6.0 * exp(-lt * 6)
            else -> 0.0
        }
        if (amp < 0.3) return 0f to 0f
        return (amp * sin(lt * 71)).toFloat() to (amp * cos(lt * 53)).toFloat()
    }

    /** The 3-frame impact frame of the twist: ink burst lines on a white flash (the anime hit frame). */
    private fun impactFrame(c: Canvas, lt: Double) {
        val a = (255 * (1 - lt / IMPACT)).toInt().coerceIn(0, 255)
        fill.color = Color.argb((a * 0.55).toInt(), 255, 255, 255); c.drawRect(0f, 0f, W, H, fill)
        fill.color = Color.argb(a, 20, 20, 28)
        val cx = W / 2; val cy = H * 0.42f
        for (k in 0 until 40) {
            val ang = k * 2 * PI / 40 + (k % 3) * 0.05
            val r0 = 360f + 140f * ((k * 37) % 7) / 7f
            val wdt = 0.018 + 0.012 * ((k * 13) % 5) / 5.0
            path.reset()
            path.moveTo(cx + (cos(ang - wdt) * 1600).toFloat(), cy + (sin(ang - wdt) * 1600).toFloat())
            path.lineTo(cx + (cos(ang) * r0).toFloat(), cy + (sin(ang) * r0).toFloat())
            path.lineTo(cx + (cos(ang + wdt) * 1600).toFloat(), cy + (sin(ang + wdt) * 1600).toFloat())
            path.close(); c.drawPath(path, fill)
        }
    }

    // ---------------------------------------------------------------- characters

    /** Arm angles are outward-positive (0 = hanging down, 90 = out sideways, 180 = straight up). */
    data class Pose(
        val fu: Float, val fl: Float, val bu: Float, val bl: Float,
        val lean: Float = 0f, val tilt: Float = 0f, val lift: Float = 0f, val sh: Float = 0f,
    )

    private fun scale(k: Int) = when (cast[k].age) { "kid" -> 0.74f; "old" -> 0.95f; else -> 1f }

    /** The pose a character holds during line [i]: the speaker acts the line; the others listen and react. */
    private fun poseName(k: Int, i: Int): String {
        val s = scenes.getOrNull(i) ?: return "idle"
        if (s.type == "laugh") return "laugh"
        if (k == speaker(i)) return s.pose
        val sp = s.pose
        return when {
            i == twist -> "listen"
            sp == "shock" || sp == "angry" -> "lean_back"
            sp == "laugh" -> "smile"
            else -> "listen"
        }
    }

    private fun facing(k: Int, i: Int): Float {
        val sp = speaker(i)
        val target = if (k == sp) {
            // The speaker looks at whoever spoke last (or the nearest character).
            val prev = (i - 1 downTo 0).map { speaker(it) }.firstOrNull { it != k } ?: if (k == 0) 1 else k - 1
            prev.coerceIn(0, n - 1)
        } else sp
        if (target == k) return if (xs[k] < W / 2) 1f else -1f
        return if (xs[target] > xs[k]) 1f else -1f
    }

    /** Damped spring step response (ζ ≈ 0.5: a little overshoot, settles in ~0.4 s). */
    private fun spring(tau: Double, w: Double): Float {
        if (tau <= 0) return 0f
        val z = 0.5; val wd = w * sqrt(1 - z * z)
        return (1 - exp(-z * w * tau) * (cos(wd * tau) + z * w / wd * sin(wd * tau))).toFloat()
    }

    private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

    /** The pose at this moment: from the last line's pose into this line's, through springs (forearms lag). */
    private fun livePose(k: Int, i: Int, lt: Double, t: Double): Pose {
        val from = POSES[poseName(k, i - 1)] ?: POSES.getValue("idle")
        val to0 = POSES[poseName(k, i)] ?: POSES.getValue("idle")
        val name = poseName(k, i)
        val ph = k * 1.7
        var to = to0
        // Moving poses: dance, laughing, a fist shaking, a talking hand.
        when (name) {
            "dance" -> to = to.copy(fu = 150f + 25f * sin(t * 8).toFloat(), bu = 60f + 45f * sin(t * 8 + PI).toFloat(), lean = 7f * sin(t * 4).toFloat())
            "laugh" -> to = to.copy(tilt = to.tilt + 5f * sin(t * 19 + ph).toFloat())
            "angry" -> if (lt < 1.2) to = to.copy(fl = to.fl + 16f * sin(t * 30).toFloat())
            "smile" -> to = to.copy(tilt = to.tilt + 2f * sin(t * 6 + ph).toFloat())
        }
        // Shock: anticipation dip, jump, land.
        if (name == "shock" || (name == "lean_back" && lt < 0.8)) {
            val l = when { lt < 0.08 -> -14f * (lt / 0.08).toFloat(); lt < 0.55 -> to.lift; else -> to.lift * exp(-(lt - 0.55) * 7).toFloat() }
            to = to.copy(lift = l)
        }
        val body = spring(lt, 17.0); val upper = spring(lt - 0.02, 13.0); val fore = spring(lt - 0.05, 10.0)
        var p = Pose(
            fu = mix(from.fu, to.fu, upper), fl = mix(from.fl, to.fl, fore),
            bu = mix(from.bu, to.bu, upper), bl = mix(from.bl, to.bl, fore),
            lean = mix(from.lean, to.lean, body), tilt = mix(from.tilt, to.tilt, body),
            lift = if (name == "shock" || name == "lean_back") to.lift else mix(from.lift, to.lift, body), sh = mix(from.sh, to.sh, body),
        )
        // Breathing and a slow sway, each on its own phase (a crowd never moves in unison).
        p = p.copy(lean = p.lean + 1.4f * sin(t * 1.3 + ph).toFloat(), tilt = p.tilt + 1.2f * sin(t * 0.9 + ph * 2).toFloat())
        // Beat gestures on each spoken word: the talking hand lifts and the head nods, then settles.
        if (k == speaker(i) && scenes[i].type != "laugh") {
            val beat = wordBeat(i, t)
            if (name == "talk" || name == "point" || name == "angry" || name == "proud") p = p.copy(fl = p.fl + 16f * beat, fu = p.fu + 6f * beat)
            p = p.copy(tilt = p.tilt - 3f * beat)
        }
        return p
    }

    /** 1 right on a word's start, fading out quickly (for gestures and nods). */
    private fun wordBeat(i: Int, t: Double): Float {
        var b = 0.0
        for (w in timeline.words) {
            if (w.scene != i) continue
            val x = t - w.start
            if (x in 0.0..0.5) b = max(b, exp(-x * 7))
        }
        return b.toFloat()
    }

    /** How open the speaker's mouth is (0..1), from the voice's word timings: syllable flaps inside each word. */
    private fun mouthOpen(i: Int, t: Double): Float {
        for (w in timeline.words) {
            if (w.scene != i || t < w.start || t > w.end) continue
            val len = (w.end - w.start).coerceAtLeast(0.08)
            val vowels = w.text.count { it.lowercaseChar() in "aeiouyáéíóúãõâêôàèùìòäöüıç" || it in '\u093E'..'\u094C' || it in '\u0905'..'\u0914' }
            val syll = (if (vowels > 0) vowels else w.text.count { it.isLetter() } / 3).coerceIn(1, 4)
            val x = (t - w.start) / len
            return (0.35 + 0.65 * abs(sin(PI * syll * x))).toFloat()
        }
        return 0f
    }

    private fun blinking(k: Int, t: Double): Boolean {
        val period = 2.6 + (k * 0.9) % 1.7
        return ((t + k * 0.77) % period) < 0.11
    }

    private fun character(c: Canvas, k: Int, i: Int, lt: Double, t: Double) {
        val ch = cast[k]
        val s = scale(k)
        val f = facing(k, i)
        val p = livePose(k, i, lt, t)
        val name = poseName(k, i)
        val talking = k == speaker(i) && scenes[i].type != "laugh"
        val laughBob = if (name == "laugh") (14f * abs(sin(t * 11 + k))).toFloat() else 0f
        val danceBob = if (name == "dance") (18f * abs(sin(t * 8))).toFloat() else 0f
        val x = xs[k]
        val shirt = ch.shirt
        val pants = PANTS[Math.floorMod(ch.name.hashCode(), PANTS.size)]
        val ink = INK
        c.save()
        c.translate(x, FLOOR - p.lift - laughBob - danceBob)
        c.scale(s, s)
        // Ground shadow (stays on the floor when they jump).
        fill.color = Color.argb(46, 0, 0, 0)
        val up = (p.lift + laughBob + danceBob) / s
        val sh = (1f - min(0.5f, up / 160f))
        rect.set(-95f * sh, -14f + up, 95f * sh, 14f + up); c.drawOval(rect, fill)
        // Legs (dark trousers with ink outline) and shoes.
        val hipY = -330f
        val step = if (name == "dance") 26f * sin(t * 8).toFloat() else 0f
        for (side in listOf(-1f, 1f)) {
            val hx = side * 34f; val fx = side * 50f + (if (side > 0) step else -step)
            if (stick) {
                path.reset(); path.moveTo(0f, hipY); path.quadTo(hx + (fx - hx) * 0.5f, hipY * 0.5f, fx, -16f)
                line.color = ink; line.strokeWidth = STICK_W; c.drawPath(path, line)
                fill.color = ink; rect.set(fx - 24f + 10f * f, -22f, fx + 24f + 10f * f, 2f); c.drawRoundRect(rect, 12f, 12f, fill)
                continue
            }
            limb(c, hx, hipY, hx + (fx - hx) * 0.5f, hipY * 0.5f, fx, -22f, 52f, pants)
            fill.color = ink; rect.set(fx - 38f + 10f * f, -34f, fx + 38f + 10f * f, 4f); c.drawRoundRect(rect, 18f, 18f, fill)
        }
        // Spine: lean (forward = towards the facing side) and shoulders.
        val leanR = Math.toRadians((p.lean * f).toDouble())
        val topX = (sin(leanR) * 280).toFloat()
        val topY = hipY - (cos(leanR) * 280).toFloat() - p.sh * 0.3f
        val shY = topY + 16f - p.sh
        // Torso (flat shirt with ink outline; one line for a stick figure).
        if (stick) {
            line.color = ink; line.strokeWidth = STICK_W
            path.reset(); path.moveTo(0f, hipY); path.quadTo(topX * 0.5f, (hipY + shY) / 2, topX, shY - 30f); c.drawPath(path, line)
        } else {
        path.reset()
        path.moveTo(topX - 84f, shY + 6f)
        path.quadTo(topX, shY - 22f, topX + 84f, shY + 6f)
        path.lineTo(70f, hipY + 26f)
        path.quadTo(0f, hipY + 44f, -70f, hipY + 26f)
        path.close()
        fill.color = shirt; c.drawPath(path, fill)
        line.color = ink; line.strokeWidth = 9f; c.drawPath(path, line)
        // Collar.
        line.strokeWidth = 7f; path.reset(); path.moveTo(topX - 26f, shY - 8f); path.quadTo(topX, shY + 22f, topX + 26f, shY - 8f); c.drawPath(path, line)
        }
        // Head (with neck tilt).
        val tilt = Math.toRadians((p.lean * f + p.tilt * f).toDouble())
        val headR = 112f
        val hx = topX + (sin(tilt) * 128).toFloat()
        val hy = topY - (cos(tilt) * 128).toFloat()
        // Arms: front (towards the facing side) and back.
        val armX = if (stick) 6f else 78f; val armY = if (stick) -10f else 18f
        arm(c, topX + armX * f, shY + armY, f, p.fu, p.fl, shirt)
        arm(c, topX - armX * f, shY + armY, -f, p.bu, p.bl, shirt)
        head(c, k, hx, hy, headR, f, p, name, talking, i, t)
        c.restore()
        marks(c, k, x, FLOOR - p.lift - laughBob, s, f, name, lt, t)
    }

    /** One limb as a thick tube with an ink outline (two strokes, round caps). */
    private fun limb(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, w: Float, color: Int) {
        path.reset(); path.moveTo(x0, y0); path.quadTo(x1, y1, x2, y2)
        line.color = INK; line.strokeWidth = w + 16f; c.drawPath(path, line)
        line.color = color; line.strokeWidth = w; c.drawPath(path, line)
    }

    private fun arm(c: Canvas, sx: Float, sy: Float, side: Float, upper: Float, bend: Float, sleeve: Int) {
        val a1 = Math.toRadians(upper.toDouble()); val a2 = Math.toRadians((upper + bend).toDouble())
        val ex = sx + (sin(a1) * 150 * side).toFloat(); val ey = sy + (cos(a1) * 150).toFloat()
        val hx = ex + (sin(a2) * 135 * side).toFloat(); val hy = ey + (cos(a2) * 135).toFloat()
        if (stick) {
            path.reset(); path.moveTo(sx, sy); path.lineTo(ex, ey); path.lineTo(hx, hy)
            line.color = INK; line.strokeWidth = STICK_W; c.drawPath(path, line)
            fill.color = INK; c.drawCircle(hx, hy, 13f, fill)
            return
        }
        // Upper arm: sleeve colour; forearm: skin (white, like the heads).
        path.reset(); path.moveTo(sx, sy); path.lineTo(ex, ey); path.lineTo(hx, hy)
        line.color = INK; line.strokeWidth = 50f; c.drawPath(path, line)
        line.color = SKIN; line.strokeWidth = 34f
        path.reset(); path.moveTo(ex, ey); path.lineTo(hx, hy); c.drawPath(path, line)
        line.color = sleeve; line.strokeWidth = 36f
        path.reset(); path.moveTo(sx, sy); path.lineTo(sx + (ex - sx) * 0.9f, sy + (ey - sy) * 0.9f); c.drawPath(path, line)
        fill.color = SKIN; c.drawCircle(hx, hy, 25f, fill)
        line.color = INK; line.strokeWidth = 8f; c.drawCircle(hx, hy, 25f, line)
    }

    private fun head(c: Canvas, k: Int, hx: Float, hy: Float, r: Float, f: Float, p: Pose, name: String, talking: Boolean, i: Int, t: Double) {
        val ch = cast[k]
        val hair = when (ch.age) { "old" -> Color.rgb(200, 200, 206); else -> HAIR[Math.floorMod(ch.name.hashCode() / 7, HAIR.size)] }
        val style = Math.floorMod(ch.name.hashCode(), 3)
        // Long hair behind the head.
        if (ch.female) {
            fill.color = hair; path.reset()
            path.addRoundRect(hx - r * 1.04f, hy - r * 0.15f, hx + r * 1.04f, hy + r * (if (ch.age == "kid") 0.75f else 1.25f), r * 0.55f, r * 0.55f, Path.Direction.CW)
            c.drawPath(path, fill); line.color = INK; line.strokeWidth = 8f; c.drawPath(path, line)
            if (ch.age == "kid") for (side in listOf(-1f, 1f)) { // pigtails
                fill.color = hair; c.drawCircle(hx + side * r * 1.15f, hy + r * 0.1f, r * 0.42f, fill); c.drawCircle(hx + side * r * 1.15f, hy + r * 0.1f, r * 0.42f, line)
            }
        }
        // The round white head with its bold outline.
        fill.color = SKIN; c.drawCircle(hx, hy, r, fill)
        line.color = INK; line.strokeWidth = 10f; c.drawCircle(hx, hy, r, line)
        // Hair on top.
        fill.color = hair
        if (ch.age == "old") {
            for (side in listOf(-1f, 1f)) { rect.set(hx + side * r * 0.98f - r * 0.22f, hy - r * 0.35f, hx + side * r * 0.98f + r * 0.22f, hy + r * 0.2f); c.drawOval(rect, fill); line.strokeWidth = 6f; c.drawOval(rect, line) }
        } else {
            path.reset()
            rect.set(hx - r * 1.02f, hy - r * 1.06f, hx + r * 1.02f, hy + r * 0.98f)
            path.arcTo(rect, 192f, 156f)
            if (ch.female) { path.quadTo(hx + r * 0.1f * f, hy - r * 0.78f, hx - r * 0.3f * f, hy - r * 0.62f); path.quadTo(hx - r * 0.75f * f, hy - r * 0.55f, hx - r * 0.98f, hy - r * 0.2f) }
            else if (style == 1) path.quadTo(hx + r * 0.2f * f, hy - r * 0.35f, hx - r * 0.98f, hy - r * 0.2f)
            else if (style == 0) path.lineTo(hx - r * 0.98f, hy - r * 0.2f)
            else { path.lineTo(hx + r * 0.3f, hy - r * 0.55f); path.lineTo(hx - r * 0.1f, hy - r * 0.42f); path.lineTo(hx - r * 0.98f, hy - r * 0.2f) }
            path.close(); c.drawPath(path, fill); line.strokeWidth = 8f; c.drawPath(path, line)
            if (ch.female && ch.age != "kid") { fill.color = Color.rgb(235, 87, 87); c.drawCircle(hx + r * 0.62f * f, hy - r * 0.78f, r * 0.17f, fill); c.drawCircle(hx + r * 0.62f * f, hy - r * 0.78f, r * 0.17f, line) }
        }
        // Face (shifted a little towards the facing side for a 3/4 look).
        val fx = hx + 16f * f
        val eyeY = hy - r * 0.08f
        val eyeDx = r * 0.36f
        val wide = name == "shock" || name == "lean_back"
        val closedHappy = name == "laugh"
        val blink = blinking(k, t) && !wide
        for (side in listOf(-1f, 1f)) {
            val ex = fx + side * eyeDx
            when {
                closedHappy -> { // ^ ^ laughing eyes
                    line.color = INK; line.strokeWidth = 8f; path.reset()
                    path.moveTo(ex - 18f, eyeY + 6f); path.quadTo(ex, eyeY - 18f, ex + 18f, eyeY + 6f); c.drawPath(path, line)
                }
                name == "cry" || name == "sad" && blink -> { line.color = INK; line.strokeWidth = 7f; c.drawLine(ex - 16f, eyeY + 4f, ex + 16f, eyeY + 4f, line) }
                blink -> { line.color = INK; line.strokeWidth = 7f; c.drawLine(ex - 15f, eyeY, ex + 15f, eyeY, line) }
                wide -> {
                    fill.color = Color.WHITE; c.drawCircle(ex, eyeY, 26f, fill); line.color = INK; line.strokeWidth = 6f; c.drawCircle(ex, eyeY, 26f, line)
                    fill.color = INK; c.drawCircle(ex + 4f * f, eyeY, 9f, fill)
                }
                else -> {
                    fill.color = INK; rect.set(ex - 11f + 5f * f, eyeY - 16f, ex + 11f + 5f * f, eyeY + 16f); c.drawOval(rect, fill)
                    fill.color = Color.WHITE; c.drawCircle(ex - 2f + 5f * f, eyeY - 7f, 4f, fill)
                }
            }
            // Brows by feeling.
            val (lift, angle) = when (name) {
                "angry" -> -18f to 22f
                "sad", "cry" -> -24f to -18f
                "shock", "lean_back" -> -46f to 0f
                "think" -> (if (side == f) -40f else -26f) to (if (side == f) -10f else 6f)
                "proud" -> -36f to -6f
                "facepalm", "shrug" -> -34f to -12f
                else -> -32f to 0f
            }
            val inner = ex - side * 18f; val outer = ex + side * 18f
            line.color = INK; line.strokeWidth = 8f
            c.drawLine(inner, eyeY + lift + angle * 0.5f, outer, eyeY + lift - angle * 0.5f, line)
        }
        // Glasses for older characters.
        if (ch.age == "old") { line.strokeWidth = 5f; for (side in listOf(-1f, 1f)) c.drawCircle(fx + side * eyeDx, eyeY, 30f, line); c.drawLine(fx - eyeDx + 30f, eyeY, fx + eyeDx - 30f, eyeY, line) }
        // Cheeks.
        if (name == "laugh" || name == "angry" || name == "proud" || name == "smile") {
            fill.color = if (name == "angry") Color.argb(150, 235, 70, 70) else Color.argb(110, 255, 120, 140)
            for (side in listOf(-1f, 1f)) { rect.set(fx + side * r * 0.55f - 20f, hy + r * 0.2f - 11f, fx + side * r * 0.55f + 20f, hy + r * 0.2f + 11f); c.drawOval(rect, fill) }
        }
        mouth(c, fx, hy + r * 0.42f, name, if (talking) mouthOpen(i, t) else 0f, t)
    }

    private fun mouth(c: Canvas, mx: Float, my: Float, name: String, open: Float, t: Double) {
        line.color = INK; line.strokeWidth = 8f
        fun openMouth(w: Float, h: Float, tongue: Boolean = true) {
            path.reset(); rect.set(mx - w, my - h * 0.35f, mx + w, my + h); path.addOval(rect, Path.Direction.CW)
            fill.color = Color.rgb(90, 20, 30); c.drawPath(path, fill)
            if (tongue && h > 16f) { c.save(); c.clipPath(path); fill.color = Color.rgb(240, 110, 120); c.drawCircle(mx, my + h * 1.05f, w * 0.75f, fill); c.restore() }
            c.drawPath(path, line)
        }
        when {
            name == "laugh" -> { // a wide D-shaped laugh that shakes open and closed
                val h = 42f + 12f * abs(sin(t * 19)).toFloat()
                path.reset(); path.moveTo(mx - 48f, my - 8f); path.lineTo(mx + 48f, my - 8f); path.quadTo(mx + 46f, my + h, mx, my + h); path.quadTo(mx - 46f, my + h, mx - 48f, my - 8f); path.close()
                fill.color = Color.rgb(90, 20, 30); c.drawPath(path, fill)
                c.save(); c.clipPath(path); fill.color = Color.WHITE; c.drawRect(mx - 50f, my - 10f, mx + 50f, my + 4f, fill)
                fill.color = Color.rgb(240, 110, 120); c.drawCircle(mx, my + h + 14f, 34f, fill); c.restore()
                c.drawPath(path, line)
            }
            open > 0.05f -> {
                val h = 10f + 30f * open
                val w = when (name) { "shock" -> 22f; "angry" -> 34f; else -> 26f + 6f * open }
                if (name == "angry") { // shouting with teeth
                    openMouth(w, h, tongue = false)
                    c.save(); path.reset(); rect.set(mx - w, my - h * 0.35f, mx + w, my + h); path.addOval(rect, Path.Direction.CW); c.clipPath(path)
                    fill.color = Color.WHITE; c.drawRect(mx - w, my - h * 0.4f, mx + w, my + h * 0.12f, fill); c.restore()
                    c.drawPath(path, line)
                } else openMouth(w, h)
            }
            name == "shock" || name == "lean_back" -> openMouth(18f, 30f, tongue = false)
            name == "sad" || name == "cry" -> { path.reset(); path.moveTo(mx - 26f, my + 14f); path.quadTo(mx, my - 12f, mx + 26f, my + 14f); c.drawPath(path, line) }
            name == "angry" -> { c.drawLine(mx - 26f, my + 6f, mx + 26f, my + 2f, line) }
            name == "think" -> { path.reset(); path.moveTo(mx - 14f, my + 4f); path.quadTo(mx + 6f, my + 10f, mx + 22f, my - 2f); c.drawPath(path, line) }
            name == "facepalm" || name == "shrug" -> { path.reset(); path.moveTo(mx - 24f, my + 4f); path.quadTo(mx - 4f, my - 8f, mx + 24f, my + 8f); c.drawPath(path, line) }
            else -> { path.reset(); path.moveTo(mx - 28f, my); path.quadTo(mx, my + 24f, mx + 28f, my); c.drawPath(path, line) }
        }
    }

    /** Cartoon marks that sell the feeling: !, ?, sweat, anger vein, tears, sparkles, music notes. */
    private fun marks(c: Canvas, k: Int, x: Float, footY: Float, s: Float, f: Float, name: String, lt: Double, t: Double) {
        val headX = x + 16f * f * s; val headY = footY - 640f * s
        val pop = spring(lt - 0.08, 14.0).coerceIn(0f, 1.3f)
        if (pop <= 0.01f) return
        c.save()
        when (name) {
            "shock" -> { bigMark(c, "!", headX + 150f * s * f, headY - 140f * s, 120f * s * pop, Color.rgb(255, 214, 40), -12f * f); sweat(c, headX - 110f * s * f, headY - 40f * s, s, lt) }
            "lean_back" -> sweat(c, headX - 110f * s * f, headY - 40f * s, s, lt)
            "think" -> bigMark(c, "?", headX + 140f * s * f, headY - 150f * s + 8f * sin(t * 3).toFloat(), 110f * s * pop, Color.WHITE, 10f * f)
            "angry" -> vein(c, headX + 70f * s * f, headY - 80f * s, 34f * s * pop)
            "facepalm", "shrug" -> sweat(c, headX + 105f * s * f, headY - 60f * s, s, lt)
            "cry" -> tears(c, headX, headY, s, f, t, heavy = true)
            "sad" -> tears(c, headX, headY, s, f, t, heavy = false)
            "laugh" -> tears(c, headX, headY, s, f, t, heavy = false)
            "proud" -> for (j in 0 until 3) sparkle(c, headX + (j - 1) * 120f * s + 60f * f, headY - 170f * s - (j % 2) * 40f, 22f * s * pop * (0.7f + 0.3f * abs(sin(t * 5 + j)).toFloat()))
            "dance" -> for (j in 0 until 2) note(c, headX + (if (j == 0) -150f else 150f) * s, headY - 120f * s - ((t * 60 + j * 50) % 90).toFloat(), s)
        }
        c.restore()
    }

    private fun bigMark(c: Canvas, mark: String, x: Float, y: Float, size: Float, color: Int, rot: Float) {
        if (size < 2f) return
        c.save(); c.rotate(rot, x, y)
        text.textSize = size; text.style = Paint.Style.STROKE; text.strokeWidth = size * 0.16f; text.color = INK; c.drawText(mark, x, y + size * 0.35f, text)
        text.style = Paint.Style.FILL; text.color = color; c.drawText(mark, x, y + size * 0.35f, text)
        c.restore()
    }

    private fun sweat(c: Canvas, x: Float, y: Float, s: Float, lt: Double) {
        val dy = ((lt * 50) % 40).toFloat() * s
        path.reset(); val r = 16f * s
        path.moveTo(x, y + dy - r * 2.2f); path.quadTo(x + r * 1.3f, y + dy, x, y + dy + r); path.quadTo(x - r * 1.3f, y + dy, x, y + dy - r * 2.2f); path.close()
        fill.color = Color.rgb(120, 200, 255); c.drawPath(path, fill); line.color = INK; line.strokeWidth = 5f; c.drawPath(path, line)
    }

    private fun vein(c: Canvas, x: Float, y: Float, r: Float) {
        if (r < 2f) return
        line.color = Color.rgb(230, 40, 50); line.strokeWidth = r * 0.32f
        for (q in 0 until 4) {
            val a = q * PI / 2 + PI / 4
            val ax = x + (cos(a) * r * 0.25).toFloat(); val ay = y + (sin(a) * r * 0.25).toFloat()
            path.reset(); path.moveTo(ax + (cos(a) * r * 0.75).toFloat(), ay + (sin(a) * r * 0.75).toFloat())
            path.quadTo(ax, ay, ax + (cos(a + PI / 2) * r * 0.75).toFloat(), ay + (sin(a + PI / 2) * r * 0.75).toFloat())
            c.drawPath(path, line)
        }
    }

    private fun tears(c: Canvas, hx: Float, hy: Float, s: Float, f: Float, t: Double, heavy: Boolean) {
        fill.color = Color.argb(220, 110, 190, 255)
        for (side in listOf(-1f, 1f)) {
            val ex = hx + side * 40f * s
            if (heavy) { // streams running down
                rect.set(ex - 9f * s, hy, ex + 9f * s, hy + 120f * s); c.drawRoundRect(rect, 9f * s, 9f * s, fill)
            }
            val d = ((t * 1.8 + (if (side > 0) 0.5 else 0.0)) % 1.0).toFloat()
            c.drawCircle(ex + side * 30f * s * d, hy + 10f * s + d * 90f * s, 10f * s, fill)
        }
    }

    private fun sparkle(c: Canvas, x: Float, y: Float, r: Float) {
        path.reset(); path.moveTo(x, y - r); path.quadTo(x, y, x + r, y); path.quadTo(x, y, x, y + r); path.quadTo(x, y, x - r, y); path.quadTo(x, y, x, y - r); path.close()
        fill.color = Color.rgb(255, 220, 60); c.drawPath(path, fill); line.color = INK; line.strokeWidth = 4f; c.drawPath(path, line)
    }

    private fun note(c: Canvas, x: Float, y: Float, s: Float) {
        fill.color = INK; rect.set(x - 18f * s, y - 12f * s, x + 6f * s, y + 10f * s); c.drawOval(rect, fill)
        line.color = INK; line.strokeWidth = 6f * s; c.drawLine(x + 4f * s, y, x + 4f * s, y - 56f * s, line); c.drawLine(x + 4f * s, y - 56f * s, x + 26f * s, y - 40f * s, line)
    }

    /**
     * 3.34: what the comedy sound effect looks like: floating hearts on "aww", "..." on crickets or an awkward
     * silence, a burst of sparkles on "ding", confetti on applause, impact stars on a thud, a "?!" on a gasp.
     */
    private fun sfxMarks(c: Canvas, i: Int, lt: Double, dur: Double, t: Double) {
        val k = speaker(i); val s = scale(k); val hx = xs[k]; val hy = FLOOR - 640f * s
        val pop = spring(lt - 0.1, 12.0).coerceIn(0f, 1.25f)
        when (scenes[i].sfx) {
            "aww" -> for (j in 0 until 5) {
                val age = lt - j * 0.25; if (age < 0) continue
                val x = hx + ((j * 173) % 360 - 180).toFloat() * s + 20f * sin(age * 3 + j).toFloat()
                heart(c, x, hy - 140f * s - (age * 110).toFloat(), (26f + 8f * (j % 3)) * s * min(1f, (age * 3).toFloat()))
            }
            "crickets", "silence" -> for (j in 0 until 3) {
                val on = ((lt * 2.2).toInt() % 4) > j
                if (on) circle(c, hx - 70f * s + j * 70f * s, hy - 210f * s, 17f * s * pop, Color.WHITE, 5f)
            }
            "ding" -> for (j in 0 until 6) {
                val a = j * PI / 3 + 0.4
                val r = 170f * s * pop
                sparkle(c, hx + (cos(a) * r).toFloat(), hy - 120f * s + (sin(a) * r * 0.7).toFloat(), 26f * s * pop)
            }
            "applause" -> for (j in 0 until 28) {
                val x = ((j * 389) % 1080).toFloat()
                val y = (((lt * (260 + (j % 5) * 40)) + j * 211) % 1500).toFloat() + 150f
                fill.color = GOODS[j % GOODS.size]
                c.save(); c.rotate((t * 180 + j * 40).toFloat() % 360, x, y); rect.set(x - 12f, y - 7f, x + 12f, y + 7f); c.drawRect(rect, fill); c.restore()
            }
            "thud" -> if (lt > 0.15 && lt < 0.9) {
                val r = 120f * s * spring(lt - 0.15, 16.0).coerceIn(0f, 1.2f)
                line.color = INK; line.strokeWidth = 8f
                for (j in 0 until 8) { val a = j * PI / 4; c.drawLine(hx + (cos(a) * r * 0.5).toFloat(), FLOOR - 40f + (sin(a) * r * 0.25).toFloat(), hx + (cos(a) * r).toFloat(), FLOOR - 40f + (sin(a) * r * 0.5).toFloat(), line) }
            }
            "gasp" -> bigMark(c, "?!", hx + 150f * s, hy - 150f * s, 100f * s * pop, Color.rgb(255, 214, 40), -8f)
        }
    }

    private fun heart(c: Canvas, x: Float, y: Float, r: Float) {
        if (r < 2f) return
        path.reset()
        path.moveTo(x, y + r * 0.9f)
        path.cubicTo(x - r * 1.6f, y - r * 0.2f, x - r * 0.7f, y - r * 1.3f, x, y - r * 0.45f)
        path.cubicTo(x + r * 0.7f, y - r * 1.3f, x + r * 1.6f, y - r * 0.2f, x, y + r * 0.9f)
        path.close()
        fill.color = Color.rgb(255, 90, 120); c.drawPath(path, fill); line.color = INK; line.strokeWidth = 4f; c.drawPath(path, line)
    }

    /** 3.34: the mood of the moment over the whole frame: a red dramatic vignette on a sting, a soft blue one on a sad violin, a warm glow on "aww". */
    private fun moodLight(c: Canvas, sfx: String, lt: Double, dur: Double) {
        val color = when (sfx) { "sting" -> Color.rgb(120, 0, 0); "violin" -> Color.rgb(20, 40, 110); "aww" -> Color.rgb(255, 150, 170); else -> return }
        val k = (min(1.0, lt / 0.4) * min(1.0, (dur - lt) / 0.3).coerceAtLeast(0.0)).toFloat()
        val a = ((if (sfx == "aww") 70 else 150) * k).toInt()
        if (a <= 0) return
        fill.shader = android.graphics.RadialGradient(W / 2, H / 2, H * 0.62f, intArrayOf(Color.TRANSPARENT, Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))), floatArrayOf(0.45f, 1f), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, fill)
        fill.shader = null
    }

    /** "HA!" bubbles popping around everyone on the laughing ending. */
    private fun haPops(c: Canvas, lt: Double) {
        val words = listOf("HA!", "HA HA!", "HAHA", "HA!")
        for (j in 0 until 6) {
            val born = j * 0.32
            val age = lt - born
            if (age < 0) continue
            val k = spring(age, 15.0).coerceIn(0f, 1.25f)
            val x = 170f + ((j * 331) % 740).toFloat()
            val y = 520f + ((j * 197) % 360).toFloat() - (age * 30).toFloat()
            bigMark(c, words[j % words.size], x, y, 92f * k, if (j % 2 == 0) Color.rgb(255, 214, 40) else Color.WHITE, (if (j % 2 == 0) -10f else 8f))
        }
    }

    // ---------------------------------------------------------------- places

    /** Flat shape with the bold ink outline the whole look is drawn with. */
    private fun box(c: Canvas, l: Float, t: Float, r: Float, b: Float, color: Int, radius: Float = 0f, w: Float = 7f) {
        rect.set(l, t, r, b); fill.color = color
        if (radius > 0) c.drawRoundRect(rect, radius, radius, fill) else c.drawRect(rect, fill)
        line.color = INK; line.strokeWidth = w
        if (radius > 0) c.drawRoundRect(rect, radius, radius, line) else c.drawRect(rect, line)
    }

    private fun circle(c: Canvas, x: Float, y: Float, r: Float, color: Int, w: Float = 7f) {
        fill.color = color; c.drawCircle(x, y, r, fill); line.color = INK; line.strokeWidth = w; c.drawCircle(x, y, r, line)
    }

    private fun window(c: Canvas, l: Float, t: Float, r: Float, b: Float, night: Boolean = false, time: Double = 0.0) {
        box(c, l - 14f, t - 14f, r + 14f, b + 14f, Color.rgb(250, 250, 250), 6f)
        box(c, l, t, r, b, if (night) Color.rgb(40, 50, 110) else Color.rgb(140, 210, 255))
        c.save(); rect.set(l, t, r, b); c.clipRect(rect)
        if (night) circle(c, r - 60f, t + 70f, 34f, Color.rgb(255, 245, 190), 5f)
        else { val cx = l + ((time * 18) % (r - l + 200)).toFloat() - 100f; cloud(c, cx, t + (b - t) * 0.35f, 0.8f) }
        c.restore()
        line.color = INK; line.strokeWidth = 7f; c.drawLine((l + r) / 2, t, (l + r) / 2, b, line); c.drawLine(l, (t + b) / 2, r, (t + b) / 2, line)
    }

    private fun cloud(c: Canvas, x: Float, y: Float, k: Float) {
        fill.color = Color.WHITE
        c.drawCircle(x, y, 42f * k, fill); c.drawCircle(x + 46f * k, y + 8f * k, 34f * k, fill); c.drawCircle(x - 46f * k, y + 10f * k, 30f * k, fill)
        rect.set(x - 76f * k, y + 6f * k, x + 80f * k, y + 40f * k); c.drawRoundRect(rect, 20f * k, 20f * k, fill)
    }

    private fun background(c: Canvas, setting: String, t: Double) {
        val (wall, floor) = PLACE_COLORS[setting] ?: PLACE_COLORS.getValue("home")
        val outdoor = setting in setOf("street", "park", "car")
        if (outdoor) {
            fill.color = Color.rgb(135, 206, 250); c.drawRect(0f, 0f, W, FLOOR, fill)
            circle(c, 880f, 360f, 70f, Color.rgb(255, 214, 64), 6f)
            for (j in 0 until 3) cloud(c, ((t * (14 + j * 5) + j * 420) % (W + 300)).toFloat() - 150f, 300f + j * 140f, 1f + 0.2f * j)
        } else {
            fill.color = wall; c.drawRect(0f, 0f, W, FLOOR, fill)
            // Skirting board and a soft band low on the wall.
            fill.color = Color.argb(28, 0, 0, 0); c.drawRect(0f, FLOOR - 300f, W, FLOOR, fill)
        }
        fill.color = floor; c.drawRect(0f, FLOOR, W, H, fill)
        line.color = INK; line.strokeWidth = 8f; c.drawLine(0f, FLOOR, W, FLOOR, line)
        line.strokeWidth = 3f; line.color = Color.argb(60, 0, 0, 0)
        for (j in 1..5) c.drawLine(0f, FLOOR + j * 85f, W, FLOOR + j * 85f, line)
        when (setting) {
            "classroom" -> {
                box(c, 190f, 330f, 890f, 760f, Color.rgb(46, 110, 80), 6f, 10f)
                box(c, 170f, 760f, 910f, 790f, Color.rgb(150, 100, 60), 4f)
                line.color = Color.argb(200, 255, 255, 255); line.strokeWidth = 7f
                path.reset(); path.moveTo(270f, 460f); path.quadTo(330f, 400f, 380f, 470f); path.moveTo(430f, 440f); path.lineTo(520f, 440f); path.moveTo(475f, 400f); path.lineTo(475f, 480f)
                path.moveTo(270f, 600f); path.lineTo(640f, 600f); path.moveTo(270f, 660f); path.lineTo(540f, 660f); c.drawPath(path, line)
                circle(c, 960f, 300f, 54f, Color.WHITE); line.color = INK; line.strokeWidth = 6f
                c.drawLine(960f, 300f, 960f + (cos(t) * 32).toFloat(), 300f + (sin(t) * 32).toFloat(), line); c.drawLine(960f, 300f, 960f, 268f, line)
                box(c, 60f, 1160f, 360f, 1200f, Color.rgb(176, 120, 70), 6f); box(c, 80f, 1200f, 110f, FLOOR, Color.rgb(140, 90, 50)); box(c, 310f, 1200f, 340f, FLOOR, Color.rgb(140, 90, 50))
            }
            "school" -> {
                for (j in 0 until 6) { box(c, 30f + j * 175f, 520f, 190f + j * 175f, FLOOR - 40f, Color.rgb(80, 130, 210), 6f); line.color = INK; line.strokeWidth = 5f
                    for (v in 0 until 3) c.drawLine(70f + j * 175f, 580f + v * 22f, 150f + j * 175f, 580f + v * 22f, line)
                    circle(c, 165f + j * 175f, 900f, 9f, Color.rgb(200, 200, 210), 4f) }
            }
            "store" -> {
                for (row in 0 until 3) {
                    val y = 480f + row * 230f
                    box(c, 40f, y + 150f, 1040f, y + 172f, Color.rgb(170, 120, 70), 4f)
                    for (j in 0 until 9) box(c, 70f + j * 108f, y + 40f + (j % 2) * 20f, 150f + j * 108f, y + 150f, GOODS[(j + row) % GOODS.size], 8f, 6f)
                }
                box(c, 620f, 1180f, 1060f, FLOOR, Color.rgb(200, 90, 70), 8f); box(c, 860f, 1080f, 1010f, 1180f, Color.rgb(60, 60, 70), 8f)
            }
            "office" -> {
                window(c, 120f, 380f, 520f, 800f, time = t)
                fill.color = Color.rgb(120, 140, 170); for (j in 0 until 4) c.drawRect(150f + j * 90f, 650f - (j % 3) * 70f, 210f + j * 90f, 800f, fill)
                box(c, 600f, 1180f, 1040f, 1220f, Color.rgb(150, 105, 70), 6f); box(c, 720f, 1000f, 920f, 1150f, Color.rgb(40, 40, 50), 10f); box(c, 805f, 1150f, 835f, 1180f, Color.rgb(40, 40, 50))
                box(c, 60f, 1220f, 160f, FLOOR, Color.rgb(200, 120, 80), 10f); circle(c, 110f, 1150f, 70f, Color.rgb(70, 170, 90))
            }
            "home", "party" -> {
                window(c, 380f, 360f, 700f, 760f, time = t)
                box(c, 330f, 330f, 380f, 820f, Color.rgb(220, 90, 90), 10f); box(c, 700f, 330f, 750f, 820f, Color.rgb(220, 90, 90), 10f)
                box(c, 80f, 450f, 260f, 610f, Color.rgb(255, 230, 160), 4f, 10f)
                box(c, 120f, 1150f, 960f, 1360f, Color.rgb(90, 140, 200), 40f); box(c, 90f, 1210f, 180f, FLOOR - 20f, Color.rgb(70, 115, 175), 30f); box(c, 900f, 1210f, 990f, FLOOR - 20f, Color.rgb(70, 115, 175), 30f)
                if (setting == "party") {
                    val cols = listOf(Color.rgb(255, 90, 120), Color.rgb(255, 214, 40), Color.rgb(80, 180, 255), Color.rgb(120, 220, 120))
                    for (j in 0 until 5) { val bx = 110f + j * 210f; val by = 260f + (j % 2) * 60f + 10f * sin(t * 2 + j).toFloat()
                        line.color = INK; line.strokeWidth = 3f; c.drawLine(bx, by + 70f, bx + 10f, by + 260f, line); fill.color = cols[j % 4]
                        rect.set(bx - 55f, by - 70f, bx + 55f, by + 70f); c.drawOval(rect, fill); line.strokeWidth = 6f; c.drawOval(rect, line) }
                    for (j in 0 until 12) { path.reset(); val px = j * 95f; path.moveTo(px, 150f); path.lineTo(px + 95f, 150f); path.lineTo(px + 47f, 230f); path.close(); fill.color = cols[j % 4]; c.drawPath(path, fill); line.strokeWidth = 4f; c.drawPath(path, line) }
                }
            }
            "street", "car" -> {
                for (j in 0 until 4) {
                    val bx = j * 280f - 20f; val top = 520f + (j % 3) * 110f
                    box(c, bx, top, bx + 250f, FLOOR, BUILDINGS[j % BUILDINGS.size], 0f)
                    for (r in 0 until 4) for (q in 0 until 2) box(c, bx + 40f + q * 100f, top + 60f + r * 150f, bx + 110f + q * 100f, top + 150f + r * 150f, Color.rgb(255, 240, 170), 4f, 5f)
                }
                fill.color = Color.rgb(80, 80, 90); c.drawRect(0f, FLOOR + 200f, W, H, fill)
                line.color = Color.WHITE; line.strokeWidth = 14f; for (j in 0 until 6) c.drawLine(j * 220f, FLOOR + 330f, j * 220f + 120f, FLOOR + 330f, line)
                if (setting == "car") { box(c, 640f, 1240f, 1060f, 1400f, Color.rgb(230, 70, 60), 50f); box(c, 700f, 1160f, 960f, 1260f, Color.rgb(170, 220, 255), 30f); circle(c, 730f, 1410f, 48f, INK); circle(c, 980f, 1410f, 48f, INK) }
                box(c, 960f, 600f, 985f, FLOOR, Color.rgb(70, 70, 80)); circle(c, 972f, 590f, 34f, Color.rgb(255, 240, 160))
            }
            "doctor", "hospital" -> {
                box(c, 120f, 360f, 360f, 700f, Color.WHITE, 8f)
                text.style = Paint.Style.FILL; text.color = INK
                for ((r, s) in listOf("E", "F P", "T O Z", "L P E D").withIndex()) { text.textSize = 70f - r * 13f; c.drawText(s, 240f, 450f + r * 70f, text) }
                box(c, 700f, 380f, 900f, 580f, Color.WHITE, 12f); fill.color = Color.rgb(230, 60, 60); c.drawRect(780f, 410f, 820f, 550f, fill); c.drawRect(730f, 460f, 870f, 500f, fill)
                box(c, 560f, 1180f, 1060f, 1260f, Color.WHITE, 20f); box(c, 590f, 1260f, 620f, FLOOR, Color.rgb(170, 170, 180)); box(c, 1000f, 1260f, 1030f, FLOOR, Color.rgb(170, 170, 180))
                if (setting == "hospital") { box(c, 80f, 800f, 95f, FLOOR, Color.rgb(180, 180, 190)); box(c, 40f, 760f, 140f, 900f, Color.rgb(200, 235, 255), 20f) }
            }
            "court" -> {
                fill.color = Color.rgb(150, 100, 60); for (j in 0 until 7) c.drawRect(j * 160f, 300f, j * 160f + 20f, FLOOR, fill)
                circle(c, 540f, 470f, 120f, Color.rgb(240, 200, 90), 8f); circle(c, 540f, 470f, 70f, Color.rgb(250, 230, 150), 6f)
                box(c, 260f, 760f, 820f, 1040f, Color.rgb(120, 75, 40), 8f, 8f); box(c, 230f, 740f, 850f, 780f, Color.rgb(150, 95, 55), 6f)
                box(c, 920f, 380f, 935f, FLOOR, Color.rgb(200, 170, 70)); box(c, 935f, 390f, 1060f, 480f, Color.rgb(70, 110, 200)); fill.color = Color.rgb(230, 70, 60); c.drawRect(935f, 480f, 1060f, 560f, fill)
                line.color = INK; line.strokeWidth = 7f; c.drawRect(935f, 390f, 1060f, 560f, line)
            }
            "plane" -> {
                for (j in 0 until 3) { val wx = 140f + j * 320f; rect.set(wx, 420f, wx + 170f, 680f); fill.color = Color.rgb(240, 240, 245); c.drawRoundRect(rect.apply { inset(-18f, -18f) }, 100f, 100f, fill)
                    rect.set(wx, 420f, wx + 170f, 680f); fill.color = Color.rgb(140, 210, 255); c.drawRoundRect(rect, 85f, 85f, fill); line.color = INK; line.strokeWidth = 7f; c.drawRoundRect(rect, 85f, 85f, line)
                    c.save(); c.clipRect(rect); cloud(c, wx + ((t * 120 + j * 60) % 300).toFloat() - 60f, 540f, 0.7f); c.restore() }
                for (j in 0 until 4) { box(c, 20f + j * 270f, 980f, 210f + j * 270f, FLOOR - 70f, Color.rgb(60, 90, 160), 30f); box(c, 20f + j * 270f, FLOOR - 120f, 250f + j * 270f, FLOOR - 40f, Color.rgb(50, 75, 140), 20f) }
            }
            "park" -> {
                for (j in 0 until 3) { val tx = 120f + j * 420f; box(c, tx - 26f, 900f, tx + 26f, FLOOR, Color.rgb(130, 85, 50)); circle(c, tx, 820f, 170f, Color.rgb(80, 175, 90)); circle(c, tx - 90f, 900f, 100f, Color.rgb(90, 185, 95)) }
                fill.color = Color.rgb(110, 200, 100); c.drawRect(0f, FLOOR, W, H, fill); line.color = INK; line.strokeWidth = 8f; c.drawLine(0f, FLOOR, W, FLOOR, line)
                box(c, 560f, 1250f, 1040f, 1290f, Color.rgb(190, 120, 70), 8f); box(c, 560f, 1180f, 1040f, 1220f, Color.rgb(190, 120, 70), 8f); box(c, 600f, 1290f, 625f, FLOOR, INK); box(c, 975f, 1290f, 1000f, FLOOR, INK)
            }
            "restaurant", "kitchen" -> {
                if (setting == "kitchen") {
                    for (j in 0 until 4) box(c, 60f + j * 240f, 360f, 280f + j * 240f, 640f, Color.rgb(250, 240, 220), 8f)
                    box(c, 40f, 1120f, 1040f, 1180f, Color.rgb(200, 200, 205), 6f); box(c, 40f, 1180f, 1040f, FLOOR, Color.rgb(230, 220, 200), 0f)
                    box(c, 860f, 760f, 1040f, 1120f, Color.rgb(240, 240, 245), 12f); line.color = INK; line.strokeWidth = 6f; c.drawLine(880f, 920f, 1020f, 920f, line)
                } else {
                    for (j in 0 until 3) { line.color = INK; line.strokeWidth = 5f; c.drawLine(200f + j * 340f, 0f, 200f + j * 340f, 360f, line); path.reset(); path.moveTo(130f + j * 340f, 440f); path.lineTo(270f + j * 340f, 440f); path.lineTo(230f + j * 340f, 360f); path.lineTo(170f + j * 340f, 360f); path.close()
                        fill.color = Color.rgb(255, 200, 70); c.drawPath(path, fill); c.drawPath(path, line) }
                    box(c, 100f, 560f, 340f, 820f, Color.rgb(60, 40, 30), 8f); line.color = Color.WHITE; line.strokeWidth = 5f; for (v in 0 until 4) c.drawLine(140f, 610f + v * 50f, 300f, 610f + v * 50f, line)
                    box(c, 560f, 1200f, 1040f, 1250f, Color.WHITE, 10f); box(c, 785f, 1250f, 815f, FLOOR, INK)
                    circle(c, 700f, 1180f, 36f, Color.WHITE, 5f)
                }
            }
            "gym" -> {
                box(c, 80f, 380f, 1000f, 860f, Color.rgb(200, 230, 245), 10f)
                box(c, 120f, 1300f, 600f, 1320f, Color.rgb(90, 90, 100)); for (j in 0 until 4) { circle(c, 170f + j * 120f, 1270f, 30f, INK, 4f); box(c, 150f + j * 120f, 1255f, 190f + j * 120f, 1285f, Color.rgb(90, 90, 100), 6f) }
                box(c, 760f, 1100f, 790f, FLOOR, Color.rgb(90, 90, 100)); box(c, 660f, 1080f, 890f, 1110f, Color.rgb(150, 150, 160), 10f); circle(c, 660f, 1095f, 50f, INK); circle(c, 890f, 1095f, 50f, INK)
            }
            "bedroom" -> {
                window(c, 120f, 380f, 420f, 720f, night = true)
                box(c, 560f, 420f, 820f, 700f, Color.rgb(255, 140, 120), 6f, 8f)
                box(c, 500f, 1120f, 1060f, 1320f, Color.rgb(120, 170, 230), 30f); box(c, 520f, 1080f, 700f, 1160f, Color.WHITE, 30f); box(c, 1010f, 980f, 1060f, FLOOR, Color.rgb(150, 100, 60), 10f)
            }
            "police" -> {
                // A height chart: the line-up wall.
                fill.color = Color.rgb(220, 225, 230); c.drawRect(0f, 0f, W, FLOOR, fill)
                line.color = INK; text.color = INK; text.style = Paint.Style.FILL; text.textSize = 34f
                for (j in 0 until 9) { val y = FLOOR - j * 140f; line.strokeWidth = if (j % 2 == 0) 6f else 3f; c.drawLine(0f, y, W, y, line); if (j > 0) c.drawText("${3 + j / 2}'${(j % 2) * 6}\"", 60f, y + 40f, text) }
                circle(c, 900f, 300f, 80f, Color.rgb(240, 200, 80), 7f)
            }
            "jail" -> {
                // Grey brick cell; the bars are drawn in front of the cast (jailBars).
                line.color = Color.argb(70, 0, 0, 0); line.strokeWidth = 4f
                for (r in 0 until 18) { val y = 80f * r; c.drawLine(0f, y, W, y, line); for (q in 0 until 8) { val x = q * 160f + (r % 2) * 80f; c.drawLine(x, y, x, y + 80f, line) } }
                box(c, 700f, 360f, 920f, 560f, Color.rgb(140, 200, 255), 4f)
                fill.color = Color.rgb(90, 90, 100); for (j in 0 until 4) { rect.set(720f + j * 55f, 360f, 736f + j * 55f, 560f); c.drawRect(rect, fill) }
                box(c, 620f, 1240f, 1060f, 1290f, Color.rgb(150, 110, 70), 6f); box(c, 650f, 1290f, 680f, FLOOR, INK); box(c, 1000f, 1290f, 1030f, FLOOR, INK)
            }
            "wedding" -> {
                // Shaadi: a flower arch (mandap), marigold strings and fairy lights.
                val marigold = Color.rgb(255, 160, 30)
                for (j in 0 until 9) { val x = 60f + j * 120f; for (q in 0 until 7) { fill.color = if (q % 2 == 0) marigold else Color.rgb(255, 210, 60); c.drawCircle(x, 120f + q * 46f, 22f, fill) } }
                box(c, 250f, 520f, 300f, FLOOR, Color.rgb(200, 40, 60), 8f); box(c, 780f, 520f, 830f, FLOOR, Color.rgb(200, 40, 60), 8f)
                path.reset(); path.moveTo(250f, 540f); path.quadTo(540f, 260f, 830f, 540f); line.color = Color.rgb(200, 40, 60); line.strokeWidth = 40f; c.drawPath(path, line)
                line.color = INK; line.strokeWidth = 6f
                for (j in 0 until 14) { val x = 40f + j * 75f; val on = ((t * 4).toInt() + j) % 3 != 0
                    circle(c, x, 470f + 20f * sin(j * 0.9).toFloat(), 12f, if (on) Color.rgb(255, 240, 120) else Color.rgb(200, 180, 90), 3f) }
            }
            else -> window(c, 380f, 380f, 700f, 780f, time = t)
        }
    }

    /** The cell bars in front of the left side (whoever stands there is behind bars). */
    private fun jailBars(c: Canvas) {
        for (j in 0 until 8) {
            val x = 40f + j * 66f
            box(c, x, 0f, x + 18f, FLOOR + 30f, Color.rgb(120, 125, 135), 9f, 5f)
        }
        box(c, 20f, 360f, 560f, 390f, Color.rgb(120, 125, 135), 8f, 5f)
        box(c, 20f, 1000f, 560f, 1030f, Color.rgb(120, 125, 135), 8f, 5f)
    }

    companion object {
        const val W = 1080f
        const val H = 1920f
        /** Where the characters stand. The captions sit below, on the floor (≈ y 1690). */
        const val FLOOR = 1460f
        /** The twist's impact frame (3 frames at 30 fps). */
        const val IMPACT = 0.11
        /** Line width of a stick figure's body and limbs. */
        const val STICK_W = 15f

        /** 3.33: the comedy sound effects of a skit, timed to its lines (the same for every dubbed language). */
        data class Sounds(
            val whooshes: List<Double>, val boings: List<Double>, val scratches: List<Double>, val wahs: List<Double>,
            val laughs: List<Double>, val pops: List<Double>, val hits: List<Double>,
            /** 3.34: the writer's comedy effects by name (AudioMix.Plan.fx) and the music's silent beats. */
            val fx: Map<String, List<Double>> = emptyMap(), val silences: List<Pair<Double, Double>> = emptyList(),
        )

        /**
         * Which sound goes where: a whoosh only on the time jump (not on every line), a record scratch and a hit on the
         * twist, a boing on a shock, a sad "wah wah" after a facepalm or tears, a pop when a ? or sparkle appears, and
         * an audience laughing on the laughing ending. [spans] are each line's (start, end) in seconds.
         */
        fun sounds(scenes: List<Scene>, spans: List<Pair<Double, Double>>): Sounds {
            val tw = twistOf(scenes)
            val wh = ArrayList<Double>(); val bo = ArrayList<Double>(); val sc = ArrayList<Double>(); val wa = ArrayList<Double>()
            val la = ArrayList<Double>(); val po = ArrayList<Double>(); val hi = ArrayList<Double>()
            val fx = HashMap<String, MutableList<Double>>(); val quiet = ArrayList<Pair<Double, Double>>()
            for ((i, s) in scenes.withIndex()) {
                val (start, end) = spans.getOrNull(i) ?: continue
                // The comedy beat: the music drops out just before the punchline and comes back after it.
                if (i == tw && i > 0) quiet += (start - 0.35) to end
                when {
                    s.sfx.isNotBlank() -> {
                        val at = when (s.sfx) {
                            "rimshot" -> end - 0.05
                            "crickets" -> end
                            "aww", "applause" -> maxOf(start + 0.3, end - 1.0)
                            "wah" -> maxOf(start + 0.2, end - 1.3)
                            "slide" -> start + 0.1
                            "thud" -> start + 0.15
                            "sting", "violin", "scratch", "laugh" -> start
                            else -> start + 0.05
                        }
                        when (s.sfx) {
                            "silence" -> quiet += start to end
                            "crickets" -> { quiet += end to end + 1.8; fx.getOrPut("crickets") { ArrayList() } += at }
                            else -> fx.getOrPut(s.sfx) { ArrayList() } += at
                        }
                        if (i == tw) { sc += start; hi += start + 0.12 }
                    }
                    s.type == "laugh" -> la += start
                    i == tw -> { sc += start; hi += start + 0.12 }
                    s.pose == "shock" -> bo += start + 0.05
                    s.pose in setOf("facepalm", "cry", "sad") -> wa += maxOf(start + 0.2, end - 1.3)
                    s.pose in setOf("think", "proud") -> po += start + 0.1
                }
                if (s.cut && i > 0) wh += start
            }
            return Sounds(listOf(0.0) + wh, bo, sc, wa, la, po, hi, fx, quiet)
        }

        /** The twist line of a skit (see [twist]), for the sound effects too. */
        fun twistOf(scenes: List<Scene>): Int {
            if (scenes.isEmpty()) return 0
            val last = scenes.indexOfLast { it.type != "laugh" }.coerceAtLeast(0)
            val from = (scenes.size * 0.4).toInt()
            val reaction = (maxOf(1, from)..last).firstOrNull { i -> scenes[i].pose in REACTIONS && scenes[i].speaker != scenes[i - 1].speaker }
            return (reaction?.minus(1)) ?: (last * 0.7).toInt().coerceAtLeast(0)
        }
        val INK = Color.rgb(30, 30, 38)
        val SKIN = Color.WHITE
        val REACTIONS = setOf("shock", "angry", "facepalm", "cry")
        val PANTS = listOf(Color.rgb(40, 52, 90), Color.rgb(60, 60, 70), Color.rgb(100, 70, 45), Color.rgb(30, 30, 36))
        val HAIR = listOf(Color.rgb(45, 32, 24), Color.rgb(25, 25, 30), Color.rgb(170, 110, 50), Color.rgb(230, 190, 90), Color.rgb(150, 60, 40))
        val GOODS = listOf(Color.rgb(235, 87, 87), Color.rgb(242, 201, 76), Color.rgb(39, 174, 96), Color.rgb(47, 128, 237), Color.rgb(155, 81, 224), Color.rgb(242, 153, 74))
        val BUILDINGS = listOf(Color.rgb(230, 150, 120), Color.rgb(160, 180, 220), Color.rgb(240, 210, 140), Color.rgb(170, 210, 170))

        val POSES: Map<String, Pose> = mapOf(
            "idle" to Pose(8f, 4f, 8f, 4f),
            "listen" to Pose(8f, 10f, 8f, 6f, lean = 2f, tilt = 5f),
            "smile" to Pose(10f, 8f, 10f, 8f, lean = -2f, tilt = -3f),
            "lean_back" to Pose(40f, 50f, 40f, 50f, lean = -10f, tilt = -6f, lift = 18f),
            "talk" to Pose(42f, 62f, 8f, 4f, lean = 3f),
            "shock" to Pose(150f, 20f, 150f, 20f, lean = -7f, tilt = -6f, lift = 46f),
            "laugh" to Pose(25f, -125f, 25f, -125f, lean = -9f, tilt = -14f),
            "angry" to Pose(70f, 85f, 25f, -60f, lean = 9f, tilt = 6f),
            "sad" to Pose(2f, 0f, 2f, 0f, lean = 6f, tilt = 16f, sh = -8f),
            "proud" to Pose(40f, -110f, 40f, -110f, lean = -6f, tilt = -8f),
            "point" to Pose(92f, 0f, 8f, 4f, lean = 5f),
            "dance" to Pose(150f, 20f, 60f, 30f),
            "think" to Pose(40f, -185f, 15f, -100f, tilt = -6f),
            "facepalm" to Pose(30f, -190f, 6f, 4f, lean = 6f, tilt = 14f),
            "shrug" to Pose(18f, 95f, 18f, 95f, tilt = 8f, sh = 16f),
            "cry" to Pose(30f, -185f, 30f, -185f, lean = 8f, tilt = 10f),
        )

        /** Wall and floor colours of each place. */
        val PLACE_COLORS: Map<String, Pair<Int, Int>> = mapOf(
            "classroom" to (Color.rgb(250, 236, 200) to Color.rgb(196, 150, 105)),
            "school" to (Color.rgb(240, 240, 228) to Color.rgb(200, 190, 175)),
            "store" to (Color.rgb(236, 246, 250) to Color.rgb(215, 215, 220)),
            "office" to (Color.rgb(226, 236, 246) to Color.rgb(150, 160, 175)),
            "home" to (Color.rgb(255, 232, 205) to Color.rgb(185, 135, 95)),
            "party" to (Color.rgb(255, 225, 235) to Color.rgb(185, 135, 95)),
            "street" to (Color.rgb(135, 206, 250) to Color.rgb(205, 205, 210)),
            "car" to (Color.rgb(135, 206, 250) to Color.rgb(205, 205, 210)),
            "doctor" to (Color.rgb(215, 240, 245) to Color.rgb(220, 225, 230)),
            "hospital" to (Color.rgb(215, 240, 245) to Color.rgb(220, 225, 230)),
            "court" to (Color.rgb(205, 160, 115) to Color.rgb(140, 95, 60)),
            "plane" to (Color.rgb(232, 232, 238) to Color.rgb(120, 125, 150)),
            "park" to (Color.rgb(135, 206, 250) to Color.rgb(110, 200, 100)),
            "restaurant" to (Color.rgb(250, 220, 180) to Color.rgb(160, 90, 70)),
            "kitchen" to (Color.rgb(215, 245, 230) to Color.rgb(230, 225, 215)),
            "gym" to (Color.rgb(230, 235, 240) to Color.rgb(120, 120, 130)),
            "bedroom" to (Color.rgb(225, 215, 245) to Color.rgb(175, 130, 95)),
            "police" to (Color.rgb(220, 225, 230) to Color.rgb(150, 155, 165)),
            "jail" to (Color.rgb(170, 172, 180) to Color.rgb(120, 122, 130)),
            "wedding" to (Color.rgb(255, 214, 200) to Color.rgb(170, 60, 70)),
        )
    }
}
