package com.zepinto.apneia.sim

import kotlin.math.abs
import kotlin.math.hypot

/** Chapter 4, the Dam: water that pulls unseen, the turbine, the empty diver, and the shaft. */
object Dam {
    const val HOOK_X = 45f
    const val HOOK_Y = 9.4f
    const val TURBINE_X = 54f
    const val JAM = 8f
    const val HOSE_X = 77.5f
    const val HOSE_Y = 8f
    /** Volume of air that makes the suit stand up. */
    const val SUIT_AIR = 27f
    const val SUIT_X = 83.6f
    const val GATE_X = 87f
    const val SHAFT_X0 = 100f
    const val SHAFT_X1 = 108f
    const val DRY = 17.6f
    /** Water in the shaft climbs this fast, m/s. */
    const val CLIMB = 0.42f
    /** When each beam comes loose, and its side: 0 left, 1 right. */
    val beamAt = floatArrayOf(5f, 11f, 16.5f, 22f, 27f, 32f)
    val beamSide = intArrayOf(0, 1, 1, 0, 1, 0)
    /** The intakes: x0, x1, and which grilles pull (1 floor, 2 roof, 3 both). Nothing shows it but a bubble. */
    val intakes = arrayOf(floatArrayOf(13f, 16.5f, 1f), floatArrayOf(22f, 25.5f, 2f), floatArrayOf(28.5f, 32f, 3f))
    const val HIDDEN = 10

    private val jets = intakes.flatMap { (a, b, how) -> when (how) {
        1f -> listOf(Current(a, 7.6f, b, 14f, 0f, 5f, HIDDEN))
        2f -> listOf(Current(a, 4f, b, 9.8f, 0f, -5f, HIDDEN))
        else -> listOf(Current(a, 9.9f, b, 14f, 0f, 5f, HIDDEN), Current(a, 4f, b, 7.8f, 0f, -5f, HIDDEN))
    } }

    fun level() = Level(
        ground = Profile(floatArrayOf(-20f, 25f, 4f, 22f, 7.8f, 20f, 8f, 13f, 36f, 13f, 40f, 12f, 58f, 12f, 62f, 13f, 88f, 13f, 100f, 22f, 108f, 22f, 130f, 22f), 0.03f, 41),
        roofs = emptyList(), blocks = listOf(box(SHAFT_X0 - 0.5f, -4f, SHAFT_X1 + 0.5f, 0.45f)),
        pockets = listOf(AirPocket(18.2f, 20.4f, 3.7f, 4.9f), AirPocket(34.1f, 38f, 3.4f, 4.7f), AirPocket(61.1f, 65f, 5.4f, 6.7f), AirPocket(SHAFT_X0, SHAFT_X1, -2f, DRY)),
        slow = emptyList(),
        checkpoints = listOf(Checkpoint(-6f, 7f, 1f, 0.15f), Checkpoint(34.1f, 38f, 36f, 4.8f), Checkpoint(61.1f, 65f, 63f, 6.8f), Checkpoint(SHAFT_X0, SHAFT_X1, 104f, DRY + 0.1f)),
        vessels = listOf(VesselSpec(68.5f, 13f, 22f, Refill.VENT)),
        piles = emptyList(),
        props = listOf(Prop(PropKind.GALLERY, 8f, 3.4f, 38.2f, 14f), Prop(PropKind.GALLERY, 38.2f, 5.4f, 88f, 14f), Prop(PropKind.GALLERY, 88f, 6f, SHAFT_X0, 23f), Prop(PropKind.GALLERY, SHAFT_X0, 0f, SHAFT_X1, 23f)),
        lost = listOf(floatArrayOf(3f, 20.4f), floatArrayOf(97.6f, 16.9f)),
        endX = 400f,
        currents = listOf(Current(-2f, 3f, 8.6f, 13f, 0.9f, 0f), Current(8f, 4.6f, 35f, 13.4f, 0.8f, 0f, HIDDEN), Current(39f, 6.6f, 60f, 12.4f, 1.2f, 0f),
            Current(80f, 7f, 90f, 13.4f, 1.8f, 0.3f, 1), Current(88f, 8f, 101f, 22.4f, 1.6f, 1.1f, 1)) + jets,
        murk = listOf(Murk(37f, 62f, 0.42f), Murk(64f, 100f, 0.24f)),
        act = { DamAct(it) }, vista = Vista.ICE,
        masonry = listOf(Solid(floatArrayOf(8f, -4f, 8f, 5f, 18f, 5f, 18.2f, 3.6f, 20.4f, 3.6f, 20.6f, 5f, 34f, 5f, 34.1f, 3.4f, 38f, 3.4f, 38.2f, 7f, 61f, 7f,
            61.1f, 5.4f, 65f, 5.4f, 65.2f, 7f, 87.6f, 7f, 89f, 9f, 99.8f, 18f, SHAFT_X0, 18f, SHAFT_X0, -4f)),
            box(SHAFT_X1, -4f, 126f, 24f)))
}

