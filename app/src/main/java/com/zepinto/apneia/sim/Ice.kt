package com.zepinto.apneia.sim

import kotlin.math.abs
import kotlin.math.hypot

/** Chapter 5, the Ice: the surface is shut. Feet on the ice, mercury, and footsteps overhead. */
object Ice {
    const val APEX = 57f
    const val HOLE_X0 = 110f
    const val HOLE_X1 = 114f
    const val HOLE_LEVEL = 1f
    const val TOP = -0.6f
    /** Seconds the hole stays open. */
    const val OPEN = 8f
    val teeth = floatArrayOf(47f, 50f, 53f, 61f, 64f)
    /** Volume of each small bubble. */
    const val BEAD = 6.6f
    private val left = floatArrayOf(-12f, 1.2f, 10f, 1.2f, 18f, 1.8f, 25f, 1.2f, 31f, 1.9f, 39.9f, 1.6f, 40.1f, 0.5f, 43f, 0.5f, 43.2f, 4.4f, 56.2f, 1.1f, 57.8f, 1.1f,
        68f, 3.8f, 80f, 3.2f, 90.8f, 3.4f, 91f, 1.7f, 94.4f, 1.7f, 94.6f, 3f, 104f, 2.2f, HOLE_X0, 1.6f)
    private val right = floatArrayOf(HOLE_X1, 1.6f, 124f, 2.6f, 146f, 3f, 200f, 3f)

    /** Underside of the ice. */
    fun at(x: Float): Float {
        val p = if (x < (HOLE_X0 + HOLE_X1) / 2) left else right
        for (i in 2 until p.size step 2) if (x <= p[i]) {
            val f = ((x - p[i - 2]) / (p[i] - p[i - 2])).coerceIn(0f, 1f)
            return p[i - 1] + (p[i + 1] - p[i - 1]) * f
        }
        return p.last()
    }

    fun level() = Level(
        ground = Profile(floatArrayOf(-20f, 9.4f, 9f, 10.6f, 20f, 11f, 45f, 13f, 60f, 12.5f, 80f, 12f, 104f, 14f, 125f, 13.5f, 143f, 14f, 146f, 20f, 150f, 40f, 210f, 44f), 0.07f, 51),
        roofs = emptyList(), blocks = emptyList(),
        pockets = listOf(AirPocket(40.1f, 43f, 0.4f, 1.4f), AirPocket(91f, 94.4f, 1.6f, 2.6f), AirPocket(HOLE_X0, HOLE_X1, -20f, -19f)),
        slow = emptyList(),
        checkpoints = listOf(Checkpoint(-6f, 12f, 1f, 3f), Checkpoint(40.1f, 43f, 41.6f, 1.5f), Checkpoint(91f, 94.4f, 92.7f, 2.7f), Checkpoint(HOLE_X0, HOLE_X1, 112f, 2.6f)),
        vessels = listOf(VesselSpec(9f, 10.6f, 17f, Refill.VENT)),
        piles = emptyList(), props = emptyList(),
        lost = listOf(floatArrayOf(28f, 9.8f), floatArrayOf(75f, 10.6f)),
        endX = 146f,
        currents = listOf(Current(15f, 0f, 36f, 14f, -3.3f, 0f), Current(68f, 0f, 88f, 14f, -3.3f, 0f), Current(116f, 2f, 150f, 14f, 0.4f, 0f)),
        murk = listOf(Murk(14f, 37f, 0.2f), Murk(95f, 150f, 0.3f)),
        act = { IceAct(it) }, vista = Vista.BELL,
        masonry = listOf(Solid(left + floatArrayOf(HOLE_X0, TOP, -12f, TOP)), Solid(right + floatArrayOf(200f, TOP, HOLE_X1, TOP))))
}

class IceAct(w: World) : Act(w) {
    val scraped = BooleanArray(Ice.teeth.size)
    private var scraping = false
    private var idle = 0f
    val cat = Catfish(HOME_X, HOME_Y)
    /** Seconds since the ice broke, or -1. */
    var hole = -1f
    var broken = false
    /** The one who walks above, and whether they kneel. */
    var walkerX = 100f
    var walkerV = 0f
    var kneel = 0f
    private val gap get() = w.level.pockets[2]

    companion object { const val HOME_X = 103f; const val HOME_Y = 12.4f }

    override val upsideDown get() = true
    override fun sheltered(x: Float, y: Float) = y < Ice.at(x)

    override fun start(checkpoint: Int, first: Boolean) {
        cat.x = HOME_X; cat.y = HOME_Y; cat.mood = Catfish.Mood.REST; cat.face = 1f; cat.alarm = 0f
        hole = -1f; if (first) broken = false
        walkerX = 100f; walkerV = 0f; kneel = 0f; scraping = false
        frost()
    }

    /** The teeth grow back, each with its bubble. */
    private fun frost() {
        idle = 0f; scraped.fill(false)
        for ((i, x) in Ice.teeth.withIndex()) {
            val bx = if (x < Ice.APEX) x - 0.6f else x + 0.6f
            val y = Ice.at(bx) + 0.4f
            w.bubbles += Bubble(bx, y, Ice.BEAD * World.pressure(y)).also { it.age = i.toFloat() }
        }
        shape()
    }

