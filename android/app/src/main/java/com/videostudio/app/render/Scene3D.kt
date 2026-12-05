package com.videostudio.app.render

import android.graphics.Canvas
import com.videostudio.app.data.Scene
import java.util.Locale
import android.graphics.LinearGradient
import android.graphics.Typeface
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A small 3D engine for the split-screen panel (3.15): shaded meshes with perspective, one light and
 * depth sorting, drawn with the normal Canvas (works on the CPU and the graphics chip, no extra library).
 */
class Scene3D {
    class Mesh(val v: List<FloatArray>, val faces: List<IntArray>)

    /** One mesh placed in the scene: scaled, moved, coloured. */
    class Item(val mesh: Mesh, val s: FloatArray, val t: FloatArray, val color: Int, val spin: Float = 0f)

    // One instance per painter: painters draw on several threads at once and must not share paints.
    private val ico1: Mesh by lazy { ico(1) }
    private val ring: Mesh by lazy { torus(1.75f, 0.04f, 40, 4) }
    private val donut: Mesh by lazy { torus(1f, 0.38f) }
    private val lens: Mesh by lazy { torus(0.7f, 0.09f, 32, 6) }
    private val gyro: List<Mesh> by lazy { (0..2).map { k -> torus(1.2f + k * 0.18f, 0.05f, 36, 4) } }

    // ---------------- Meshes ----------------

