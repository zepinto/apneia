package com.zepinto.apneia.sim

import kotlin.math.abs
import kotlin.math.hypot

/** Chapter 7, the Lantern: a drowned mine. The flame eats the same air as the Child, and only light opens the way. */
object Lantern {
    /** Seconds a full flame lasts. */
    const val BURN = 26f
    const val HOOK_X = 82f
    const val HOOK_Y = 7.7f
    const val WINCH_X = 94.6f
    const val WINCH_Y = 9.4f
    const val HOLE_X = 90f
    const val BLOOM_X = 135f
    /** Night weed: it closes in the dark and shrinks back from the light. */
    val weeds = floatArrayOf(37f, 62f, 98f)
    /** Closed flowers, each with a bubble inside: x, volume. */
    val flowers = arrayOf(floatArrayOf(27f, 9f), floatArrayOf(47f, 12f), floatArrayOf(115.5f, 11f))
    val lamps = floatArrayOf(110f, 121.5f)

    val ground = Profile(floatArrayOf(-20f, -1.3f, -3f, -1f, 2f, 0.4f, 7f, 5f, 12f, 9.5f, 20f, 10.5f, 45f, 10.8f, 70f, 10.3f, 84f, 10.6f, 87f, 10.4f, 88.5f, 9.4f, 91.5f, 9.4f, 93f, 10.6f,
        104f, 10.8f, 112f, 12f, 118f, 12.3f, 126f, 12f, 132f, 11.6f, 138f, 11.6f, 143f, 13f, 147f, 20f, 152f, 40f, 210f, 44f), 0.05f, 71)
    val roof = Profile(floatArrayOf(9f, -1f, 10f, 5f, 20f, 5.6f, 46f, 6.2f, 53.9f, 6.2f, 54f, 3.8f, 56f, 3.8f, 56.1f, 6.2f, 70.8f, 6.4f, 71f, 3.6f, 76f, 3.6f, 76.2f, 6.2f, 87f, 6.4f, 88.5f, 7.6f,
        91.5f, 7.6f, 93f, 6.4f, 100.8f, 6.4f, 101f, 3.8f, 105f, 3.8f, 105.2f, 6.6f, 112f, 6.4f, 126f, 6.4f, 132f, 7.2f, 138f, 7.4f, 141f, 7f), 0.05f, 72)
    fun mouth(x: Float) = roof.at(x) + 1.5f

    fun level() = Level(
        ground = ground, roofs = listOf(roof), blocks = emptyList(),
        pockets = listOf(AirPocket(71f, 76f, 3.5f, 4.8f), AirPocket(101f, 105f, 3.7f, 5f)),
        slow = emptyList(),
        checkpoints = listOf(Checkpoint(-6f, 9f, -4f, -1.5f), Checkpoint(71f, 76f, 73.5f, 4.9f), Checkpoint(101f, 105f, 103f, 5.1f)),
        vessels = emptyList(), piles = emptyList(),
        props = listOf(Prop(PropKind.TREES, -18f, 0f, -7f)),
        lost = listOf(floatArrayOf(55f, 4.6f), floatArrayOf(129.4f, 11.1f)),
        endX = 145f, act = { LanternAct(it) }, vista = Vista.WALKER)
}

/** A flower that opens in the light. */
class Flower(val x: Float, val volume: Float) {
    /** 0 shut, 1 open. */
    var open = 0f
    /** Seconds until it has a bubble again. */
    var rest = 0f
    val y get() = Lantern.ground.at(x) - 1.1f
}

class LanternAct(w: World) : Act(w) {
    /** How much flame is left, 0 to 1. */
    var flame = 1f
    /** The lantern hangs on the rope; haul 0 at the hook, 1 at the winch. */
    var hung = false
    var haul = 0f
    private var pulling = false
    val flowers = Lantern.flowers.map { Flower(it[0], it[1]) }
    val weed = FloatArray(Lantern.weeds.size)
    /** Pale fish that live in the narrow hole and love light. */
    var fx = Lantern.HOLE_X
    var fy = 8.5f
    /** Seconds of air in each lamp, and whether it burns. */
    val fuel = FloatArray(2)
    val lit = BooleanArray(2)
    /** The great flower across the way out. */
    var bloom = 0f
    var opened = false
    private var clog = true

    val lightX get() = if (hung) Lantern.HOOK_X + (Lantern.WINCH_X - Lantern.HOOK_X) * haul else w.child.x
    val lightY get() = if (hung) Lantern.HOOK_Y + (Lantern.WINCH_Y - 0.6f - Lantern.HOOK_Y) * haul else w.child.y
    private fun shines(x: Float, y: Float, far: Float) = flame > 0f && hypot(lightX - x, lightY - y) < far

    override fun start(checkpoint: Int, first: Boolean) {
        flame = 1f; hung = false; haul = 0f; pulling = false
        flowers.forEach { it.open = 0f; it.rest = 0f }
        weed.fill(0f); fuel.fill(0f); lit.fill(false)
        fx = Lantern.HOLE_X; fy = 8.5f; clog = true
        if (first) opened = false
        bloom = if (opened) 1f else 0f
        shape()
    }

    private fun shape() {
        solids.clear()
        for ((i, x) in Lantern.weeds.withIndex()) if (weed[i] < 0.55f) solids += box(x - 0.35f, Lantern.roof.at(x) - 0.5f, x + 0.35f, Lantern.ground.at(x) + 0.5f)
        if (clog) solids += box(88.7f, 7f, 91.3f, 10f)
        if (bloom < 1f) solids += box(Lantern.BLOOM_X - 1.3f, 6.6f, Lantern.BLOOM_X + 1f, 12.4f)
    }

