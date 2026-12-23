package com.zepinto.apneia.sim

import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.exp
import kotlin.math.hypot

/** What the thumbs ask for in one step. tap and drop are true for a single step. */
class Input(var mx: Float = 0f, var my: Float = 0f, var hold: Boolean = false, var aimX: Float = 0f,
    var aimY: Float = 0f, var tap: Boolean = false, var drop: Boolean = false)

enum class Sound { HUG, RELEASE, EXHALE, POP, SPLASH, GASP, STROKE, STEP, STONE, STONE_DROP, DEATH, LOST, END, SNAP, CREAK, GROWL, RUSH, CRUSH, PIPE, CHIME, WRONG, HISS, WHISPER, GRIND, SPLINTER, SWELL, SLUICE, ICE, SCRAPE, CRACK, ALTAR, TOLL, GATHER, BLOOM, KINDLE, SHOAL, WINCH, BOOT }

/** air is counted in seconds of breath at the surface; depth squeezes it into volume(). */
class Bubble(var x: Float, var y: Float, var air: Float) {
    var vx = 0f
    var vy = 0f
    var age = 0f
    fun volume() = air / World.pressure(y)
    fun radius() = 0.16f * cbrt(volume())
}

/** An upturned bucket or cauldron. It fills up again, so a lost bubble never ends the riddle. */
class Vessel(val x: Float, val y: Float, val volume: Float, val refill: Refill) { var fill = 1f }
class Stone(var x: Float, var y: Float) { var vy = 0f }

class Child {
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
    var lungs = World.LUNGS
    var stone = false
    var hug: Bubble? = null
    var facing = 1f
    var onLand = false
    var breathing = false
    /** Walking upside down under the ice. */
    var grip = false
}

class World(val level: Level = Shore.level()) {
    companion object {
        const val DT = 1f / 120f
        const val LUNGS = 20f
        const val THRUST = 8.8f
        const val HUG_THRUST = 7.5f
        const val DRAG = 4.2f
        const val STONE_WEIGHT = 6.5f
        const val REACH = 1f
        /** Volume of a bubble that still holds the feet to the ice. */
        const val GRIP = 5f
        fun pressure(y: Float) = 1f + maxOf(0f, y) / 10f
        /** Above about ten seconds of breath a bubble pulls up harder than the Child can swim down. */
        fun lift(volume: Float) = 10.1f * (1f - exp(-volume / 7.4f))
    }

    val child = Child()
    val bubbles = ArrayList<Bubble>()
    val stones = ArrayList<Stone>()
    val vessels = level.vessels.map { Vessel(it.x, it.y, it.volume, it.refill) }
    val lostTaken = BooleanArray(level.lost.size)
    val sounds = ArrayList<Sound>()
    /** One playback rate for each PIPE and CHIME in sounds, in the same order. */
    val pitches = ArrayDeque<Float>()
    /** How badly the last breath at the surface was needed, 0 to 1. */
    var need = 0f
    var aimX = 0f
    var aimY = 0f
    var checkpoint = 0
    var time = 0f
    /** Seconds since the blackout began, or -1. */
    var dead = -1f
    /** Seconds since the end of the chapter was reached, or -1. */
    var ended = -1f
    private var strokeT = 0f
    private var gasped = true
    private val c = FloatArray(4)
    /** Standing still on the ground. */
    private var steady = false
    private var pace = 0f

    val act = level.act(this)
    private var fresh = true
    /** The hold that dropped a stone does not pick anything up again. */
    private var spent = false
    private val u = FloatArray(2)

    init { respawn(0) }

    /** Starts again at a checkpoint. What was solved stays solved, unless fresh is asked for. */
    fun respawn(cp: Int = checkpoint, first: Boolean = false) {
        checkpoint = cp
        val p = if (cp == 0 && !first && !fresh) level.again ?: level.checkpoints[0] else level.checkpoints[cp]
        child.apply { x = p.x; y = p.y; vx = 0f; vy = 0f; lungs = LUNGS; stone = false; hug = null; facing = 1f }
        bubbles.clear(); stones.clear()
        vessels.forEach { it.fill = 1f }
        dead = -1f; ended = -1f; gasped = true
        act.start(cp, first || fresh); fresh = false
    }

