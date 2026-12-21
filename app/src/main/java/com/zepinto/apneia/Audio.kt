package com.zepinto.apneia

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.zepinto.apneia.sim.Sound
import kotlin.math.abs
import kotlin.math.exp

/** Plays the effects, and blends the two ambiences (open air, under water) and the music. The files come from tools/audio.py. */
class Audio(private val context: Context) {
    /** 0 in the open air, 1 under water. */
    var under = 0f
    /** How near the drowned bell is, 0 to 1. */
    var bell = 0.2f
    /** How hard the current pulls, 0 to 1. */
    var flow = 0f
    private var mix = 0f
    private var rush = 0f
    private var active = false
    private var nextBell = 9f
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val pool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(attributes).build()
    private val ids = Sound.entries.associateWith { load(it.name.lowercase()) }
    private val heart = load("heart")
    private val farBell = load("bell")
    private val shore = loop(R.raw.loop_shore)
    private val water = loop(R.raw.loop_under)
    private val music = loop(R.raw.music_below)
    private val current = loop(R.raw.loop_flow)
    private val loops get() = listOf(shore, water, music, current)

    private fun load(name: String): Int {
        val id = context.resources.getIdentifier("sfx_$name", "raw", context.packageName)
        return if (id == 0) 0 else pool.load(context, id, 1)
    }

    private fun loop(id: Int): MediaPlayer? = MediaPlayer.create(context, id, attributes, 0)?.apply { isLooping = true; setVolume(0f, 0f) }

    fun play(s: Sound, pitch: Float = 1f, volume: Float = 1f) {
        val vary = when (s) { Sound.STROKE, Sound.STEP, Sound.EXHALE, Sound.POP, Sound.HUG -> 0.9f + Math.random().toFloat() * 0.2f; else -> 1f }
        ids[s]?.let { if (it != 0) pool.play(it, volume, volume, 1, 0, vary * pitch) }
    }

    fun heartbeat(strength: Float) { if (heart != 0) pool.play(heart, strength, strength, 2, 0, 0.95f + 0.15f * strength) }

    fun update(dt: Float) {
        if (!active) return
        mix += (under - mix) * (1 - exp(-dt * 7f))
        if (abs(under - mix) < 0.002f) mix = under
        shore?.setVolume((1 - mix) * 0.8f, (1 - mix) * 0.8f)
        water?.setVolume(mix, mix)
        rush += (flow - rush) * (1 - exp(-dt * 2.5f))
        current?.setVolume(rush, rush)
        val m = 0.35f + 0.5f * mix
        music?.setVolume(m, m)
        nextBell -= dt
        if (nextBell < 0f) { nextBell = 20f + Math.random().toFloat() * 12f; if (farBell != 0) pool.play(farBell, bell, bell, 1, 0, 1f) }
    }

    fun start() { active = true; pool.autoResume(); loops.forEach { it?.start() } }
    fun stop() { active = false; pool.autoPause(); loops.forEach { if (it?.isPlaying == true) it.pause() } }
    fun release() { pool.release(); loops.forEach { it?.release() } }
}
