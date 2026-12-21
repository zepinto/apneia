package com.zepinto.apneia.sim

import kotlin.math.hypot

/** Plays a list of moves. The unit tests use it to prove each riddle can (or cannot) be passed; debug builds can watch it. */
class Bot(private val steps: List<Step>) {
    sealed interface Step
    class Go(val x: Float, val y: Float, val limit: Float = 60f, val near: Float = 0.35f) : Step
    class Hold(val on: Boolean) : Step
    class Wait(val seconds: Float) : Step
    data object Breathe : Step
    data object Drop : Step
    data object Tap : Step

    var index = 0
        private set
    var stuck = false
        private set
    val done get() = index >= steps.size
    private var t = 0f
    private val input = Input()

    fun next(w: World): Input {
        input.mx = 0f; input.my = 0f; input.drop = false; input.tap = false
        if (done || stuck) return input
        t += World.DT
        val c = w.child
        var advance = false
        when (val s = steps[index]) {
            is Go -> {
                val dx = s.x - c.x; val dy = s.y - c.y
                val d = hypot(dx, dy)
                if (d < s.near || (c.onLand && kotlin.math.abs(dx) < 0.35f)) advance = true
                else { input.mx = dx / d; input.my = dy / d; if (c.onLand) input.mx = if (dx > 0) 1f else -1f }
                if (t > s.limit) stuck = true
            }
            is Hold -> { input.hold = s.on; advance = t > 0.3f }
            is Wait -> advance = t > s.seconds
            Breathe -> { advance = c.lungs >= World.LUNGS; if (t > 20f) stuck = true }
            Tap -> { input.tap = true; advance = true }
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
        val shore = listOf(toJetty, toBoat, fromBoat, tunnel, gate)

        private val pick = listOf(Hold(true), Hold(false))
        val orchard = listOf(
            listOf(Go(29f, 0.1f), Breathe),
            listOf(Go(22.6f, 5.5f), Hold(true), Go(36f, 5.8f), Hold(false), Go(36f, 0.1f), Breathe, Go(35.2f, 6.6f)) + pick + Go(36.9f, 6f) + pick + Go(34f, 5.7f) + pick +
                listOf(Go(36f, 0.1f), Breathe, Wait(3f), Go(39.7f, 8f), Go(39.8f, 12f), Go(53.8f, 11.8f), Go(55.8f, 9f), Go(58f, 0.1f), Breathe),
            listOf(Go(73.5f, 7f), Go(76.3f, 10f), Hold(true), Go(84f, 7.5f), Hold(false), Go(108f, 6.2f), Go(110.9f, 5.6f), Go(110.9f, 4f), Breathe),
            listOf(Go(110.9f, 6f), Go(115.5f, 9.4f), Tap, Go(114f, 6f), Wait(2.6f), Go(122f, 7f), Go(128.4f, 5f), Go(130f, 0.1f), Breathe, Go(142f, 0.1f), Breathe),
            listOf(Go(146f, 7.2f), Go(155.3f, 9f), Hold(true), Hold(false), Go(159f, 9.1f), Hold(true), Go(163f, 11.4f, 60f, 2.5f), Go(167f, 11.4f, 60f, 2.5f), Go(171f, 11f, 60f, 2.5f), Go(177f, 9f), Go(181f, 8.8f)))
    }
}