class DamAct(w: World) : Act(w) {
    /** The scarecrow: on its hook, held, drifting, in the blades, or gone. */
    enum class Straw { HOOK, HELD, FREE, JAM, GONE }
    var straw = Straw.HOOK
    var sx = Dam.HOOK_X
    var sy = Dam.HOOK_Y
    private var svx = 0f
    private var svy = 0f
    var strawT = 0f
    /** Blade angle and speed (0 stopped, 1 full). */
    var angle = 0f
    var spin = 1f
    /** Air in the suit, and how far it has stood up. */
    var air = 0f
    var stand = 0f
    var gate = 0f
    /** Seconds since the Child swam under the gate. */
    var wave = -1f
    /** Time in the shaft, or -1 while it is dry. */
    var flood = -1f
    val beamY = FloatArray(Dam.beamAt.size) { -9f }
    private val shaft get() = w.level.pockets[3]
    val open get() = air >= Dam.SUIT_AIR

    override fun start(checkpoint: Int, first: Boolean) {
        straw = Straw.HOOK; sx = Dam.HOOK_X; sy = Dam.HOOK_Y; strawT = 0f; spin = 1f
        if (first) { air = if (checkpoint >= 3) Dam.SUIT_AIR else 0f; stand = if (open) 1f else 0f; gate = stand; wave = -1f }
        flood = -1f; shaft.level = Dam.DRY; beamY.fill(-9f)
        shape()
    }

    private fun shape() {
        solids.clear()
        if (gate < 1f) solids += box(Dam.GATE_X - 0.3f, 6.5f - gate * 4.5f, Dam.GATE_X + 0.3f, 13.3f - gate * 4.5f)
    }

    private fun near() = (straw == Straw.HOOK || straw == Straw.FREE) && hypot(sx - w.child.x, sy - w.child.y) < 1.4f
    override fun reach() = near()
    override fun grab() { if (near()) { straw = Straw.HELD; w.sounds += Sound.SNAP } }
    override fun letGo() { if (straw == Straw.HELD) { straw = Straw.FREE; svx = w.child.vx; svy = w.child.vy } }
    override val holding get() = straw == Straw.HELD
    override fun currentOn(id: Int) = id != 1 || gate > 0.2f
    override fun sheltered(x: Float, y: Float) = x > 86f && x < 102f && w.level.inside(x, y)
    override fun finished() = flood >= 0f && shaft.level < 0.7f && w.child.y < 2.5f

    override fun step() {
        intakes(); turbine(); diver(); rise()
    }

    private fun intakes() {
        val ch = w.child
        for ((a, b, how) in Dam.intakes) if (ch.x > a && ch.x < b) {
            if (how != 2f && ch.y > 12.2f) w.kill()
            if (how != 1f && ch.y < 5.75f) w.kill()
        }
    }

    private val u = FloatArray(2)

