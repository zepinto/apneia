package com.zepinto.apneia.sim

import com.zepinto.apneia.sim.Bot.*
import org.junit.Assert.*
import org.junit.Test

class RiddleTest {
    private class Run(val w: World, val died: Boolean, val bot: Bot, val minLungs: Float, val hugLeft: Float, val seconds: Float) {
        override fun toString() = "died=$died step=${bot.index} stuck=${bot.stuck} x=${w.child.x} y=${w.child.y} " +
            "minLungs=$minLungs hugLeft=$hugLeft t=$seconds" + ((w.act as? WalkerAct)?.let { " suit x=${it.x} air=${it.air} foot=${it.atFoot}" } ?: "")
    }

    private fun play(cp: Int, steps: List<Step>, level: Level = Shore.level()): Run {
        val w = World(level).apply { respawn(cp, true) }
        val bot = Bot(steps)
        var min = 99f; var t = 0f; var hug = 0f
        while (!bot.done && !bot.stuck && w.dead < 0f && w.ended < 0f && t < 400f) {
            w.step(bot.next(w)); w.sounds.clear()
            min = minOf(min, w.child.lungs); t += World.DT
            w.child.hug?.let { hug = it.volume() }
        }
        return Run(w, w.dead >= 0f, bot, min, hug, t).also { println(it) }
    }

    @Test fun wholeChapterCanBeFinished() {
        val r = play(0, Bot.shore.flatten())
        assertTrue(r.toString(), r.w.ended >= 0f)
        assertEquals(4, r.w.checkpoint)
    }

    @Test fun boatIsReachedWithBreathToSpare() {
        val r = play(1, Bot.toBoat)
        assertTrue(r.toString(), r.bot.done && r.minLungs > 3f)
    }

    @Test fun jettyIsTooLongWithoutTheBoat() =
        assertTrue(play(1, listOf(Go(36f, 3f), Go(51f, 5.8f), Go(59f, 5.8f), Go(73f, 3f), Go(77f, 0.1f))).died)

    @Test fun tunnelIsTooLongWithoutTheBubble() =
        assertTrue(play(3, listOf(Go(82f, 5.5f), Go(126.5f, 5.5f), Go(131f, 0.1f))).died)

    @Test fun tunnelLeavesAMarginWithTheBubble() {
        val r = play(3, Bot.tunnel)
        assertTrue(r.toString(), r.bot.done && r.hugLeft + r.minLungs > 4f)
    }

    @Test fun gateIsTooLongWithoutABubble() =
        assertTrue(play(4, listOf(Go(145f, 9f), Go(150f, 10.8f), Go(154.5f, 10.8f), Go(192.5f, 9f))).died)

    @Test fun bigBubbleCannotPassTheGateWithoutAStone() {
        val r = play(4, listOf(Go(145f, 9f), Go(148.2f, 10.9f), Hold(true), Go(151f, 10.9f, 5f)))
        assertTrue(r.toString(), r.bot.stuck && r.w.child.y < 9.5f)
    }

    @Test fun waitingForTheBubbleToShrinkIsNotEnough() {
        val r = play(4, listOf(Go(145f, 9f), Go(148.2f, 10.9f), Hold(true), Go(151f, 10.9f, 40f), Go(154.5f, 10.8f), Go(192.5f, 9f)))
        assertTrue(r.toString(), r.w.ended < 0f)
    }

    @Test fun depthSqueezesButKeepsTheAir() {
        val b = Bubble(20f, 10f, 20f)
        assertEquals(10f, b.volume(), 0.01f)
        b.y = 0f
        assertEquals(20f, b.volume(), 0.01f)
    }

    @Test fun deathReturnsToTheCheckpoint() {
        val w = World().apply { respawn(3) }
        val down = Input(0f, 1f)
        repeat(120 * 26) { w.step(down) }
        assertEquals(3, w.checkpoint)
        assertTrue(w.child.lungs > 0f)
    }

