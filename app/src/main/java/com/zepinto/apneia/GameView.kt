package com.zepinto.apneia

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import com.zepinto.apneia.sim.Bot
import com.zepinto.apneia.sim.Input
import com.zepinto.apneia.sim.Sound
import com.zepinto.apneia.sim.VillageAct
import com.zepinto.apneia.sim.World
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/** Thumbs in, picture out. Runs the simulation at a fixed step, whatever the screen's refresh rate. */
class GameView(context: Context, private val audio: Audio) : View(context) {
    private val prefs = context.getSharedPreferences("apneia", Context.MODE_PRIVATE)
    /** The furthest place reached, and the chapter being played. */
    private val saved = prefs.getInt("chapter", 0)
    private var topChapter = saved.coerceIn(0, chapters.size - 1)
    private var topPlace = prefs.getInt("reached", 0)
    private var chapter = topChapter
    /** One bit for each lost breath, two in each chapter. */
    private var lost = 0
    private val places = chapters.map { it.bot.size }
    private var world = World(chapters[chapter].level())
    /** The blue and green look, or the grey one. */
    private var deep = prefs.getBoolean("deep", true)
    private var painter = Painter(deep)
    private val input = Input()
    private val dp = resources.displayMetrics.density
    private var title = true
    private var titleFade = 1f
    private var paused = false
    private var last = 0L
    private var acc = 0f
    private var clock = 0f
    private var idle = 0f
    private var blackIn = 1f
    private var beat = 0f
    private val flow = FloatArray(2)
    private var bot: Bot? = null
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE }

    private var swimId = -1; private var sx = 0f; private var sy = 0f
    private var handId = -1; private var hx = 0f; private var hy = 0f; private var handTime = 0L
    private var handUsed = false

    init {
        // Versions before 0.7.0 did not write down that the Bell was finished: whoever reached its last room may go on.
        if (topChapter == 5 && topPlace >= places[5] - 1) { topChapter = 6; topPlace = 0 }
        // Everything there was is finished: stay at the last place until there is more.
        if (saved >= chapters.size) topPlace = places.last() - 1
        chapter = topChapter; world = World(chapters[chapter].level())
        lost = prefs.getInt("lost", 0); recall(); topPlace = topPlace.coerceIn(0, places[chapter] - 1); world.respawn(topPlace, true); painter.reset(world)
    }

    fun debugStart(ch: Int, cp: Int, demo: Boolean) {
        begin(ch, cp)
        if (demo) bot = Bot(chapters[ch].bot.drop(cp).flatten())
    }

    private fun remember() {
        for (i in world.lostTaken.indices) if (world.lostTaken[i]) lost = lost or (1 shl (chapter * 2 + i))
        prefs.edit().putInt("lost", lost).apply(); painter.lights = Integer.bitCount(lost and 0xFFF); painter.breaths = Integer.bitCount(lost)
    }
    private fun recall() { for (i in world.lostTaken.indices) world.lostTaken[i] = lost shr (chapter * 2 + i) and 1 == 1; painter.lights = Integer.bitCount(lost and 0xFFF); painter.breaths = Integer.bitCount(lost) }

    private fun load(ch: Int, cp: Int) { chapter = ch; world = World(chapters[ch].level()); recall(); world.respawn(cp, true); painter.reset(world) }

    private fun save(ch: Int, place: Int) {
        if (ch < topChapter || (ch == topChapter && place <= topPlace)) return
        topChapter = ch; topPlace = place
        prefs.edit().putInt("chapter", ch).putInt("reached", place).apply()
    }

    /** The title's upper right corner changes the look. */
    private fun lookX() = width - 44 * dp
    private fun lookY() = 44 * dp
    private fun changeLook() {
        deep = !deep; prefs.edit().putBoolean("deep", deep).apply()
        painter = Painter(deep); recall(); painter.reset(world); blackIn = 1f
    }

    private fun begin(ch: Int, cp: Int) {
        load(ch, cp); title = false; blackIn = 1f; idle = 0f; paused = false
    }

    fun onBack(): Boolean {
        if (title) return false
        if (!paused) paused = true else { paused = false; toTitle() }
        release()
        return true
    }

    private fun toTitle() { title = true; titleFade = 1f; blackIn = 1f; load(topChapter, topPlace) }

    fun pause() { if (!title) paused = true; release() }
    fun resume() { last = 0L; invalidate() }
    private fun release() { swimId = -1; handId = -1; input.mx = 0f; input.my = 0f; input.hold = false; input.tap = false; input.drop = false }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        last = now
        clock += dt
        if (!paused) {
            acc += dt
            while (acc >= World.DT) {
                acc -= World.DT
                val wasDead = world.dead >= 0f
                val i = if (title) IDLE else bot?.next(world) ?: input
                world.step(i)
                input.tap = false; input.drop = false
                if (wasDead && world.dead < 0f) { painter.reset(world); blackIn = 1f }
            }
            painter.update(world, dt)
            react(dt)
        }
        if (!title) titleFade = (titleFade - dt * 0.9f).coerceAtLeast(0f)
        blackIn = (blackIn - dt * 0.8f).coerceAtLeast(0f)
        val endFade = ((world.ended - world.level.endLength + 4f) / 3f).coerceIn(0f, 1f)
        painter.draw(canvas, world, width, height, maxOf(blackIn, endFade), if (paused) 0.6f else 0f)
        overlay(canvas)
        if (world.ended > world.level.endLength) {
            if (chapter + 1 < chapters.size) { save(chapter + 1, 0); begin(chapter + 1, 0) }
            else { prefs.edit().putInt("chapter", chapters.size).putInt("reached", 0).apply(); toTitle() }
            bot = null
        }
        postInvalidateOnAnimation()
    }

    private fun react(dt: Float) {
        val ch = world.child
        for (s in world.sounds) {
            audio.play(s, if (s == Sound.PIPE || s == Sound.CHIME) world.pitches.removeFirstOrNull() ?: 1f else 1f,
                if (s == Sound.GASP) 0.4f + 0.6f * world.need else 1f)
            when (s) {
                Sound.HUG, Sound.STONE -> buzz(18, 90)
                Sound.POP, Sound.LOST -> painter.puff(ch.x + ch.facing * 0.4f, ch.y - 0.2f, 6)
                Sound.DEATH -> buzz(260, 120)
                Sound.TOLL -> buzz(900, 200)
                Sound.CRUSH, Sound.CRACK -> { buzz(500, 255); painter.shake = 1f }
                Sound.GROWL -> buzz(200, 140)
                else -> {}
            }
        }
        if (bot == null && Sound.LOST in world.sounds) remember()
        world.sounds.clear(); world.pitches.clear()
        audio.under = if (ch.y > world.levelAt(ch.x, ch.y) + 0.25f) 1f else 0f
        audio.bell = 0.12f + 0.25f * (ch.x / world.level.endX).coerceIn(0f, 1f)
        world.flow(ch.x, ch.y, flow)
        audio.flow = (hypot(flow[0], flow[1]) / 2.5f).coerceIn(0f, 1f)
        audio.update(dt)
        if (!title && bot == null) save(chapter, world.checkpoint)
        val low = 1f - ch.lungs / (World.LUNGS * 0.5f)
        if (low > 0f && world.dead < 0f && world.ended < 0f) {
            beat -= dt
            if (beat <= 0f) { beat = 1.05f - 0.45f * low; audio.heartbeat(0.5f + low * 0.5f); buzz(24, (50 + 150 * low).toInt()) }
        } else beat = 0f
        idle = if (input.mx != 0f || input.my != 0f || bot != null) 0f else idle + dt
    }

    private fun buzz(ms: Long, amp: Int) {
        if (vibrator?.hasVibrator() == true) vibrator.vibrate(VibrationEffect.createOneShot(ms, if (vibrator.hasAmplitudeControl()) amp.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE))
    }

    /** The title's circles: every place in every chapter, a wider gap between chapters. */
    private class Dot(val chapter: Int, val place: Int, val at: Float)
    private val dots = ArrayList<Dot>().apply { var x = 0f; for (c in places.indices) { for (p in 0 until places[c]) { add(Dot(c, p, x)); x += 1f }; x += 0.8f } }
    private fun dotX(d: Dot) = width / 2f + (d.at - dots.last().at / 2f) * minOf(44 * dp, width * 0.86f / maxOf(1f, dots.last().at))
    private fun open(d: Dot) = d.chapter < topChapter || (d.chapter == topChapter && d.place <= topPlace)

    private fun overlay(c: Canvas) {
        if (titleFade > 0f) {
            val a = titleFade * (1 - blackIn)
            text.textSize = height * 0.17f; text.letterSpacing = 0.42f; text.alpha = (235 * a).toInt()
            c.drawText("APNEIA", width / 2f + text.textSize * 0.2f, height * 0.4f, text)
            // Half full: there is another look.
            ring.strokeWidth = 1.5f * dp; ring.alpha = (170 * a).toInt()
            c.drawCircle(lookX(), lookY(), 11 * dp, ring)
            ring.style = Paint.Style.FILL
            c.drawArc(lookX() - 7 * dp, lookY() - 7 * dp, lookX() + 7 * dp, lookY() + 7 * dp, if (deep) 90f else 270f, 180f, true, ring)
            ring.style = Paint.Style.STROKE
            if (topChapter + topPlace > 0) for (d in dots) {
                val latest = d.chapter == topChapter && d.place == topPlace
                ring.strokeWidth = 1.5f * dp; ring.style = Paint.Style.STROKE
                ring.alpha = ((if (open(d)) 230 else 60) * a).toInt()
                val r = (if (latest) 9f + sin(clock * 3f) * 1.5f else 6f) * dp
                c.drawCircle(dotX(d), height * 0.8f, r, ring)
            }
        }
        if (title || paused) {
            // A ring that breathes: touch to go on.
            ring.strokeWidth = 1.5f * dp; ring.alpha = (120 + 80 * sin(clock * 2f)).toInt().coerceIn(0, 255)
            if (paused || topChapter + topPlace == 0) c.drawCircle(width / 2f, height * (if (paused) 0.5f else 0.72f), (20 + 5 * sin(clock * 2f)) * dp, ring)
            return
        }
        if (bot != null || world.dead >= 0f || world.ended >= 0f) return
        ring.strokeWidth = 2f * dp
        if (idle > 3.5f && chapter == 0 && world.checkpoint == 0) {
            // A thumb sliding to the right.
            val p = (clock * 0.6f) % 1f
            ring.alpha = (170 * sin(p * Math.PI.toFloat())).toInt().coerceIn(0, 255)
            c.drawCircle(width * 0.16f + p * 60 * dp, height * 0.68f, 20 * dp, ring)
        }
        (world.act as? VillageAct)?.let { a ->
            if (a.ray && a.eels.any { it.fear <= 0f }) {
                // In the moonbeam: the holding thumb slides to turn the light.
                val p = (clock * 0.6f) % 1f
                ring.alpha = (190 * sin(p * Math.PI.toFloat())).toInt().coerceIn(0, 255)
                c.drawCircle(width * 0.76f + p * 70 * dp, height * 0.66f + p * 22 * dp, 20 * dp, ring)
            }
        }
        heavy = if (world.child.stone && world.child.hug == null && input.my < -0.3f) minOf(heavy + 1f / 60f, 3f) else if (world.child.stone) heavy else 0f
        if (heavy > 0.8f) {
            // Swimming up with a stone: a thumb sliding down lets go of it.
            val p = (clock * 0.8f) % 1f
            ring.alpha = (190 * sin(p * Math.PI.toFloat())).toInt().coerceIn(0, 255)
            c.drawCircle(width * 0.84f, height * 0.5f + p * 70 * dp, 20 * dp, ring)
        } else if (!input.hold && world.child.hug == null && world.child.y > 1f && world.reachable() > 0) {
            // Something can be held.
            ring.alpha = (110 + 90 * sin(clock * 5f)).toInt().coerceIn(0, 255)
            c.drawCircle(width * 0.84f, height * 0.68f, (24 - 4 * sin(clock * 5f)) * dp, ring)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (paused) { paused = false; return true }
                if (title) {
                    if (blackIn > 0.4f) return true
                    val y = e.getY(i)
                    if (hypot(e.getX(i) - lookX(), y - lookY()) < 30 * dp) { changeLook(); return true }
                    val dot = dots.filter { open(it) }.minByOrNull { abs(e.getX(i) - dotX(it)) }?.takeIf { topChapter + topPlace > 0 && hypot(e.getX(i) - dotX(it), y - height * 0.8f) < 24 * dp }
                    if (dot != null) begin(dot.chapter, dot.place) else { title = false; idle = 0f }
                    return true
                }
                if (e.getX(i) < width / 2f) { if (swimId < 0) { swimId = e.getPointerId(i); sx = e.getX(i); sy = e.getY(i) } }
                else if (handId < 0) {
                    handId = e.getPointerId(i); hx = e.getX(i); hy = e.getY(i); handTime = e.eventTime
                    handUsed = world.reachable() > 0
                    input.hold = true; input.aimX = 0f; input.aimY = 0f
                }
            }
            MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) {
                val x = e.getX(k); val y = e.getY(k)
                if (e.getPointerId(k) == swimId) {
                    val r = 52 * dp
                    var dx = x - sx; var dy = y - sy
                    val d = hypot(dx, dy)
                    if (d > r) { sx = x - dx / d * r; sy = y - dy / d * r; dx *= r / d; dy *= r / d }
                    if (d < 7 * dp) { dx = 0f; dy = 0f }
                    input.mx = dx / r; input.my = dy / r
                } else if (e.getPointerId(k) == handId) {
                    val dx = (x - hx) / (60 * dp); val dy = (y - hy) / (60 * dp)
                    if (world.child.stone && dy > 0.75f && dy > abs(dx) && (!handUsed || e.eventTime - handTime < 260)) {
                        input.drop = true; handUsed = true
                    }
                    val d = maxOf(1f, hypot(dx, dy))
                    input.aimX = dx / d; input.aimY = dy / d
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(i)
                if (id == swimId) { swimId = -1; input.mx = 0f; input.my = 0f }
                if (id == handId) {
                    if (e.eventTime - handTime < 220 && !handUsed && world.child.hug == null) input.tap = true
                    handId = -1; input.hold = false
                }
            }
            MotionEvent.ACTION_CANCEL -> release()
        }
        return true
    }

    /** Seconds spent swimming up against a stone. */
    private var heavy = 0f

    private companion object { val IDLE = Input() }
}
