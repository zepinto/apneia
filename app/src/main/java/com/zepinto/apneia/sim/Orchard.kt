package com.zepinto.apneia.sim

import kotlin.math.abs
import kotlin.math.hypot

/** Chapter 2, the Orchard: the apples, the breath held past the catfish, the dinner bell, and water that pushes back. */
object Orchard {
    const val WALL_X = 118f
    const val NET_X0 = 33.5f
    const val NET_X1 = 42f
    const val NET_Y = 3.6f
    val apples = listOf(floatArrayOf(15f, 5.1f), floatArrayOf(22.4f, 5.6f), floatArrayOf(35.2f, 6.3f), floatArrayOf(36.9f, 5.6f), floatArrayOf(34f, 5.3f))
    const val NEEDED = 4

    fun level() = Level(
        ground = Profile(floatArrayOf(
            -20f, -4f, -4f, -1.6f, 0f, 2.2f, 6f, 5f, 14f, 7.2f, 24f, 8.4f, 33f, 9f, 37.9f, 9f, 38.1f, 13.2f, 47f, 13.4f, 52.5f, 13.2f,
            54.5f, 12.4f, 56.5f, 9.6f, 66f, 9.6f, 72f, 10.6f, 80f, 11f, 98f, 11.6f, 112f, 11.4f, 122f, 11.3f, 130f, 11f, 142f, 10f, 150f, 10.1f,
            160f, 9.9f, 176f, 10f, 179.5f, 10.5f, 181f, 16f, 183f, 30f, 250f, 34f), 0.07f, 21),
        roofs = listOf(
            Profile(floatArrayOf(41.1f, -7f, 41.3f, 10.7f, 47f, 10.9f, 52f, 10.5f, 53.6f, 9.5f, 54f, -7f), 0.06f, 22),
            Profile(floatArrayOf(72f, -7f, 72.3f, 5f, 76f, 5.5f, 90f, 5.3f, 104f, 5.2f, 109.4f, 5.1f, 109.6f, 2.6f, 112.2f, 2.6f, 112.4f, 5.1f,
                124f, 4.9f, 127.5f, 4f, 128f, -7f), 0.05f, 23)),
        blocks = emptyList(),
        pockets = listOf(AirPocket(109.6f, 112.2f, 2.5f, 3.9f)),
        slow = listOf(SlowZone(45f, 47f, Tangle.ROOTS), SlowZone(100f, 103f, Tangle.WEED)),
        checkpoints = listOf(Checkpoint(-5f, 20f, 4f, 0.15f), Checkpoint(26f, 41f, 31f, 0.15f), Checkpoint(54.5f, 72f, 65f, 0.15f),
            Checkpoint(109.6f, 112.2f, 110.9f, 4f), Checkpoint(128.2f, 146f, 142f, 0.15f)),
        vessels = listOf(VesselSpec(76.5f, 10.8f, 22f, Refill.VENT), VesselSpec(159.5f, 9.9f, 30f, Refill.VENT)),
        piles = listOf(155.5f),
        props = listOf(Prop(PropKind.TREES, 3f, 0f, 30f), Prop(PropKind.TREES, 60f, 0f, 70f), Prop(PropKind.TREES, 143f, 0f, 146f),
            Prop(PropKind.WALLS, 148f, 0f, 176f)),
        lost = listOf(floatArrayOf(51.4f, 11.4f), floatArrayOf(137.5f, 5.6f)),
        endX = 180f,
        currents = listOf(Current(37.6f, 9.4f, 55.5f, 14f, 1f, 0f), Current(117f, 4f, 130f, 12f, 1.3f, 0f, 1),
            Current(146f, -1f, 178f, 6.4f, -3f, 0f), Current(146f, 6f, 178f, 11f, -0.3f, 0f)),
        murk = listOf(Murk(74f, 122f, 0.38f)),
        act = { OrchardAct(it) })
}

class Apple(var x: Float, var y: Float) { var vy = 0f; var state = TREE
    companion object { const val TREE = 0; const val FREE = 1; const val HELD = 2; const val NET = 3 } }

/** Old and blind. It hears breath leaving a mouth and bubbles bursting, turns, and strikes at the sound. */
class Catfish(var x: Float, var y: Float) {
    enum class Mood { REST, ALERT, CHARGE, RETURN, LEAVE, GONE }
    var mood = Mood.REST
    var face = 1f
    var timer = 0f
    var tx = 0f; var ty = 0f
    var vx = 0f; var vy = 0f
    /** 0 asleep, 1 about to strike. */
    var alarm = 0f
}

class OrchardAct(w: World) : Act(w) {
    val apples = Orchard.apples.map { Apple(it[0], it[1]) }
    var doorOpen = false
    /** 0 shut, 1 carried off. */
    var door = 0f
    var wallBroken = false
    var sinceBreak = 99f
    val cat = Catfish(HOME_X, HOME_Y)
    private var held: Apple? = null
    private val doorSolid = box(37.7f, 8.9f, 41.4f, 9.2f)
    private val wallSolid = box(Orchard.WALL_X, 4f, Orchard.WALL_X + 1.4f, 12f)

    companion object { const val HOME_X = 97f; const val HOME_Y = 9.7f; const val HEARING = 9f }

    val netted get() = apples.count { it.state == Apple.NET }