    @Test fun standingStillStaysPut() {
        val w = World()
        repeat(120) { w.step(Input()) }
        val x = w.child.x
        repeat(120 * 10) { w.step(Input()) }
        assertEquals(x, w.child.x, 0.05f)
        assertTrue(w.child.onLand)
    }

    @Test fun lostBubbleIsReplaced() {
        val w = World().apply { respawn(3) }
        w.vessels[0].fill = 0f
        repeat(120 * 9) { w.step(Input()) }
        assertEquals(1f, w.vessels[0].fill, 0f)
    }

    // ---- the Orchard ----

    private fun orchard(cp: Int, vararg s: Step) = play(cp, s.toList(), Orchard.level())
    private fun act(r: Run) = r.w.act as OrchardAct

    @Test fun orchardCanBeFinished() {
        val r = play(0, Bot.orchard.flatten(), Orchard.level())
        assertTrue(r.toString(), r.w.ended >= 0f)
        assertEquals(4, r.w.checkpoint)
    }

    @Test fun eachPartOfTheOrchardLeavesBreath() {
        for (cp in 1..4) { val r = play(cp, Bot.orchard[cp], Orchard.level()); assertTrue("part $cp $r", (r.bot.done || r.w.ended >= 0f) && r.minLungs > 2f) }
    }

    @Test fun threeApplesDoNotLiftTheDoor() {
        val r = orchard(1, Go(35.2f, 6.6f), Hold(true), Hold(false), Go(36.9f, 6f), Hold(true), Hold(false), Go(34f, 5.7f), Hold(true), Hold(false), Wait(4f))
        assertEquals(3, act(r).netted); assertFalse(act(r).doorOpen)
    }

    @Test fun breathingPastTheCatfishIsFatal() =
        assertTrue(orchard(2, Go(73.5f, 7f), Go(76.3f, 10f), Hold(true), Go(108f, 6.2f), Wait(3f)).let { it.died && it.minLungs > 1f })

    @Test fun catfishIsTooFarForOneBreath() =
        assertTrue(orchard(2, Go(73.5f, 6.5f), Go(108f, 6.2f), Go(110.9f, 5.6f), Go(110.9f, 4f)).died)

    @Test fun stayingWhereTheBubbleWasIsFatal() = assertTrue(orchard(3, Go(110.9f, 6f), Go(115.5f, 9.4f), Tap, Wait(6f)).let { it.died && it.minLungs > 1f })

    @Test fun theSurfaceCurrentCannotBeSwumAgainst() {
        val r = orchard(4, Go(160f, 0.3f, 15f))
        assertTrue(r.toString(), r.bot.stuck && r.w.child.x < 149f)
    }

    @Test fun theLeeIsTooLongForOneBreath() = assertTrue(orchard(4, Go(146f, 7.2f), Go(181f, 8.8f)).died)

    // ---- the Village ----

    private fun village(cp: Int, vararg s: Step) = play(cp, s.toList(), Village.level())

    @Test fun villageCanBeFinished() {
        val r = play(0, Bot.village.flatten(), Village.level())
        assertTrue(r.toString(), r.w.ended >= 0f)
        assertEquals(4, r.w.checkpoint)
    }

    @Test fun eachPartOfTheVillageLeavesBreath() {
        for (cp in 0..4) { val r = play(cp, Bot.village[cp], Village.level()); assertTrue("part $cp $r", (r.bot.done || r.w.ended >= 0f) && r.minLungs > 2.5f) }
    }

    @Test fun theRoofsCannotBeSwumOver() {
        val r = village(0, Go(12f, 0.2f), Go(40f, 2f, 20f))
        assertTrue(r.toString(), r.w.child.x < 25f)
    }

    @Test fun theWardrobeBlocksTheDoor() = assertTrue(village(1, Go(32f, 11.4f), Go(38f, 11.4f, 6f)).let { it.bot.stuck && it.w.child.x < 34f })