    private fun near(x: Float, y: Float) = hypot(w.child.x - x, w.child.y - y) < 1.4f
    private fun hook() = w.child.hug == null && haul == 0f && near(Lantern.HOOK_X, Lantern.HOOK_Y + 0.5f)
    private fun winch() = w.child.hug == null && hung && near(Lantern.WINCH_X, Lantern.WINCH_Y)
    override fun urgent() = hook() || winch()
    override fun reach() = urgent()
    override fun grab() {
        if (hook()) { hung = !hung; w.sounds += Sound.STONE }
        pulling = true
    }
    override fun letGo() { pulling = false }
    override val holding get() = pulling

    override fun step() {
        val ch = w.child
        burn(ch)
        for (f in flowers) {
            f.rest = maxOf(0f, f.rest - World.DT)
            val warm = f.rest == 0f && shines(f.x, f.y, 3.4f)
            val before = f.open
            f.open = (f.open + World.DT * (if (warm) 0.65f else if (f.rest > 5f) 0f else -0.3f)).coerceIn(0f, 1f)
            if (before < 1f && f.open >= 1f) {
                w.bubbles += Bubble(f.x, f.y - 0.3f, f.volume * World.pressure(f.y)); f.rest = 8f; w.sounds += Sound.BLOOM
            }
        }
        for ((i, x) in Lantern.weeds.withIndex()) {
            val o = weed[i]
            weed[i] = (o + World.DT * (if (shines(x, lightY, 4.2f)) 1.3f else -0.5f)).coerceIn(0f, 1f)
            if (o < 0.2f && weed[i] >= 0.2f) w.sounds += Sound.HISS
        }
        shoal(ch)
        lamps(ch)
        shape()
        if (w.ended >= 0f) flame = 1f
    }

    private fun burn(ch: Child) {
        if (hung) {
            if (pulling && winch()) {
                if (haul == 0f) w.sounds += Sound.WINCH
                haul += World.DT / 1.4f
                if (haul >= 1f) { hung = false; haul = 0f; w.sounds += Sound.STONE }
            }
            return
        }
        if (w.dead >= 0f || w.ended >= 0f) return
        if (ch.breathing || ch.onLand) { if (flame <= 0f) w.sounds += Sound.KINDLE; flame = minOf(1f, flame + World.DT); return }
        val b = ch.hug
        if (b != null && flame < 0.97f) {
            // The flame drinks from the bubble too.
            if (flame <= 0f) w.sounds += Sound.KINDLE
            flame += World.DT / 4f; b.air -= 0.4f * World.DT * World.pressure(b.y)
        } else flame = maxOf(0f, flame - World.DT / Lantern.BURN)
    }

    private fun shoal(ch: Child) {
        var tx = Lantern.HOLE_X; var ty = 8.5f
        if (flame > 0f) {
            if (hung) { tx = lightX; ty = lightY + 0.5f }
            else if (ch.x > 77f && ch.x < 93f) { tx = minOf(ch.x + 1.8f, Lantern.HOLE_X); ty = ch.y }
        }
        val dx = tx - fx; val dy = ty - fy; val d = hypot(dx, dy)
        val v = minOf(4.2f, d * 2f)
        if (d > 0.01f) { fx += dx / d * v * World.DT; fy += dy / d * v * World.DT }
        val was = clog
        // They fill the hole when they are in it, and when the light tries to pass through it.
        clog = abs(fx - Lantern.HOLE_X) < 3.2f && !(ch.x > 88.4f && ch.x < 91.6f) || (!hung && flame > 0f && ch.x > 78f && ch.x < 88.6f)
        if (was != clog) w.sounds += Sound.SHOAL
    }

    private fun lamps(ch: Child) {
        for ((i, x) in Lantern.lamps.withIndex()) {
            val m = Lantern.mouth(x)
            for (k in w.bubbles.indices.reversed()) {
                val b = w.bubbles[k]
                if (abs(b.x - x) < 0.85f && b.y > m - 0.9f && b.y < m + 0.9f && b.volume() > 0.8f) {
                    fuel[i] = minOf(80f, fuel[i] + b.volume() * 12f); w.bubbles.removeAt(k); w.sounds += Sound.SWELL
                }
            }
            if (!lit[i] && fuel[i] > 0f && shines(x, m, 2.6f)) { lit[i] = true; w.sounds += Sound.KINDLE }
            if (lit[i]) { fuel[i] -= World.DT; if (fuel[i] <= 0f) { fuel[i] = 0f; lit[i] = false } }
        }
        if (opened) { bloom = 1f; return }
        // Two lamps and the lantern make a day.
        val most = lit.count { it } * 0.16f
        val day = lit[0] && lit[1] && shines(Lantern.BLOOM_X, 9.5f, 9f)
        bloom = if (day) minOf(1f, bloom + World.DT / 2f) else bloom + (most - bloom) * World.DT
        if (bloom >= 1f) {
            opened = true; w.sounds += Sound.GATHER
            for (k in 0..2) w.bubbles += Bubble(Lantern.BLOOM_X - 0.6f + k * 0.9f, 10.5f - k * 0.9f, 9f * World.pressure(10f))
        }
    }
}
