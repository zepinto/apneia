package com.zepinto.apneia

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.zepinto.apneia.sim.Apple
import com.zepinto.apneia.sim.Bubble
import com.zepinto.apneia.sim.Catfish
import com.zepinto.apneia.sim.Orchard
import com.zepinto.apneia.sim.Bell
import com.zepinto.apneia.sim.BellAct
import com.zepinto.apneia.sim.Dam
import com.zepinto.apneia.sim.DamAct
import com.zepinto.apneia.sim.Drain
import com.zepinto.apneia.sim.DrainAct
import com.zepinto.apneia.sim.Ice
import com.zepinto.apneia.sim.IceAct
import com.zepinto.apneia.sim.Lantern
import com.zepinto.apneia.sim.LanternAct
import com.zepinto.apneia.sim.OrchardAct
import com.zepinto.apneia.sim.Profile
import com.zepinto.apneia.sim.PropKind
import com.zepinto.apneia.sim.Refill
import com.zepinto.apneia.sim.Solid
import com.zepinto.apneia.sim.Tangle
import com.zepinto.apneia.sim.Village
import com.zepinto.apneia.sim.VillageAct
import com.zepinto.apneia.sim.Vista
import com.zepinto.apneia.sim.Walker
import com.zepinto.apneia.sim.WalkerAct
import com.zepinto.apneia.sim.World
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** Draws the world in shades of grey. Everything is generated here: there are no image files. */
/** deep: the blue and green look, with weed and fish. Otherwise the first, grey one. */
class Painter(private val deep: Boolean = true) {
    var camX = 3f
    var camY = -1f
    /** Metres of world from top to bottom of the screen. */
    var viewH = 9.5f
    /** Set to 1 when something heavy breaks. */
    var shake = 0f
    private var t = 0f
    private var w = 1f
    private var h = 1f
    private var scale = 1f
    private var left = 0f
    private var right = 0f
    private var top = 0f
    private var bottom = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val img = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val tile = Paint(Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val rect = RectF()
    /** What each grey becomes: blue where it is dark, green where the light comes in. */
    private val tones = IntArray(256) { v ->
        if (!deep) Color.rgb(v, v, v) else {
            val at = intArrayOf(0, 6, 44, 70, 104, 150, 196, 255)
            val r = intArrayOf(1, 2, 5, 8, 17, 58, 138, 230); val g = intArrayOf(6, 12, 42, 68, 104, 156, 208, 252); val b = intArrayOf(12, 19, 64, 90, 116, 146, 182, 238)
            var i = 0; while (v > at[i + 1]) i++
            val f = (v - at[i]) / (at[i + 1] - at[i]).toFloat()
            fun mix(q: IntArray) = (q[i] + (q[i + 1] - q[i]) * f).toInt()
            Color.rgb(mix(r), mix(g), mix(b))
        }
    }
    private fun faded(rgb: Int, a: Float) = (rgb and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
    private fun grey(v: Int, a: Float = 1f) = faded(tones[v.coerceIn(0, 255)], a)
    private val black = grey(4)
    private val leaf = if (deep) Color.rgb(3, 27, 27) else black

    private val water = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, 30f, intArrayOf(grey(196), grey(150), grey(104), grey(70), grey(44)),
            floatArrayOf(0f, 0.12f, 0.32f, 0.62f, 1f), Shader.TileMode.CLAMP)
    }
    private val sky = Paint().apply {
        shader = LinearGradient(0f, -9f, 0f, 0f, intArrayOf(grey(58), grey(128), grey(186)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
    }
    private val sheen = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 1.6f, grey(255, 0.4f), grey(255, 0f), Shader.TileMode.CLAMP) }
    private val shaft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, 11f, grey(255, 0.17f), grey(255, 0f), Shader.TileMode.CLAMP)
    }
    private val glow: Bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawPaint(Paint().apply {
            shader = RadialGradient(64f, 64f, 64f, intArrayOf(grey(255, 1f), grey(255, 0.35f), grey(255, 0.09f), grey(255, 0f)),
                floatArrayOf(0f, 0.25f, 0.6f, 1f), Shader.TileMode.CLAMP)
        })
    }
    private val grain = Paint().apply {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val r = Random(1)
        val px = IntArray(256 * 256) { val v = r.nextInt(256); Color.argb(20, v, v, v) }
        b.setPixels(px, 0, 256, 0, 0, 256, 256)
        shader = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    private val grainMatrix = Matrix()
    private val dark = Paint()
    private val darkShader = RadialGradient(0f, 0f, 1f, intArrayOf(grey(0, 0f), grey(0, 0.1f), grey(0, 0.88f), grey(0, 1f)),
        floatArrayOf(0f, 0.45f, 0.88f, 1f), Shader.TileMode.CLAMP)
    private val darkMatrix = Matrix()

    // ---- soft silhouettes behind and in front of the scene ----

    private class Layer(val bmp: Bitmap, val par: Float, val wide: Float, val tall: Float, val alpha: Float, val ink: Int)

    private fun layer(seed: Int, par: Float, blur: Float, alpha: Float, front: Boolean): Layer {
        val wide = 44f; val tall = 22f; val px = 18f
        val b = Bitmap.createBitmap((wide * px).toInt(), (tall * px).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(px, px)
        val r = Random(seed.toLong())
        val ink = if (!deep) Color.BLACK else if (front) grey(3) else Color.rgb(0, 30, 40)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
        val s = Paint(p).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        val hill = Path()
        val f = FloatArray(4) { r.nextFloat() * 6.28f }
        fun hy(x: Float): Float { val a = x / wide * 6.2832f
            return tall - 5f + sin(a + f[0]) * 1.4f + sin(a * 2 + f[1]) * 0.9f + sin(a * 5 + f[2]) * 0.5f + if (front) 3f else 0f }
        hill.moveTo(-3f, tall + 3f)
        var x = -3f
        while (x < wide + 3f) { hill.lineTo(x, hy(x)); x += 0.4f }
        hill.lineTo(wide + 3f, tall + 3f); hill.close()
        c.drawPath(hill, p)
        fun branch(x0: Float, y0: Float, ang: Float, len: Float, th: Float, n: Int) {
            val x1 = x0 + cos(ang) * len; val y1 = y0 + sin(ang) * len
            s.strokeWidth = th
            for (o in -1..1) c.drawLine(x0 + o * wide, y0, x1 + o * wide, y1, s)
            if (n > 0) repeat(2 + r.nextInt(2)) { branch(x1, y1, ang + (r.nextFloat() - 0.5f) * 1.5f, len * (0.6f + r.nextFloat() * 0.25f), th * 0.6f, n - 1) }
        }
        repeat(if (front) 3 else 9) {
            val bx = r.nextFloat() * wide
            branch(bx, hy(bx) + 0.5f, -1.57f + (r.nextFloat() - 0.5f) * 0.35f, 2.2f + r.nextFloat() * 3f, 0.25f + r.nextFloat() * 0.35f, if (front) 1 else 4)
        }
        // Weed between the drowned trees.
        if (deep) repeat(if (front) 12 else 34) {
            val bx = r.nextFloat() * wide; val by = hy(bx) + 0.4f; val len = (if (front) 1.5f else 2.5f) + r.nextFloat() * (if (front) 2f else 6f); val ph = r.nextFloat() * 6f
            var s0 = 0f
            while (s0 < len) {
                val s1 = s0 + 0.4f
                val xa = bx + sin(ph + s0 * 0.7f) * 0.35f; val xb = bx + sin(ph + s1 * 0.7f) * 0.35f
                val side = if ((s0 / 0.4f).toInt() % 2 == 0) 1f else -1f
                for (o in -1..1) {
                    s.strokeWidth = 0.13f; c.drawLine(xa + o * wide, by - s0, xb + o * wide, by - s1, s)
                    s.strokeWidth = 0.17f; c.drawLine(xb + o * wide, by - s1, xb + side * 0.55f * (1f - 0.5f * s0 / len) + o * wide, by - s1 - 0.35f, s)
                }
                s0 = s1
            }
        }
        return Layer(b, par, wide, tall, alpha, ink)
    }

    private val back = listOf(layer(3, 0.25f, 0.5f, 0.20f, false), layer(8, 0.45f, 0.28f, 0.34f, false), layer(21, 0.7f, 0.14f, 0.5f, false))
    private val front = layer(5, 1.35f, 0.6f, 0.75f, true)

    private fun drawLayer(c: Canvas, l: Layer, floor: Float, deepen: Float, strength: Float = 1f) {
        tile.alpha = (l.alpha * strength * 255).toInt()
        fill.color = faded(l.ink, l.alpha * strength)
        val off = camX * (1 - l.par)
        val yb = camY + (floor + 2.2f - camY) * (0.45f + 0.55f * l.par) + deepen
        var i = Math.floor(((left - off) / l.wide).toDouble()).toInt()
        while (i * l.wide + off < right) {
            rect.set(i * l.wide + off, yb - l.tall, (i + 1) * l.wide + off, yb)
            c.drawBitmap(l.bmp, null, rect, tile)
            i++
        }
        if (yb < bottom) c.drawRect(left, yb, right, bottom, fill)
    }

    // ---- the chapter's own shapes, built once ----

    private class Chunk(val x0: Float, val x1: Float, val path: Path)
    private class Blade(val x: Float, val y: Float, val len: Float, val phase: Float, val down: Boolean, val thick: Float)

    private var built: Any? = null
    private val chunks = ArrayList<Chunk>()
    private val blades = ArrayList<Blade>()
    private val trees = ArrayList<Chunk>()
    private val masonry = ArrayList<Chunk>()

    private fun build(world: World) {
        val lv = world.level
        built = lv
        chunks.clear(); blades.clear(); trees.clear(); masonry.clear(); plants.clear()
        if (deep) sow(world)
        for (s in lv.masonry) {
            val q = Path(); q.moveTo(s.pts[0], s.pts[1])
            for (i in 1 until s.pts.size / 2) q.lineTo(s.pts[2 * i], s.pts[2 * i + 1])
            q.close(); masonry += Chunk(s.x0, s.x1, q)
        }
        val r = Random(77)
        fun cut(p: Profile, far: Float, down: Boolean) {
            var i = 0
            while (i < p.xs.size - 1) {
                val e = minOf(p.xs.size - 1, i + 14)
                val q = Path()
                q.moveTo(p.xs[i], far)
                for (k in i..e) q.lineTo(p.xs[k], p.ys[k])
                q.lineTo(p.xs[e] + 0.02f, p.ys[e]); q.lineTo(p.xs[e] + 0.02f, far); q.close()
                for (k in i until e) if (abs(p.ys[k + 1] - p.ys[k]) < 0.6f && lv.props.none { it.kind == PropKind.SHOES && abs(it.x + 0.6f - p.xs[k]) < 2.2f } && r.nextFloat() < 0.4f) {
                    val rad = (0.1f + r.nextFloat() * 0.22f) * (if (down) 0.5f else 1f)
                    q.addOval(p.xs[k] - rad * 1.5f, p.ys[k] - rad, p.xs[k] + rad * 1.5f, p.ys[k] + rad, if (down) Path.Direction.CCW else Path.Direction.CW)
                }
                chunks += Chunk(p.xs[i], p.xs[e], q)
                i = e
            }
            var x = p.xs[0]
            while (x < p.xs.last()) {
                val y = p.at(x)
                val flat = abs(p.at(x + 0.2f) - y) < 0.25f
                val clump = sin(x * 0.7f) + sin(x * 0.23f + 2f)
                val indoors = lv.props.any { (it.kind == PropKind.ROOM || it.kind == PropKind.CHURCH || it.kind == PropKind.GALLERY) && x > it.x && x < it.x1 }
                if (flat && clump > -0.4f && !indoors) blades += Blade(x, y, (if (down) 0.25f else 0.2f) + r.nextFloat() * (if (y < 0f) 0.25f else 0.55f + 0.2f * clump),
                    r.nextFloat() * 6f, down, 0.02f + r.nextFloat() * 0.03f)
                x += 0.1f + r.nextFloat() * 0.22f
            }
        }
        cut(lv.ground, lv.ground.ys.max() + 30f, false)
        lv.roofs.forEach { cut(it, -8f, true) }
        for (z in lv.slow) if (z.kind != Tangle.NET) {
            var x = z.x0
            while (x < z.x1) {
                val y = lv.ground.at(x)
                val roof = lv.roofs.firstOrNull { x > it.xs[0] && x < it.xs.last() }?.at(x)
                if (z.kind == Tangle.ROOTS && roof != null) blades += Blade(x, roof - 0.1f, 1.2f + r.nextFloat() * 1.7f, r.nextFloat() * 6f, true, 0.05f + r.nextFloat() * 0.08f)
                else blades += Blade(x, y + 0.1f, 1.4f + r.nextFloat() * 1.9f, r.nextFloat() * 6f, false, 0.05f + r.nextFloat() * 0.08f)
                x += 0.16f + r.nextFloat() * 0.18f
            }
        }
        for (p in lv.props) if (p.kind == PropKind.TREES) {
            var x = p.x
            while (x < p.x1) {
                val q = Path()
                fun limb(x0: Float, y0: Float, ang: Float, len: Float, th: Float, n: Int) {
                    val x1 = x0 + cos(ang) * len; val y1 = y0 + sin(ang) * len
                    val nx = -sin(ang) * th / 2; val ny = cos(ang) * th / 2
                    q.moveTo(x0 - nx, y0 - ny); q.lineTo(x1 - nx * 0.6f, y1 - ny * 0.6f); q.lineTo(x1 + nx * 0.6f, y1 + ny * 0.6f); q.lineTo(x0 + nx, y0 + ny); q.close()
                    if (n > 0) repeat(2 + r.nextInt(2)) { limb(x1, y1, ang + (r.nextFloat() - 0.5f) * 1.5f, len * (0.6f + r.nextFloat() * 0.25f), th * 0.6f, n - 1) }
                }
                limb(x, lv.ground.at(x) + 0.2f, -1.57f + (r.nextFloat() - 0.5f) * 0.3f, 1.5f + r.nextFloat() * 1.3f, 0.2f + r.nextFloat() * 0.2f, 5)
                trees += Chunk(x - 6f, x + 6f, q)
                x += 2.6f + r.nextFloat() * 3f
            }
        }
    }

    // ---- weed and fish, only to look at ----

    /** kind 0: kelp, 1: a fan, 2: eelgrass, 3: bulbs. far: 0 near, 1 lost in the mist. */
    private class Plant(val x: Float, val y: Float, val len: Float, val phase: Float, val kind: Int, val far: Float)
    private val plants = ArrayList<Plant>()

    private fun sow(world: World) {
        if (world.act is DrainAct) return
        val lv = world.level; val r = Random(41)
        var x = lv.ground.xs[0] + 1f
        while (x < lv.ground.xs.last() - 1f) {
            val y = lv.ground.at(x)
            val roof = lv.roofs.filter { x > it.xs[0] && x < it.xs.last() }.maxOfOrNull { it.at(x) } ?: 0f
            val room = y - maxOf(0f, roof, lv.pockets.filter { x > it.x0 - 0.6f && x < it.x1 + 0.6f }.maxOfOrNull { it.level } ?: 0f)
            val indoors = lv.props.any { (it.kind == PropKind.ROOM || it.kind == PropKind.CHURCH || it.kind == PropKind.GALLERY) && x > it.x - 0.5f && x < it.x1 + 0.5f }
            val grove = sin(x * 0.31f + 1f) + sin(x * 0.13f)
            // Never where weed holds the Child back: that must stay easy to tell apart.
            if (room > 1.6f && !indoors && abs(lv.ground.at(x + 0.3f) - y) < 0.4f && !lv.inSlow(x, y - 0.3f) && !lv.inside(x, y - 0.5f) && r.nextFloat() < 0.75f + 0.3f * grove) {
                val q = r.nextFloat(); val kind = if (q < 0.42f) 0 else if (q < 0.65f) 1 else if (q < 0.88f) 2 else 3
                val tall = when (kind) { 0 -> 2f + r.nextFloat() * 4.5f; 1 -> 0.6f + r.nextFloat() * 1f; 2 -> 1f + r.nextFloat() * 1.8f; else -> 0.8f + r.nextFloat() * 1.4f }
                plants += Plant(x, y + 0.15f, minOf(tall, room * 0.75f), r.nextFloat() * 6f, kind, r.nextFloat())
            }
            x += 0.18f + r.nextFloat() * 0.42f
        }
        plants.sortByDescending { it.far }
    }

    private fun weed(c: Canvas) {
        for (p in plants) {
            if (p.x < left - 2f || p.x > right + 2f || p.y < top || p.y - p.len > bottom) continue
            val ink = Color.argb((255 * (0.88f - 0.45f * p.far)).toInt(), (4 + 12 * p.far).toInt(), (40 + 48 * p.far).toInt(), (40 + 40 * p.far).toInt())
            fun bend(s: Float) = sin(t * 0.7f + p.phase + p.x * 0.2f - s * 0.8f) * 0.09f * s + sin(p.phase) * 0.08f * s
            line.color = ink; fill.color = ink; path.rewind()
            when (p.kind) {
                0 -> {
                    var s = 0f; var side = 1f
                    path.moveTo(p.x, p.y)
                    while (s < p.len) { s += 0.34f; path.lineTo(p.x + bend(s), p.y - s) }
                    line.strokeWidth = 0.055f; c.drawPath(path, line); path.rewind()
                    s = 0.3f
                    while (s < p.len) {
                        val x = p.x + bend(s); val y = p.y - s; val l = 0.78f * (1f - 0.5f * s / p.len); val f = sin(t * 1.1f + p.phase + s * 2f) * 0.07f
                        path.moveTo(x, y); path.quadTo(x + side * l * 0.45f, y - 0.34f + f, x + side * l, y - 0.26f + f * 2f); path.quadTo(x + side * l * 0.5f, y - 0.0f + f, x, y)
                        side = -side; s += 0.24f
                    }
                    c.drawPath(path, fill)
                }
                1 -> {
                    for (k in -4..4) {
                        val a = k * 0.24f + sin(t * 0.6f + p.phase) * 0.05f; val l = p.len * (1f - 0.05f * abs(k))
                        path.moveTo(p.x, p.y); path.quadTo(p.x + sin(a) * l * 0.4f, p.y - l * 0.6f, p.x + sin(a) * l, p.y - cos(a) * l)
                    }
                    line.strokeWidth = 0.05f; c.drawPath(path, line)
                }
                2 -> {
                    for (k in 0 until 7) {
                        val l = p.len * (0.6f + 0.4f * hash(k, p.x.toInt())); val x = p.x + (k - 3) * 0.09f; val e = x + bend(l) * 1.6f + (k - 3) * 0.07f
                        path.moveTo(x - 0.035f, p.y); path.quadTo(x - 0.035f, p.y - l * 0.6f, e, p.y - l); path.quadTo(x + 0.035f, p.y - l * 0.6f, x + 0.035f, p.y)
                    }
                    c.drawPath(path, fill)
                }
                else -> {
                    line.strokeWidth = 0.03f
                    for (k in -1..1) {
                        val l = p.len * (1f - 0.22f * abs(k)); val e = p.x + k * 0.3f + bend(l)
                        path.moveTo(p.x, p.y); path.quadTo(p.x + k * 0.1f, p.y - l * 0.6f, e, p.y - l); c.drawCircle(e, p.y - l, 0.09f, fill)
                    }
                    c.drawPath(path, line)
                }
            }
        }
    }

    /** Shoals that cross the water. The near ones make way for the Child. */
    private fun fish(c: Canvas, world: World, near: Boolean) {
        // The lantern has fish of its own, and they mean something.
        if (world.act is LanternAct || world.act is DrainAct) return
        val wide = 72f; val par = if (near) 1f else 0.6f
        for (i in 0 until (if (near) 8 else 10)) {
            val id = i + if (near) 100 else 0
            val dir = if (hash(id, 1) < 0.5f) -1f else 1f
            val v = dir * (0.35f + 0.5f * hash(id, 2))
            var u = (hash(id, 3) * wide + t * v - camX * par) % wide; if (u < 0f) u += wide
            val cx = camX - wide / 2 + u
            val alone = near && i % 4 == 3
            val n = if (alone) 1 else 9 + (hash(id, 4) * 12).toInt()
            if (cx < left - 5f || cx > right + 5f) continue
            // Smoothed over a few metres, so that a step in the lake bed does not throw them.
            var bed = 0f; for (k in -3..3) bed += world.level.ground.at(cx + k * 1.5f).coerceAtMost(26f); bed /= 7f
            if (bed < 1.8f) continue
            val cy = bed * (0.2f + 0.6f * hash(id, 5)) + sin(t * 0.25f + i) * 0.4f
            val size = if (alone) 0.62f else if (near) 0.17f + 0.1f * hash(id, 6) else 0.12f + 0.06f * hash(id, 6)
            path.rewind()
            for (k in 0 until n) {
                var x = cx + (if (alone) 0f else (hash(k, id) - 0.5f) * 4.2f + sin(t * 0.5f + k * 1.3f) * 0.25f)
                var y = cy + (if (alone) 0f else (hash(k, id + 40) - 0.5f) * 1.7f + sin(t * 0.8f + k * 2.1f) * 0.12f)
                if (near) {
                    val dx = x - world.child.x; val dy = y - world.child.y; val d = hypot(dx, dy) + 0.05f
                    val away = 1.5f * exp(-d * d / 3f); x += dx / d * away; y += dy / d * away
                }
                if (y < world.levelAt(x, y) + 0.35f) continue
                val s = size * (0.8f + 0.4f * hash(k, id + 80)); val tail = sin(t * (if (alone) 4f else 9f) + k * 1.9f) * s * 0.22f
                val tilt = sin(t * 0.8f + k * 2.1f + 1.5f) * 0.1f * s
                path.moveTo(x + dir * s, y + tilt)
                path.quadTo(x + dir * s * 0.2f, y - s * 0.52f, x - dir * s * 0.7f, y + tail * 0.4f)
                path.lineTo(x - dir * s * 1.25f, y - s * 0.36f + tail); path.lineTo(x - dir * s * 1.08f, y + tail); path.lineTo(x - dir * s * 1.25f, y + s * 0.36f + tail)
                path.lineTo(x - dir * s * 0.7f, y + tail * 0.4f)
                path.quadTo(x + dir * s * 0.2f, y + s * 0.46f, x + dir * s, y + tilt); path.close()
            }
            // Some turn their bright side to the light.
            fill.color = if (!near) Color.argb(150, 5, 54, 64) else if (i % 2 == 1) Color.argb(150, 128, 206, 184) else Color.argb(215, 3, 34, 42)
            c.drawPath(path, fill)
        }
    }

    /** Clouds of green hanging in the water. */
    private fun mist(c: Canvas) {
        for (i in 0 until 6) {
            val wide = 48f; val par = 0.4f + 0.08f * i
            var u = (hash(i, 11) * wide + t * (0.12f + 0.05f * i) - camX * par) % wide; if (u < 0f) u += wide
            val r = 5f + 4f * hash(i, 12); val x = camX - wide / 2 + u; val y = camY + (hash(i, 13) - 0.4f) * 8f + sin(t * 0.1f + i) * 0.6f
            img.alpha = (34 + 14 * sin(t * 0.17f + i * 2f)).toInt()
            rect.set(x - r * 1.7f, y - r * 0.7f, x + r * 1.7f, y + r * 0.7f)
            c.drawBitmap(cloud, null, rect, img)
        }
    }
    private val cloud: Bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawPaint(Paint().apply {
            shader = RadialGradient(32f, 32f, 32f, intArrayOf(Color.argb(255, 74, 176, 150), Color.argb(120, 74, 176, 150), Color.argb(0, 74, 176, 150)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        })
    }

    // ---- the Child ----

    private class Pose { var netX = 0f; var netY = 0f; var ang = -1.57f; var kick = 0f; val scarfX = FloatArray(8); val scarfY = FloatArray(8); var scarfReady = false
        /** At the surface: floating there, how far lower the body hangs than its middle in the simulation, and how much of the arms is doing the crawl. */
        var afloat = false; var diving = false; var sink = 0f; var sinkV = 0f; var crawl = 0f; var stroke = 0f }
    private val me = Pose()
    private val other = Pose()

    private fun move(pose: Pose, ch: com.zepinto.apneia.sim.Child, alive: Boolean, dt: Float) {
        val speed = hypot(ch.vx, ch.vy)
        val target = when {
            ch.onLand -> -1.57f
            ch.grip -> 1.57f
            // Along the surface: lying in it, the head a little higher than the feet.
            pose.afloat && !pose.diving && alive && abs(ch.vx) > 0.35f && ch.vy > -0.9f -> { val a = -0.24f + sin(pose.stroke) * 0.05f; if (ch.vx > 0f) a else -PI.toFloat() - a }
            pose.afloat && !pose.diving && alive -> -1.57f + ch.facing * 0.16f + sin(t * 1.3f) * 0.04f
            speed > 0.35f && alive -> atan2(ch.vy, ch.vx)
            !alive -> 0.6f
            else -> -1.57f + ch.facing * 0.35f
        }
        var d = target - pose.ang
        while (d > PI) d -= (2 * PI).toFloat()
        while (d < -PI) d += (2 * PI).toFloat()
        pose.ang += d * (1 - exp(-dt * (if (speed > 0.35f || ch.onLand || ch.grip) 6f else 1.8f)))
        pose.kick += dt * (if (!alive) 0.3f else 1.6f + speed * 3.4f)
    }

    /** Rings on the water, and drops thrown into the air. */
    private class Ripple(val x: Float, val level: Float, val size: Float) { var age = 0f }
    private class Drop(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float, val level: Float)
    private val ripples = ArrayList<Ripple>()
    private val drops = ArrayList<Drop>()
    /** The wave a swimmer at the surface makes: its strength, with the sign of the way it goes, where it starts and on which water. */
    private var wake = 0f; private var wakeX = 0f; private var wakeLevel = 0f

    /** How much the rings lift the water at x. Up is negative. */
    private fun swell(x: Float, level: Float): Float {
        var y = 0f
        for (r in ripples) if (r.level == level) {
            val d = abs(x - r.x) - r.age * 1.3f
            if (abs(d) < 1.8f) y -= r.size * minOf(1f, r.age * 5f) * exp(-r.age * 1.8f) * cos(d * 5f) * exp(-d * d * 2.6f)
        }
        // The swimmer's own wave: a hump pushed ahead of the head, a hollow along the body, and a train of waves behind.
        if (abs(wake) > 0.02f && level == wakeLevel) {
            val d = (x - wakeX) * (if (wake > 0f) 1f else -1f); val a = 0.13f * abs(wake)
            if (d > 0f) y -= a * exp(-d * d * 9f) else if (d > -7f) y -= a * cos(d * 3.6f) * exp(d * 0.45f)
        }
        return y
    }

    private fun splash(x: Float, level: Float, size: Float, n: Int) {
        if (ripples.size < 24) ripples += Ripple(x, level, size)
        repeat(n) { if (drops.size < 60) drops += Drop(x + (rnd.nextFloat() - 0.5f) * 0.5f, level - 0.02f, (rnd.nextFloat() - 0.5f) * 1.7f, -(0.6f + rnd.nextFloat() * 20f * size), 0.012f + rnd.nextFloat() * 0.02f, level) }
    }

    /** The Child in the water's skin: hangs from it when still, lies in it when swimming, breaks it and slips under. */
    private fun float(world: World, dt: Float) {
        val ch = world.child; val p = me
        val lv = world.levelAt(ch.x, ch.y); val s = ch.y - lv
        val wet = !ch.onLand && !ch.grip && world.dead < 0f && s > -0.3f
        val was = p.afloat
        p.afloat = wet && s < (if (was) 0.42f else 0.3f)
        p.diving = s > 0.2f && ch.vy > 0.5f
        if (p.afloat && !was) {
            // Coming up fast, head and shoulders break through before the water takes them again.
            if (ch.vy < -0.5f) p.sinkV += ch.vy * 1.1f
            splash(ch.x + ch.vx * 0.05f, lv, 0.025f + 0.02f * minOf(2.2f, abs(ch.vy)), (4 + 6 * minOf(2.2f, abs(ch.vy))).toInt())
        } else if (was && wet && ch.vy > 0.5f) { splash(ch.x, lv, 0.038f, 6); puff(ch.x - ch.facing * 0.1f, ch.y + 0.3f, 9) }

        val up = maxOf(0f, -sin(p.ang))
        val want = when {
            !wet || s > 1.2f || sin(p.ang) > 0.3f -> 0f
            p.afloat -> lv - 0.04f - 0.13f * up + 0.47f * up + (if (lv == 0f) wave(ch.x) else sin(t * 2f) * 0.02f) - ch.y
            // Not breathing yet: then no part of the head is out of the water.
            else -> maxOf(0f, lv + 0.22f + 0.47f * up - ch.y)
        }.coerceIn(-0.1f, 0.65f).coerceAtMost(maxOf(0f, world.level.ground.at(ch.x) - 0.25f - ch.y))
        p.sinkV += ((want - p.sink) * 70f - p.sinkV * 9f) * dt
        p.sink += p.sinkV * dt

        val fast = p.afloat && abs(ch.vx) > 0.5f && abs(ch.vy) < 0.5f && ch.hug == null
        p.crawl += ((if (fast) 1f else 0f) - p.crawl) * (1 - exp(-dt * 6f))
        val push = if (p.afloat) (ch.vx / 2.1f).coerceIn(-1f, 1f) else 0f
        wake += ((if (p.diving) 0f else push) - wake) * (1 - exp(-dt * (if (p.afloat && !p.diving) 2.2f else 6f)))
        if (p.afloat) { wakeLevel = lv; wakeX = ch.x + (if (wake >= 0f) 0.85f else -0.85f) }
        val before = p.stroke
        p.stroke += dt * (1.2f + minOf(2.2f, abs(ch.vx)) * 1.7f)
        if (p.afloat) {
            // Each hand that goes in leaves a ring; treading water leaves small ones.
            if ((before / PI.toFloat()).toInt() != (p.stroke / PI.toFloat()).toInt()) { if (fast) splash(ch.x + ch.facing * 0.6f, lv, 0.028f, 2) else splash(ch.x, lv, 0.016f, 0) }
        }
        if (p.stroke > 62.8318f) p.stroke -= 62.8318f

        ripples.forEach { it.age += dt }; ripples.removeAll { it.age > 2.4f }
        drops.forEach { it.vy += 7f * dt; it.x += it.vx * dt; it.y += it.vy * dt }; drops.removeAll { it.y > it.level + 0.02f }
    }

    private class Mote(var x: Float, var y: Float, val z: Float, val s: Float)
    private val motes = Random(4).let { r -> List(110) { Mote(r.nextFloat() * 30f, r.nextFloat() * 14f, 0.5f + r.nextFloat(), 0.012f + r.nextFloat() * 0.03f) } }
    private class Bead(var x: Float, var y: Float, var r: Float, var life: Float)
    private val beads = ArrayList<Bead>()
    private val rnd = Random(9)

    fun reset(world: World) {
        camX = world.child.x + 2f; camY = world.child.y - 0.6f
        me.scarfReady = false; other.scarfReady = false; beads.clear(); ripples.clear(); drops.clear(); wake = 0f
        me.sink = 0f; me.sinkV = 0f; me.crawl = 0f; me.afloat = !world.child.onLand && world.child.y - world.levelAt(world.child.x, world.child.y) in -0.3f..0.3f
    }

    fun puff(x: Float, y: Float, n: Int) { repeat(n) { beads += Bead(x + (rnd.nextFloat() - 0.5f) * 0.5f, y + (rnd.nextFloat() - 0.5f) * 0.5f, 0.02f + rnd.nextFloat() * 0.05f, 2.5f) } }

    fun update(world: World, dt: Float) {
        t += dt
        val ch = world.child
        val ending = world.ended
        val end = world.level.vista == Vista.END
        val ice = world.level.vista == Vista.ICE || world.level.vista == Vista.HALL || world.level.vista == Vista.DAWN || end
        val wantH = if (ending >= 0f) (if (ice) 13f else 22f) else 9.5f
        viewH += (wantH - viewH) * (1 - exp(-dt * (if (ending >= 0f) 0.35f else 2f)))
        val k = 1 - exp(-dt * 1.9f)
        // Along the light, to see whom it reaches.
        val along = (world.act as? VillageAct)?.let { if (it.ray) ((it.ex - it.rx) * 0.4f).coerceIn(-6f, 6.5f) else 0f } ?: 0f
        camX += (ch.x + ch.facing * 1.1f + ch.vx * 0.7f + along + (if (ending >= 0f && !ice) 7f else 0f) - camX) * k
        shake = maxOf(0f, shake - dt * 1.2f)
        camX += sin(t * 71f) * shake * 0.09f
        camY += sin(t * 83f) * shake * 0.09f
        // Rather water above than black ground below.
        var wantY = ch.y - 0.2f + ch.vy * 0.5f + (if (ending >= 0f) (if (end || world.act is WalkerAct || world.act is DrainAct) -1.6f else if (ice) 3f else 6f) else 0f)
        if (ending < 0f && ch.y > 0f) wantY = minOf(wantY, maxOf(world.level.ground.at(camX), ch.y + 0.4f) + 1.9f - viewH / 2)
        // Room for whoever walks above.
        if (ending < 0f && world.act is IceAct && ch.x > 94f && ch.x < 119f) wantY -= 1.3f
        camY += (wantY - camY) * k

        val speed = hypot(ch.vx, ch.vy)
        move(me, ch, world.dead < 0f, dt); me.netX = ch.x; me.netY = ch.y
        float(world, dt)
        (world.act as? VillageAct)?.let { move(other, it.ghost, true, dt) }
        (world.act as? DrainAct)?.let { move(other, it.sister, true, dt) }
        (world.act as? BellAct)?.let { a ->
            move(other, a.sister, true, dt)
            // The thread of breath from the crack.
            if (ending < 0f && world.dead < 0f && beads.size < 160 && sin(t * 1.1f) > 0.2f && rnd.nextFloat() < dt * 7f) beads += Bead(Bell.BELL_X + 0.5f, Bell.RIM - 3.4f, 0.03f + rnd.nextFloat() * 0.05f, 9f)
        }

        if (beads.size < 160) {
            for (v in world.vessels) if (v.fill < 1f && v.refill == Refill.VENT && rnd.nextFloat() < dt * 14f) beads += Bead(v.x, v.y + 0.1f, 0.03f + rnd.nextFloat() * 0.03f, 0.5f)
            // A full vent leaks a thread of small bubbles, so it can be found.
            for (v in world.vessels) if (v.fill >= 1f && v.refill == Refill.VENT && sin(t * 0.8f + v.x) > 0.1f && rnd.nextFloat() < dt * 4f) beads += Bead(v.x + 0.35f, v.y - 0.2f, 0.02f + rnd.nextFloat() * 0.03f, 3.2f)
            if (world.dead in 0f..1.2f && rnd.nextFloat() < dt * 25f) beads += Bead(ch.x, ch.y, 0.03f + rnd.nextFloat() * 0.06f, 3f)
            if (!ch.onLand && !ch.breathing && speed > 1f && rnd.nextFloat() < dt * 1.5f) beads += Bead(ch.x, ch.y, 0.015f + rnd.nextFloat() * 0.02f, 2f)
            // The line of bubbles far out: somebody is breathing.
            if (ending >= 0f && !ice && rnd.nextFloat() < dt * 5f) beads += Bead(ch.x + 13f + rnd.nextFloat() * 0.3f, 27f, 0.06f + rnd.nextFloat() * 0.1f, 14f)
        }
        var i = 0
        while (i < beads.size) {
            val b = beads[i]
            b.y -= (0.7f + b.r * 9f) * dt; b.x += sin(t * 5f + b.r * 300f) * 0.25f * dt; b.life -= dt
            if (b.life < 0f || b.y < world.levelAt(b.x, b.y)) beads.removeAt(i) else i++
        }
    }

    // ---- frame ----

    fun draw(c: Canvas, world: World, width: Int, height: Int, fade: Float, dim: Float) {
        if (built !== world.level) build(world)
        w = width.toFloat(); h = height.toFloat()
        scale = h / viewH
        left = camX - w / scale / 2; right = camX + w / scale / 2
        top = camY - viewH / 2; bottom = camY + viewH / 2
        c.save()
        c.scale(scale, scale)
        c.translate(-left, -top)
        background(c, world)
        things(c, world)
        for (b in world.bubbles) bubble(c, b, 1f)
        c.save(); c.translate(0f, me.sink)
        if (world.act !is BellAct || world.ended < 2.6f) child(c, world)
        (world.act as? LanternAct)?.let { carried(c, world, it) }
        (world.act as? WalkerAct)?.let { if (world.dead < 0f && world.ended < 5f) lamp(c, world.child.x - world.child.facing * 0.18f, world.child.y + 0.12f, 1f) }
        c.restore()
        terrain(c, world)
        if (world.act is BellAct) lid(c)
        streaks(c, world)
        surface(c, world, true)
        murk(c, world)
        motes(c)
        (world.act as? LanternAct)?.let { night(c, world, it) }
        if (world.child.y > 1f && world.ended < 1f && world.act !is BellAct && world.act !is LanternAct && world.act !is DrainAct) drawLayer(c, front, world.level.ground.at(camX).coerceAtMost(26f), 3.4f, 1f - world.ended.coerceAtLeast(0f))
        c.restore()
        post(c, world, fade, dim)
    }

    private fun background(c: Canvas, world: World) {
        if (top < 0f) {
            c.drawRect(left, top, right, 0.1f, sky)
            fill.color = grey(0, 0.22f)
            path.rewind(); path.moveTo(left, 0.1f)
            var x = left
            while (x < right + 0.6f) { val u = x - camX * 0.85f; path.lineTo(x, -1.3f - sin(u * 0.23f) * 0.6f - sin(u * 0.61f + 1f) * 0.25f); x += 0.6f }
            path.lineTo(right, 0.1f); path.close(); c.drawPath(path, fill)
        }
        if (world.act is IceAct && top < 0f) { fill.color = grey(4, 0.72f); c.drawRect(left, top, right, 0.1f, fill) }
        if (bottom <= 0f) return
        c.drawRect(left, maxOf(0f, top), right, bottom, water)
        // The crests stand above the still water: they are water too.
        if (top < 0.5f && world.act !is IceAct && world.act !is BellAct && world.act !is DrainAct) {
            path.rewind(); path.moveTo(left, 0.02f); var x = left
            while (x < right + 0.2f) { path.lineTo(x, minOf(0.02f, wave(x) + swell(x, 0f))); x += 0.15f }
            path.lineTo(x, 0.02f); path.close(); fill.color = if (deep) Color.argb(180, 34, 92, 90) else grey(95, 0.6f); c.drawPath(path, fill)
        }
        if (world.act is WalkerAct) { fill.color = grey(190, 0.2f); c.drawRect(left, maxOf(0f, top), right, bottom, fill) }
        c.save()
        c.clipRect(left, maxOf(0f, top), right, bottom)
        val floor = world.level.ground.at(camX).coerceAtMost(26f)
        for ((i, l) in back.withIndex()) {
            drawLayer(c, l, floor, 0f, 1f - 0.85f * (world.ended / 4f).coerceIn(0f, 1f))
            if (i == 1) when (world.level.vista) { Vista.DAM -> damFar(c, world); Vista.VILLAGE -> village(c, world); Vista.BELL -> bellFar(c, world); Vista.WALKER -> walkerFar(c, world); else -> {} }
            fill.color = grey(120, 0.05f); c.drawRect(left, maxOf(0f, top), right, bottom, fill)
        }
        if (deep) { fish(c, world, false); mist(c); weed(c) }
        // Light falling from the surface.
        var i = Math.floor((left - 8f) / 4.3).toInt()
        while (i * 4.3f < right + 8f) {
            val s = Random(i * 31L)
            val x = i * 4.3f + s.nextFloat() * 3f + sin(t * 0.23f + i) * 0.5f
            val wd = 0.4f + s.nextFloat() * 1.3f
            shaft.alpha = (150 + 105 * sin(t * 0.5f + i * 1.7f)).toInt().coerceIn(0, 255)
            shaft.alpha = shaft.alpha / 3
            for (k in 0..3) {
                val e = k * 0.13f * wd
                path.rewind(); path.moveTo(x + e, 0f); path.lineTo(x + wd - e, 0f); path.lineTo(x + wd * 2.2f + 3.4f - e * 3.6f, 11f); path.lineTo(x + 3f - wd + e * 3.6f, 11f); path.close()
                c.drawPath(path, shaft)
            }
            i++
        }
        // Under a rock it is night.
        val under = if (world.act is WalkerAct) 0.1f else 0.46f
        for (p in world.level.roofs) {
            val a = p.xs[0]; val b = p.xs.last()
            if (b < left || a > right) continue
            shade.shader = LinearGradient(a, 0f, b, 0f, intArrayOf(grey(6, 0f), grey(6, under), grey(6, under), grey(6, 0f)),
                floatArrayOf(0f, 0.12f, 0.86f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(a, 0f, b, bottom, shade)
        }
        if (deep) fish(c, world, true)
        c.restore()
    }

    private val shade = Paint()

    /** The drowned roofs, seen when the lake bed falls away at the end of the Shore. */
    private fun village(c: Canvas, world: World) {
        val e = world.level.endX
        if (right < e) return
        val off = (camX - e) * 0.25f
        halo(c, e + 24f + off, 23f, 26f, 0.5f)
        for (i in 0 until 9) {
            val s = Random(i * 7L + 2)
            val x = e + 5f + i * 4.6f + off; val y = 21f + s.nextFloat() * 5f; val wd = 2.6f + s.nextFloat() * 1.6f
            fill.color = grey(5, 0.5f + 0.05f * (i % 3))
            path.rewind()
            path.moveTo(x, 40f); path.lineTo(x, y); path.lineTo(x + wd / 2, y - 1.4f); path.lineTo(x + wd, y); path.lineTo(x + wd, 40f); path.close()
            c.drawPath(path, fill)
        }
        val x = e + 21f + off
        fill.color = grey(3, 0.75f)
        path.rewind(); path.moveTo(x, 40f); path.lineTo(x, 15f); path.lineTo(x + 1.2f, 11.5f); path.lineTo(x + 2.4f, 15f); path.lineTo(x + 2.4f, 40f); path.close()
        c.drawPath(path, fill)
    }

    private fun terrain(c: Canvas, world: World) {
        fill.color = black
        if (world.act is IceAct) iceSheet(c, world, world.act as IceAct) else for (k in masonry) if (k.x1 > left - 1f && k.x0 < right + 1f) c.drawPath(k.path, fill)
        for (k in chunks) if (k.x1 > left - 1f && k.x0 < right + 1f) c.drawPath(k.path, fill)
        path.rewind()
        for (b in blades) {
            if (b.x < left - 1f || b.x > right + 1f) continue
            val dir = if (b.down) 1f else -1f
            val sway = sin(t * 0.9f + b.phase + b.x * 0.4f) * 0.16f * b.len
            val push = world.child.let { ch -> val dx = b.x - ch.x; if (abs(dx) < 0.8f && abs(b.y - ch.y) < b.len + 0.5f) dx * 0.5f + ch.vx * 0.1f else 0f }
            val tx = b.x + sway + push; val ty = b.y + dir * b.len
            path.moveTo(b.x - b.thick, b.y - dir * 0.08f)
            path.quadTo(b.x - b.thick + sway * 0.2f, b.y + dir * b.len * 0.55f, tx, ty)
            path.quadTo(b.x + b.thick + sway * 0.2f, b.y + dir * b.len * 0.55f, b.x + b.thick, b.y - dir * 0.08f)
            path.close()
        }
        fill.color = leaf
        c.drawPath(path, fill)
    }

    private fun surface(c: Canvas, world: World, open: Boolean) {
        if (top < 0.5f && bottom > -0.5f && world.act !is IceAct && world.act !is BellAct && world.act !is DrainAct) {
            path.rewind()
            var x = left - 0.3f; var first = true
            while (x < right + 0.3f) {
                val y = wave(x) + swell(x, 0f)
                val hidden = world.level.roofs.any { x > it.xs[0] && x < it.xs.last() } || world.level.ground.at(x) < y - 0.05f ||
                    world.level.masonry.any { it.y0 < -1f && x > it.x0 && x < it.x1 } ||
                    world.level.props.any { it.kind == PropKind.JETTY && x > it.x && x < it.x1 }
                if (hidden) first = true else { if (first) path.moveTo(x, y) else path.lineTo(x, y); first = false }
                x += if ((ripples.isNotEmpty() || abs(wake) > 0.02f) && abs(x - world.child.x) < 8f) 0.1f else 0.3f
            }
            line.color = grey(250, 0.85f); line.strokeWidth = 0.045f
            c.drawPath(path, line)
            line.color = grey(255, 0.16f); line.strokeWidth = 0.28f
            c.drawPath(path, line)
        }
        for (p in world.level.pockets) if (p.x1 > left && p.x0 < right) {
            line.color = grey(245, 0.8f); line.strokeWidth = 0.035f
            if (world.act is DrainAct) {
                // Only where there is water: the ground may stand higher than the surface now.
                var x = maxOf(left, p.x0 + 0.1f); val end = minOf(right, p.x1 - 0.1f, if (p === world.level.pockets[1]) Drain.WALL_X else p.x1)
                while (x < end) { val n = minOf(x + 0.15f, end); if (world.level.ground.at(x) > p.level && !(p === world.level.pockets[0] && x > 21.7f && p.level < 7.1f)) c.drawLine(x, p.level + swell(x, p.level), n, p.level + swell(n, p.level), line); x = n }
            } else {
                val a = p.x0 + 0.25f; val b = p.x1 - 0.25f; path.rewind()
                for (i in 0..40) { val x = a + (b - a) * i / 40f; val y = p.level + sin(t * 2f) * 0.03f * i / 40f + swell(x, p.level); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                c.drawPath(path, line)
            }
        }
        fill.color = grey(240, 0.8f)
        for (d in drops) c.drawCircle(d.x, d.y, d.r, fill)
    }

    private fun wave(x: Float) = sin(x * 1.1f + t * 1.1f) * 0.045f + sin(x * 2.7f - t * 1.7f) * 0.022f

    private fun halo(c: Canvas, x: Float, y: Float, r: Float, a: Float) {
        img.alpha = (a.coerceIn(0f, 1f) * 255).toInt()
        rect.set(x - r, y - r, x + r, y + r)
        c.drawBitmap(glow, null, rect, img)
    }

    fun bubble(c: Canvas, b: Bubble, a: Float) = bubbleAt(c, b.x, b.y, b.radius(), b.x * 3f, a)

    private fun bubbleAt(c: Canvas, x: Float, y: Float, r: Float, seed: Float, a: Float) {
        halo(c, x, y, r * 2.8f + 0.2f, 0.42f * a)
        val q = sin(t * 5.3f + seed) * 0.05f
        rect.set(x - r * (1.05f + q), y - r * (0.95f - q), x + r * (1.05f + q), y + r * (0.95f - q))
        fill.color = grey(225, 0.24f * a); c.drawOval(rect, fill)
        line.color = grey(252, 0.95f * a); line.strokeWidth = 0.02f + r * 0.05f; c.drawOval(rect, line)
        rect.inset(r * 0.24f, r * 0.24f)
        line.strokeWidth = 0.02f + r * 0.1f; c.drawArc(rect, 195f, 62f, false, line)
        fill.color = grey(255, 0.8f * a); c.drawCircle(x + r * 0.38f, y + r * 0.42f, r * 0.08f, fill)
    }

    private fun things(c: Canvas, world: World) {
        val lv = world.level
        (world.act as? DrainAct)?.let { dry(c, world, it) }
        fill.color = black
        for (k in trees) if (k.x1 > left && k.x0 < right) c.drawPath(k.path, fill)
        for (p in lv.props) {
            if (p.x1 < left - 4f || p.x > right + 4f) continue
            when (p.kind) {
                PropKind.JETTY -> jetty(c, world, p.x, p.y, p.x1, p.y1)
                PropKind.SHOES -> {
                    shoe(c, p.x, lv.ground.at(p.x), 1f, true); shoe(c, p.x + 0.34f, lv.ground.at(p.x + 0.34f), 1f, true)
                    shoe(c, p.x + 1f, lv.ground.at(p.x + 1f), 0.72f, false); shoe(c, p.x + 1.25f, lv.ground.at(p.x + 1.25f), 0.72f, false)
                }
                PropKind.GATE -> {
                    line.color = black; line.strokeWidth = 0.09f
                    for (i in -2..2) c.drawLine(p.x + i * 0.2f, p.y - 0.6f, p.x + i * 0.2f, p.y1 - abs(i) * 0.05f, line)
                    line.strokeWidth = 0.13f
                    c.drawLine(p.x - 0.5f, p.y1 - 0.35f, p.x + 0.5f, p.y1 - 0.35f, line); c.drawLine(p.x - 0.5f, p.y + 0.6f, p.x + 0.5f, p.y + 0.6f, line)
                }
                PropKind.BOAT -> {
                    halo(c, p.x, p.y + 0.2f, 2.6f, 0.4f)
                    fill.color = grey(215, 0.55f); c.drawRect(p.x - 1.75f, p.y - 0.45f, p.x + 1.75f, p.y + 0.5f, fill)
                    solid(c, com.zepinto.apneia.sim.Shore.boat)
                    line.color = black; line.strokeWidth = 0.2f
                    c.drawLine(p.x - 2.7f, p.y + 5f, p.x - 1.9f, p.y - 4f, line); c.drawLine(p.x + 2.6f, p.y + 5f, p.x + 1.9f, p.y - 4f, line)
                }
                PropKind.TREES -> {}
                PropKind.ROOM -> room(c, p.x, p.y, p.x1, p.y1)
                PropKind.CHAIR -> chair(c, p.x, p.y)
                PropKind.CHURCH -> church(c, p.x, p.y, p.x1, p.y1)
                PropKind.GALLERY -> gallery(c, p.x, p.y, p.x1, p.y1)
                PropKind.WALLS -> terraces(c, world, p.x, p.x1)
            }
        }
        for (z in lv.slow) if (z.kind == Tangle.NET && z.x1 > left && z.x0 < right) net(c, z.x0, z.x1, lv.ground.at((z.x0 + z.x1) / 2))
        for (x in lv.piles) {
            fill.color = black
            val y = lv.ground.at(x)
            for (i in 0 until 7) c.drawOval(x - 0.85f + (i % 4) * 0.42f + (i / 4) * 0.2f, y - 0.3f - (i / 4) * 0.27f, x - 0.35f + (i % 4) * 0.42f + (i / 4) * 0.2f, y + 0.1f - (i / 4) * 0.27f, fill)
            line.color = grey(190, 0.35f); line.strokeWidth = 0.025f
            for (i in 4 until 7) c.drawArc(x - 0.85f + (i % 4) * 0.42f + 0.2f, y - 0.57f, x - 0.35f + (i % 4) * 0.42f + 0.2f, y - 0.17f, 205f, 100f, false, line)
        }
        fill.color = black
        for (s in world.stones) c.drawOval(s.x - 0.26f, s.y - 0.19f, s.x + 0.26f, s.y + 0.2f, fill)
        for (v in world.vessels) if (v.x > left - 3f && v.x < right + 3f) {
            val y = lv.ground.at(v.x)
            if (v.fill > 0f) {
                halo(c, v.x, y - 0.3f, 1.4f * v.fill + 0.2f, 0.5f * v.fill)
                fill.color = grey(240, 0.85f); c.drawRect(v.x - 0.36f, y - 0.06f - 0.12f * v.fill, v.x + 0.36f, y - 0.02f, fill)
            }
            val tip = if (v.fill < 0.12f) (0.12f - v.fill) * 280f else 0f
            c.save(); c.rotate(-tip, v.x - 0.4f, y)
            path.rewind(); path.moveTo(v.x - 0.44f, y - 0.1f); path.lineTo(v.x - 0.32f, y - 0.78f); path.lineTo(v.x + 0.32f, y - 0.78f); path.lineTo(v.x + 0.44f, y - 0.1f); path.close()
            fill.color = black; c.drawPath(path, fill)
            line.color = black; line.strokeWidth = 0.04f; c.drawArc(v.x - 0.4f, y - 0.35f, v.x + 0.4f, y + 0.2f, 0f, 60f, false, line)
            c.restore()
            if (v.refill == Refill.SPIDER) spider(c, world, v.x, y, v.fill)
        }
        (world.act as? VillageAct)?.let { village3(c, world, it) }
        (world.act as? BellAct)?.let { bell(c, world, it) }
        (world.act as? IceAct)?.let { underIce(c, it) }
        (world.act as? DamAct)?.let { dam(c, world, it); iceLid(c, world, it) }
        (world.act as? OrchardAct)?.let { orchard(c, world, it) }
        (world.act as? LanternAct)?.let { mine(c, world, it) }
        (world.act as? WalkerAct)?.let { gorge(c, world, it) }
        for ((i, p) in lv.lost.withIndex()) if (!world.lostTaken[i]) {
            val y = p[1] + sin(t * 1.3f) * 0.08f
            halo(c, p[0], y, 1.1f + sin(t * 2f) * 0.15f, 0.8f)
            bubbleAt(c, p[0], y, 0.13f, i.toFloat(), 1f)
            fill.color = grey(255); c.drawCircle(p[0], y, 0.045f, fill)
        }
        for (b in beads) {
            fill.color = grey(235, 0.35f * minOf(1f, b.life)); c.drawCircle(b.x, b.y, b.r, fill)
            line.color = grey(250, 0.7f * minOf(1f, b.life)); line.strokeWidth = 0.012f; c.drawCircle(b.x, b.y, b.r, line)
        }
    }

    private fun solid(c: Canvas, p: FloatArray) {
        path.rewind(); path.moveTo(p[0], p[1])
        for (i in 1 until p.size / 2) path.lineTo(p[2 * i], p[2 * i + 1])
        path.close(); fill.color = black; c.drawPath(path, fill)
    }

    private fun shoe(c: Canvas, x: Float, y: Float, s: Float, frost: Boolean) {
        path.rewind(); path.moveTo(x, y + 0.03f); path.lineTo(x, y - 0.24f * s); path.lineTo(x + 0.13f * s, y - 0.24f * s)
        path.quadTo(x + 0.16f * s, y - 0.1f * s, x + 0.31f * s, y - 0.09f * s); path.lineTo(x + 0.31f * s, y + 0.03f); path.close()
        fill.color = if (frost) grey(205) else black
        c.drawPath(path, fill)
    }

    /** The water spider: down with a bead of air, up again without it. */
    private fun spider(c: Canvas, world: World, vx: Float, y: Float, fillLevel: Float) {
        val x = vx + 1.5f
        val roof = world.level.roofs.firstOrNull { x > it.xs[0] && x < it.xs.last() }?.at(x) ?: 0f
        val web = y - 0.75f
        line.color = grey(225, 0.55f); line.strokeWidth = 0.012f
        c.drawLine(x, roof, x, web, line)
        for (i in -2..2) c.drawLine(x, web - 0.2f, x + i * 0.3f, y, line)
        val speed = if (fillLevel < 1f) 1.5f else 0.7f
        val ph = (t * speed * 0.35f) % 1f
        val going = ph < 0.5f
        val f = if (going) ph * 2 else 2 - ph * 2
        val sy = roof + 0.25f + (web - 0.25f - roof - 0.25f) * f
        halo(c, x, web, 0.8f, 0.5f); bubbleAt(c, x, web, 0.17f + 0.03f * sin(t), 2f, 0.9f)
        if (going) bubbleAt(c, x, sy + 0.1f, 0.075f, 5f, 1f)
        fill.color = black; c.drawOval(x - 0.07f, sy - 0.1f, x + 0.07f, sy + 0.06f, fill)
        line.color = black; line.strokeWidth = 0.02f
        for (i in 0 until 4) for (sd in intArrayOf(-1, 1)) {
            val a = -0.9f + i * 0.55f + sin(t * 9f + i) * 0.16f
            val kx = x + sd * cos(a) * 0.15f; val ky = sy + sin(a) * 0.15f
            c.drawLine(x, sy, kx, ky, line); c.drawLine(kx, ky, kx + sd * 0.05f, ky + 0.11f, line)
        }
    }

    private fun jetty(c: Canvas, world: World, x0: Float, y0: Float, x1: Float, y1: Float) {
        fill.color = black; line.color = black
        c.drawRect(x0, y0 + 0.25f, x1, y1 - 0.15f, fill)
        var x = x0; var i = 0
        while (x < x1) {
            if (x > left - 6f && x < right + 2f) {
                val s = Random(i.toLong())
                c.drawRect(x, y0 + s.nextFloat() * 0.12f, x + 0.55f, y0 + 0.4f, fill)
                c.drawRect(x, y1 - 0.3f, x + 0.4f, y1 + s.nextFloat() * 0.14f - 0.05f, fill)
                if (i % 7 == 0) {
                    line.strokeWidth = 0.3f; val lean = (s.nextFloat() - 0.5f) * 0.7f
                    c.drawLine(x + 0.3f, y0 - 0.7f, x + 0.3f + lean, world.level.ground.at(x) + 0.3f, line)
                    line.strokeWidth = 0.1f; c.drawLine(x + 0.3f, y1, x + 4.2f, y1 + 2.4f, line)
                }
            }
            x += 0.6f; i++
        }
    }

    private fun net(c: Canvas, x0: Float, x1: Float, floor: Float) {
        line.color = grey(8, 0.8f); line.strokeWidth = 0.028f
        path.rewind()
        val n = ((x1 - x0) / 0.42f).toInt()
        val rows = ((floor - 0.6f) / 0.45f).toInt()
        fun px(i: Int, j: Int) = x0 + i * 0.42f + sin(j * 0.6f + t * 0.8f + i * 0.2f) * 0.05f * j + (if (j % 2 == 0) 0.21f else 0f)
        fun py(i: Int, j: Int) = 0.7f + j * 0.45f + sin(i * 0.9f) * 0.14f
        for (j in 0 until rows) for (i in 0 until n) {
            path.moveTo(px(i, j), py(i, j)); path.lineTo(px(i + (if (j % 2 == 0) 1 else 0), j + 1), py(i, j + 1))
            path.moveTo(px(i, j), py(i, j)); path.lineTo(px(i + (if (j % 2 == 0) 0 else -1), j + 1), py(i, j + 1))
        }
        c.drawPath(path, line)
        // The mesh drags at whoever swims through it.
        if (me.netX > x0 && me.netX < x1 && me.netY > 0.5f) { line.strokeWidth = 0.04f; for (k in 0..5) { val g = k * 1.05f + 0.4f; c.drawLine(me.netX + cos(g) * 0.25f, me.netY + sin(g) * 0.25f, me.netX - 0.5f + cos(g) * 1f, me.netY + sin(g) * 1.1f, line) } }
    }

    private fun motes(c: Canvas) {
        fill.color = grey(235, 0.32f)
        for (m in motes) {
            var x = (m.x + t * 0.08f - camX * m.z) % 30f; if (x < 0) x += 30f
            var y = (m.y + sin(t * 0.3f + m.x) * 0.3f - camY * m.z) % 14f; if (y < 0) y += 14f
            val wx = camX - 15f + x; val wy = camY - 7f + y
            if (wy > 0.1f) c.drawCircle(wx, wy, m.s * m.z, fill)
        }
    }

    private fun child(c: Canvas, world: World) {
        val alive = world.dead < 0f
        val light = if (alive) 0.35f + 0.65f * (world.child.lungs / World.LUNGS) else (1f - world.dead * 2f).coerceIn(0f, 1f) * 0.35f
        figure(c, world.child, me, light, black, false)
    }

    /** A child, swimming or walking. long: the Sister's hair. */
    private fun figure(c: Canvas, ch: com.zepinto.apneia.sim.Child, pose: Pose, light: Float, ink: Int, long: Boolean) {
        val ang = pose.ang; val kick = pose.kick; val scarfX = pose.scarfX; val scarfY = pose.scarfY
        val walk = ch.onLand || ch.grip
        val dx = cos(ang); val dy = sin(ang)
        val side = if (abs(dx) > 0.12f) (if (dx > 0) 1f else -1f) else if (ch.grip) -ch.facing else ch.facing
        // Belly direction, always the lower side when swimming, the front when upright.
        val bx = -dy * side; val by = dx * side
        val ox = ch.x; val oy = ch.y + if (ch.grip) 0.24f else if (walk) -0.28f else 0f
        fun X(f: Float, s: Float) = ox + dx * f + bx * s
        fun Y(f: Float, s: Float) = oy + dy * f + by * s
        ch.hug?.let { halo(c, it.x, it.y, 3.4f, 0.4f); bubble(c, it, 1f) }
        halo(c, X(0.45f, 0.08f), Y(0.45f, 0.08f), 1.7f, 0.34f * light)

        line.color = ink
        // Scarf
        val nx = X(0.27f, -0.04f); val ny = Y(0.27f, -0.04f)
        if (!pose.scarfReady) { for (i in scarfX.indices) { scarfX[i] = nx; scarfY[i] = ny + i * 0.1f }; pose.scarfReady = true }
        scarfX[0] = nx; scarfY[0] = ny
        for (i in 1 until scarfX.size) {
            scarfX[i] += sin(t * 2.4f + i * 0.8f) * 0.0025f - ch.facing * 0.0015f; scarfY[i] += if (walk) 0.03f else 0.002f
            val ex = scarfX[i] - scarfX[i - 1]; val ey = scarfY[i] - scarfY[i - 1]; val e = hypot(ex, ey)
            if (e > 0.1f) { scarfX[i] = scarfX[i - 1] + ex / e * 0.1f; scarfY[i] = scarfY[i - 1] + ey / e * 0.1f }
        }
        path.rewind(); path.moveTo(scarfX[0], scarfY[0])
        for (i in 1 until scarfX.size) path.lineTo(scarfX[i], scarfY[i])
        line.strokeWidth = 0.075f; c.drawPath(path, line)

        // Legs
        for (leg in 0..1) {
            val p = kick * (if (walk) 1.5f else 1.9f) + leg * PI.toFloat()
            val moving = hypot(ch.vx, ch.vy)
            val amp = if (walk) minOf(0.5f, moving * 0.4f) else 0.3f - 0.12f * pose.crawl
            val a = sin(p) * amp + if (walk) 0f else 0.1f
            val kneeF = -0.2f - cos(a) * 0.25f; val kneeS = sin(a) * 0.25f
            val b = a - (0.25f + 0.35f * maxOf(0f, sin(p - 1.1f))) * (if (walk) minOf(1f, moving) else 1f)
            val footF = kneeF - cos(b) * 0.25f; val footS = kneeS + sin(b) * 0.25f
            line.strokeWidth = 0.115f; c.drawLine(X(-0.17f, 0f), Y(-0.17f, 0f), X(kneeF, kneeS), Y(kneeF, kneeS), line)
            line.strokeWidth = 0.085f; c.drawLine(X(kneeF, kneeS), Y(kneeF, kneeS), X(footF, footS), Y(footF, footS), line)
            val tf = if (walk) 0.02f else -0.13f; val ts = if (walk) 0.11f else -0.03f
            line.strokeWidth = 0.07f; c.drawLine(X(footF, footS), Y(footF, footS), X(footF + tf, footS + ts), Y(footF + tf, footS + ts), line)
        }
        // Coat
        path.rewind()
        path.moveTo(X(0.3f, -0.07f), Y(0.3f, -0.07f)); path.lineTo(X(0.3f, 0.08f), Y(0.3f, 0.08f))
        path.quadTo(X(0.05f, 0.16f), Y(0.05f, 0.16f), X(-0.27f, 0.17f + sin(kick) * 0.02f), Y(-0.27f, 0.17f))
        path.lineTo(X(-0.24f, -0.15f), Y(-0.24f, -0.15f)); path.quadTo(X(0.05f, -0.14f), Y(0.05f, -0.14f), X(0.3f, -0.07f), Y(0.3f, -0.07f))
        path.close(); fill.color = ink; c.drawPath(path, fill)
        // Arms
        val hug = ch.hug
        for (arm in 0..1) {
            line.strokeWidth = 0.085f
            val sx = X(0.22f, 0.02f); val sy = Y(0.22f, 0.02f)
            if (hug != null) {
                val r = hug.radius(); val a = atan2(sy - hug.y, sx - hug.x) + (if (arm == 0) 0.9f else -0.9f)
                val hx = hug.x + cos(a) * r; val hy = hug.y + sin(a) * r
                val ex = (sx + hx) / 2 + bx * 0.08f; val ey = (sy + hy) / 2 + by * 0.08f + 0.05f
                c.drawLine(sx, sy, ex, ey, line); line.strokeWidth = 0.07f; c.drawLine(ex, ey, hx, hy, line)
            } else {
                val moving = hypot(ch.vx, ch.vy)
                val a = if (walk) PI.toFloat() + sin(kick * 1.5f + arm * PI.toFloat()) * minOf(0.5f, moving * 0.3f)
                    else 1.5f + cos(kick * 0.75f + arm * 0.5f) * (if (moving > 0.4f) 1.15f else 0.4f)
                val ef = 0.22f + cos(a) * 0.2f; val es = 0.02f + sin(a) * 0.2f
                val b = a - (if (walk) 0.25f else 0.5f)
                // The crawl: forward, down through the water, and back over it with a high elbow.
                val q = pose.stroke + arm * PI.toFloat(); val over = maxOf(0f, -sin(q)); val g = q + 0.95f * over - 0.25f * maxOf(0f, sin(q)); val k = if (walk) 0f else pose.crawl
                fun mix(u: Float, v: Float) = u + (v - u) * k
                val af = mix(ef, 0.22f + cos(q) * 0.21f); val asd = mix(es, 0.02f + sin(q) * 0.21f)
                val hf = mix(ef + cos(b) * 0.2f, 0.22f + cos(q) * 0.21f + cos(g) * 0.22f); val hs = mix(es + sin(b) * 0.2f, 0.02f + sin(q) * 0.21f + sin(g) * 0.22f)
                c.drawLine(sx, sy, X(af, asd), Y(af, asd), line)
                line.strokeWidth = 0.07f
                c.drawLine(X(af, asd), Y(af, asd), X(hf, hs), Y(hf, hs), line)
            }
        }
        if (ch.stone) { fill.color = ink; c.drawCircle(X(-0.12f, 0.17f), Y(-0.12f, 0.17f), 0.11f, fill) }
        // Head, hair, mask. In water the face looks where the Child is going.
        val hx = X(0.45f, 0.03f); val hy = Y(0.45f, 0.03f)
        fill.color = ink; c.drawCircle(hx, hy, 0.185f, fill)
        line.strokeWidth = 0.05f
        if (long) for (i in 0..4) {
            val s = sin(t * 1.4f + i * 0.7f) * 0.09f
            path.rewind(); path.moveTo(hx - bx * 0.1f, hy - by * 0.1f)
            path.quadTo(hx - bx * 0.32f - dx * (0.1f + i * 0.05f), hy - by * 0.32f - dy * (0.1f + i * 0.05f), hx - bx * (0.2f + s + i * 0.03f) - dx * (0.4f + i * 0.07f), hy - by * (0.2f + s + i * 0.03f) - dy * (0.4f + i * 0.07f))
            c.drawPath(path, line)
        } else for (i in 0..3) { val a = i * 0.16f - 0.24f; val s = sin(t * 2f + i) * 0.03f
            c.drawLine(hx - bx * 0.1f, hy - by * 0.1f, hx + dx * a - bx * (0.24f + s), hy + dy * a - by * (0.24f + s), line) }
        val mf = if (walk || abs(dy) > 0.9f) 0.02f else 0.09f; val ms = 0.1f
        val mx = hx + dx * mf + bx * ms; val my = hy + dy * mf + by * ms
        halo(c, mx, my, 0.5f, 0.75f * light)
        c.save(); c.rotate(Math.toDegrees(atan2(dy, dx).toDouble()).toFloat(), mx, my)
        fill.color = grey((70 + 185 * light).toInt().coerceAtMost(255)); c.drawOval(mx - 0.115f, my - 0.088f, mx + 0.115f, my + 0.088f, fill)
        c.restore()
        // The bubble's near skin, over the arms.
        hug?.let {
            val r = it.radius()
            rect.set(it.x - r * 0.76f, it.y - r * 0.76f, it.x + r * 0.76f, it.y + r * 0.76f)
            line.color = grey(255, 0.7f); line.strokeWidth = 0.02f + r * 0.08f; c.drawArc(rect, 195f, 62f, false, line)
        }
    }

    // ---- moving and cloudy water ----

    private fun hash(i: Int, k: Int): Float { val v = sin(i * 12.9898f + k * 78.233f) * 43758.547f; return v - Math.floor(v.toDouble()).toFloat() }

    private fun streaks(c: Canvas, world: World) {
        for ((q, k) in world.level.currents.withIndex()) {
            if (k.id >= Dam.HIDDEN || !world.act.currentOn(k.id) || k.x1 < left || k.x0 > right) continue
            val wide = k.x1 - k.x0; val tall = k.y1 - k.y0
            val n = (wide * tall * 0.3f).toInt()
            for (i in 0 until n) {
                var fx = hash(i, q) + t * k.vx / wide; fx -= Math.floor(fx.toDouble()).toFloat()
                var fy = hash(i, q + 50) + t * k.vy / tall; fy -= Math.floor(fy.toDouble()).toFloat()
                val x = k.x0 + fx * wide; val y = k.y0 + fy * tall
                if (x < left - 1f || x > right + 1f || y < 0.15f) continue
                if (world.act.sheltered(x, y)) continue
                val s = k.strength(x, y) * minOf(1f, hypot(k.vx, k.vy) * 0.6f)
                line.color = grey(235, 0.3f * s * (0.4f + 0.6f * hash(i, q + 99))); line.strokeWidth = 0.022f
                c.drawLine(x, y, x - k.vx * 0.3f, y - k.vy * 0.3f + sin(t + i) * 0.04f, line)
            }
        }
    }

    private val fog = Paint()
    private val fogShader = RadialGradient(0f, 0f, 1f, intArrayOf(grey(56, 0f), grey(56, 0.45f), grey(56, 0.9f), grey(56, 1f)),
        floatArrayOf(0.1f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP)
    private val fogMatrix = Matrix()

    /** In cloudy water only what is near the mask, or lit by a bubble, can be seen. */
    private fun murk(c: Canvas, world: World) {
        val m = world.murk(world.child.x) * (1f - world.ended.coerceIn(0f, 1f))
        if (m < 0.02f) return
        val r = 7f - 1.8f * m + (world.child.hug?.radius() ?: 0f) * 2.5f
        fogMatrix.setScale(r, r); fogMatrix.postTranslate(world.child.x, world.child.y)
        fogShader.setLocalMatrix(fogMatrix); fog.shader = fogShader; fog.alpha = (255 * m).toInt()
        c.drawRect(left, maxOf(top, 0f), right, bottom, fog)
    }

    // ---- the Village ----

    /** The dim back wall of a room, with pale windows. */
    private fun room(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float) {
        fill.color = grey(16, 0.62f)
        c.drawRect(x0, y0, x1, y1, fill)
        var x = x0 + 2.6f; var i = 0
        while (x < x1 - 2.4f) {
            if (hash(i, x0.toInt()) > 0.3f && x0 != Village.DOOR_X && x > left - 2f && x < right + 2f) {
                val wy = (y0 + y1) / 2 - 0.5f + (x - x0) / (x1 - x0) * (if (x1 - x0 > 32f) 1.2f else 0f)
                fill.color = grey(165, 0.34f); c.drawRect(x, wy - 0.75f, x + 1.25f, wy + 0.8f, fill)
                line.color = grey(10, 0.85f); line.strokeWidth = 0.07f
                c.drawLine(x + 0.62f, wy - 0.75f, x + 0.62f, wy + 0.8f, line); c.drawLine(x, wy, x + 1.25f, wy, line); c.drawRect(x, wy - 0.75f, x + 1.25f, wy + 0.8f, line)
            }
            x += 4.3f; i++
        }
    }

    /** Stone walls and tall windows, with what is left of the light. */
    private fun church(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float) {
        fill.color = grey(72, 0.8f); c.drawRect(x0, y0, x1, y1, fill)
        val deep = y1 - y0 > 25f
        for (row in 0 until (if (deep) 5 else 1)) {
            val y = if (deep) y0 + 5f + row * 9f else (y0 + y1) / 2 - 0.6f
            var x = x0 + 4.5f
            while (x < x1 - 1.5f) {
                if (x > left - 6f && x < right + 6f && y > top - 6f && y < bottom + 6f) {
                    halo(c, x, y, 5.5f, 0.5f)
                    fill.color = grey(205, 0.45f); c.drawRect(x - 0.55f, y - 1.2f, x + 0.55f, y + 1.7f, fill); c.drawArc(x - 0.55f, y - 1.9f, x + 0.55f, y - 0.5f, 180f, 180f, true, fill)
                    line.color = grey(8, 0.8f); line.strokeWidth = 0.07f; c.drawLine(x, y - 1.9f, x, y + 1.7f, line); c.drawLine(x - 0.55f, y - 0.2f, x + 0.55f, y - 0.2f, line)
                }
                x += 7f
            }
        }
    }

    /** Bare concrete, joints and a few dead lamps. */
    private fun gallery(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float) {
        fill.color = grey(44, 0.7f); c.drawRect(x0, y0, x1, y1, fill)
        var q = x0 + 5f
        while (q < x1) { if (q > left - 5f && q < right + 5f) halo(c, q, y0 + 3.4f, 4.6f, 0.34f); q += 9f }
        line.color = grey(6, 0.5f); line.strokeWidth = 0.05f
        var x = x0 + 2f
        while (x < x1) { if (x > left && x < right) c.drawLine(x, y0, x, y1, line); x += 4f }
        var y = y0 + 1.6f
        while (y < y1) { c.drawLine(maxOf(x0, left), y, minOf(x1, right), y, line); y += 2.4f }
    }

    private fun chair(c: Canvas, x: Float, y: Float) {
        c.save(); c.translate(x, y + sin(t * 0.6f + x) * 0.12f); c.rotate(sin(t * 0.3f + x * 2f) * 18f + x * 40f)
        line.color = black; line.strokeWidth = 0.07f
        c.drawLine(-0.25f, -0.55f, -0.25f, 0.42f, line); c.drawLine(0.22f, 0f, 0.22f, 0.42f, line); c.drawLine(-0.25f, 0f, 0.25f, 0f, line); c.drawLine(-0.25f, -0.45f, -0.05f, -0.45f, line); c.drawLine(-0.25f, -0.25f, -0.05f, -0.25f, line)
        c.restore()
    }

    private fun village3(c: Canvas, world: World, a: VillageAct) {
        // The wardrobe, and the air under it.
        if (left < 38f && right > 30f) {
            val up = a.rise * 2.65f; val x0 = Village.WARDROBE_X0; val x1 = Village.WARDROBE_X1; val y0 = 9.95f + 0.7f - up; val y1 = 12.75f - up
            val f = a.air / Village.WARDROBE_AIR
            if (f > 0f) { halo(c, (x0 + x1) / 2, y1, 1.9f, 0.45f * f); fill.color = grey(230, 0.75f); c.drawRect(x0 + 0.12f, y1 - 0.1f, x1 - 0.12f, y1 + 0.02f + 0.26f * f, fill) }
            fill.color = black; c.drawRect(x0, y0, x1, y1, fill); c.drawRect(x0 - 0.1f, y0 - 0.02f, x1 + 0.1f, y0 + 0.14f, fill)
            line.color = grey(70, 0.8f); line.strokeWidth = 0.03f
            c.drawLine((x0 + x1) / 2, y0 + 0.25f, (x0 + x1) / 2, y1 - 0.12f, line); c.drawRect(x0 + 0.2f, y0 + 0.3f, (x0 + x1) / 2 - 0.14f, y1 - 0.2f, line); c.drawRect((x0 + x1) / 2 + 0.14f, y0 + 0.3f, x1 - 0.2f, y1 - 0.2f, line)
            if (a.rise < 0.5f) { fill.color = black; c.drawRect(x0 + 0.15f, 12.75f, x0 + 0.35f, 14.1f, fill); c.drawRect(x1 - 0.35f, 12.75f, x1 - 0.15f, 14.1f, fill) }
        }
        // The edge of the sill under the wardrobe door catches the light.
        if (left < 37f && right > 35f) { line.color = grey(165, 0.75f); line.strokeWidth = 0.05f; c.drawLine(35.8f, 12.5f, 36.4f, 12.5f, line); c.drawLine(35.8f, 12.5f, 35.8f, 14f, line); c.drawLine(35.8f, 10.1f, 36.4f, 10.1f, line) }
        // Moonlight through the broken roof.
        val bx = Village.BEAM_X
        if (left < bx + 2f && right > bx - 2f) {
            val roof = Village.roofAt(bx)
            for (k in 0..2) { fill.color = grey(255, 0.11f); val e = k * 0.14f; c.drawRect(bx - 0.62f + e, roof - 0.4f, bx + 0.62f - e, 14f, fill) }
        }
        if (a.ray) {
            for (k in 0..2) { line.color = grey(255, 0.16f + 0.14f * k); line.strokeWidth = 0.5f - k * 0.2f; c.drawLine(a.rx, a.ry, a.ex, a.ey, line) }
            halo(c, a.ex, a.ey, 1.1f, 0.6f)
        }
        for ((n, e) in a.eels.withIndex()) if (e.x > left - 2f && e.x < right + 2f) {
            val g = world.level.ground.at(e.x)
            for (i in 0 until 7) {
                val down = i % 2 == 0
                val x = e.x - 0.75f + i * 0.25f; val len = (3.4f - (i % 3) * 0.4f) * e.out + 0.12f
                val y = if (down) g - 3.75f else g + 0.1f; val dir = if (down) 1f else -1f
                line.color = black; line.strokeWidth = 0.17f
                path.rewind(); path.moveTo(x, y)
                for (s in 1..8) { val q = s / 8f; path.lineTo(x + sin(t * 2.2f + s * 0.9f + i * 1.7f + n) * 0.22f * q * (0.4f + e.out), y + dir * len * q) }
                c.drawPath(path, line)
                if (e.out > 0.3f) { val hx = x + sin(t * 2.2f + 7.2f + i * 1.7f + n) * 0.22f * (0.4f + e.out); fill.color = grey(235, 0.8f * e.out); c.drawCircle(hx + 0.06f, y + dir * len, 0.042f, fill); c.drawCircle(hx - 0.06f, y + dir * len, 0.042f, fill) }
            }
        }
        // The harmonium and the slate with its tune.
        if (left < 105f && right > 80f) {
            for (i in 0 until 5) {
                val x = Village.pipeX[i]; val len = 2.3f - Village.pipeNote[i] * 0.42f; val m = Village.PIPE_MOUTH
                val lit = (1f - a.rang[i] / 1.4f).coerceIn(0f, 1f)
                if (lit > 0f) halo(c, x, m - 0.1f, 1.7f, lit * 0.8f)
                fill.color = black; c.drawRect(x - 0.27f, m - len, x + 0.27f, m - 0.2f, fill)
                path.rewind(); path.moveTo(x - 0.27f, m - 0.25f); path.lineTo(x - 0.5f, m + 0.05f); path.lineTo(x + 0.5f, m + 0.05f); path.lineTo(x + 0.27f, m - 0.25f); path.close(); c.drawPath(path, fill)
                line.color = grey((120 + 130 * lit).toInt(), 0.75f); line.strokeWidth = 0.05f; c.drawLine(x - 0.42f, m + 0.05f, x + 0.42f, m + 0.05f, line)
                line.color = grey(90, 0.6f); line.strokeWidth = 0.03f; c.drawLine(x - 0.17f, m - len + 0.1f, x - 0.17f, m - 0.35f, line)
            }
            fill.color = black; c.drawRect(87f, Village.PIPE_MOUTH - 1f, 95.8f, Village.PIPE_MOUTH - 0.72f, fill)
            val sx = 99.2f; val sy = 14.9f
            fill.color = grey(24); c.drawRect(sx - 1.7f, sy - 2.3f, sx + 1.7f, sy - 0.3f, fill)
            line.color = black; line.strokeWidth = 0.12f; c.drawRect(sx - 1.7f, sy - 2.3f, sx + 1.7f, sy - 0.3f, line)
            c.drawLine(sx - 1.3f, sy - 0.3f, sx - 1.5f, sy + 1.2f, line); c.drawLine(sx + 1.3f, sy - 0.3f, sx + 1.5f, sy + 1.2f, line)
            for (i in 0 until 5) {
                val len = (2.3f - Village.tune[i] * 0.42f) * 0.72f
                line.color = grey(240, if (i < a.played) 1f else 0.42f); line.strokeWidth = 0.13f
                c.drawLine(sx - 1.2f + i * 0.6f, sy - 0.5f, sx - 1.2f + i * 0.6f, sy - 0.5f - len, line)
                if (i < a.played) halo(c, sx - 1.2f + i * 0.6f, sy - 0.5f - len / 2, 0.6f, 0.35f)
            }
            if (a.door < 1f) { fill.color = black; c.drawRect(Village.DOOR_X - 0.3f, 12.9f + a.door * 3f, Village.DOOR_X + 0.3f, 16.3f, fill) }
        }
        // Somebody on the other side of the glass.
        if (right > 104f && left < 121f) {
            for (i in 0..3) {
                val x = 105.4f + i * 3.4f
                fill.color = grey(170, 0.4f); c.drawRect(x, 12.6f, x + 2.8f, 15.2f, fill)
            }
            if (a.ghostShown > 0f) {
                c.save(); c.clipRect(105.4f, 12.6f, 118.4f, 15.2f)
                figure(c, a.ghost, other, 0.3f * a.ghostShown, grey(22, 0.95f * a.ghostShown), true)
                if (a.pointing > 0.6f) { line.color = grey(34, 0.85f * a.ghostShown); line.strokeWidth = 0.08f; c.drawLine(a.ghost.x, a.ghost.y - 0.1f, a.ghost.x + 0.38f, a.ghost.y + 0.42f, line) }
                c.restore()
            }
            for (i in 0..3) {
                val x = 105.4f + i * 3.4f
                line.color = black; line.strokeWidth = 0.11f; c.drawRect(x, 12.6f, x + 2.8f, 15.2f, line)
                line.strokeWidth = 0.06f; c.drawLine(x + 1.4f, 12.6f, x + 1.4f, 15.2f, line); c.drawLine(x, 13.9f, x + 2.8f, 13.9f, line)
            }
        }
    }

    /** The dam, filling the end of the valley. */
    private fun damFar(c: Canvas, world: World) {
        val e = world.level.endX
        if (right < e) return
        val x = e + 17f + (camX - e) * 0.2f
        halo(c, x - 4f, 20f, 24f, 0.45f)
        path.rewind(); path.moveTo(x, -2f); path.quadTo(x - 1.5f, 22f, x - 7f, 60f); path.lineTo(x + 60f, 60f); path.lineTo(x + 60f, -2f); path.close()
        fill.color = grey(8, 0.82f); c.drawPath(path, fill)
        fill.color = grey(215, 0.4f)
        for (i in 0..5) c.drawRect(x + 2.5f + i * 3.4f, 25f, x + 3.5f + i * 3.4f, 28.5f, fill)
        line.color = grey(60, 0.5f); line.strokeWidth = 0.07f
        for (i in 0..7) c.drawLine(x - i * 0.35f, 4f + i * 5f, x + 60f, 4f + i * 5f, line)
    }

    // ---- the Lantern ----

    private val hole = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val spot: Bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawPaint(Paint().apply {
            shader = RadialGradient(64f, 64f, 64f, intArrayOf(grey(255, 1f), grey(255, 0.93f), grey(255, 0.5f), grey(255, 0.14f), grey(255, 0f)), floatArrayOf(0f, 0.3f, 0.6f, 0.82f, 1f), Shader.TileMode.CLAMP)
        })
    }
    private fun spot(c: Canvas, x: Float, y: Float, r: Float, a: Float = 1f) {
        if (r <= 0f || x + r < left || x - r > right) return
        hole.alpha = (a.coerceIn(0f, 1f) * 255).toInt(); rect.set(x - r, y - r, x + r, y + r); c.drawBitmap(spot, null, rect, hole)
    }

    /** Down here there is no light but what is carried in. */
    private fun night(c: Canvas, world: World, a: LanternAct) {
        val ch = world.child
        val deep = ((ch.x - 9f) / 9f).coerceIn(0f, 1f) * (1f - ((ch.x - 137f) / 6f).coerceIn(0f, 1f))
        if (deep <= 0f) return
        c.saveLayer(left, top, right, bottom, null)
        fill.color = grey(0, 0.965f * deep); c.drawRect(left, top, right, bottom, fill)
        val flicker = 1f + sin(t * 9f) * 0.015f + sin(t * 23f) * 0.012f
        spot(c, ch.x + ch.facing * 0.4f, ch.y, 2.1f, 0.75f)
        // Out of breath, the light closes in and beats like a heart.
        val low = if (world.ended >= 0f) 0f else 1f - (ch.lungs / (World.LUNGS * 0.5f)).coerceIn(0f, 1f)
        val close = 1f - 0.5f * low + sin(t * (5f + low * 4f)) * 0.1f * low
        if (a.flame > 0f) spot(c, a.lightX, a.lightY + 0.2f, (2.6f + 6f * kotlin.math.sqrt(a.flame)) * flicker * close)
        ch.hug?.let { spot(c, it.x, it.y, 1.6f + it.radius() * 4f, 0.7f) }
        for (b in world.bubbles) spot(c, b.x, b.y, 1f + b.radius() * 5f, 0.8f)
        for (f in a.flowers) if (f.rest == 0f || f.rest > 6f) spot(c, f.x, f.y, 1.2f + f.open * 2.5f, 0.6f)
        for ((i, x) in Lantern.lamps.withIndex()) if (a.lit[i]) spot(c, x, Lantern.mouth(x), 7f * minOf(1f, a.fuel[i] / 6f + 0.4f) * flicker) else if (a.fuel[i] > 0f) spot(c, x, Lantern.mouth(x) - 0.4f, 1.6f, 0.6f)
        for (p in world.level.pockets) spot(c, (p.x0 + p.x1) / 2, p.level, 4f, 0.65f)
        // Wet iron: the winch can be seen from the hole.
        spot(c, Lantern.WINCH_X, Lantern.WINCH_Y, 2.4f, 0.6f)
        for ((i, p) in world.level.lost.withIndex()) if (!world.lostTaken[i]) spot(c, p[0], p[1], 1.5f, 0.8f)
        if (a.bloom > 0.02f) spot(c, Lantern.BLOOM_X, 9.5f, 2f + 9f * a.bloom, minOf(1f, a.bloom * 2f))
        c.restore()
    }

    private fun mine(c: Canvas, world: World, a: LanternAct) {
        val gr = Lantern.ground; val rf = Lantern.roof
        // The Sister stays on the shore, beside the prints that end at the water.
        if (left < 4f) {
            halo(c, -5.2f, -2.4f, 1.6f, 0.25f)
            waits.x = -5.6f; waits.y = gr.at(-5.6f) - 0.55f; waits.facing = 1f; waits.onLand = true
            figure(c, waits, other, 0.6f, black, true)
            fill.color = grey(60, 0.8f)
            for (k in 0..7) { val x = -3.4f + k * 0.62f; val y = gr.at(x); if (y < 0.1f) c.drawOval(x - 0.13f, y - 0.03f, x + 0.13f, y + 0.05f, fill) }
        }
        // Pit props, a rail and a truck that never came up.
        var i = 2
        while (i < 17) {
            val x = i * 8f + 1.5f; i++
            if (x < left - 2f || x > right + 2f || x in 69f..78f || x in 85f..93f || x in 99f..107f || x in 131f..139f) continue
            val y0 = rf.at(x); val y1 = gr.at(x)
            line.color = grey(3); line.strokeWidth = 0.24f; c.drawLine(x - 1f, y1 + 0.1f, x - 0.8f, y0 + 0.3f, line); c.drawLine(x + 1f, y1 + 0.1f, x + 0.8f, y0 + 0.3f, line)
            line.strokeWidth = 0.3f; c.drawLine(x - 1.4f, y0 + 0.2f, x + 1.4f, y0 + 0.2f, line)
            line.color = grey(120, 0.35f); line.strokeWidth = 0.03f; c.drawLine(x - 1.4f, y0 + 0.36f, x + 1.4f, y0 + 0.36f, line)
        }
        if (left < 58f && right > 48f) {
            val y = gr.at(52f)
            fill.color = black; path.rewind(); path.moveTo(50.7f, y - 1.2f); path.lineTo(53.3f, y - 1.2f); path.lineTo(52.9f, y - 0.25f); path.lineTo(51.1f, y - 0.25f); path.close(); c.drawPath(path, fill)
            c.drawCircle(51.5f, y - 0.18f, 0.23f, fill); c.drawCircle(52.5f, y - 0.18f, 0.23f, fill)
            line.color = grey(130, 0.5f); line.strokeWidth = 0.035f; c.drawLine(50.7f, y - 1.2f, 53.3f, y - 1.2f, line)
        }
        for ((k, x) in Lantern.weeds.withIndex()) if (x > left - 2f && x < right + 2f) nightWeed(c, x, a.weed[k])
        for (f in a.flowers) if (f.x > left - 2f && f.x < right + 2f) flower(c, f)
        // The rope from hook to winch.
        if (left < 97f && right > 80f) {
            line.color = grey(20); line.strokeWidth = 0.05f
            path.rewind(); path.moveTo(Lantern.HOOK_X, Lantern.HOOK_Y - 0.5f); path.quadTo(88f, 7.9f, 89f, 7.75f); path.lineTo(91.5f, 7.75f); path.quadTo(93f, 7.8f, Lantern.WINCH_X, Lantern.WINCH_Y - 1f); c.drawPath(path, line)
            c.drawLine(Lantern.HOOK_X, rf.at(Lantern.HOOK_X), Lantern.HOOK_X, Lantern.HOOK_Y - 0.1f, line); c.drawArc(Lantern.HOOK_X - 0.16f, Lantern.HOOK_Y - 0.25f, Lantern.HOOK_X + 0.16f, Lantern.HOOK_Y + 0.07f, 0f, 200f, false, line)
            line.color = grey(150, 0.7f); line.strokeWidth = 0.03f; c.drawArc(Lantern.HOOK_X - 0.16f, Lantern.HOOK_Y - 0.25f, Lantern.HOOK_X + 0.16f, Lantern.HOOK_Y + 0.07f, 0f, 200f, false, line)
            val wx = Lantern.WINCH_X; val wy = Lantern.WINCH_Y
            fill.color = black; c.drawRect(wx - 0.12f, wy, wx + 0.12f, gr.at(wx) + 0.2f, fill); c.drawCircle(wx, wy, 0.42f, fill)
            line.color = grey(140, 0.7f); line.strokeWidth = 0.04f; c.drawCircle(wx, wy, 0.36f, line)
            for (k in 0..2) { val g = k * 1.047f + a.haul * 14f; c.drawLine(wx - cos(g) * 0.36f, wy - sin(g) * 0.36f, wx + cos(g) * 0.36f, wy + sin(g) * 0.36f, line) }
            for (k in 0 until 70) {
                val g = hash(k, 1) * 6.28f + t * (0.5f + hash(k, 2)) * (if (k % 2 == 0) 1f else -1f); val r = 0.25f + hash(k, 3) * 1.25f
                val x = a.fx + cos(g) * r * 1.25f; val y = (a.fy + sin(g * 1.3f + k) * r * 0.8f).coerceIn(rf.at(x) + 0.12f, gr.at(x) - 0.12f)
                val dir = if (-sin(g) * (if (k % 2 == 0) 1f else -1f) > 0f) 1f else -1f
                fill.color = grey(190 + (hash(k, 4) * 60).toInt(), 0.95f)
                path.rewind(); path.moveTo(x + dir * 0.2f, y); path.quadTo(x, y - 0.1f, x - dir * 0.15f, y); path.lineTo(x - dir * 0.27f, y - 0.08f); path.lineTo(x - dir * 0.27f, y + 0.08f); path.lineTo(x - dir * 0.15f, y); path.quadTo(x, y + 0.1f, x + dir * 0.2f, y); path.close(); c.drawPath(path, fill)
            }
        }
        for ((k, x) in Lantern.lamps.withIndex()) if (x > left - 8f && x < right + 8f) {
            val m = Lantern.mouth(x); val on = a.lit[k]; val f = minOf(1f, a.fuel[k] / 30f)
            if (on) { halo(c, x, m - 0.3f, 5f, 0.5f); halo(c, x, m - 0.3f, 1.6f, 0.9f) }
            line.color = black; line.strokeWidth = 0.07f; c.drawLine(x, rf.at(x), x, m - 1.05f, line)
            fill.color = black; path.rewind(); path.moveTo(x - 0.14f, m - 1.1f); path.lineTo(x + 0.14f, m - 1.1f); path.lineTo(x + 0.62f, m - 0.72f); path.lineTo(x - 0.62f, m - 0.72f); path.close(); c.drawPath(path, fill)
            fill.color = grey(if (on) 255 else 70, if (on) 0.95f else 0.45f); c.drawRect(x - 0.42f, m - 0.72f, x + 0.42f, m, fill)
            if (!on && f > 0f) { fill.color = grey(225, 0.7f); c.drawRect(x - 0.42f, m - 0.72f, x + 0.42f, m - 0.72f + 0.72f * f, fill) }
            line.color = grey(200, 0.75f); line.strokeWidth = 0.045f; c.drawRect(x - 0.42f, m - 0.72f, x + 0.42f, m, line)
        }
        if (left < 141f && right > 128f) greatFlower(c, a)
        // The lantern itself.
        if (world.dead < 0f || a.hung) {
            val ch = world.child
            val x = if (a.hung) a.lightX else ch.x - ch.facing * 0.18f; val y = if (a.hung) a.lightY - 0.05f else ch.y + 0.12f + me.sink
            if (a.flame > 0f) halo(c, x, y + 0.2f, 1.5f + 1.2f * a.flame, 0.45f + 0.35f * a.flame)
        }
    }

    /** After the Child, so that it is never hidden. Drawn where the body hangs in the water, hence the sink. */
    private fun carried(c: Canvas, world: World, a: LanternAct) {
        val ch = world.child
        val x = if (a.hung) a.lightX else ch.x - ch.facing * 0.18f; val y = if (a.hung) a.lightY - 0.05f - me.sink else ch.y + 0.12f
        lamp(c, x, y, a.flame)
    }

    private fun lamp(c: Canvas, x: Float, y: Float, flame: Float) {
        fill.color = grey(40); c.drawRect(x - 0.13f, y + 0.08f, x + 0.13f, y + 0.46f, fill)
        if (flame > 0f) { fill.color = grey(255, 0.55f + 0.45f * flame); val q = 0.13f + 0.17f * flame; c.drawRect(x - 0.09f, y + 0.42f - q, x + 0.09f, y + 0.42f, fill) }
        line.color = grey(if (flame > 0f) 170 else 80); line.strokeWidth = 0.035f; c.drawRect(x - 0.13f, y + 0.08f, x + 0.13f, y + 0.46f, line); c.drawArc(x - 0.1f, y - 0.06f, x + 0.1f, y + 0.2f, 180f, 180f, false, line)
    }

    private val waits = com.zepinto.apneia.sim.Child()

    /** Fingers from roof and floor, tight in the dark, drawn back in the light. */
    private fun nightWeed(c: Canvas, x: Float, open: Float) {
        val y0 = Lantern.roof.at(x) - 0.2f; val y1 = Lantern.ground.at(x) + 0.2f; val half = (y1 - y0) / 2
        for (k in 0 until 14) {
            val down = k % 2 == 0; val bx = x - 0.75f + k * 0.115f
            val len = half * (1.12f + 0.25f * hash(k, 6)) * (1f - 0.8f * open); val dir = if (down) 1f else -1f; val by = if (down) y0 else y1
            line.color = grey(2 + (k % 3) * 9); line.strokeWidth = 0.15f - 0.05f * open
            path.rewind(); path.moveTo(bx, by)
            for (s in 1..8) { val q = s / 8f; path.lineTo(bx + sin(t * 1.4f + s * 0.8f + k * 1.9f) * 0.2f * q + open * (hash(k, 7) - 0.5f) * 1.6f * q, by + dir * len * q) }
            c.drawPath(path, line)
            line.color = grey(120, 0.3f); line.strokeWidth = 0.02f; c.drawPath(path, line)
        }
    }

    private fun flower(c: Canvas, f: com.zepinto.apneia.sim.Flower) {
        val x = f.x; val g = Lantern.ground.at(x); val y = f.y; val full = f.rest == 0f; val o = f.open
        line.color = black; line.strokeWidth = 0.11f
        path.rewind(); path.moveTo(x - 0.1f, g + 0.1f); path.quadTo(x + 0.25f, g - 0.5f, x, y + 0.25f); c.drawPath(path, line)
        line.strokeWidth = 0.07f; c.drawLine(x + 0.08f, g - 0.4f, x + 0.6f, g - 0.75f, line); c.drawLine(x + 0.05f, g - 0.25f, x - 0.55f, g - 0.5f, line)
        if (full) { halo(c, x, y - 0.1f, 0.9f + o, 0.45f + 0.4f * o); bubbleAt(c, x, y - 0.15f - o * 0.15f, 0.2f + 0.12f * o, x, 0.95f) }
        for (k in -2..2) {
            val ang = k * (0.16f + 0.34f * o)
            c.save(); c.rotate(ang * 57.3f, x, y + 0.3f)
            fill.color = grey(if (k % 2 == 0) 10 else 26, if (full) 0.9f else 1f)
            path.rewind(); path.moveTo(x, y + 0.35f); path.quadTo(x - 0.24f, y - 0.1f, x, y - 0.72f); path.quadTo(x + 0.24f, y - 0.1f, x, y + 0.35f); path.close(); c.drawPath(path, fill)
            line.color = grey(190, 0.45f); line.strokeWidth = 0.022f; c.drawPath(path, line)
            c.restore()
        }
    }

    /** The great flower fills the way out, and opens when it thinks it is day. */
    private fun greatFlower(c: Canvas, a: LanternAct) {
        val x = Lantern.BLOOM_X - 0.1f; val y = Lantern.ground.at(x); val o = a.bloom
        halo(c, x, 9.4f, 3f + 5f * o, 0.25f + 0.55f * o)
        for (k in intArrayOf(-3, 3, -2, 2, -1, 1, 0)) {
            c.save(); c.rotate(k * (7f + 22f * o) + sin(t * 0.7f + k) * 1.2f, x, y)
            val s = 1f - 0.25f * o
            fill.color = grey(8 + (3 - abs(k)) * 7)
            path.rewind(); path.moveTo(x, y + 0.2f); path.cubicTo(x - 1.5f, y - 1.2f, x - 1f, y - 3.6f * s, x, y - 4.7f * s); path.cubicTo(x + 1f, y - 3.6f * s, x + 1.5f, y - 1.2f, x, y + 0.2f); path.close(); c.drawPath(path, fill)
            line.color = grey(200, 0.3f + 0.4f * o); line.strokeWidth = 0.035f; c.drawPath(path, line)
            line.color = grey(150, 0.25f); c.drawLine(x, y - 0.4f, x, y - 3.9f * s, line)
            c.restore()
        }
    }

    /** Far off on the lake bed: a heavy shape with a light in its helmet, walking away. */
    private fun walkerFar(c: Canvas, world: World) {
        val e = world.level.endX
        if (right < e - 2f) return
        val x = e + 15f + maxOf(0f, world.ended) * 0.35f; val y = 24f; val s = sin(t * 1.6f)
        halo(c, x + 0.5f, y - 3f, 13f, 0.5f)
        fill.color = grey(10, 0.8f); path.rewind(); path.moveTo(e, 60f); path.lineTo(e + 3f, 25f); path.quadTo(x, 23.3f, x + 34f, 25.5f); path.lineTo(x + 34f, 60f); path.close(); c.drawPath(path, fill)
        for (k in 1..7) { fill.color = grey(150, 0.3f); c.drawOval(x - k * 1.3f - 0.3f, y - 0.05f, x - k * 1.3f + 0.3f, y + 0.12f, fill) }
        suit(c, x, y, 1.7f, 1f, s, 0.95f, 1f)
    }

    // ---- the Drain ----

    /** All the lost breaths found, in every chapter. */
    var breaths = 0

    /** Air where the water was: the sky comes down to wherever the surface is now. */
    private fun dry(c: Canvas, world: World, a: DrainAct) {
        val hall = a.hall
        if (left < hall.x1) {
            fill.color = grey(120, 0.55f); c.drawRect(maxOf(left, -4f), 0.2f, minOf(right, hall.x1), hall.level, fill)
            for (k in 0..2) { fill.color = grey(230, 0.08f); c.drawRect(5f + k, 0.2f, 13f - k, hall.level, fill) }
        }
        for ((p, base) in listOf(a.pool to 11f, world.level.pockets[2] to 11.5f)) {
            val x0 = maxOf(left, p.x0); val x1 = minOf(right, p.x1); val y1 = minOf(bottom, p.level)
            if (x1 <= x0 || y1 <= top) continue
            c.save(); c.clipRect(x0, top, x1, y1)
            c.save(); c.translate(0f, base); c.scale(1f, 1.5f); c.drawRect(left, (top - base) / 1.5f, right, (y1 - base) / 1.5f + 1f, sky); c.restore()
            // Hills, and the light that is coming.
            halo(c, 150f + (camX - 150f) * 0.8f, 8.5f, 20f, 0.55f)
            for (k in 0..1) {
                fill.color = grey(60 - k * 26, 0.45f); path.rewind(); path.moveTo(x0, 40f)
                var x = x0; val par = 0.8f - k * 0.25f
                while (x < x1 + 0.6f) { val u = x - camX * par; path.lineTo(x, 6.8f + k * 1.8f - sin(u * 0.2f + k) * 1.1f - sin(u * 0.53f + 1f) * 0.4f); x += 0.6f }
                path.lineTo(x1, 40f); path.close(); c.drawPath(path, fill)
            }
            c.restore()
        }
        val gr = Drain.ground
        // The village, dry. A window for each breath that was found.
        var n = 0
        for (k in 0..5) {
            val hx = 106f + k * 6.4f; val y = gr.at(hx) + 0.4f; val tall = 2.6f + hash(k, 3) * 1.1f; val wide = 1.9f + hash(k, 4) * 0.5f
            val near = a.broken && hx > left - 4f && hx < right + 4f
            if (near) { fill.color = grey(26); path.rewind(); path.moveTo(hx - wide, y); path.lineTo(hx - wide, y - tall); path.lineTo(hx - wide - 0.4f, y - tall); path.lineTo(hx, y - tall - 1.9f); path.lineTo(hx + wide + 0.4f, y - tall); path.lineTo(hx + wide, y - tall); path.lineTo(hx + wide, y); path.close(); c.drawPath(path, fill) }
            for (q in 0..2) {
                val lit = n++ < breaths; if (!near) continue
                val wx = hx - 1.35f + q * 1f; val wy = y - tall + (if (q == 1) -0.5f else 0.5f)
                if (lit) halo(c, wx + 0.33f, wy + 0.4f, 1.7f, 0.7f)
                fill.color = grey(if (lit) 255 else 70); c.drawRect(wx, wy, wx + 0.65f, wy + 0.8f, fill)
                line.color = grey(20); line.strokeWidth = 0.05f; c.drawLine(wx + 0.32f, wy, wx + 0.32f, wy + 0.8f, line)
            }
        }
        // The rowing boat from the first day, on dry land.
        if (left < 147f && right > 139f) { c.save(); c.rotate(-14f, 142f, gr.at(142f)); val y = gr.at(142f) + 0.1f; fill.color = grey(16); path.rewind(); path.moveTo(139.9f, y - 1f); path.quadTo(140.2f, y, 141.2f, y); path.lineTo(143.2f, y); path.quadTo(144f, y - 0.1f, 144.4f, y - 1.1f); path.close(); c.drawPath(path, fill); c.restore() }
        if (left < 24f) {
            val x = Drain.PEDAL_X; val y = gr.at(x) - (if (a.pedal) 0.02f else 0.22f)
            halo(c, x, y, 1.9f, if (a.pedal) 0.55f else 0.35f)
            fill.color = black; c.drawRect(x - 1f, y - 0.1f, x + 1f, y + 0.3f, fill)
            line.color = grey(if (a.pedal) 240 else 160, 0.85f); line.strokeWidth = 0.05f; c.drawLine(x - 1f, y - 0.1f, x + 1f, y - 0.1f, line)
            line.color = black; line.strokeWidth = 0.1f; c.drawLine(x + 1.6f, 0.4f, x + 1.6f, gr.at(x + 1.6f), line); c.drawLine(x + 1f, y, x + 1.6f, y - 0.5f, line)
        }
        if (left < 60f && right > 50f) {
            val x = Drain.CRANK_X; val y = 9.7f
            halo(c, x, y, 1.6f, 0.35f)
            fill.color = black; c.drawRect(x - 0.12f, y, x + 0.12f, gr.at(x) + 0.2f, fill)
            line.color = black; line.strokeWidth = 0.13f; c.drawCircle(x, y, 0.62f, line)
            for (k in 0..2) { val g = k * 1.047f + a.crank; c.drawLine(x - cos(g) * 0.62f, y - sin(g) * 0.62f, x + cos(g) * 0.62f, y + sin(g) * 0.62f, line) }
            line.color = grey(190, 0.6f); line.strokeWidth = 0.03f; c.drawCircle(x, y, 0.7f, line)
        }
        if (a.cat.mood != Catfish.Mood.GONE && a.cat.x > left - 14f && a.cat.x < right + 14f) {
            c.save(); if (a.stranded && a.cat.mood == Catfish.Mood.REST) c.rotate(sin(t * 0.8f) * 0.6f + 2f, a.cat.x, a.cat.y)
            catfish(c, a.cat); c.restore()
        }
        // The last wall of the dam.
        val wx = Drain.WALL_X
        if (left < wx + 12f && right > wx - 2f) {
            if (!a.broken) {
                fill.color = black; c.drawRect(wx, minOf(top, 4.4f), wx + 1.6f, 12.6f, fill)
                line.color = grey(150, 0.7f); line.strokeWidth = 0.04f
                path.rewind(); path.moveTo(wx + 0.02f, 7.4f); path.lineTo(wx + 0.5f, 8.2f); path.lineTo(wx + 0.25f, 9f); path.lineTo(wx + 0.8f, 9.8f); path.lineTo(wx + 0.1f, 10.8f); path.moveTo(wx + 0.25f, 9f); path.lineTo(wx + 1.2f, 8.7f); path.moveTo(wx + 0.8f, 9.8f); path.lineTo(wx + 1.4f, 10.3f); c.drawPath(path, line)
                halo(c, wx + 0.3f, 9.2f, 1.6f, 0.3f)
            } else {
                fill.color = black
                for (k in 0 until 16) {
                    val f = minOf(a.since, 5f); val px = wx + 0.5f + (1f + hash(k, 1) * 9f) * (1 - exp(-f * 1.5f)); val fl = gr.at(px)
                    val py = minOf(fl - 0.05f, 5f + hash(k, 2) * 6.5f + f * f * 2.2f); val s = 0.2f + hash(k, 3) * 0.35f; c.drawRect(px - s, py - s * 0.7f, px + s, py + s * 0.7f, fill)
                }
            }
        }
        // Water rushing out through the gap.
        if (a.broken && a.since < 7f) for (k in 0 until 40) {
            var q = hash(k, 8) + t * 1.4f; q -= Math.floor(q.toDouble()).toFloat()
            line.color = grey(235, 0.5f * (1f - a.since / 7f) * (1f - q)); line.strokeWidth = 0.05f; val y = 8f + hash(k, 9) * 3f; c.drawLine(wx + q * 16f, y + q * q, wx + q * 16f + 1.1f, y + q * q + 0.1f, line)
        }
        // They are waiting.
        if (right > 142f) {
            val e = world.ended; val s = a.sister
            val ox = Drain.SISTER_X + 2.4f; val oy = gr.at(ox)
            suit(c, ox, oy, 0.95f, -1f, 0.15f, 1f, 1f, 1f, true); lamp(c, ox - 0.62f, oy - 1.35f, 1f); halo(c, ox - 0.62f, oy - 1.05f, 1.5f, 0.45f)
            figure(c, s, other, 0.75f, black, true)
            if (e >= 0f) { val ch = world.child; val m = minOf(1f, e / 0.8f); line.color = black; line.strokeWidth = 0.08f; val mx = (ch.x + s.x) / 2; val my = ch.y - 0.05f
                c.drawLine(ch.x + 0.05f, ch.y - 0.3f, ch.x + (mx - ch.x) * m, my, line); c.drawLine(s.x - 0.05f, s.y - 0.3f, s.x + (mx - s.x) * m, my, line)
                // Three breaths in the cold air, and nobody counts them.
                for ((i, bx) in floatArrayOf(ch.x + 0.25f, s.x - 0.25f, ox - 0.3f).withIndex()) { val b = (e + 4f - i * 1.1f) % 4f; if (e > 2f + i && b < 3f) for (q in 0..5)
                    halo(c, bx + (if (i == 0) 1f else -1f) * b * 0.25f + (hash(q, i) - 0.5f) * 0.4f * b, (if (i == 2) oy - 2f else ch.y - 0.7f) - b * 0.3f, 0.12f + b * 0.24f, 0.32f * (1f - b / 3f)) }
            }
        }
    }

    // ---- the Walker ----

    private fun gorge(c: Canvas, world: World, a: WalkerAct) {
        val gr = Walker.ground; val rf = Walker.roof
        // Old bridge piers and a street lamp: this was the road along the river.
        for (k in 0..11) {
            val x = 13.5f + k * 9.3f; if (x > 97f || x < left - 2f || x > right + 2f || x in 46f..52f || x in 78f..91f) continue
            fill.color = grey(14, 0.65f); c.drawRect(x - 0.5f, rf.at(x) - 0.3f, x + 0.5f, gr.at(x) + 0.3f, fill); c.drawRect(x - 0.85f, rf.at(x) - 0.3f, x + 0.85f, rf.at(x) + 0.35f, fill)
        }
        // The plate and the chain to the gate.
        if (left < 86f && right > 60f) {
            val px = Walker.PLATE_X; val pw = Walker.PLATE_W; val on = a.onPlate; val y = gr.at(px) + (if (on) 0.02f else -0.12f)
            if (on) halo(c, px, y, 2.6f, 0.4f)
            fill.color = black; c.drawRect(px - pw, y - 0.12f, px + pw, y + 0.3f, fill)
            line.color = grey(if (on) 235 else 150, 0.8f); line.strokeWidth = 0.05f; c.drawLine(px - pw, y - 0.12f, px + pw, y - 0.12f, line)
            line.color = grey(100, 0.7f); line.strokeWidth = 0.05f
            c.drawLine(px + pw, gr.at(px) + 0.02f, Walker.GATE_X - 0.6f, gr.at(px) + 0.02f, line); c.drawLine(Walker.GATE_X - 0.6f, gr.at(px), Walker.GATE_X - 0.6f, 19f, line)
            val gx = Walker.GATE_X; val lift = a.gate * 4.6f
            c.save(); c.clipRect(gx - 0.5f, 19f, gx + 0.5f, 24.3f)
            line.color = black; line.strokeWidth = 0.17f
            for (i in -1..1) c.drawLine(gx + i * 0.22f, 18f - lift, gx + i * 0.22f, 24.1f - lift, line)
            for (i in 0..5) c.drawLine(gx - 0.35f, 19.2f + i - lift, gx + 0.35f, 19.2f + i - lift, line)
            line.color = grey(120, 0.5f); line.strokeWidth = 0.03f; for (i in 0..5) c.drawLine(gx - 0.35f, 19.12f + i - lift, gx + 0.35f, 19.12f + i - lift, line)
            c.restore()
            val lx = Walker.LEVER_X; val ly = Walker.LEVER_Y; val g = if (a.latched) 0.9f else -0.7f
            halo(c, lx, ly, 1.4f, 0.4f)
            fill.color = black; c.drawRect(lx - 0.16f, ly + 0.1f, lx + 0.16f, gr.at(lx) + 0.1f, fill); c.drawCircle(lx, ly + 0.15f, 0.24f, fill)
            line.color = black; line.strokeWidth = 0.11f; c.drawLine(lx, ly + 0.15f, lx + sin(g) * 0.8f, ly + 0.15f - cos(g) * 0.8f, line)
            fill.color = grey(190); c.drawCircle(lx + sin(g) * 0.8f, ly + 0.15f - cos(g) * 0.8f, 0.09f, fill)
        }
        // The shaft up into the hall.
        if (right > 96f) {
            for (k in 0..3) { fill.color = grey(255, 0.035f); c.drawRect(98.8f + k * 0.9f, Walker.HALL, 107.8f - k * 0.9f, 24f, fill) }
            fill.color = grey(170, 0.12f); c.drawRect(98.6f, 3f, 108f, Walker.HALL, fill)
            line.color = black; line.strokeWidth = 0.08f; for (k in 0..14) { val y = 9.6f + k * 0.65f; c.drawLine(98.7f, y, 99.2f, y, line) }; c.drawLine(99.2f, 9f, 99.2f, 19f, line)
        }
        // The one inside.
        val e = world.ended; val free = e > 5f
        val y = a.foot
        if (!free) halo(c, a.x + a.face * (0.3f + (1f - a.full)), y - 1.45f - 0.65f * a.full, 2f + 1.6f * a.full, 0.35f + 0.35f * a.full)
        // The torn hose trails behind.
        line.color = black; line.strokeWidth = 0.09f; path.rewind(); val bx = a.x - a.face * 0.4f; path.moveTo(bx, y - 1.75f)
        for (k in 1..8) path.lineTo(bx - a.face * k * 0.16f, y - 1.75f + k * 0.09f * (1f - 0.6f * a.full) + sin(t * 1.8f + k * 0.8f) * 0.05f * k * 0.5f); c.drawPath(path, line)
        val lean = if (a.brink && a.air > 0f) 9f + sin(t * 5f) * 1.5f else 0f
        c.save(); c.rotate(lean, a.x, y)
        suit(c, a.x, y, 1f, if (a.back > 0.5f) -a.face else a.face, if (a.up > 0f && e < 0f) sin(t * 1.3f) * 0.3f else sin(a.stride * PI.toFloat()), 1f, a.full, 1f + 0.028f * a.air, free)
        c.restore()
        if (free) {
            // An old face, a beard, and the lamp given back.
            val f = ((e - 5f) / 1.2f).coerceIn(0f, 1f)
            lamp(c, a.x - 0.75f, y - 1.35f + 0.3f * (1f - f), 1f); halo(c, a.x - 0.75f, y - 1.05f, 1.5f, 0.45f * f)
            for (k in 0..1) { val b = (e - 6.5f - k * 3f); if (b in 0f..3f) for (i in 0..5) halo(c, a.x - 0.5f - b * 0.35f + (hash(i, k) - 0.5f) * 0.5f * b, y - 2.1f - b * 0.3f + (hash(i, 5 + k) - 0.5f) * 0.3f, 0.2f + b * 0.3f, 0.28f * (1f - b / 3f)) }
        }
        if (a.full > 0.5f && world.dead < 0f && e < 0f && beads.size < 150 && sin(t * 0.9f) > 0.75f && rnd.nextFloat() < 0.2f) beads += Bead(a.x, y - 2.5f, 0.02f + rnd.nextFloat() * 0.05f, 4f)
    }

    /** The diving suit. y is the ground under its boots; step -1 to 1; full: how much air is in it; swell: how round it is. */
    private fun suit(c: Canvas, x: Float, y: Float, s: Float, face: Float, step: Float, alpha: Float, full: Float, swell: Float = 1f, bare: Boolean = false) {
        c.save(); c.translate(x, y); c.scale(s * face, s); c.rotate((1f - full) * 38f, 0f, 0f)
        c.scale(1f, 0.72f + 0.28f * full)
        line.color = grey(5, alpha); line.strokeWidth = 0.34f
        c.drawLine(0f, -0.95f, step * 0.36f, -0.12f, line); c.drawLine(0f, -0.95f, -step * 0.36f, -0.12f, line)
        fill.color = grey(5, alpha)
        for (k in intArrayOf(-1, 1)) c.drawRoundRect(k * step * 0.36f - 0.2f, -0.2f, k * step * 0.36f + 0.34f, 0f, 0.06f, 0.06f, fill)
        c.drawOval(-0.44f * swell, -1.9f, 0.44f * swell, -0.72f, fill)
        line.strokeWidth = 0.24f; c.drawLine(0.05f, -1.6f, 0.42f - step * 0.12f, -1f, line); c.drawLine(-0.05f, -1.6f, -0.35f + step * 0.12f, -1.02f, line)
        if (bare) {
            // The helmet is off: a bowed head with a beard.
            c.drawRect(-0.4f, -1.86f, 0.4f, -1.72f, fill); c.drawCircle(0.03f, -2.06f, 0.2f, fill)
            path.rewind(); path.moveTo(0.02f, -2.1f); path.lineTo(0.3f, -2.04f); path.lineTo(0.2f, -1.72f); path.lineTo(0f, -1.85f); path.close(); c.drawPath(path, fill)
            c.drawCircle(-0.62f, -0.36f, 0.37f, fill); fill.color = grey(150, 0.6f); c.drawCircle(-0.55f, -0.4f, 0.16f, fill)
            c.restore(); return
        }
        c.drawCircle(0f, -2.12f, 0.37f, fill); c.drawRect(-0.4f, -1.86f, 0.4f, -1.72f, fill)
        fill.color = grey(240, alpha * (0.25f + 0.7f * full)); c.drawCircle(0.14f, -2.13f, 0.17f, fill)
        line.color = grey(5, alpha); line.strokeWidth = 0.035f; c.drawLine(0.14f, -2.3f, 0.14f, -1.96f, line)
        line.color = grey(170, alpha * 0.5f); line.strokeWidth = 0.03f; c.drawArc(-0.37f, -2.49f, 0.37f, -1.75f, 200f, 90f, false, line)
        c.restore()
    }

    // ---- the Bell ----

    /** How many lost breaths were found: each lights a window at the end. */
    var lights = 0

    private fun lid(c: Canvas) {
        if (top > Bell.ICE + 1f) return
        fill.color = grey(150); c.drawRect(left, -4f, right, Bell.ICE, fill)
        for (k in 0..2) { fill.color = grey(250, 0.16f); c.drawRect(left, Bell.ICE - 0.2f - k * 0.35f, right, Bell.ICE, fill) }
        line.color = grey(255, 0.95f); line.strokeWidth = 0.05f; c.drawLine(left, Bell.ICE, right, Bell.ICE, line)
        for (k in 0..2) { fill.color = grey(255, 0.09f); c.drawRect(0f, Bell.ICE, 9f, Bell.ICE + 0.6f + k * 0.7f, fill); c.drawRect(14.5f, Bell.ICE, maxOf(right, 15f), Bell.ICE + 0.6f + k * 0.7f, fill) }
    }

    private fun bell(c: Canvas, world: World, a: BellAct) {
        // The altar bell on its bracket, with a ribbon round the clapper.
        val ax = Bell.ALTAR_X
        if (left < ax + 5f && right > ax - 5f && world.ended < 12f) {
            val swing = if (a.rung in 0f..5f) sin(a.rung * 7f) * 24f * exp(-a.rung * 0.7f) else 0f
            if (a.rung in 0f..4f) for (k in 0..2) { val r = (a.rung * 3.2f - k * 1.1f); if (r > 0f) { line.color = grey(240, 0.4f * exp(-r * 0.35f)); line.strokeWidth = 0.05f; c.drawCircle(ax, 44.2f, r, line) } }
            line.color = black; line.strokeWidth = 0.12f; c.drawLine(ax, 37f, ax, 43.3f, line); c.drawLine(ax - 0.5f, 43.3f, ax + 0.5f, 43.3f, line)
            halo(c, ax, 44.4f, 1.8f, 0.4f + 0.35f * a.last)
            c.save(); c.rotate(swing, ax, 43.3f)
            fill.color = black
            path.rewind(); path.moveTo(ax - 0.2f, 43.35f); path.quadTo(ax - 0.42f, 43.6f, ax - 0.44f, 44.1f); path.lineTo(ax - 0.68f, 44.65f); path.lineTo(ax + 0.68f, 44.65f); path.lineTo(ax + 0.44f, 44.1f); path.quadTo(ax + 0.42f, 43.6f, ax + 0.2f, 43.35f); path.close(); c.drawPath(path, fill)
            line.color = grey(190, 0.6f); line.strokeWidth = 0.035f; c.drawLine(ax - 0.68f, 44.65f, ax + 0.68f, 44.65f, line)
            line.color = black; line.strokeWidth = 0.05f; c.drawLine(ax, 44.6f, ax + sin(t) * 0.05f, Bell.ROPE_Y, line); c.drawCircle(ax, 44.85f, 0.13f, fill)
            if (!a.clapper) { line.color = grey(205, 0.8f); line.strokeWidth = 0.06f; c.drawLine(ax - 0.16f, 44.78f, ax + 0.16f, 44.92f, line); c.drawLine(ax - 0.16f, 44.95f, ax + 0.16f, 44.75f, line); c.drawLine(ax + 0.14f, 44.85f, ax + 0.4f, 45.3f + sin(t * 1.5f) * 0.08f, line) }
            c.restore()
            if (a.gone && a.last > 0.05f) bubbleAt(c, ax, 45.2f, 0.28f * a.last, 3f, a.last)
        }
        val e = world.ended
        val x = Bell.BELL_X
        if (e > Bell.LIGHT) gathering(c, a, e)
        if (e > Bell.STIR) passing(c, a)
        if (left < x + 8f && right > x - 8f) {
            great(c, a, e)
            if (e > Bell.DARK) {
                for (ch in listOf(world.child to me, a.sister to other)) figure(c, ch.first, ch.second, 0.75f, black, ch.second === other)
                line.color = black; line.strokeWidth = 0.085f
                val y = world.child.y; c.drawLine(world.child.x + 0.1f, y - 0.2f, x - 1.35f, Bell.RIM - a.rise - 0.05f, line); c.drawLine(a.sister.x - 0.1f, a.sister.y - 0.2f, x + 1.35f, Bell.RIM - a.rise - 0.05f, line)
            }
            if (a.coiled) coil(c)
        }
        if (!a.coiled && !a.gone) catfish(c, a.cat)
    }

    private fun great(c: Canvas, a: BellAct, e: Float) {
        val x = Bell.BELL_X; val y = Bell.RIM - a.rise
        val stir = if (e in Bell.STIR..Bell.STIR + 2f) sin(t * 30f) * 1.2f * (e - Bell.STIR) / 2f else 0f
        val lean = if (e < Bell.STIR) 7f else 7f * (1f - ((e - Bell.STIR) / 3f).coerceIn(0f, 1f))
        halo(c, x, y - 2f, 5.5f, if (e > Bell.LIGHT) 0.75f else 0.35f)
        c.save(); c.rotate(lean + stir + (if (e > Bell.STIR + 2f) sin(t * 0.8f) * 2f else 0f), x, y - 2f)
        fill.color = black
        path.rewind(); path.moveTo(x - 0.75f, y - Bell.TALL); path.quadTo(x - 1.25f, y - Bell.TALL + 0.35f, x - 1.25f, y - 2f); path.quadTo(x - 1.3f, y - 0.8f, x - 1.9f, y); path.lineTo(x + 1.9f, y)
        path.quadTo(x + 1.3f, y - 0.8f, x + 1.25f, y - 2f); path.quadTo(x + 1.25f, y - Bell.TALL + 0.35f, x + 0.75f, y - Bell.TALL); path.close(); c.drawPath(path, fill)
        c.drawRect(x - 0.35f, y - Bell.TALL - 0.4f, x + 0.35f, y - Bell.TALL + 0.1f, fill)
        line.color = grey(150, 0.55f); line.strokeWidth = 0.05f
        c.drawLine(x - 1.72f, y - 0.3f, x + 1.72f, y - 0.3f, line); c.drawLine(x - 1.24f, y - 2.1f, x + 1.24f, y - 2.1f, line); c.drawLine(x - 1.9f, y, x + 1.9f, y, line)
        if (e > Bell.LIGHT) { fill.color = grey(250, 0.85f); c.drawRect(x - 1.8f, y - 0.03f, x + 1.8f, y + 0.12f, fill) }
        // The crack, and the one who breathes behind it.
        val glow = 0.75f + 0.2f * sin(t * 1.1f)
        fill.color = grey(225, glow)
        path.rewind(); path.moveTo(x + 0.5f, y - 3.5f); path.lineTo(x + 0.78f, y - 2.6f); path.lineTo(x + 0.62f, y - 1.9f); path.lineTo(x + 0.85f, y - 1.1f); path.lineTo(x + 0.2f, y - 1.35f); path.lineTo(x + 0.22f, y - 2.3f); path.lineTo(x + 0.4f, y - 2.8f); path.close(); c.drawPath(path, fill)
        if (e < Bell.LIGHT) {
            fill.color = black; c.drawCircle(x + 0.48f, y - 1.95f, 0.2f, fill); c.drawRect(x + 0.32f, y - 1.95f, x + 0.44f, y - 1.3f, fill)
            line.color = grey(200, 0.9f); line.strokeWidth = 0.022f; c.drawLine(x + 0.5f, y - 1.95f, x + 0.6f, y - 1.93f, line)
        }
        c.restore()
        if (e < Bell.STIR + 3f) { fill.color = black; for (k in 0..5) c.drawOval(x + 0.3f + k * 0.4f, Bell.RIM - 0.1f + (k % 2) * 0.12f, x + 1f + k * 0.42f, Bell.RIM + 0.7f, fill) }
    }

    /** The catfish wound round the bell, its eye open. */
    private fun coil(c: Canvas) {
        val x = Bell.BELL_X; val br = sin(t * 0.7f) * 0.08f
        line.color = black
        for (k in 0..2) {
            line.strokeWidth = 1.7f - k * 0.3f + br
            val y = 49.2f - k * 1.75f; val r = 3.3f - k * 0.45f
            path.rewind(); path.moveTo(x - r, y - 0.1f); path.cubicTo(x - r * 0.6f, y + 0.8f, x + r * 0.6f, y + 0.8f, x + r, y - 0.2f); path.lineTo(x + r * 0.9f, y - 1f); c.drawPath(path, line)
            line.color = grey(62, 0.8f); line.strokeWidth = 0.035f
            path.rewind(); path.moveTo(x - r, y - 0.8f); path.cubicTo(x - r * 0.6f, y + 0.05f, x + r * 0.6f, y + 0.05f, x + r, y - 0.8f); c.drawPath(path, line); line.color = black
        }
        fill.color = black; c.drawOval(x - 4.5f, 47.8f, x - 1.9f, 50.1f, fill)
        line.strokeWidth = 0.06f
        for (k in 0..2) { path.rewind(); path.moveTo(x - 4.2f, 49.2f); path.quadTo(x - 5.1f, 48.5f + k * 0.7f, x - 5.6f - k * 0.2f, 48.8f + k * 0.5f + sin(t + k) * 0.2f); c.drawPath(path, line) }
        fill.color = grey(215, 0.85f); c.drawCircle(x - 3.7f, 48.6f, 0.09f, fill)
    }

    /** Every bubble ever let go comes down the nave, the wrong way. */
    private fun gathering(c: Canvas, a: BellAct, e: Float) {
        val x = Bell.BELL_X; val y = Bell.RIM - a.rise
        if (a.rise < 0.5f) for (i in 0 until 90) {
            val f = ((e - Bell.LIGHT - hash(i, 1) * 3.4f) / 2.6f); if (f <= 0f || f >= 1f) continue
            val g = f * f; val from = if (i % 3 == 0) 14f else -17f
            val bx = x + from * (1 - g) + sin(f * 7f + i) * 0.4f * (1 - f); val by = 41f + hash(i, 2) * 6.5f + (y - 0.2f - 41f - hash(i, 2) * 6.5f) * g
            bubbleAt(c, bx, by, 0.09f + hash(i, 3) * 0.24f, i * 1.7f, minOf(1f, f * 5f))
        } else for (i in 0 until 46) {
            var f = hash(i, 4) + t * (0.35f + 0.3f * hash(i, 5)); f -= Math.floor(f.toDouble()).toFloat()
            bubbleAt(c, x + (hash(i, 6) - 0.5f) * 4.4f + sin(t * 3f + i) * 0.2f, y + 0.4f + f * 7f, 0.07f + hash(i, 3) * 0.2f, i * 1.7f, (1f - f) * 0.9f)
        }
    }

    /** What the bell climbs past: the roofs, the orchard, the boat. A window is lit for each breath that was found. */
    private fun passing(c: Canvas, a: BellAct) {
        val x = Bell.BELL_X
        fill.color = grey(9, 0.9f)
        var n = 0
        for (k in 0..5) {
            val s = if (k % 2 == 0) -1f else 1f; val hx = x + s * (6.4f + (k / 2) * 3.4f); val hy = 27.5f + (k / 2) * 1.6f
            fill.color = grey(9, 0.9f)
            path.rewind(); path.moveTo(hx - 1.9f, 35f); path.lineTo(hx - 1.9f, hy); path.lineTo(hx - 2.3f, hy); path.lineTo(hx, hy - 1.9f); path.lineTo(hx + 2.3f, hy); path.lineTo(hx + 1.9f, hy); path.lineTo(hx + 1.9f, 35f); path.close(); c.drawPath(path, fill)
            for (q in 0..1) {
                val lit = n++ < lights; val wx = hx - 0.95f + q * 1.3f
                if (lit) halo(c, wx + 0.3f, hy + 1.2f, 1.9f, 0.8f)
                fill.color = if (lit) grey(255) else grey(70, 0.6f); c.drawRect(wx, hy + 0.8f, wx + 0.6f, hy + 1.6f, fill)
            }
        }
        line.color = grey(9, 0.9f)
        for (k in 0..3) {
            val tx = x + (if (k % 2 == 0) -1f else 1f) * (6.5f + k * 1.5f)
            line.strokeWidth = 0.32f; c.drawLine(tx, 25.6f, tx + 0.2f, 20f, line)
            for (b in 0..5) { line.strokeWidth = 0.13f - b * 0.012f; val s = if (b % 2 == 0) -1f else 1f; val by = 22.8f - b * 0.55f; c.drawLine(tx + 0.1f, by, tx + s * (1.9f - b * 0.17f), by - 1.3f, line); c.drawLine(tx + s * 1f, by - 0.7f, tx + s * 1.2f, by - 1.9f, line) }
        }
        fill.color = grey(9, 0.9f)
        path.rewind(); path.moveTo(x + 4.4f, 10.4f); path.quadTo(x + 5f, 12.2f, x + 7f, 12.2f); path.lineTo(x + 9f, 12.2f); path.quadTo(x + 10.8f, 12f, x + 11.4f, 10.1f); path.close(); c.drawPath(path, fill)
    }

    /** Black, silence; then the lake from far above. */
    private fun ending(c: Canvas, world: World) {
        val e = world.ended; if (e < 0f) return
        val dark = if (e < Bell.LIGHT) (e / Bell.DARK).coerceIn(0f, 1f) else 1f - ((e - Bell.LIGHT) / 2.5f).coerceIn(0f, 1f)
        if (dark > 0f) { fill.color = grey(0, dark); c.drawRect(0f, 0f, w, h, fill) }
        if (e < Bell.STRIKE) return
        fill.color = grey(178); c.drawRect(0f, 0f, w, h, fill)
        // Wind-swept snow, and the shore's dark trees at one corner.
        line.strokeWidth = h * 0.004f
        for (i in 0 until 60) { line.color = grey(if (i % 2 == 0) 206 else 160, 0.5f); val x = hash(i, 11) * w; val y = hash(i, 12) * h; c.drawLine(x, y, x + w * (0.03f + 0.1f * hash(i, 13)), y + h * 0.015f, line) }
        line.color = grey(20)
        for (i in 0 until 34) {
            val x = w * (0.005f + 0.26f * hash(i, 14) * hash(i, 15)); val y = h * (1f - 0.34f * hash(i, 16) * hash(i, 17)); val s = h * (0.02f + 0.028f * hash(i, 18)); line.strokeWidth = s * 0.2f
            for (k in 0 until 9) { val an = k * 0.698f + i; val q = s * (0.75f + 0.35f * hash(i, 40 + k)); c.drawLine(x, y, x + cos(an) * q, y + sin(an) * q, line) }
        }
        val g = e - Bell.STRIKE; val cx = w * 0.52f; val cy = h * 0.52f
        val r = h * 0.085f * (1 - exp(-g * 7f))
        line.color = grey(60, 0.75f)
        for (i in 0 until 11) {
            val an = i * 0.571f + hash(i, 21) * 0.3f; val len = h * (0.12f + 0.22f * hash(i, 22)) * (1 - exp(-g * 5f))
            line.strokeWidth = h * 0.0032f; val mx = cx + cos(an) * len * 0.6f; val my = cy + sin(an) * len * 0.5f; val bend = an + (hash(i, 23) - 0.5f) * 0.9f
            c.drawLine(cx, cy, mx, my, line); line.strokeWidth = h * 0.002f; c.drawLine(mx, my, mx + cos(bend) * len * 0.45f, my + sin(bend) * len * 0.38f, line)
        }
        fill.color = grey(6); path.rewind()
        for (i in 0 until 18) { val an = i / 18f * 6.2832f; val q = r * (0.86f + 0.24f * hash(i, 24)); if (i == 0) path.moveTo(cx + cos(an) * q, cy + sin(an) * q * 0.8f) else path.lineTo(cx + cos(an) * q, cy + sin(an) * q * 0.8f) }
        path.close(); c.drawPath(path, fill)
        // Two breaths.
        for ((k, at) in floatArrayOf(Bell.FIRST, Bell.SECOND).withIndex()) {
            val b = e - at; if (b < 0f || b > 5f) continue
            val a = minOf(1f, b * 2.2f) * (1f - b / 5f)
            for (i in 0 until 9) {
                val s = h * (0.012f + 0.022f * b * (0.6f + 0.5f * hash(i, 31)))
                halo(c, cx + (if (k == 0) -0.02f else 0.022f) * h + (hash(i, 32 + k) - 0.5f) * h * 0.05f * (1 + b) + b * h * 0.012f, cy - b * h * 0.022f + (hash(i, 34 + k) - 0.5f) * h * 0.035f * (1 + b), s * 2.1f, 0.6f * a)
            }
        }
        if (e > Bell.CUT) { fill.color = grey(0); c.drawRect(0f, 0f, w, h, fill) }
    }

    // ---- the Ice ----

    private fun underIce(c: Canvas, a: IceAct) {
        // Light comes down through the sheet, most of all where it is thin.
        var i = Math.floor((left - 3f) / 2.6).toInt()
        while (i * 2.6f < right + 3f) { val x = i * 2.6f; halo(c, x, Ice.at(x) + 0.2f, 3f, 0.24f); i++ }
        val m = (Ice.HOLE_X0 + Ice.HOLE_X1) / 2
        halo(c, m, 1.7f, 4.5f, 0.4f + 0.1f * sin(t * 1.3f)); halo(c, m, 2f, 2.4f, 0.3f)
        if (!a.broken) halo(c, a.walkerX, Ice.at(a.walkerX) + 0.1f, 3.2f, 0.75f)
        catfish(c, a.cat)
    }

    private fun iceSheet(c: Canvas, world: World, a: IceAct) {
        val x0 = Ice.HOLE_X0; val x1 = Ice.HOLE_X1
        for (k in masonry) if (k.x1 > left - 1f && k.x0 < right + 1f) {
            c.save(); c.clipPath(k.path)
            fill.color = grey(150); c.drawRect(left - 1f, Ice.TOP, right + 1f, 6f, fill)
            for ((wd, al) in SHEEN) { line.color = grey(250, al); line.strokeWidth = wd; c.drawPath(k.path, line) }
            line.color = grey(70, 0.45f); line.strokeWidth = 0.025f
            var i = Math.floor(left / 1.7).toInt()
            while (i * 1.7f < right + 1f) {
                val x = i * 1.7f + hash(i, 1); val y = Ice.TOP + hash(i, 2) * 1.6f; val l = 0.5f + hash(i, 3) * 1.6f
                c.drawLine(x, y, x + (hash(i, 4) - 0.5f) * 2.4f, y + l, line); c.drawLine(x, y + l * 0.4f, x + 0.5f, y + l * 0.55f, line); i++
            }
            c.restore()
            line.color = grey(255, 0.95f); line.strokeWidth = 0.05f; c.drawPath(k.path, line)
        }
        // The thin place, whole or broken.
        if (right > x0 - 1f && left < x1 + 1f) {
            if (a.hole < 0f) {
                fill.color = grey(if (a.broken) 205 else 232); c.drawRect(x0, Ice.TOP, x1, 1.6f, fill)
                line.color = grey(90, 0.6f); line.strokeWidth = 0.03f
                for (i in 0..7) { val g = i * 0.785f + 0.3f; val l = 0.7f + hash(i, 9); c.drawLine(x0 + 2f, 0.5f, x0 + 2f + cos(g) * l * 1.2f, 0.5f + sin(g) * l * 0.8f, line) }
            } else {
                fill.color = grey(225, 0.3f); c.drawRect(x0, Ice.TOP, x1, Ice.HOLE_LEVEL, fill)
                fill.color = grey(245)
                for (i in 0..5) {
                    val x = x0 + 0.4f + i * 0.62f; val y = Ice.HOLE_LEVEL + sin(t * 1.7f + i * 1.9f) * 0.08f; val s = 0.22f + hash(i, 5) * 0.2f; val e = sin(t + i) * 0.1f
                    path.rewind(); path.moveTo(x - s, y - 0.05f - e); path.lineTo(x + s * 0.7f, y - 0.12f + e); path.lineTo(x + s, y + 0.08f + e); path.lineTo(x - s * 0.6f, y + 0.14f - e); path.close(); c.drawPath(path, fill)
                }
            }
        }
        // Teeth of ice, each holding back a bead of air.
        for ((i, x) in Ice.teeth.withIndex()) if (!a.scraped[i] && x > left - 1f && x < right + 1f) {
            val y = Ice.at(x)
            path.rewind(); path.moveTo(x - 0.34f, y - 0.2f); path.lineTo(x - 0.13f, y + 0.45f); path.lineTo(x, y + 0.72f); path.lineTo(x + 0.13f, y + 0.45f); path.lineTo(x + 0.34f, y - 0.2f); path.close()
            fill.color = grey(238); c.drawPath(path, fill)
            line.color = grey(80, 0.5f); line.strokeWidth = 0.025f; c.drawLine(x + 0.03f, y, x, y + 0.5f, line)
        }
        if (top < Ice.TOP) walker(c, a)
        fill.color = black
    }

    /** Somebody on the ice, searching with a lantern. */
    private fun walker(c: Canvas, a: IceAct) {
        val g = Ice.TOP
        if (a.broken) {
            val x = Ice.HOLE_X1 + 1.6f
            halo(c, x, g - 0.25f, 2.4f, 0.7f); lantern(c, x, g - 0.5f); return
        }
        val x = a.walkerX; if (x < left - 4f || x > right + 4f) return
        val f = if (a.walkerV < -0.1f) -1f else 1f; val k = a.kneel * 0.55f
        val step = sin(x * 3.6f) * minOf(1f, abs(a.walkerV)) * 0.32f
        val hip = g - 0.85f + k
        halo(c, x + f * 0.6f, g - 0.75f + k * 0.6f, 3.4f, 0.8f)
        line.color = black; line.strokeWidth = 0.17f
        c.drawLine(x, hip, x + step, g - 0.05f, line); c.drawLine(x, hip, x - step - f * k * 0.7f, g - 0.05f, line)
        path.rewind(); path.moveTo(x - 0.32f, hip + 0.2f); path.lineTo(x - 0.17f, hip - 0.72f); path.lineTo(x + 0.17f, hip - 0.72f); path.lineTo(x + 0.32f, hip + 0.2f); path.close()
        fill.color = black; c.drawPath(path, fill); c.drawCircle(x + f * 0.05f + f * k * 0.2f, hip - 0.9f, 0.2f, fill); c.drawRect(x - 0.24f + f * k * 0.2f, hip - 1.04f, x + 0.28f + f * k * 0.2f, hip - 0.97f, fill)
        line.strokeWidth = 0.1f; c.drawLine(x, hip - 0.6f, x + f * 0.6f, hip - 0.35f, line)
        lantern(c, x + f * 0.6f, hip - 0.3f)
    }

    private fun lantern(c: Canvas, x: Float, y: Float) {
        fill.color = grey(255); c.drawRect(x - 0.1f, y + 0.12f, x + 0.1f, y + 0.4f, fill)
        line.color = black; line.strokeWidth = 0.04f; c.drawRect(x - 0.12f, y + 0.1f, x + 0.12f, y + 0.42f, line); c.drawArc(x - 0.1f, y - 0.04f, x + 0.1f, y + 0.22f, 180f, 180f, false, line)
    }

    /** The church, far down. */
    private fun bellFar(c: Canvas, world: World) {
        val e = world.level.endX
        if (right < e - 4f) return
        val x = e + 15f + (camX - e) * 0.15f
        halo(c, x, 15f, 16f, 0.4f)
        fill.color = grey(7, 0.85f)
        path.rewind(); path.moveTo(x - 2f, 60f); path.lineTo(x - 1.7f, 13f); path.lineTo(x - 2.1f, 13f); path.lineTo(x, 6.5f); path.lineTo(x + 2.1f, 13f); path.lineTo(x + 1.7f, 13f); path.lineTo(x + 2f, 19f)
        path.lineTo(x + 7f, 16.5f); path.lineTo(x + 13f, 20f); path.lineTo(x + 13f, 60f); path.close(); c.drawPath(path, fill)
        line.color = grey(7, 0.85f); line.strokeWidth = 0.14f; c.drawLine(x, 5f, x, 7f, line); c.drawLine(x - 0.45f, 5.6f, x + 0.45f, 5.6f, line)
        fill.color = grey(225, 0.4f); c.drawRect(x - 0.6f, 14.6f, x + 0.6f, 16.6f, fill); c.drawCircle(x, 14.6f, 0.6f, fill)
    }

    private val SHEEN = arrayOf(1.9f to 0.14f, 1.1f to 0.2f, 0.5f to 0.35f)

    // ---- the Dam ----

    private fun dam(c: Canvas, world: World, a: DamAct) {
        // The intakes all look alike, but what drifts in the water goes into the ones that pull.
        for (q in Dam.intakes) if (q[1] > left && q[0] < right) for (dir in intArrayOf(1, -1)) {
            if (q[2] == (if (dir == 1) 2f else 1f)) continue
            val far = if (q[2] == 3f) 2.2f else 4.2f; val end = if (dir == 1) 12.8f else 5.2f
            for (k in 0 until 26) {
                var p = hash(k, 41) + t * (0.35f + 0.25f * hash(k, 42)); p -= Math.floor(p.toDouble()).toFloat()
                val x = q[0] + 0.2f + hash(k, 43) * (q[1] - q[0] - 0.4f); val y = end - dir * far * (1f - p * p); val len = 0.1f + 0.55f * p
                line.color = grey(225, 0.6f * p); line.strokeWidth = 0.035f; c.drawLine(x, y, x, y - dir * len, line)
            }
        }
        for (q in Dam.intakes) if (q[1] > left && q[0] < right) for (roof in 0..1) {
            val y0 = if (roof == 1) 4.75f else 12.8f; val y1 = y0 + 0.45f
            fill.color = black; c.drawRect(q[0] - 0.2f, y0, q[1] + 0.2f, y1, fill)
            line.color = grey(130, 0.6f); line.strokeWidth = 0.06f
            var x = q[0] + 0.1f
            while (x < q[1]) { c.drawLine(x, y0 + 0.06f, x, y1 - 0.03f, line); x += 0.3f }
            val e = if (roof == 1) y1 else y0
            line.color = grey(150, 0.6f); c.drawLine(q[0] - 0.2f, e, q[1] + 0.2f, e, line)
        }
        if (left < 61f && right > 40f) {
            // The hook, the blades and what is caught in them.
            line.color = black; line.strokeWidth = 0.09f
            c.drawLine(Dam.HOOK_X, 6.9f, Dam.HOOK_X, 8.3f, line); c.drawArc(Dam.HOOK_X - 0.36f, 8f, Dam.HOOK_X, 8.5f, 0f, 170f, false, line)
            val x = Dam.TURBINE_X; val cy = 9.5f
            halo(c, x + 2.4f, cy, 3f, 0.3f)
            fill.color = black
            c.drawRect(x - 1f, 6.9f, x + 1f, 7.35f, fill); c.drawRect(x - 1f, 11.7f, x + 1f, 12.2f, fill)
            for (k in 0 until 5) {
                val g = a.angle + k * 1.2566f; val s = sin(g); val co = kotlin.math.cos(g)
                path.rewind(); path.moveTo(x - 0.12f, cy); path.lineTo(x - 0.1f + s * 0.42f, cy + co * 2.2f); path.lineTo(x + 0.22f + s * 0.42f, cy + co * 2.2f); path.lineTo(x + 0.12f, cy); path.close()
                c.drawPath(path, fill)
                line.color = grey(150, 0.25f + 0.25f * s); line.strokeWidth = 0.03f; c.drawLine(x + 0.12f, cy, x + 0.22f + s * 0.42f, cy + co * 2.2f, line)
            }
            c.drawOval(x - 0.65f, cy - 0.42f, x + 0.5f, cy + 0.42f, fill); c.drawRect(x + 0.4f, cy - 0.14f, x + 1.6f, cy + 0.14f, fill); c.drawRect(x + 1.35f, 6.9f, x + 1.6f, 12.1f, fill)
            if (a.straw != DamAct.Straw.GONE) straw(c, a)
        }
        if (left < 92f && right > 74f) diver(c, world, a)
        // The shaft: air above, water climbing, and the beams.
        if (right > Dam.SHAFT_X0 && left < Dam.SHAFT_X1) {
            val lv = world.level.pockets[3].level
            fill.color = grey(200, 0.1f); c.drawRect(Dam.SHAFT_X0, 0f, Dam.SHAFT_X1, lv, fill)
            for (k in 0..2) { fill.color = grey(255, 0.05f); c.drawRect(Dam.SHAFT_X0 + 1f + k * 0.8f, 0f, Dam.SHAFT_X1 - 1f - k * 0.8f, lv, fill) }
            for (i in a.beamY.indices) {
                val y = a.beamY[i]; if (y < -5f || y > 24f) continue
                val x0 = if (Dam.beamSide[i] == 0) Dam.SHAFT_X0 else Dam.SHAFT_X1 - 4f
                if (y <= 0.31f) {
                    // Dust shows which side comes down.
                    for (k in 0 until 26) {
                        var f = hash(k, i) + t * (0.5f + 0.3f * hash(k, 7)); f -= Math.floor(f.toDouble()).toFloat()
                        fill.color = grey(240, 0.75f * (1f - f)); c.drawCircle(x0 + hash(k, 3) * 4f, lv * f, 0.03f + 0.03f * hash(k, 5), fill)
                    }
                } else {
                    fill.color = black; c.drawRect(x0, y - 0.3f, x0 + 4f, y + 0.3f, fill)
                    line.color = grey(140, 0.6f); line.strokeWidth = 0.04f; c.drawLine(x0, y - 0.3f, x0 + 4f, y - 0.3f, line); c.drawLine(x0, y + 0.12f, x0 + 4f, y + 0.12f, line)
                }
            }
        }
    }

    private fun straw(c: Canvas, a: DamAct) {
        val jam = a.straw == DamAct.Straw.JAM
        c.save(); c.translate(a.sx, a.sy + (if (jam) sin(t * 60f) * 0.03f * (1f + a.strawT * 0.3f) else 0f))
        c.rotate(if (jam) 24f else sin(t * 0.8f) * 9f)
        line.color = black; line.strokeWidth = 0.13f
        c.drawLine(0f, -1.1f, 0f, 1.4f, line); c.drawLine(-0.85f, -0.35f, 0.85f, -0.35f, line)
        fill.color = black
        path.rewind(); path.moveTo(-0.7f, -0.5f); path.lineTo(0.7f, -0.5f); path.lineTo(0.62f, -0.1f); path.lineTo(0.3f, -0.15f)
        for (k in 0..4) path.lineTo(0.42f - k * 0.21f, 0.75f + (if (k % 2 == 0) 0.25f else 0f) + sin(t * 2f + k) * 0.06f)
        path.lineTo(-0.3f, -0.15f); path.lineTo(-0.62f, -0.1f); path.close(); c.drawPath(path, fill)
        c.drawCircle(0f, -0.82f, 0.25f, fill); c.drawRect(-0.42f, -1.06f, 0.42f, -0.98f, fill); c.drawRect(-0.22f, -1.35f, 0.22f, -1f, fill)
        fill.color = grey(190, 0.7f); c.drawCircle(-0.08f, -0.83f, 0.035f, fill); c.drawCircle(0.1f, -0.83f, 0.035f, fill)
        if (jam && a.strawT > DamCrack) { line.color = grey(230, 0.8f); line.strokeWidth = 0.03f; c.drawLine(-0.07f, 0.9f, 0.06f, 1f, line); if (a.strawT > DamCrack * 2) c.drawLine(-0.07f, 0.55f, 0.07f, 0.68f, line) }
        c.restore()
    }

    private val DamCrack = Dam.JAM / 3f

    private fun diver(c: Canvas, world: World, a: DamAct) {
        val x = Dam.SUIT_X; val g = 13f; val s = a.stand
        // Folded over its boots when empty, a tall swollen figure when full.
        val hipY = g - 0.7f - 0.75f * s; val chestY = hipY - 0.45f - 0.8f * s; val lean = (1f - s) * 0.75f
        val headX = x - lean * 1.3f; val headY = chestY - 0.35f - 0.25f * s; val fat = 0.24f + 0.2f * s
        // The torn hose, from the roof down to its funnel.
        line.color = black; line.strokeWidth = 0.14f
        path.rewind(); path.moveTo(headX, headY - 0.3f); path.cubicTo(headX, 7.6f, x - 1.6f, 7f, Dam.HOSE_X + 2.2f, 7.25f); path.quadTo(Dam.HOSE_X + 0.4f, 7.3f, Dam.HOSE_X, Dam.HOSE_Y - 0.55f); c.drawPath(path, line)
        val full = (a.air / Dam.SUIT_AIR).coerceIn(0f, 1f)
        halo(c, Dam.HOSE_X, Dam.HOSE_Y, 1.3f, 0.35f + 0.35f * full)
        fill.color = black
        path.rewind(); path.moveTo(Dam.HOSE_X - 0.1f, Dam.HOSE_Y - 0.65f); path.lineTo(Dam.HOSE_X - 0.75f, Dam.HOSE_Y); path.lineTo(Dam.HOSE_X + 0.75f, Dam.HOSE_Y); path.lineTo(Dam.HOSE_X + 0.1f, Dam.HOSE_Y - 0.65f); path.close(); c.drawPath(path, fill)
        line.color = grey(200, 0.7f); line.strokeWidth = 0.045f; c.drawLine(Dam.HOSE_X - 0.75f, Dam.HOSE_Y, Dam.HOSE_X + 0.75f, Dam.HOSE_Y, line)
        // The gate and its chain.
        val gy = a.gate * 4.5f
        fill.color = black; c.drawRect(Dam.GATE_X - 0.3f, 6.5f - gy, Dam.GATE_X + 0.3f, 13.2f - gy, fill)
        line.color = grey(90, 0.7f); line.strokeWidth = 0.05f
        for (k in 0..5) if (7.4f + k - gy > 7f) c.drawLine(Dam.GATE_X - 0.3f, 7.4f + k - gy, Dam.GATE_X + 0.3f, 7.4f + k - gy, line)
        halo(c, headX, chestY, 2.2f, 0.25f + 0.3f * s)
        // Legs and boots.
        line.color = black; line.strokeWidth = fat * 1.5f
        c.drawLine(x - 0.3f, g - 0.2f, x - 0.2f - lean * 0.3f, hipY, line); c.drawLine(x + 0.35f, g - 0.2f, x + 0.15f - lean * 0.3f, hipY, line)
        fill.color = black; c.drawRect(x - 0.7f, g - 0.28f, x - 0.05f, g + 0.05f, fill); c.drawRect(x + 0.1f, g - 0.28f, x + 0.75f, g + 0.05f, fill)
        // Body.
        path.rewind(); path.moveTo(x - 0.45f - lean * 0.3f - fat * 0.5f, hipY + 0.15f); path.quadTo(headX - 0.55f - fat, (hipY + chestY) / 2, headX - 0.38f, chestY - 0.12f); path.lineTo(headX + 0.38f, chestY - 0.12f)
        path.quadTo(headX + 0.55f + fat, (hipY + chestY) / 2, x + 0.4f - lean * 0.3f + fat * 0.5f, hipY + 0.15f); path.close(); c.drawPath(path, fill)
        // Arms: one on the chain, one that may lift.
        val up = if (a.wave > 0.8f) minOf(1f, (a.wave - 0.8f) / 1.5f) * (1f - ((a.wave - 7f) / 2f).coerceIn(0f, 1f)) else 0f
        val hx = x + 1f; val hy = chestY + 0.75f - 0.55f * s
        line.color = black; line.strokeWidth = fat
        c.drawLine(headX + 0.4f, chestY + 0.05f, hx, hy, line)
        val wx = headX - 0.75f - 0.25f * up; val wy = chestY + 0.95f - 2.1f * up
        c.drawLine(headX - 0.4f, chestY + 0.05f, headX - 0.85f, chestY + 0.45f - 0.4f * up, line); c.drawLine(headX - 0.85f, chestY + 0.45f - 0.4f * up, wx + sin(t * 1.6f) * 0.12f * up, wy, line)
        line.strokeWidth = 0.06f; line.color = grey(70)
        path.rewind(); path.moveTo(hx, hy); path.quadTo((hx + Dam.GATE_X) / 2, maxOf(hy, 12.4f - gy) + 0.7f * (1f - s), Dam.GATE_X - 0.25f, 12.4f - gy); c.drawPath(path, line)
        // Helmet with its three windows.
        fill.color = black; c.drawCircle(headX, headY, 0.46f, fill); c.drawRect(headX - 0.42f, headY + 0.28f, headX + 0.42f, headY + 0.5f, fill)
        fill.color = grey(235, 0.12f + 0.75f * full); c.drawCircle(headX - 0.1f, headY - 0.02f, 0.2f, fill); c.drawOval(headX + 0.24f, headY - 0.13f, headX + 0.38f, headY + 0.13f, fill)
        line.color = black; line.strokeWidth = 0.035f; c.drawLine(headX - 0.1f, headY - 0.22f, headX - 0.1f, headY + 0.18f, line); c.drawLine(headX - 0.3f, headY - 0.02f, headX + 0.1f, headY - 0.02f, line)
    }

    /** It looked like the surface. */
    private fun iceLid(c: Canvas, world: World, a: DamAct) {
        if (top > 1f || right < Dam.SHAFT_X0 || left > Dam.SHAFT_X1) return
        val x0 = Dam.SHAFT_X0; val x1 = Dam.SHAFT_X1
        fill.color = grey(212); c.drawRect(x0, -0.75f, x1, 0.02f, fill)
        fill.color = grey(150, 0.6f); c.drawRect(x0, -4f, x1, -0.75f, fill)
        for (k in 0..3) { fill.color = grey(255, 0.12f); c.drawRect(x0, -0.05f, x1, 0.5f + k * 0.6f, fill) }
        line.color = grey(90, 0.6f); line.strokeWidth = 0.025f
        for (k in 0..6) { val x = x0 + 0.6f + k * 1.15f; c.drawLine(x, 0f, x + (hash(k, 1) - 0.5f) * 1.6f, -0.7f, line); c.drawLine(x + 0.2f, -0.35f, x + 0.9f * hash(k, 2), -0.1f, line) }
        line.color = grey(255, 0.9f); line.strokeWidth = 0.05f; c.drawLine(x0, 0.02f, x1, 0.02f, line)
    }

    // ---- the Orchard ----

    private fun terraces(c: Canvas, world: World, x0: Float, x1: Float) {
        var x = x0; var i = 0
        while (x < x1) {
            val s = Random(i * 5L + 1); val y = world.level.ground.at(x); val hgt = 1.3f + s.nextFloat() * 1.5f; val wd = 1.6f + s.nextFloat() * 1.4f
            fill.color = grey(12, 0.72f)
            var row = 0
            while (row * 0.34f < hgt) { val o = s.nextFloat() * 0.2f; c.drawRoundRect(x + o, y - row * 0.34f - 0.32f, x + wd - o * 0.7f, y - row * 0.34f + 0.05f, 0.09f, 0.09f, fill); row++ }
            x += 3.6f + s.nextFloat() * 2.5f; i++
        }
    }

    private fun orchard(c: Canvas, world: World, a: OrchardAct) {
        // Apples and the thin trees that hold them down.
        for ((i, p) in a.apples.withIndex()) {
            val hx = Orchard.apples[i][0]; val hy = Orchard.apples[i][1]
            if (hx > left - 3f && hx < right + 3f) {
                val g = world.level.ground.at(hx + 0.7f)
                line.color = black; line.strokeWidth = 0.13f
                path.rewind(); path.moveTo(hx + 0.7f, g + 0.1f); path.cubicTo(hx + 0.5f, g - 1f, hx - 0.5f, hy + 1.6f, hx, hy + 0.42f); c.drawPath(path, line)
                line.strokeWidth = 0.045f
                c.drawLine(hx, hy + 0.42f, hx, hy + 0.12f, line)
                for (k in 0..3) c.drawLine(hx - 0.1f + k * 0.08f, hy + 0.9f + k * 0.4f, hx + (if (k % 2 == 0) 0.7f else -0.75f), hy + 0.25f + k * 0.42f, line)
            }
            if (p.x < left - 1f || p.x > right + 1f || (p.state == Apple.NET && a.door >= 1f)) continue
            val lift = if (p.state == Apple.NET) netRise(a) else 0f
            val ax = if (p.state == Apple.NET) 37.2f + i * 0.33f else p.x
            val ay = (if (p.state == Apple.NET) 3.55f - (i % 2) * 0.12f else p.y) - lift
            if (p.state != Apple.NET) halo(c, ax, ay, 0.75f, 0.4f)
            fill.color = grey(205); c.drawCircle(ax, ay, 0.17f, fill)
            fill.color = grey(250); c.drawCircle(ax - 0.05f, ay - 0.06f, 0.055f, fill)
            line.color = black; line.strokeWidth = 0.03f; c.drawLine(ax, ay + 0.15f, ax + 0.03f, ay + 0.27f, line)
        }
        if (left < 45f && right > 30f) {
            val up = netRise(a)
            val nx0 = Orchard.NET_X0; val nx1 = Orchard.NET_X1; val mid = (nx0 + nx1) / 2
            line.color = grey(10, 0.9f); line.strokeWidth = 0.035f
            path.rewind()
            fun ny(f: Float) = 4.5f - up - sin(f * PI.toFloat()) * 1.25f + sin(t * 0.8f + f * 5f) * 0.05f
            for (k in 0..22) { val f = k / 22f; if (k == 0) path.moveTo(nx0, ny(0f)) else path.lineTo(nx0 + (nx1 - nx0) * f, ny(f)) }
            for (k in 0..21) { val f = k / 22f; val x = nx0 + (nx1 - nx0) * f
                path.moveTo(x, ny(f)); path.lineTo(x + 0.25f, ny(f) + 0.4f); path.moveTo(x + 0.39f, ny(f + 1 / 22f)); path.lineTo(x + 0.1f, ny(f + 1 / 22f) + 0.4f) }
            c.drawPath(path, line)
            val e = a.door * a.door * (3 - 2 * a.door)
            val dx = 39.5f; val dy = 9f - e * 3.6f
            line.strokeWidth = 0.05f
            c.drawLine(nx0, ny(0f), dx, dy - 0.25f, line); c.drawLine(nx1, ny(1f), dx, dy - 0.25f, line); c.drawLine(mid, ny(0.5f), dx, dy - 0.25f, line)
            c.save(); c.rotate(-78f * e + (if (e in 0.01f..0.99f || e == 1f) sin(t) * 3f else 0f), dx, dy)
            fill.color = black
            for (k in 0..5) c.drawRect(dx - 1.9f + k * 0.63f, dy - 0.1f, dx - 1.31f + k * 0.63f, dy + 0.17f, fill)
            c.drawRect(dx - 1.75f, dy - 0.17f, dx + 1.75f, dy - 0.05f, fill)
            line.strokeWidth = 0.06f; c.drawCircle(dx, dy - 0.25f, 0.15f, line)
            c.restore()
        }
        wall(c, world, a)
        if (a.cat.mood != Catfish.Mood.GONE && a.cat.x > left - 6f && a.cat.x < right + 14f) catfish(c, a.cat)
    }

    private fun netRise(a: OrchardAct) = a.door * a.door * (3 - 2 * a.door) * 3f + a.netted * 0.2f + (if (a.netted in 1..3) sin(t * 2.3f) * 0.03f * a.netted else 0f)

    private fun wall(c: Canvas, world: World, a: OrchardAct) {
        val x = Orchard.WALL_X
        if (x > right + 4f || x < left - 12f) return
        val since = a.sinceBreak
        for (row in 0 until 17) for (k in 0..2) {
            val s = hash(row * 3 + k, 7)
            val sx = x + 0.22f + k * 0.46f + (row % 2) * 0.12f; val sy = 11.3f - row * 0.38f
            fill.color = black
            if (!a.wallBroken) c.drawOval(sx - 0.31f, sy - 0.22f, sx + 0.31f, sy + 0.23f, fill)
            else {
                val fly = minOf(since, 6f)
                val px = sx + (2f + s * 9f) * (1 - exp(-fly * 1.6f)); val floor = world.level.ground.at(px) - 0.1f
                val py = minOf(floor, sy + fly * fly * (0.5f + s))
                c.drawOval(px - 0.3f, py - 0.21f, px + 0.3f, py + 0.22f, fill)
            }
        }
    }

    private val girth = floatArrayOf(0.5f, 0.86f, 1.08f, 1.12f, 1.05f, 0.95f, 0.83f, 0.7f, 0.57f, 0.45f, 0.34f, 0.24f, 0.16f)

    private fun catfish(c: Canvas, f: Catfish) {
        val v = hypot(f.vx, f.vy) * (if (f.mood == Catfish.Mood.REST || f.mood == Catfish.Mood.ALERT) 0f else 1f)
        val amp = 0.05f + minOf(0.1f, v * 0.012f); val rate = 1.1f + v * 0.9f
        val breath = 1f + sin(t * 1.2f) * 0.025f
        fun sx(i: Int) = f.x + f.face * 0.8f - f.face * i * 0.78f
        fun sy(i: Int) = f.y + sin(t * rate - i * 0.55f) * amp * i + 0.1f
        halo(c, f.x - f.face * 2.5f, f.y - 0.5f, 7f, 0.34f)
        // What it hears: rings from the breath to its head.
        if (f.alarm > 0.02f && (f.mood == Catfish.Mood.REST || f.mood == Catfish.Mood.ALERT)) {
            val far = hypot(f.x - f.tx, f.y - f.ty)
            for (k in 0..3) { var q = t * 0.9f + k * 0.25f; q -= Math.floor(q.toDouble()).toFloat(); line.color = grey(235, 0.6f * f.alarm * (1f - q * 0.7f)); line.strokeWidth = 0.05f; c.drawCircle(f.tx, f.ty, 0.5f + q * far, line) }
        }
        fill.color = black
        path.rewind(); path.moveTo(sx(0) + f.face * 0.25f, sy(0) + 0.1f)
        for (i in girth.indices) path.lineTo(sx(i), sy(i) - girth[i] * breath * 0.92f)
        val l = girth.size - 1
        val tail = sin(t * rate - l * 0.55f - 0.8f) * amp * l * 1.4f
        path.lineTo(sx(l) - f.face * 1.3f, f.y - 0.75f + tail); path.quadTo(sx(l) - f.face * 1.0f, f.y + tail, sx(l) - f.face * 1.35f, f.y + 0.85f + tail)
        for (i in girth.indices.reversed()) path.lineTo(sx(i), sy(i) + girth[i] * breath * 0.8f)
        path.close(); c.drawPath(path, fill)
        // Fins
        path.rewind(); path.moveTo(sx(3), sy(3) - 0.9f); path.lineTo(sx(4), sy(4) - 1.6f); path.lineTo(sx(5), sy(5) - 0.8f); path.close()
        path.moveTo(sx(2), sy(2) + 0.6f); path.quadTo(sx(3), sy(3) + 1.7f + sin(t) * 0.1f, sx(4), sy(4) + 1.35f); path.lineTo(sx(4), sy(4) + 0.6f); path.close()
        c.drawPath(path, fill)
        // Mouth and one blind eye
        val gape = if (f.mood == Catfish.Mood.CHARGE) 0.34f else 0.03f + 0.05f * f.alarm
        fill.color = grey(150, 0.35f + 0.4f * f.alarm)
        path.rewind(); path.moveTo(sx(0) + f.face * 0.24f, sy(0) + 0.1f - gape); path.lineTo(sx(1) + f.face * 0.1f, sy(1) + 0.2f); path.lineTo(sx(0) + f.face * 0.14f, sy(0) + 0.14f + gape); path.close(); c.drawPath(path, fill)
        fill.color = grey(225, 0.35f + 0.5f * f.alarm); c.drawCircle(sx(1), sy(1) - 0.38f, 0.065f, fill)
        // Whiskers rise when it hears something.
        line.color = black
        for (k in 0..3) {
            val up = (if (k < 2) -1f else 0.65f) * (0.45f + f.alarm * 0.8f)
            val len = if (k < 2) 3f else 1.7f
            val q = sin(t * (1f + f.alarm * 9f) + k) * (0.18f + 0.1f * f.alarm)
            line.strokeWidth = 0.07f
            path.rewind(); path.moveTo(sx(0), sy(0) + (if (k < 2) -0.15f else 0.3f))
            path.quadTo(sx(0) + f.face * len * 0.5f, sy(0) + up * 1.2f + q, sx(0) + f.face * (len + k * 0.25f), sy(0) + up * 0.7f + 0.35f - q * 1.6f)
            c.drawPath(path, line)
        }
    }

    private fun post(c: Canvas, world: World, fade: Float, dim: Float) {
        val low = if (world.ended >= 0f) 0f else 1f - (world.child.lungs / (World.LUNGS * 0.5f)).coerceIn(0f, 1f)
        val beat = if (low > 0f) sin(t * (5f + low * 4f)) * 0.03f * low else 0f
        val deadK = if (world.dead >= 0f) (world.dead / 1.5f).coerceIn(0f, 1f) else 0f
        val r = hypot(w, h) * (0.62f - 0.3f * low - 0.3f * deadK + beat)
        val cx = (world.child.x - left) * scale; val cy = (world.child.y - top) * scale
        val pull = low.coerceAtLeast(deadK)
        darkMatrix.setScale(r, r); darkMatrix.postTranslate(w / 2 + (cx - w / 2) * pull, h / 2 + (cy - h / 2) * pull)
        darkShader.setLocalMatrix(darkMatrix); dark.shader = darkShader
        c.drawRect(0f, 0f, w, h, dark)
        grainMatrix.setScale(2f, 2f); grainMatrix.postTranslate(rnd.nextInt(512).toFloat(), rnd.nextInt(512).toFloat())
        grain.shader.setLocalMatrix(grainMatrix)
        c.drawRect(0f, 0f, w, h, grain)
        (world.act as? BellAct)?.let { ending(c, world) }
        // The sun comes up.
        if (world.act is DrainAct && world.ended > 9f) { fill.color = grey(255, 0.85f * ((world.ended - 9f) / 11f).coerceIn(0f, 1f)); c.drawRect(0f, 0f, w, h, fill) }
        val f = maxOf(fade, dim, if (world.dead > 1.4f) (world.dead - 1.4f) else 0f)
        if (f > 0f) { fill.color = grey(0, f); c.drawRect(0f, 0f, w, h, fill) }
    }
}