    @Test fun eelsStrikeInTheDark() = assertTrue(village(2, Go(66f, 14.8f), Go(61f, 14f), Go(58f, 13.5f)).let { it.died && it.minLungs > 1f })

    @Test fun anySlantDownTheCorridorReachesAllTheEels() {
        for (y in listOf(10.7f, 11f, 12f, 13.3f)) for (deg in listOf(5, 12, 25, 40)) {
            val w = World(Village.level()); w.respawn(1, true)
            w.child.x = Village.BEAM_X - 0.42f; w.child.y = y; w.child.hug = Bubble(43.7f, y, 40f)
            val a = Math.toRadians(deg.toDouble())
            w.step(Input(hold = true, aimX = kotlin.math.cos(a).toFloat(), aimY = kotlin.math.sin(a).toFloat()))
            assertTrue("height $y, $deg degrees", (w.act as VillageAct).eels.all { it.fear > 0f })
        }
    }

    @Test fun aDroppedStoneStaysDroppedWhileTheThumbIsDown() {
        val w = World(Village.level()).apply { respawn(1, true) }
        w.child.x = 32f; w.child.y = w.level.ground.at(32f) - 0.8f
        w.step(Input(hold = true)); assertTrue(w.child.stone)
        w.step(Input())
        w.step(Input(hold = true, drop = true))
        repeat(60) { w.step(Input(hold = true, my = -1f)) }
        assertFalse(w.child.stone)
        // A new touch may take it again.
        w.child.x = 32f; w.child.y = w.level.ground.at(32f) - 0.8f
        w.step(Input()); w.step(Input(hold = true)); assertTrue(w.child.stone)
    }

    @Test fun aLevelMirrorDoesNotReachTheEels() {
        val w = World(Village.level()).apply { respawn(2, true) }
        w.child.x = Village.BEAM_X - 0.42f; w.child.y = 11f; w.child.hug = Bubble(43.7f, 11f, 40f)
        w.step(Input(hold = true))
        val a = w.act as VillageAct
        assertTrue(a.ray); assertTrue(a.ex < 56f)
        w.step(Input(hold = true, aimX = 0.96f, aimY = 0.27f))
        assertTrue("${a.ex}", a.ex > 60f)
    }

    @Test fun aWrongNoteTakesBackOne() {
        val w = World(Village.level()).apply { respawn(3, true) }
        val a = w.act as VillageAct
        fun blow(note: Int) { w.bubbles += Bubble(Village.pipeX[Village.pipeNote.indexOf(note)], 12.7f, 3f); repeat(60) { w.step(Input()) } }
        blow(2); blow(4); assertEquals(2, a.played)
        blow(0); assertEquals(1, a.played); blow(0); assertEquals(0, a.played)
        for (n in Village.tune) blow(n)
        assertTrue(a.open)
    }

    // ---- the Dam ----

    private fun dam(cp: Int, vararg s: Step) = play(cp, s.toList(), Dam.level())

    @Test fun damCanBeFinished() {
        val r = play(0, Bot.dam.flatten(), Dam.level())
        assertTrue(r.toString(), r.w.ended >= 0f)
        assertEquals(3, r.w.checkpoint)
    }

    @Test fun eachPartOfTheDamLeavesBreath() {
        for (cp in 0..3) { val r = play(cp, Bot.dam[cp], Dam.level()); assertTrue("part $cp $r", (r.bot.done || r.w.ended >= 0f) && r.minLungs > 2.5f) }
    }

    @Test fun aStraightLineThroughTheIntakesFails() {
        for (y in listOf(6.3f, 7f, 8.8f, 10f, 11.2f)) assertTrue("y $y", dam(0, Go(7f, y), Go(34f, y, 25f)).let { it.died && it.minLungs > 0f })
    }