    private fun shape() {
        solids.clear()
        for ((i, x) in Ice.teeth.withIndex()) if (!scraped[i]) solids += box(x - 0.16f, Ice.at(x) - 0.6f, x + 0.16f, Ice.at(x) + 0.62f)
        if (hole < 0f) solids += box(Ice.HOLE_X0 - 0.1f, Ice.TOP, Ice.HOLE_X1 + 0.1f, 1.6f)
    }

    private fun tooth() = if (w.child.hug != null) -1 else Ice.teeth.indices.firstOrNull { !scraped[it] && hypot(Ice.teeth[it] - w.child.x, Ice.at(Ice.teeth[it]) + 0.4f - w.child.y) < 1.15f } ?: -1
    override fun reach() = tooth() >= 0
    override fun urgent() = tooth() >= 0
    override fun grab() { val i = tooth(); if (i >= 0) { scraped[i] = true; scraping = true; w.sounds += Sound.SCRAPE; shape() } }
    override fun letGo() { scraping = false }
    override val holding get() = scraping

    override fun hear(x: Float, y: Float) {
        if (cat.mood != Catfish.Mood.REST || x < 88f || x > 142f) return
        cat.mood = Catfish.Mood.ALERT; cat.timer = 0.9f; cat.tx = x; cat.ty = y
        cat.face = if (x >= cat.x) 1f else -1f
        w.sounds += Sound.GROWL
    }

    override fun step() { mercury(); catfish(); walker() }

    private fun mercury() {
        val h = w.child.hug
        for (i in w.bubbles.indices.reversed()) {
            val b = w.bubbles[i]
            if (h != null && hypot(b.x - h.x, b.y - h.y) < b.radius() + h.radius() + 0.1f) { h.air += b.air; w.bubbles.removeAt(i); w.sounds += Sound.HUG; continue }
            // Under ice a bubble runs like mercury.
            if (b.y - b.radius() < Ice.at(b.x) + 0.12f) b.vx -= (Ice.at(b.x + 0.2f) - Ice.at(b.x - 0.2f)) / 0.4f * 13f * World.DT
        }
        val any = w.bubbles.any { it.x > 43f && it.x < 72f } || (h != null && w.child.x > 43f)
        if (scraped.any { it } && !any && w.child.x < 90f) { idle += World.DT; if (idle > 6f) frost() } else idle = 0f
    }

    private fun catfish() {
        val c = cat; val ch = w.child
        when (c.mood) {
            Catfish.Mood.REST -> c.alarm = maxOf(0f, c.alarm - World.DT * 0.5f)
            Catfish.Mood.ALERT -> {
                c.alarm = 1f; c.timer -= World.DT
                if (c.timer <= 0f) {
                    val d = maxOf(0.5f, hypot(c.tx - c.x, c.ty - c.y))
                    c.vx = (c.tx - c.x) / d * 10f; c.vy = (c.ty - c.y) / d * 10f
                    c.timer = d / 10f + 0.12f; c.mood = Catfish.Mood.CHARGE; w.sounds += Sound.RUSH
                }
            }
            Catfish.Mood.CHARGE -> {
                move(); bite(); c.timer -= World.DT
                val roof = Ice.at(c.x) + 0.9f
                if (c.y < roof) {
                    c.y = roof
                    if (hole < 0f && c.x > Ice.HOLE_X0 + 0.2f && c.x < Ice.HOLE_X1 - 0.2f) { hole = 0f; broken = true; w.sounds += Sound.CRACK; shape() }
                }
                if (c.timer <= 0f) c.mood = Catfish.Mood.RETURN
            }
            else -> {
                val dx = HOME_X - c.x; val dy = HOME_Y - c.y; val d = hypot(dx, dy)
                c.alarm = maxOf(0f, c.alarm - World.DT * 0.4f)
                if (d < 0.1f) { c.mood = Catfish.Mood.REST; c.face = 1f; return }
                c.face = if (dx > 0) 1f else -1f
                c.vx = dx / d * minOf(3.5f, d * 2f + 0.2f); c.vy = dy / d * minOf(3.5f, d * 2f + 0.2f); move()
            }
        }
        if (hole >= 0f) {
            hole += World.DT; gap.level = Ice.HOLE_LEVEL
            if (hole > Ice.OPEN) { hole = -1f; shape() }
        }
        if (hole < 0f) gap.level = -19f
        // Broken ice is stepped away from: nobody breathes above the shut sheet.
        if (ch.y < Ice.TOP && ch.x > Ice.HOLE_X0) ch.vy = 1f
    }

    private fun move() { cat.x += cat.vx * World.DT; cat.y += cat.vy * World.DT }
    private fun bite() { for (k in 0..2) if (hypot(w.child.x - (cat.x - cat.face * k * 0.7f), w.child.y - cat.y) < 1.3f) { w.kill(); return } }

    /** They follow what moves below, and wait over the thin place. */
    private fun walker() {
        val goal = if (w.child.x < 95f) 100f else 112f
        val want = if (abs(goal - walkerX) < 0.3f || broken) 0f else if (goal > walkerX) 1.1f else -1.1f
        walkerV += (want - walkerV) * 3f * World.DT
        walkerX += walkerV * World.DT
        kneel = if (abs(walkerX - 112f) < 0.6f) minOf(1f, kneel + World.DT) else maxOf(0f, kneel - World.DT)
    }
}
