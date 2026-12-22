package com.zepinto.apneia.sim

import kotlin.math.abs
import kotlin.math.hypot

/** Chapter 6, the Bell: the long descent, the catfish for the last time, and the gift. */
object Bell {
    const val ALTAR_X = 46f
    const val ROPE_Y = 45.6f
    const val BELL_X = 61f
    const val RIM = 49.5f
    const val TALL = 4.3f
    /** Where the bell comes to rest against the ice. */
    const val ICE = 1.2f
    // The ending, in seconds after the gift.
    const val DARK = 2.6f
    const val BREATH = 5.2f
    const val LIGHT = 6.2f
    const val STIR = 11f
    const val STRIKE = 27f
    const val FIRST = 32f
    const val SECOND = 35.5f
    const val CUT = 39f

    private val tower = listOf(box(-3f, -4f, 90f, ICE), box(-3f, -4f, 0f, 48f), box(9f, -4f, 14.5f, 42.5f),
        box(-0.5f, 3.9f, 2.2f, 4.4f), box(-0.5f, 16f, 6.2f, 16.6f), box(2.8f, 30f, 9.5f, 30.6f))

    fun level() = Level(
        ground = Profile(floatArrayOf(-20f, 46f, 14f, 46f, 19f, 46.5f, 24f, 50f, 56f, 50f, 74f, 50f, 100f, 50f), 0.05f, 61),
        roofs = emptyList(), blocks = emptyList(),
        pockets = listOf(AirPocket(14.6f, 19f, 39.2f, 40.5f), AirPocket(33f, 36.4f, 36.8f, 38.3f)),
        slow = emptyList(),
        checkpoints = listOf(Checkpoint(0f, 9f, 6.4f, 3.2f), Checkpoint(14.6f, 19f, 16.8f, 40.6f), Checkpoint(33f, 36.4f, 34.7f, 38.4f)),
        vessels = emptyList(), piles = emptyList(),
        props = listOf(Prop(PropKind.CHURCH, 0f, ICE, 9f, 46.5f), Prop(PropKind.CHURCH, 9f, 39f, 24f, 50.5f), Prop(PropKind.CHURCH, 24f, 36.5f, 74f, 50.5f)),
        lost = listOf(floatArrayOf(1.1f, 28.8f), floatArrayOf(70.5f, 47.5f)),
        endX = 400f,
        currents = listOf(Current(19f, 41f, 32f, 50f, -0.7f, 0f)),
        murk = listOf(Murk(-8f, 24f, 0.2f)),
        act = { BellAct(it) }, vista = Vista.END, endLength = 43f,
        masonry = tower + listOf(
            Solid(floatArrayOf(14.5f, 39.2f, 19f, 39.2f, 19.2f, 43f, 24f, 43f, 26f, 39.5f, 32.8f, 38.8f, 33f, 36.8f, 36.4f, 36.8f, 36.6f, 38.6f, 46f, 38f, 57f, 39f, 57f, 36.4f, 46f, 33f, 14.5f, 35f)),
            Solid(floatArrayOf(67f, 39f, 74f, 41f, 74f, 52f, 90f, 52f, 90f, 37f, 74f, 37f, 67f, 35.6f))))
}

class BellAct(w: World) : Act(w) {
    /** The altar bell: its clapper tied, free, or rung (seconds since). */
    var clapper = false
    var rung = -1f
    private var pulling = false
    /** The catfish: around the bell until it hears the altar bell. */
    val cat = Catfish(Bell.BELL_X, 46f)
    var coiled = true
    var gone = false
    /** Is there a last bubble under the altar bell, 0 to 1. */
    var last = 0f
    var given = false
    /** The great bell's height above its place. */
    var rise = 0f
    val sister = Child()
    private var was = -1f
    private var empty = 0f

    companion object {
        /** Its way out: past the Child, then up through the broken roof. */
        val way = arrayOf(floatArrayOf(55f, 45.4f), floatArrayOf(49.5f, 43f), floatArrayOf(53f, 41f), floatArrayOf(60.5f, 39f), floatArrayOf(62.5f, 30f), floatArrayOf(64f, 12f))
    }
    private var leg = 0

    override fun start(checkpoint: Int, first: Boolean) {
        w.stones += Stone(0.6f, 3.5f); w.stones += Stone(1.15f, 3.5f); w.stones += Stone(1.7f, 3.5f)
        big()
        pulling = false; given = false; rise = 0f; was = -1f; empty = 0f
        if (first) { clapper = false; rung = -1f; coiled = true; gone = false; leg = 0; cat.x = Bell.BELL_X; cat.y = 46f; last = 0f }
        if (gone || !coiled) { gone = true; coiled = false; last = 1f }
        shape()
    }

    /** The largest bubble in the lake, caught under the ice. */
    private fun big() { w.bubbles += Bubble(3.8f, 1.9f, 38f * World.pressure(1.9f)) }

