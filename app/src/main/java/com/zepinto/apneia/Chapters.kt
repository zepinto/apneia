package com.zepinto.apneia

import com.zepinto.apneia.sim.Bot
import com.zepinto.apneia.sim.Lantern
import com.zepinto.apneia.sim.Level
import com.zepinto.apneia.sim.Bell
import com.zepinto.apneia.sim.Dam
import com.zepinto.apneia.sim.Drain
import com.zepinto.apneia.sim.Ice
import com.zepinto.apneia.sim.Orchard
import com.zepinto.apneia.sim.Shore
import com.zepinto.apneia.sim.Village
import com.zepinto.apneia.sim.Walker

/** bot: the moves that solve the chapter, one list per checkpoint. */
class Chapter(val level: () -> Level, val bot: List<List<Bot.Step>>)

val chapters = listOf(Chapter(Shore::level, Bot.shore), Chapter(Orchard::level, Bot.orchard),
    Chapter(Village::level, Bot.village),
    Chapter(Dam::level, Bot.dam),
    Chapter(Ice::level, Bot.ice),
    Chapter(Bell::level, Bot.bell),
    Chapter(Lantern::level, Bot.lantern),
    Chapter(Walker::level, Bot.walker),
    Chapter(Drain::level, Bot.drain))
