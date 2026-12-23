package com.zepinto.apneia.sim

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Chapter 3, the Village: the wardrobe, the silver mirror, the harmonium, and somebody at the window. */
object Village {
    const val BEAM_X = 43.7f
    const val WARDROBE_X0 = 33.2f
    const val WARDROBE_X1 = 35.7f
    /** Volume of air that lifts the wardrobe. */
    const val WARDROBE_AIR = 30f
    const val DOOR_X = 104f
    const val PIPE_MOUTH = 12.6f
    val eels = floatArrayOf(50f, 55f, 60f)
    val pipeX = floatArrayOf(88f, 89.7f, 91.4f, 93.1f, 94.8f)
    /** Pipe lengths as pitches: 0 is the longest and lowest. */
    val pipeNote = intArrayOf(3, 0, 4, 1, 2)
    val tune = intArrayOf(2, 4, 3, 0, 1)
    val rate = floatArrayOf(0.667f, 0.75f, 0.891f, 1f, 1.189f)

    /** The roofs seen from above, right to left. */
    private val tops = floatArrayOf(140.2f, 8f, 126f, 8f, 124f, 9.5f, 120f, 7.6f, 112f, 9.8f, 105f, 8.4f, 97f, 5.4f, 90f, 7.4f, 83f, 5f,
        76f, 8.2f, 70f, 8.4f, 62f, 9.6f, 54f, 6.6f, 46f, 8f, 41f, 5.6f, 37f, 7.2f, 29f, 4.2f, 21f, 7.6f)
    private val ceiling = floatArrayOf(21.6f, 8.4f, 24.5f, 8.2f, 24.8f, 6.8f, 31f, 6.8f, 31.2f, 8f, 36.3f, 8f, 36.4f, 10f, 46f, 10.2f, 66f, 13.4f,
        67.5f, 13.4f, 67.8f, 11.4f, 72.5f, 11.4f, 72.8f, 12.6f, 76f, 12f, 76.2f, 10.3f, 79f, 10.2f, 79.2f, 9f, 85f, 9f, 85.2f, 10.2f,
        97.8f, 10.2f, 98f, 9f, 102f, 9f, 102.2f, 10.2f, 104f, 10.2f, 104.2f, 12.4f, 115f, 12.4f, 115.2f, 11f, 119.5f, 11f, 119.7f, 12.4f,
        123.4f, 12.4f, 123.5f, 18.5f, 140f, 18.7f)
    private val roofline = (0 until tops.size / 2).map { tops[2 * it] to tops[2 * it + 1] }.reversed()

    fun roofAt(x: Float): Float {
        for (i in 1 until roofline.size) if (x <= roofline[i].first) {
            val (ax, ay) = roofline[i - 1]; val (bx, by) = roofline[i]
            return ay + (by - ay) * (x - ax) / (bx - ax)
        }
        return roofline.last().second
    }

