package com.zepinto.apneia.sim

import kotlin.math.hypot
import kotlin.math.sqrt

/** A closed polygon nothing can enter. World units are metres, y grows downward and the lake's surface is y = 0. */
class Solid(val pts: FloatArray) {
    val x0 = pts.filterIndexed { i, _ -> i % 2 == 0 }.min()
    val x1 = pts.filterIndexed { i, _ -> i % 2 == 0 }.max()
    val y0 = pts.filterIndexed { i, _ -> i % 2 == 1 }.min()
    val y1 = pts.filterIndexed { i, _ -> i % 2 == 1 }.max()
}

/** A line of points from left to right: the lake bed, or the underside of a rock. */
class Profile(raw: FloatArray, noise: Float, seed: Int, step: Float = 0.8f) {
    val xs: FloatArray
    val ys: FloatArray

    init {
        val ox = ArrayList<Float>()
        val oy = ArrayList<Float>()
        val rnd = java.util.Random(seed.toLong())
        for (i in 0 until raw.size / 2 - 1) {
            val ax = raw[2 * i]; val ay = raw[2 * i + 1]
            val bx = raw[2 * i + 2]; val by = raw[2 * i + 3]
            val n = maxOf(1, (hypot(bx - ax, by - ay) / step).toInt())
            for (k in 0 until n) {
                val t = k / n.toFloat()
                val s = t * t * (3 - 2 * t)
                val steep = bx - ax < 2f
                ox += ax + (bx - ax) * t
                oy += ay + (by - ay) * (if (steep) t else s) + if (k == 0) 0f else (rnd.nextFloat() - 0.5f) * 2 * noise
            }
        }
        ox += raw[raw.size - 2]; oy += raw[raw.size - 1]
        xs = ox.toFloatArray(); ys = oy.toFloatArray()
    }

    fun at(x: Float): Float {
        if (x <= xs[0]) return ys[0]
        for (i in 1 until xs.size) if (x <= xs[i]) {
            val d = xs[i] - xs[i - 1]
            return if (d < 1e-5f) ys[i] else ys[i - 1] + (ys[i] - ys[i - 1]) * (x - xs[i - 1]) / d
        }
        return ys.last()
    }

    /** Closes the line into a polygon through the horizontal at y = far. */
    fun solid(far: Float): Solid {
        val p = FloatArray(xs.size * 2 + 4)
        for (i in xs.indices) { p[2 * i] = xs[i]; p[2 * i + 1] = ys[i] }
        p[p.size - 4] = xs.last(); p[p.size - 3] = far
        p[p.size - 2] = xs[0]; p[p.size - 1] = far
        return Solid(p)
    }
}

class AirPocket(val x0: Float, val x1: Float, val top: Float, var level: Float)
enum class Tangle { NET, ROOTS, WEED }
class SlowZone(val x0: Float, val x1: Float, val kind: Tangle)
class Checkpoint(val x0: Float, val x1: Float, val x: Float, val y: Float)
enum class Refill { SPIDER, VENT }

/** Moving water: anything inside drifts at vx, vy (m/s), softly near the edges. */
class Current(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val vx: Float, val vy: Float, val id: Int = 0) {
    fun strength(x: Float, y: Float): Float {
        val e = minOf(minOf(x - x0, x1 - x), minOf(y - y0, y1 - y))
        if (e <= 0f) return 0f
        val t = minOf(1f, e / 0.8f)
        return t * t * (3 - 2 * t)
    }
}
/** Cloudy water between x0 and x1; density 0 to 1. */
class Murk(val x0: Float, val x1: Float, val density: Float)

class VesselSpec(val x: Float, val y: Float, val volume: Float, val refill: Refill)
enum class PropKind { JETTY, BOAT, GATE, SHOES, TREES, WALLS, ROOM, CHAIR, GALLERY, CHURCH }
/** What opens up in the distance when the chapter ends. */
enum class Vista { VILLAGE, DAM, ICE, BELL, END, WALKER, HALL, DAWN }
/** Something to draw; x, y, x1, y1 mean what the kind needs. */
class Prop(val kind: PropKind, val x: Float, val y: Float, val x1: Float = x, val y1: Float = y)

