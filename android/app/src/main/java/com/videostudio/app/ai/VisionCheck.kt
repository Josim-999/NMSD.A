package com.videostudio.app.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Looks at a picture before it goes into the video (3.9): Gemini Flash says whether it really shows what
 * the scene is about. Stops museum guitars, sarcophagi and trail signs behind a line about AI.
 */
class VisionCheck(apiKey: String, private val notice: (String) -> Unit = {}, freeKeys: List<String> = emptyList()) {
    /** 3.27 (free first): the free Gemini keys look first, the paid key only when none of them can answer. */
    private val keys: List<Gemini> = freeKeys.mapIndexed { i, k -> Gemini(k, notice = {}, strict = true, maxWaitMs = 0, scope = "vision${i + 1}") } +
        listOfNotNull(apiKey.takeIf { it.isNotBlank() }?.let { Gemini(it, notice = {}, strict = true, maxWaitMs = 8_000) })
    private val gemini = keys.lastOrNull() ?: Gemini(apiKey, notice = {}, strict = true, maxWaitMs = 8_000)
    private val chain: List<String> by lazy { Gemini.visionChain(runCatching { gemini.available() }.getOrDefault(emptyList())) }

    /** Asks each key in turn until one answers. */
    private fun ask(prompt: String, jpeg: ByteArray, temperature: Double = 0.8): String? {
        for (g in keys) runCatching { return g.generate(prompt, chain.first(), fallbacks = chain.drop(1).take(2), image = jpeg, temperature = temperature).text }
        return null
    }

    /** true = fits, false = unrelated, null = could not check (no quota or no internet). */
    fun fits(image: File, query: String, line: String): Boolean? {
        val jpeg = small(image) ?: return null
        return ask(prompt(query, line), jpeg)?.let { answer(it) }
    }

    /** true only when the picture is clearly the brand's official logo or app icon. */
    fun isOfficialLogo(image: File, brand: String, domain: String): Boolean? {
        val jpeg = small(image) ?: return null
        return ask(logoPrompt(brand, domain), jpeg, temperature = 0.0)?.let { answer(it) }
    }

    companion object {
        fun logoPrompt(brand: String, domain: String) = """
You check logos for a short educational video. A wrong logo damages the channel's reputation.
Is this image the official logo or official app icon of "$brand"${if (domain.isNotBlank()) " (official website $domain)" else ""}?
Answer with exactly one word.
YES: it is clearly that brand's real logo or icon (its current or a recent official version), sharp enough to recognise.
NO: it is another company's or product's logo, a generic symbol, a letter placeholder, a photo, a fan-made or very old version, or too blurry to recognise.
""".trim()

        fun prompt(query: String, line: String) = """
You check background pictures for a short educational video, so viewers never see something unrelated.
The narrator says: "${line.take(300)}"
The picture should show: "$query"
Answer with exactly one word.
YES: the picture clearly shows that subject, or something directly about it (the same kind of object, place, technology or activity).
NO: it shows something unrelated or misleading (a different object, place, era or topic; a random sign, map, artwork or document).
""".trim()

        /** Reads YES/NO; anything unclear counts as NO (a wrong picture is worse than none). */
        fun answer(text: String): Boolean = text.trim().uppercase().let { it.startsWith("YES") && !it.startsWith("YES, BUT") }

        /** A 384 px JPEG: enough to judge, quick to send. */
        fun small(f: File): ByteArray? = runCatching {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, b)
            var sample = 1
            while (maxOf(b.outWidth, b.outHeight) / (sample * 2) >= 384) sample *= 2
            val bmp = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            ByteArrayOutputStream().use { o -> bmp.compress(Bitmap.CompressFormat.JPEG, 80, o); bmp.recycle(); o.toByteArray() }
        }.getOrNull()
    }
}
