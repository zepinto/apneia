package com.zepinto.apneia

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app must open whatever progress an earlier version saved. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ProgressTest {
    private fun open(chapter: Int, place: Int) {
        val c = RuntimeEnvironment.getApplication()
        c.getSharedPreferences("apneia", Context.MODE_PRIVATE).edit().putInt("chapter", chapter).putInt("reached", place).commit()
        val v = GameView(c, Audio(c))
        v.layout(0, 0, 1600, 720)
        v.draw(Canvas(Bitmap.createBitmap(1600, 720, Bitmap.Config.ARGB_8888)))
    }

    @Test fun opensAtEveryPlace() { for (ch in chapters.indices) for (p in chapters[ch].bot.indices) open(ch, p) }
    @Test fun opensWhenEverythingIsFinished() = open(chapters.size, 0)
    @Test fun opensWithProgressFromALaterVersion() = open(chapters.size + 3, 9)
    @Test fun everyChapterHasOneListOfMovesForEachPlace() { for (c in chapters) assertEquals(c.level().checkpoints.size, c.bot.size) }
}
