package com.zepinto.apneia.sim

/** Chapter 1, the Shore: the boat, the teacher, the low gate. */
object Shore {
    const val GATE_X = 152.2f
    const val GATE_BOTTOM = 10.1f
    val boat = floatArrayOf(52.8f, 4.9f, 53.2f, 3.9f, 54f, 3.3f, 56.4f, 3.3f, 57.2f, 3.9f, 57.6f, 4.9f,
        57.3f, 4.9f, 56.9f, 4.1f, 56.2f, 3.6f, 54.2f, 3.6f, 53.5f, 4.1f, 53.1f, 4.9f)

    fun level() = Level(
        ground = Profile(floatArrayOf(
            -20f, -4f, -8f, -3.2f, 2f, -2.2f, 8f, -1.2f, 12f, -0.2f, 16f, 1.3f, 22f, 3.5f, 28f, 5.6f, 36f, 6.6f,
            46f, 7.2f, 55f, 7.7f, 64f, 7.1f, 74f, 6.8f, 80f, 7.2f, 84f, 7.6f, 92f, 7.7f, 100f, 7.3f, 110f, 7.6f,
            120f, 7.3f, 126f, 7.4f, 129f, 8.2f, 134f, 10f, 139f, 11.2f, 144f, 11.5f, 152f, 11.5f, 160f, 11.6f,
            174f, 11.3f, 187f, 11.3f, 190f, 11.9f, 191.5f, 16f, 193f, 30f, 260f, 34f), 0.09f, 11),
        roofs = listOf(
            // The root tunnel. Its ceiling never comes down again after the bucket: a big bubble cannot be pushed deeper.
            Profile(floatArrayOf(83.5f, -7f, 83.8f, 4.2f, 85.5f, 5f, 90f, 4.95f, 98f, 4.7f, 106f, 4.5f, 114f, 4.2f,
                122f, 3.9f, 126f, 3.6f, 128f, 3f, 128.6f, -7f), 0.07f, 5),
            // The gate's passage.
            Profile(floatArrayOf(145.6f, -7f, 146f, 7.3f, 148f, 8f, 152f, 7.9f, 160f, 7.8f, 170f, 7.6f, 180f, 7.3f,
                188f, 7f, 190f, 6.6f, 191f, -7f), 0.07f, 9)),
        blocks = listOf(box(34f, -0.9f, 74f, 0.8f), box(GATE_X - 0.12f, 7f, GATE_X + 0.12f, GATE_BOTTOM), Solid(boat)),
        pockets = listOf(AirPocket(53.2f, 57.2f, 3.5f, 4.5f)),
        slow = listOf(
            SlowZone(38f, 41f, Tangle.NET), SlowZone(46.5f, 49f, Tangle.NET), SlowZone(61f, 65f, Tangle.NET),
            SlowZone(67f, 71f, Tangle.NET), SlowZone(95f, 101f, Tangle.ROOTS), SlowZone(108f, 116f, Tangle.ROOTS),
            SlowZone(161f, 166f, Tangle.WEED), SlowZone(174f, 179f, Tangle.WEED)),
        checkpoints = listOf(
            Checkpoint(-9f, 20f, 3f, -2.6f), Checkpoint(26f, 33f, 30f, 0.15f), Checkpoint(53f, 57.4f, 55.2f, 4.6f),
            Checkpoint(74.5f, 83f, 77f, 0.15f), Checkpoint(129f, 145f, 134f, 0.15f)),
        vessels = listOf(VesselSpec(88f, 7.55f, 27f, Refill.SPIDER), VesselSpec(148.6f, 11.45f, 32f, Refill.VENT)),
        piles = listOf(142.5f),
        props = listOf(Prop(PropKind.TREES, -12f, 0f, 11f), Prop(PropKind.SHOES, 6.5f, 0f),
            Prop(PropKind.JETTY, 34f, -0.9f, 74f, 0.8f), Prop(PropKind.BOAT, 55.2f, 4f),
            Prop(PropKind.GATE, GATE_X, 7.9f, GATE_X, GATE_BOTTOM)),
        lost = listOf(floatArrayOf(65.8f, 1.6f), floatArrayOf(130.4f, 7.2f)),
        endX = 191.8f, again = Checkpoint(0f, 0f, 18f, 0.15f))
}
