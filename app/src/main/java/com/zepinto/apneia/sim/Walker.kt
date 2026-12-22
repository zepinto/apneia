package com.zepinto.apneia.sim

import kotlin.math.abs
import kotlin.math.hypot

/** Chapter 8, the Walker: the diving suit walks as far as its air goes, and somebody is inside. */
object Walker {
    /** Air used and metres walked in a second. */
    const val USE = 0.7f
    const val PACE = 1.35f
    const val START = 20f
    /** It leans into the wind here until it has this much air. */
    const val BRINK = 31f
    const val BRAVE = 6.5f
    const val REST = 56f
    const val PLATE_X = 69.5f
    const val PLATE_W = 2.8f
    const val GATE_X = 80f
    const val LEVER_X = 83.6f
    const val LEVER_Y = 22.4f
    const val FOOT = 102f
    /** With this much air it does not walk any more: it floats. */
    const val FLOAT = 11f
    const val HALL = 9f
    const val LEDGE = 8.7f

    val ground = Profile(floatArrayOf(-20f, 14.6f, -3f, 15f, 4f, 15.4f, 8f, 20f, 13f, 23.8f, 20f, 24f, 45f, 24f, 60f, 24f, 110f, 24f, 113f, 23.4f, 116f, 19f, 118f, 12f, 140f, 11f), 0.04f, 81)
    val roof = Profile(floatArrayOf(-20f, 10f, -1.2f, 12.6f, -1f, 11f, 4f, 11f, 4.2f, 13f, 9f, 16.6f, 14f, 19f, 30f, 19.4f, 46.8f, 19.2f, 47f, 16.4f, 51f, 16.4f, 51.2f, 19.2f, 70f, 19.3f, 85.8f, 19.2f,
        86f, 16.4f, 90f, 16.4f, 90.2f, 19.2f, 98.4f, 19f, 98.6f, 3f, 108f, 3f, 108.2f, 19f, 122f, 19.4f), 0.04f, 82)

    fun level() = Level(
        ground = ground, roofs = listOf(roof), blocks = emptyList(),
        pockets = listOf(AirPocket(-1f, 4f, 10.9f, 12.4f), AirPocket(47f, 51f, 16.3f, 17.6f), AirPocket(86f, 90f, 16.3f, 17.6f), AirPocket(98.6f, 108f, 2.9f, HALL)),
        slow = emptyList(),
        checkpoints = listOf(Checkpoint(-1f, 4f, 1.5f, 12.5f), Checkpoint(47f, 51f, 49f, 17.7f), Checkpoint(86f, 90f, 88f, 17.7f)),
        vessels = listOf(VesselSpec(16.6f, 24f, 9.5f, Refill.VENT), VesselSpec(26f, 24f, 9.5f, Refill.VENT), VesselSpec(59f, 24f, 9f, Refill.VENT), VesselSpec(73.6f, 24f, 9f, Refill.VENT), VesselSpec(96f, 24f, 9f, Refill.VENT)),
        piles = emptyList(), props = emptyList(),
        lost = listOf(floatArrayOf(23.5f, 20f), floatArrayOf(110.8f, 23f)),
        endX = 400f,
        currents = listOf(Current(33f, 15f, 43f, 28f, -3.5f, 0f), Current(97f, 9.6f, 110f, 19.6f, 0f, 3.4f)),
        act = { WalkerAct(it) }, vista = Vista.HALL, endLength = 16f,
        masonry = listOf(box(104.6f, LEDGE, 108.4f, 10f)))
}

class WalkerAct(w: World) : Act(w) {
    var x = Walker.START
    /** Height above the ground, when it floats. */
    var up = 0f
    var face = 1f
    /** Seconds of breath in the suit. */
    var air = 0f
    /** 0 slumped, 1 upright. */
    var full = 0f
    var stride = 0f
    private var crossed = false
    private var rested = false
    var latched = false
    var gate = 0f
    /** The Child holds its hand. */
    var hand = false
    /** It looks back: strong enough to go, but not without the Child. */
    var back = 0f
    private var pulling = false
    val foot get() = Walker.ground.at(x) - up
    val atFoot get() = x >= Walker.FOOT
    val onPlate get() = abs(x - Walker.PLATE_X) < Walker.PLATE_W
    /** Leaning against the wind, too weak to go. */
    val brink get() = !crossed && x >= Walker.BRINK

    override fun start(checkpoint: Int, first: Boolean) {
        up = 0f; air = 0f; full = 0f; hand = false; pulling = false; face = 1f
        when (checkpoint) {
            0 -> { x = Walker.START; crossed = false; rested = false; latched = false }
            1 -> { x = Walker.REST; crossed = true; rested = true; latched = false }
            else -> { crossed = true; rested = true; if (first) latched = true; x = if (!latched || first) Walker.PLATE_X else x }
        }
        gate = if (latched || onPlate) 1f else 0f
        shape()
    }

