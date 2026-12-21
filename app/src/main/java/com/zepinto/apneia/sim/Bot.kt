package com.zepinto.apneia.sim

import kotlin.math.hypot

/** Plays a list of moves. The unit tests use it to prove each riddle can (or cannot) be passed; debug builds can watch it. */
class Bot(private val steps: List<Step>) {
    sealed interface Step
    class Go(val x: Float, val y: Float, val limit: Float = 60f) : Step
    class Hold(val on: Boolean) : Step
    class Wait(val seconds: Float) : Step
    data object Breathe : Step
    data object Drop : Step

    var index = 0
        private set
    var stuck = false
        private set
    val done get() = index >= steps.size
    private var t = 0f
    private val input = Input()

    fun next(w: World): Input {
        input.mx = 0f; input.my = 0f; input.drop = false
        if (done || stuck) return input
        t += World.DT
        val c = w.child
        var advance = false
        when (val s = steps[index]) {
            is Go -> {
                val dx = s.x - c.x; val dy = s.y - c.y
                val d = hypot(dx, dy)
                if (d < 0.35f || (c.onLand && kotlin.math.abs(dx) < 0.35f)) advance = true
                else { input.mx = dx / d; input.my = dy / d; if (c.onLand) input.mx = if (dx > 0) 1f else -1f }
                if (t > s.limit) stuck = true
            }
            is Hold -> { input.hold = s.on; advance = t > 0.3f }
            is Wait -> advance = t > s.seconds
            Breathe -> { advance = c.lungs >= World.LUNGS; if (t > 20f) stuck = true }
            Drop -> { input.drop = true; advance = true }
        }
        if (advance) { index++; t = 0f }
        return input
    }

    companion object {
        val toJetty = listOf(Go(14f, 0.3f), Go(30f, 0.1f), Breathe)
        val toBoat = listOf(Go(36f, 3f), Go(51f, 5.6f), Go(55.2f, 5.6f), Go(55.2f, 4.5f), Breathe)
        val fromBoat = listOf(Go(55.2f, 5.7f), Go(59f, 5f), Go(73f, 3f), Go(77f, 0.1f), Breathe)
        val tunnel = listOf(Go(82f, 5.5f), Go(86f, 6.6f), Go(87.6f, 6.9f), Hold(true), Go(126.5f, 4.6f), Go(130.5f, 1f),
            Hold(false), Go(134f, 0.1f), Breathe)
        val gate = listOf(Go(141f, 5f), Go(142.5f, 10.9f), Hold(true), Hold(false), Go(148.2f, 10.9f), Hold(true),
            Go(151f, 10.9f), Go(154.5f, 10.8f), Go(188f, 8.4f), Go(192.5f, 8.4f))
        val chapter = toJetty + toBoat + fromBoat + tunnel + gate
    }
}
