package com.zepinto.apneia.sim

import kotlin.math.abs
import kotlin.math.hypot

/** Chapter 9, the Drain: the surface does not stay where it is, and at the end there is none. */
object Drain {
    const val PEDAL_X = 14f
    const val HIGH = 2.5f
    const val LOW = 10.2f
    const val CRANK_X = 55.4f
    /** The pool where the catfish is stranded: how low, how high, and how high it must be to float. */
    const val DRY = 12.5f
    const val FULL = 5.6f
    const val AFLOAT = 9.2f
    const val CAT_X = 70f
    const val WALL_X = 91.5f
    const val SISTER_X = 147f

    val ground = Profile(floatArrayOf(-20f, 8.2f, 0f, 8.6f, 10f, 9.6f, 20f, 9.7f, 48f, 9.4f, 52f, 9.8f, 58f, 11f, 62f, 13f, 78f, 13f, 84f, 11.6f, 92f, 11.3f, 100f, 11.6f, 112f, 11f, 126f, 10.8f, 138f, 9.2f, 148f, 7.6f, 200f, 6.4f), 0.05f, 91)

    fun level() = Level(
        ground = ground, roofs = emptyList(), blocks = emptyList(),
        pockets = listOf(AirPocket(-4f, 50.6f, 0.2f, HIGH), AirPocket(50.6f, 92.2f, -60f, DRY), AirPocket(92.2f, 260f, -60f, 40f)),
        slow = listOf(SlowZone(24f, 48f, Tangle.WEED)),
        checkpoints = listOf(Checkpoint(-4f, 20f, 1f, 2.6f), Checkpoint(51.5f, 57f, 53.4f, 9.3f), Checkpoint(94f, 104f, 97f, 10.8f)),
        vessels = emptyList(), piles = listOf(4.5f),
        props = listOf(Prop(PropKind.TREES, 127f, 0f, 143f)),
        lost = listOf(floatArrayOf(-2.6f, 7.6f), floatArrayOf(82.5f, 6.8f)),
        endX = 400f, act = { DrainAct(it) }, vista = Vista.DAWN, endLength = 26f,
        masonry = listOf(box(-20f, -12f, -4f, 14f), box(-4.1f, -12f, 22f, 0.4f), box(21.9f, -12f, 50.6f, 7.1f)))
}

class DrainAct(w: World) : Act(w) {
    val hall get() = w.level.pockets[0]
    val pool get() = w.level.pockets[1]
    /** Something heavy, or the Child's hand, is on the pedal. */
    var pedal = false
    var crank = 0f
    private var pulling = false
    private var turning = false
    val cat = Catfish(Drain.CAT_X, 12.2f)
    var broken = false
    var since = 99f
    val sister = Child()
    var hand = false
    /** Seconds beside the Sister: in the end she takes the hand herself. */
    private var beside = 0f

    override fun start(checkpoint: Int, first: Boolean) {
        pulling = false; turning = false; hand = false; crank = 0f
        if (first) { broken = checkpoint >= 2; since = 99f }
        hall.level = if (checkpoint == 0) Drain.HIGH else Drain.LOW
        pool.level = if (broken) 40f else Drain.DRY
        cat.x = Drain.CAT_X; cat.y = 12.2f; cat.vx = 0f; cat.vy = 0f; cat.face = 1f; cat.alarm = 0f
        cat.mood = if (broken) Catfish.Mood.GONE else Catfish.Mood.REST
        sister.x = Drain.SISTER_X; sister.y = Drain.ground.at(Drain.SISTER_X) - 0.55f; sister.facing = -1f; sister.onLand = true
        shape()
    }

    val stranded get() = pool.level > Drain.AFLOAT
    private fun shape() {
        solids.clear()
        if (!broken) solids += box(Drain.WALL_X, -12f, Drain.WALL_X + 1.6f, 12.4f)
        if (stranded && cat.mood == Catfish.Mood.REST) solids += box(62.4f, 10.4f, 72.6f, 13.6f)
    }

    private fun atPedal() = abs(w.child.x - Drain.PEDAL_X) < 1.1f && w.child.y > 7.6f && !w.child.stone
    private fun atCrank() = !broken && hypot(w.child.x - Drain.CRANK_X, w.child.y - 9.8f) < 1.4f
    private fun atSister() = abs(w.child.x - Drain.SISTER_X) < 1.7f
    override fun reach() = atPedal() || atCrank() || atSister()
    override fun urgent() = w.child.hug == null && (atCrank() || atSister())
    override fun grab() { pulling = true; if (atSister()) { hand = true; w.sounds += Sound.HUG } }
    override fun letGo() { pulling = false }
    override val holding get() = pulling
    override fun finished() = hand