    val cube: Mesh by lazy {
        val v = listOf(
            floatArrayOf(-1f, -1f, -1f), floatArrayOf(1f, -1f, -1f), floatArrayOf(1f, 1f, -1f), floatArrayOf(-1f, 1f, -1f),
            floatArrayOf(-1f, -1f, 1f), floatArrayOf(1f, -1f, 1f), floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, 1f),
        )
        Mesh(v, listOf(intArrayOf(0, 1, 2, 3), intArrayOf(4, 5, 6, 7), intArrayOf(0, 1, 5, 4), intArrayOf(2, 3, 7, 6), intArrayOf(1, 2, 6, 5), intArrayOf(0, 3, 7, 4)))
    }

    /** Icosahedron, optionally subdivided towards a sphere. */
    fun ico(sub: Int): Mesh {
        val p = ((1 + sqrt(5.0)) / 2).toFloat()
        val v = arrayListOf(
            floatArrayOf(-1f, p, 0f), floatArrayOf(1f, p, 0f), floatArrayOf(-1f, -p, 0f), floatArrayOf(1f, -p, 0f),
            floatArrayOf(0f, -1f, p), floatArrayOf(0f, 1f, p), floatArrayOf(0f, -1f, -p), floatArrayOf(0f, 1f, -p),
            floatArrayOf(p, 0f, -1f), floatArrayOf(p, 0f, 1f), floatArrayOf(-p, 0f, -1f), floatArrayOf(-p, 0f, 1f),
        ).map { norm(it) }.toMutableList()
        var f = listOf(
            intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11),
            intArrayOf(1, 5, 9), intArrayOf(5, 11, 4), intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8),
            intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8), intArrayOf(3, 8, 9),
            intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1),
        )
        repeat(sub) {
            val cache = HashMap<Long, Int>()
            fun mid(a: Int, b: Int): Int {
                val key = minOf(a, b).toLong() * 100000 + maxOf(a, b)
                return cache.getOrPut(key) { v.add(norm(floatArrayOf((v[a][0] + v[b][0]) / 2, (v[a][1] + v[b][1]) / 2, (v[a][2] + v[b][2]) / 2))); v.size - 1 }
            }
            f = f.flatMap { t -> val a = mid(t[0], t[1]); val b = mid(t[1], t[2]); val c = mid(t[2], t[0])
                listOf(intArrayOf(t[0], a, c), intArrayOf(t[1], b, a), intArrayOf(t[2], c, b), intArrayOf(a, b, c)) }
        }
        return Mesh(v, f)
    }

    val sphere: Mesh by lazy { ico(2) }
    val crystal: Mesh by lazy { ico(0) }

    fun torus(r1: Float, r2: Float, nu: Int = 22, nv: Int = 10): Mesh {
        val v = ArrayList<FloatArray>()
        for (i in 0 until nu) for (j in 0 until nv) {
            val u = 2 * PI * i / nu; val w = 2 * PI * j / nv
            v += floatArrayOf(((r1 + r2 * cos(w)) * cos(u)).toFloat(), (r2 * sin(w)).toFloat(), ((r1 + r2 * cos(w)) * sin(u)).toFloat())
        }
        val f = ArrayList<IntArray>()
        for (i in 0 until nu) for (j in 0 until nv) {
            val a = i * nv + j; val b = ((i + 1) % nu) * nv + j; val c = ((i + 1) % nu) * nv + (j + 1) % nv; val d = i * nv + (j + 1) % nv
            f += intArrayOf(a, b, c, d)
        }
        return Mesh(v, f)
    }

    /** A flat cylinder (a coin). */
    val coin: Mesh by lazy {
        val n = 24; val v = ArrayList<FloatArray>()
        for (i in 0 until n) { val a = 2 * PI * i / n; v += floatArrayOf(cos(a).toFloat(), -1f, sin(a).toFloat()) }
        for (i in 0 until n) { val a = 2 * PI * i / n; v += floatArrayOf(cos(a).toFloat(), 1f, sin(a).toFloat()) }
        val f = ArrayList<IntArray>()
        for (i in 0 until n) f += intArrayOf(i, (i + 1) % n, n + (i + 1) % n, n + i)
        f += IntArray(n) { it }; f += IntArray(n) { n + it }
        Mesh(v, f)
    }

    private fun norm(p: FloatArray): FloatArray { val l = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]); return floatArrayOf(p[0] / l, p[1] / l, p[2] / l) }

    // ---------------- Renderer ----------------

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f }
    private val path = Path()
    private val light = norm(floatArrayOf(-0.45f, 0.65f, -0.6f))

    private class Face(val pts: FloatArray, val depth: Float, val color: Int, val base: Int, val shade: Float)

    /**
     * 3.24: the surface look of every mesh (set per scene by the stage plan). 0 solid, 1 glass, 2 wireframe,
     * 3 chrome metal, 4 clay, 5 hologram, 6 toon/cel, 7 neon.
     */
    var material = 0
    /** Time used by the glitch material's jitter (set with each shot). */
    private var glitchT = 0f

    /**
     * Draws [items] centred at (cx, cy); [size] = pixels per world unit at the centre; rotation by [yaw]
     * (around the vertical axis) and [pitch]. Faces are lit from the upper left and drawn far to near.
     */
    fun render(c: Canvas, items: List<Item>, cx: Float, cy: Float, size: Float, yaw: Float, pitch: Float, alpha: Int = 255, edges: Boolean = true) {
        val faces = ArrayList<Face>(512)
        val cyw = cos(yaw); val syw = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)
        val d = 6f
        for (it in items) {
            val cs = cos(it.spin); val ss = sin(it.spin)
            val world = it.mesh.v.map { p ->
                // item spin (around its own vertical axis), scale, move, then the camera rotation
                var x = p[0] * cs - p[2] * ss; val z0 = p[0] * ss + p[2] * cs
                x = x * it.s[0] + it.t[0]; var y = p[1] * it.s[1] + it.t[1]; var z = z0 * it.s[2] + it.t[2]
                val x1 = x * cyw - z * syw; val z1 = x * syw + z * cyw
                val y2 = y * cp - z1 * sp; val z2 = y * sp + z1 * cp
                floatArrayOf(x1, y2, z2)
            }
            val ctr = floatArrayOf(it.t[0], it.t[1], it.t[2]).let { t ->
                val x1 = t[0] * cyw - t[2] * syw; val z1 = t[0] * syw + t[2] * cyw
                floatArrayOf(x1, t[1] * cp - z1 * sp, t[1] * sp + z1 * cp)
            }
            for (f in it.mesh.faces) {
                val a = world[f[0]]; val b = world[f[1]]; val cc = world[f[2]]
                var nx = (b[1] - a[1]) * (cc[2] - a[2]) - (b[2] - a[2]) * (cc[1] - a[1])
                var ny = (b[2] - a[2]) * (cc[0] - a[0]) - (b[0] - a[0]) * (cc[2] - a[2])
                var nz = (b[0] - a[0]) * (cc[1] - a[1]) - (b[1] - a[1]) * (cc[0] - a[0])
                val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f); nx /= l; ny /= l; nz /= l
                var mx = 0f; var my = 0f; var mz = 0f
                for (i in f) { mx += world[i][0]; my += world[i][1]; mz += world[i][2] }
                mx /= f.size; my /= f.size; mz /= f.size
                // Point the normal outwards (away from the item's centre).
                if ((mx - ctr[0]) * nx + (my - ctr[1]) * ny + (mz - ctr[2]) * nz < 0) { nx = -nx; ny = -ny; nz = -nz }
                if (nz > 0.35f && f.size <= 4) continue // faces turned away from the camera
                val shade = 0.32f + 0.68f * (nx * light[0] + ny * light[1] + nz * light[2]).coerceIn(0f, 1f)
                val pts = FloatArray(f.size * 2)
                for ((k, i) in f.withIndex()) { val p = world[i]; val k2 = size * d / (p[2] + d); pts[k * 2] = cx + p[0] * k2; pts[k * 2 + 1] = cy - p[1] * k2 }
                faces += Face(pts, mz, shadeColor(it.color, shade), it.color, shade)
            }
        }
        faces.sortByDescending { it.depth }
        val w0 = edge.strokeWidth
        for (f in faces) {
            path.reset(); path.moveTo(f.pts[0], f.pts[1])
            var i = 2; while (i < f.pts.size) { path.lineTo(f.pts[i], f.pts[i + 1]); i += 2 }
            path.close()
            when (material) {
                1 -> { // glass: see-through body, bright rim
                    fill.color = mix(f.color, Color.WHITE, 0.25f); fill.alpha = alpha * 110 / 255; c.drawPath(path, fill)
                    edge.color = Color.argb(alpha * 190 / 255, 255, 255, 255); edge.strokeWidth = 1.6f; c.drawPath(path, edge)
                }
                2 -> { // wireframe: edges only, in the object's colour
                    edge.color = withA(mix(f.base, Color.WHITE, 0.2f), alpha * (120 + (135 * f.shade).toInt()) / 255); edge.strokeWidth = 1.8f; c.drawPath(path, edge)
                }
                3 -> { // chrome metal: hard contrast, cool highlights
                    val k = (f.shade * f.shade * 1.35f).coerceIn(0.08f, 1f)
                    fill.color = mix(shadeColor(mix(f.base, Color.rgb(200, 210, 225), 0.55f), k), Color.WHITE, if (f.shade > 0.85f) 0.45f else 0f); fill.alpha = alpha; c.drawPath(path, fill)
                }
                4 -> { // clay: soft pastel, no hard lines
                    fill.color = shadeColor(mix(f.base, Color.WHITE, 0.4f), 0.62f + 0.38f * f.shade); fill.alpha = alpha; c.drawPath(path, fill)
                }
                5 -> { // hologram: translucent cyan light with bright edges
                    fill.color = Color.rgb(40, (180 + 60 * f.shade).toInt(), 255); fill.alpha = alpha * (60 + (60 * f.shade).toInt()) / 255; c.drawPath(path, fill)
                    edge.color = Color.argb(alpha * 200 / 255, 140, 240, 255); edge.strokeWidth = 1.4f; c.drawPath(path, edge)
                }
                6 -> { // toon / cel: three flat tones and a dark outline
                    val k = if (f.shade > 0.7f) 1f else if (f.shade > 0.45f) 0.72f else 0.45f
                    fill.color = shadeColor(f.base, k); fill.alpha = alpha; c.drawPath(path, fill)
                    edge.color = Color.argb(alpha, 12, 12, 18); edge.strokeWidth = 2.6f; c.drawPath(path, edge)
                }
                8 -> { // glitch: the face split into red and cyan copies that jitter, like a broken digital signal
                    val j = 3f + 5f * kotlin.math.abs(sin(f.depth * 13f + glitchT * 37f))
                    c.save(); c.translate(-j, 0f); fill.color = Color.argb(alpha * 150 / 255, 255, 40, 80); c.drawPath(path, fill); c.restore()
                    c.save(); c.translate(j, 0f); fill.color = Color.argb(alpha * 150 / 255, 40, 230, 255); c.drawPath(path, fill); c.restore()
                    fill.color = f.color; fill.alpha = alpha * 200 / 255; c.drawPath(path, fill)
                }
                9 -> { // x-ray: dark see-through body, glowing inner structure
                    fill.color = Color.rgb(10, 20, 40); fill.alpha = alpha * 120 / 255; c.drawPath(path, fill)
                    edge.color = Color.argb(alpha * (90 + (140 * f.shade).toInt()) / 255, 190, 230, 255); edge.strokeWidth = 1.3f; c.drawPath(path, edge)
                }
                7 -> { // neon: dark body, glowing coloured edges
                    fill.color = shadeColor(f.base, 0.12f); fill.alpha = alpha; c.drawPath(path, fill)
                    edge.color = withA(f.base, alpha * 70 / 255); edge.strokeWidth = 6f; c.drawPath(path, edge)
                    edge.color = withA(mix(f.base, Color.WHITE, 0.35f), alpha); edge.strokeWidth = 1.8f; c.drawPath(path, edge)
                }
                else -> {
                    fill.color = f.color; fill.alpha = alpha
                    c.drawPath(path, fill)
                    if (edges) { edge.color = Color.argb(alpha * 40 / 255, 255, 255, 255); c.drawPath(path, edge) }
                }
            }
        }
        edge.strokeWidth = w0
    }

    private fun mix(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )

    private fun shadeColor(c: Int, k: Float) = Color.rgb(
        (Color.red(c) * k).toInt().coerceIn(0, 255), (Color.green(c) * k).toInt().coerceIn(0, 255), (Color.blue(c) * k).toInt().coerceIn(0, 255),
    )

    /** Projects one world point (after the camera rotation) to the screen. */
    private fun project(p: FloatArray, cx: Float, cy: Float, size: Float, yaw: Float, pitch: Float): FloatArray {
        val x1 = p[0] * cos(yaw) - p[2] * sin(yaw); val z1 = p[0] * sin(yaw) + p[2] * cos(yaw)
        val y2 = p[1] * cos(pitch) - z1 * sin(pitch); val z2 = p[1] * sin(pitch) + z1 * cos(pitch)
        val k = size * 6f / (z2 + 6f)
        return floatArrayOf(cx + x1 * k, cy - y2 * k, z2, k)
    }

    // ---------------- Shots ----------------

    /**
     * Draws 3D shot [shot] for a scene [lt] seconds in. [values] are the scene's numbers (for bars),
     * [count] its number of items (for blocks), [a1]/[a2] the palette's two accent colours.
     */
    fun shot(c: Canvas, shot: Int, lt: Double, cx: Float, cy: Float, size: Float, a1: Int, a2: Int, values: List<Double> = emptyList(), count: Int = 3, label: String = "",
             /** Draws the brand's official logo centred at (x, y) with the given size (for the logo coin). */
             face: ((Canvas, Float, Float, Float) -> Unit)? = null) {
        val t = lt.toFloat()
        glitchT = (lt * 12).toInt() / 12f
        val yaw = 0.6f * t + 0.4f
        val intro = (1 - (1 - (lt / 0.6).coerceIn(0.0, 1.0)).let { it * it * it }).toFloat()
        val s = size * (0.6f + 0.4f * intro)
        when (shot % SHOTS.size) {
            0 -> { // globe with an orbit ring and a satellite
                glow(c, cx, cy, s * 1.6f, a1)
                render(c, listOf(Item(sphere, floatArrayOf(1.1f, 1.1f, 1.1f), floatArrayOf(0f, 0f, 0f), a1)), cx, cy, s, yaw, 0.35f)
                render(c, listOf(Item(ring, floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 0f), a2)), cx, cy, s, yaw * 0.5f, 0.9f, edges = false)
                val a = t * 1.4f
                render(c, listOf(Item(cube, floatArrayOf(0.13f, 0.13f, 0.13f), floatArrayOf(1.75f * cos(a), 0f, 1.75f * sin(a)), a2, spin = t)), cx, cy, s, yaw * 0.5f, 0.9f)
            }
            1 -> { // network sphere: nodes and links turning
                glow(c, cx, cy, s * 1.5f, a2)
                val net = ico1.v
                val pts = net.map { project(floatArrayOf(it[0] * 1.3f, it[1] * 1.3f, it[2] * 1.3f), cx, cy, s, yaw, 0.3f) }
                edge.strokeWidth = 2f
                for (i in pts.indices) for (j in i + 1 until pts.size) {
                    val dx = net[i][0] - net[j][0]; val dy = net[i][1] - net[j][1]; val dz = net[i][2] - net[j][2]
                    if (dx * dx + dy * dy + dz * dz > 0.45f) continue
                    val depth = ((pts[i][2] + pts[j][2]) / 2 + 1.5f) / 3f
                    edge.color = Color.argb((200 * (1 - depth.coerceIn(0f, 1f) * 0.7f)).toInt(), Color.red(a2), Color.green(a2), Color.blue(a2))
                    c.drawLine(pts[i][0], pts[i][1], pts[j][0], pts[j][1], edge)
                }
                edge.strokeWidth = 1.2f
                for ((i, p) in pts.withIndex().sortedByDescending { it.value[2] }) {
                    val pulse = 1f + 0.3f * sin(t * 3 + i).toFloat()
                    fill.shader = null; fill.color = if (i % 5 == 0) Color.WHITE else a1; fill.alpha = 255
                    c.drawCircle(p[0], p[1], 0.06f * p[3] * pulse, fill)
                }
            }
            2 -> { // stack of coins rising
                glow(c, cx, cy + s * 0.3f, s * 1.4f, Color.rgb(255, 196, 60))
                val gold = Color.rgb(255, 196, 60)
                val n = (6 * intro).toInt().coerceAtLeast(1)
                val items = (0 until n).map { k -> Item(coin, floatArrayOf(0.9f, 0.12f, 0.9f), floatArrayOf(0.05f * sin(k * 1.7f), -0.9f + k * 0.26f, 0.05f * cos(k * 2.1f)), gold) }
                render(c, items, cx, cy, s, yaw * 0.6f, 0.45f, edges = false)
                render(c, listOf(Item(coin, floatArrayOf(0.7f, 0.1f, 0.7f), floatArrayOf(1.6f, 0.4f + 0.15f * sin(t * 2), 0f), gold, spin = t * 2)), cx, cy, s, 0f, 1.25f + 0.3f * sin(t), edges = false)
            }
            3 -> { // DNA-style double helix
                glow(c, cx, cy, s * 1.4f, a1)
                val dots = ArrayList<Pair<FloatArray, Int>>()
                for (k in 0 until 22) {
                    val y = -1.6f + k * 0.15f; val a = k * 0.55f
                    val p1 = project(floatArrayOf(0.7f * cos(a), y, 0.7f * sin(a)), cx, cy, s, yaw, 0.1f)
                    val p2 = project(floatArrayOf(-0.7f * cos(a), y, -0.7f * sin(a)), cx, cy, s, yaw, 0.1f)
                    edge.color = Color.argb(110, 255, 255, 255); edge.strokeWidth = 3f; c.drawLine(p1[0], p1[1], p2[0], p2[1], edge)
                    dots += p1 to a1; dots += p2 to a2
                }
                edge.strokeWidth = 1.2f
                for ((p, col) in dots.sortedByDescending { it.first[2] }) {
                    val r = 0.11f * p[3]
                    fill.shader = RadialGradient(p[0] - r * 0.3f, p[1] - r * 0.3f, r * 1.3f, Color.WHITE, col, Shader.TileMode.CLAMP)
                    c.drawCircle(p[0], p[1], r, fill); fill.shader = null
                }
            }
            4 -> { // 3D bar chart from the scene's numbers
                val vals = values.filter { it > 0 }.take(5).ifEmpty { listOf(3.0, 5.0, 4.0, 7.0) }
                val max = vals.maxOrNull() ?: 1.0
                val w = 2.6f / vals.size
                val items = vals.mapIndexed { k, v ->
                    val h = (1.6 * v / max * intro).toFloat().coerceAtLeast(0.05f)
                    Item(cube, floatArrayOf(w * 0.32f, h / 2, w * 0.32f), floatArrayOf(-1.3f + w * (k + 0.5f), -0.9f + h / 2, 0f), if (k == vals.lastIndex) a2 else a1)
                } + Item(cube, floatArrayOf(1.55f, 0.04f, 0.7f), floatArrayOf(0f, -0.95f, 0f), Color.rgb(70, 74, 92))
                render(c, items, cx, cy, s, 0.55f + 0.25f * sin(t * 0.6f), 0.35f)
            }
            5 -> { // blocks dropping in, one per item
                val n = count.coerceIn(2, 5)
                val items = (0 until n).map { k ->
                    val drop = ((lt - k * 0.35) / 0.45).coerceIn(0.0, 1.0).toFloat()
                    val y = -0.95f + k * 0.42f + (1 - drop) * 2.5f
                    Item(cube, floatArrayOf(0.85f - k * 0.08f, 0.19f, 0.6f), floatArrayOf(0f, y, 0f), if (k % 2 == 0) a1 else a2, spin = 0.25f * k)
                }
                render(c, items, cx, cy, s, yaw * 0.5f, 0.4f)
            }
            6 -> { // a turning torus (gauge)
                glow(c, cx, cy, s * 1.5f, a2)
                render(c, listOf(Item(donut, floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 0f), a1)), cx, cy, s, yaw, 0.9f + 0.3f * sin(t * 0.7f))
            }
            7 -> { // spinning crystal
                glow(c, cx, cy, s * 1.6f, a1)
                render(c, listOf(Item(crystal, floatArrayOf(1.15f, 1.35f, 1.15f), floatArrayOf(0f, 0.08f * sin(t * 2), 0f), a2)), cx, cy, s, yaw * 1.3f, 0.3f + 0.2f * sin(t))
            }
            8 -> { // small cubes orbiting a core
                val items = arrayListOf(Item(sphere, floatArrayOf(0.55f, 0.55f, 0.55f), floatArrayOf(0f, 0f, 0f), a2))
                for (k in 0 until 8) { val a = t * 1.1f + k * PI.toFloat() / 4; val r = 1.45f
                    items += Item(cube, floatArrayOf(0.2f, 0.2f, 0.2f), floatArrayOf(r * cos(a), 0.35f * sin(a * 2), r * sin(a)), a1, spin = t * 2 + k) }
                render(c, items, cx, cy, s, 0.3f, 0.45f)
            }
            10 -> { // extruded 3D word or number that swings in space, with cubes orbiting it
                glow(c, cx, cy, s * 2.0f, a1)
                val back = ArrayList<Item>(); val front = ArrayList<Item>()
                for (k in 0 until 6) { val a = t * 0.9f + k * PI.toFloat() / 3
                    (if (sin(a) < 0) back else front) += Item(cube, floatArrayOf(0.14f, 0.14f, 0.14f), floatArrayOf(2.1f * cos(a), 0.5f * sin(a * 2), 0.9f * sin(a)), a2, spin = t * 2 + k) }
                if (back.isNotEmpty()) render(c, back, cx, cy, s, 0f, 0.2f)
                extruded(c, label.ifBlank { "?" }, cx, cy, s * 1.5f, sin(t * 0.9f) * 0.55f, intro, a1, a2)
                if (front.isNotEmpty()) render(c, front, cx, cy, s, 0f, 0.2f)
            }
            11 -> { // the brand's official logo on a turning 3D coin
                glow(c, cx, cy, s * 2.0f, a1)
                logoCoin(c, cx, cy, s * 1.25f, 0.95f * sin(t * 1.3f), intro, a1, face)
            }
            12 -> { // smartphone turning, apps lighting up on its screen
                glow(c, cx, cy, s * 1.6f, a1)
                val dark = Color.rgb(28, 30, 40)
                val items = arrayListOf(
                    Item(cube, floatArrayOf(0.62f, 1.18f, 0.07f), floatArrayOf(0f, 0f, 0f), dark),
                    Item(cube, floatArrayOf(0.55f, 1.06f, 0.072f), floatArrayOf(0f, 0.02f, -0.004f), shadeColor(a1, 0.55f)),
                )
                for (r in 0 until 4) for (k in 0 until 3) {
                    val on = ((lt * 3 - (r * 3 + k) * 0.25)).coerceIn(0.0, 1.0).toFloat()
                    if (on > 0f) items += Item(cube, floatArrayOf(0.11f * on, 0.11f * on, 0.03f), floatArrayOf(-0.32f + k * 0.32f, 0.62f - r * 0.36f, -0.09f), if ((r + k) % 3 == 0) a2 else Color.WHITE)
                }
                render(c, items, cx, cy, s, 0.55f * sin(t * 0.8f), 0.12f)
            }
            13 -> { // rocket climbing through streaking stars
                edge.strokeWidth = 3f
                for (k in 0 until 14) { val x = cx + ((k * 97) % 600 - 300) * s / 120f; val y = cy + (((k * 131 + t * 520) % 700) - 350) * s / 120f
                    edge.color = Color.argb(120, 255, 255, 255); c.drawLine(x, y, x, y + s * 0.35f, edge) }
                edge.strokeWidth = 1.2f
                val lift = 0.12f * sin(t * 2f)
                val flame = 0.8f + 0.25f * sin(t * 23f)
                fill.shader = RadialGradient(cx, cy + s * (1.25f - lift), s * 0.7f * flame, Color.argb(230, 255, 210, 80), Color.argb(0, 255, 90, 20), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy + s * (1.25f - lift), s * 0.7f * flame, fill); fill.shader = null
                val body = Color.rgb(235, 238, 245)
                render(c, listOf(
                    Item(sphere, floatArrayOf(0.34f, 0.95f, 0.34f), floatArrayOf(0f, lift, 0f), body),
                    Item(crystal, floatArrayOf(0.27f, 0.42f, 0.27f), floatArrayOf(0f, 0.95f + lift, 0f), a2),
                    Item(cube, floatArrayOf(0.05f, 0.25f, 0.3f), floatArrayOf(0f, -0.75f + lift, 0f), a1),
                    Item(cube, floatArrayOf(0.3f, 0.25f, 0.05f), floatArrayOf(0f, -0.75f + lift, 0f), a1),
                    Item(sphere, floatArrayOf(0.13f, 0.13f, 0.05f), floatArrayOf(0f, 0.3f + lift, -0.32f), a1),
                ), cx, cy, s, t * 0.9f, 0.15f)
            }
            14 -> { // clock: a 3D dial whose hands race (time passing)
                glow(c, cx, cy, s * 1.6f, a1)
                val pitch = 1.2f; val yw = 0.25f * sin(t * 0.7f)
                render(c, listOf(Item(coin, floatArrayOf(1.05f, 0.1f, 1.05f), floatArrayOf(0f, 0f, 0f), Color.rgb(36, 38, 50)),
                    Item(coin, floatArrayOf(0.95f, 0.11f, 0.95f), floatArrayOf(0f, 0.01f, 0f), Color.rgb(240, 242, 248))), cx, cy, s, yw, pitch, edges = false)
                fun at(r: Float, a: Float) = project(floatArrayOf(r * sin(a), 0.13f, -r * cos(a)), cx, cy, s, yw, pitch)
                fill.shader = null
                for (k in 0 until 12) { val q = at(0.8f, k * PI.toFloat() / 6); fill.color = Color.rgb(40, 42, 56); c.drawCircle(q[0], q[1], q[3] * (if (k % 3 == 0) 0.06f else 0.035f), fill) }
                val ctr = at(0f, 0f)
                edge.strokeWidth = s * 0.07f; edge.color = Color.rgb(30, 32, 44); edge.strokeCap = Paint.Cap.ROUND
                val hr = at(0.45f, t * 0.6f); c.drawLine(ctr[0], ctr[1], hr[0], hr[1], edge)
                edge.strokeWidth = s * 0.045f; edge.color = a2
                val mn = at(0.72f, t * 4.5f); c.drawLine(ctr[0], ctr[1], mn[0], mn[1], edge)
                edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f
                fill.color = a2; c.drawCircle(ctr[0], ctr[1], s * 0.07f, fill)
            }
            15 -> { // padlock: the shackle snaps shut (security, privacy, bans)
                glow(c, cx, cy, s * 1.6f, a1)
                val shut = ((lt - 0.5) / 0.35).coerceIn(0.0, 1.0).toFloat()
                val up = 0.32f * (1 - shut)
                val metal = Color.rgb(200, 205, 215)
                render(c, listOf(
                    Item(cube, floatArrayOf(0.75f, 0.58f, 0.28f), floatArrayOf(0f, -0.35f, 0f), a1),
                    Item(cube, floatArrayOf(0.09f, 0.42f, 0.09f), floatArrayOf(-0.45f, 0.55f + up, 0f), metal),
                    Item(cube, floatArrayOf(0.09f, 0.42f, 0.09f), floatArrayOf(0.45f, 0.55f + up * 1.6f, 0f), metal),
                    Item(cube, floatArrayOf(0.54f, 0.09f, 0.09f), floatArrayOf(0f, 0.97f + up * 1.3f, 0f), metal),
                    Item(cube, floatArrayOf(0.07f, 0.16f, 0.03f), floatArrayOf(0f, -0.38f, -0.3f), Color.rgb(20, 20, 28)),
                ), cx, cy, s, 0.5f * sin(t * 0.7f), 0.2f)
            }
            16 -> { // people: a crowd of figures popping in (users, customers, households...)
                val items = ArrayList<Item>()
                var k = 0
                for (r in 0 until 3) for (q in 0 until 5) {
                    val pop = ((lt * 4 - k * 0.3)).coerceIn(0.0, 1.0).toFloat(); val col = if (k % 4 == 0) a2 else a1; k++
                    if (pop <= 0f) continue
                    val x = -1.6f + q * 0.8f + (if (r == 1) 0.4f else 0f); val z = -0.6f + r * 0.7f
                    items += Item(sphere, floatArrayOf(0.15f * pop, 0.15f * pop, 0.15f * pop), floatArrayOf(x, -0.05f, z), Color.rgb(240, 220, 200))
                    items += Item(sphere, floatArrayOf(0.22f * pop, 0.32f * pop, 0.18f * pop), floatArrayOf(x, -0.5f, z), col)
                }
                render(c, items, cx, cy, s, 0.3f * sin(t * 0.6f), 0.35f, edges = false)
            }
            17, 18 -> { // trend: bars climbing (or falling) with a bright 3D trend line and arrow
                val upTrend = shot % SHOTS.size == 17
                val n = 5
                val hs = (0 until n).map { k -> (if (upTrend) 0.35f + k * 0.32f else 1.65f - k * 0.32f) * intro }
                val yw = 0.5f + 0.15f * sin(t * 0.6f); val pitch = 0.3f
                val col = if (upTrend) Color.rgb(46, 220, 120) else Color.rgb(255, 82, 82)
                val items = hs.mapIndexed { k, h -> Item(cube, floatArrayOf(0.18f, h / 2, 0.18f), floatArrayOf(-1.2f + k * 0.6f, -0.9f + h / 2, 0f), if (k == n - 1) col else shadeColor(a1, 0.8f)) } +
                    Item(cube, floatArrayOf(1.6f, 0.04f, 0.5f), floatArrayOf(0f, -0.94f, 0f), Color.rgb(70, 74, 92))
                render(c, items, cx, cy, s, yw, pitch)
                val tops = hs.mapIndexed { k, h -> project(floatArrayOf(-1.2f + k * 0.6f, -0.9f + h + 0.25f, -0.3f), cx, cy, s, yw, pitch) }
                val shown = ((lt / 1.2).coerceIn(0.0, 1.0) * (n - 1)).toFloat()
                edge.color = col; edge.strokeWidth = s * 0.06f; edge.strokeCap = Paint.Cap.ROUND
                var last = tops[0]
                for (k in 1 until n) { if (k - 1 > shown) break; val f = (shown - (k - 1)).coerceIn(0f, 1f)
                    val x = last[0] + (tops[k][0] - last[0]) * f; val y = last[1] + (tops[k][1] - last[1]) * f
                    c.drawLine(last[0], last[1], x, y, edge); if (f < 1f) { last = floatArrayOf(x, y); break }; last = tops[k] }
                edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f
                if (shown >= n - 1.01f) { // arrow head
                    val a = tops[n - 1]; val b = tops[n - 2]; val ang = kotlin.math.atan2(a[1] - b[1], a[0] - b[0]); val L = s * 0.32f
                    path.reset(); path.moveTo(a[0] + cos(ang) * L * 0.6f, a[1] + sin(ang) * L * 0.6f)
                    path.lineTo(a[0] + cos(ang + 2.5f) * L, a[1] + sin(ang + 2.5f) * L); path.lineTo(a[0] + cos(ang - 2.5f) * L, a[1] + sin(ang - 2.5f) * L); path.close()
                    fill.shader = null; fill.color = col; c.drawPath(path, fill)
                }
            }
            19 -> { // city skyline rising (companies, business, cities)
                val hs = floatArrayOf(0.9f, 1.5f, 1.1f, 2.0f, 1.3f, 0.8f, 1.6f)
                val items = hs.mapIndexed { k, h0 -> val grow = ((lt * 2.2 - k * 0.15)).coerceIn(0.0, 1.0).toFloat(); val h = (h0 * grow).coerceAtLeast(0.02f)
                    Item(cube, floatArrayOf(0.2f, h / 2, 0.2f), floatArrayOf(-1.35f + k * 0.45f, -0.95f + h / 2, if (k % 2 == 0) 0f else 0.35f), if (k == 3) a2 else shadeColor(a1, 0.6f + 0.06f * k)) } +
                    Item(cube, floatArrayOf(1.7f, 0.04f, 0.7f), floatArrayOf(0f, -0.97f, 0.15f), Color.rgb(60, 64, 80))
                render(c, items, cx, cy + s * 0.2f, s * 0.85f, 0.45f + 0.2f * sin(t * 0.5f), 0.32f)
            }
            20 -> { // light bulb switching on (an idea, an invention)
                val on = ((lt - 0.4) / 0.3).coerceIn(0.0, 1.0).toFloat()
                val warm = Color.rgb(255, 214, 90)
                if (on > 0f) { glow(c, cx, cy - s * 0.25f, s * (1.8f + 0.15f * sin(t * 6f)), warm)
                    edge.color = Color.argb((160 * on).toInt(), 255, 220, 120); edge.strokeWidth = s * 0.04f
                    for (k in 0 until 10) { val a = k * PI.toFloat() / 5 + t * 0.3f; c.drawLine(cx + cos(a) * s * 1.05f, cy - s * 0.25f + sin(a) * s * 1.05f, cx + cos(a) * s * 1.4f, cy - s * 0.25f + sin(a) * s * 1.4f, edge) }
                    edge.strokeWidth = 1.2f }
                val glass = if (on > 0.5f) Color.rgb(255, 236, 160) else Color.rgb(150, 155, 170)
                render(c, listOf(
                    Item(sphere, floatArrayOf(0.72f, 0.78f, 0.72f), floatArrayOf(0f, 0.25f, 0f), glass),
                    Item(coin, floatArrayOf(0.34f, 0.1f, 0.34f), floatArrayOf(0f, -0.62f, 0f), Color.rgb(170, 175, 185)),
                    Item(coin, floatArrayOf(0.32f, 0.1f, 0.32f), floatArrayOf(0f, -0.82f, 0f), Color.rgb(140, 145, 155)),
                    Item(coin, floatArrayOf(0.22f, 0.08f, 0.22f), floatArrayOf(0f, -1.0f, 0f), Color.rgb(60, 62, 72)),
                ), cx, cy, s, t * 0.6f, 0.2f, edges = false)
            }
            21 -> { // scales of justice tipping between A and B: the viewer is the judge
                glow(c, cx, cy, s * 1.7f, a1)
                val tilt = 0.22f * sin(t * 1.6f)
                val metal = Color.rgb(214, 180, 90)
                val ends = listOf(-1.25f, 1.25f).map { x -> floatArrayOf(x * cos(tilt), 0.85f + x * sin(tilt)) }
                val items = arrayListOf(
                    Item(cube, floatArrayOf(0.06f, 0.9f, 0.06f), floatArrayOf(0f, -0.05f, 0f), metal),
                    Item(coin, floatArrayOf(0.5f, 0.07f, 0.5f), floatArrayOf(0f, -0.98f, 0f), metal),
                    Item(sphere, floatArrayOf(0.11f, 0.11f, 0.11f), floatArrayOf(0f, 0.92f, 0f), metal),
                )
                for (k in 0..1) items += Item(coin, floatArrayOf(0.48f, 0.05f, 0.48f), floatArrayOf(ends[k][0], ends[k][1] - 0.85f, 0f), if (k == 0) a1 else a2)
                render(c, items, cx, cy, s, 0.15f * sin(t * 0.5f), 0.32f, edges = false)
                // the beam and the chains, then the A / B on the pans
                val pv = project(floatArrayOf(0f, 0.85f, 0f), cx, cy, s, 0.15f * sin(t * 0.5f), 0.32f)
                edge.strokeCap = Paint.Cap.ROUND
                for (k in 0..1) {
                    val top = project(floatArrayOf(ends[k][0], ends[k][1], 0f), cx, cy, s, 0.15f * sin(t * 0.5f), 0.32f)
                    val pan = project(floatArrayOf(ends[k][0], ends[k][1] - 0.85f, 0f), cx, cy, s, 0.15f * sin(t * 0.5f), 0.32f)
                    edge.color = metal; edge.strokeWidth = s * 0.07f; c.drawLine(pv[0], pv[1], top[0], top[1], edge)
                    edge.strokeWidth = s * 0.02f
                    c.drawLine(top[0], top[1], pan[0] - s * 0.4f, pan[1], edge); c.drawLine(top[0], top[1], pan[0] + s * 0.4f, pan[1], edge)
                    textPaint.shader = null; textPaint.style = Paint.Style.FILL; textPaint.textSize = s * 0.42f; textPaint.color = Color.WHITE
                    c.drawText(if (k == 0) "A" else "B", pan[0], pan[1] - s * 0.12f, textPaint)
                }
                edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f
            }
            22 -> { // neural network: three layers, signals pulsing along the links
                val layers = listOf(4, 5, 3)
                val nodes = layers.flatMapIndexed { L, n -> (0 until n).map { k -> floatArrayOf(-1.5f + L * 1.5f, (k - (n - 1) / 2f) * 0.55f, 0f) } }
                val yw = 0.35f * sin(t * 0.5f); val pt = 0.15f
                val pr = nodes.map { project(it, cx, cy, s, yw, pt) }
                var base = 0
                for (L in 0 until layers.size - 1) {
                    val a0 = base; val b0 = base + layers[L]
                    for (i in 0 until layers[L]) for (j in 0 until layers[L + 1]) {
                        val a = pr[a0 + i]; val b = pr[b0 + j]
                        edge.color = Color.argb(70, Color.red(a1), Color.green(a1), Color.blue(a1)); edge.strokeWidth = 2f
                        c.drawLine(a[0], a[1], b[0], b[1], edge)
                        val f = ((t * 0.9f + i * 0.17f + j * 0.29f + L * 0.5f) % 1f)
                        fill.shader = null; fill.color = Color.WHITE
                        if ((i + j) % 2 == 0) c.drawCircle(a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, s * 0.035f, fill)
                    }
                    base += layers[L]
                }
                edge.strokeWidth = 1.2f
                render(c, nodes.mapIndexed { k, n -> val pulse = 0.17f + 0.04f * sin(t * 4 + k)
                    Item(sphere, floatArrayOf(pulse, pulse, pulse), n, if (k >= nodes.size - 3) a2 else a1) }, cx, cy, s, yw, pt, edges = false)
            }
            23 -> { // AI chip: die on a package, pins all round, light running along the circuit traces
                val yw = 0.5f + 0.2f * sin(t * 0.5f); val pt = 0.75f
                glow(c, cx, cy, s * 1.7f, a1)
                val items = arrayListOf(Item(cube, floatArrayOf(1.05f, 0.08f, 1.05f), floatArrayOf(0f, 0f, 0f), Color.rgb(30, 34, 44)),
                    Item(cube, floatArrayOf(0.5f, 0.1f, 0.5f), floatArrayOf(0f, 0.12f, 0f), shadeColor(a1, 0.85f)))
                for (k in 0 until 7) { val o = -0.9f + k * 0.3f
                    items += Item(cube, floatArrayOf(0.05f, 0.03f, 0.12f), floatArrayOf(o, -0.02f, 1.15f), Color.rgb(205, 180, 110))
                    items += Item(cube, floatArrayOf(0.05f, 0.03f, 0.12f), floatArrayOf(o, -0.02f, -1.15f), Color.rgb(205, 180, 110))
                    items += Item(cube, floatArrayOf(0.12f, 0.03f, 0.05f), floatArrayOf(1.15f, -0.02f, o), Color.rgb(205, 180, 110))
                    items += Item(cube, floatArrayOf(0.12f, 0.03f, 0.05f), floatArrayOf(-1.15f, -0.02f, o), Color.rgb(205, 180, 110)) }
                render(c, items, cx, cy, s, yw, pt, edges = false)
                edge.strokeWidth = s * 0.025f
                for (k in 0 until 8) { val ang = k * PI.toFloat() / 4
                    val a = project(floatArrayOf(0.55f * cos(ang), 0.09f, 0.55f * sin(ang)), cx, cy, s, yw, pt)
                    val b = project(floatArrayOf(1.0f * cos(ang), 0.09f, 1.0f * sin(ang)), cx, cy, s, yw, pt)
                    edge.color = withA(a2, 120); c.drawLine(a[0], a[1], b[0], b[1], edge)
                    val f = (t * 1.2f + k * 0.13f) % 1f; fill.shader = null; fill.color = Color.WHITE
                    c.drawCircle(a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, s * 0.04f, fill) }
                edge.strokeWidth = 1.2f
            }
            24 -> { // data-centre server racks with blinking lights
                val yw = 0.45f + 0.15f * sin(t * 0.4f); val pt = 0.2f
                val items = (0 until 3).map { k -> Item(cube, floatArrayOf(0.38f, 1.0f, 0.5f), floatArrayOf(-0.9f + k * 0.9f, 0f, 0f), Color.rgb(32, 36, 48)) }
                render(c, items, cx, cy, s, yw, pt)
                fill.shader = null
                for (k in 0 until 3) for (r in 0 until 9) for (q in 0 until 3) {
                    val on = sin(t * (3 + q) + r * 1.7f + k * 2.3f) > 0.1f
                    val pp = project(floatArrayOf(-0.9f + k * 0.9f - 0.2f + q * 0.2f, 0.85f - r * 0.21f, -0.51f), cx, cy, s, yw, pt)
                    fill.color = if (on) (if ((r + q) % 4 == 0) a2 else Color.rgb(60, 255, 140)) else Color.rgb(40, 60, 50)
                    c.drawCircle(pp[0], pp[1], pp[3] * 0.03f, fill)
                }
            }
            25 -> { // cloud with data cubes rising into it
                glow(c, cx, cy - s * 0.4f, s * 1.8f, a1)
                for (k in 0 until 6) { val f = ((t * 0.6f + k / 6f) % 1f)
                    render(c, listOf(Item(cube, floatArrayOf(0.1f, 0.1f, 0.1f), floatArrayOf(-0.75f + (k % 3) * 0.75f, -1.3f + f * 1.5f, 0f), if (k % 2 == 0) a1 else a2, spin = t * 2 + k)), cx, cy, s, 0f, 0.2f, alpha = (255 * (1 - f)).toInt()) }
                val white = Color.rgb(236, 240, 248)
                render(c, listOf(Item(sphere, floatArrayOf(0.55f, 0.5f, 0.5f), floatArrayOf(-0.6f, 0.4f, 0f), white),
                    Item(sphere, floatArrayOf(0.75f, 0.7f, 0.6f), floatArrayOf(0.05f, 0.6f, 0f), white),
                    Item(sphere, floatArrayOf(0.55f, 0.5f, 0.5f), floatArrayOf(0.7f, 0.4f, 0f), white),
                    Item(cube, floatArrayOf(1.1f, 0.25f, 0.45f), floatArrayOf(0.05f, 0.2f, 0f), white)), cx, cy, s, 0.2f * sin(t * 0.5f), 0.15f, edges = false)
            }
            26 -> { // robot head turning, eyes glowing and blinking
                val metal = Color.rgb(196, 202, 214)
                val blink = if ((t % 2.6f) < 0.12f) 0.15f else 1f
                val turn = 0.6f * sin(t * 0.8f)
                glow(c, cx, cy, s * 1.6f, a1)
                render(c, listOf(Item(cube, floatArrayOf(0.7f, 0.55f, 0.6f), floatArrayOf(0f, 0.25f, 0f), metal),
                    Item(cube, floatArrayOf(0.22f, 0.15f, 0.22f), floatArrayOf(0f, -0.42f, 0f), Color.rgb(90, 96, 110)),
                    Item(cube, floatArrayOf(0.85f, 0.35f, 0.5f), floatArrayOf(0f, -0.9f, 0f), shadeColor(a1, 0.7f)),
                    Item(cube, floatArrayOf(0.03f, 0.22f, 0.03f), floatArrayOf(0f, 1.0f, 0f), metal),
                    Item(sphere, floatArrayOf(0.09f, 0.09f, 0.09f), floatArrayOf(0f, 1.25f, 0f), a2),
                    Item(cube, floatArrayOf(0.5f, 0.16f, 0.04f), floatArrayOf(0f, 0.35f, -0.6f), Color.rgb(16, 18, 26)),
                    Item(cube, floatArrayOf(0.3f, 0.03f, 0.03f), floatArrayOf(0f, 0f, -0.62f), a2)), cx, cy, s, turn, 0.12f, edges = false)
                // glowing eyes on the visor, drawn on top so both always show
                for (ex in listOf(-0.24f, 0.24f)) { val e = project(floatArrayOf(ex, 0.35f, -0.66f), cx, cy, s, turn, 0.12f)
                    fill.shader = RadialGradient(e[0], e[1], e[3] * 0.2f, Color.WHITE, withA(a1, 0), Shader.TileMode.CLAMP); c.drawCircle(e[0], e[1], e[3] * 0.2f, fill)
                    fill.shader = null; fill.color = a1; c.save(); c.scale(1f, blink, e[0], e[1]); c.drawCircle(e[0], e[1], e[3] * 0.08f, fill); c.restore() }
            }
            27 -> { // chat: message bubbles stacking up, the last one typing
                val items = ArrayList<Item>()
                val n = (1 + lt * 1.4).toInt().coerceAtMost(3)
                for (k in 0 until n) { val left = k % 2 == 0; val y = 0.7f - (n - 1 - k) * 0.0f - k * 0.62f + (n - 1) * 0.31f
                    items += Item(cube, floatArrayOf(0.85f, 0.24f, 0.08f), floatArrayOf(if (left) -0.35f else 0.35f, y, 0f), if (left) Color.rgb(54, 58, 72) else a1)
                    items += Item(cube, floatArrayOf(0.08f, 0.08f, 0.08f), floatArrayOf(if (left) -1.1f else 1.1f, y - 0.2f, 0f), if (left) Color.rgb(54, 58, 72) else a1) }
                render(c, items, cx, cy, s, 0.3f * sin(t * 0.6f), 0.1f)
                val ly = 0.7f - (n - 1) * 0.62f + (n - 1) * 0.31f; val left = (n - 1) % 2 == 0
                fill.shader = null; fill.color = Color.WHITE
                for (d in 0..2) { val pp = project(floatArrayOf((if (left) -0.35f else 0.35f) - 0.3f + d * 0.3f, ly + 0.06f * sin(t * 8 - d), -0.1f), cx, cy, s, 0.3f * sin(t * 0.6f), 0.1f)
                    c.drawCircle(pp[0], pp[1], pp[3] * 0.07f, fill) }
            }
            28 -> { // laptop with code typing on its screen
                val yw = 0.45f * sin(t * 0.4f) + 0.2f; val pt = 0.3f
                render(c, listOf(Item(cube, floatArrayOf(1.1f, 0.05f, 0.72f), floatArrayOf(0f, -0.6f, -0.2f), Color.rgb(170, 176, 188)),
                    Item(cube, floatArrayOf(1.1f, 0.72f, 0.04f), floatArrayOf(0f, 0.15f, 0.52f), Color.rgb(36, 40, 52))), cx, cy, s, yw, pt)
                fun scr(u: Float, v: Float) = project(floatArrayOf(-1.0f + 2f * u, 0.8f - 1.3f * v, 0.47f), cx, cy, s, yw, pt)
                val shown = (lt * 7).toInt()
                edge.strokeWidth = s * 0.05f; edge.strokeCap = Paint.Cap.ROUND
                for (k in 0 until minOf(9, shown)) { val ind = listOf(0f, 0.08f, 0.16f, 0.16f, 0.08f, 0.16f, 0.24f, 0.08f, 0f)[k]
                    val len = 0.25f + ((k * 37) % 50) / 100f
                    val a = scr(0.08f + ind, 0.08f + k * 0.1f); val b = scr((0.08f + ind + len).coerceAtMost(0.92f), 0.08f + k * 0.1f)
                    edge.color = listOf(a1, a2, Color.rgb(140, 230, 140), Color.WHITE)[k % 4]; c.drawLine(a[0], a[1], b[0], b[1], edge) }
                edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f
            }
            29 -> { // wireless signal: rings rippling out from a beacon, strength bars filling
                glow(c, cx, cy, s * 1.4f, a1)
                for (k in 0 until 3) { val f = ((t * 0.7f + k / 3f) % 1f)
                    render(c, listOf(Item(ring, floatArrayOf(0.25f + f * 0.9f, 1f, 0.25f + f * 0.9f), floatArrayOf(0f, 0f, 0f), a1)), cx, cy, s, 0f, 1.15f, alpha = (255 * (1 - f)).toInt(), edges = false) }
                render(c, listOf(Item(sphere, floatArrayOf(0.22f, 0.22f, 0.22f), floatArrayOf(0f, 0f, 0f), a2)), cx, cy, s, 0f, 0f, edges = false)
                val bars = (1 + (t * 2).toInt() % 4)
                render(c, (0 until 4).map { k -> Item(cube, floatArrayOf(0.09f, 0.1f + k * 0.1f, 0.09f), floatArrayOf(1.35f + k * 0.25f, -0.9f + 0.1f + k * 0.1f, 0f), if (k < bars) a2 else Color.rgb(60, 64, 78)) }, cx, cy, s, 0.3f, 0.2f)
            }
            30 -> { // blockchain: blocks linked in a chain, verified one after another
                val items = ArrayList<Item>(); val n = 5
                for (k in 0 until n) { val ok = lt * 1.5 > k
                    items += Item(cube, floatArrayOf(0.25f, 0.25f, 0.25f), floatArrayOf(-1.6f + k * 0.8f, 0.08f * sin(t * 2 + k), 0f), if (ok) a2 else Color.rgb(64, 68, 84), spin = 0.3f * sin(t + k))
                    if (k < n - 1) items += Item(cube, floatArrayOf(0.15f, 0.04f, 0.04f), floatArrayOf(-1.2f + k * 0.8f, 0f, 0f), Color.rgb(180, 186, 200)) }
                glow(c, cx, cy, s * 1.6f, a2)
                render(c, items, cx, cy, s, 0.4f + 0.15f * sin(t * 0.5f), 0.35f)
            }
            31 -> { // computer vision: an eye looking around, a scan line sweeping
                glow(c, cx, cy, s * 1.6f, a1)
                render(c, listOf(Item(sphere, floatArrayOf(0.95f, 0.95f, 0.95f), floatArrayOf(0f, 0f, 0f), Color.rgb(238, 240, 246))), cx, cy, s, t * 0.2f, 0.1f, edges = false)
                val lx = 0.38f * sin(t * 1.1f); val ly = 0.18f * sin(t * 0.7f)
                val pp = project(floatArrayOf(lx, ly, -0.9f), cx, cy, s, 0f, 0f)
                fill.shader = RadialGradient(pp[0], pp[1], pp[3] * 0.42f, a1, shadeColor(a1, 0.4f), Shader.TileMode.CLAMP)
                c.drawCircle(pp[0], pp[1], pp[3] * 0.4f, fill); fill.shader = null
                fill.color = Color.rgb(8, 8, 12); c.drawCircle(pp[0], pp[1], pp[3] * 0.18f, fill)
                fill.color = Color.WHITE; c.drawCircle(pp[0] - pp[3] * 0.1f, pp[1] - pp[3] * 0.1f, pp[3] * 0.06f, fill)
                val sy = cy + s * 1.2f * sin(t * 1.4f)
                edge.color = withA(a2, 200); edge.strokeWidth = s * 0.03f; c.drawLine(cx - s * 1.5f, sy, cx + s * 1.5f, sy, edge); edge.strokeWidth = 1.2f
            }
            32 -> { // VR headset turning
                val yw = 0.7f * sin(t * 0.6f)
                glow(c, cx, cy, s * 1.6f, a1)
                render(c, listOf(Item(cube, floatArrayOf(0.95f, 0.45f, 0.42f), floatArrayOf(0f, 0f, 0f), Color.rgb(230, 232, 238)),
                    Item(cube, floatArrayOf(0.9f, 0.38f, 0.04f), floatArrayOf(0f, 0f, -0.44f), Color.rgb(14, 16, 24)),
                    Item(cube, floatArrayOf(0.7f, 0.06f, 0.035f), floatArrayOf(0f, 0.12f, -0.46f), withA(a1, 255)),
                    Item(cube, floatArrayOf(0.05f, 0.12f, 0.6f), floatArrayOf(-0.98f, 0f, 0.5f), Color.rgb(60, 64, 76)),
                    Item(cube, floatArrayOf(0.05f, 0.12f, 0.6f), floatArrayOf(0.98f, 0f, 0.5f), Color.rgb(60, 64, 76))), cx, cy, s, yw, 0.15f)
            }
            33 -> { // battery charging up
                val level = ((lt / 2.0) % 1.0).toFloat()
                val col = if (level > 0.6f) Color.rgb(46, 220, 120) else if (level > 0.3f) Color.rgb(255, 196, 60) else Color.rgb(255, 82, 82)
                render(c, listOf(Item(coin, floatArrayOf(0.5f, (0.95f * level).coerceAtLeast(0.03f), 0.5f), floatArrayOf(0f, -0.95f + 0.95f * level, 0f), col)), cx, cy, s, t * 0.4f, 0.25f, edges = false)
                render(c, listOf(Item(coin, floatArrayOf(0.56f, 1.0f, 0.56f), floatArrayOf(0f, 0f, 0f), Color.rgb(150, 170, 200)),
                    Item(coin, floatArrayOf(0.2f, 0.08f, 0.2f), floatArrayOf(0f, 1.06f, 0f), Color.rgb(170, 176, 188))), cx, cy, s, t * 0.4f, 0.25f, alpha = 90, edges = false)
                path.reset(); val bx = cx; val by = cy
                path.moveTo(bx + s * 0.1f, by - s * 0.5f); path.lineTo(bx - s * 0.2f, by + s * 0.05f); path.lineTo(bx + s * 0.02f, by + s * 0.05f)
                path.lineTo(bx - s * 0.1f, by + s * 0.5f); path.lineTo(bx + s * 0.22f, by - s * 0.08f); path.lineTo(bx, by - s * 0.08f); path.close()
                fill.shader = null; fill.color = Color.WHITE; c.drawPath(path, fill)
            }
            34 -> { // search: a magnifier sweeping over a row of pages
                val mx = 1.1f * sin(t * 0.9f)
                render(c, (0 until 5).map { k -> Item(cube, floatArrayOf(0.22f, 0.3f, 0.02f), floatArrayOf(-1.2f + k * 0.6f, -0.4f, 0.2f), if (kotlin.math.abs(-1.2f + k * 0.6f - mx) < 0.3f) a2 else Color.rgb(220, 224, 232)) }, cx, cy, s, 0f, 0.1f)
                val lc = project(floatArrayOf(mx, -0.3f, -0.4f), cx, cy, s, 0f, 0f)
                fill.shader = null; fill.color = Color.argb(60, 200, 230, 255); c.drawCircle(lc[0], lc[1], lc[3] * 0.62f, fill)
                render(c, listOf(Item(lens, floatArrayOf(0.88f, 0.88f, 0.88f), floatArrayOf(0f, 0f, 0f), a1)), lc[0], lc[1], lc[3], 0f, 1.5f, edges = false)
                edge.color = shadeColor(a1, 0.7f); edge.strokeWidth = s * 0.14f; edge.strokeCap = Paint.Cap.ROUND
                c.drawLine(lc[0] + lc[3] * 0.5f, lc[1] + lc[3] * 0.5f, lc[0] + lc[3] * 1.05f, lc[1] + lc[3] * 1.05f, edge)
                edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f
            }
            35 -> { // gears turning together (process, workflow)
                glow(c, cx, cy, s * 1.6f, a1)
                gear(c, cx - s * 0.62f, cy + s * 0.1f, s * 0.75f, 12, t * 1.0f, a1)
                gear(c, cx + s * 0.62f, cy - s * 0.45f, s * 0.52f, 8, -t * 1.5f + 0.2f, a2)
                gear(c, cx + s * 0.7f, cy + s * 0.75f, s * 0.42f, 7, -t * 1.75f, shadeColor(a1, 0.75f))
            }
            36 -> { // quantum: a Bloch sphere with its state arrow precessing
                glow(c, cx, cy, s * 1.6f, a1)
                render(c, listOf(Item(sphere, floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 0f), shadeColor(a1, 0.5f))), cx, cy, s, t * 0.3f, 0.3f, alpha = 70)
                render(c, listOf(Item(ring, floatArrayOf(0.58f, 1f, 0.58f), floatArrayOf(0f, 0f, 0f), a2)), cx, cy, s, t * 0.3f, 0.3f, edges = false)
                val o = project(floatArrayOf(0f, 0f, 0f), cx, cy, s, t * 0.3f, 0.3f)
                for (ax in listOf(floatArrayOf(0f, 1.2f, 0f), floatArrayOf(0f, -1.2f, 0f))) { val q = project(ax, cx, cy, s, t * 0.3f, 0.3f)
                    edge.color = Color.argb(140, 255, 255, 255); edge.strokeWidth = 2f; c.drawLine(o[0], o[1], q[0], q[1], edge) }
                val th = 0.8f + 0.3f * sin(t * 0.7f); val ph = t * 1.6f
                val tip = project(floatArrayOf(sin(th) * cos(ph), cos(th), sin(th) * sin(ph)), cx, cy, s, t * 0.3f, 0.3f)
                edge.color = Color.WHITE; edge.strokeWidth = s * 0.04f; c.drawLine(o[0], o[1], tip[0], tip[1], edge); edge.strokeWidth = 1.2f
                fill.shader = null; fill.color = a2; c.drawCircle(tip[0], tip[1], s * 0.09f, fill)
            }
            37 -> { // data stream: digits flowing in perspective into a glowing core
                textPaint.shader = null; textPaint.style = Paint.Style.FILL
                for (k in 0 until 40) { val ang = k * 2.39996f; val f = ((t * 0.5f + (k * 0.6180339f) % 1f) % 1f)
                    val r = 2.2f * (1 - f)
                    val pp = project(floatArrayOf(r * cos(ang), r * sin(ang) * 0.6f, r * sin(ang) * 0.5f), cx, cy, s, 0f, 0f)
                    textPaint.textSize = pp[3] * 0.32f; textPaint.color = withA(if (k % 3 == 0) a2 else a1, (60 + 195 * f).toInt())
                    c.drawText(if ((k + (t * 3).toInt()) % 2 == 0) "1" else "0", pp[0], pp[1], textPaint) }
                glow(c, cx, cy, s * 1.2f, a1)
                render(c, listOf(Item(cube, floatArrayOf(0.35f, 0.35f, 0.35f), floatArrayOf(0f, 0f, 0f), a1, spin = t * 1.5f)), cx, cy, s, 0.6f, 0.5f)
            }
            38 -> { // brain: two lobes of nodes with sparks running between them
                glow(c, cx, cy, s * 1.7f, a1)
                val pink = Color.rgb(242, 160, 190)
                // Two wide hemispheres side by side (seen a little from above), the cerebellum tucked behind.
                render(c, listOf(Item(sphere, floatArrayOf(0.62f, 0.55f, 1.0f), floatArrayOf(-0.38f, 0.05f, 0f), pink),
                    Item(sphere, floatArrayOf(0.62f, 0.55f, 1.0f), floatArrayOf(0.38f, 0.05f, 0f), mix(pink, Color.WHITE, 0.15f)),
                    Item(sphere, floatArrayOf(0.5f, 0.28f, 0.35f), floatArrayOf(0f, -0.38f, 0.62f), shadeColor(pink, 0.8f))), cx, cy, s, 0.5f * sin(t * 0.6f), 0.45f, edges = false)
                fill.shader = null
                for (k in 0 until 10) { val a = t * 2.2f + k * 0.63f
                    val p = project(floatArrayOf(0.85f * cos(a) * (if (k % 2 == 0) 1 else -1), 0.1f + 0.55f * sin(a * 1.3f), -0.8f), cx, cy, s, 0f, 0f)
                    fill.color = if (k % 3 == 0) a2 else Color.WHITE; c.drawCircle(p[0], p[1], s * 0.045f, fill) }
            }
            39 -> { // heart beating
                val beat = 1f + 0.12f * kotlin.math.max(0f, sin(t * 7f)).let { it * it * it }
                val red = Color.rgb(235, 52, 72)
                glow(c, cx, cy, s * 1.6f * beat, red)
                render(c, listOf(Item(sphere, floatArrayOf(0.55f * beat, 0.55f * beat, 0.5f * beat), floatArrayOf(-0.4f, 0.3f, 0f), red),
                    Item(sphere, floatArrayOf(0.55f * beat, 0.55f * beat, 0.5f * beat), floatArrayOf(0.4f, 0.3f, 0f), red),
                    Item(crystal, floatArrayOf(0.78f * beat, 0.85f * beat, 0.5f * beat), floatArrayOf(0f, -0.25f, 0f), shadeColor(red, 0.9f))), cx, cy, s, 0.35f * sin(t * 0.7f), 0.1f, edges = false)
                edge.color = withA(a1, 220); edge.strokeWidth = s * 0.04f
                path.reset(); val y = cy + s * 1.35f; path.moveTo(cx - s * 1.6f, y)
                for (q in listOf(-0.8f to 0f, -0.5f to -0.5f, -0.35f to 0.4f, -0.2f to 0f, 1.6f to 0f)) path.lineTo(cx + s * q.first, y + s * q.second)
                c.drawPath(path, edge); edge.strokeWidth = 1.2f
            }
            40 -> { // car driving, wheels spinning, road lines rushing past
                val body = a1; val dark = Color.rgb(24, 26, 34)
                edge.color = Color.argb(150, 255, 255, 255); edge.strokeWidth = s * 0.04f
                for (k in 0 until 5) { val x = cx + (((k * 0.6f - t * 1.8f) % 3f + 3f) % 3f - 1.5f) * s * 1.4f; c.drawLine(x, cy + s * 0.75f, x + s * 0.35f, cy + s * 0.75f, edge) }
                edge.strokeWidth = 1.2f
                val bob = 0.02f * sin(t * 18f)
                render(c, listOf(Item(cube, floatArrayOf(1.2f, 0.25f, 0.5f), floatArrayOf(0f, -0.1f + bob, 0f), body),
                    Item(cube, floatArrayOf(0.65f, 0.22f, 0.45f), floatArrayOf(-0.1f, 0.35f + bob, 0f), mix(body, Color.WHITE, 0.25f)),
                    Item(cube, floatArrayOf(0.55f, 0.16f, 0.46f), floatArrayOf(-0.1f, 0.36f + bob, 0f), Color.rgb(30, 40, 60)),
                    Item(coin, floatArrayOf(0.28f, 0.1f, 0.28f), floatArrayOf(-0.75f, -0.38f, 0.52f), dark, spin = t * 9),
                    Item(coin, floatArrayOf(0.28f, 0.1f, 0.28f), floatArrayOf(0.75f, -0.38f, 0.52f), dark, spin = t * 9),
                    Item(coin, floatArrayOf(0.28f, 0.1f, 0.28f), floatArrayOf(-0.75f, -0.38f, -0.52f), dark),
                    Item(coin, floatArrayOf(0.28f, 0.1f, 0.28f), floatArrayOf(0.75f, -0.38f, -0.52f), dark)), cx, cy, s, 0.5f + 0.1f * sin(t * 0.5f), 0.25f, edges = false)
            }
            41 -> { // airplane banking across the sky with a contrail
                val roll = 0.25f * sin(t * 0.9f); val x = 0.4f * sin(t * 0.5f)
                edge.color = Color.argb(110, 255, 255, 255); edge.strokeWidth = s * 0.06f
                c.drawLine(cx - s * 2f, cy + s * 0.25f, cx + x * s - s * 0.9f, cy + s * 0.05f, edge); edge.strokeWidth = 1.2f
                val white = Color.rgb(236, 240, 246)
                render(c, listOf(Item(sphere, floatArrayOf(1.2f, 0.2f, 0.2f), floatArrayOf(x, roll * 0.2f, 0f), white),
                    Item(cube, floatArrayOf(0.25f, 0.03f, 1.15f), floatArrayOf(x + 0.05f, 0f, 0f), a1),
                    Item(cube, floatArrayOf(0.12f, 0.03f, 0.4f), floatArrayOf(x - 1.0f, 0.05f, 0f), a1),
                    Item(cube, floatArrayOf(0.14f, 0.25f, 0.03f), floatArrayOf(x - 1.0f, 0.22f, 0f), a2)), cx, cy, s, 0.6f, 0.35f + roll, edges = false)
            }
            42 -> { // house: walls rise, the roof drops on, windows light up
                val grow = ((lt / 0.8)).coerceIn(0.0, 1.0).toFloat(); val roofIn = ((lt - 0.6) / 0.4).coerceIn(0.0, 1.0).toFloat()
                val wall = Color.rgb(236, 226, 210)
                val items = arrayListOf(Item(cube, floatArrayOf(0.8f, 0.55f * grow + 0.01f, 0.6f), floatArrayOf(0f, -0.95f + 0.55f * grow, 0f), wall),
                    Item(cube, floatArrayOf(1.6f, 0.04f, 1.1f), floatArrayOf(0f, -0.98f, 0f), Color.rgb(70, 130, 80)))
                if (roofIn > 0f) items += Item(crystal, floatArrayOf(0.95f, 0.45f, 0.75f), floatArrayOf(0f, 0.35f + (1 - roofIn) * 1.2f, 0f), a2)
                if (lt > 1.2) { items += Item(cube, floatArrayOf(0.14f, 0.14f, 0.02f), floatArrayOf(-0.38f, -0.3f, -0.61f), Color.rgb(255, 214, 90))
                    items += Item(cube, floatArrayOf(0.14f, 0.14f, 0.02f), floatArrayOf(0.38f, -0.3f, -0.61f), Color.rgb(255, 214, 90))
                    items += Item(cube, floatArrayOf(0.13f, 0.25f, 0.02f), floatArrayOf(0f, -0.65f, -0.61f), Color.rgb(110, 70, 40)) }
                render(c, items, cx, cy, s, 0.55f + 0.15f * sin(t * 0.4f), 0.3f, edges = false)
            }
            43 -> { // trophy rising with sparkles
                val gold = Color.rgb(255, 196, 60)
                glow(c, cx, cy - s * 0.3f, s * 1.8f, gold)
                render(c, listOf(Item(sphere, floatArrayOf(0.6f, 0.55f, 0.6f), floatArrayOf(0f, 0.35f, 0f), gold),
                    Item(coin, floatArrayOf(0.62f, 0.05f, 0.62f), floatArrayOf(0f, 0.85f, 0f), mix(gold, Color.WHITE, 0.2f)),
                    Item(cube, floatArrayOf(0.08f, 0.3f, 0.08f), floatArrayOf(0f, -0.4f, 0f), gold),
                    Item(cube, floatArrayOf(0.45f, 0.12f, 0.45f), floatArrayOf(0f, -0.8f, 0f), Color.rgb(60, 40, 30)),
                    Item(ring, floatArrayOf(0.17f, 1f, 0.17f), floatArrayOf(-0.62f, 0.4f, 0f), gold),
                    Item(ring, floatArrayOf(0.17f, 1f, 0.17f), floatArrayOf(0.62f, 0.4f, 0f), gold)), cx, cy, s, t * 0.7f, 0.2f, edges = false)
                fill.shader = null; fill.color = Color.WHITE
                for (k in 0 until 8) { val a = k * 0.785f + t; val r = s * (1.2f + 0.2f * sin(t * 3 + k)); if (sin(t * 5 + k * 2f) > 0.3f) c.drawCircle(cx + cos(a) * r, cy - s * 0.2f + sin(a) * r * 0.7f, s * 0.04f, fill) }
            }
            44 -> { // 3D pie chart: slices rise and one pops out (from the scene's numbers when it has them)
                val vals = values.filter { it > 0 }.take(5).ifEmpty { listOf(45.0, 30.0, 25.0) }
                val total = vals.sum(); var a0 = 0f; val yw = 0.4f + 0.2f * sin(t * 0.5f); val pt = 0.85f
                for ((k, v) in vals.withIndex()) {
                    val sweep = (v / total * 2 * PI).toFloat() * ((lt / 1.0).coerceIn(0.0, 1.0)).toFloat()
                    val mid = a0 + sweep / 2; val out = if (k == 0) 0.18f else 0f
                    val ox = cos(mid) * out; val oz = sin(mid) * out
                    val col = listOf(a1, a2, Color.rgb(120, 220, 140), Color.rgb(255, 120, 120), Color.rgb(180, 140, 255))[k % 5]
                    for (layer in 0..5) { path.reset()
                        val y = -0.15f + layer * 0.06f
                        val o = project(floatArrayOf(ox, y, oz), cx, cy, s * 1.3f, yw, pt); path.moveTo(o[0], o[1])
                        val steps = 16
                        for (q in 0..steps) { val a = a0 + sweep * q / steps; val p = project(floatArrayOf(ox + cos(a), y, oz + sin(a)), cx, cy, s * 1.3f, yw, pt); path.lineTo(p[0], p[1]) }
                        path.close(); fill.shader = null; fill.color = shadeColor(col, if (layer == 5) 1f else 0.55f); c.drawPath(path, fill) }
                    a0 += sweep
                }
            }
            45 -> { // hourglass with sand pouring
                val f = ((lt / 3.0) % 1.0).toFloat()
                val frame = Color.rgb(160, 110, 70); val sand = Color.rgb(240, 200, 120)
                render(c, listOf(Item(crystal, floatArrayOf(0.6f, 0.7f * (1 - f) + 0.02f, 0.6f), floatArrayOf(0f, 0.25f + 0.35f * f, 0f), sand),
                    Item(crystal, floatArrayOf(0.6f, 0.7f * f + 0.02f, 0.6f), floatArrayOf(0f, -0.95f + 0.35f * f, 0f), sand)), cx, cy, s, t * 0.4f, 0.15f, edges = false)
                render(c, listOf(Item(sphere, floatArrayOf(0.62f, 0.7f, 0.62f), floatArrayOf(0f, 0.55f, 0f), Color.rgb(200, 225, 255)),
                    Item(sphere, floatArrayOf(0.62f, 0.7f, 0.62f), floatArrayOf(0f, -0.55f, 0f), Color.rgb(200, 225, 255))), cx, cy, s, t * 0.4f, 0.15f, alpha = 70, edges = false)
                render(c, listOf(Item(coin, floatArrayOf(0.8f, 0.07f, 0.8f), floatArrayOf(0f, 1.3f, 0f), frame), Item(coin, floatArrayOf(0.8f, 0.07f, 0.8f), floatArrayOf(0f, -1.3f, 0f), frame)), cx, cy, s, t * 0.4f, 0.15f, edges = false)
                val top = project(floatArrayOf(0f, 0f, 0f), cx, cy, s, 0f, 0.15f); val bot = project(floatArrayOf(0f, -1.0f + 0.4f * f, 0f), cx, cy, s, 0f, 0.15f)
                edge.color = sand; edge.strokeWidth = s * 0.04f; c.drawLine(top[0], top[1], bot[0], bot[1], edge); edge.strokeWidth = 1.2f
            }
            46 -> { // shield with a check mark appearing
                glow(c, cx, cy, s * 1.7f, a1)
                render(c, listOf(Item(sphere, floatArrayOf(0.9f, 1.0f, 0.22f), floatArrayOf(0f, 0.1f, 0f), a1),
                    Item(crystal, floatArrayOf(0.7f, 0.6f, 0.2f), floatArrayOf(0f, -0.55f, 0f), shadeColor(a1, 0.85f))), cx, cy, s, 0.45f * sin(t * 0.7f), 0.05f, edges = false)
                val k = ((lt - 0.4) / 0.5).coerceIn(0.0, 1.0).toFloat()
                if (k > 0f) { edge.color = Color.WHITE; edge.strokeWidth = s * 0.16f; edge.strokeCap = Paint.Cap.ROUND
                    val p1x = cx - s * 0.4f; val p1y = cy; val p2x = cx - s * 0.08f; val p2y = cy + s * 0.32f; val p3x = cx + s * 0.45f; val p3y = cy - s * 0.35f
                    if (k < 0.4f) c.drawLine(p1x, p1y, p1x + (p2x - p1x) * k / 0.4f, p1y + (p2y - p1y) * k / 0.4f, edge)
                    else { c.drawLine(p1x, p1y, p2x, p2y, edge); val q = (k - 0.4f) / 0.6f; c.drawLine(p2x, p2y, p2x + (p3x - p2x) * q, p2y + (p3y - p2y) * q, edge) }
                    edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f }
            }
            47 -> { // target: an arrow flies into the bullseye
                val pt = 1.45f
                for ((k, r) in listOf(1.1f, 0.85f, 0.6f, 0.35f, 0.12f).withIndex())
                    render(c, listOf(Item(coin, floatArrayOf(r, 0.05f + k * 0.01f, r), floatArrayOf(0f, k * 0.02f, 0f), if (k % 2 == 0) Color.rgb(235, 60, 60) else Color.WHITE)), cx, cy, s, 0f, pt, edges = false)
                val f = ((lt - 0.3) / 0.45).coerceIn(0.0, 1.0).toFloat(); val shake = if (f >= 1f) 0.04f * sin(t * 40f) * kotlin.math.max(0f, 1f - (t - 0.75f) * 2f) else 0f
                val tipX = cx + s * (2.4f * (1 - f)) ; val tipY = cy - s * (1.4f * (1 - f))
                edge.color = Color.rgb(120, 80, 50); edge.strokeWidth = s * 0.06f; c.drawLine(tipX, tipY, tipX + s * 0.9f, tipY - s * (0.5f + shake), edge)
                edge.color = a2; edge.strokeWidth = s * 0.1f; c.drawLine(tipX + s * 0.75f, tipY - s * 0.42f, tipX + s * 0.95f, tipY - s * 0.55f, edge); edge.strokeWidth = 1.2f
            }
            48 -> { // envelope opening, a letter sliding out
                val open = ((lt - 0.3) / 0.6).coerceIn(0.0, 1.0).toFloat(); val out = ((lt - 0.8) / 0.6).coerceIn(0.0, 1.0).toFloat()
                val paper = Color.rgb(245, 245, 240)
                render(c, listOf(Item(cube, floatArrayOf(0.7f, 0.5f * 1f, 0.02f), floatArrayOf(0f, -0.2f + out * 0.6f, 0.02f), paper)), cx, cy, s, 0.3f * sin(t * 0.6f), 0.15f, edges = false)
                render(c, listOf(Item(cube, floatArrayOf(0.9f, 0.55f, 0.05f), floatArrayOf(0f, -0.3f, -0.05f), a1),
                    Item(crystal, floatArrayOf(0.9f, 0.4f * (1 - 2 * open).coerceAtLeast(-1f), 0.04f), floatArrayOf(0f, 0.25f + 0.2f * open, -0.06f), shadeColor(a1, 0.8f))), cx, cy, s, 0.3f * sin(t * 0.6f), 0.15f, edges = false)
            }
            49 -> { // map pin dropping onto a map with a ripple
                val drop = ((lt / 0.6)).coerceIn(0.0, 1.0).toFloat(); val bounce = if (drop >= 1f) 0.12f * kotlin.math.abs(sin((t - 0.6f) * 9f)) * kotlin.math.max(0f, 1f - (t - 0.6f)) else 0f
                render(c, listOf(Item(cube, floatArrayOf(1.6f, 0.03f, 1.1f), floatArrayOf(0f, -0.95f, 0f), Color.rgb(60, 120, 90))), cx, cy, s, 0.4f, 0.55f, edges = false)
                for (q in 0..1) { val f = ((t * 0.8f + q * 0.5f) % 1f)
                    render(c, listOf(Item(ring, floatArrayOf(0.15f + 0.5f * f, 1f, 0.15f + 0.5f * f), floatArrayOf(0f, -0.9f, 0f), a2)), cx, cy, s, 0.4f, 0.55f, alpha = (255 * (1 - f)).toInt(), edges = false) }
                val y = -0.1f + (1 - drop) * 1.6f + bounce
                render(c, listOf(Item(sphere, floatArrayOf(0.42f, 0.42f, 0.42f), floatArrayOf(0f, y + 0.25f, 0f), Color.rgb(235, 60, 60)),
                    Item(crystal, floatArrayOf(0.3f, 0.5f, 0.3f), floatArrayOf(0f, y - 0.25f, 0f), Color.rgb(210, 45, 50)),
                    Item(sphere, floatArrayOf(0.15f, 0.15f, 0.15f), floatArrayOf(0f, y + 0.3f, -0.36f), Color.WHITE)), cx, cy, s, 0.4f, 0.55f, edges = false)
            }
            in 50..61 -> character(c, shot % SHOTS.size - 50, lt, cx, cy + s * 0.2f, s * 1.03f, a1, a2)
            else -> { // gyroscope: three rings around a glowing core
                glow(c, cx, cy, s * 1.5f, a1)
                render(c, listOf(Item(sphere, floatArrayOf(0.45f, 0.45f, 0.45f), floatArrayOf(0f, 0f, 0f), Color.WHITE)), cx, cy, s, 0f, 0f)
                for (k in 0..2) render(c, listOf(Item(gyro[k], floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 0f), if (k == 1) a2 else a1)),
                    cx, cy, s, t * (0.7f + 0.4f * k), 0.5f + k * 0.9f + t * 0.3f * (k - 1), edges = false)
            }
        }
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER }

    /** Real-looking 3D text: stacked shaded layers for the depth, a lit gradient face and a bright rim; turns by [yaw]. */
    private fun extruded(c: Canvas, text: String, cx: Float, cy: Float, height: Float, yaw: Float, intro: Float, a1: Int, a2: Int) {
        val word = text.take(9)
        textPaint.textSize = if (word.length <= 2) height * 1.4f else height
        val w = textPaint.measureText(word).coerceAtLeast(1f)
        val maxW = height * 4.2f
        val fit = if (w > maxW) maxW / w else 1f
        val base = cy + textPaint.textSize * 0.36f * fit
        val depth = 26
        val step = height * 0.012f
        c.save()
        c.translate(cx, cy)
        // Perspective: narrower as it turns, a little skew and lift towards the far edge.
        c.scale(fit * intro * (0.55f + 0.45f * cos(yaw)), fit * intro)
        c.skew(0f, -0.18f * sin(yaw))
        c.translate(-cx, -cy)
        textPaint.shader = null
        textPaint.style = Paint.Style.FILL
        for (k in depth downTo 1) {
            val shade = 0.25f + 0.45f * (1f - k / depth.toFloat())
            textPaint.color = Color.rgb((Color.red(a2) * shade).toInt(), (Color.green(a2) * shade).toInt(), (Color.blue(a2) * shade).toInt())
            c.drawText(word, cx - k * step * sin(yaw) * 2.2f + k * step * 0.6f, base + k * step, textPaint)
        }
        textPaint.shader = LinearGradient(0f, base - textPaint.textSize, 0f, base, Color.WHITE, a1, Shader.TileMode.CLAMP)
        c.drawText(word, cx, base, textPaint)
        textPaint.shader = null
        textPaint.style = Paint.Style.STROKE; textPaint.strokeWidth = height * 0.018f
        textPaint.color = Color.argb(200, 255, 255, 255)
        c.drawText(word, cx, base, textPaint)
        textPaint.style = Paint.Style.FILL
        c.restore()
    }

    /** A thick coin turning in 3D with the official logo on its face. */
    private fun logoCoin(c: Canvas, cx: Float, cy: Float, r: Float, angle: Float, intro: Float, a1: Int, face: ((Canvas, Float, Float, Float) -> Unit)?) {
        val sx = cos(angle).let { if (kotlin.math.abs(it) < 0.08f) 0.08f else it } * intro
        val depth = 14; val step = r * 0.012f
        fill.shader = null
        for (k in depth downTo 1) {
            fill.color = shadeColor(a1, 0.35f + 0.3f * (1f - k / depth.toFloat()))
            c.save(); c.translate(cx + k * step * sin(angle) * 2.4f, cy); c.scale(sx, intro); c.drawCircle(0f, 0f, r, fill); c.restore()
        }
        c.save(); c.translate(cx, cy); c.scale(sx, intro)
        fill.shader = RadialGradient(-r * 0.3f, -r * 0.35f, r * 1.4f, Color.WHITE, Color.rgb(214, 218, 228), Shader.TileMode.CLAMP)
        c.drawCircle(0f, 0f, r, fill); fill.shader = null
        edge.color = shadeColor(a1, 1f); edge.strokeWidth = r * 0.06f; c.drawCircle(0f, 0f, r * 0.97f, edge); edge.strokeWidth = 1.2f
        face?.invoke(c, 0f, 0f, r * 1.25f)
        c.restore()
    }

    private fun withA(c: Int, a: Int) = Color.argb(a.coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))

    /** An extruded 3D gear (teeth, hub hole, thickness from stacked shaded layers), turned by [angle]. */
    private fun gear(c: Canvas, x: Float, y: Float, r: Float, teeth: Int, angle: Float, col: Int) {
        path.reset()
        val n = teeth * 4
        for (i in 0..n) { val a = angle + i * 2 * PI.toFloat() / n; val rr = if ((i / 2) % 2 == 0) r else r * 0.8f
            if (i == 0) path.moveTo(x + rr * cos(a), y + rr * sin(a)) else path.lineTo(x + rr * cos(a), y + rr * sin(a)) }
        path.close()
        path.addCircle(x, y, r * 0.28f, Path.Direction.CCW)
        path.fillType = Path.FillType.EVEN_ODD
        fill.shader = null
        for (k in 8 downTo 1) { fill.color = shadeColor(col, 0.35f + 0.04f * (8 - k)); c.save(); c.translate(k * r * 0.025f, k * r * 0.02f); c.drawPath(path, fill); c.restore() }
        fill.shader = LinearGradient(x - r, y - r, x + r, y + r, Color.WHITE, col, Shader.TileMode.CLAMP); c.drawPath(path, fill); fill.shader = null
        path.fillType = Path.FillType.WINDING
    }

    // ---------------- 3.31: Fun Video Studio skit characters ----------------

    /**
     * The skit's cast acting one line, in 3D: round white heads with bold outlines and simple cartoon faces (the look of
     * the owner's reference reels), coloured shirts, real shaded 3D bodies and limbs. [speaker] acts [pose] and talks
     * (mouth moving); the others listen and face the speaker; on the laugh ending everyone laughs.
     * [cast] gives each character's shirt colour, gender (hair) and age (a kid is smaller).
     */
    fun skit(c: Canvas, cast: List<com.videostudio.app.ai.FunSkit.Character>, speaker: Int, pose: String, lt: Double,
             cx: Float, cy: Float, s: Float, laughEnding: Boolean, talking: Boolean) {
        val n = cast.size.coerceIn(1, 3)
        val xs = when (n) { 1 -> listOf(0f); 2 -> listOf(-0.62f, 0.62f); else -> listOf(-0.85f, 0f, 0.85f) }
        val sp = speaker.coerceIn(0, n - 1)
        // Slow push towards whoever is speaking (the editor's "punch in" on the line).
        val push = (0.06f * kotlin.math.min(1f, lt.toFloat() / 1.6f))
        val camX = -xs[sp] * s * push * 2.2f
        // Far characters first (the speaker steps slightly forward).
        val order = (0 until n).sortedBy { if (it == sp) 1 else 0 }
        for (i in order) {
            val ch = cast[i]
            val facing = when { laughEnding -> 0f; i == sp -> if (n == 1) 0f else if (xs[sp] <= 0f) 1f else -1f; else -> if (xs[i] < xs[sp]) 1f else -1f }
            val myPose = when { laughEnding -> "laugh"; i == sp -> pose; pose in setOf("shock", "laugh") -> "listen_" + pose; else -> "listen" }
            val scale = (if (ch.age == "kid") 0.8f else 1f) * (if (i == sp && !laughEnding) 1.04f else 1f)
            toon(c, ch, myPose, lt + i * 0.37, cx + camX + xs[i] * s * (1f + push), cy + (if (ch.age == "kid") s * 0.2f else 0f), s * scale,
                facing, talking = talking && (i == sp || laughEnding))
        }
    }

    /** One cartoon character at (cx, cy) facing right (+1), left (-1) or the camera (0). */
    private fun toon(c: Canvas, ch: com.videostudio.app.ai.FunSkit.Character, pose: String, lt: Double, cx: Float, cy: Float, s: Float, facing: Float, talking: Boolean) {
        val t = lt.toFloat()
        val yaw = if (facing == 0f) 0.15f * sin(t * 0.7f) else -facing * 0.95f
        val pitch = 0.06f
        val breathe = 0.012f * sin(t * 2.2f)
        var bodyY = breathe
        var lean = 0f
        var la = Limb(0.08f, 0.14f, 0.3f); var ra = Limb(0.08f, 0.14f, 0.3f)
        var ll = Limb(0f, 0.05f, 0f); var rl = Limb(0f, 0.05f, 0f)
        // The talking hand: the arm nearest the other character gestures with the words.
        val g = 0.22f * sin(t * 5.2f) + 0.12f * sin(t * 8.3f)
        when (pose) {
            "talk" -> { ra = Limb(0.75f + g, 0.35f, 0.9f + g); la = Limb(0.15f, 0.12f, 0.35f) }
            "shock" -> { val k = kotlin.math.min(1f, t / 0.25f); la = Limb(0.3f, 0.3f + 1.6f * k, 0.5f); ra = Limb(0.3f, 0.3f + 1.6f * k, 0.5f); bodyY += 0.06f * k * kotlin.math.abs(sin(t * 3f)); lean = -0.08f }
            "laugh" -> { val b = kotlin.math.abs(sin(t * 13f)); la = Limb(0.95f, 0.25f, 1.7f); ra = Limb(0.95f, 0.25f, 1.7f); bodyY += 0.035f * b; lean = 0.12f * b }
            "angry" -> { la = Limb(0.15f, 0.95f, 2.2f); ra = Limb(0.15f, 0.95f, 2.2f); lean = 0.1f; ll = Limb(0f, 0.12f, 0f); rl = Limb(0f, 0.12f, 0f) }
            "sad", "cry" -> { la = Limb(0.05f, 0.05f, 0.1f); ra = Limb(0.05f, 0.05f, 0.1f); bodyY -= 0.03f; lean = 0.14f }
            "proud" -> { la = Limb(1.15f, -0.25f, 2.3f); ra = Limb(1.1f, -0.2f, 2.35f); lean = -0.06f }
            "point" -> { ra = Limb(1.45f, 0.3f, 0.05f + 0.05f * sin(t * 6f)); la = Limb(0.1f, 0.12f, 0.3f) }
            "dance" -> { val d = sin(t * 7f); la = Limb(0.2f, 2.3f + 0.3f * d, 0.4f); ra = Limb(0.2f, 1.4f - 0.3f * d, 0.6f); bodyY += 0.07f * kotlin.math.abs(d); ll = Limb(0.35f * d, 0.1f, 0.3f * kotlin.math.max(0f, d)); rl = Limb(-0.35f * d, 0.1f, 0.3f * kotlin.math.max(0f, -d)) }
            "think" -> { la = Limb(1.05f, 0.35f, 2.35f); ra = Limb(0.75f, -0.15f, 1.6f) }
            "facepalm" -> { ra = Limb(1.25f, 0.05f, 2.55f); la = Limb(0.1f, 0.12f, 0.3f); lean = 0.1f }
            "shrug" -> { val u = 0.5f + 0.5f * sin(t * 2.5f); la = Limb(0.35f, 0.7f + 0.15f * u, 1.7f); ra = Limb(0.35f, 0.7f + 0.15f * u, 1.7f) }
            "listen_shock" -> { la = Limb(0.25f, 0.4f, 0.9f); ra = Limb(0.25f, 0.4f, 0.9f); lean = -0.06f }
            "listen_laugh" -> { val b = kotlin.math.abs(sin(t * 11f)); la = Limb(0.8f, 0.2f, 1.5f); ra = Limb(0.8f, 0.2f, 1.5f); bodyY += 0.02f * b }
        }
        val shirt = ch.shirt
        val pants = Color.rgb(44, 48, 66)
        val skin = Color.rgb(250, 250, 248)
        val sh = floatArrayOf(0f, 0.78f + bodyY, 0f); val hip = floatArrayOf(0f, -0.05f + bodyY, 0f)
        fun arm(side: Float, l: Limb): Triple<FloatArray, FloatArray, FloatArray> {
            val s0 = floatArrayOf(side * 0.3f, sh[1], lean * 0.5f); val e = add(s0, dir(l.pitch, l.roll, side), 0.42f)
            val h = add(e, dir(l.pitch + l.bend, l.roll * 0.8f, side), 0.4f); return Triple(s0, e, h)
        }
        fun leg(side: Float, l: Limb): Triple<FloatArray, FloatArray, FloatArray> {
            val h0 = floatArrayOf(side * 0.14f, hip[1], 0f); val k = add(h0, dir(l.pitch, l.roll, side), 0.5f)
            val f = add(k, dir(l.pitch - l.bend, l.roll, side), 0.5f); return Triple(h0, k, f)
        }
        val armL = arm(-1f, la); val armR = arm(1f, ra); val legL = leg(-1f, ll); val legR = leg(1f, rl)
        // Contact shadow on the floor.
        val foot = project(floatArrayOf(0f, -1.05f, 0f), cx, cy, s, yaw, pitch)
        fill.shader = RadialGradient(foot[0], foot[1], s * 0.75f, Color.argb(110, 0, 0, 0), 0, Shader.TileMode.CLAMP)
        c.save(); c.scale(1f, 0.22f, foot[0], foot[1]); c.drawCircle(foot[0], foot[1], s * 0.75f, fill); c.restore(); fill.shader = null
        val parts = listOf(legL to pants, legR to pants, armL to shirt, armR to shirt)
        fun depth(tr: Triple<FloatArray, FloatArray, FloatArray>) = project(tr.second, cx, cy, s, yaw, pitch)[2]
        val bodyZ = project(floatArrayOf(0f, 0.4f, 0f), cx, cy, s, yaw, pitch)[2]
        val (back, front) = parts.partition { depth(it.first) > bodyZ }
        fun tube(tr: Triple<FloatArray, FloatArray, FloatArray>, col: Int) {
            val a = project(tr.first, cx, cy, s, yaw, pitch); val b = project(tr.second, cx, cy, s, yaw, pitch); val e = project(tr.third, cx, cy, s, yaw, pitch)
            val w = 0.16f * a[3]
            edge.strokeCap = Paint.Cap.ROUND
            // Bold cartoon outline, then the shaded limb, then a highlight.
            edge.color = Color.rgb(18, 18, 24); edge.strokeWidth = w + s * 0.035f
            c.drawLine(a[0], a[1], b[0], b[1], edge); c.drawLine(b[0], b[1], e[0], e[1], edge)
            edge.color = shadeColor(col, 0.78f); edge.strokeWidth = w
            c.drawLine(a[0], a[1], b[0], b[1], edge); c.drawLine(b[0], b[1], e[0], e[1], edge)
            edge.color = mix(col, Color.WHITE, 0.3f); edge.strokeWidth = w * 0.4f
            c.save(); c.translate(-w * 0.15f, -w * 0.15f); c.drawLine(a[0], a[1], b[0], b[1], edge); c.drawLine(b[0], b[1], e[0], e[1], edge); c.restore()
            edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f
            // Hands are white like the head; shoes are dark.
            fill.shader = null; fill.color = Color.rgb(18, 18, 24); c.drawCircle(e[0], e[1], w * 0.7f + s * 0.018f, fill)
            fill.color = if (col == pants) Color.rgb(30, 30, 38) else skin; c.drawCircle(e[0], e[1], w * 0.7f, fill)
        }
        back.forEach { tube(it.first, it.second) }
        val oldMaterial = material; material = 0 // smooth solid shading (toon draws the mesh lines)
        render(c, listOf(Item(sphere, floatArrayOf(0.34f, 0.5f, 0.24f), floatArrayOf(0f, 0.38f + bodyY, lean * 0.3f), shirt),
            Item(sphere, floatArrayOf(0.26f, 0.2f, 0.2f), floatArrayOf(0f, -0.02f + bodyY, 0f), pants)), cx, cy, s, yaw, pitch, edges = false)
        material = oldMaterial
        // The head: a big round white head with a bold outline, drawn as a lit ball.
        val head = project(floatArrayOf(0f, 1.24f + bodyY, lean * 0.9f), cx, cy, s, yaw, pitch)
        val hr = 0.34f * head[3]
        fill.shader = null; fill.color = Color.rgb(18, 18, 24); c.drawCircle(head[0], head[1], hr + s * 0.03f, fill)
        fill.shader = RadialGradient(head[0] - hr * 0.35f, head[1] - hr * 0.4f, hr * 1.5f, intArrayOf(Color.WHITE, skin, Color.rgb(214, 216, 224)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(head[0], head[1], hr, fill); fill.shader = null
        if (ch.female) { // hair: a dark cap and a ponytail behind
            fill.color = Color.rgb(46, 30, 24)
            path.reset(); path.addArc(head[0] - hr * 1.02f, head[1] - hr * 1.05f, head[0] + hr * 1.02f, head[1] + hr * 0.9f, 180f, 180f); c.drawPath(path, fill)
            c.drawCircle(head[0] - facing * hr * 0.95f, head[1] + hr * 0.1f, hr * 0.38f, fill)
        }
        // Face, turned towards where the character looks.
        val fx = head[0] + facing * hr * 0.32f
        val fy = head[1] + hr * 0.05f
        val ink = Color.rgb(18, 18, 24)
        val blink = ((t * 0.9f + ch.name.length) % 3.2f) < 0.12f
        fill.color = ink
        val eyeH = when { blink -> hr * 0.04f; pose == "shock" || pose == "listen_shock" -> hr * 0.2f; pose == "laugh" || pose == "listen_laugh" -> hr * 0.05f; else -> hr * 0.14f }
        for (dx in listOf(-0.28f, 0.28f)) {
            val ex = fx + dx * hr; val ey = fy - hr * 0.18f
            if (pose == "laugh" || pose == "listen_laugh") { // happy closed eyes ^ ^
                edge.color = ink; edge.strokeWidth = hr * 0.08f; edge.strokeCap = Paint.Cap.ROUND
                c.drawLine(ex - hr * 0.1f, ey + hr * 0.04f, ex, ey - hr * 0.06f, edge); c.drawLine(ex, ey - hr * 0.06f, ex + hr * 0.1f, ey + hr * 0.04f, edge)
                edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f
            } else c.drawOval(ex - hr * 0.08f, ey - eyeH, ex + hr * 0.08f, ey + eyeH, fill)
            // Eyebrows tell the emotion.
            edge.color = ink; edge.strokeWidth = hr * 0.07f; edge.strokeCap = Paint.Cap.ROUND
            val inner = if (dx < 0) 1f else -1f
            when (pose) {
                "angry" -> c.drawLine(ex - hr * 0.12f * inner, ey - hr * 0.38f, ex + hr * 0.1f * inner, ey - hr * 0.22f, edge)
                "sad", "cry" -> c.drawLine(ex - hr * 0.12f * inner, ey - hr * 0.24f, ex + hr * 0.1f * inner, ey - hr * 0.36f, edge)
                "shock", "listen_shock" -> c.drawLine(ex - hr * 0.1f, ey - hr * 0.44f, ex + hr * 0.1f, ey - hr * 0.44f, edge)
                else -> {}
            }
            edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f
        }
        // Mouth: moves with the words while talking.
        val open = if (talking) (0.5f + 0.5f * sin(t * 17f)) * (0.6f + 0.4f * sin(t * 5.3f)).coerceAtLeast(0f) else 0f
        val my = fy + hr * 0.38f
        when {
            pose == "laugh" || pose == "listen_laugh" -> { // big open laugh
                fill.color = ink; path.reset(); path.addArc(fx - hr * 0.34f, my - hr * 0.26f, fx + hr * 0.34f, my + hr * 0.3f, 0f, 180f); path.close(); c.drawPath(path, fill)
                fill.color = Color.rgb(232, 86, 96); c.drawCircle(fx, my + hr * 0.16f, hr * 0.12f, fill)
            }
            pose == "shock" || pose == "listen_shock" -> { fill.color = ink; c.drawOval(fx - hr * 0.12f, my - hr * 0.1f, fx + hr * 0.12f, my + hr * (0.14f + 0.08f * open), fill) }
            open > 0.08f -> { fill.color = ink; c.drawOval(fx - hr * 0.17f, my - hr * 0.06f, fx + hr * 0.17f, my + hr * (0.04f + 0.2f * open), fill) }
            pose == "sad" || pose == "cry" -> { edge.color = ink; edge.strokeWidth = hr * 0.08f; path.reset(); path.addArc(fx - hr * 0.2f, my, fx + hr * 0.2f, my + hr * 0.3f, 200f, 140f); c.drawPath(path, edge); edge.strokeWidth = 1.2f }
            pose == "angry" -> { edge.color = ink; edge.strokeWidth = hr * 0.08f; c.drawLine(fx - hr * 0.16f, my + hr * 0.06f, fx + hr * 0.16f, my + hr * 0.02f, edge); edge.strokeWidth = 1.2f }
            else -> { edge.color = ink; edge.strokeWidth = hr * 0.08f; path.reset(); path.addArc(fx - hr * 0.2f, my - hr * 0.2f, fx + hr * 0.2f, my + hr * 0.12f, 20f, 140f); c.drawPath(path, edge); edge.strokeWidth = 1.2f }
        }
        if (pose == "cry") { fill.color = Color.argb(220, 90, 180, 255); for (k in 0..1) { val ty = fy + ((t * 1.4f + k * 0.5f) % 1f) * hr * 0.9f; c.drawCircle(fx + (if (k == 0) -0.28f else 0.28f) * hr, ty, hr * 0.06f, fill) } }
        if (pose == "angry") { fill.color = Color.argb(160, 255, 70, 70); c.drawCircle(fx - hr * 0.42f, fy + hr * 0.2f, hr * 0.1f, fill); c.drawCircle(fx + hr * 0.42f, fy + hr * 0.2f, hr * 0.1f, fill) }
        if (pose == "facepalm" || pose == "shock") { fill.color = Color.argb(200, 120, 200, 255); c.drawCircle(head[0] + hr * 0.75f, head[1] - hr * 0.5f, hr * 0.09f, fill) }
        front.forEach { tube(it.first, it.second) }
    }

    // ---------------- 3.27: a 3D character doing a task ----------------

    /** Arm or leg pose: forward swing, sideways spread, elbow/knee bend (radians). */
    private class Limb(val pitch: Float, val roll: Float, val bend: Float)

    /** A limb's direction: pitch forward (towards the camera), roll out to the side. */
    private fun dir(pitch: Float, roll: Float, side: Float) = floatArrayOf(side * sin(roll), -cos(roll) * cos(pitch), -cos(roll) * sin(pitch))
    private fun add(p: FloatArray, d: FloatArray, len: Float) = floatArrayOf(p[0] + d[0] * len, p[1] + d[1] * len, p[2] + d[2] * len)

    /**
     * A clean 3D mannequin (the style of viral 3D explainer characters) doing one of 12 tasks: walking, running,
     * typing, thinking, presenting, lifting, celebrating, scrolling a phone, waving, shrugging, reading, searching.
     * Head, torso, hips and props are real meshes (so every material works); arms and legs are shaded tubes.
     */
    private fun character(c: Canvas, action: Int, lt: Double, cx: Float, cy: Float, s: Float, a1: Int, a2: Int) {
        val t = lt.toFloat()
        val yaw = when (action) { 0, 1 -> 1.25f; 2 -> 0.75f; 4 -> -0.35f; else -> 0.45f + 0.15f * sin(t * 0.4f) }
        val pitch = 0.08f
        val sw = sin(t * (if (action == 1) 11f else 6.5f))
        var bodyY = 0f
        var la = Limb(0.1f * sw, 0.12f, 0.25f); var ra = Limb(-0.1f * sw, 0.12f, 0.25f)
        var ll = Limb(0f, 0.05f, 0f); var rl = Limb(0f, 0.05f, 0f)
        when (action) {
            0 -> { la = Limb(-0.55f * sw, 0.1f, 0.35f); ra = Limb(0.55f * sw, 0.1f, 0.35f); ll = Limb(0.55f * sw, 0.03f, 0.25f * kotlin.math.max(0f, -sw)); rl = Limb(-0.55f * sw, 0.03f, 0.25f * kotlin.math.max(0f, sw)); bodyY = 0.03f * kotlin.math.abs(sw) }
            1 -> { la = Limb(-1.0f * sw, 0.1f, 1.4f); ra = Limb(1.0f * sw, 0.1f, 1.4f); ll = Limb(0.95f * sw, 0.03f, 0.9f * kotlin.math.max(0f, -sw) + 0.2f); rl = Limb(-0.95f * sw, 0.03f, 0.9f * kotlin.math.max(0f, sw) + 0.2f); bodyY = 0.08f * kotlin.math.abs(sw) }
            2 -> { val tap = 0.06f * sin(t * 22f); la = Limb(1.15f + tap, 0.2f, 0.9f); ra = Limb(1.15f - tap, 0.2f, 0.9f) }
            3 -> { la = Limb(1.05f, 0.35f, 2.35f); ra = Limb(0.75f, -0.15f, 1.6f); bodyY = 0.01f * sin(t * 1.5f) }
            4 -> { ra = Limb(0.35f + 0.08f * sin(t * 2f), 1.35f, 0.15f); la = Limb(0.15f, 0.15f, 0.4f) }
            5 -> { val sq = 0.5f + 0.5f * sin(t * 2.2f); la = Limb(0.95f, 0.25f, 0.5f); ra = Limb(0.95f, 0.25f, 0.5f); ll = Limb(0.55f * sq, 0.12f, 1.1f * sq); rl = Limb(0.55f * sq, 0.12f, 1.1f * sq); bodyY = -0.22f * sq }
            6 -> { val j = kotlin.math.abs(sin(t * 5f)); la = Limb(0.1f, 2.5f, 0.2f); ra = Limb(0.1f, 2.5f, 0.2f); bodyY = 0.28f * j; ll = Limb(0.2f * j, 0.08f, 0.5f * j); rl = Limb(0.2f * j, 0.08f, 0.5f * j) }
            7 -> { ra = Limb(0.85f, 0.25f, 1.55f); la = Limb(0.05f, 0.1f, 0.2f) }
            8 -> { ra = Limb(0.1f, 2.6f, 0.35f + 0.45f * sin(t * 7f)); la = Limb(0.05f, 0.1f, 0.2f) }
            9 -> { val up = 0.5f + 0.5f * sin(t * 2.5f); la = Limb(0.35f, 0.65f + 0.15f * up, 1.7f); ra = Limb(0.35f, 0.65f + 0.15f * up, 1.7f); bodyY = 0.02f * up }
            10 -> { la = Limb(0.95f, 0.15f, 1.15f); ra = Limb(0.95f, 0.15f, 1.15f) }
            11 -> { ra = Limb(1.1f, 0.15f, 1.9f); la = Limb(0.3f, 0.2f, 0.6f); bodyY = 0.015f * sin(t * 2f) }
        }
        val shirt = a1; val pants = Color.rgb(40, 44, 60); val skin = Color.rgb(238, 226, 214)
        val sh = floatArrayOf(0f, 0.78f + bodyY, 0f); val hip = floatArrayOf(0f, -0.05f + bodyY, 0f)
        fun arm(side: Float, l: Limb): Triple<FloatArray, FloatArray, FloatArray> {
            val s0 = floatArrayOf(side * 0.3f, sh[1], 0f); val e = add(s0, dir(l.pitch, l.roll, side), 0.42f)
            val h = add(e, dir(l.pitch + l.bend, l.roll * 0.8f, side), 0.4f); return Triple(s0, e, h)
        }
        fun leg(side: Float, l: Limb): Triple<FloatArray, FloatArray, FloatArray> {
            val h0 = floatArrayOf(side * 0.14f, hip[1], 0f); val k = add(h0, dir(l.pitch, l.roll, side), 0.5f)
            val f = add(k, dir(l.pitch - l.bend, l.roll, side), 0.5f); return Triple(h0, k, f)
        }
        val armL = arm(-1f, la); val armR = arm(1f, ra); val legL = leg(-1f, ll); val legR = leg(1f, rl)
        // floor shadow and the action's moving ground
        val foot = project(floatArrayOf(0f, -1.05f + kotlin.math.min(0f, bodyY), 0f), cx, cy, s, yaw, pitch)
        fill.shader = RadialGradient(foot[0], foot[1], s * 0.9f, Color.argb(120, 0, 0, 0), 0, Shader.TileMode.CLAMP)
        c.save(); c.scale(1f, 0.25f, foot[0], foot[1]); c.drawCircle(foot[0], foot[1], s * 0.9f, fill); c.restore(); fill.shader = null
        if (action == 0 || action == 1) { edge.color = Color.argb(110, 255, 255, 255); edge.strokeWidth = s * 0.03f
            for (k in 0 until 6) { val x = cx + (((k * 0.5f - t * (if (action == 1) 2.6f else 1.2f)) % 3f + 3f) % 3f - 1.5f) * s * 1.3f; c.drawLine(x, foot[1] + s * 0.05f, x + s * 0.3f, foot[1] + s * 0.05f, edge) }
            edge.strokeWidth = 1.2f }
        // props behind the body
        if (action == 2) render(c, listOf(Item(cube, floatArrayOf(0.7f, 0.04f, 0.4f), floatArrayOf(0f, 0.12f, -0.6f), Color.rgb(120, 90, 60)),
            Item(cube, floatArrayOf(0.05f, 0.5f, 0.05f), floatArrayOf(-0.6f, -0.4f, -0.6f), Color.rgb(90, 70, 50)), Item(cube, floatArrayOf(0.05f, 0.5f, 0.05f), floatArrayOf(0.6f, -0.4f, -0.6f), Color.rgb(90, 70, 50))), cx, cy, s, yaw, pitch, edges = false)
        if (action == 4) {
            render(c, listOf(Item(cube, floatArrayOf(0.75f, 0.55f, 0.03f), floatArrayOf(1.35f, 0.75f, 0.2f), Color.rgb(245, 245, 250))), cx, cy, s, yaw, pitch, edges = false)
            for (k in 0 until 4) { val h = (0.25f + 0.18f * k) * ((lt / 0.8).coerceIn(0.0, 1.0)).toFloat()
                render(c, listOf(Item(cube, floatArrayOf(0.09f, h / 2, 0.02f), floatArrayOf(0.92f + k * 0.28f, 0.3f + h / 2, 0.17f), if (k == 3) a2 else a1)), cx, cy, s, yaw, pitch, edges = false) }
        }
        // limbs: the far side first, then the body, then the near side (by depth)
        val parts = listOf(legL to pants, legR to pants, armL to skin, armR to skin)
        fun depth(tr: Triple<FloatArray, FloatArray, FloatArray>) = project(tr.second, cx, cy, s, yaw, pitch)[2]
        val bodyZ = project(floatArrayOf(0f, 0.4f, 0f), cx, cy, s, yaw, pitch)[2]
        val (back, front) = parts.partition { depth(it.first) > bodyZ }
        fun tube(tr: Triple<FloatArray, FloatArray, FloatArray>, col: Int) {
            val a = project(tr.first, cx, cy, s, yaw, pitch); val b = project(tr.second, cx, cy, s, yaw, pitch); val e = project(tr.third, cx, cy, s, yaw, pitch)
            val w = 0.17f * a[3]
            edge.strokeCap = Paint.Cap.ROUND
            if (material in setOf(2, 5, 9)) { edge.color = withA(if (material == 5) Color.rgb(140, 240, 255) else mix(col, Color.WHITE, 0.4f), 220); edge.strokeWidth = 2.2f
                c.drawLine(a[0], a[1], b[0], b[1], edge); c.drawLine(b[0], b[1], e[0], e[1], edge)
            } else {
                edge.color = shadeColor(col, 0.62f); edge.strokeWidth = w; c.drawLine(a[0], a[1], b[0], b[1], edge); c.drawLine(b[0], b[1], e[0], e[1], edge)
                edge.color = mix(col, Color.WHITE, 0.25f); edge.strokeWidth = w * 0.45f
                c.save(); c.translate(-w * 0.15f, -w * 0.15f); c.drawLine(a[0], a[1], b[0], b[1], edge); c.drawLine(b[0], b[1], e[0], e[1], edge); c.restore()
            }
            edge.strokeCap = Paint.Cap.BUTT; edge.strokeWidth = 1.2f
            fill.shader = null; fill.color = if (col == pants) Color.rgb(25, 25, 32) else skin; c.drawCircle(e[0], e[1], w * 0.62f, fill)
        }
        back.forEach { tube(it.first, it.second) }
        render(c, listOf(Item(sphere, floatArrayOf(0.34f, 0.5f, 0.24f), floatArrayOf(0f, 0.38f + bodyY, 0f), shirt),
            Item(sphere, floatArrayOf(0.26f, 0.2f, 0.2f), floatArrayOf(0f, -0.02f + bodyY, 0f), pants),
            Item(cube, floatArrayOf(0.06f, 0.07f, 0.06f), floatArrayOf(0f, 0.92f + bodyY, 0f), skin),
            Item(sphere, floatArrayOf(0.23f, 0.25f, 0.23f), floatArrayOf(0f, 1.18f + bodyY, 0f), skin)), cx, cy, s, yaw, pitch, edges = false)
        // face direction: two small eyes on the head's front
        if (material !in setOf(2, 5, 9)) for (ex in listOf(-0.08f, 0.08f)) { val e = project(floatArrayOf(ex, 1.22f + bodyY, -0.22f), cx, cy, s, yaw, pitch)
            if (e[2] < bodyZ) { fill.shader = null; fill.color = Color.rgb(30, 30, 40); c.drawCircle(e[0], e[1], 0.025f * e[3], fill) } }
        front.forEach { tube(it.first, it.second) }
        // props in the hands and the action's extras
        val hr = armR.third; val hl = armL.third
        val mid = floatArrayOf((hr[0] + hl[0]) / 2, (hr[1] + hl[1]) / 2, (hr[2] + hl[2]) / 2)
        when (action) {
            2 -> { render(c, listOf(Item(cube, floatArrayOf(0.32f, 0.02f, 0.22f), floatArrayOf(0f, 0.17f, -0.55f), Color.rgb(180, 185, 195)),
                    Item(cube, floatArrayOf(0.32f, 0.22f, 0.015f), floatArrayOf(0f, 0.39f, -0.76f), Color.rgb(30, 34, 46))), cx, cy, s, yaw, pitch, edges = false)
                val sc = project(floatArrayOf(0f, 0.39f, -0.79f), cx, cy, s, yaw, pitch); fill.color = withA(a1, 200)
                for (k in 0 until 3) c.drawRect(sc[0] - s * 0.18f, sc[1] - s * 0.1f + k * s * 0.07f, sc[0] - s * 0.18f + s * (0.1f + ((t * 3 + k) % 1f) * 0.25f), sc[1] - s * 0.07f + k * s * 0.07f, fill) }
            3 -> { val hd = project(floatArrayOf(0.3f, 1.65f + bodyY, 0f), cx, cy, s, yaw, pitch); fill.shader = null; fill.color = Color.argb(230, 255, 255, 255)
                c.drawCircle(hd[0] - s * 0.18f, hd[1] + s * 0.22f, s * 0.04f, fill); c.drawCircle(hd[0] - s * 0.1f, hd[1] + s * 0.12f, s * 0.06f, fill); c.drawCircle(hd[0], hd[1], s * 0.2f, fill)
                textPaint.shader = null; textPaint.style = Paint.Style.FILL; textPaint.textSize = s * 0.3f; textPaint.color = a2; c.drawText("?", hd[0], hd[1] + s * 0.1f, textPaint) }
            5 -> render(c, listOf(Item(cube, floatArrayOf(0.3f, 0.24f, 0.24f), floatArrayOf(mid[0], mid[1] + 0.05f, mid[2] - 0.05f), Color.rgb(196, 150, 96))), cx, cy, s, yaw, pitch, edges = false)
            6 -> { fill.shader = null; for (k in 0 until 14) { val x = cx + ((k * 0.37f) % 1f - 0.5f) * s * 3f; val y = cy - s * 1.6f + ((t * 0.9f + k * 0.13f) % 1f) * s * 2.6f
                fill.color = listOf(a1, a2, Color.WHITE, Color.rgb(255, 90, 120))[k % 4]; c.save(); c.rotate(t * 200f + k * 40f, x, y); c.drawRect(x - s * 0.03f, y - s * 0.015f, x + s * 0.03f, y + s * 0.015f, fill); c.restore() } }
            7 -> { render(c, listOf(Item(cube, floatArrayOf(0.07f, 0.13f, 0.012f), floatArrayOf(hr[0], hr[1] + 0.06f, hr[2] - 0.02f), Color.rgb(20, 22, 30))), cx, cy, s, yaw, pitch, edges = false)
                val ph = project(floatArrayOf(hr[0], hr[1] + 0.06f, hr[2] - 0.04f), cx, cy, s, yaw, pitch); fill.color = withA(a1, 220); c.drawRect(ph[0] - s * 0.04f, ph[1] - s * 0.08f, ph[0] + s * 0.04f, ph[1] + s * 0.08f, fill) }
            9 -> { textPaint.shader = null; textPaint.textSize = s * 0.25f; textPaint.color = Color.argb(220, 255, 255, 255)
                for ((k, dx) in listOf(-0.55f, 0.55f).withIndex()) { val q = project(floatArrayOf(dx, 1.5f + 0.05f * sin(t * 3 + k), 0f), cx, cy, s, yaw, pitch); c.drawText("?", q[0], q[1], textPaint) } }
            10 -> render(c, listOf(Item(cube, floatArrayOf(0.22f, 0.15f, 0.025f), floatArrayOf(mid[0] - 0.12f, mid[1] + 0.08f, mid[2] - 0.05f), a2),
                Item(cube, floatArrayOf(0.22f, 0.15f, 0.025f), floatArrayOf(mid[0] + 0.12f, mid[1] + 0.08f, mid[2] - 0.05f), mix(a2, Color.WHITE, 0.3f))), cx, cy, s, yaw, pitch, edges = false)
            11 -> render(c, listOf(Item(lens, floatArrayOf(0.28f, 0.28f, 0.28f), floatArrayOf(hr[0], hr[1] + 0.15f, hr[2] - 0.05f), a2)), cx, cy, s, yaw, 1.4f, edges = false)
        }
    }

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill.shader = RadialGradient(x, y, r, Color.argb(70, Color.red(color), Color.green(color), Color.blue(color)), 0, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, fill); fill.shader = null
    }


    companion object {
        /** The 3D shots, one per scene; names for the log and tests. */
        val SHOTS = listOf("globe", "network", "coins", "helix", "bars", "blocks", "torus", "crystal", "orbit-cubes", "gyroscope", "3d-word",
            "logo-coin", "phone", "rocket", "clock", "padlock", "people", "trend-up", "trend-down", "skyline", "lightbulb", "scales",
            "neural-net", "ai-chip", "server-racks", "cloud", "robot", "chat", "laptop-code", "signal", "blockchain", "vision-eye",
            "vr-headset", "battery", "search", "gears", "quantum", "data-stream",
            "brain", "heart", "car", "airplane", "house", "trophy", "pie-chart", "hourglass", "shield-check", "target", "envelope", "map-pin",
            // 3.27: a 3D character doing a task (the trending character-led explainer style)
            "char-walking", "char-running", "char-typing", "char-thinking", "char-presenting", "char-lifting",
            "char-celebrating", "char-phone", "char-waving", "char-shrugging", "char-reading", "char-detective")

        /** What each shot shows, matched against the scene's own words (spoken line, on-screen text, highlight, picture search). */
        private val TOPICS: List<Pair<Int, Regex>> = listOf(
            22 to "neural|neural networks?|deep learning|training|trained|learns|machine learning|llms?|gpt|parameters|weights|models?",
            23 to "chips?|gpus?|nvidia|processors?|semiconductors?|silicon|compute|tsmc|hardware",
            24 to "servers?|data cent(?:er|re)s?|datacenters?|infrastructure|server farm",
            25 to "cloud|clouds|upload|uploaded|uploads|backup|icloud|saas",
            26 to "robots?|robotic|robotics|humanoids?|automation|automated|machines?",
            27 to "chat|chats|chatbots?|chatgpt|assistants?|conversations?|prompts?|replied|messages?",
            28 to "code|coding|coder|developers?|programmers?|software|programs?|programming|github|laptops?|computers?",
            29 to "wi-?fi|5g|signal|wireless|bluetooth|broadband|connection|connections|connectivity",
            30 to "blockchain|crypto|cryptocurrency|bitcoin|ethereum|tokens?|nfts?|ledger",
            31 to "vision|cameras?|surveillance|tracking|tracked|facial|recognition|watching|scans?|scanned",
            32 to "vr|virtual reality|metaverse|headsets?|augmented reality|vision pro|quest",
            33 to "battery|batteries|charging|charge|power|energy|electricity|evs?|electric cars?",
            34 to "search|searches|searching|search engines?|google search|seo",
            35 to "process|processes|workflow|workflows|efficiency|productivity|mechanism|engine|engines",
            36 to "quantum|qubits?",
            37 to "data|datasets?|information|bytes|terabytes|gigabytes|streams?|streaming|downloads?|binary",
            50 to "walk|walks|walking|walked|journey|commute|commuting|step by step|stroll|path",
            51 to "running|race|racing|rush|rushed|sprint|sprinting|chase|chasing|hurry|jogging|marathon",
            52 to "work|works|working|worked|job|jobs|office|employees?|workers?|typing|coworkers?|boss|career|careers",
            53 to "think|thinks|thinking|thought|wonder|wondering|decide|decided|decision|imagine|consider",
            54 to "explain|explains|explained|teach|teaches|lesson|presentation|presents|shows|showed|report|reports|chart|graph",
            55 to "build|builds|building|built|carry|carries|carried|lift|lifting|heavy|load|delivery|deliver|delivered|package|packages",
            56 to "celebrate|celebrated|celebrating|win|wins|won|winner|success|successful|happy|cheer|achievement|victory",
            57 to "scroll|scrolling|phone|phones|smartphone|social media|tiktok|instagram|texting|feed|notifications?",
            58 to "hello|hi|welcome|meet|introduce|introducing|greet|say hi",
            59 to "nobody knows|no one knows|unknown|confused|confusing|unclear|mystery|no idea|not sure|maybe",
            60 to "read|reads|reading|book|books|study|studies|studied|learn|learning|students?|school|exam",
            61 to "investigate|investigation|detective|look for|looking for|clue|clues|find out|uncover|secret|secrets",
            38 to "brain|brains|mind|minds|thinking|think|memory|memories|neurons?|psychology|iq|intelligence",
            39 to "heart|hearts|love|loved|cardio|pulse|blood|feelings?|emotions?",
            40 to "cars?|vehicles?|driving|drivers?|drive|tesla|uber|traffic|road|roads|automotive",
            41 to "airplanes?|planes?|flights?|flying|airline|airlines|airport|travel|trips?|boeing|airbus",
            42 to "house|houses|home|homes|housing|rent|mortgage|real estate|apartment|property",
            43 to "win|wins|won|winner|winners|trophy|champion|champions|award|awards|best|victory|success",
            44 to "percent|percentage|market share|half of|majority|portion|out of every",
            45 to "wait|waiting|patience|deadline|countdown|running out|hourglass|limited time|too late",
            46 to "safety|safe|protected|protection|insurance|guarantee|guaranteed|trust|trusted|verified|secure",
            47 to "goal|goals|target|targets|aim|aimed|focus|accuracy|precise|hit|strategy",
            48 to "email|emails|mail|letter|letters|inbox|newsletter|message sent|sent",
            49 to "location|locations|map|maps|where|place|places|city of|country of|address|gps|nearby",
            2 to "money|price|prices|cost|costs|pay|paid|pays|paying|dollars?|cash|salary|bank|revenue|profit|income|earn|earned|fee|fees|budget|tax|\\$",
            3 to "dna|genes?|genetic|cells?|health|body|medicine|medical|disease|virus|vaccine|doctor|biology",
            12 to "phones?|smartphones?|iphone|apps?|mobile|screen|screens|texting|notification|tiktok|instagram|whatsapp|social media",
            13 to "rocket|launch|launched|space|nasa|spacex|mars|moon|astronaut|takeoff|liftoff",
            14 to "time|hours?|minutes?|seconds|clock|years? later|decades?|deadline|overnight|every day|daily|late",
            15 to "security|secure|password|passwords|privacy|private|hack|hacked|hackers?|lock|locked|safe|protect|scam|scams|fraud|ban|banned|crackdown|blocked",
            16 to "people|users|subscribers|customers|households|members|employees|workers|population|viewers|fans|followers|families|students|millions of|crowd",
            17 to "grew|grow|growth|rise|rose|rising|increase|increased|doubled|tripled|surge|surged|jump|jumped|soared|record|gained|boom|more than ever",
            18 to "fell|fall|falling|drop|dropped|decline|declined|lost|loss|crash|crashed|plunged|shrink|shrank|collapsed|down by|cut",
            19 to "company|companies|business|businesses|city|cities|factory|office|headquarters|industry|market|corporation|startup|brand|stores?",
            20 to "idea|ideas|invent|invented|invention|innovation|discovery|discovered|solution|genius|breakthrough|creative|smart move",
            0 to "world|global|globally|countries|country|planet|earth|worldwide|international|internet",
            1 to "network|networks|internet|web|online|digital|agents?",
            7 to "diamonds?|gems?|crystal|rare|luxury|precious",
            6 to "loop|cycle|cycles|ring|circle|repeat",
            9 to "balance|balanced|stable|stability|physics|spin",
            8 to "ecosystem|system|parts|pieces|connected|around it",
        ).map { (k, w) -> k to Regex("(?<![\\p{L}\\p{N}])($w)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE) }

        /** Every subject shot the scene's words match, strongest (most mentions) first. */
        fun matches(words: String): List<Int> =
            // 3.27: a character doing the task gets a small boost (character-led explainers are what trend now).
            TOPICS.map { (k, re) -> k to re.findAll(words).count() + (if (k in 50..61) 1 else 0) }.filter { it.second > (if (it.first in 50..61) 1 else 0) }
                .sortedByDescending { it.second }.map { it.first }

        /**
         * Which 3D shot fits a scene, ONLY from what it actually says (owner's rule 3.20: no filler animation):
         * the brand's own logo coin, the stat's number, the chart's real values, the list's items, the subject the
         * words name (money -> coins, phone -> phone, users -> people, growth -> trend up...), and otherwise the
         * scene's own key word in 3D. Never the same subject shot twice in a row (the key word in 3D instead).
         */
        /**
         * 3.22: the 3D shot of every scene of a video (same choice in the pipeline and every painter):
         * relevant to its words, logo and numbers, and not used yet in the video.
         */
        fun planShots(scenes: List<Scene>, hasLogo: (Int) -> Boolean): IntArray {
            val arr = IntArray(scenes.size); var prev = -1; val used = HashSet<Int>()
            val seed = scenes.joinToString { it.say }.hashCode()
            // The subjects the whole video is about (its full script), for scenes that name none of their own.
            val topic = matches(scenes.joinToString(" ") { listOf(it.say, it.text, it.highlight, it.query).joinToString(" ") })
            scenes.forEachIndexed { i, sc ->
                val type = sc.type.lowercase(Locale.ROOT)
                val words = listOf(sc.say, sc.text, sc.highlight, sc.query, sc.value).joinToString(" ")
                val judge = sc.items.size >= 2 && type in setOf("question", "outro")
                val first = pickFresh(type, words, i, prev, used, seed, hasLogo = hasLogo(i), judge = judge)
                // 3.25, owner: never the same animation twice in one video. Already used -> the next most relevant unused one.
                arr[i] = if (first !in used) first else (alternatives(type, words, judge, seed, i) + topic + FALLBACK).firstOrNull { it !in used && it != prev } ?: first
                prev = arr[i]; used += arr[i]
            }
            return arr
        }

        /** Related shots for a scene whose first choice is already used in the video, most relevant first. */
        private fun alternatives(type: String, words: String, judge: Boolean, seed: Int, index: Int): List<Int> {
            val out = ArrayList<Int>()
            if (judge) out += listOf(21, 47, 43, 10) // judge moments: scales, then a target ("who is right?"), a trophy, the question in 3D
            if (type == "stat" || type == "chart") out += listOf(10, 4, 44, 17, 18, 2)
            if (type in setOf("list", "steps", "tier")) out += listOf(5, 35, 4)
            out += matches(words)
            if (AI_WORD.containsMatchIn(words)) out += List(AI_FAMILY.size) { AI_FAMILY[(Math.floorMod(seed, AI_FAMILY.size) + index + it) % AI_FAMILY.size] }
            out += 10
            return out.distinct()
        }

        /** Last resort, still never a repeat: shots that suit almost any explainer line (the exact-data ones left out). */
        private val FALLBACK = listOf(10, 20, 47, 14, 0, 1, 37, 35, 8, 9, 6, 7, 3, 16, 19, 12, 22, 24, 25, 29, 31, 45, 46, 49, 48, 42, 13, 41, 40, 39, 38, 43, 26, 27, 28, 30, 32, 33, 34, 36, 23, 2, 15, 17, 18)

        /**
         * 3.22 (Zach D Films-style bottom half): what a real, free 3D-rendered animation clip for a shot should show.
         * Shots that must stay exact (the official logo coin, the judge scales, real chart values, list blocks, the
         * stat's own number) have no clip search.
         */
        val STAGE_SEARCH: Map<Int, String> = mapOf(
            0 to "earth globe", 1 to "network connections", 2 to "gold coins", 3 to "dna helix", 6 to "torus", 7 to "crystal",
            8 to "abstract cubes", 9 to "gyroscope", 12 to "smartphone", 13 to "rocket launch", 14 to "clock", 15 to "padlock",
            16 to "crowd people", 17 to "growth chart", 18 to "falling chart", 19 to "city skyline", 20 to "light bulb",
            22 to "neural network", 23 to "microchip", 24 to "server room", 25 to "cloud computing", 26 to "robot",
            27 to "chat messages", 28 to "coding laptop", 29 to "wireless signal", 30 to "blockchain", 31 to "eye scan",
            32 to "virtual reality headset", 33 to "battery charging", 34 to "magnifying glass", 35 to "gears", 36 to "quantum computer",
            37 to "data stream", 38 to "brain", 39 to "heart", 40 to "car driving", 41 to "airplane", 42 to "house",
            43 to "trophy", 45 to "hourglass", 46 to "shield", 47 to "target", 48 to "envelope mail", 49 to "map pin",
        )

        /** The AI family: a scene that only says "AI" gets one of these, a different one each time. */
        val AI_FAMILY = listOf(22, 27, 26, 23, 37, 1, 24, 25)
        private val AI_WORD = Regex("(?<![\\p{L}\\p{N}])(ai|a\\.i\\.|artificial intelligence|algorithms?|intelligent)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

        /**
         * 3.21: like [pick], but across a whole video: each scene takes the most relevant shot NOT used yet in this
         * video (so every scene looks different), and plain "AI" lines rotate through the AI family from a
         * per-video starting point ([seed]).
         */
        fun pickFresh(type: String, words: String, index: Int, previous: Int, used: Set<Int>, seed: Int, hasLogo: Boolean = false, judge: Boolean = false): Int {
            val base = pick(type, words, index, previous, hasLogo, judge)
            if (base in setOf(11, 21, 4) || (base == 10 && type in setOf("stat", "question", "hook") && !AI_WORD.containsMatchIn(words))) return base
            val ai = if (AI_WORD.containsMatchIn(words)) List(AI_FAMILY.size) { AI_FAMILY[(Math.floorMod(seed, AI_FAMILY.size) + index + it) % AI_FAMILY.size] } else emptyList()
            val candidates = (matches(words) + ai).distinct()
            return candidates.firstOrNull { it !in used && it != previous } ?: candidates.firstOrNull { it != previous } ?: base
        }

        fun pick(type: String, words: String, index: Int, previous: Int, hasLogo: Boolean = false, judge: Boolean = false): Int {
            val wanted = when {
                judge -> 21 // the A/B poll and the verdict: the viewer weighs both sides
                hasLogo -> 11
                type == "stat" && Regex("\\d").containsMatchIn(words) -> 10
                type == "chart" -> 4
                type == "question" -> 10
                type == "list" || type == "steps" || type == "tier" -> matches(words).firstOrNull { it in setOf(16, 12, 2) } ?: 5
                else -> matches(words).firstOrNull { it != previous } ?: 10
            }
            if (wanted == previous && wanted != 10) return matches(words).firstOrNull { it != previous } ?: 10
            return wanted
        }
    }
}
