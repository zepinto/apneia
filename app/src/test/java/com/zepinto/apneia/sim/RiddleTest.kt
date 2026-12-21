package com.zepinto.apneia.sim

import com.zepinto.apneia.sim.Bot.*
import org.junit.Assert.*
import org.junit.Test

class RiddleTest {
    private class Run(val w: World, val died: Boolean, val bot: Bot, val minLungs: Float, val hugLeft: Float, val seconds: Float) {
        override fun toString() = "died=$died step=${bot.index} stuck=${bot.stuck} x=${w.child.x} y=${w.child.y} " +
            "minLungs=$minLungs hugLeft=$hugLeft t=$seconds"
    }

    private fun play(cp: Int, steps: List<Step>): Run {
        val w = World().apply { respawn(cp) }
        val bot = Bot(steps)
        var min = 99f; var t = 0f; var hug = 0f
        while (!bot.done && !bot.stuck && w.dead < 0f && w.ended < 0f && t < 400f) {
            w.step(bot.next(w)); w.sounds.clear()
            min = minOf(min, w.child.lungs); t += World.DT
            w.child.hug?.let { hug = it.volume() }
        }
        return Run(w, w.dead >= 0f, bot, min, hug, t).also { println(it) }
    }

    @Test fun wholeChapterCanBeFinished() {
        val r = play(0, Bot.chapter)
        assertTrue(r.toString(), r.w.ended >= 0f)
        assertEquals(4, r.w.checkpoint)
    }

    @Test fun boatIsReachedWithBreathToSpare() {
        val r = play(1, Bot.toBoat)
        assertTrue(r.toString(), r.bot.done && r.minLungs > 3f)
    }

    @Test fun jettyIsTooLongWithoutTheBoat() =
        assertTrue(play(1, listOf(Go(36f, 3f), Go(51f, 5.8f), Go(59f, 5.8f), Go(73f, 3f), Go(77f, 0.1f))).died)

    @Test fun tunnelIsTooLongWithoutTheBubble() =
        assertTrue(play(3, listOf(Go(82f, 5.5f), Go(126.5f, 5.5f), Go(131f, 0.1f))).died)

    @Test fun tunnelLeavesAMarginWithTheBubble() {
        val r = play(3, Bot.tunnel)
        assertTrue(r.toString(), r.bot.done && r.hugLeft + r.minLungs > 4f)
    }

    @Test fun gateIsTooLongWithoutABubble() =
        assertTrue(play(4, listOf(Go(145f, 9f), Go(150f, 10.8f), Go(154.5f, 10.8f), Go(192.5f, 9f))).died)

    @Test fun bigBubbleCannotPassTheGateWithoutAStone() {
        val r = play(4, listOf(Go(145f, 9f), Go(148.2f, 10.9f), Hold(true), Go(151f, 10.9f, 5f)))
        assertTrue(r.toString(), r.bot.stuck && r.w.child.y < 9.5f)
    }

    @Test fun waitingForTheBubbleToShrinkIsNotEnough() {
        val r = play(4, listOf(Go(145f, 9f), Go(148.2f, 10.9f), Hold(true), Go(151f, 10.9f, 40f), Go(154.5f, 10.8f), Go(192.5f, 9f)))
        assertTrue(r.toString(), r.w.ended < 0f)
    }

    @Test fun depthSqueezesButKeepsTheAir() {
        val b = Bubble(20f, 10f, 20f)
        assertEquals(10f, b.volume(), 0.01f)
        b.y = 0f
        assertEquals(20f, b.volume(), 0.01f)
    }

    @Test fun deathReturnsToTheCheckpoint() {
        val w = World().apply { respawn(3) }
        val down = Input(0f, 1f)
        repeat(120 * 26) { w.step(down) }
        assertEquals(3, w.checkpoint)
        assertTrue(w.child.lungs > 0f)
    }

    @Test fun standingStillStaysPut() {
        val w = World()
        repeat(120) { w.step(Input()) }
        val x = w.child.x
        repeat(120 * 10) { w.step(Input()) }
        assertEquals(x, w.child.x, 0.05f)
        assertTrue(w.child.onLand)
    }

    @Test fun lostBubbleIsReplaced() {
        val w = World().apply { respawn(3) }
        w.vessels[0].fill = 0f
        repeat(120 * 9) { w.step(Input()) }
        assertEquals(1f, w.vessels[0].fill, 0f)
    }
}