    private fun turbine() {
        strawT += World.DT
        when (straw) {
            Straw.HELD -> { sx = w.child.x + w.child.facing * 0.5f; sy = w.child.y }
            Straw.FREE -> {
                w.flow(sx, sy, u)
                svx += (u[0] - svx) * 2f * World.DT; svy += ((Dam.HOOK_Y - sy) * 0.3f - svy) * 2f * World.DT
                sx += svx * World.DT; sy += svy * World.DT
                if (sx > 59f) { straw = Straw.GONE; strawT = 0f }
            }
            Straw.JAM -> {
                val was = strawT - World.DT
                for (k in 1..2) if (was < Dam.JAM * k / 3f && strawT >= Dam.JAM * k / 3f) w.sounds += Sound.SPLINTER
                if (strawT > Dam.JAM) { straw = Straw.GONE; strawT = 0f; w.sounds += Sound.CRUSH }
            }
            // The current brings the next one: the orchards were full of them.
            Straw.GONE -> if (strawT > 5f) { straw = Straw.HOOK; sx = Dam.HOOK_X; sy = Dam.HOOK_Y }
            Straw.HOOK -> {}
        }
        if ((straw == Straw.HELD || straw == Straw.FREE) && abs(sx - Dam.TURBINE_X) < 0.75f) {
            straw = Straw.JAM; strawT = 0f; sx = Dam.TURBINE_X; w.sounds += Sound.GRIND
        }
        spin = if (straw == Straw.JAM) maxOf(0f, spin - World.DT * 4f) else minOf(1f, spin + World.DT * 1.5f)
        angle += spin * 4.2f * World.DT
        if (spin > 0.4f && abs(w.child.x - Dam.TURBINE_X) < 0.75f && w.child.y > 6.5f && w.child.y < 13f) w.kill()
    }

    private fun diver() {
        for (i in w.bubbles.indices.reversed()) {
            val b = w.bubbles[i]
            if (open || abs(b.x - Dam.HOSE_X) > 1.3f || b.y > Dam.HOSE_Y + 1.2f || b.y < 6.8f) continue
            air = minOf(Dam.SUIT_AIR, air + b.volume()); w.bubbles.removeAt(i)
            w.sounds += Sound.SWELL
            if (open) w.sounds += Sound.SLUICE
        }
        val want = if (open) 1f else air / Dam.SUIT_AIR * 0.45f
        if (stand < want) stand = minOf(want, stand + World.DT / 4f)
        if (open && stand > 0.5f && gate < 1f) { gate = minOf(1f, gate + World.DT / 3f); shape() }
        if (wave < 0f && gate >= 1f && w.child.x > Dam.GATE_X + 1.5f) wave = 0f
        if (wave >= 0f) wave += World.DT
    }

    private fun rise() {
        val ch = w.child
        if (flood < 0f) { if (w.dead < 0f && ch.x > Dam.SHAFT_X0 + 0.4f && ch.breathing) flood = 0f else return }
        flood += World.DT
        shaft.level = maxOf(0f, Dam.DRY - flood * Dam.CLIMB)
        if (w.ended >= 0f) return
        for (i in beamY.indices) {
            val since = flood - Dam.beamAt[i]
            if (since < 0f) continue
            if (since < World.DT * 1.5f) w.sounds += Sound.CREAK
            if (since < WARN) { beamY[i] = 0.3f; continue }
            if (beamY[i] > 24f) continue
            val wet = beamY[i] > shaft.level
            if (!wet && beamY[i] + 8f * World.DT > shaft.level) w.sounds += Sound.SPLASH
            beamY[i] += (if (wet) 3.2f else 8f) * World.DT
            val x0 = if (Dam.beamSide[i] == 0) Dam.SHAFT_X0 else Dam.SHAFT_X1 - 4f
            if (ch.x > x0 - 0.2f && ch.x < x0 + 4.2f && abs(ch.y - beamY[i]) < 0.55f) w.kill()
        }
        if (shaft.level < 0.7f && ch.y < 2.5f) w.sounds += Sound.ICE
    }

    companion object { const val WARN = 2f }
}
