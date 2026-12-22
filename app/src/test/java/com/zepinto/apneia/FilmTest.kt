package com.zepinto.apneia

import android.graphics.Bitmap
import android.graphics.Canvas
import com.zepinto.apneia.sim.Bot
import com.zepinto.apneia.sim.Bot.Go
import com.zepinto.apneia.sim.Bot.Wait
import com.zepinto.apneia.sim.World
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Not a check: draws stills of the bot's run so the look can be judged without a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class FilmTest {
    @Test fun film() {
        val arg = System.getProperty("film").orEmpty()
        assumeTrue(arg.isNotEmpty())
        val dir = File(System.getProperty("filmDir")!!).apply { mkdirs() }
        // 'swim': in, along the surface, still, a dive and up again, in close steps.
        val swim = arg == "swim"
        val (chapter, cp) = if (swim) listOf(0, 0) else (arg.split("-").map { it.toInt() } + 0).take(2)
        val w = World(chapters[chapter].level()).apply { respawn(cp, true) }
        if (swim) w.child.apply { x = 17f; y = 0.1f; onLand = false }
        val p = Painter()
        p.reset(w)
        val bot = Bot(if (swim) listOf(Go(21f, 0.1f), Wait(2.5f), Go(25f, 4f), Go(25.5f, -0.3f, 3f), Wait(2f), Go(18f, 0.1f)) else chapters[chapter].bot.drop(cp).flatten())
        val bmp = Bitmap.createBitmap(1600, 720, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        var n = 0; var frame = 0; var spent = 0L
        while (w.ended < w.level.endLength - 3f && frame < 30 * (if (swim) 15 else 300)) {
            repeat(4) { w.step(bot.next(w)) }
            w.sounds.clear()
            p.update(w, 1f / 30)
            if (if (swim) frame % 4 == 0 else frame % 135 == 20) {
                val a = System.nanoTime()
                p.draw(c, w, 1600, 720, 0f, 0f)
                spent += System.nanoTime() - a
                File(dir, "f%03d.png".format(n++)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            frame++
        }
        println("film: $n frames, ${spent / 1_000_000 / maxOf(1, n)} ms each (software)")
    }
}
