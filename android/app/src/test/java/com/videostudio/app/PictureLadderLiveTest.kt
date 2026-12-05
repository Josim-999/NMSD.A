package com.videostudio.app

import com.videostudio.app.ai.MediaFinder
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** LIVE_NET=1 (3.30): how many different pictures the no-key sources give for the subjects of a typical tech video. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PictureLadderLiveTest {
    @Test fun twentyPicturesWithoutKeys() {
        assumeTrue(System.getenv("LIVE_NET") == "1")
        val dir = File("build/ladder").apply { deleteRecursively(); mkdirs() }
        val finder = MediaFinder(File(dir, "cache"), log = { println("LADDER $it") })
        val t0 = System.currentTimeMillis()
        val topic = finder.findArticle("AI agents cybersecurity")
        println("LADDER topic article: '$topic'")
        for (w in listOf("Nvidia", "ChatGPT", "Sam Altman")) println("LADDER gallery $w: " + finder.articleImages(w).take(4))
        var n = 0
        for (w in listOf("Nvidia", "OpenAI", "ChatGPT", "Sam Altman", topic)) {
            repeat(5) { k ->
                val hit = runCatching { finder.photo("", w, File(dir, "${w.hashCode()}_$k.jpg")) }.getOrNull()
                if (hit != null) n++
                println("LADDER $w #$k -> ${hit?.credit?.take(90)}")
            }
        }
        println("LADDER total $n pictures in ${(System.currentTimeMillis() - t0) / 1000} s")
        org.junit.Assert.assertTrue("only $n pictures", n >= 15)
    }
}
