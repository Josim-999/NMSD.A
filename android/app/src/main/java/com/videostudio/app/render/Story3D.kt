package com.videostudio.app.render

import com.videostudio.app.ai.Bangla
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 3.34 (owner: "make the 3D like Zack D. Films, 100% relevant to what is said, more live"): acted-out story props in
 * the style of his shorts, studied from five of them shot by shot (the $50 plushie price tag that drops to $40, the
 * cash register reading TOTAL $0.00, the FIRED / TRANSFER folders, the transplant list, the 24 jars of jam against 6,
 * the top-down crowd where only 3% buy, the shop front). Same studio sky and toolkit as the inside views: solid
 * shaded objects, a fast push-in, one key moment with a red ripple and a small shake, everything moving.
 * The numbers, words and percentages come from the scene's own line.
 */
class Story3D : Explainer3D() {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD); textAlign = Paint.Align.CENTER }
    private val m = Matrix()
    override fun speakBangla(face: android.graphics.Typeface) { super.speakBangla(face); ink.typeface = face }

    /**
     * Draws story prop [kind] (see [NAMES]) [lt] seconds in. [words] is the scene's line, [nums] its numbers in order,
     * [label] its key word.
     */
    fun draw(c: Canvas, kind: Int, lt: Double, cx: Float, cy: Float, size: Float, a1: Int, a2: Int, words: String, label: String) {
        val t = lt.toFloat()
        val push = 1 - (1 - (t / 0.7f).coerceIn(0f, 1f)).pow(3)
        val yaw = YAW[kind % YAW.size] + 0.08f * sin(t * 0.5f) + 0.03f * t
        val pitch = PITCH[kind % PITCH.size]
        cyw = cos(yaw); syw = sin(yaw); cp = cos(pitch); sp = sin(pitch)
        k0 = size * ZOOM[kind % ZOOM.size] * (0.8f + 0.2f * push) * (1f + 0.1f * ((t - 2f) / 2.5f).coerceIn(0f, 1f))
        val e = EVENT[kind % EVENT.size]; val g = t - e
        val shake = if (g in 0f..0.35f) 7f * sin(g * 70f) * (1 - g / 0.35f) else 0f
        ox = cx + shake; oy = cy + size * 0.95f
        groundShadow(c, 2.8f, 2.0f, 60)
        val nums = numbers(words)
        when (kind) {
            0 -> priceTag(c, t, nums, words)
            1 -> register(c, t, nums, words)
            2 -> stamp(c, t, words)
            3 -> rankedList(c, t, words, label, a1)
            4 -> calendar(c, t, nums, words)
            5 -> choices(c, t, nums)
            6 -> crowd(c, t, nums, words)
            else -> shop(c, t, words, label, a1, nums)
        }
        fill.alpha = 255; stroke.alpha = 255
    }

    // ---------------- helpers ----------------

    /** Draws [draw] (a w x h flat picture) onto the 3D quad tl, tr, br, bl (world points), with true perspective. */
    private fun face(c: Canvas, tl: FloatArray, tr: FloatArray, br: FloatArray, bl: FloatArray, w: Float, h: Float, draw: (Canvas) -> Unit) {
        val a = p(tl[0], tl[1], tl[2]); val b = p(tr[0], tr[1], tr[2]); val cc = p(br[0], br[1], br[2]); val d = p(bl[0], bl[1], bl[2])
        m.reset()
        if (!m.setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, floatArrayOf(a[0], a[1], b[0], b[1], cc[0], cc[1], d[0], d[1]), 0, 4)) return
        c.save(); c.concat(m); draw(c); c.restore()
    }

    private fun pill(c: Canvas, x: Float, y: Float, txt: String, bg: Int, fg: Int = Color.WHITE, size: Float = 64f, pop: Float = 1f) {
        if (pop <= 0f) return
        ink.textSize = size; val w = ink.measureText(tr(txt)) + size * 0.9f; val h = size * 1.35f
        c.save(); c.scale(pop, pop, x, y)
        fill.shader = null; fill.color = Color.argb(70, 0, 0, 0); c.drawRoundRect(RectF(x - w / 2 + 4, y - h / 2 + 8, x + w / 2 + 4, y + h / 2 + 8), h / 2, h / 2, fill)
        fill.color = bg; c.drawRoundRect(RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2), h / 2, h / 2, fill)
        ink.color = fg; c.drawText(tr(txt), x, y + size * 0.36f, ink)
        c.restore()
    }

    private fun popAt(t: Float, at: Float, d: Float = 0.3f): Float {
        val f = ((t - at) / d).coerceIn(0f, 1f); if (f <= 0f) return 0f
        val s = 1.70158f; val q = f - 1; return 1 + q * q * ((s + 1) * q + s)
    }

    private fun money(v: Double, sym: String): String = if (bangla != null) Bangla.money(v, sym) else if (v == Math.floor(v) && abs(v) < 1e7) "$sym${v.toLong()}" else "$sym${String.format(Locale.US, "%.2f", v)}"

    private fun currency(words: String) = when {
        words.contains("৳") || words.contains("টাকা") -> "৳"
        words.contains("€") || Regex("(?i)\\beuros?\\b").containsMatchIn(words) -> "€"
        words.contains("£") || Regex("(?i)\\bpounds?\\b").containsMatchIn(words) -> "£"
        words.contains("₹") || Regex("(?i)\\brupees?\\b").containsMatchIn(words) -> "₹"
        else -> "$"
    }

    private val SHIRTS = intArrayOf(Color.rgb(255, 120, 110), Color.rgb(255, 205, 70), Color.rgb(110, 210, 160), Color.rgb(255, 160, 80), Color.rgb(90, 160, 240), Color.rgb(220, 90, 200), Color.rgb(240, 240, 240))

    /** A small solid person seen from above or the side: legs, shirt body, head with hair. */
    private fun person(x: Float, z: Float, seed: Int, shirt: Int = SHIRTS[seed % SHIRTS.size], alpha: Int = 255, step: Float = 0f) {
        // 3.48, owner: no cartoon people. A clean, faceless 3D user icon (a rounded body and a head in one colour),
        // like the person symbol in an infographic; it still counts the crowd for "only 3% bought".
        tube(x, 0.05f, z, x, 0.6f, z, 0.2f, shirt, alpha, 10, 0.22f)
        ball(x, 0.86f, z, 0.15f, mixc(shirt, Color.WHITE, 0.3f), alpha)
    }

    // ---------------- the props ----------------

    private fun priceTag(c: Canvas, t: Float, nums: List<Double>, words: String) {
        val sym = currency(words)
        val pct = Regex("(\\d+(?:\\.\\d+)?)\\s*(%|percent)", RegexOption.IGNORE_CASE).find(words)?.groupValues?.get(1)?.toDoubleOrNull()
        val prices = nums.filter { pct == null || it != pct }
        val old = prices.getOrNull(0); val new = prices.getOrNull(1) ?: old?.let { o -> pct?.let { o * (1 - it / 100) } }
        // the product: a soft plush on a shelf box
        box(0f, 0f, 0f, 2.2f, 0.7f, 1.2f, Color.rgb(245, 245, 250))
        val bob = 0.03f * sin(t * 3f)
        ball(0f, 1.3f + bob, 0f, 0.55f, Color.rgb(255, 170, 190))
        ball(0f, 2.05f + bob, 0f, 0.4f, Color.rgb(255, 180, 200))
        ball(-0.3f, 2.4f + bob, 0f, 0.15f, Color.rgb(255, 140, 170)); ball(0.3f, 2.4f + bob, 0f, 0.15f, Color.rgb(255, 140, 170))
        ball(-0.13f, 2.1f + bob, -0.35f, 0.05f, Color.rgb(30, 30, 40)); ball(0.13f, 2.1f + bob, -0.35f, 0.05f, Color.rgb(30, 30, 40))
        flush(c)
        // the tag on its string, swinging, the old price struck out and the new one stamped on (the key moment)
        val anchor = p(0.38f, 2.35f + bob, -0.1f)
        val ang = 18f * sin(t * 2.4f) * (0.4f + 0.6f * kotlin.math.exp(-t * 0.5f)) + if (t in 1.6f..2.0f) 14f * sin((t - 1.6f) * 30f) * (2.0f - t) * 2.5f else 0f
        c.save(); c.rotate(ang + 5f, anchor[0], anchor[1])
        val tx = anchor[0] + 170f; val ty = anchor[1] + 40f
        stroke.color = Color.rgb(70, 70, 80); stroke.strokeWidth = 4f; c.drawLine(anchor[0], anchor[1], tx - 120f, ty, stroke)
        val tag = android.graphics.Path().apply { moveTo(tx - 130f, ty); lineTo(tx - 80f, ty - 70f); lineTo(tx + 160f, ty - 70f); lineTo(tx + 160f, ty + 70f); lineTo(tx - 80f, ty + 70f); close() }
        fill.color = Color.argb(80, 0, 0, 0); c.save(); c.translate(6f, 10f); c.drawPath(tag, fill); c.restore()
        fill.color = Color.rgb(252, 250, 244); c.drawPath(tag, fill)
        stroke.color = Color.rgb(200, 195, 185); stroke.strokeWidth = 3f; c.drawPath(tag, stroke)
        fill.color = Color.rgb(170, 165, 160); c.drawCircle(tx - 95f, ty, 10f, fill)
        val oldTxt = old?.let { money(it, sym) } ?: if (pct != null) "SALE" else "$sym$$"
        if (new == null || new == old || t < 1.6f) {
            ink.textSize = if (oldTxt.length > 6) 62f else 84f; ink.color = Color.rgb(20, 24, 40); c.drawText(tr(oldTxt), tx + 45f, ty + 28f, ink)
            if (pct != null && old == null) { ink.textSize = 48f; ink.color = Color.rgb(230, 40, 60); c.drawText(tr("-${pct.roundToInt()}%"), tx + 45f, ty + 62f, ink) }
        } else {
            ink.textSize = 44f; ink.color = Color.rgb(140, 140, 150); c.drawText(tr(oldTxt), tx + 45f, ty - 18f, ink)
            stroke.color = Color.rgb(230, 40, 60); stroke.strokeWidth = 6f; val sw = ink.measureText(tr(oldTxt)) / 2
            c.drawLine(tx + 45f - sw - 6f, ty - 30f, tx + 45f + sw + 6f, ty - 30f + 0f, stroke)
            val pop = popAt(t, 1.6f)
            c.save(); c.scale(pop, pop, tx + 45f, ty + 40f)
            ink.textSize = 74f; ink.color = Color.rgb(230, 40, 60); c.drawText(tr(money(new, sym)), tx + 45f, ty + 52f, ink); c.restore()
        }
        c.restore()
        ripple(c, 0f, 0.71f, 0f, t, 1.6f)
    }

    private fun register(c: Canvas, t: Float, nums: List<Double>, words: String) {
        val sym = currency(words)
        val zero = Regex("(?i)spend less|nothing|zero|\\$0|no one bought|nobody bought|stopped buying").containsMatchIn(words)
        val target = if (zero) 0.0 else nums.firstOrNull() ?: 0.0
        val drawer = ((t - 1.5f) / 0.35f).coerceIn(0f, 1f).let { 1 - (1 - it).pow(3) }
        box(0f, 0f, 0f, 3.2f, 0.25f, 2.2f, Color.rgb(250, 250, 252)) // counter
        box(0f, 0.25f, -0.2f - 0.55f * drawer, 1.9f, 0.3f, 1.2f, Color.rgb(205, 210, 218)) // cash drawer
        if (drawer > 0.2f) for (i in 0 until 4) box(-0.6f + i * 0.4f, 0.5f, -0.75f - 0.55f * drawer + 0.5f, 0.32f, 0.04f, 0.5f, Color.rgb(120, 190, 120))
        box(0f, 0.55f, 0f, 2.0f, 0.55f, 1.3f, Color.rgb(232, 234, 238)) // body
        for (r in 0 until 3) for (k in 0 until 5) {
            val pressed = ((t * 6).toInt() + r * 3 + k) % 9 == 0 && t < 1.5f
            box(-0.7f + k * 0.32f, 1.1f - if (pressed) 0.03f else 0f, -0.35f + r * 0.27f, 0.24f, 0.08f, 0.2f, listOf(Color.rgb(255, 120, 110), Color.rgb(255, 210, 90), Color.rgb(110, 210, 160), Color.rgb(250, 250, 250), Color.rgb(120, 170, 240))[(r + k) % 5])
        }
        tube(0.6f, 1.1f, 0.4f, 0.6f, 1.75f, 0.4f, 0.06f, Color.rgb(90, 95, 105))
        box(0.6f, 1.75f, 0.4f, 1.15f, 0.62f, 0.14f, Color.rgb(40, 44, 52))
        flush(c)
        val v = target * ((t - 0.4f) / 1.1f).coerceIn(0f, 1f).toDouble()
        face(c, floatArrayOf(0.08f, 2.3f, 0.32f), floatArrayOf(1.12f, 2.3f, 0.32f), floatArrayOf(1.12f, 1.82f, 0.32f), floatArrayOf(0.08f, 1.82f, 0.32f), 520f, 240f) { cv ->
            fill.color = Color.rgb(8, 30, 18); cv.drawRect(0f, 0f, 520f, 240f, fill)
            ink.color = Color.rgb(90, 255, 150); ink.textSize = 60f; cv.drawText(tr("TOTAL"), 260f, 80f, ink)
            ink.textSize = 92f; cv.drawText(tr(if (bangla != null) Bangla.money(kotlin.math.floor((if (t > 1.5f) target else v).toDouble()), sym) else String.format(Locale.US, "%s%,.2f", sym, if (t > 1.5f) target else v)), 260f, 195f, ink)
        }
        if (drawer > 0.5f) for (k in 0 until 6) { val f = ((t - 1.5f - k * 0.06f) / 0.8f).coerceIn(0f, 1f); if (f in 0.01f..0.99f) dot(-0.8f + k * 0.3f, 0.6f + 1.3f * sin(f * 3.14f), -1.2f, 0.06f, GOLD) }
        flush(c)
        ripple(c, 0f, 0.26f, -0.9f, t, 1.5f)
    }

    private val STAMPS = listOf("FIRED", "HIRED", "APPROVED", "DENIED", "REJECTED", "BANNED", "TRANSFER", "SIGNED", "GUILTY", "SOLD", "PAID", "CANCELLED", "ACCEPTED", "SUED", "VERIFIED")
    private val STAMP_WORDS = mapOf("FIRED" to "fired|laid off|layoffs?|terminated|sacked", "HIRED" to "hired|hiring|job offer", "APPROVED" to "approved|approval|permit|allowed",
        "DENIED" to "denied|refused", "REJECTED" to "rejected|rejection", "BANNED" to "banned|ban|bans", "TRANSFER" to "transfer|transferred|moved to another",
        "SIGNED" to "signed|contract|deal", "GUILTY" to "guilty|convicted|verdict|court", "SOLD" to "sold|sells out|sold out", "PAID" to "paid off|paid",
        "CANCELLED" to "cancel(?:l)?ed|cancel", "ACCEPTED" to "accepted|admitted", "SUED" to "sued|lawsuit|sues", "VERIFIED" to "verified|checked")

    private fun stampWord(words: String): String = STAMPS.firstOrNull { w -> Regex("(?i)(?<![\\p{L}])(${STAMP_WORDS[w]})(?![\\p{L}])").containsMatchIn(words) } ?: "APPROVED"

    private fun stamp(c: Canvas, t: Float, words: String) {
        val word = stampWord(words)
        val red = word in setOf("FIRED", "DENIED", "REJECTED", "BANNED", "GUILTY", "CANCELLED", "SUED")
        val col = if (red) Color.rgb(220, 40, 50) else if (word == "TRANSFER") Color.rgb(60, 70, 200) else Color.rgb(30, 160, 80)
        box(0f, 0f, 0f, 4.2f, 0.3f, 2.8f, Color.rgb(70, 60, 58)) // desk
        box(0f, 0.3f, 0f, 2.2f, 0.04f, 1.6f, Color.rgb(205, 150, 200)) // folder
        box(0.04f, 0.34f, 0.02f, 2.0f, 0.02f, 1.45f, Color.rgb(250, 248, 240)) // paper
        flush(c)
        face(c, floatArrayOf(-0.95f, 0.37f, 0.72f), floatArrayOf(1.0f, 0.37f, 0.72f), floatArrayOf(1.0f, 0.37f, -0.7f), floatArrayOf(-0.95f, 0.37f, -0.7f), 600f, 440f) { cv ->
            fill.color = Color.rgb(200, 200, 205)
            for (i in 0 until 7) cv.drawRect(50f, 50f + i * 50f, 550f - (i % 3) * 90f, 66f + i * 50f, fill)
            if (t >= 1.05f) {
                val pp = popAt(t, 1.05f, 0.2f)
                cv.save(); cv.rotate(-12f, 300f, 220f); cv.scale(pp, pp, 300f, 220f)
                ink.textSize = if (word.length > 7) 84f else 110f; val w = ink.measureText(tr(word)) + 60f
                stroke.color = col; stroke.strokeWidth = 12f; cv.drawRoundRect(RectF(300f - w / 2, 150f, 300f + w / 2, 290f), 16f, 16f, stroke)
                ink.color = col; cv.drawText(tr(word), 300f, 258f, ink); cv.restore()
            }
        }
        // the rubber stamp: comes down hard (the key moment), lifts away
        val down = when { t < 0.5f -> 2.6f; t < 1.05f -> 2.6f - 2.2f * ((t - 0.5f) / 0.55f).pow(2); t < 1.35f -> 0.42f; else -> 0.42f + 2.4f * ((t - 1.35f) / 0.5f).coerceIn(0f, 1f).pow(2) }
        val sx = 0.05f + (if (t > 1.35f) 1.2f * ((t - 1.35f) / 0.5f).coerceIn(0f, 1f) else 0f)
        box(sx, down, 0f, 0.9f, 0.18f, 0.6f, col)
        box(sx, down + 0.18f, 0f, 0.7f, 0.1f, 0.45f, Color.rgb(60, 50, 45))
        tube(sx, down + 0.28f, 0f, sx, down + 0.85f, 0f, 0.1f, Color.rgb(150, 100, 60))
        ball(sx, down + 0.95f, 0f, 0.2f, Color.rgb(170, 115, 70))
        flush(c)
        ripple(c, 0f, 0.38f, 0f, t, 1.05f, col)
    }

    private fun listTitle(words: String): String {
        val w = words.lowercase(Locale.ROOT)
        return when {
            "transplant" in w -> "TRANSPLANT LIST"
            "waiting" in w || "queue" in w || "line" in w -> "WAITING LIST"
            Regex("top \\d+").containsMatchIn(w) -> Regex("top \\d+").find(w)!!.value.uppercase(Locale.ROOT)
            "leaderboard" in w -> "LEADERBOARD"
            else -> "RANKING"
        }
    }

    private fun rankedList(c: Canvas, t: Float, words: String, label: String, a1: Int) {
        box(0f, 0f, 0f, 0.3f, 0.2f, 1.2f, Color.rgb(90, 95, 110))
        tube(0f, 0.2f, 0f, 0f, 0.9f, 0f, 0.07f, Color.rgb(110, 115, 130))
        box(0f, 0.9f, 0f, 2.9f, 2.5f, 0.12f, Color.rgb(250, 250, 252))
        flush(c)
        val who = (if (bangla != null) Bangla.cut(label.trim(), 12) else label.trim().uppercase(Locale.ROOT).take(12)).ifEmpty { "YOU" }
        val move = ((t - 1.0f) / 1.3f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        val pos = 5f - 4f * move // the highlighted row climbs from 6th to 1st
        face(c, floatArrayOf(-1.4f, 3.35f, -0.07f), floatArrayOf(1.4f, 3.35f, -0.07f), floatArrayOf(1.4f, 0.95f, -0.07f), floatArrayOf(-1.4f, 0.95f, -0.07f), 700f, 600f) { cv ->
            fill.color = Color.rgb(230, 40, 50); cv.drawRect(0f, 0f, 700f, 96f, fill)
            ink.color = Color.WHITE; ink.textSize = 54f; cv.drawText(tr(listTitle(words)), 350f, 66f, ink)
            for (i in 0 until 6) {
                val slot = if (i.toFloat() >= pos) i + 1f else i.toFloat()
                if (i == 5) continue
                val y = 120f + slot.coerceAtMost(5f) * 78f
                fill.color = Color.rgb(236, 238, 242); cv.drawRoundRect(RectF(40f, y, 660f, y + 62f), 14f, 14f, fill)
                ink.textSize = 40f; ink.color = Color.rgb(120, 125, 140); cv.drawText(tr("${(slot + 1).toInt()}"), 80f, y + 46f, ink)
                fill.color = Color.rgb(200, 204, 212); cv.drawRoundRect(RectF(130f, y + 20f, 420f - i * 30f, y + 42f), 11f, 11f, fill)
            }
            val y = 120f + pos * 78f
            fill.color = a1; cv.drawRoundRect(RectF(30f, y - 6f, 670f, y + 68f), 18f, 18f, fill)
            ink.color = Color.WHITE; ink.textSize = 46f; cv.drawText(tr("${(pos + 1).roundToInt()}"), 80f, y + 48f, ink)
            ink.textAlign = Paint.Align.LEFT; cv.drawText(tr(who), 130f, y + 48f, ink); ink.textAlign = Paint.Align.CENTER
            if (move in 0.01f..0.99f) { fill.color = Color.WHITE; for (k in 0 until 3) cv.drawCircle(620f, y + 80f + k * 26f, 6f, fill) }
        }
        ripple(c, 0f, 0.02f, 0f, t, 2.3f)
    }

    private val MONTHS = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

    private fun calendar(c: Canvas, t: Float, nums: List<Double>, words: String) {
        val unit = Regex("(?i)(\\d+)\\s*(days?|weeks?|months?|years?)").find(words)
        val month = MONTHS.indexOfFirst { Regex("(?i)\\b${it}[a-z]*\\b").containsMatchIn(words) }
        val target = unit?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 999) ?: 12
        val unitName = unit?.groupValues?.get(2)?.uppercase(Locale.ROOT)?.let { if (it.endsWith("S")) it else it + "S" }
        box(0f, 0f, 0f, 3.6f, 0.2f, 2.2f, Color.rgb(245, 245, 248))
        box(0f, 0.2f, 0.25f, 2.2f, 2.2f, 0.35f, Color.rgb(60, 64, 78)) // the stand
        for (k in 0 until 5) tube(-0.8f + k * 0.4f, 2.35f, -0.05f, -0.8f + k * 0.4f, 2.55f, -0.05f, 0.05f, Color.rgb(170, 175, 185))
        flush(c)
        val turns = ((t - 0.5f) / 0.18f).coerceIn(0f, 16f).toInt()
        val shown = if (unitName != null) min(target, max(1, (target * turns / 12f).roundToInt())) else turns
        fun page(cv: Canvas, idx: Int) {
            fill.color = Color.rgb(252, 252, 250); cv.drawRect(0f, 0f, 500f, 500f, fill)
            fill.color = Color.rgb(230, 45, 50); cv.drawRect(0f, 0f, 500f, 130f, fill)
            ink.color = Color.WHITE; ink.textSize = 80f
            cv.drawText(tr(if (unitName != null) unitName else MONTHS[Math.floorMod((if (month >= 0) month else 0) + idx, 12)]), 250f, 95f, ink)
            ink.color = Color.rgb(25, 28, 40); ink.textSize = 250f
            cv.drawText(tr(if (unitName != null) "$idx" else "${1 + Math.floorMod(idx * 7, 28)}"), 250f, 400f, ink)
        }
        face(c, floatArrayOf(-1.0f, 2.35f, 0.07f), floatArrayOf(1.0f, 2.35f, 0.07f), floatArrayOf(1.0f, 0.35f, 0.07f), floatArrayOf(-1.0f, 0.35f, 0.07f), 500f, 500f) { page(it, shown) }
        // the page before flies off, curling up and away
        val f = (((t - 0.5f) / 0.18f) % 1f).coerceIn(0f, 1f)
        if (t > 0.5f && turns < 16 && f < 0.9f) {
            val lift = f * 1.6f
            face(c, floatArrayOf(-1.0f + 0.4f * f, 2.35f + lift, 0.07f - 0.8f * f), floatArrayOf(1.0f + 0.4f * f, 2.35f + lift, 0.07f - 0.8f * f),
                floatArrayOf(1.0f + 0.6f * f, 0.35f + 2.2f * f + lift, 0.07f - 1.4f * f), floatArrayOf(-1.0f + 0.6f * f, 0.35f + 2.2f * f + lift, 0.07f - 1.4f * f), 500f, 500f) { page(it, max(0, shown - 1)) }
        }
        ripple(c, 0f, 0.21f, 0f, t, 3.4f)
    }

    private val JAMS = intArrayOf(Color.rgb(170, 30, 50), Color.rgb(240, 140, 30), Color.rgb(110, 40, 120), Color.rgb(200, 60, 90), Color.rgb(90, 140, 40), Color.rgb(230, 190, 50))

    private fun choices(c: Canvas, t: Float, nums: List<Double>) {
        val many = (nums.firstOrNull()?.toInt() ?: 24).coerceIn(2, 24)
        val few = nums.getOrNull(1)?.toInt()?.takeIf { it in 1 until many }
        box(0f, 1.0f, 0f, 3.6f, 0.12f, 1.6f, Color.rgb(170, 115, 70)) // table top
        for (x in listOf(-1.6f, 1.6f)) for (z in listOf(-0.65f, 0.65f)) tube(x, 0f, z, x, 1.0f, z, 0.06f, Color.rgb(50, 50, 55))
        val gone = if (few != null) ((t - 1.6f) / 0.5f).coerceIn(0f, 1f) else 0f
        val rows = if (many > 12) 2 else 1; val perRow = (many + rows - 1) / rows
        for (i in 0 until many) {
            val r = i / perRow; val k = i % perRow
            val leaving = few != null && i >= few
            val x = -1.6f + 3.2f * (k + 0.5f) / perRow
            val z = if (rows == 2) (if (r == 0) 0.35f else -0.35f) else 0f
            val a = if (leaving) (255 * (1 - gone)).toInt() else 255
            val y0 = 1.12f + (if (leaving) 0.6f * gone else 0f) + 0.05f * popAt(t, 0.1f + i * 0.04f).let { 1 - it }
            val picked = few != null && i == 0 && t > 2.4f || few == null && i == many / 2 && t > 2.2f
            val lift = if (picked) 0.8f * ((t - (if (few != null) 2.4f else 2.2f)) / 0.5f).coerceIn(0f, 1f) else 0f
            val jr = (1.3f / perRow).coerceIn(0.1f, 0.22f)
            tube(x, y0 + lift, z, x, y0 + lift + jr * 2.2f, z, jr, JAMS[i % JAMS.size], a, 10)
            tube(x, y0 + lift + jr * 2.2f, z, x, y0 + lift + jr * 2.6f, z, jr * 1.05f, Color.rgb(230, 230, 235), a, 10)
            if (picked) tube(x + 1.6f, y0 + lift + jr * 1.2f, z - 0.3f, x + jr, y0 + lift + jr * 1.2f, z, 0.11f, Color.rgb(240, 205, 180))
        }
        flush(c)
        val pTop = p(0f, 3.0f, 0f)
        pill(c, pTop[0], pTop[1], if (few != null && t > 1.6f) "$few" else "$many", if (few != null && t > 1.6f) Color.rgb(30, 160, 80) else Color.rgb(230, 40, 50), pop = popAt(t, 0.3f))
        ripple(c, 0f, 1.13f, 0f, t, if (few != null) 2.4f else 2.2f)
    }

    private fun crowd(c: Canvas, t: Float, nums: List<Double>, words: String) {
        val pct = Regex("(\\d+(?:\\.\\d+)?)\\s*(%|percent)", RegexOption.IGNORE_CASE).find(words)?.groupValues?.get(1)?.toDoubleOrNull()
            ?: nums.firstOrNull { it in 0.0..100.0 } ?: 30.0
        val n = 60; val chosen = max(1, (n * pct / 100).roundToInt()).coerceAtMost(n)
        val mark = ((t - 1.2f) / 0.4f).coerceIn(0f, 1f)
        // which ones: spread out, the same every frame
        val pick = (0 until n).sortedBy { (it * 7919 + 13) % 97 }.take(chosen).toSet()
        for (i in 0 until n) {
            val col = i % 10; val row = i / 10
            val x = -2.25f + col * 0.5f + 0.08f * sin(i * 1.7f)
            val z = 1.4f - row * 0.5f - ((t * 0.25f) % 0.5f) + 0.08f * cos(i * 2.3f)
            val base = SHIRTS[i % SHIRTS.size]
            val shirt = if (i in pick) mixc(base, Color.rgb(40, 200, 90), mark) else mixc(base, Color.rgb(190, 195, 205), mark * 0.85f)
            if (i in pick && mark > 0.5f) dot(x, 0.02f, z, 0.16f, Color.rgb(60, 230, 110), (200 * mark).toInt())
            person(x, z, i, shirt, step = t * 6f + i)
        }
        flush(c)
        val top = p(0f, 2.6f, 0f)
        pill(c, top[0], top[1], (if (pct == Math.floor(pct)) pct.toInt().toString() else pct.toString()) + "%", Color.rgb(30, 170, 80), pop = popAt(t, 1.2f))
        ripple(c, 0f, 0.02f, 0f, t, 1.2f, Color.rgb(40, 200, 90))
    }

    private fun shop(c: Canvas, t: Float, words: String, label: String, a1: Int, nums: List<Double>) {
        val name = (if (bangla != null) Bangla.cut(label.trim(), 14) else label.trim().uppercase(Locale.ROOT).take(14)).ifEmpty { "STORE" }
        box(0f, 0f, 0f, 4.6f, 0.08f, 2.6f, Color.rgb(170, 175, 185)) // pavement
        box(0f, 0.08f, 0.6f, 3.8f, 2.6f, 0.6f, Color.rgb(90, 170, 220)) // facade
        val door = ((t - 1.2f) / 0.4f).coerceIn(0f, 1f) * (1 - ((t - 2.6f) / 0.4f).coerceIn(0f, 1f))
        box(1.2f, 0.08f, 0.28f, 0.7f, 1.5f, 0.06f, Color.rgb(200, 230, 245), (255 * (1 - door * 0.7f)).toInt())
        for (k in 0 until 8) box(-1.7f + k * 0.48f, 2.0f, 0.12f - 0.12f, 0.48f, 0.12f, 0.6f, if (k % 2 == 0) Color.rgb(240, 70, 80) else Color.rgb(250, 250, 250)) // awning
        val walk = ((t - 0.3f) / 2.0f).coerceIn(0f, 1f)
        // 3.48: no walking people in front of the shop (owner: no cartoon humans); a delivery box slides to the door.
        box(2.4f - 1.2f * walk, 0.08f, -0.5f, 0.42f, 0.36f, 0.42f, Color.rgb(196, 150, 96))
        flush(c)
        // the window with full shelves, and the sign
        face(c, floatArrayOf(-1.7f, 1.85f, 0.29f), floatArrayOf(0.7f, 1.85f, 0.29f), floatArrayOf(0.7f, 0.4f, 0.29f), floatArrayOf(-1.7f, 0.4f, 0.29f), 720f, 440f) { cv ->
            fill.color = Color.rgb(40, 60, 90); cv.drawRect(0f, 0f, 720f, 440f, fill)
            for (r in 0 until 3) { fill.color = Color.rgb(220, 225, 235); cv.drawRect(20f, 120f + r * 120f, 700f, 132f + r * 120f, fill)
                for (k in 0 until 11) { fill.color = SHIRTS[(r * 3 + k) % SHIRTS.size]; val h = 50f + (k * 13 % 30); cv.drawRoundRect(RectF(36f + k * 60f, 118f + r * 120f - h, 80f + k * 60f, 118f + r * 120f), 10f, 10f, fill) } }
            fill.color = Color.argb(60, 255, 255, 255); cv.drawRect(0f, 0f, 260f, 440f, fill)
            val sale = nums.firstOrNull()
            cv.save(); cv.rotate(8f * sin(t * 2f), 560f, 40f)
            fill.color = Color.rgb(230, 40, 50); cv.drawRect(470f, 60f, 660f, 200f, fill)
            ink.color = Color.WHITE; ink.textSize = 50f; cv.drawText(tr("SALE"), 565f, 115f, ink)
            if (sale != null) { ink.textSize = 54f; cv.drawText(tr(if (Regex("%|percent").containsMatchIn(words)) "${sale.toInt()}%" else money(sale, currency(words))), 565f, 180f, ink) }
            cv.restore()
        }
        face(c, floatArrayOf(-1.9f, 2.65f, 0.28f), floatArrayOf(1.9f, 2.65f, 0.28f), floatArrayOf(1.9f, 2.15f, 0.28f), floatArrayOf(-1.9f, 2.15f, 0.28f), 900f, 120f) { cv ->
            fill.color = Color.rgb(250, 250, 252); cv.drawRect(0f, 0f, 900f, 120f, fill)
            ink.color = a1; ink.textSize = if (name.length > 10) 70f else 88f; cv.drawText(tr(name), 450f, 90f, ink)
        }
        ripple(c, 1.2f, 0.09f, 0.1f, t, 1.2f)
    }

    private fun mixc(a: Int, b: Int, f: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt())

    companion object {
        /** The story props, in order (Scene3D shots after the inside views). */
        val NAMES = listOf("story-price-tag", "story-cash-register", "story-stamp", "story-ranked-list", "story-calendar", "story-choices", "story-crowd-percent", "story-shop")

        /** What each prop is about, matched against what the scene says. */
        val WORDS = listOf(
            "price|prices|priced|pricing|cheaper|expensive|discounts?|discounted|on sale|price tags?|marked down|deflation|inflation|plushies?|\\$\\d+",
            "cash registers?|checkout|cashiers?|spend|spends|spending|spent|receipts?|tills?|purchases?|shoppers? (?:pay|paid)",
            "fired|laid off|layoffs?|terminated|hired|approved|denied|rejected|banned|transfer|transferred|signed|contract|sued|lawsuit|guilty|convicted|verdict|stamped|paperwork|application|permit",
            "waiting lists?|transplant lists?|priority lists?|ranked|ranking|rankings|leaderboard|top \\d+|queue|moved up|jumped the line|first in line|up the list",
            "calendar|deadline|next week|next month|next year|weeks later|months later|days later|a year later|january|february|march|april|june|july|august|september|october|november|december|\\d+ days|\\d+ weeks|\\d+ months",
            "choices?|options?|choose|chose|chosen|picked|selection|variety|too many|jars?|flavou?rs?|alternatives",
            "\\d+(?:\\.\\d+)? ?%|\\d+ percent",
            "stores?|shops?|shopping|retail|retailers?|supermarkets?|malls?|boutiques?|restaurants?|bakery|bakeries|cafes?|storefront|plushies?",
        ).map { Regex("(?<![\\p{L}\\p{N}])($it)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE) }

        private val YAW = floatArrayOf(-0.35f, -0.45f, -0.2f, -0.25f, -0.3f, -0.35f, -0.15f, -0.3f)
        private val PITCH = floatArrayOf(0.15f, 0.35f, 0.8f, 0.12f, 0.18f, 0.45f, 1.05f, 0.2f)
        private val ZOOM = floatArrayOf(0.9f, 0.95f, 0.9f, 0.72f, 0.85f, 1.0f, 0.85f, 0.8f)
        private val EVENT = floatArrayOf(1.6f, 1.5f, 1.05f, 2.3f, 9f, 2.4f, 1.2f, 1.2f)

        /** The numbers a line says, in order ("$1,200" -> 1200). */
        fun numbers(words: String): List<Double> = Regex("(\\d[\\d,]*(?:\\.\\d+)?)").findAll(words).mapNotNull { it.value.replace(",", "").toDoubleOrNull() }.toList()
    }
}