    fun level() = Level(
        ground = Profile(floatArrayOf(-20f, -4f, -6f, -0.6f, 0f, 6f, 10f, 11.5f, 19f, 14f, 36f, 14f, 46f, 14f, 64f, 17.3f, 72f, 17.5f, 76f, 16f, 104f, 16f,
            121f, 16f, 121.2f, 21f, 126f, 21.3f, 140f, 21.5f, 142f, 26f, 144f, 40f, 210f, 44f), 0.04f, 31),
        roofs = emptyList(), blocks = emptyList(),
        pockets = listOf(AirPocket(24.8f, 31f, 6.7f, 7.7f), AirPocket(67.8f, 72.5f, 11.3f, 12.4f), AirPocket(79.2f, 85f, 8.9f, 9.9f),
            AirPocket(98f, 102f, 8.9f, 9.9f), AirPocket(115.2f, 119.5f, 10.9f, 12f)),
        slow = emptyList(),
        checkpoints = listOf(Checkpoint(-7f, 13f, 3f, 0.15f), Checkpoint(24.8f, 31f, 28f, 7.8f), Checkpoint(67.8f, 72.5f, 70f, 12.5f),
            Checkpoint(79.2f, 85f, 82f, 10f), Checkpoint(115.2f, 119.5f, 117.5f, 12.1f)),
        vessels = listOf(VesselSpec(29.4f, 14f, 27f, Refill.VENT), VesselSpec(39.6f, 14f, 27f, Refill.VENT)),
        piles = listOf(32f),
        props = listOf(Prop(PropKind.ROOM, 21.6f, 7.6f, 36.4f, 14.2f), Prop(PropKind.ROOM, 36.4f, 9.6f, 73f, 17.6f), Prop(PropKind.ROOM, 76f, 9.6f, 104f, 16.2f),
            Prop(PropKind.ROOM, 104f, 12f, 121f, 16.2f), Prop(PropKind.CHAIR, 26.2f, 9.1f), Prop(PropKind.CHAIR, 32.2f, 8.7f),
            Prop(PropKind.CHAIR, 78f, 11.2f), Prop(PropKind.CHAIR, 86.6f, 11f), Prop(PropKind.CHAIR, 97f, 10.9f)),
        lost = listOf(floatArrayOf(62.5f, 8.3f), floatArrayOf(77.2f, 15.2f)),
        endX = 141f,
        currents = listOf(Current(13f, -1f, 141f, 11f, -3.4f, 0f), Current(121f, 14f, 123.6f, 21f, 0f, 0.8f, 1), Current(122f, 18f, 142f, 22f, 1.5f, 0f, 1)),
        murk = listOf(Murk(36f, 74f, 0.38f), Murk(119f, 150f, 0.42f)),
        act = { VillageAct(it) }, vista = Vista.DAM,
        masonry = listOf(Solid(ceiling + tops), box(21.6f, 8f, 22.2f, 11.6f), box(35.8f, 7.8f, 36.4f, 10.1f), box(35.8f, 12.5f, 36.4f, 14.5f),
            box(DOOR_X - 0.3f, 10f, DOOR_X + 0.3f, 13f)))
}

/** Keeps to its hole while there is light. out: 0 hidden, 1 across the corridor. */
class Eels(val x: Float) { var out = 1f; var fear = 0f }

class VillageAct(w: World) : Act(w) {
    /** Air caught under the wardrobe, and how far it has risen (0 to 1). */
    var air = 0f
    var rise = 0f
    val eels = Village.eels.map { Eels(it) }
    /** The reflected ray, when the bubble is in the beam. */
    var ray = false
    var rx = 0f; var ry = 0f; var ex = 0f; var ey = 0f
    var played = 0
    /** Seconds since each pipe sounded. */
    val rang = FloatArray(5) { 99f }
    var door = 0f
    val open get() = played >= Village.tune.size
    private var hint = 3f
    private var hintNote = -1
    /** The figure in the window: where the Child was a moment ago. */
    val ghost = Child()
    var ghostShown = 0f
    var pointing = 0f
    private val trail = ArrayDeque<FloatArray>()
    private companion object { const val LAST_X = 62f; const val LAST_Y = 14.7f }

    override fun start(checkpoint: Int, first: Boolean) {
        if (first) { rise = if (checkpoint >= 2) 1f else 0f; air = if (checkpoint >= 2) Village.WARDROBE_AIR else 0f
            played = if (checkpoint >= 4) 5 else 0; door = if (open) 1f else 0f; pointing = 0f }
        for (e in eels) { e.out = 1f; e.fear = 0f }
        trail.clear(); ray = false
        shape()
    }

    private fun shape() {
        solids.clear()
        val up = rise * 2.65f
        solids += box(Village.WARDROBE_X0, 9.95f + 0.7f - up, Village.WARDROBE_X1, 12.75f - up)
        if (door < 1f) solids += box(Village.DOOR_X - 0.3f, 12.9f + door * 3f, Village.DOOR_X + 0.3f, 16.3f + door * 3f)
    }

    override fun sheltered(x: Float, y: Float) = x > 21f && y > Village.roofAt(x)
    override fun currentOn(id: Int) = true

    override fun step() {
        wardrobe(); mirror(); harmonium(); window()
    }

    private fun wardrobe() {
        val under = 12.75f - rise * 2.65f
        for (i in w.bubbles.indices.reversed()) {
            val b = w.bubbles[i]
            if (air < Village.WARDROBE_AIR && b.x > Village.WARDROBE_X0 - 0.5f && b.x < Village.WARDROBE_X1 + 0.3f && b.y > under - 0.3f && b.y < 14f) {
                air = minOf(Village.WARDROBE_AIR, air + b.volume()); w.bubbles.removeAt(i)
                w.sounds += if (air >= Village.WARDROBE_AIR) Sound.CREAK else Sound.HUG
            }
        }
        // It stirs when half full, and goes up when there is enough.
        val want = if (air >= Village.WARDROBE_AIR) 1f else air / Village.WARDROBE_AIR * 0.22f
        if (rise < want) { rise = minOf(want, rise + World.DT / 3.5f); shape() }
    }

