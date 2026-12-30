package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Look
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.SceneMedia
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.voice.Word
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.58: paints every scene type of a Bangla video, in every caption style, to build/frames_bn for a visual check. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BanglaFramesTest {
    private val scenes = listOf(
        Scene("শীতে আপনার ফোন কেন হঠাৎ বন্ধ হয়ে যায়?", type = "hook", text = "শীতে ফোন বন্ধ হয় কেন?", emoji = "🥶"),
        Scene("মাইনাস ২০ ডিগ্রিতে ব্যাটারির ৫০ শতাংশ শক্তি উধাও।", type = "stat", value = "50%", label = "শক্তি হারায় -20°C-তে"),
        Scene("তিনটা জিনিস তখন ধীর হয়ে যায়।", type = "list", text = "কী কী ধীর হয়", items = listOf("আয়নের চলাচল কমে", "রেজিস্ট্যান্স বাড়ে", "ভোল্টেজ পড়ে যায়")),
        Scene("সবাই ভাবে ব্যাটারি নষ্ট, আসলে তা না।", type = "compare", leftText = "ব্যাটারি নষ্ট হয়ে গেছে", rightText = "গরম হলেই আবার ঠিক"),
        Scene("ফোনটা ভেতরের পকেটে রাখুন।", type = "statement", text = "ফোন রাখুন ভেতরের পকেটে", highlight = "ভেতরের"),
        Scene("হৃৎপিণ্ড রক্ত পাম্প করে সারা শরীরে।", type = "photo", text = "হৃৎপিণ্ড কীভাবে চলে", query = "heart"),
        Scene("দুই বছরে ব্যবহারকারী ৭০ লাখ থেকে ২ কোটি।", type = "chart", text = "ব্যবহারকারী বেড়েছে", items = listOf("প্রথম বছর: 70 লাখ", "দ্বিতীয় বছর: 2 কোটি")),
        Scene("১৯৯১ সালে প্রথম লিথিয়াম ব্যাটারি বাজারে আসে।", type = "timeline", text = "ব্যাটারির গল্প", items = listOf("1991 — প্রথম লিথিয়াম ব্যাটারি", "2007 — স্মার্টফোনের যুগ শুরু")),
        Scene("কোম্পানি ১২০০ কর্মী ছাঁটাই করেছে।", type = "statement", text = "১২০০ কর্মী ছাঁটাই", highlight = "ছাঁটাই"),
        Scene("এটা কি ব্যাটারির দোষ, নাকি ফোনের?", type = "question", text = "দোষটা আসলে কার?", items = listOf("ব্যাটারির দোষ", "ফোনের দোষ")),
        Scene("তাই শীতে ফোন বন্ধ হলে ভয় পাবেন না।", type = "outro", text = "আপনার রায় কী?", items = listOf("হ্যাঁ, গরম রাখব", "না, দরকার নেই"), emoji = "💬"),
    )

    @Test fun paintsBangla() {
        val words = ArrayList<Word>(); var t = 0.0
        for (s in scenes) { for (w in s.say.split(" ")) { words.add(Word(w.trimEnd('।', '?', ','), t, t + 0.3)); t += 0.35 }; t += 0.6 }
        val timeline = Timeline(scenes, words, t)
        val out = File("build/frames_bn").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        fun photo() = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(0xFF2A9D8F.toInt()) }
        // look (captions, transition, background), split screen or not
        val looks = listOf(Look(0, 0, 0) to true, Look(1, 0, 1) to false, Look(2, 0, Look.GLASS) to false, Look(3, 0, Look.KINETIC) to true, Look(1, 0, Look.PAPER) to true, Look(0, 0, Look.GLASS) to true)
        for ((k, l) in looks.withIndex()) {
            val sheet = Bitmap.createBitmap(270 * 6, 480 * 2, Bitmap.Config.ARGB_8888); val sc = Canvas(sheet)
            val painter = ScenePainter(ApplicationProvider.getApplicationContext(), scenes, timeline, Palettes.find("electric"), "", mapOf(5 to SceneMedia.Lazy { SceneMedia.Photo(photo()) }), look = l.first, split3d = l.second)
            for (span in timeline.spans) {
                val bmp = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.5f, 0.5f)
                painter.draw(c, span.start + (span.end - span.start) * 0.85)
                assertTrue("scene ${span.index} looks blank", (0 until 960 step 20).map { bmp.getPixel(270, it) }.toSet().size > 3)
                if (k == 0) File(out, "s${span.index}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                sc.drawBitmap(Bitmap.createScaledBitmap(bmp, 270, 480, true), 270f * (span.index % 6), 480f * (span.index / 6), null)
            }
            painter.release()
            File(out, "sheet_$k.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
