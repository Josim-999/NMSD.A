package com.videostudio.app.render

import com.videostudio.app.data.Scene
import java.util.Locale
import kotlin.random.Random

/**
 * The look of every 3D scene in the bottom half. The subject still comes from what the scene says (Scene3D.pick);
 * this varies how it is shown.
 * 3.24: material x camera x stage x entrance. 3.25: + lighting mood and motion, giving 2,048 named styles
 * (8 materials x 8 stages x 8 lights x 4 motions), each with 8 camera moves and 6 entrances, chosen to FIT the
 * moment: a hook gets a bold style, numbers a clean one, good news warm light, bad news noir, AI hologram...
 */
data class StageLook(val material: Int, val camera: Int, val stage: Int, val entrance: Int, val light: Int = 0, val motion: Int = 0) {
    /** A short id, kept in the look history so recent videos never repeat a look. */
    val key: String get() = "$material$camera$stage$entrance$light$motion"
    /** Which of the 2,048 named styles this is (material, stage, light, motion). */
    val style: Int get() = ((material * StageLooks.STAGES.size + stage) * StageLooks.LIGHTS.size + light) * StageLooks.MOTIONS.size + motion
    override fun toString() = "${StageLooks.MATERIALS[material]} ${StageLooks.STAGES[stage]}, ${StageLooks.LIGHTS[light]} light, " +
        "${StageLooks.MOTIONS[motion]} · ${StageLooks.CAMERAS[camera]} · ${StageLooks.ENTRANCES[entrance]}"
}

object StageLooks {
    /** Surface styles from current 3D motion-design trends (glass, clay, holographic, neon...). */
    val MATERIALS = listOf("solid", "glass", "wireframe", "chrome", "clay", "hologram", "toon", "neon", "glitch", "x-ray")
    val CAMERAS = listOf("orbit drift", "dolly push-in", "crane rise", "dutch tilt", "whip zoom", "side parallax", "top-down", "macro close-up")
    val STAGES = listOf("floor grid", "studio backdrop", "starfield", "light rays", "glowing pedestal", "floating dust", "mirror floor", "hex tech",
        // 3.25: AI, tech and ICT stages
        "circuit board", "code rain", "data tunnel", "HUD rings", "blueprint grid")
    val ENTRANCES = listOf("rise", "pop", "spin-in", "drop bounce", "slide-in", "materialize")
    /** 3.25: lighting moods (a key light and a rim light in the mood's colours). */
    val LIGHTS = listOf("neutral", "golden hour", "moonlight", "magenta neon", "sunset", "emerald", "noir", "fire glow", "cyber cyan", "matrix green")
    /** 3.25: how the subject moves while the scene plays. */
    val MOTIONS = listOf("steady", "float", "breathe", "sway")
    /** Named styles: 5,200 (3.25: 2,048 general + the AI/tech/ICT materials, stages and lights). */
    val STYLES = MATERIALS.size * STAGES.size * LIGHTS.size * MOTIONS.size
    /** Every look (style x camera x entrance): 98,304 per subject. */
    val TOTAL = STYLES * CAMERAS.size * ENTRANCES.size

    /** The moment a scene is: decides which styles fit it. */
    enum class Mood { HOOK, NUMBERS, GOOD, BAD, TECH, ORGANIC, JUDGE, ENDING, NEUTRAL }