    private fun mirror() {
        val b = w.child.hug
        ray = b != null && abs(b.x - Village.BEAM_X) < 0.95f && b.y > 10f && b.volume() > 1.5f && w.dead < 0f
        if (ray && b != null) {
            var dx = w.aimX; var dy = w.aimY
            val m = hypot(dx, dy)
            if (m < 0.25f) { dx = w.child.facing; dy = 0f } else { dx /= m; dy /= m }
            rx = b.x; ry = b.y
            // The corridor slopes, and its far end cannot be seen from here: any slant down along it finds the way to the last eels.
            val best = atan2(LAST_Y - ry, LAST_X - rx); val off = atan2(dy, dx) - best
            if (dx > 0f && off > -0.14f && off < 0.7f) { dx = cos(best); dy = sin(best) }
            val reach = minOf(30f, b.radius() * 75f)
            var s = 0.4f
            while (s < reach && !w.level.inside(rx + dx * s, ry + dy * s, solids)) s += 0.2f
            ex = rx + dx * s; ey = ry + dy * s
            for (e in eels) if ((e.x - rx) * dx > 0f && (e.x - rx) / dx < s) { if (e.fear < 0.1f && e.out > 0.9f) w.sounds += Sound.HISS; e.fear = 18f }
        }
        val ch = w.child
        for (e in eels) {
            if (e.fear > 0f) { e.fear -= World.DT; e.out = maxOf(0f, e.out - World.DT * 1.2f) }
            else e.out = minOf(1f, e.out + World.DT * 0.6f)
            if (e.out > 0.5f && abs(ch.x - e.x) < 0.8f && ch.y > 10f) w.kill()
        }
    }

    private fun note(s: Sound, n: Int) { w.sounds += s; w.pitches += Village.rate[n] }

    private fun harmonium() {
        for (i in rang.indices) rang[i] += World.DT
        for (i in w.bubbles.indices.reversed()) {
            val b = w.bubbles[i]
            if (b.y > Village.PIPE_MOUTH + 0.25f || b.y < 10f) continue
            val p = Village.pipeX.indexOfFirst { abs(it - b.x) < 0.8f }
            if (p < 0) continue
            w.bubbles.removeAt(i); rang[p] = 0f; hint = 9f; hintNote = -1
            val n = Village.pipeNote[p]
            note(Sound.PIPE, n)
            if (open) continue
            if (n == Village.tune[played]) { played++; if (open) w.sounds += Sound.CREAK }
            else { played = maxOf(0, played - 1); w.sounds += Sound.WRONG }
        }
        if (open && door < 1f) { door = minOf(1f, door + World.DT / 4f); shape() }
        // Far away the bell plays the tune.
        if (!open && w.child.x > 74f && w.child.x < 104f) {
            hint -= World.DT
            if (hint < 0f) {
                hintNote++
                if (hintNote < 5) { note(Sound.CHIME, Village.tune[hintNote]); hint = 0.75f } else { hintNote = -1; hint = 13f }
            }
        }
    }

    private fun window() {
        val ch = w.child
        trail += floatArrayOf(ch.x, ch.y, ch.vx, ch.vy, ch.facing)
        if (trail.size > 115) trail.removeFirst()
        val here = ch.x > 105.5f && ch.x < 119f && ch.y > 11f
        if (ch.x > 113.5f && here && pointing == 0f) { pointing = 0.01f; w.sounds += Sound.WHISPER }
        if (pointing > 0f) {
            pointing += World.DT
            ghost.vx *= 0.97f; ghost.vy *= 0.97f; ghost.facing = 1f
            ghostShown = (1f - (pointing - 3f) / 1.5f).coerceIn(0f, 1f)
        } else {
            val g = trail.first()
            ghost.x = g[0] + 0.5f; ghost.y = g[1] - 0.15f; ghost.vx = g[2]; ghost.vy = g[3]; ghost.facing = g[4]
            ghostShown = if (here) minOf(1f, ghostShown + World.DT) else maxOf(0f, ghostShown - World.DT)
        }
    }
}
