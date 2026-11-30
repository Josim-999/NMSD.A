package com.videostudio.app.render

import android.graphics.Canvas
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

    private class Face(val pts: FloatArray, val depth: Float, val color: Int)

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
                faces += Face(pts, mz, shadeColor(it.color, shade))
            }
        }
        faces.sortByDescending { it.depth }
        for (f in faces) {
            path.reset(); path.moveTo(f.pts[0], f.pts[1])
            var i = 2; while (i < f.pts.size) { path.lineTo(f.pts[i], f.pts[i + 1]); i += 2 }
            path.close()
            fill.color = f.color; fill.alpha = alpha
            c.drawPath(path, fill)
            if (edges) { edge.color = Color.argb(alpha * 40 / 255, 255, 255, 255); c.drawPath(path, edge) }
        }
    }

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

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill.shader = RadialGradient(x, y, r, Color.argb(70, Color.red(color), Color.green(color), Color.blue(color)), 0, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, fill); fill.shader = null
    }


    companion object {
        /** The 3D shots, one per scene; names for the log and tests. */
        val SHOTS = listOf("globe", "network", "coins", "helix", "bars", "blocks", "torus", "crystal", "orbit-cubes", "gyroscope", "3d-word",
            "logo-coin", "phone", "rocket", "clock", "padlock", "people", "trend-up", "trend-down", "skyline", "lightbulb", "scales")

        /** What each shot shows, matched against the scene's own words (spoken line, on-screen text, highlight, picture search). */
        private val TOPICS: List<Pair<Int, Regex>> = listOf(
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
            1 to "ai|artificial intelligence|data|network|model|models|agents?|cloud|servers?|computers?|chips?|robots?|algorithm|online|software|digital",
            7 to "diamonds?|gems?|crystal|rare|luxury|precious",
            6 to "loop|cycle|cycles|ring|circle|repeat",
            9 to "balance|balanced|stable|stability|physics|spin",
            8 to "ecosystem|system|parts|pieces|connected|around it",
        ).map { (k, w) -> k to Regex("(?<![\\p{L}\\p{N}])($w)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE) }

        /** Every subject shot the scene's words match, strongest (most mentions) first. */
        fun matches(words: String): List<Int> =
            TOPICS.map { (k, re) -> k to re.findAll(words).count() }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }

        /**
         * Which 3D shot fits a scene, ONLY from what it actually says (owner's rule 3.20: no filler animation):
         * the brand's own logo coin, the stat's number, the chart's real values, the list's items, the subject the
         * words name (money -> coins, phone -> phone, users -> people, growth -> trend up...), and otherwise the
         * scene's own key word in 3D. Never the same subject shot twice in a row (the key word in 3D instead).
         */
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