    fun levelAt(x: Float, y: Float): Float {
        for (p in level.pockets) if (x > p.x0 && x < p.x1 && y > p.top && y < p.level + 0.6f) return p.level
        return 0f
    }

    /** The water's own velocity at a point. */
    fun flow(x: Float, y: Float, out: FloatArray) {
        out[0] = 0f; out[1] = 0f
        if (act.sheltered(x, y)) return
        for (k in level.currents) if (act.currentOn(k.id)) { val s = k.strength(x, y); out[0] += k.vx * s; out[1] += k.vy * s }
    }

    fun murk(x: Float): Float {
        var m = act.murk(x)
        for (k in level.murk) m = maxOf(m, k.density * (minOf(x - k.x0, k.x1 - x) / 5f).coerceIn(0f, 1f))
        return m
    }

    fun kill() { if (dead < 0f && ended < 0f) { letGo(); act.letGo(); dead = 0f; sounds += Sound.DEATH } }

    fun step(input: Input) {
        time += DT
        if (dead >= 0f) {
            dead += DT
            child.vx *= 0.99f; child.vy = child.vy * 0.98f - 0.004f
            moveChild()
            stepThings()
            act.step()
            if (dead > 2.4f) respawn()
            return
        }
        var mx = input.mx; var my = input.my
        if (ended >= 0f) { ended += DT; if (level.vista == Vista.ICE || level.vista == Vista.HALL) { mx = 0f; my = -0.3f } else if (level.vista == Vista.END || level.vista == Vista.DAWN) { mx = 0f; my = 0f } else { mx = 0.45f; my = 0.05f } }
        val m = hypot(mx, my)
        if (m > 1f) { mx /= m; my /= m }
        if (abs(mx) > 0.15f) child.facing = if (mx > 0) 1f else -1f

        if (ended < 0f) hands(input)
        swim(mx, my)
        moveChild()
        breathe()
        stepThings()
        act.step()

        if (ended < 0f && (child.x > level.endX || act.finished())) { letGo(); act.letGo(); ended = 0f; sounds += Sound.END }
        for (i in level.lost.indices) if (!lostTaken[i] && hypot(child.x - level.lost[i][0], child.y - level.lost[i][1]) < 0.7f) {
            lostTaken[i] = true; sounds += Sound.LOST
        }
    }

    private fun hands(input: Input) {
        aimX = input.aimX; aimY = input.aimY
        val ch = child
        if (!input.hold && ch.hug != null) letGo()
        if (!input.hold && act.holding) act.letGo()
        if (!input.hold) spent = false
        if (input.hold && ch.hug == null && !act.holding && !spent) grab()
        if (input.tap && ch.hug == null && !act.holding && !ch.onLand && ch.lungs > 3f) {
            ch.lungs -= 2f
            bubbles += Bubble(ch.x + ch.facing * 0.45f, ch.y - 0.25f, 1.4f * pressure(ch.y))
            sounds += Sound.EXHALE
            act.hear(ch.x, ch.y)
        }
        if (input.drop && ch.stone) {
            ch.stone = false; spent = ch.hug == null
            stones += Stone(ch.x, ch.y + 0.2f)
            sounds += Sound.STONE_DROP
        }
        ch.hug?.let {
            it.x = ch.x + ch.facing * 0.42f + input.aimX * 0.3f
            it.y = ch.y - 0.02f + input.aimY * 0.3f
        }
    }

    private fun letGo() {
        child.hug?.let { it.vx = child.vx; it.vy = child.vy; it.age = 0f; bubbles += it; sounds += Sound.RELEASE }
        child.hug = null
    }

    /** What the hold can reach now: 1 bubble, 2 vessel, 3 stone, 4 something of the chapter, 0 nothing. */
    fun reachable(): Int {
        val ch = child
        if (act.urgent()) return 4
        if (bubbles.any { near(it) }) return 1
        if (vessels.any { it.fill >= 1f && hypot(it.x - ch.x, it.y - 0.4f - ch.y) < REACH + 0.3f }) return 2
        if (!ch.stone && (level.piles.any { hypot(it - ch.x, level.ground.at(it) - 0.3f - ch.y) < REACH + 0.4f } ||
                stones.any { hypot(it.x - ch.x, it.y - ch.y) < REACH })) return 3
        return if (act.reach()) 4 else 0
    }