    override fun start(checkpoint: Int, first: Boolean) {
        held = null
        if (first) {
            doorOpen = checkpoint >= 2; door = if (doorOpen) 1f else 0f
            wallBroken = checkpoint >= 4; sinceBreak = 99f
            apples.forEachIndexed { i, a -> a.x = Orchard.apples[i][0]; a.y = Orchard.apples[i][1]; a.vy = 0f; a.state = Apple.TREE }
        } else for ((i, a) in apples.withIndex()) if (a.state != Apple.NET) { a.x = Orchard.apples[i][0]; a.y = Orchard.apples[i][1]; a.vy = 0f; a.state = Apple.TREE }
        cat.mood = if (wallBroken) Catfish.Mood.GONE else Catfish.Mood.REST
        cat.x = HOME_X; cat.y = HOME_Y; cat.face = 1f; cat.alarm = 0f
        shape()
    }

    private fun shape() {
        solids.clear()
        if (!doorOpen) solids += doorSolid
        if (!wallBroken) solids += wallSolid
    }

    private fun nearest() = apples.filter { it.state == Apple.TREE || it.state == Apple.FREE }
        .minByOrNull { hypot(it.x - w.child.x, it.y - w.child.y) }?.takeIf { hypot(it.x - w.child.x, it.y - w.child.y) < 1.1f }

    override fun reach() = nearest() != null
    override fun grab() { nearest()?.let { if (it.state == Apple.TREE) w.sounds += Sound.SNAP; it.state = Apple.HELD; held = it } }
    override fun letGo() { held?.let { it.state = Apple.FREE; it.vy = 0f }; held = null }
    override val holding get() = held != null
    override val lift get() = if (held != null) 3f else 0f
    override fun currentOn(id: Int) = id != 1 || wallBroken
    override fun murk(x: Float) = if (sinceBreak < 30f && x > 112f && x < 145f) 0.75f * (1f - sinceBreak / 30f) else 0f

    override fun hear(x: Float, y: Float) {
        if (cat.mood != Catfish.Mood.REST || abs(x - cat.x) > 34f || y < 4.5f || x < 73f || x > 141f) return
        startle(x, y)
    }

    private fun startle(x: Float, y: Float) {
        cat.mood = Catfish.Mood.ALERT; cat.timer = 0.9f; cat.tx = x; cat.ty = y.coerceIn(6.6f, 10f)
        cat.face = if (x >= cat.x) 1f else -1f
        w.sounds += Sound.GROWL
    }

    override fun step() {
        held?.let { it.x = w.child.x + w.child.facing * 0.4f; it.y = w.child.y - 0.1f }
        for (a in apples) if (a.state == Apple.FREE) {
            a.vy += (-1.5f - a.vy) * 3f * World.DT
            a.y += a.vy * World.DT
            if (a.x > Orchard.NET_X0 && a.x < Orchard.NET_X1 && a.y < Orchard.NET_Y && a.y > Orchard.NET_Y - 0.4f && !doorOpen) {
                a.state = Apple.NET
                w.sounds += if (netted >= Orchard.NEEDED) Sound.CREAK else Sound.HUG
                if (netted >= Orchard.NEEDED) { doorOpen = true; shape() }
            }
            if (a.y < 0.05f) a.y = 0.05f
        }
        if (doorOpen && door < 1f) door = minOf(1f, door + World.DT / 5f)
        sinceBreak += World.DT
        catfish()
    }

    private fun catfish() {
        val c = cat; val ch = w.child
        when (c.mood) {
            Catfish.Mood.REST -> {
                val near = hypot(ch.x - c.x, ch.y - c.y) < HEARING
                if (near && ch.hug != null && w.dead < 0f) { c.tx = ch.x; c.ty = ch.y; c.alarm += World.DT / 1.2f; if (c.alarm >= 1f) startle(ch.x, ch.y) }
                else c.alarm = maxOf(0f, c.alarm - World.DT * 0.5f)
            }
            Catfish.Mood.ALERT -> {
                c.alarm = 1f; c.timer -= World.DT
                if (c.timer <= 0f) {
                    val d = maxOf(0.5f, hypot(c.tx - c.x, c.ty - c.y))
                    c.vx = (c.tx - c.x) / d * 10f; c.vy = (c.ty - c.y) / d * 10f
                    c.timer = d / 10f + 0.4f
                    c.mood = Catfish.Mood.CHARGE; w.sounds += Sound.RUSH
                }
            }
            Catfish.Mood.CHARGE -> {
                move(); bite(); c.timer -= World.DT
                if (!wallBroken && c.x > Orchard.WALL_X - 1.2f) {
                    wallBroken = true; sinceBreak = 0f; shape(); w.sounds += Sound.CRUSH
                    c.mood = Catfish.Mood.LEAVE; c.vx = 8f; c.vy = 0f; return
                }
                if (c.timer <= 0f) c.mood = Catfish.Mood.RETURN
            }
            Catfish.Mood.RETURN -> {
                val dx = HOME_X - c.x; val dy = HOME_Y - c.y; val d = hypot(dx, dy)
                c.alarm = maxOf(0f, c.alarm - World.DT * 0.4f)
                if (d < 0.1f) { c.mood = Catfish.Mood.REST; c.face = 1f; return }
                c.face = if (dx > 0) 1f else -1f
                c.vx = dx / d * minOf(3.5f, d * 2f + 0.2f); c.vy = dy / d * minOf(3.5f, d * 2f + 0.2f); move()
            }
            Catfish.Mood.LEAVE -> { move(); bite(); if (c.x > 175f) c.mood = Catfish.Mood.GONE }
            Catfish.Mood.GONE -> {}
        }
    }

    private fun move() { cat.x += cat.vx * World.DT; cat.y += cat.vy * World.DT }
    private fun bite() {
        val ch = w.child
        // The mouth reaches a little ahead of and behind the head.
        for (k in 0..2) if (hypot(ch.x - (cat.x - cat.face * k * 0.7f), ch.y - cat.y) < 1.35f) { w.kill(); return }
    }
}