    private fun shape() {
        solids.clear()
        val x = Bell.BELL_X
        if (coiled) solids += Solid(floatArrayOf(x - 4.2f, 51f, x - 4.4f, 47f, x - 2.6f, 43.8f, x + 2.6f, 43.8f, x + 4.4f, 47f, x + 4.2f, 51f))
        else if (!given) solids += Solid(floatArrayOf(x - 1.7f, Bell.RIM - 0.9f, x - 1.1f, Bell.RIM - Bell.TALL, x + 1.1f, Bell.RIM - Bell.TALL, x + 1.9f, 51f, x - 0.6f, 51f))
    }

    private fun rope() = rung < 0f && hypot(w.child.x - Bell.ALTAR_X, w.child.y - Bell.ROPE_Y) < 1.3f
    private fun under() = gone && last >= 1f && hypot(w.child.x - Bell.ALTAR_X, w.child.y - Bell.ROPE_Y) < 1.3f
    override fun urgent() = w.child.hug == null && (rope() || under())
    override fun reach() = urgent()
    override fun grab() {
        if (under()) { last = 0f; w.child.hug = Bubble(Bell.ALTAR_X, Bell.ROPE_Y, 3.2f * World.pressure(Bell.ROPE_Y)); w.sounds += Sound.HUG; return }
        pulling = true
        if (!clapper) { clapper = true; w.sounds += Sound.SNAP } else { rung = 0f; w.sounds += Sound.ALTAR }
    }
    override fun letGo() { pulling = false }
    override val holding get() = pulling
    /** The last bubble is held, not breathed. */
    override val keeps get() = w.child.x > 24f
    /** It is small, and hardly pulls. */
    override val lift get() = if (w.child.hug != null && w.child.x > 24f) -2.6f else 0f
    override fun sheltered(x: Float, y: Float) = false
    override fun finished() = given

    override fun step() {
        if (w.ended >= 0f) { ending(); return }
        if (w.dead >= 0f) return
        if (rung >= 0f) rung += World.DT
        if (coiled && rung > 1.6f) { coiled = false; w.sounds += Sound.GROWL; shape() }
        if (!coiled && !gone) leave()
        if (gone) {
            // A new bubble gathers if the last one was let go for nothing.
            if (w.bubbles.none { it.x > 24f } && w.child.hug == null) last = minOf(1f, last + World.DT / 3f)
            for (i in w.bubbles.indices.reversed()) {
                val b = w.bubbles[i]
                if (b.x > 56.4f && b.x < 62f && b.y > 44.6f && b.volume() > 1.2f) { w.bubbles.removeAt(i); given = true; w.sounds += Sound.HUG; shape(); break }
                if (b.x > 24f && b.y < 30f) w.bubbles.removeAt(i)
            }
        }
        if (w.child.y < 9f && w.child.x < 9f && w.child.hug == null && w.bubbles.none { it.x < 9f }) { empty += World.DT; if (empty > 4f) { empty = 0f; big() } } else empty = 0f
    }

    private fun leave() {
        val p = way[leg]; val dx = p[0] - cat.x; val dy = p[1] - cat.y; val d = maxOf(0.01f, hypot(dx, dy))
        cat.vx += (dx / d * 4.2f - cat.vx) * 2.5f * World.DT; cat.vy += (dy / d * 4.2f - cat.vy) * 2.5f * World.DT
        cat.x += cat.vx * World.DT; cat.y += cat.vy * World.DT
        if (abs(cat.vx) > 0.4f) cat.face = if (cat.vx > 0f) 1f else -1f
        if (d < 1.4f) { leg++; if (leg >= way.size) { gone = true; leg = 0 } }
    }

    private fun at(t: Float) = was < t && w.ended >= t

    private fun ending() {
        val e = w.ended; val ch = w.child
        if (at(Bell.BREATH)) { w.need = 0.5f; w.sounds += Sound.GASP }
        if (at(Bell.LIGHT + 1f)) w.sounds += Sound.GATHER
        if (at(Bell.STIR)) w.sounds += Sound.CREAK
        if (at(Bell.STRIKE)) { w.sounds += Sound.TOLL; w.sounds += Sound.CRACK }
        if (at(Bell.FIRST)) { w.need = 0.7f; w.sounds += Sound.GASP }
        if (at(Bell.SECOND)) { w.need = 0.3f; w.sounds += Sound.GASP }
        was = e
        val f = ((e - Bell.STIR - 1f) / (Bell.STRIKE - Bell.STIR - 1f)).coerceIn(0f, 1f)
        rise = f * f * (3 - 2 * f) * (Bell.RIM - Bell.TALL - Bell.ICE)
        if (e > Bell.DARK) {
            ch.x = Bell.BELL_X - 2.45f; ch.y = minOf(Bell.RIM - rise + 0.7f, 49.3f); ch.vx = 0f; ch.vy = 0f; ch.facing = 1f
            sister.x = Bell.BELL_X + 2.45f; sister.y = ch.y - 0.1f; sister.facing = -1f; sister.vx = 0f; sister.vy = 0f
        }
        if (e >= Bell.STRIKE) ch.y = 0f
    }
}
