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
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.zepinto.apneia.sim.Bubble
import com.zepinto.apneia.sim.Profile
import com.zepinto.apneia.sim.PropKind
import com.zepinto.apneia.sim.Refill
import com.zepinto.apneia.sim.Solid
import com.zepinto.apneia.sim.Tangle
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
class Painter {
    var camX = 3f
    var camY = -1f
    /** Metres of world from top to bottom of the screen. */
    var viewH = 9.5f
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
    private val black = Color.rgb(4, 4, 4)
    private fun grey(v: Int, a: Float = 1f) = Color.argb((a.coerceIn(0f, 1f) * 255).toInt(), v, v, v)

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

    private class Layer(val bmp: Bitmap, val par: Float, val wide: Float, val tall: Float, val alpha: Float)

    private fun layer(seed: Int, par: Float, blur: Float, alpha: Float, front: Boolean): Layer {
        val wide = 44f; val tall = 22f; val px = 18f
        val b = Bitmap.createBitmap((wide * px).toInt(), (tall * px).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(px, px)
        val r = Random(seed.toLong())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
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
        return Layer(b, par, wide, tall, alpha)
    }

    private val back = listOf(layer(3, 0.25f, 0.5f, 0.20f, false), layer(8, 0.45f, 0.28f, 0.34f, false), layer(21, 0.7f, 0.14f, 0.5f, false))
    private val front = layer(5, 1.35f, 0.6f, 0.75f, true)

    private fun drawLayer(c: Canvas, l: Layer, floor: Float, deepen: Float, strength: Float = 1f) {
        tile.alpha = (l.alpha * strength * 255).toInt()
        fill.color = grey(0, l.alpha * strength)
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

    private fun build(world: World) {
        val lv = world.level
        built = lv
        chunks.clear(); blades.clear(); trees.clear()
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
                if (flat && clump > -0.4f) blades += Blade(x, y, (if (down) 0.25f else 0.2f) + r.nextFloat() * (if (y < 0f) 0.25f else 0.55f + 0.2f * clump),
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

    // ---- the Child ----

    private var ang = -1.57f
    private var kick = 0f
    private val scarfX = FloatArray(8)
    private val scarfY = FloatArray(8)
    private var scarfReady = false

    private class Mote(var x: Float, var y: Float, val z: Float, val s: Float)
    private val motes = Random(4).let { r -> List(110) { Mote(r.nextFloat() * 30f, r.nextFloat() * 14f, 0.5f + r.nextFloat(), 0.012f + r.nextFloat() * 0.03f) } }
    private class Bead(var x: Float, var y: Float, var r: Float, var life: Float)
    private val beads = ArrayList<Bead>()
    private val rnd = Random(9)

    fun reset(world: World) {
        camX = world.child.x + 2f; camY = world.child.y - 0.6f
        scarfReady = false; beads.clear()
    }

    fun puff(x: Float, y: Float, n: Int) { repeat(n) { beads += Bead(x + (rnd.nextFloat() - 0.5f) * 0.5f, y + (rnd.nextFloat() - 0.5f) * 0.5f, 0.02f + rnd.nextFloat() * 0.05f, 2.5f) } }

    fun update(world: World, dt: Float) {
        t += dt
        val ch = world.child
        val ending = world.ended
        val wantH = if (ending >= 0f) 22f else 9.5f
        viewH += (wantH - viewH) * (1 - exp(-dt * (if (ending >= 0f) 0.35f else 2f)))
        val k = 1 - exp(-dt * 1.9f)
        camX += (ch.x + ch.facing * 1.1f + ch.vx * 0.7f + (if (ending >= 0f) 7f else 0f) - camX) * k
        camY += (ch.y - 0.2f + ch.vy * 0.5f + (if (ending >= 0f) 6f else 0f) - camY) * k

        val speed = hypot(ch.vx, ch.vy)
        val target = when {
            ch.onLand -> -1.57f
            speed > 0.35f && world.dead < 0f -> atan2(ch.vy, ch.vx)
            world.dead >= 0f -> 0.6f
            else -> -1.57f + ch.facing * 0.35f
        }
        var d = target - ang
        while (d > PI) d -= (2 * PI).toFloat()
        while (d < -PI) d += (2 * PI).toFloat()
        ang += d * (1 - exp(-dt * (if (speed > 0.35f || ch.onLand) 6f else 1.8f)))
        kick += dt * (if (world.dead >= 0f) 0.3f else 1.6f + speed * 3.4f)

        if (beads.size < 160) {
            for (v in world.vessels) if (v.fill < 1f && v.refill == Refill.VENT && rnd.nextFloat() < dt * 14f) beads += Bead(v.x, v.y + 0.1f, 0.03f + rnd.nextFloat() * 0.03f, 0.5f)
            if (world.dead in 0f..1.2f && rnd.nextFloat() < dt * 25f) beads += Bead(ch.x, ch.y, 0.03f + rnd.nextFloat() * 0.06f, 3f)
            if (!ch.onLand && !ch.breathing && speed > 1f && rnd.nextFloat() < dt * 1.5f) beads += Bead(ch.x, ch.y, 0.015f + rnd.nextFloat() * 0.02f, 2f)
            // The line of bubbles far out: somebody is breathing.
            if (ending >= 0f && rnd.nextFloat() < dt * 5f) beads += Bead(ch.x + 13f + rnd.nextFloat() * 0.3f, 27f, 0.06f + rnd.nextFloat() * 0.1f, 14f)
        }
        var i = 0
        while (i < beads.size) {
            val b = beads[i]
            b.y -= (0.7f + b.r * 9f) * dt; b.x += sin(t * 5f + b.r * 300f) * 0.25f * dt; b.life -= dt
            if (b.life < 0f || b.y < 0f) beads.removeAt(i) else i++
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
        child(c, world)
        terrain(c, world)
        surface(c, world, true)
        motes(c)
        if (world.child.y > 1f && world.ended < 1f) drawLayer(c, front, world.level.ground.at(camX).coerceAtMost(16f), 3.4f, 1f - world.ended.coerceAtLeast(0f))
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
        if (bottom <= 0f) return
        c.drawRect(left, maxOf(0f, top), right, bottom, water)
        c.save()
        c.clipRect(left, maxOf(0f, top), right, bottom)
        val floor = world.level.ground.at(camX).coerceAtMost(16f)
        for ((i, l) in back.withIndex()) {
            drawLayer(c, l, floor, 0f, 1f - 0.85f * (world.ended / 4f).coerceIn(0f, 1f))
            if (i == 1) village(c, world)
            fill.color = grey(120, 0.05f); c.drawRect(left, maxOf(0f, top), right, bottom, fill)
        }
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
        for (p in world.level.roofs) {
            val a = p.xs[0]; val b = p.xs.last()
            if (b < left || a > right) continue
            shade.shader = LinearGradient(a, 0f, b, 0f, intArrayOf(grey(6, 0f), grey(6, 0.46f), grey(6, 0.46f), grey(6, 0f)),
                floatArrayOf(0f, 0.12f, 0.86f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(a, 0f, b, bottom, shade)
        }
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
        c.drawPath(path, fill)
    }

    private fun surface(c: Canvas, world: World, open: Boolean) {
        if (top < 0.5f && bottom > -0.5f) {
            path.rewind()
            var x = left - 0.3f; var first = true
            while (x < right + 0.3f) {
                val y = wave(x)
                val hidden = world.level.roofs.any { x > it.xs[0] && x < it.xs.last() } || world.level.ground.at(x) < y - 0.05f ||
                    world.level.props.any { it.kind == PropKind.JETTY && x > it.x && x < it.x1 }
                if (hidden) first = true else { if (first) path.moveTo(x, y) else path.lineTo(x, y); first = false }
                x += 0.3f
            }
            line.color = grey(250, 0.85f); line.strokeWidth = 0.045f
            c.drawPath(path, line)
            line.color = grey(255, 0.16f); line.strokeWidth = 0.28f
            c.drawPath(path, line)
        }
        for (p in world.level.pockets) if (p.x1 > left && p.x0 < right) {
            line.color = grey(245, 0.8f); line.strokeWidth = 0.035f
            c.drawLine(p.x0 + 0.25f, p.level, p.x1 - 0.25f, p.level + sin(t * 2f) * 0.03f, line)
        }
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
            if ((i * 7 + j * 13) % 17 == 0) continue
            path.moveTo(px(i, j), py(i, j)); path.lineTo(px(i + (if (j % 2 == 0) 1 else 0), j + 1), py(i, j + 1))
            path.moveTo(px(i, j), py(i, j)); path.lineTo(px(i + (if (j % 2 == 0) 0 else -1), j + 1), py(i, j + 1))
        }
        c.drawPath(path, line)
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
        val ch = world.child
        val alive = world.dead < 0f
        val light = if (alive) 0.35f + 0.65f * (ch.lungs / World.LUNGS) else (1f - world.dead * 2f).coerceIn(0f, 1f) * 0.35f
        val dx = cos(ang); val dy = sin(ang)
        val side = if (abs(dx) > 0.12f) (if (dx > 0) 1f else -1f) else ch.facing
        // Belly direction, always the lower side when swimming, the front when upright.
        val bx = -dy * side; val by = dx * side
        val ox = ch.x; val oy = ch.y + if (ch.onLand) -0.28f else 0f
        fun X(f: Float, s: Float) = ox + dx * f + bx * s
        fun Y(f: Float, s: Float) = oy + dy * f + by * s
        ch.hug?.let { halo(c, it.x, it.y, 3.4f, 0.4f); bubble(c, it, 1f) }
        halo(c, X(0.45f, 0.08f), Y(0.45f, 0.08f), 1.7f, 0.34f * light)

        line.color = black
        // Scarf
        val nx = X(0.27f, -0.04f); val ny = Y(0.27f, -0.04f)
        if (!scarfReady) { for (i in scarfX.indices) { scarfX[i] = nx; scarfY[i] = ny + i * 0.1f }; scarfReady = true }
        scarfX[0] = nx; scarfY[0] = ny
        for (i in 1 until scarfX.size) {
            scarfX[i] += sin(t * 2.4f + i * 0.8f) * 0.0025f - ch.facing * 0.0015f; scarfY[i] += if (ch.onLand) 0.03f else 0.002f
            val ex = scarfX[i] - scarfX[i - 1]; val ey = scarfY[i] - scarfY[i - 1]; val e = hypot(ex, ey)
            if (e > 0.1f) { scarfX[i] = scarfX[i - 1] + ex / e * 0.1f; scarfY[i] = scarfY[i - 1] + ey / e * 0.1f }
        }
        path.rewind(); path.moveTo(scarfX[0], scarfY[0])
        for (i in 1 until scarfX.size) path.lineTo(scarfX[i], scarfY[i])
        line.strokeWidth = 0.075f; c.drawPath(path, line)

        // Legs
        for (leg in 0..1) {
            val p = kick * (if (ch.onLand) 1.5f else 1.9f) + leg * PI.toFloat()
            val moving = hypot(ch.vx, ch.vy)
            val amp = if (ch.onLand) minOf(0.5f, moving * 0.4f) else 0.3f
            val a = sin(p) * amp + if (ch.onLand) 0f else 0.1f
            val kneeF = -0.2f - cos(a) * 0.25f; val kneeS = sin(a) * 0.25f
            val b = a - (0.25f + 0.35f * maxOf(0f, sin(p - 1.1f))) * (if (ch.onLand) minOf(1f, moving) else 1f)
            val footF = kneeF - cos(b) * 0.25f; val footS = kneeS + sin(b) * 0.25f
            line.strokeWidth = 0.115f; c.drawLine(X(-0.17f, 0f), Y(-0.17f, 0f), X(kneeF, kneeS), Y(kneeF, kneeS), line)
            line.strokeWidth = 0.085f; c.drawLine(X(kneeF, kneeS), Y(kneeF, kneeS), X(footF, footS), Y(footF, footS), line)
            val tf = if (ch.onLand) 0.02f else -0.13f; val ts = if (ch.onLand) 0.11f else -0.03f
            line.strokeWidth = 0.07f; c.drawLine(X(footF, footS), Y(footF, footS), X(footF + tf, footS + ts), Y(footF + tf, footS + ts), line)
        }
        // Coat
        path.rewind()
        path.moveTo(X(0.3f, -0.07f), Y(0.3f, -0.07f)); path.lineTo(X(0.3f, 0.08f), Y(0.3f, 0.08f))
        path.quadTo(X(0.05f, 0.16f), Y(0.05f, 0.16f), X(-0.27f, 0.17f + sin(kick) * 0.02f), Y(-0.27f, 0.17f))
        path.lineTo(X(-0.24f, -0.15f), Y(-0.24f, -0.15f)); path.quadTo(X(0.05f, -0.14f), Y(0.05f, -0.14f), X(0.3f, -0.07f), Y(0.3f, -0.07f))
        path.close(); fill.color = black; c.drawPath(path, fill)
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
                val a = if (ch.onLand) PI.toFloat() + sin(kick * 1.5f + arm * PI.toFloat()) * minOf(0.5f, moving * 0.3f)
                    else 1.5f + cos(kick * 0.75f + arm * 0.5f) * (if (moving > 0.4f) 1.15f else 0.4f)
                val ef = 0.22f + cos(a) * 0.2f; val es = 0.02f + sin(a) * 0.2f
                val b = a - (if (ch.onLand) 0.25f else 0.5f)
                c.drawLine(sx, sy, X(ef, es), Y(ef, es), line)
                line.strokeWidth = 0.07f
                c.drawLine(X(ef, es), Y(ef, es), X(ef + cos(b) * 0.2f, es + sin(b) * 0.2f), Y(ef + cos(b) * 0.2f, es + sin(b) * 0.2f), line)
            }
        }
        if (ch.stone) { fill.color = black; c.drawCircle(X(-0.12f, 0.17f), Y(-0.12f, 0.17f), 0.11f, fill) }
        // Head, hair, mask. In water the face looks where the Child is going.
        val hx = X(0.45f, 0.03f); val hy = Y(0.45f, 0.03f)
        fill.color = black; c.drawCircle(hx, hy, 0.185f, fill)
        line.strokeWidth = 0.05f
        for (i in 0..3) { val a = i * 0.16f - 0.24f; val s = sin(t * 2f + i) * 0.03f
            c.drawLine(hx - bx * 0.1f, hy - by * 0.1f, hx + dx * a - bx * (0.24f + s), hy + dy * a - by * (0.24f + s), line) }
        val mf = if (ch.onLand || abs(dy) > 0.9f) 0.02f else 0.09f; val ms = 0.1f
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
        val f = maxOf(fade, dim, if (world.dead > 1.4f) (world.dead - 1.4f) else 0f)
        if (f > 0f) { fill.color = grey(0, f); c.drawRect(0f, 0f, w, h, fill) }
    }
}