    private fun shape() { solids.clear(); if (gate < 0.6f) solids += box(Walker.GATE_X - 0.25f, 18.6f, Walker.GATE_X + 0.25f, 24.6f) }

    private fun lever() = !latched && w.child.hug == null && hypot(w.child.x - Walker.LEVER_X, w.child.y - Walker.LEVER_Y) < 1.3f
    private fun reachHand() = atFoot && air >= Walker.FLOAT && hypot(w.child.x - x, w.child.y - (foot - 1.3f)) < 1.7f
    override fun urgent() = w.child.hug == null && (lever() || reachHand())
    override fun reach() = urgent()
    override fun grab() {
        pulling = true
        if (reachHand()) { hand = true; w.sounds += Sound.HUG } else if (lever()) { latched = true; face = 1f; w.sounds += Sound.CREAK }
    }
    override fun letGo() { pulling = false; hand = false }
    override val holding get() = pulling

    /** Behind its back there is no wind. */
    override fun sheltered(x: Float, y: Float) = full > 0.5f && x > this.x - 3.4f && x < this.x + 0.5f && y > 18f && !atFoot
    override fun finished() = up > 0f && foot < Walker.HALL + 1.7f

    override fun step() {
        if (w.ended >= 0f) { climb(); return }
        feed()
        // Too weak for the wind, it sags; ready, it stands straight and looks round for the Child.
        val weak = brink && air < Walker.BRAVE
        full += ((if (air <= 0f) 0f else if (weak) 0.72f else 1f) - full) * World.DT * 3f
        val alone = brink && !weak && x - w.child.x !in -0.5f..3.4f
        back = (back + World.DT * (if (alone) 3f else -3f)).coerceIn(0f, 1f)
        val before = gate
        gate = (gate + World.DT * (if (latched || (onPlate)) 0.7f else -0.5f)).coerceIn(0f, 1f)
        if (before == 0f && gate > 0f) w.sounds += Sound.SLUICE
        if (before < 0.6f != gate < 0.6f) shape()
        if (atFoot) { rise(); return }
        if (air <= 0f) return
        val behind = x - w.child.x
        // It does not go into the wind alone, and the wind brings it back if the Child is lost.
        if (brink && (air < Walker.BRAVE || behind !in -0.5f..3.4f)) return
        if (brink) crossed = true
        if (x < 45f && crossed && behind > 6f) { x -= 2f * World.DT; if (x <= Walker.BRINK) { x = Walker.BRINK; crossed = false }; return }
        air = maxOf(0f, air - Walker.USE * World.DT * (if (rested && !latched) 1f else 0.5f))
        x += face * Walker.PACE * World.DT * (if (full > 0.6f) 1f else 0f)
        val s = stride; stride += World.DT * Walker.PACE * 1.5f
        if (s.toInt() != stride.toInt()) w.sounds += Sound.BOOT
        if (!rested && x >= Walker.REST) { rested = true; sitDown() }
        if (gate < 0.6f && face > 0f && x > Walker.GATE_X - 1.3f && x < Walker.GATE_X) face = -1f
        if (rested && face < 0f && x < Walker.REST - 2f) face = 1f
        if (x >= Walker.FOOT) { x = Walker.FOOT; face = 1f }
    }

    /** What is left goes out of the helmet. */
    private fun sitDown() { if (air > 0.8f) w.bubbles += Bubble(x + 0.9f, foot - 3.4f, air * World.pressure(foot)).also { it.vx = 0.5f }; air = 0f }

    private fun feed() {
        for (i in w.bubbles.indices.reversed()) {
            val b = w.bubbles[i]
            if (hypot(b.x - (x - face * 0.3f), b.y - (foot - 1.5f)) < 1.35f && b.volume() > 0.5f) {
                air = minOf(if (atFoot) 16f else 14f, air + b.volume()); w.bubbles.removeAt(i); w.sounds += Sound.SWELL
            }
        }
    }

    private fun rise() {
        val ch = w.child
        if (air >= Walker.FLOAT && hand && w.dead < 0f) up += 1.5f * World.DT else up = maxOf(0f, up - 2.2f * World.DT)
        if (hand) { ch.x = x - 0.75f; ch.y = foot - 1.2f; ch.vx = 0f; ch.vy = if (up > 0f) -1.5f else 0f; ch.facing = 1f }
    }

    /** Out of the water, onto the ledge. */
    private fun climb() {
        hand = false; full = 1f
        val e = w.ended
        val f = ((e - 1f) / 3f).coerceIn(0f, 1f); val s = f * f * (3 - 2 * f)
        val from = Walker.ground.at(Walker.FOOT) - (Walker.HALL + 1.7f)
        x = Walker.FOOT + 4.2f * s
        up = Walker.ground.at(x) - (Walker.HALL + 1.7f - (Walker.HALL + 1.7f - Walker.LEDGE) * minOf(1f, s * 1.6f)) 
        if (from < 0f) up = 0f
        if (e < 4f) stride += World.DT * 2f
        if (e > 5f) face = -1f
    }
}
