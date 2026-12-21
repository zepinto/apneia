package com.zepinto.apneia.sim

/** The moving parts of one chapter: doors, creatures, machines. The plain one does nothing. */
open class Act(protected val w: World) {
    /** Solids that can appear and go. */
    val solids = ArrayList<Solid>()
    /** Called at the start and after each death. first: nothing is solved yet except what lies before the checkpoint. */
    open fun start(checkpoint: Int, first: Boolean) {}
    open fun step() {}
    /** Is there something here for the hand? */
    open fun reach() = false
    /** What this chapter offers here comes before bubbles and stones. */
    open fun urgent() = false
    /** The held bubble is not breathed from. */
    open val keeps get() = false
    /** Can a big bubble hold the Child's feet to the roof? */
    open val upsideDown get() = false
    open fun grab() {}
    open fun letGo() {}
    open val holding get() = false
    /** Extra upward pull on the Child. */
    open val lift get() = 0f
    open fun currentOn(id: Int) = true
    /** Walls keep the currents out here. */
    open fun sheltered(x: Float, y: Float) = false
    open fun murk(x: Float) = 0f
    /** The chapter ends here, whatever the place. */
    open fun finished() = false
    /** A bubble was breathed out or burst here. */
    open fun hear(x: Float, y: Float) {}
}