    @Test fun aBubbleShowsThePull() {
        val w = World(Dam.level())
        val b = Bubble(14.7f, 9.5f, 3f); w.bubbles += b
        repeat(60) { w.step(Input()) }
        assertTrue("${b.y}", b.y > 10f)
    }

    @Test fun theBladesKill() = assertTrue(dam(1, Go(39.5f, 8.2f), Go(58f, 9.4f)).let { it.died && it.minLungs > 5f })

    @Test fun theGateHoldsOnOneBubble() = assertTrue(play(2, Bot.dam[2].take(4) + Go(86f, 11f) + Go(92f, 13f, 5f), Dam.level()).let { it.w.child.x < 87f })

    @Test fun theBeamsHitWhoeverWaits() = assertTrue(dam(3, Ride(106.3f, 40f)).died && dam(3, Ride(101.7f, 40f)).died && dam(3, Ride(104f, 40f)).died)

    // ---- the Ice ----

    private fun ice(cp: Int, vararg s: Step) = play(cp, s.toList(), Ice.level())

    @Test fun iceCanBeFinished() {
        val r = play(0, Bot.ice.flatten(), Ice.level())
        assertTrue(r.toString(), r.w.ended >= 0f)
        assertEquals(3, r.w.checkpoint)
    }

    @Test fun eachPartOfTheIceLeavesBreath() {
        for (cp in 0..3) { val r = play(cp, Bot.ice[cp], Ice.level()); assertTrue("part $cp $r", (r.bot.done || r.w.ended >= 0f) && r.minLungs > 2.5f) }
    }

    @Test fun theCurrentUnderTheIceCannotBeSwum() {
        for (y in listOf(2.6f, 6f, 9.5f)) { val r = ice(0, Go(14f, y), Go(37f, y, 14f)); assertTrue("$r", r.w.child.x < 24f) }
    }

    @Test fun oneBeadDoesNotCarryPastTheSecondCurrent() {
        val r = ice(1, Go(43.4f, 5.3f), Go(61f, 3.2f), Hold(true), Hold(false), Hold(true), Go(89.4f, 4f, 40f, 0.9f))
        assertTrue("$r", r.died || r.bot.stuck)
    }

    @Test fun theLastSwimNeedsTheHole() = assertTrue(ice(2, Go(96f, 4f), Go(147f, 5f)).let { it.died && it.w.ended < 0f })

    @Test fun waitingUnderTheThinIceKills() = assertTrue(ice(2, Go(96f, 4f), Go(111.2f, 3f), Tap, Wait(4f)).let { it.died && it.minLungs > 2f })

    // ---- the Bell ----

    private fun bell(cp: Int, vararg s: Step) = play(cp, s.toList(), Bell.level())

    @Test fun bellCanBeFinished() {
        val r = play(0, Bot.bell.flatten(), Bell.level())
        assertTrue(r.toString(), r.w.ended >= 0f && (r.w.act as BellAct).given)
        assertEquals(2, r.w.checkpoint)
    }

    @Test fun eachPartOfTheBellLeavesBreath() {
        for (cp in 0..2) { val r = play(cp, Bot.bell[cp], Bell.level()); assertTrue("part $cp $r", (r.bot.done || r.w.ended >= 0f) && r.minLungs > 2.5f) }
    }

    private val down = listOf(Go(7.6f, 15f), Go(7.6f, 18f), Go(1.4f, 29f), Go(1.4f, 32f), Go(7.6f, 44.4f), Go(12.5f, 44.6f), Hold(false), Drop, Go(15.6f, 44.4f), Go(16.8f, 40.6f))

    @Test fun theDescentNeedsBoth() {
        assertTrue("lungs", play(0, down, Bell.level()).died)
        assertTrue("stone", play(0, listOf(Go(2.1f, 3f), Hold(true), Hold(false)) + down, Bell.level()).died)
        assertTrue("bubble", play(0, listOf(Go(3.5f, 2.3f, 20f, 0.4f), Hold(true)) + down, Bell.level()).let { it.died || it.bot.stuck })
    }

