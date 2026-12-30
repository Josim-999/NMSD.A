package com.videostudio.app.render

import com.videostudio.app.ai.Bangla
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 3.33 (owner: "when you speak about a data center, show the data center inside and how it works"): inside-view 3D
 * explainers in the format of the biggest 3D explainer shorts (Zack D. Films-style, studied shot by shot):
 * - a plain bright sky-blue studio background, so nothing distracts from the object;
 * - the OUTSIDE of the thing first, with a fast push-in;
 * - then the camera "goes through" it: the shell fades and lifts away (cutaway / x-ray / exploded view);
 * - the mechanism working inside, with colour-coded flows (blue = cool / in / normal, red-amber = hot / out / changed),
 *   glowing particles, and a red force ripple with a small shake on the key moment;
 * - short infographic call-outs naming the parts, one after another as the line is spoken;
 * - a slow macro push towards the part that matters.
 * Everything is drawn with the normal Canvas: shaded boxes, tubes and balls with perspective and depth sorting.
 */
open class Explainer3D {
    // ---------------- A tiny 3D toolkit ----------------
    protected class Prim(val type: Int, val pts: FloatArray, val depth: Float, val color: Int, val alpha: Int, val r: Float = 0f)

    protected val prims = ArrayList<Prim>(1024)
    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    protected val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textSize = 30f }
    protected val path = Path()
    /** 3.58: the Bengali letters when the video is in Bangla: labels are then shown in Bangla. */
    protected var bangla: Typeface? = null
    open fun speakBangla(face: Typeface) { bangla = face; text.typeface = face }
    protected fun tr(s: String): String = if (bangla != null) Bangla.label(s) else s

    protected var ox = 0f; protected var oy = 0f; protected var k0 = 1f
    protected var cyw = 1f; protected var syw = 0f; protected var cp = 1f; protected var sp = 0f
    protected val lx = -0.42f; protected val ly = 0.82f; protected val lz = -0.39f
    protected val D = 9f

    /** Projects a world point (y up, ground at 0) to the screen: x, y, depth, scale. */
    protected fun p(x: Float, y: Float, z: Float): FloatArray {
        val x1 = x * cyw - z * syw; val z1 = x * syw + z * cyw
        val y2 = y * cp + z1 * sp; val z2 = -y * sp + z1 * cp
        val k = k0 * D / (z2 + D).coerceAtLeast(0.5f)
        return floatArrayOf(ox + x1 * k, oy - y2 * k, z2, k)
    }

    protected fun shade(col: Int, nx: Float, ny: Float, nz: Float): Int {
        val d = (nx * lx + ny * ly + nz * lz).coerceAtLeast(0f)
        val s = 0.62f + 0.42f * d
        return Color.rgb((Color.red(col) * s).toInt().coerceIn(0, 255), (Color.green(col) * s).toInt().coerceIn(0, 255), (Color.blue(col) * s).toInt().coerceIn(0, 255))
    }

    /** True when a face with this world normal faces the camera. */
    protected fun facing(nx: Float, ny: Float, nz: Float): Boolean {
        val z1 = nx * syw + nz * cyw
        return -ny * sp + z1 * cp < 0.02f
    }

    protected fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, col: Int, alpha: Int) {
        prims += Prim(0, floatArrayOf(a[0], a[1], b[0], b[1], c[0], c[1], d[0], d[1]), (a[2] + b[2] + c[2] + d[2]) / 4, col, alpha)
    }

    /** A box standing on y0, centred on (x, z). */
    protected fun box(x: Float, y0: Float, z: Float, w: Float, h: Float, d: Float, col: Int, alpha: Int = 255) {
        if (alpha <= 2) return
        val x0 = x - w / 2; val x1 = x + w / 2; val z0 = z - d / 2; val z1 = z + d / 2; val y1 = y0 + h
        val v = arrayOf(p(x0, y0, z0), p(x1, y0, z0), p(x1, y1, z0), p(x0, y1, z0), p(x0, y0, z1), p(x1, y0, z1), p(x1, y1, z1), p(x0, y1, z1))
        if (facing(0f, 1f, 0f)) quad(v[3], v[2], v[6], v[7], shade(col, 0f, 1f, 0f), alpha)
        if (facing(0f, -1f, 0f)) quad(v[0], v[1], v[5], v[4], shade(col, 0f, -1f, 0f), alpha)
        if (facing(0f, 0f, -1f)) quad(v[0], v[1], v[2], v[3], shade(col, 0f, 0f, -1f), alpha)
        if (facing(0f, 0f, 1f)) quad(v[4], v[5], v[6], v[7], shade(col, 0f, 0f, 1f), alpha)
        if (facing(-1f, 0f, 0f)) quad(v[0], v[4], v[7], v[3], shade(col, -1f, 0f, 0f), alpha)
        if (facing(1f, 0f, 0f)) quad(v[1], v[5], v[6], v[2], shade(col, 1f, 0f, 0f), alpha)
    }

    /** A tube from a to b (a cylinder with caps), radius r. */
    protected fun tube(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r: Float, col: Int, alpha: Int = 255, n: Int = 14, r2: Float = r) {
        if (alpha <= 2) return
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        val ux = dx / len; val uy = dy / len; val uz = dz / len
        // two directions perpendicular to the axis
        var px = -uz; var py = 0f; var pz = ux
        if (abs(uy) > 0.9f) { px = 1f; py = 0f; pz = 0f }
        val pl = sqrt(px * px + py * py + pz * pz); px /= pl; py /= pl; pz /= pl
        val qx = uy * pz - uz * py; val qy = uz * px - ux * pz; val qz = ux * py - uy * px
        val ra = ArrayList<FloatArray>(n); val rb = ArrayList<FloatArray>(n); val nrm = ArrayList<FloatArray>(n)
        for (i in 0 until n) {
            val a = 2 * PI.toFloat() * i / n
            val cx = cos(a); val sx = sin(a)
            val nx = px * cx + qx * sx; val ny = py * cx + qy * sx; val nz = pz * cx + qz * sx
            nrm += floatArrayOf(nx, ny, nz)
            ra += p(ax + nx * r, ay + ny * r, az + nz * r); rb += p(bx + nx * r2, by + ny * r2, bz + nz * r2)
        }
        for (i in 0 until n) {
            val j = (i + 1) % n
            val nx = (nrm[i][0] + nrm[j][0]) / 2; val ny = (nrm[i][1] + nrm[j][1]) / 2; val nz = (nrm[i][2] + nrm[j][2]) / 2
            if (facing(nx, ny, nz)) quad(ra[i], ra[j], rb[j], rb[i], shade(col, nx, ny, nz), alpha)
        }
        for ((ring, sgn) in listOf(ra to -1f, rb to 1f)) if (facing(ux * sgn, uy * sgn, uz * sgn)) {
            val pts = FloatArray(n * 2); var dep = 0f
            for (i in 0 until n) { pts[i * 2] = ring[i][0]; pts[i * 2 + 1] = ring[i][1]; dep += ring[i][2] }
            prims += Prim(0, pts, dep / n, shade(col, ux * sgn, uy * sgn, uz * sgn), alpha)
        }
    }

    /** A shaded ball (organic shapes: cells, organs, atoms, people's heads). */
    protected fun ball(x: Float, y: Float, z: Float, r: Float, col: Int, alpha: Int = 255) {
        if (alpha <= 2) return
        val q = p(x, y, z); prims += Prim(1, floatArrayOf(q[0], q[1]), q[2], col, alpha, r * q[3])
    }

    /** A glowing dot (flow particle, LED, light pulse). */
    protected fun dot(x: Float, y: Float, z: Float, r: Float, col: Int, alpha: Int = 255) {
        val q = p(x, y, z); prims += Prim(2, floatArrayOf(q[0], q[1]), q[2] - 0.01f, col, alpha, r * q[3])
    }

    protected fun line(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, w: Float, col: Int, alpha: Int = 255) {
        val a = p(ax, ay, az); val b = p(bx, by, bz)
        prims += Prim(3, floatArrayOf(a[0], a[1], b[0], b[1]), (a[2] + b[2]) / 2, col, alpha, w * (a[3] + b[3]) / 2)
    }

    /** Particles flowing along a 3D polyline [pts] (x,y,z triples): the colour-coded flow of the explainers. */
    protected fun flow(pts: FloatArray, t: Float, col: Int, n: Int = 7, speed: Float = 0.35f, r: Float = 0.06f, alpha: Int = 255, trail: Boolean = true) {
        val seg = pts.size / 3 - 1
        if (seg < 1 || alpha <= 2) return
        val lens = FloatArray(seg); var total = 0f
        for (i in 0 until seg) {
            val dx = pts[i * 3 + 3] - pts[i * 3]; val dy = pts[i * 3 + 4] - pts[i * 3 + 1]; val dz = pts[i * 3 + 5] - pts[i * 3 + 2]
            lens[i] = sqrt(dx * dx + dy * dy + dz * dz); total += lens[i]
        }
        if (trail) for (i in 0 until seg) line(pts[i * 3], pts[i * 3 + 1], pts[i * 3 + 2], pts[i * 3 + 3], pts[i * 3 + 4], pts[i * 3 + 5], r * 0.9f, col, alpha / 5)
        for (k in 0 until n) {
            var d = (((t * speed + k.toFloat() / n) % 1f + 1f) % 1f) * total
            var i = 0
            while (i < seg - 1 && d > lens[i]) { d -= lens[i]; i++ }
            val f = (d / lens[i].coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
            dot(pts[i * 3] + (pts[i * 3 + 3] - pts[i * 3]) * f, pts[i * 3 + 1] + (pts[i * 3 + 4] - pts[i * 3 + 1]) * f,
                pts[i * 3 + 2] + (pts[i * 3 + 5] - pts[i * 3 + 2]) * f, r, col, alpha)
        }
    }

    protected fun flush(c: Canvas) {
        prims.sortByDescending { it.depth }
        for (q in prims) when (q.type) {
            0 -> {
                path.reset(); path.moveTo(q.pts[0], q.pts[1])
                var i = 2; while (i < q.pts.size) { path.lineTo(q.pts[i], q.pts[i + 1]); i += 2 }
                path.close()
                fill.shader = null; fill.color = q.color; fill.alpha = q.alpha; c.drawPath(path, fill)
                stroke.color = Color.argb((q.alpha * 0.35f).toInt(), 0, 0, 0); stroke.strokeWidth = 1.4f; c.drawPath(path, stroke)
            }
            1 -> {
                val x = q.pts[0]; val y = q.pts[1]; val r = q.r.coerceAtLeast(0.5f)
                fill.shader = RadialGradient(x - r * 0.35f, y - r * 0.4f, r * 1.35f,
                    intArrayOf(lighten(q.color, 0.55f), q.color, darken(q.color, 0.55f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                fill.alpha = q.alpha; c.drawCircle(x, y, r, fill); fill.shader = null
            }
            2 -> {
                val x = q.pts[0]; val y = q.pts[1]; val r = q.r.coerceAtLeast(0.5f)
                fill.shader = RadialGradient(x, y, r * 2.6f, withA(q.color, q.alpha / 2), 0, Shader.TileMode.CLAMP); c.drawCircle(x, y, r * 2.6f, fill)
                fill.shader = null; fill.color = lighten(q.color, 0.6f); fill.alpha = q.alpha; c.drawCircle(x, y, r, fill)
            }
            3 -> {
                stroke.color = q.color; stroke.alpha = q.alpha; stroke.strokeWidth = q.r.coerceAtLeast(1f)
                c.drawLine(q.pts[0], q.pts[1], q.pts[2], q.pts[3], stroke)
            }
        }
        prims.clear()
        fill.alpha = 255; stroke.alpha = 255
    }

    // ---------------- Infographic call-outs, ripple, shadow ----------------
    protected class Callout(val x: Float, val y: Float, val z: Float, val text: String, val col: Int, val at: Float, val side: Int, val dy: Float)
    protected val callouts = ArrayList<Callout>()

    protected fun callout(x: Float, y: Float, z: Float, text: String, col: Int, at: Float, side: Int, dy: Float = -70f) { callouts += Callout(x, y, z, text, col, at, side, dy) }

    protected fun drawCallouts(c: Canvas, t: Float, show: Boolean) {
        val edge = if (bangla != null) 190f else 40f // the closest camera (1.32x, plus the punch-in) must not cut a Bangla label at the edge
        val placed = ArrayList<RectF>() // Bangla labels sit closer to the middle: one never covers another
        if (show) for (o in callouts) {
            val f = ((t - o.at) / 0.28f).coerceIn(0f, 1f)
            if (f <= 0f) continue
            val e = 1 - (1 - f).pow(3)
            val a = p(o.x, o.y, o.z)
            text.textSize = 30f
            val tw = text.measureText(tr(o.text))
            val bx = (a[0] + o.side * 150f).coerceIn(edge + (if (o.side < 0) tw + 46f else 0f), 1080f - edge - (if (o.side > 0) tw + 46f else 0f))
            var by = (a[1] + o.dy).coerceIn(1000f, 1660f)
            if (bangla != null) {
                val l = if (o.side < 0) bx - tw - 46f else bx
                repeat(4) { placed.firstOrNull { it.left < l + tw + 46f && it.right > l && kotlin.math.abs(it.centerY() - by) < 60f }?.let { by = it.centerY() + 62f } }
                placed += RectF(l, by - 26f, l + tw + 46f, by + 26f)
            }
            // leader line with a dot on the part
            stroke.color = Color.WHITE; stroke.alpha = (230 * e).toInt(); stroke.strokeWidth = 4f
            c.drawLine(a[0], a[1], a[0] + (bx - a[0]) * e, a[1] + (by - a[1]) * e, stroke)
            fill.shader = null; fill.color = o.col; fill.alpha = (255 * e).toInt(); c.drawCircle(a[0], a[1], 9f, fill)
            fill.color = Color.WHITE; c.drawCircle(a[0], a[1], 4f, fill)
            if (f < 0.5f) continue
            val pe = ((f - 0.5f) / 0.5f)
            val left = if (o.side < 0) bx - tw - 46f else bx
            val r = RectF(left, by - 26f, left + tw + 46f, by + 26f)
            c.save(); c.scale(0.7f + 0.3f * pe, 0.7f + 0.3f * pe, bx, by)
            fill.color = Color.argb((90 * pe).toInt(), 0, 0, 0); c.drawRoundRect(RectF(r.left + 3, r.top + 6, r.right + 3, r.bottom + 6), 26f, 26f, fill)
            fill.color = Color.WHITE; fill.alpha = (240 * pe).toInt(); c.drawRoundRect(r, 26f, 26f, fill)
            fill.color = o.col; fill.alpha = (255 * pe).toInt(); c.drawCircle(r.left + 22f, by, 8f, fill)
            text.color = Color.rgb(15, 23, 42); text.alpha = (255 * pe).toInt(); text.textAlign = Paint.Align.LEFT
            c.drawText(tr(o.text), r.left + 36f, by + 11f, text)
            c.restore()
        }
        callouts.clear()
        fill.alpha = 255; stroke.alpha = 255; text.alpha = 255
    }

    /** The red force ripple on the key moment (spreading rings on the ground plane). */
    protected fun ripple(c: Canvas, x: Float, y: Float, z: Float, t: Float, at: Float, col: Int = Color.rgb(235, 40, 40)) {
        val f = (t - at) / 0.9f
        if (f !in 0f..1f) return
        for (k in 0..2) {
            val g = (f - k * 0.18f); if (g !in 0f..1f) continue
            val r = 0.25f + 1.4f * g
            val n = 36
            path.reset()
            for (i in 0..n) { val a = 2 * PI.toFloat() * i / n; val q = p(x + r * cos(a), y, z + r * sin(a)); if (i == 0) path.moveTo(q[0], q[1]) else path.lineTo(q[0], q[1]) }
            stroke.color = col; stroke.alpha = (220 * (1 - g)).toInt(); stroke.strokeWidth = 10f * (1 - g) + 2f
            c.drawPath(path, stroke)
        }
        stroke.alpha = 255
    }

    protected fun groundShadow(c: Canvas, w: Float, d: Float, alpha: Int = 70) {
        val q = p(0f, 0f, 0f)
        fill.shader = RadialGradient(q[0], q[1], w * q[3], Color.argb(alpha, 10, 30, 60), 0, Shader.TileMode.CLAMP)
        c.save(); c.scale(1f, (d / w).coerceIn(0.2f, 1f) * 0.55f, q[0], q[1]); c.drawCircle(q[0], q[1], w * q[3], fill); c.restore(); fill.shader = null
    }

    // ---------------- The studio sky ----------------
    /**
     * The plain studio background behind an inside view, drawn under everything. [variant] keeps every scene's look
     * different (StageLooks): sky blue (the classic), white studio, sunrise, mint; space and underwater for the
     * subjects that live there.
     */
    fun sky(c: Canvas, r: RectF, variant: Int, lt: Double) {
        val (top, bottom) = SKIES[variant.coerceIn(0, SKIES.lastIndex)]
        fill.shader = LinearGradient(0f, r.top, 0f, r.bottom, top, bottom, Shader.TileMode.CLAMP); c.drawRect(r, fill)
        // soft key light from the upper left, like a studio sun
        fill.shader = RadialGradient(r.left + r.width() * 0.25f, r.top + 80f, r.width() * 0.75f, Color.argb(70, 255, 255, 255), 0, Shader.TileMode.CLAMP); c.drawRect(r, fill)
        fill.shader = null
        val t = lt.toFloat()
        when (variant) {
            SPACE -> for (i in 0 until 70) {
                val x = r.left + ((i * 157) % 1080); val y = r.top + ((i * 263) % r.height().toInt())
                fill.color = Color.WHITE; fill.alpha = (110 + 120 * abs(sin(t * 1.3f + i))).toInt(); c.drawCircle(x, y, 1.5f + (i % 3), fill)
            }
            UNDERWATER -> {
                for (i in 0 until 5) {
                    val x = r.left + 120f + i * 220f + 40f * sin(t * 0.5f + i)
                    fill.shader = LinearGradient(x, r.top, x + 140f, r.bottom, Color.argb(60, 200, 240, 255), 0, Shader.TileMode.CLAMP)
                    path.reset(); path.moveTo(x, r.top); path.lineTo(x + 70f, r.top); path.lineTo(x + 260f, r.bottom); path.lineTo(x + 120f, r.bottom); path.close(); c.drawPath(path, fill)
                }
                fill.shader = null
                for (i in 0 until 16) { val x = r.left + (i * 71 % 1080); val y = r.bottom - ((t * 90 + i * 113) % r.height()); fill.color = Color.argb(120, 220, 245, 255); c.drawCircle(x, y, 4f + i % 4, fill) }
            }
        }
        fill.alpha = 255
    }

    // ---------------- The explainers ----------------
    /**
     * Draws inside view [kind] (see [NAMES]) [lt] seconds into the scene, centred at (cx, cy), [size] pixels per world
     * unit. [labels]: show the English call-outs (off for videos in other languages).
     */
    fun draw(c: Canvas, kind: Int, lt: Double, cx: Float, cy: Float, size: Float, a1: Int, a2: Int, labels: Boolean = true) {
        val t = lt.toFloat()
        // Camera: a fast push-in, a slow drift, a macro push towards the mechanism later on.
        val push = 1 - (1 - (t / 0.7f).coerceIn(0f, 1f)).pow(3)
        val macro = ((t - 2.2f) / 2.5f).coerceIn(0f, 1f)
        val yaw = YAW[kind % YAW.size] + 0.09f * sin(t * 0.45f) + 0.035f * t
        val pitch = PITCH[kind % PITCH.size]
        cyw = cos(yaw); syw = sin(yaw); cp = cos(pitch); sp = sin(pitch)
        k0 = size * ZOOM[kind % ZOOM.size] * (0.78f + 0.22f * push) * (1f + 0.16f * macro)
        val shake = run { val e = EVENT[kind % EVENT.size]; val g = t - e; if (g in 0f..0.35f) 7f * sin(g * 70f) * (1 - g / 0.35f) else 0f }
        ox = cx + shake; oy = cy + size * 0.95f
        // The cutaway: 0 = outside, 1 = fully opened up.
        val open = ((t - 0.85f) / 0.6f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        groundShadow(c, 2.8f, 2.0f)
        when (kind) {
            0 -> dataCenter(c, t, open)
            1 -> chip(c, t, open, a1)
            2 -> heart(c, t, open)
            3 -> brain(c, t, open)
            4 -> battery(c, t, open)
            5 -> electricCar(c, t, open)
            6 -> phone(c, t, open)
            7 -> lungs(c, t, open)
            8 -> seaCable(c, t, open)
            9 -> rocket(c, t, open)
            10 -> virus(c, t, open)
            11 -> solar(c, t, open)
            12 -> aiModel(c, t, open, a1, a2)
            13 -> bank(c, t, open)
            14 -> earth(c, t, open)
            else -> kidney(c, t, open)
        }
        drawCallouts(c, t, labels)
    }

    protected val BLUE = Color.rgb(64, 170, 255)
    protected val RED = Color.rgb(240, 60, 50)
    protected val AMBER = Color.rgb(255, 170, 40)
    protected val GOLD = Color.rgb(255, 200, 60)
    protected val GREEN = Color.rgb(60, 220, 120)

    protected fun dataCenter(c: Canvas, t: Float, open: Float) {
        val shell = (255 * (1 - open)).toInt()
        box(0f, 0f, 0f, 4.6f, 0.14f, 2.9f, Color.rgb(120, 130, 145)) // raised floor
        // racks: two rows facing the cold aisle in the middle
        for (row in listOf(-1f, 1f)) for (i in 0 until 5) {
            val x = -1.7f + i * 0.85f
            box(x, 0.14f, row * 0.62f, 0.66f, 1.3f, 0.52f, Color.rgb(32, 38, 52))
            for (j in 0 until 6) {
                val on = sin(t * 9f + i * 1.7f + j * 2.3f + row) > -0.2f
                dot(x - 0.2f + (j % 2) * 0.4f, 0.35f + (j / 2) * 0.38f, row * 0.62f - row * 0.27f, 0.025f, if (on) (if (j % 3 == 0) BLUE else GREEN) else Color.rgb(40, 60, 50))
            }
        }
        box(2.35f, 0.14f, 0f, 0.5f, 1.5f, 1.7f, Color.rgb(230, 236, 242)) // cooling unit
        val fan = t * 9f
        for (b in 0 until 4) { val a = fan + b * PI.toFloat() / 2; line(2.08f, 0.9f, 0f, 2.08f, 0.9f + 0.28f * sin(a), 0.28f * cos(a), 0.05f, Color.rgb(80, 90, 105)) }
        line(-2.1f, 1.62f, 0f, 2.1f, 1.62f, 0f, 0.05f, Color.rgb(250, 210, 60)) // fibre tray
        flow(floatArrayOf(-2.1f, 1.62f, 0f, 2.1f, 1.62f, 0f), t, Color.rgb(255, 240, 150), 8, 0.6f, 0.03f, trail = false)
        if (open > 0.3f) {
            val a = (255 * open).toInt()
            for (x in listOf(-1.7f, -0.85f, 0f, 0.85f)) for (row in listOf(-1f, 1f)) {
                // cold air up through the floor tiles into the rack fronts; hot air out of the backs to the ceiling and back to the cooler
                flow(floatArrayOf(x, 0.16f, 0f, x, 0.8f, row * 0.1f, x, 0.8f, row * 0.5f), t, Color.rgb(90, 200, 255), 6, 0.5f, 0.075f, a)
                flow(floatArrayOf(x, 0.8f, row * 0.95f, x, 1.5f, row * 1.15f, 2.05f, 1.5f, row * 0.6f), t + 0.3f, RED, 3, 0.45f, 0.05f, a)
            }
        }
        // the building around it, lifting away
        if (shell > 2) {
            val lift = open * 2.2f
            box(0f, 0f + 0f, -1.48f, 4.8f, 1.9f, 0.08f, Color.rgb(205, 212, 222), shell)
            box(0f, 0f, 1.48f, 4.8f, 1.9f, 0.08f, Color.rgb(205, 212, 222), shell)
            box(-2.4f, 0f, 0f, 0.08f, 1.9f, 3f, Color.rgb(196, 204, 214), shell)
            box(2.62f, 0f, 0f, 0.08f, 1.9f, 3f, Color.rgb(196, 204, 214), shell)
            box(0f, 1.9f + lift, 0f, 5.1f, 0.16f, 3.1f, Color.rgb(150, 160, 175), shell)
            for (u in 0 until 3) box(-1.4f + u * 1.4f, 2.06f + lift, 0f, 0.7f, 0.3f, 0.7f, Color.rgb(225, 230, 236), shell)
        }
        flush(c)
        callout(0f, 2.1f, 0f, "DATA CENTER", BLUE, 0.15f, -1)
        if (open > 0.5f) {
            callout(-1.7f, 1.2f, -0.62f, "SERVER RACKS", GREEN, 1.6f, -1, -40f)
            callout(-0.85f, 0.4f, 0f, "COLD AIR IN", BLUE, 2.1f, 1, 90f)
            callout(0.85f, 1.5f, 1.1f, "HOT AIR OUT", RED, 2.6f, 1, -60f)
            callout(2.35f, 0.5f, 0f, "COOLING", Color.rgb(120, 200, 255), 3.1f, 1, 150f)
        }
    }

    protected fun chip(c: Canvas, t: Float, open: Float, a1: Int) {
        box(0f, 0f, 0f, 2.7f, 0.22f, 2.7f, Color.rgb(30, 110, 70)) // board
        for (i in 0 until 10) for (s in listOf(-1f, 1f)) {
            box(-1.1f + i * 0.245f, 0.22f, s * 1.08f, 0.09f, 0.05f, 0.26f, Color.rgb(205, 205, 210))
            box(s * 1.08f, 0.22f, -1.1f + i * 0.245f, 0.26f, 0.05f, 0.09f, Color.rgb(205, 205, 210))
        }
        box(0f, 0.22f, 0f, 1.9f, 0.12f, 1.9f, Color.rgb(28, 30, 38)) // package
        // the silicon die: a grid of transistors switching on and off
        box(0f, 0.34f, 0f, 1.4f, 0.06f, 1.4f, Color.rgb(70, 60, 120))
        val n = 7
        for (i in 0 until n) for (j in 0 until n) {
            val on = sin(t * 5f - i * 0.8f - j * 0.55f) > 0.35f
            box(-0.6f + i * 0.2f, 0.4f, -0.6f + j * 0.2f, 0.12f, if (on) 0.12f else 0.04f, 0.12f, if (on) Color.rgb(80, 230, 255) else Color.rgb(120, 100, 190))
        }
        for (r in 0 until n - 1) flow(floatArrayOf(-0.7f, 0.43f, -0.5f + r * 0.2f, 0.7f, 0.43f, -0.5f + r * 0.2f), t + r * 0.13f, GOLD, 3, 0.7f, 0.025f, (255 * open).toInt())
        val lid = (255 * (1 - open)).toInt()
        box(0f, 0.34f + open * 1.6f, 0f, 1.75f, 0.16f, 1.75f, Color.rgb(190, 195, 205), lid) // metal lid lifting off
        flush(c)
        callout(0.9f, 0.4f + (1 - open) * 0.1f, 0.9f, "CHIP", a1, 0.15f, 1)
        if (open > 0.5f) {
            callout(-0.6f, 0.4f, 0.6f, "SILICON DIE", Color.rgb(150, 120, 255), 1.6f, -1, 60f)
            callout(0.2f, 0.52f, -0.4f, "TRANSISTORS", Color.rgb(80, 230, 255), 2.1f, 1, -90f)
            callout(-0.5f, 0.45f, -0.3f, "SWITCH ON / OFF", GOLD, 2.7f, -1, -110f)
        }
    }

    protected fun heart(c: Canvas, t: Float, open: Float) {
        val beat = max(0f, sin(t * 2 * PI.toFloat() * 1.15f)).pow(4)
        val sq = 1f - 0.08f * beat
        val y0 = 1.25f
        // vessels
        tube(-0.35f, y0 + 0.5f, 0f, -0.45f, y0 + 1.5f, 0f, 0.16f, Color.rgb(70, 110, 220))
        tube(0.15f, y0 + 0.55f, 0f, 0.25f, y0 + 1.35f, 0f, 0.2f, Color.rgb(220, 60, 60))
        tube(0.25f, y0 + 1.35f, 0f, 0.85f, y0 + 1.25f, 0f, 0.18f, Color.rgb(220, 60, 60))
        if (open > 0.3f) {
            val a = (255 * open).toInt()
            // four chambers: oxygen-poor blue on the right side of the body, oxygen-rich red on the left
            ball(-0.42f, y0 + 0.28f, -0.05f, 0.38f * sq, Color.rgb(80, 120, 230), a)
            ball(-0.3f, y0 - 0.35f, -0.05f, 0.5f * sq, Color.rgb(60, 95, 210), a)
            ball(0.42f, y0 + 0.3f, -0.05f, 0.36f * sq, Color.rgb(235, 80, 80), a)
            ball(0.28f, y0 - 0.38f, -0.05f, 0.56f * sq, Color.rgb(215, 45, 50), a)
            flow(floatArrayOf(-0.45f, y0 + 1.5f, 0.05f, -0.42f, y0 + 0.3f, 0.05f, -0.3f, y0 - 0.4f, 0.05f, -0.1f, y0 + 0.1f, 0.05f, -0.1f, y0 + 0.9f, 0.05f), t, BLUE, 7, 0.5f, 0.055f, a)
            flow(floatArrayOf(1f, y0 + 0.6f, 0.05f, 0.42f, y0 + 0.3f, 0.05f, 0.3f, y0 - 0.45f, 0.05f, 0.2f, y0 + 0.6f, 0.05f, 0.25f, y0 + 1.35f, 0.05f, 0.85f, y0 + 1.25f, 0.05f), t, RED, 8, 0.5f, 0.055f, a)
        }
        // the heart muscle, turning see-through
        val m = (255 * (1 - 0.72f * open)).toInt()
        ball(-0.3f, y0 + 0.15f, 0.1f, 0.72f * sq, Color.rgb(200, 50, 60), m)
        ball(0.3f, y0 + 0.1f, 0.12f, 0.78f * sq, Color.rgb(210, 55, 65), m)
        ball(0.05f, y0 - 0.55f, 0.15f, 0.55f * sq, Color.rgb(190, 45, 55), m)
        flush(c)
        val e = ((t * 1.15f) % 1f); if (e < 0.9f && t > 1.4f) ripple(c, 0f, 0.02f, 0f, (t * 1.15f) % 1f, 0f)
        callout(0.5f, y0 + 0.6f, 0f, "HEART", RED, 0.15f, 1)
        if (open > 0.5f) {
            callout(-0.42f, y0 + 0.3f, 0f, "OXYGEN-POOR BLOOD", BLUE, 1.6f, -1, -120f)
            callout(0.42f, y0 + 0.3f, 0f, "OXYGEN-RICH BLOOD", RED, 2.1f, 1, -140f)
            callout(0.28f, y0 - 0.4f, 0f, "PUMPS TO THE BODY", Color.rgb(255, 120, 120), 2.7f, 1, 150f)
        }
    }

    protected fun brain(c: Canvas, t: Float, open: Float) {
        val y0 = 1.3f
        val nodes = arrayOf(floatArrayOf(-0.9f, 0.1f, 0f), floatArrayOf(-0.5f, 0.55f, 0.2f), floatArrayOf(-0.1f, 0.75f, -0.1f), floatArrayOf(0.35f, 0.6f, 0.25f),
            floatArrayOf(0.8f, 0.25f, 0f), floatArrayOf(0.55f, -0.2f, -0.2f), floatArrayOf(0.05f, -0.1f, 0.3f), floatArrayOf(-0.45f, -0.3f, -0.15f),
            floatArrayOf(-0.2f, 0.3f, -0.35f), floatArrayOf(0.3f, 0.15f, -0.4f), floatArrayOf(-0.7f, 0.4f, -0.3f), floatArrayOf(0.1f, 0.45f, 0.45f))
        val links = intArrayOf(0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 0, 1, 8, 8, 9, 9, 4, 2, 8, 6, 9, 10, 1, 10, 8, 11, 3, 11, 6, 7, 8)
        if (open > 0.3f) {
            val a = (255 * open).toInt()
            for (l in links.indices step 2) {
                val p0 = nodes[links[l]]; val p1 = nodes[links[l + 1]]
                line(p0[0], y0 + p0[1], p0[2], p1[0], y0 + p1[1], p1[2], 0.025f, Color.rgb(255, 200, 230), a / 2)
                flow(floatArrayOf(p0[0], y0 + p0[1], p0[2], p1[0], y0 + p1[1], p1[2]), t + l * 0.37f, Color.rgb(255, 245, 140), 1, 0.9f, 0.05f, a, trail = false)
            }
            for ((i, nd) in nodes.withIndex()) {
                val fire = max(0f, sin(t * 4f - i * 0.9f)).pow(6)
                ball(nd[0], y0 + nd[1], nd[2], 0.08f + 0.05f * fire, if (fire > 0.4f) Color.rgb(255, 240, 160) else Color.rgb(250, 120, 190), a)
            }
        }
        val m = (255 * (1 - 0.75f * open)).toInt()
        val lobes = arrayOf(floatArrayOf(-0.6f, 0.15f, 0f, 0.62f), floatArrayOf(-0.1f, 0.45f, 0f, 0.66f), floatArrayOf(0.45f, 0.3f, 0f, 0.62f),
            floatArrayOf(0.2f, -0.2f, 0.05f, 0.5f), floatArrayOf(-0.35f, -0.2f, 0.05f, 0.5f), floatArrayOf(0.75f, -0.3f, -0.1f, 0.32f))
        for (lb in lobes) ball(lb[0], y0 + lb[1], lb[2] + 0.1f, lb[3], Color.rgb(240, 150, 175), m)
        tube(0.3f, y0 - 0.55f, 0f, 0.25f, y0 - 1.25f, 0f, 0.12f, Color.rgb(225, 140, 160), m)
        flush(c)
        if (t > 2.3f) ripple(c, 0f, 0.02f, 0f, t, 2.3f, Color.rgb(255, 120, 200))
        callout(-0.1f, y0 + 1.0f, 0f, "BRAIN", Color.rgb(240, 120, 170), 0.15f, -1)
        if (open > 0.5f) {
            callout(-0.5f, y0 + 0.55f, 0.2f, "NEURONS", Color.rgb(250, 120, 190), 1.6f, -1, -60f)
            callout(0.35f, y0 + 0.6f, 0.25f, "ELECTRIC SIGNALS", GOLD, 2.1f, 1, -100f)
            callout(0.55f, y0 - 0.2f, -0.2f, "CONNECTIONS", Color.rgb(255, 200, 230), 2.7f, 1, 120f)
        }
    }

    protected fun battery(c: Canvas, t: Float, open: Float) {
        val charging = sin(t * 0.9f) > -0.6f
        // inside: anode | separator | cathode, with lithium ions crossing
        val a = (255 * open).toInt()
        if (open > 0.2f) {
            box(-0.75f, 0.1f, 0f, 0.7f, 2.0f, 1.0f, Color.rgb(55, 58, 66), a) // graphite anode
            box(0f, 0.1f, 0f, 0.08f, 2.0f, 1.05f, Color.rgb(240, 240, 245), a / 2) // separator
            box(0.75f, 0.1f, 0f, 0.7f, 2.0f, 1.0f, Color.rgb(70, 90, 200), a) // cathode
            for (i in 0 until 10) {
                val y = 0.3f + (i % 5) * 0.38f; val z = -0.3f + (i / 5) * 0.6f
                val ph = ((t * 0.55f + i * 0.13f) % 1f)
                val x = if (charging) 0.75f - 1.5f * ph else -0.75f + 1.5f * ph
                dot(x, y, z - 0.52f, 0.06f, GOLD, a)
            }
            // electrons go round the outside wire
            flow(floatArrayOf(-0.75f, 2.1f, 0f, -0.75f, 2.6f, 0f, 0.75f, 2.6f, 0f, 0.75f, 2.1f, 0f).let { if (charging) it else it.reversedTriples() }, t, Color.rgb(120, 220, 255), 6, 0.5f, 0.05f, a)
        }
        // the cell's metal can, fading away
        val s = (255 * (1 - open)).toInt()
        tube(0f, 0.1f, 0f, 0f, 2.15f, 0f, 0.82f, Color.rgb(70, 160, 110), s, 24)
        tube(0f, 2.15f, 0f, 0f, 2.3f, 0f, 0.3f, Color.rgb(200, 205, 212), s, 16)
        flush(c)
        callout(0.6f, 1.6f, -0.6f, "BATTERY CELL", GREEN, 0.15f, 1)
        if (open > 0.5f) {
            callout(-0.75f, 1.2f, -0.5f, "ANODE", Color.rgb(140, 140, 150), 1.6f, -1)
            callout(0.75f, 1.2f, -0.5f, "CATHODE", Color.rgb(90, 120, 255), 2.0f, 1)
            callout(0f, 0.7f, -0.55f, "LITHIUM IONS MOVE", GOLD, 2.5f, 1, 130f)
        }
    }

    protected fun FloatArray.reversedTriples(): FloatArray { val n = size / 3; return FloatArray(size) { i -> this[(n - 1 - i / 3) * 3 + i % 3] } }

    protected fun electricCar(c: Canvas, t: Float, open: Float) {
        val body = Color.rgb(255, 122, 26)
        val xr = (255 * (1 - 0.7f * open)).toInt()
        val spin = t * 6f
        for (wx in listOf(-1.25f, 1.25f)) for (wz in listOf(-0.8f, 0.8f)) {
            tube(wx, 0.4f, wz - 0.12f, wx, 0.4f, wz + 0.12f, 0.4f, Color.rgb(30, 30, 34), 255, 18)
            for (s in 0 until 3) { val a = spin + s * 2.1f; line(wx, 0.4f, wz + wz.sign() * 0.13f, wx + 0.3f * cos(a), 0.4f + 0.3f * sin(a), wz + wz.sign() * 0.13f, 0.04f, Color.rgb(180, 180, 190)) }
        }
        // what is inside: the battery pack in the floor, the motor on the rear axle, energy flowing between them
        if (open > 0.2f) {
            val a = (255 * open).toInt()
            for (i in 0 until 6) for (j in 0 until 3) {
                val lit = sin(t * 3f - i * 0.6f) > 0f
                box(-0.9f + i * 0.34f, 0.32f, -0.5f + j * 0.5f, 0.28f, 0.16f, 0.4f, if (lit) GREEN else Color.rgb(40, 140, 90), a)
            }
            tube(1.25f, 0.4f, -0.45f, 1.25f, 0.4f, 0.45f, 0.24f, Color.rgb(190, 195, 205), a, 16)
            flow(floatArrayOf(0.9f, 0.5f, 0f, 1.25f, 0.62f, 0f, 1.25f, 0.62f, 0.3f), t, GOLD, 5, 0.8f, 0.05f, a)
            flow(floatArrayOf(-0.9f, 0.5f, 0f, 0.9f, 0.5f, 0f), t, GOLD, 6, 0.6f, 0.05f, a)
        }
        box(0f, 0.3f, 0f, 3.6f, 0.55f, 1.7f, body, xr)
        box(-0.15f, 0.85f, 0f, 2.0f, 0.62f, 1.5f, Color.rgb(255, 150, 70), xr)
        box(-0.15f, 0.9f, 0f, 2.05f, 0.5f, 1.52f, Color.rgb(120, 190, 230), (xr * 0.6f).toInt())
        flush(c)
        if (t > 2.4f) ripple(c, 1.25f, 0.02f, 0.9f, t, 2.4f, GOLD)
        callout(-1.2f, 1.2f, 0f, "ELECTRIC CAR", body, 0.15f, -1)
        if (open > 0.5f) {
            callout(-0.4f, 0.48f, -0.5f, "BATTERY PACK", GREEN, 1.6f, -1, 120f)
            callout(1.25f, 0.6f, -0.45f, "MOTOR", Color.rgb(200, 205, 215), 2.1f, 1, -110f)
            callout(0.3f, 0.5f, 0f, "ENERGY TO THE WHEELS", GOLD, 2.7f, 1, 150f)
        }
    }

    protected fun Float.sign() = if (this < 0f) -1f else 1f

    protected fun phone(c: Canvas, t: Float, open: Float) {
        // exploded view: the layers rise apart one by one
        val gap = 0.38f * open
        val layers = listOf(
            Triple(Color.rgb(40, 42, 48), "BACK", 0.08f), Triple(Color.rgb(90, 200, 120), "BATTERY", 0.12f),
            Triple(Color.rgb(30, 120, 70), "LOGIC BOARD", 0.06f), Triple(Color.rgb(200, 205, 212), "FRAME", 0.1f),
            Triple(Color.rgb(20, 24, 40), "DISPLAY", 0.05f), Triple(Color.rgb(170, 220, 255), "GLASS", 0.04f))
        var y = 0.3f
        for ((i, l) in layers.withIndex()) {
            val alpha = if (i == layers.lastIndex) 150 else 255
            when (i) {
                1 -> box(0f, y, -0.2f, 0.95f, l.third, 1.5f, l.first, alpha)
                2 -> { box(0f, y, 0.75f, 1.05f, l.third, 0.7f, l.first, alpha); for (k in 0 until 4) box(-0.3f + (k % 2) * 0.55f, y + l.third, 0.6f + (k / 2) * 0.3f, 0.22f, 0.05f, 0.18f, Color.rgb(30, 30, 36)) }
                3 -> { box(0f, y, -1.2f, 1.3f, l.third, 0.08f, l.first); box(0f, y, 1.2f, 1.3f, l.third, 0.08f, l.first); box(-0.62f, y, 0f, 0.08f, l.third, 2.4f, l.first); box(0.62f, y, 0f, 0.08f, l.third, 2.4f, l.first) }
                4 -> { box(0f, y, 0f, 1.25f, l.third, 2.4f, l.first, alpha); if (open > 0.6f) flow(floatArrayOf(-0.5f, y + 0.06f, -1f, 0.5f, y + 0.06f, 1f), t, BLUE, 6, 0.5f, 0.04f) }
                else -> box(0f, y, 0f, 1.3f, l.third, 2.5f, l.first, alpha)
            }
            y += l.third + gap
        }
        flush(c)
        callout(0.65f, 0.6f, 1.2f, "SMARTPHONE", BLUE, 0.15f, 1)
        if (open > 0.5f) {
            var yy = 0.3f
            val at = floatArrayOf(0f, 1.6f, 2.0f, 0f, 2.4f, 2.8f)
            for ((i, l) in layers.withIndex()) {
                if (at[i] > 0f) callout(if (i % 2 == 0) -0.6f else 0.6f, yy, 0f, l.second, if (i == 1) GREEN else if (i == 2) Color.rgb(60, 200, 120) else BLUE, at[i], if (i % 2 == 0) -1 else 1, -20f)
                yy += l.third + gap
            }
        }
    }

    protected fun lungs(c: Canvas, t: Float, open: Float) {
        val br = sin(t * 1.7f)
        val sc = 1f + 0.1f * br
        val y0 = 1.15f
        tube(0f, y0 + 0.6f, 0f, 0f, y0 + 1.5f, 0f, 0.12f, Color.rgb(230, 190, 190))
        if (open > 0.3f) {
            val a = (255 * open).toInt()
            for (s in listOf(-1f, 1f)) {
                line(0f, y0 + 0.6f, 0f, s * 0.5f, y0 + 0.2f, 0f, 0.05f, Color.rgb(255, 210, 210), a)
                for (k in 0 until 3) {
                    val ex = s * (0.6f + 0.2f * k); val ey = y0 + 0.4f - k * 0.45f
                    line(s * 0.5f, y0 + 0.2f, 0f, ex, ey, 0f, 0.03f, Color.rgb(255, 210, 210), a)
                    for (b in 0 until 4) ball(ex + 0.1f * cos(b * 1.6f), ey + 0.1f * sin(b * 1.6f), 0.05f, 0.07f * sc, Color.rgb(255, 140, 150), a)
                }
                val inhale = br > 0
                flow(floatArrayOf(0f, y0 + 1.5f, 0.1f, 0f, y0 + 0.6f, 0.1f, s * 0.5f, y0 + 0.2f, 0.1f, s * 0.8f, y0 - 0.5f, 0.1f).let { if (inhale) it else it.reversedTriples() },
                    t, if (inhale) BLUE else Color.rgb(170, 170, 180), 6, 0.6f, 0.05f, a)
            }
        }
        val m = (255 * (1 - 0.72f * open)).toInt()
        for (s in listOf(-1f, 1f)) {
            ball(s * 0.62f, y0 + 0.15f, 0.1f, 0.55f * sc, Color.rgb(240, 130, 140), m)
            ball(s * 0.7f, y0 - 0.45f, 0.1f, 0.62f * sc, Color.rgb(230, 115, 128), m)
        }
        flush(c)
        callout(-0.6f, y0 + 0.7f, 0f, "LUNGS", Color.rgb(240, 120, 130), 0.15f, -1)
        if (open > 0.5f) {
            callout(0f, y0 + 1.3f, 0f, "OXYGEN IN", BLUE, 1.6f, 1, -40f)
            callout(0.8f, y0 - 0.5f, 0f, "AIR SACS (ALVEOLI)", Color.rgb(255, 140, 150), 2.1f, 1, 120f)
            callout(-0.8f, y0 - 0.5f, 0f, "CO2 OUT", Color.rgb(170, 170, 180), 2.7f, -1, 120f)
        }
    }

    protected fun seaCable(c: Canvas, t: Float, open: Float) {
        box(0f, -0.1f, 0f, 5.6f, 0.2f, 3.2f, Color.rgb(205, 180, 120)) // sea floor
        for (i in 0 until 6) ball(-2.2f + i * 0.9f, 0.12f, 1.0f - (i % 3) * 0.5f, 0.12f, Color.rgb(150, 140, 110))
        tube(-2.8f, 0.2f, 0f, 2.8f, 0.2f, 0f, 0.14f, Color.rgb(40, 44, 52), 255, 12)
        flow(floatArrayOf(-2.8f, 0.36f, 0f, 2.8f, 0.36f, 0f), t, Color.rgb(140, 240, 255), 10, 0.55f, 0.04f, trail = false)
        if (open > 0.1f) {
            // the cable's cross-section rising up: armour, copper, plastic, and the hair-thin glass fibres carrying light
            val y = 0.2f + 1.3f * open; val a = (255 * open).toInt()
            tube(0f, y, -0.06f, 0f, y, 0.06f, 0.72f, Color.rgb(60, 62, 70), a, 28)
            tube(0f, y, -0.07f, 0f, y, 0.07f, 0.56f, Color.rgb(200, 120, 60), a, 28)
            tube(0f, y, -0.08f, 0f, y, 0.08f, 0.42f, Color.rgb(235, 235, 240), a, 28)
            for (i in 0 until 8) {
                val an = i * PI.toFloat() / 4
                val pulse = sin(t * 8f + i) > 0.2f
                dot(0.2f * cos(an), y + 0.2f * sin(an), -0.1f, 0.05f, if (pulse) Color.rgb(160, 250, 255) else Color.rgb(60, 120, 140), a)
            }
            line(0f, 0.35f, 0f, 0f, y - 0.72f, 0f, 0.02f, Color.WHITE, a / 2)
        }
        flush(c)
        callout(-1.8f, 0.36f, 0f, "UNDERSEA CABLE", Color.rgb(120, 220, 255), 0.15f, -1, -90f)
        if (open > 0.5f) {
            callout(0.2f, 1.7f, -0.1f, "GLASS FIBRES", Color.rgb(160, 250, 255), 1.6f, 1, -60f)
            callout(-0.6f, 1.5f, 0f, "STEEL ARMOUR", Color.rgb(140, 140, 150), 2.1f, -1, -80f)
            callout(1.6f, 0.36f, 0f, "DATA AS LIGHT", Color.rgb(140, 240, 255), 2.7f, 1, 90f)
        }
    }

    protected fun rocket(c: Canvas, t: Float, open: Float) {
        val lift = 0.03f * sin(t * 30f)
        val y0 = 0.5f + lift
        if (open > 0.2f) {
            val a = (255 * open).toInt()
            tube(0f, y0 + 1.5f, 0f, 0f, y0 + 2.4f, 0f, 0.36f, AMBER, a, 18) // fuel
            tube(0f, y0 + 0.5f, 0f, 0f, y0 + 1.4f, 0f, 0.36f, Color.rgb(90, 160, 255), a, 18) // oxidiser
            flow(floatArrayOf(0.12f, y0 + 1.5f, -0.2f, 0.12f, y0 + 0.3f, -0.2f), t, AMBER, 4, 1.2f, 0.04f, a)
            flow(floatArrayOf(-0.12f, y0 + 0.5f, -0.2f, -0.12f, y0 + 0.3f, -0.2f), t, Color.rgb(140, 200, 255), 3, 1.4f, 0.04f, a)
        }
        val s = (255 * (1 - 0.7f * open)).toInt()
        tube(0f, y0 + 0.3f, 0f, 0f, y0 + 2.6f, 0f, 0.42f, Color.rgb(240, 242, 246), s, 20)
        tube(0f, y0 + 2.6f, 0f, 0f, y0 + 3.2f, 0f, 0.42f, Color.rgb(230, 60, 50), s, 20, 0.02f)
        for (f in listOf(-1f, 1f)) box(f * 0.5f, y0 + 0.2f, 0f, 0.3f, 0.6f, 0.06f, Color.rgb(220, 50, 45), s)
        tube(0f, y0 + 0.3f, 0f, 0f, y0, 0f, 0.18f, Color.rgb(70, 72, 80), 255, 14, 0.32f) // engine bell
        // the exhaust: hot gas pushed down = the rocket pushed up
        for (i in 0 until 26) {
            val ph = ((t * 2.2f + i * 0.17f) % 1f)
            val spread = 0.12f + 0.5f * ph
            dot(spread * sin(i * 2.3f), y0 - 0.05f - 1.6f * ph, spread * cos(i * 1.7f), 0.13f * (1 - ph * 0.5f), if (ph < 0.3f) Color.rgb(255, 245, 190) else if (ph < 0.6f) AMBER else RED, (255 * (1 - ph)).toInt())
        }
        flush(c)
        callout(0f, y0 + 3.0f, 0f, "ROCKET", RED, 0.15f, 1, 40f)
        if (open > 0.5f) {
            callout(0f, y0 + 2.0f, -0.36f, "FUEL", AMBER, 1.6f, -1)
            callout(0f, y0 + 0.9f, -0.36f, "OXIDISER", Color.rgb(90, 160, 255), 2.1f, 1)
            callout(0f, y0 - 0.6f, 0f, "THRUST", RED, 2.7f, -1, 40f)
        }
    }

    protected fun virus(c: Canvas, t: Float, open: Float) {
        // the cell
        val cellA = 255
        ball(-0.4f, 0.9f, 0.2f, 1.05f, Color.rgb(170, 140, 230), (cellA * 0.85f).toInt())
        ball(-0.55f, 0.85f, 0.25f, 0.35f, Color.rgb(110, 70, 190), 220) // nucleus
        // the virus flies in, docks on the membrane (ripple), injects its genes, copies come out
        val dock = ((t - 0.2f) / 1.3f).coerceIn(0f, 1f).let { 1 - (1 - it).pow(3) }
        val vx = 1.9f - 1.45f * dock; val vy = 2.1f - 0.6f * dock
        for (s in 0 until 12) {
            val a = s * 0.52f + t * 0.6f; val b = s * 1.3f
            val dx = cos(a) * cos(b); val dy = sin(b); val dz = sin(a) * cos(b)
            line(vx, vy, 0f, vx + dx * 0.48f, vy + dy * 0.48f, dz * 0.48f, 0.04f, RED)
            ball(vx + dx * 0.5f, vy + dy * 0.5f, dz * 0.5f, 0.07f, Color.rgb(250, 90, 80))
        }
        ball(vx, vy, 0f, 0.34f, Color.rgb(230, 70, 70))
        if (t > 1.7f) {
            val g = ((t - 1.7f) / 0.8f).coerceIn(0f, 1f)
            val pts = FloatArray(18) { i -> val k = i / 3; when (i % 3) { 0 -> vx - 0.15f * k * g + 0.06f * sin(t * 6 + k); 1 -> vy - 0.18f * k * g; else -> 0f } }
            flow(pts, t, Color.rgb(255, 230, 90), 5, 0.8f, 0.04f)
        }
        if (t > 2.6f) for (k in 0 until 3) {
            val g = ((t - 2.6f - k * 0.3f) / 1.2f).coerceIn(0f, 1f)
            if (g > 0f) ball(-0.4f - 1.2f * g * cos(k * 1.2f + 2f), 0.9f + 1.1f * g * sin(k * 1.2f + 2f), 0.3f, 0.12f + 0.06f * g, Color.rgb(230, 80, 80))
        }
        flush(c)
        ripple(c, 0.65f, 0.02f, 0.2f, t, 1.5f)
        callout(vx + 0.4f, vy + 0.4f, 0f, "VIRUS", RED, 0.3f, 1, -30f)
        callout(-1.2f, 1.6f, 0.2f, "YOUR CELL", Color.rgb(170, 140, 230), 0.9f, -1)
        callout(vx + 0.45f, vy - 0.2f, 0.2f, "SPIKE PROTEINS", Color.rgb(250, 90, 80), 1.6f, 1, 60f)
        callout(-0.5f, 0.9f, 0.3f, "MAKES COPIES", Color.rgb(255, 230, 90), 2.7f, -1, 160f)
    }

    protected fun solar(c: Canvas, t: Float, open: Float) {
        box(0f, -0.05f, 0f, 5.2f, 0.1f, 3f, Color.rgb(130, 200, 110)) // grass
        ball(-2.0f, 2.25f, 0.5f, 0.42f, Color.rgb(255, 220, 80)) // sun
        // the house
        box(1.2f, 0.05f, 0.3f, 1.4f, 0.9f, 1.2f, Color.rgb(245, 235, 220))
        box(1.2f, 0.95f, 0.3f, 1.55f, 0.18f, 1.35f, Color.rgb(170, 70, 60))
        val power = ((t - 1.6f) / 0.5f).coerceIn(0f, 1f)
        box(1.0f, 0.35f, -0.31f, 0.32f, 0.3f, 0.04f, if (power > 0.5f) Color.rgb(255, 230, 120) else Color.rgb(90, 110, 140))
        box(1.5f, 0.35f, -0.31f, 0.32f, 0.3f, 0.04f, if (power > 0.5f) Color.rgb(255, 230, 120) else Color.rgb(90, 110, 140))
        // the solar panel, tilted to the sun, its cells lighting up
        box(-0.6f, 0.05f, 0f, 0.1f, 0.7f, 0.1f, Color.rgb(160, 165, 175))
        for (i in 0 until 4) for (j in 0 until 3) box(-1.2f + i * 0.4f, 0.75f + j * 0.18f, -0.25f + j * 0.28f, 0.36f, 0.06f, 0.26f, Color.rgb(30, 70, 150 + (40 * max(0f, sin(t * 3 - i - j))).toInt()))
        flow(floatArrayOf(-1.9f, 2.05f, 0.4f, -0.8f, 1.0f, 0f), t, Color.rgb(255, 230, 90), 6, 0.9f, 0.05f, trail = false)
        flow(floatArrayOf(-1.6f, 2.15f, 0.6f, -0.4f, 1.1f, 0.2f), t + 0.4f, Color.rgb(255, 230, 90), 6, 0.9f, 0.05f, trail = false)
        flow(floatArrayOf(-0.6f, 0.7f, 0f, -0.6f, 0.1f, 0f, 0.6f, 0.1f, 0f, 0.6f, 0.4f, 0.3f), t, Color.rgb(120, 220, 255), 6, 0.7f, 0.045f)
        flush(c)
        callout(-2.0f, 2.25f, 0.5f, "SUNLIGHT", GOLD, 0.15f, 1, 40f)
        callout(-1.0f, 0.95f, -0.2f, "SOLAR PANEL", BLUE, 1.0f, -1, 90f)
        callout(0f, 0.1f, 0f, "ELECTRICITY", Color.rgb(120, 220, 255), 1.7f, 1, 120f)
        callout(1.2f, 1.1f, 0.3f, "POWERS THE HOME", Color.rgb(255, 210, 90), 2.4f, 1, -80f)
    }

    protected fun aiModel(c: Canvas, t: Float, open: Float, a1: Int, a2: Int) {
        // words in -> layers of a neural network light up -> the next word out
        for (i in 0 until 5) {
            val ph = ((t * 0.5f + i * 0.2f) % 1f)
            box(-2.3f + 1.1f * ph, 0.8f, -0.6f + i * 0.3f, 0.2f, 0.2f, 0.2f, Color.rgb(255, 255, 255), (255 * (1 - ph * 0.8f)).toInt())
        }
        for (l in 0 until 4) {
            val x = -0.9f + l * 0.6f
            box(x, 0.2f, 0f, 0.1f, 1.6f, 1.8f, Color.rgb(150, 200, 255), 110)
            for (n in 0 until 9) {
                val fire = max(0f, sin(t * 4f - l * 0.9f - n * 0.4f)).pow(4)
                dot(x - 0.07f, 0.45f + (n % 3) * 0.55f, -0.6f + (n / 3) * 0.6f, 0.06f + 0.03f * fire, if (fire > 0.5f) a2 else a1, 200)
            }
            if (l < 3) flow(floatArrayOf(x, 1.0f, 0f, x + 0.6f, 1.0f, 0f), t + l * 0.25f, Color.rgb(255, 240, 150), 2, 1.1f, 0.04f, trail = false)
        }
        val outF = ((t * 0.5f) % 1f)
        box(1.3f + 0.8f * outF, 0.8f, 0f, 0.3f, 0.3f, 0.3f, GOLD)
        flush(c)
        if (t > 2.2f) ripple(c, 1.6f, 0.02f, 0f, t, 2.2f, a2)
        callout(-2.0f, 1.0f, -0.3f, "WORDS IN (TOKENS)", Color.WHITE, 0.2f, -1, -120f)
        callout(-0.3f, 1.8f, 0f, "NEURAL NETWORK LAYERS", a1, 1.0f, 1, -70f)
        callout(0.3f, 0.6f, -0.6f, "PATTERNS LEARNED", a2, 1.7f, -1, 130f)
        callout(1.7f, 1.1f, 0f, "NEXT WORD OUT", GOLD, 2.4f, 1, -40f)
    }

    protected fun bank(c: Canvas, t: Float, open: Float) {
        box(0f, 0f, 0f, 1.7f, 0.15f, 1.2f, Color.rgb(225, 225, 230))
        for (i in 0 until 4) tube(-0.6f + i * 0.4f, 0.15f, -0.5f, -0.6f + i * 0.4f, 1.15f, -0.5f, 0.08f, Color.rgb(240, 240, 245), 255, 10)
        box(0f, 0.15f, 0.05f, 1.5f, 1.0f, 0.9f, Color.rgb(210, 212, 220))
        box(0f, 1.15f, 0f, 1.8f, 0.2f, 1.25f, Color.rgb(190, 192, 200))
        // people depositing on the left, loans going out to homes and shops on the right, interest coming back
        for (k in 0 until 3) { val z = -0.6f + k * 0.6f; ball(-2.1f, 0.65f, z, 0.14f, Color.rgb(255, 205, 160)); tube(-2.1f, 0.05f, z, -2.1f, 0.5f, z, 0.12f, Color.rgb(60, 120, 220), 255, 10) }
        box(2.0f, 0.0f, -0.6f, 0.6f, 0.5f, 0.5f, Color.rgb(245, 230, 210)); box(2.0f, 0.5f, -0.6f, 0.7f, 0.12f, 0.6f, Color.rgb(170, 70, 60))
        box(2.0f, 0.0f, 0.6f, 0.6f, 0.6f, 0.5f, Color.rgb(200, 220, 240))
        flow(floatArrayOf(-1.95f, 0.5f, 0f, -0.9f, 0.5f, 0f), t, GOLD, 5, 0.6f, 0.07f)
        flow(floatArrayOf(0.9f, 0.6f, -0.1f, 1.7f, 0.4f, -0.6f), t, GREEN, 4, 0.5f, 0.07f)
        flow(floatArrayOf(0.9f, 0.6f, 0.1f, 1.7f, 0.4f, 0.6f), t + 0.3f, GREEN, 4, 0.5f, 0.07f)
        if (t > 2.0f) flow(floatArrayOf(1.7f, 0.9f, 0f, 0.9f, 1.0f, 0f), t, GOLD, 3, 0.6f, 0.06f)
        flush(c)
        callout(0f, 1.4f, 0f, "BANK", Color.rgb(170, 175, 190), 0.15f, 1, -40f)
        callout(-1.5f, 0.5f, 0f, "DEPOSITS", GOLD, 0.9f, -1, -90f)
        callout(1.4f, 0.5f, -0.4f, "LOANS", GREEN, 1.6f, 1, -90f)
        callout(1.3f, 0.95f, 0f, "INTEREST", GOLD, 2.3f, 1, 130f)
    }

    protected fun earth(c: Canvas, t: Float, open: Float) {
        val q = p(0f, 1.25f, 0f); val r = 1.25f * q[3]
        // the planet
        fill.shader = RadialGradient(q[0] - r * 0.35f, q[1] - r * 0.4f, r * 1.4f, intArrayOf(Color.rgb(120, 200, 255), Color.rgb(30, 110, 200), Color.rgb(10, 40, 90)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(q[0], q[1], r, fill); fill.shader = null
        fill.color = Color.argb(200, 70, 170, 90)
        for (i in 0 until 5) { val a = t * 0.3f + i * 1.3f; val cx = q[0] + r * 0.6f * cos(a); if (cos(a + 0.5f) > -0.2f) c.drawCircle(cx, q[1] + r * 0.4f * sin(i * 2f), r * 0.22f, fill) }
        // the cut-out wedge: crust, mantle (slowly churning), outer core, inner core
        if (open > 0f) {
            val sweep = 90f * open
            val layers = listOf(1f to Color.rgb(150, 100, 60), 0.92f to Color.rgb(230, 110, 40), 0.55f to Color.rgb(255, 170, 40), 0.3f to Color.rgb(255, 240, 150))
            for ((f, col) in layers) { fill.color = col; c.drawArc(RectF(q[0] - r * f, q[1] - r * f, q[0] + r * f, q[1] + r * f), -90f, sweep, true, fill) }
            for (i in 0 until 6) {
                val a = (-90f + sweep * ((t * 0.15f + i / 6f) % 1f)) * PI.toFloat() / 180f
                val rr = r * (0.7f + 0.12f * sin(t * 2 + i))
                fill.color = Color.argb((200 * open).toInt(), 255, 220, 160); c.drawCircle(q[0] + rr * cos(a), q[1] + rr * sin(a), 6f, fill)
            }
        }
        fill.alpha = 255
        callout(-0.9f, 2.1f, 0f, "EARTH", BLUE, 0.15f, -1, -20f)
        if (open > 0.5f) {
            callout(0.25f, 2.35f, 0f, "CRUST", Color.rgb(150, 100, 60), 1.5f, 1, -40f)
            callout(0.6f, 1.75f, 0f, "MANTLE", Color.rgb(230, 110, 40), 1.9f, 1, -20f)
            callout(0.35f, 1.5f, 0f, "OUTER CORE", Color.rgb(255, 170, 40), 2.3f, 1, 60f)
            callout(0.1f, 1.3f, 0f, "INNER CORE", Color.rgb(255, 240, 150), 2.7f, 1, 150f)
        }
    }

    /** 3.34: the kidney (Zack D. Films' kidney shorts): the organ, cut open, blood in red, clean blood out in blue, urine down. */
    protected fun kidney(c: Canvas, t: Float, open: Float) {
        val shell = (255 * (1 - open)).toInt()
        val cxk = 0.35f; val cyk = 1.55f
        // vessels and ureter at the hilum (the inner curve, on the left)
        tube(-2.1f, 1.85f, 0f, -0.35f, 1.7f, 0f, 0.13f, Color.rgb(215, 50, 50))
        tube(-2.1f, 1.3f, 0.05f, -0.35f, 1.4f, 0.05f, 0.14f, Color.rgb(60, 110, 220))
        tube(-0.3f, 1.15f, -0.05f, -0.7f, 0.05f, -0.05f, 0.09f, Color.rgb(240, 210, 90))
        // the bean: balls along a C-shaped arc opening to the hilum
        for (i in 0..10) {
            val a = -2.2f + i * 0.44f; val r = 0.42f + 0.16f * sin(i / 10f * PI.toFloat())
            ball(cxk + 0.75f * cos(a), cyk + 1.0f * sin(a) * 0.9f, 0f, r, Color.rgb(160, 55, 50), shell)
            if (open > 0f) ball(cxk + 0.75f * cos(a), cyk + 1.0f * sin(a) * 0.9f, 0.2f, r * 0.95f, Color.rgb(120, 38, 38), (255 * open).toInt()) // the back half, cut open
        }
        if (open > 0f) {
            val a2 = (255 * open).toInt()
            for (i in 0..8) { val a = -2.0f + i * 0.5f
                ball(cxk + 0.62f * cos(a), cyk + 0.82f * sin(a) * 0.9f, -0.25f, 0.27f, Color.rgb(215, 105, 90), a2) // cortex
                ball(cxk + 0.32f * cos(a), cyk + 0.48f * sin(a) * 0.9f, -0.32f, 0.13f, Color.rgb(140, 35, 45), a2) } // pyramids
            ball(-0.15f, cyk - 0.05f, -0.35f, 0.24f, Color.rgb(245, 215, 95), a2) // the pelvis collecting urine
            val arc = FloatArray(27) { i -> val k = i / 3; val a = 2.0f - k * 0.5f; when (i % 3) { 0 -> cxk + 0.6f * cos(a); 1 -> cyk + 0.8f * sin(a) * 0.9f; else -> -0.45f } }
            flow(floatArrayOf(-2.1f, 1.85f, 0f, -0.35f, 1.7f, 0f) + arc, t, RED, 10, 0.4f, 0.055f, a2)
            flow(floatArrayOf(-0.35f, 1.4f, 0.05f, -2.1f, 1.3f, 0.05f), t, BLUE, 6, 0.5f, 0.055f, a2)
            flow(floatArrayOf(-0.15f, cyk - 0.05f, -0.4f, -0.3f, 1.15f, -0.1f, -0.7f, 0.05f, -0.1f), t, Color.rgb(255, 225, 80), 5, 0.45f, 0.05f, a2)
        }
        flush(c)
        callout(cxk + 0.8f, cyk + 0.6f, 0f, "KIDNEY", Color.rgb(200, 70, 60), 0.2f, 1, -40f)
        if (open > 0.5f) {
            callout(-1.6f, 1.85f, 0f, "BLOOD IN", RED, 1.5f, -1, -60f)
            callout(cxk + 0.7f, cyk - 0.2f, -0.3f, "FILTERS", Color.rgb(215, 105, 90), 1.9f, 1, 40f)
            callout(-1.6f, 1.3f, 0f, "CLEAN BLOOD OUT", BLUE, 2.3f, -1, 70f)
            callout(-0.6f, 0.4f, 0f, "URINE", Color.rgb(240, 200, 60), 2.7f, -1, 150f)
        }
    }

    protected fun lighten(c: Int, f: Float) = Color.rgb((Color.red(c) + (255 - Color.red(c)) * f).toInt(), (Color.green(c) + (255 - Color.green(c)) * f).toInt(), (Color.blue(c) + (255 - Color.blue(c)) * f).toInt())
    protected fun darken(c: Int, f: Float) = Color.rgb((Color.red(c) * (1 - f)).toInt(), (Color.green(c) * (1 - f)).toInt(), (Color.blue(c) * (1 - f)).toInt())
    protected fun withA(c: Int, a: Int) = Color.argb(a.coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))

    companion object {
        /** The inside views, in order (Scene3D shots 62 and up). */
        val NAMES = listOf("inside-data-center", "inside-chip", "inside-heart", "inside-brain", "inside-battery", "inside-electric-car",
            "inside-phone", "inside-lungs", "inside-undersea-cable", "inside-rocket", "inside-virus-and-cell", "inside-solar-power",
            "inside-ai-model", "inside-bank", "inside-the-earth", "inside-kidney")

        /** What each inside view is about, matched against what the scene says. */
        val WORDS = listOf(
            "data cent(?:er|re)s?|datacent(?:er|re)s?|server farms?|server rooms?|hyperscale|hyperscalers?|ai infrastructure|cooling the servers",
            "chips?|microchips?|semiconductors?|transistors?|processors?|cpus?|gpus?|silicon|tsmc|nvidia|wafers?",
            "heart|hearts|heartbeat|heartbeats|cardiac|blood|arteries|artery|veins?|circulation|heart attacks?|blood pressure",
            "brain|brains|neurons?|neuroscience|memory|memories|dopamine|nervous system|cognitive",
            "battery|batteries|lithium|charging|recharge|rechargeable|solid-state|battery life",
            "electric cars?|electric vehicles?|evs?|tesla|byd|rivian|lucid|ev batter(?:y|ies)",
            "iphones?|smartphones?|phones?|android phones?|galaxy|pixel phones?",
            "lungs?|breath|breathe|breathing|oxygen|smoking|smokers?|asthma|respiratory|inhale|exhale",
            "undersea|submarine cables?|internet cables?|fib(?:er|re) optics?|fib(?:er|re)s?|optical|subsea|cables?",
            "rockets?|spacex|starship|falcon 9|liftoff|lift-off|launch pad|thrust|boosters?",
            "virus|viruses|covid|flu|influenza|infections?|infected|infects?|bacteria|vaccines?|immune system|pandemic|germs?",
            "solar|sunlight|solar panels?|renewables?|photovoltaic|clean energy|solar power",
            "chatgpt|gpt-?\\d*|llms?|large language models?|language models?|ai models?|chatbots?|prompts?|tokens?|transformers?|claude|gemini|openai",
            "banks?|banking|loans?|interest rates?|deposits?|savings accounts?|lenders?|federal reserve|central banks?|credit",
            "earthquakes?|volcano(?:es)?|volcanic|magma|lava|tectonic|plates|earth's core|inner core|mantle|crust|inside the earth",
            "kidneys?|renal|dialysis|urine|kidney stones?|kidney transplants?|donat(?:e|es|ed|ing) a kidney|organ donors?",
        ).map { Regex("(?<![\\p{L}\\p{N}])($it)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE) }

        const val BLUE_SKY = 0; const val STUDIO = 1; const val SUNRISE = 2; const val MINT = 3; const val SPACE = 4; const val UNDERWATER = 5
        private val SKIES = listOf(
            0xFF3E9BEA.toInt() to 0xFFAEDBFF.toInt(), 0xFFCBD5E1.toInt() to 0xFFF4F7FA.toInt(), 0xFFFF9A6B.toInt() to 0xFFFFE3BF.toInt(),
            0xFF2FB39A.toInt() to 0xFFC4F3E6.toInt(), 0xFF040818.toInt() to 0xFF15214D.toInt(), 0xFF04324F.toInt() to 0xFF0B6E92.toInt(),
        )

        /** The background of inside view [kind] for a scene whose StageLooks stage is [stage]: the classic sky blue most often. */
        fun skyFor(kind: Int, stage: Int): Int = when (kind) {
            8 -> UNDERWATER
            9, 14 -> if (stage % 2 == 0) SPACE else BLUE_SKY
            else -> listOf(BLUE_SKY, STUDIO, BLUE_SKY, SUNRISE, BLUE_SKY, MINT)[Math.floorMod(stage, 6)]
        }

        // per view: camera yaw, camera pitch, and the time of its key moment (shake + ripple)
        private val YAW = floatArrayOf(-0.55f, -0.6f, -0.15f, -0.2f, -0.5f, -0.65f, -0.5f, -0.15f, -0.45f, -0.3f, -0.25f, -0.4f, -0.5f, -0.45f, 0f, -0.35f)
        private val ZOOM = floatArrayOf(0.66f, 1f, 1f, 1f, 1f, 0.9f, 1f, 1f, 0.88f, 0.6f, 1f, 0.9f, 0.95f, 0.95f, 1f, 0.78f)
        private val PITCH = floatArrayOf(0.9f, 0.75f, 0.12f, 0.15f, 0.25f, 0.42f, 0.7f, 0.12f, 0.35f, 0.1f, 0.18f, 0.32f, 0.35f, 0.38f, 0.05f, 0.12f)
        private val EVENT = floatArrayOf(9f, 9f, 9f, 2.3f, 9f, 2.4f, 9f, 9f, 9f, 9f, 1.5f, 9f, 2.2f, 9f, 9f, 9f)
    }
}