fun box(a: Float, b: Float, c: Float, d: Float) = Solid(floatArrayOf(a, b, c, b, c, d, a, d))

/** Everything that stays the same in a chapter. */
class Level(
    val ground: Profile,
    val roofs: List<Profile>,
    blocks: List<Solid>,
    val pockets: List<AirPocket>,
    val slow: List<SlowZone>,
    val checkpoints: List<Checkpoint>,
    val vessels: List<VesselSpec>,
    val piles: List<Float>,
    val props: List<Prop>,
    /** Lost breaths hidden in the chapter, as x, y. */
    val lost: List<FloatArray>,
    val endX: Float,
    val currents: List<Current> = emptyList(),
    val murk: List<Murk> = emptyList(),
    /** What moves and thinks in this chapter. */
    val act: (World) -> Act = { Act(it) },
    val vista: Vista = Vista.VILLAGE,
    /** Seconds from the end of the chapter to the next. */
    val endLength: Float = 13f,
    /** Built things: solid, and drawn as plain silhouettes. */
    val masonry: List<Solid> = emptyList(),
    /** Where the Child wakes after a blackout in the first part, if not at its beginning. */
    val again: Checkpoint? = null,
) {
    val solids: List<Solid> = listOf(ground.solid(ground.ys.max() + 30f)) + roofs.map { it.solid(-8f) } + blocks + masonry

    fun inside(x: Float, y: Float, moving: List<Solid> = emptyList()): Boolean {
        for (k in 0 until solids.size + moving.size) {
            val s = if (k < solids.size) solids[k] else moving[k - solids.size]
            if (x < s.x0 || x > s.x1 || y < s.y0 || y > s.y1) continue
            val p = s.pts
            var hit = false
            var ax = p[p.size - 2]; var ay = p[p.size - 1]
            for (i in p.indices step 2) {
                if ((ay > y) != (p[i + 1] > y) && x < (p[i] - ax) * (y - ay) / (p[i + 1] - ay) + ax) hit = !hit
                ax = p[i]; ay = p[i + 1]
            }
            if (hit) return true
        }
        return false
    }

    fun inSlow(x: Float, y: Float) = y > 0.3f && slow.any { x > it.x0 && x < it.x1 }

    /** Pushes a circle out of the solids. out = x, y, nx, ny of the last contact (0, 0 when free). */
    fun resolve(x: Float, y: Float, r: Float, out: FloatArray, moving: List<Solid> = emptyList()) {
        var px = x; var py = y
        out[2] = 0f; out[3] = 0f
        for (iter in 0 until 3) {
            var hit = false
            for (k in 0 until solids.size + moving.size) {
                val s = if (k < solids.size) solids[k] else moving[k - solids.size]
                if (px + r < s.x0 || px - r > s.x1 || py + r < s.y0 || py - r > s.y1) continue
                val p = s.pts
                var inside = false
                var best = Float.MAX_VALUE; var qx = 0f; var qy = 0f
                var ax = p[p.size - 2]; var ay = p[p.size - 1]
                var i = 0
                while (i < p.size) {
                    val bx = p[i]; val by = p[i + 1]
                    if ((ay > py) != (by > py) && px < (bx - ax) * (py - ay) / (by - ay) + ax) inside = !inside
                    val dx = bx - ax; val dy = by - ay
                    val l = dx * dx + dy * dy
                    val t = if (l < 1e-9f) 0f else (((px - ax) * dx + (py - ay) * dy) / l).coerceIn(0f, 1f)
                    val cx = ax + dx * t; val cy = ay + dy * t
                    val d = (px - cx) * (px - cx) + (py - cy) * (py - cy)
                    if (d < best) { best = d; qx = cx; qy = cy }
                    ax = bx; ay = by
                    i += 2
                }
                val d = sqrt(best)
                if (!inside && d >= r) continue
                if (d < 1e-6f) continue
                val side = if (inside) -1f else 1f
                val nx = (px - qx) / d * side; val ny = (py - qy) / d * side
                px = qx + nx * r; py = qy + ny * r
                out[2] = nx; out[3] = ny
                hit = true
            }
            if (!hit) break
        }
        out[0] = px; out[1] = py
    }
}