    @Test fun keepingTheStoneCostsTheLastMetres() {
        val r = play(0, Bot.bell[0].filter { it != Drop }, Bell.level())
        assertTrue("$r", r.died || r.minLungs < play(0, Bot.bell[0], Bell.level()).minLungs - 2f)
    }

    @Test fun theCatfishKeepsTheBell() = assertTrue(bell(2, Go(57.9f, 49f, 12f)).w.child.x < 57f)

    @Test fun keepingTheLastBubbleEndsTheThread() {
        val r = play(2, Bot.bell[2].dropLast(1) + Wait(30f), Bell.level())
        assertTrue("$r", r.died && r.w.ended < 0f)
    }

    // ---- the Lantern ----

    private fun lantern(cp: Int, vararg s: Step) = play(cp, s.toList(), Lantern.level())

    @Test fun lanternCanBeFinished() {
        val r = play(0, Bot.lantern.flatten(), Lantern.level())
        assertTrue(r.toString(), r.w.ended >= 0f)
        assertEquals(2, r.w.checkpoint)
    }

    @Test fun eachPartOfTheLanternLeavesBreath() {
        for (cp in 0..2) { val r = play(cp, Bot.lantern[cp], Lantern.level()); assertTrue("part $cp $r", (r.bot.done || r.w.ended >= 0f) && r.minLungs > 2.5f) }
    }

    @Test fun theMineIsTooLongForOneBreath() = assertTrue(lantern(0, Go(4f, 1f), Go(25f, 8.6f), Go(70f, 8f), Go(73.5f, 4.9f)).died)

    @Test fun oneFlowerIsNotEnough() =
        assertTrue(lantern(0, Go(4f, 1f), Go(25f, 8.6f), Wait(0.6f), Go(27f, 7.2f), Hold(true), Go(70f, 7.4f, 60f, 1f), Go(73f, 5.6f, 60f, 0.8f)).let { it.died || it.bot.stuck })

    @Test fun theShoalFollowsTheLight() = assertTrue(lantern(1, Go(76f, 6.9f), Go(86f, 8.5f), Go(95f, 9.2f, 20f)).let { it.w.child.x < 89f })

    @Test fun withoutTheLanternTheWeedStaysShut() =
        assertTrue(lantern(1, Go(76f, 6.9f), Go(82f, 8f), Hold(true), Hold(false), Wait(1.5f), Go(86f, 8.5f), Go(95f, 9.2f), Go(103f, 7.4f, 20f)).w.child.x < 98f)

    @Test fun oneLampIsNotADay() {
        val steps = Bot.lantern[2]
        val i = steps.indexOfFirst { it is Breathe }
        val r = play(2, steps.take(i + 1) + listOf(Go(106f, 8f), Go(131f, 9.6f), Wait(3f), Go(140f, 9.8f, 8f)), Lantern.level())
        assertTrue("$r", r.w.child.x < 134f)
    }

    // ---- the Walker ----

    private fun walker(cp: Int, vararg s: Step) = play(cp, s.toList(), Walker.level())

    @Test fun walkerCanBeFinished() {
        val r = play(0, Bot.walker.flatten(), Walker.level())
        assertTrue(r.toString(), r.w.ended >= 0f)
        assertEquals(2, r.w.checkpoint)
    }

    @Test fun eachPartOfTheWalkerLeavesBreath() {
        for (cp in 0..2) { val r = play(cp, Bot.walker[cp], Walker.level()); assertTrue("part $cp $r", (r.bot.done || r.w.ended >= 0f) && r.minLungs > 2.5f) }
    }

    @Test fun walkerWindCannotBeSwum() { for (y in listOf(20f, 21.5f, 23.4f)) assertTrue(walker(0, Go(8f, 17f), Go(30f, y), Go(47f, y, 20f)).w.child.x < 36f) }