    private fun near(b: Bubble) = b.volume() > 0.5f && hypot(b.x - child.x, b.y - child.y) - b.radius() < REACH * 0.75f

    private fun grab() {
        val ch = child
        when (reachable()) {
            1 -> {
                val b = bubbles.filter { near(it) }.maxBy { it.air }
                bubbles -= b; ch.hug = b
                sounds += Sound.HUG
            }
            2 -> {
                val v = vessels.first { it.fill >= 1f && hypot(it.x - ch.x, it.y - 0.4f - ch.y) < REACH + 0.3f }
                v.fill = 0f
                ch.hug = Bubble(v.x, v.y - 0.4f, v.volume * pressure(v.y - 0.4f))
                sounds += Sound.HUG
            }
            3 -> {
                stones.minByOrNull { hypot(it.x - ch.x, it.y - ch.y) }
                    ?.takeIf { hypot(it.x - ch.x, it.y - ch.y) < REACH }?.let { stones -= it }
                ch.stone = true
                sounds += Sound.STONE
            }
            4 -> act.grab()
        }
    }

    private fun swim(mx: Float, my: Float) {
        val ch = child
        val s = ch.y - levelAt(ch.x, ch.y)
        val footing = c[3] < -0.5f || (steady && mx == 0f)
        steady = footing && mx == 0f && s < -0.12f
        ch.onLand = s < -0.12f && (footing || ch.y + 0.55f > level.ground.at(ch.x))
        if (ch.onLand) {
            // Walk along the slope; stand still without input.
            val slope = (level.ground.at(ch.x + 0.3f) - level.ground.at(ch.x - 0.3f)) / 0.6f
            ch.vx += (mx * 1.6f - ch.vx) * DT * 9f
            ch.vy = ch.vx * slope + 0.4f
            if (steady) { ch.vx = 0f; ch.vy = 0f }
            strokeT += abs(ch.vx) * DT
            if (strokeT > 0.75f) { strokeT = 0f; sounds += Sound.STEP }
            return
        }
        if (s < -0.12f) { ch.vy += 12f * DT; ch.vx += mx * 2f * DT; return }
        val hug = ch.hug
        ch.grip = act.upsideDown && hug != null && c[3] > 0.5f && hug.volume() > GRIP
        if (ch.grip) {
            // Pinned by the bubble: no current can take the Child, and slopes do not matter.
            pace += (mx * 1.8f - pace) * DT * 9f
            val nx = c[2]; val ny = c[3]
            ch.vx = pace * ny - nx * 0.6f; ch.vy = -pace * nx - ny * 0.6f
            strokeT += abs(pace) * DT
            if (strokeT > 0.75f) { strokeT = 0f; sounds += Sound.STEP }
            return
        }
        pace = ch.vx
        val clog = if (level.inSlow(ch.x, ch.y)) 0.5f else 1f
        val thrust = (if (hug != null) HUG_THRUST else THRUST) * clog
        var ax = mx * thrust
        var ay = my * thrust
        if (hug != null) ay -= lift(hug.volume()) * clog
        if (ch.stone) ay += STONE_WEIGHT * clog
        ay -= act.lift
        // Lungs full of air: resting just under the surface, the Child comes up to it.
        if (mx == 0f && my == 0f && hug == null && !ch.stone && s < 0.9f) ay -= 2.5f
        flow(ch.x, ch.y, u)
        if (s < 0.15f) ay += 12f * minOf(1.5f, (0.15f - s) / 0.15f)
        // The water catches whoever falls back into it, unless they mean to dive.
        if (s < 0.4f && ch.vy > 0f && my < 0.2f && !ch.stone) ay -= ch.vy * 9f
        ch.vx += (ax - (ch.vx - u[0]) * DRAG) * DT
        ch.vy += (ay - (ch.vy - u[1]) * DRAG) * DT
        strokeT += hypot(mx, my) * DT
        if (strokeT > 0.95f) { strokeT = 0f; if (s > 0.2f) sounds += Sound.STROKE }
    }

