package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.FunSkit
import com.videostudio.app.data.Project
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.render.Toon2D
import com.videostudio.app.voice.Word
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.32: Fun Video Studio skits are one full-screen 2D cartoon (no picture half, no 3D half). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V332Toon2DTest {
    private fun skit(setting: String, poses: List<String>, three: Boolean = false): Project {
        val cast = if (three) """[{"name":"Leo","gender":"male","age":"kid"},{"name":"Rose","gender":"female","age":"adult"},{"name":"Walt","gender":"male","age":"old"}]"""
            else """[{"name":"Leo","gender":"male","age":"adult","shirt":"#2F80ED"},{"name":"Rose","gender":"female","age":"adult","shirt":"#EB5757"}]"""
        val lines = poses.mapIndexed { i, pose ->
            """{"say":"Line number ${i + 1} is said right here","type":"${if (pose == "laugh") "laugh" else "skit"}","speaker":${i % (if (three) 3 else 2)},"pose":"$pose","setting":"$setting","emphasis":"here","cut":${i == 3}}"""
        }
        val p = Project(id = "toon-$setting", topic = "test", format = "fun")
        FunSkit.apply(p, JSONObject("""{"title":"T","header":"When the teacher asks 😂😂","cast":$cast,"scenes":[${lines.joinToString(",")}]}"""))
        return p
    }

    private fun render(p: Project, name: String): List<Bitmap> {
        val words = ArrayList<Word>(); var t = 0.0
        for (s in p.scenes) { for (w in s.say.split(" ")) { words += Word(w, t, t + 0.28); t += 0.33 }; t += 0.2 }
        val timeline = Timeline(p.scenes, words, t + 0.6)
        val painter = ScenePainter(ApplicationProvider.getApplicationContext(), p.scenes, timeline, Palettes.find("electric"), "", emptyMap(),
            skit = ScenePainter.Skit(p.header, p.cast.indices.map { FunSkit.character(p, it) }))
        val out = File("build/frames/toon").apply { mkdirs() }
        val shots = timeline.spans.map { it.start + minOf(1.2, (it.end - it.start) * 0.6) }
        val frames = shots.mapIndexed { k, at ->
            val bmp = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp); c.scale(0.5f, 0.5f)
            painter.draw(c, at)
            File(out, "${name}_$k.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
            bmp
        }
        painter.release()
        return frames
    }

    @Test
    fun fullScreenCartoonEverywhere() {
        val poses = listOf("talk", "think", "proud", "point", "facepalm", "shock", "angry", "shrug", "laugh")
        for (setting in FunSkit.SETTINGS) {
            val frames = render(skit(setting, poses), setting)
            for ((k, bmp) in frames.withIndex()) {
                // Full screen: the top half is the cartoon place too (not a picture slot), the bottom has the cast.
                val top = (40 until 480 step 20).map { bmp.getPixel(270, it) }.toSet()
                val bottom = (480 until 900 step 12).map { bmp.getPixel(200, it) }.toSet() + (480 until 900 step 12).map { bmp.getPixel(380, it) }.toSet()
                assertTrue("$setting frame $k: top half empty", top.size > 2)
                assertTrue("$setting frame $k: bottom half empty", bottom.size > 5)
            }
        }
    }

    @Test
    fun threeCharactersAndEveryPose() {
        val all = listOf("talk", "dance", "cry", "sad", "think", "shock", "proud", "angry", "facepalm", "shrug", "point", "laugh")
        render(skit("party", all, three = true), "cast3")
    }

    @Test
    fun twistIsTheLineBeforeTheBigReaction() {
        val p = skit("classroom", listOf("talk", "talk", "think", "talk", "talk", "proud", "shock", "talk", "laugh"))
        val words = p.scenes.flatMapIndexed { i, s -> listOf(Word(s.say, i * 2.0, i * 2.0 + 1.5)) }
        val toon = Toon2D(p.scenes, Timeline(p.scenes, words, p.scenes.size * 2.0), p.cast.indices.map { FunSkit.character(p, it) })
        assertEquals(5, toon.twist)
        // No picture searches are needed for a skit anymore, and the prompt does not ask for them.
        assertTrue(!FunSkit.prompt(p).contains("PHOTO"))
    }
}
