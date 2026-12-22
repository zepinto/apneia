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
    /** Stays at the surface near x, wherever the surface goes. */
    class Ride(val x: Float, val seconds: Float) : Step
    /** Waits for something to happen, staying where it is told. */
    class Until(val limit: Float = 40f, val at: (World) -> FloatArray?, val ready: (World) -> Boolean) : Step
    class Aim(val x: Float, val y: Float) : Step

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
            is Ride -> { input.mx = ((s.x - c.x) * 2f).coerceIn(-1f, 1f); input.my = -0.8f; advance = t > s.seconds }
            is Until -> {
                s.at(w)?.let { p -> val dx = p[0] - c.x; val dy = p[1] - c.y; input.mx = (dx * 2f).coerceIn(-1f, 1f); input.my = (dy * 2f).coerceIn(-1f, 1f) }
                advance = s.ready(w); if (t > s.limit) stuck = true
            }
            is Aim -> { input.aimX = s.x; input.aimY = s.y; advance = true }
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

        private fun play(x: Float) = listOf(Go(x - 1.2f, 14.2f), Go(x - 0.45f, 14f, 60f, 0.2f), Tap, Wait(0.5f))
        private val lift = listOf(Go(29.4f, 13.1f), Hold(true), Go(33.4f, 15.5f, 60f, 2.25f), Hold(false))
        val village = listOf(
            listOf(Go(12.5f, 0.3f), Breathe, Go(19f, 12.6f), Go(23f, 12.8f), Go(27f, 10f), Go(28f, 7.9f), Breathe),
            listOf(Go(31.6f, 13.1f), Hold(true), Hold(false)) + lift + listOf(Drop, Go(30.8f, 9.5f), Go(28f, 7.9f), Breathe, Go(31.6f, 13.1f), Hold(true), Hold(false)) + lift +
                listOf(Drop, Go(30.8f, 9.5f), Go(28f, 7.9f), Breathe, Wait(1f), Go(32f, 11f), Go(37f, 11.4f), Go(39.4f, 13f), Aim(0.96f, 0.27f), Hold(true),
                    Go(43.7f, 11f), Wait(1.5f), Go(66f, 14.6f), Aim(0f, 0f), Go(69f, 13.6f), Hold(false), Go(70f, 12.5f), Breathe),
            listOf(Go(73.5f, 14.4f), Go(78f, 12.4f), Go(82f, 10f), Breathe),
            play(94.8f) + listOf(Go(99f, 11.5f), Go(99f, 10f), Breathe) + play(91.4f) + play(88f) + listOf(Go(84f, 11.5f), Go(83f, 10f), Breathe) + play(89.7f) + play(93.1f) +
                listOf(Go(99f, 11.5f), Go(100f, 10f), Breathe, Wait(2f), Go(102.5f, 14.4f), Go(106f, 14.3f), Go(115.5f, 13.5f), Go(117.5f, 12.1f), Breathe),
            listOf(Go(120f, 13.6f), Go(122.3f, 14.5f), Go(122.4f, 20f), Go(139f, 20f), Go(143f, 20f)))

        private val feed = listOf(Go(68.5f, 12.2f), Hold(true), Go(77.2f, 9.5f, 60f, 2.2f), Hold(false))
        val dam = listOf(
            listOf(Go(8f, 6.2f), Go(12f, 6.3f), Go(18.4f, 6.2f), Go(19.3f, 5f), Breathe, Go(20.8f, 11.2f), Go(26.5f, 11.2f), Go(27.6f, 8.9f), Go(33f, 8.8f), Go(36f, 4.8f), Breathe),
            listOf(Go(39.5f, 8.2f), Go(44.4f, 9.4f), Hold(true), Go(51f, 9.4f), Hold(false), Go(49.5f, 9.4f), Wait(1.2f), Go(58f, 9.4f), Go(63f, 6.8f), Breathe),
            feed + listOf(Go(65.5f, 8.5f), Go(63f, 6.8f), Breathe, Wait(1f)) + feed + listOf(Wait(2.5f), Go(86f, 11f), Go(90f, 12.2f), Go(99f, 19.5f), Go(102f, 19.5f), Go(104f, 17.8f)),
            listOf(Ride(106.3f, 9f), Ride(101.7f, 11.5f), Ride(106.3f, 6f), Ride(101.7f, 5f), Ride(106.3f, 12f)))

        private fun tooth(x: Float) = listOf(Go(x, Ice.at(x) + 1.05f), Hold(true), Hold(false))
        val ice = listOf(
            listOf(Go(9f, 9.6f), Hold(true), Go(38f, 2.2f, 60f, 0.9f), Hold(false), Go(41.6f, 1.5f), Breathe),
            listOf(Go(43.4f, 5.3f)) + tooth(47f) + tooth(50f) + tooth(53f) + listOf(Go(43.6f, 5.4f), Go(41.6f, 1.5f), Breathe, Go(43.4f, 5.3f), Go(57f, 3.4f)) + tooth(61f) + tooth(64f) +
                listOf(Go(57.4f, 2.4f), Hold(true), Wait(2f), Go(89.4f, 4f, 60f, 0.9f), Hold(false), Go(92.7f, 2.7f), Breathe),
            listOf(Go(96f, 4f), Go(111.2f, 3f), Tap, Go(115.6f, 4.8f), Wait(0.9f), Go(111.8f, 1.1f), Breathe),
            listOf(Go(147f, 5f)))

        private val pull = listOf(Hold(true), Hold(false))
        val bell = listOf(
            listOf(Go(2.1f, 3f), Hold(true), Hold(false), Go(3.5f, 2.3f, 20f, 0.4f), Hold(true), Go(7.6f, 15f), Go(7.6f, 18f), Go(1.4f, 29f), Go(1.4f, 32f), Go(7.6f, 44.4f), Go(12.5f, 44.6f), Hold(false), Drop,
                Go(15.6f, 44.4f), Go(16.8f, 40.6f), Breathe),
            listOf(Go(16.8f, 45f), Go(23f, 46.6f), Go(34.7f, 41.5f), Go(34.7f, 38.4f), Breathe),
            listOf(Go(45.2f, 45.6f)) + pull + pull + listOf(Go(36f, 41f), Go(34.7f, 38.4f), Breathe, Wait(9f), Breathe, Go(45.2f, 45.6f), Hold(true), Go(57.9f, 49f), Hold(false)))

        private fun lamp(x: Float) = listOf(Go(115.5f, 9.4f), Wait(1.6f), Go(115.5f, 8.2f), Hold(true), Go(x, 9f, 60f, 0.5f), Hold(false), Wait(0.6f))
        val lantern = listOf(
            listOf(Go(4f, 1f), Go(25f, 8.6f), Wait(0.6f), Go(27f, 7.2f), Hold(true), Go(45.4f, 8f, 60f, 1.2f), Hold(false), Wait(0.4f), Go(47f, 7.2f), Hold(true), Go(70f, 7.4f, 60f, 1f), Go(73f, 5.6f, 60f, 0.8f), Hold(false), Go(73.5f, 4.9f), Breathe),
            listOf(Go(76f, 6.9f), Go(82f, 8f), Hold(true), Hold(false), Go(76f, 6.9f), Go(73.5f, 4.9f), Breathe, Go(76f, 7f), Go(86f, 8.5f), Go(94.2f, 8.9f), Hold(true), Wait(1.2f), Hold(false), Go(101f, 7.4f), Go(103f, 5.1f), Breathe),
            listOf(Go(106f, 8f)) + lamp(110f) + listOf(Go(106f, 7.6f), Go(103f, 5.1f), Breathe, Go(106f, 8f)) + lamp(121.5f) + listOf(Go(131f, 9.6f), Wait(1f), Go(140f, 9.8f), Go(147f, 10f)))

        private val World.suit get() = act as WalkerAct
        private fun carry(vent: Float) = listOf(Until(12f, { floatArrayOf(vent, 22.8f) }, { w -> w.vessels.any { it.x == vent && it.fill >= 1f } && hypot(w.child.x - vent, w.child.y - 23f) < 0.9f }), Hold(true),
            Until(15f, { w -> floatArrayOf(w.suit.x - w.suit.face * 0.7f, w.suit.foot - 1.2f) }, { w -> hypot(w.child.x + w.child.facing * 0.42f - w.suit.x + w.suit.face * 0.3f, w.child.y - w.suit.foot + 1.5f) < 1.1f }), Hold(false))
        private fun drink(vent: Float) = listOf(Until(12f, { floatArrayOf(vent, 22.8f) }, { w -> w.vessels.any { it.x == vent && it.fill >= 1f } && hypot(w.child.x - vent, w.child.y - 23f) < 0.9f }), Hold(true),
            Until(6f, { floatArrayOf(vent, 23f) }, { it.child.lungs >= World.LUNGS || it.child.hug == null }), Hold(false))
        /** From the pocket to whatever vent serves the suit now, and back for air. */
        private val World.source get() = vessels.map { it.x }.filter { it > 70f }.minBy { kotlin.math.abs(it - suit.x) }
        private val enough = { w: World -> w.suit.atFoot && w.suit.air >= Walker.FLOAT }
        private val fetch = listOf(Until(8f, { w -> floatArrayOf(if (w.suit.x < 85f) 85.5f else 90.5f, 20.5f) }, { w -> enough(w) || w.child.y > 20f }),
            Until(14f, { w -> floatArrayOf(w.source, 22.8f) }, { w -> enough(w) || w.vessels.any { it.x == w.source && it.fill >= 1f } && hypot(w.child.x - w.source, w.child.y - 23f) < 0.9f }), Hold(true),
            Until(15f, { w -> floatArrayOf(w.suit.x - w.suit.face * 0.7f, w.suit.foot - 1.2f) }, { w -> w.child.hug == null || hypot(w.child.x + w.child.facing * 0.42f - w.suit.x + w.suit.face * 0.3f, w.child.y - w.suit.foot + 1.5f) < 1.1f }), Hold(false),
            Until(12f, { w -> floatArrayOf(if (w.child.x < 86f) 86.8f else 89.4f, 20.5f) }, { w -> w.child.x in 86.5f..89.6f }), Go(88f, 17.7f), Breathe,
            Until(30f, { floatArrayOf(88f, 17f) }, { it.suit.air <= 0f || it.suit.atFoot }))
        val walker = listOf(
            listOf<Step>(Go(6f, 15f), Go(12f, 20f)) + carry(16.6f) + carry(26f) + drink(26f) +
                listOf<Step>(Until(25f, { w -> floatArrayOf(w.suit.x - 1.3f, 22.6f) }, { it.suit.x > 44.5f }), Go(48f, 19.5f), Go(49f, 17.7f), Breathe, Until(20f, { floatArrayOf(49f, 17f) }, { it.suit.x >= 56f && it.suit.air <= 0f })),
            listOf<Step>(Go(52f, 20.5f)) + carry(59f) + listOf<Step>(Go(52f, 20.5f), Go(49f, 17.7f), Breathe, Go(52f, 20.5f), Go(60f, 21f), Until(9f, { w -> floatArrayOf(w.suit.x - 0.9f, 22.6f) }, { it.suit.air <= 0f && hypot(it.child.x - it.suit.x, 0f) < 1.4f }), Tap,
                Wait(2.6f), Until(9f, { w -> floatArrayOf(w.suit.x - 0.9f, 22.6f) }, { it.suit.air <= 0f && hypot(it.child.x - it.suit.x, 0f) < 1.4f }), *drink(73.6f).toTypedArray(), Until(9f, { floatArrayOf(77f, 21.8f) }, { it.suit.gate >= 1f }), Go(83.4f, 21.8f), Hold(true), Hold(false), Go(85.6f, 20.5f), Go(88f, 17.7f), Breathe),
            fetch + fetch + fetch + fetch + fetch + fetch + listOf<Step>(Go(101.2f, 22.6f), Hold(true), Until(20f, { null }, { it.ended >= 0f })))

        /** Along the surface, wherever it is. */
        private fun float(x: Float) = Until(30f, { w -> floatArrayOf(x, w.levelAt(w.child.x, w.child.y) + 0.15f) }, { w -> kotlin.math.abs(w.child.x - x) < 0.5f && w.child.breathing })
        val drain = listOf(
            listOf(Go(4.4f, 8.4f), Hold(true), Hold(false), Go(13.6f, 8.6f), Drop, Until(20f, { null }, { it.levelAt(it.child.x, it.child.y) > 9.8f }), Go(53.4f, 9.2f)),
            listOf(Go(55f, 9.8f), Hold(true), Until(20f, { null }, { (it.act as DrainAct).pool.level <= Drain.FULL + 0.05f }), Hold(false), float(60f), Breathe, float(83f), Breathe, Go(89f, 10f), Tap, float(86.5f),
                Until(20f, { null }, { (it.act as DrainAct).broken && it.child.onLand }), Go(97f, 10.8f)),
            listOf(Go(146.2f, 7f, 90f), Hold(true)))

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