    private fun moveChild() {
        val ch = child
        val before = ch.y - levelAt(ch.x, ch.y)
        level.resolve(ch.x + ch.vx * DT, ch.y + ch.vy * DT, if (ch.hug != null) 0.5f else 0.38f, c, act.solids)
        ch.x = maxOf(c[0], -6f); ch.y = c[1]
        val into = ch.vx * c[2] + ch.vy * c[3]
        if (into < 0f) {
            val speed = hypot(ch.vx, ch.vy)
            ch.vx -= into * c[2]; ch.vy -= into * c[3]
            // Slide along rough rock instead of sticking to every bump.
            val rest = hypot(ch.vx, ch.vy)
            if (!ch.onLand && !ch.grip && rest > speed * 0.5f) { val k = minOf(speed / rest, 1.6f); ch.vx *= k; ch.vy *= k }
        }
        if (before > 0.5f != ch.y - levelAt(ch.x, ch.y) > 0.5f && abs(ch.vy) > 0.8f) sounds += Sound.SPLASH
    }

    private fun breathe() {
        val ch = child
        ch.breathing = ch.y < levelAt(ch.x, ch.y) + 0.3f
        if (ended >= 0f) return
        if (ch.breathing) {
            if (!gasped) { gasped = true; if (ch.lungs < 12f) { need = 1f - ch.lungs / 12f; sounds += Sound.GASP } }
            ch.lungs = minOf(LUNGS, ch.lungs + 10f * DT)
            for (i in checkpoint + 1 until level.checkpoints.size) {
                val p = level.checkpoints[i]
                if (ch.x > p.x0 && ch.x < p.x1) checkpoint = i
            }
            return
        }
        gasped = false
        val b = ch.hug
        if (b != null && !act.keeps) {
            var use = DT
            if (ch.lungs < LUNGS) { ch.lungs = minOf(LUNGS, ch.lungs + 4f * DT); use += 2f * DT }
            b.air -= use * pressure(b.y)
            if (b.volume() < 0.3f) { ch.hug = null; sounds += Sound.POP }
        } else {
            ch.lungs -= DT
            if (ch.lungs <= 0f) { ch.lungs = 0f; ch.hug = null; dead = 0f; sounds += Sound.DEATH }
        }
    }

    private val o = FloatArray(4)

    private fun stepThings() {
        for (v in vessels) if (v.fill < 1f) v.fill = minOf(1f, v.fill + DT / 8f)
        for (s in stones) {
            s.vy = minOf(3f, s.vy + 8f * DT)
            level.resolve(s.x, s.y + s.vy * DT, 0.2f, o, act.solids)
            if (o[3] != 0f) s.vy = 0f
            s.x = o[0]; s.y = o[1]
        }
        var i = 0
        while (i < bubbles.size) {
            val b = bubbles[i]
            b.age += DT
            val r = b.radius()
            val rise = 0.9f + 1.4f * r
            flow(b.x, b.y, u)
            b.vy += (u[1] - rise - b.vy) * 5f * DT
            b.vx += (u[0] - b.vx) * 2.5f * DT
            level.resolve(b.x + b.vx * DT, b.y + b.vy * DT, r, o, act.solids)
            val into = b.vx * o[2] + b.vy * o[3]
            if (into < 0f) { b.vx -= into * o[2]; b.vy -= into * o[3] }
            b.x = o[0]; b.y = o[1]
            for (j in bubbles.indices.reversed()) if (j > i) {
                val q = bubbles[j]
                if (hypot(q.x - b.x, q.y - b.y) < (r + q.radius()) * 0.8f) { b.air += q.air; bubbles.removeAt(j) }
            }
            if (b.y - r * 0.5f < levelAt(b.x, b.y)) { bubbles.removeAt(i); sounds += Sound.POP; act.hear(b.x, b.y) } else i++
        }
    }
}