    override fun step() {
        if (w.ended >= 0f) return
        val was = pedal
        pedal = (pulling && atPedal()) || (!w.child.stone && w.dead < 0f && abs(w.child.x - Drain.PEDAL_X) < 1f && w.child.y > 8.7f) || w.stones.any { abs(it.x - Drain.PEDAL_X) < 1f && it.y > 8.4f }
        if (pedal && !was) w.sounds += Sound.SLUICE
        if (w.checkpoint == 0) hall.level = (hall.level + World.DT * (if (pedal) 0.9f else -0.6f)).coerceIn(Drain.HIGH, Drain.LOW)
        if (atSister()) { beside += World.DT; if (beside > 5f && !hand) grab() } else beside = 0f
        w.child.x = minOf(w.child.x, Drain.SISTER_X - 0.8f)
        pool()
        catfish()
        shape()
    }

    private fun pool() {
        since += World.DT
        if (broken) { pool.level = minOf(40f, pool.level + World.DT * (if (since < 6f) 1.1f else 6f)); return }
        val turn = pulling && atCrank()
        if (turn && !turning) w.sounds += Sound.SLUICE
        turning = turn
        if (turn) crank += World.DT * 2.4f
        pool.level = (pool.level + World.DT * (if (turn) -0.8f else 0.1f)).coerceIn(Drain.FULL, Drain.DRY)
    }

    override fun hear(x: Float, y: Float) {
        if (cat.mood != Catfish.Mood.REST || stranded || x < 56f || y < pool.level + 0.6f) return
        cat.mood = Catfish.Mood.ALERT; cat.timer = 1.2f; cat.tx = x; cat.ty = y; cat.face = if (x >= cat.x) 1f else -1f
        w.sounds += Sound.GROWL
    }

    private fun catfish() {
        val c = cat
        when (c.mood) {
            Catfish.Mood.REST -> {
                // It lies on its side in the mud until the water carries it.
                val float = if (stranded) 12.2f else minOf(11.6f, pool.level + 3f)
                c.y += (float - c.y) * 0.8f * World.DT; c.x += (Drain.CAT_X - c.x) * 0.5f * World.DT; c.face = 1f
                c.alarm = maxOf(0f, c.alarm - World.DT * 0.5f); c.vx = 0f; c.vy = 0f
            }
            Catfish.Mood.ALERT -> {
                c.alarm = 1f; c.timer -= World.DT
                if (c.timer <= 0f) {
                    val d = maxOf(0.5f, hypot(c.tx - c.x, c.ty - c.y))
                    c.vx = (c.tx - c.x) / d * 10f; c.vy = (c.ty - c.y) / d * 10f; c.timer = d / 10f + 0.35f
                    c.mood = Catfish.Mood.CHARGE; w.sounds += Sound.RUSH
                }
            }
            Catfish.Mood.CHARGE -> {
                move(); bite(); c.timer -= World.DT
                if (c.x > Drain.WALL_X - 1.6f) { broken = true; since = 0f; w.sounds += Sound.CRUSH; w.sounds += Sound.SLUICE; c.mood = Catfish.Mood.LEAVE; c.vx = 9f; c.vy = 0f }
                else if (c.timer <= 0f) c.mood = Catfish.Mood.RETURN
            }
            Catfish.Mood.LEAVE -> { move(); if (c.x > 150f) c.mood = Catfish.Mood.GONE }
            Catfish.Mood.GONE -> {}
            Catfish.Mood.RETURN -> {
                val dx = Drain.CAT_X - c.x; if (abs(dx) < 0.3f) { c.mood = Catfish.Mood.REST; return }
                c.face = if (dx > 0f) 1f else -1f; c.vx = c.face * 3f; c.vy = 0f; c.alarm = maxOf(0f, c.alarm - World.DT * 0.4f); move()
            }
        }
    }

    private fun move() { cat.x += cat.vx * World.DT; cat.y += cat.vy * World.DT }
    private fun bite() { for (k in 0..2) if (hypot(w.child.x - (cat.x - cat.face * k * 0.7f), w.child.y - cat.y) < 1.3f) { w.kill(); return } }
}