    private fun words(w: String) = Regex("(?<![\\p{L}\\p{N}])($w)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
    private val GOOD = words("grew|grow|growth|rise|rose|doubled|tripled|record|won|win|wins|winner|success|best|boom|surged|soared|gained|saved|free|breakthrough|love")
    private val BAD = words("fell|fall|lost|loss|crash|crashed|ban|banned|fail|failed|failure|worst|dead|died|death|scam|fraud|hack|hacked|dropped|collapsed|danger|risk|lawsuit|fired|layoffs?")
    private val TECH = words("ai|a\\.i\\.|robots?|chips?|gpus?|data|software|code|cloud|servers?|digital|algorithm|neural|quantum|crypto|bitcoin|internet|online|app|apps|computer|computers|tech|technology|model|models")
    private val ORGANIC = words("health|body|brain|heart|food|sleep|nature|planet|earth|ocean|animals?|plants?|people|family|families|parents|friends|kids|children|life|human|humans|home")

    fun mood(s: Scene, index: Int, last: Int): Mood {
        val type = s.type.lowercase(Locale.ROOT); val w = listOf(s.say, s.text, s.highlight).joinToString(" ")
        return when {
            index == 0 || type == "hook" -> Mood.HOOK
            type == "outro" || index == last -> Mood.ENDING
            type == "question" -> Mood.JUDGE
            type in setOf("stat", "chart", "list", "steps", "tier", "timeline", "compare") -> Mood.NUMBERS
            BAD.containsMatchIn(w) -> Mood.BAD
            GOOD.containsMatchIn(w) -> Mood.GOOD
            TECH.containsMatchIn(w) -> Mood.TECH
            ORGANIC.containsMatchIn(w) -> Mood.ORGANIC
            else -> Mood.NEUTRAL
        }
    }

    /** What fits each moment: materials, cameras, stages, entrances, lights, motions (indexes into the lists above). */
    private class Fit(val m: List<Int>, val c: List<Int>, val s: List<Int>, val e: List<Int>, val l: List<Int>, val mo: List<Int>)
    private val FITS = mapOf(
        Mood.HOOK to Fit(listOf(7, 3, 5, 0, 8), listOf(4, 1, 7), listOf(3, 7, 2, 4, 10), listOf(1, 3, 2), listOf(3, 7, 0, 4, 8), listOf(2, 0, 3)),
        Mood.NUMBERS to Fit(listOf(0, 3, 6, 1), listOf(1, 5, 0, 6), listOf(1, 4, 0, 6), listOf(0, 1, 4), listOf(0, 2, 1), listOf(0, 1)),
        Mood.GOOD to Fit(listOf(3, 0, 4, 1, 6), listOf(2, 1, 0), listOf(4, 3, 5, 1), listOf(0, 1, 3), listOf(1, 4, 5), listOf(1, 2, 3)),
        Mood.BAD to Fit(listOf(2, 0, 7, 3), listOf(3, 6, 1, 7), listOf(3, 2, 6, 0), listOf(3, 4, 2), listOf(6, 2, 7), listOf(3, 0, 2)),
        Mood.TECH to Fit(listOf(5, 2, 7, 1, 3, 8, 9), listOf(0, 5, 7, 1, 4), listOf(8, 9, 10, 11, 12, 7, 2), listOf(5, 2, 1), listOf(8, 9, 2, 3, 5), listOf(1, 2, 0)),
        Mood.ORGANIC to Fit(listOf(4, 1, 0, 6), listOf(0, 7, 2, 5), listOf(5, 1, 4, 6), listOf(0, 1, 4), listOf(1, 5, 4, 0), listOf(1, 2, 3)),
        Mood.JUDGE to Fit(listOf(3, 7, 1, 0), listOf(3, 1, 7), listOf(3, 6, 4), listOf(1, 2, 3), listOf(3, 6, 4, 7), listOf(3, 2)),
        Mood.ENDING to Fit(listOf(3, 1, 0, 4), listOf(2, 0, 1), listOf(6, 4, 3), listOf(0, 1, 5), listOf(1, 4, 0), listOf(1, 0, 2)),
        Mood.NEUTRAL to Fit(MATERIALS.indices.toList(), CAMERAS.indices.toList(), STAGES.indices.toList(), ENTRANCES.indices.toList(), LIGHTS.indices.toList(), MOTIONS.indices.toList()),
    )

    /**
     * 3.25: one look per scene that FITS its moment (see [mood]), with nothing shared with the scene before
     * (material, camera, stage, entrance, light), never a look already used in this video, and never one from the
     * recent history when avoidable. When the fitting choices run out, any look is used rather than a repeat.
     */
    fun plan(scenes: List<Scene>, seed: Long, recent: Collection<String> = emptyList()): List<StageLook> {
        val moods = scenes.mapIndexed { i, s -> mood(s, i, scenes.lastIndex) }
        return planMoods(moods, seed, recent)
    }

    /** Older callers and tests: every scene treated as an ordinary moment. */
    fun plan(count: Int, seed: Long, recent: Collection<String> = emptyList()): List<StageLook> = planMoods(List(count) { Mood.NEUTRAL }, seed, recent)

    private fun planMoods(moods: List<Mood>, seed: Long, recent: Collection<String>): List<StageLook> {
        val rnd = Random(seed)
        val used = HashSet<String>(); val avoid = recent.toHashSet()
        val out = ArrayList<StageLook>(moods.size)
        var prev: StageLook? = null
        for ((i, mood) in moods.withIndex()) {
            val f = FITS.getValue(mood); val any = FITS.getValue(Mood.NEUTRAL)
            var pick: StageLook? = null
            for (attempt in 0 until 600) {
                val fit = if (attempt < 450) f else any // fitting styles first; any style before ever repeating
                val l = StageLook(fit.m.random(rnd), fit.c.random(rnd), fit.s.random(rnd), fit.e.random(rnd), fit.l.random(rnd), fit.mo.random(rnd))
                val p = prev
                if (p != null && (l.material == p.material || l.camera == p.camera || l.stage == p.stage || l.entrance == p.entrance || l.light == p.light)) continue
                if (l.key in used) continue
                if (attempt < 350 && l.key in avoid) continue
                pick = l; break
            }
            val l = pick ?: StageLook(i % MATERIALS.size, (i + 3) % CAMERAS.size, (i + 5) % STAGES.size, i % ENTRANCES.size, (i + 2) % LIGHTS.size, i % MOTIONS.size)
            out += l; used += l.key; prev = l
        }
        return out
    }

    /** Key and rim light colours of each lighting mood. */
    val LIGHT_COLORS: List<Pair<Int, Int>> = listOf(
        0xFFFFFFFF.toInt() to 0xFF9FB4FF.toInt(), 0xFFFFC46B.toInt() to 0xFFFF8A3D.toInt(), 0xFF9CC8FF.toInt() to 0xFF4E6BFF.toInt(),
        0xFFFF4FD8.toInt() to 0xFF5B2CFF.toInt(), 0xFFFF7A59.toInt() to 0xFFB3367A.toInt(), 0xFF5CFFB0.toInt() to 0xFF1E9E7A.toInt(),
        0xFFE6E6E6.toInt() to 0xFF202020.toInt(), 0xFFFF9A3C.toInt() to 0xFFFF2E1F.toInt(),
        0xFF00F0FF.toInt() to 0xFF0066FF.toInt(), 0xFF39FF7A.toInt() to 0xFF0B8F3A.toInt(),
    )
}