    @Test fun walkerGateStaysShutAlone() = assertTrue(walker(1, Go(52f, 20.5f), Go(84f, 21.8f, 18f)).w.child.x < 80f)

    @Test fun walkerPastThePlateIsNoHelp() {
        val w = World(Walker.level()).apply { respawn(1, true) }
        val a = w.act as WalkerAct; a.air = 14f
        repeat(120 * 22) { w.child.lungs = 20f; w.step(Input()) }
        assertTrue("${a.x}", !a.onPlate && a.gate < 0.6f)
    }

    @Test fun walkerShaftCannotBeSwum() { for (x in listOf(99f, 102f, 107.6f)) assertTrue(walker(2, Go(91f, 21f), Go(x, 21f), Go(x, 9f, 14f)).w.child.y > 14f) }

    @Test fun afterABlackoutTheShoreStartsAtTheWater() {
        val w = World()
        w.child.x = 25f; w.child.y = 3f; w.kill()
        repeat(120 * 3) { w.step(Input()) }
        assertTrue("${w.child.x}", w.dead < 0f && w.child.x > 15f)
    }

    // ---- the Drain ----

    private fun drain(cp: Int, vararg s: Step) = play(cp, s.toList(), Drain.level())

    @Test fun drainCanBeFinished() {
        val r = play(0, Bot.drain.flatten(), Drain.level())
        assertTrue(r.toString(), r.w.ended >= 0f)
        assertEquals(2, r.w.checkpoint)
    }

    @Test fun eachPartOfTheDrainLeavesBreath() {
        for (cp in 0..2) { val r = play(cp, Bot.drain[cp], Drain.level()); assertTrue("part $cp $r", (r.bot.done || r.w.ended >= 0f) && r.minLungs > 2.5f) }
    }

    @Test fun drainTunnelIsTooLongUnderWater() = assertTrue(drain(0, Go(20f, 8.4f), Go(53f, 8.4f)).died)

    @Test fun drainPedalComesBackUp() = assertTrue(drain(0, Go(13.6f, 8.9f), Hold(true), Wait(8f), Hold(false), Go(53f, 8.4f)).let { it.died || it.bot.stuck })

    @Test fun drainStrandedCatfishBlocksTheWay() = assertTrue(drain(1, Go(90f, 10f, 40f)).w.child.x < 63f)

    @Test fun drainWallNeedsTheCatfish() {
        val steps = Bot.drain[1]; val i = steps.indexOf(Tap)
        assertTrue(play(1, steps.take(i) + Wait(3f) + Go(97f, 10.8f, 20f), Drain.level()).w.child.x < 92f)
    }

    private fun atTheHill() = World(Drain.level()).apply { respawn(2, true); child.x = 143f; child.y = Drain.ground.at(143f) - 0.6f }

    @Test fun aHandAlreadyHeldOutIsTaken() {
        val w = atTheHill(); val i = Input().apply { mx = 1f; hold = true }
        repeat(120 * 8) { w.step(i) }
        assertTrue("${w.child.x}", w.ended >= 0f)
    }

    @Test fun theSisterTakesTheHandInTheEnd() {
        val w = atTheHill(); val i = Input().apply { mx = 1f }
        repeat(120 * 4) { w.step(i) }; assertTrue(w.ended < 0f)
        repeat(120 * 8) { w.step(i) }; assertTrue("${w.child.x}", w.ended >= 0f && w.child.x < Drain.SISTER_X)
    }

    @Test fun standingOnThePedalLowersTheWater() {
        val w = World(Drain.level()).apply { respawn(0, true); child.x = Drain.PEDAL_X; child.y = 9f }
        val i = Input().apply { my = 1f }
        repeat(120 * 4) { w.step(i) }
        assertTrue("${w.level.pockets[0].level}", w.level.pockets[0].level > 5f)
    }
}
