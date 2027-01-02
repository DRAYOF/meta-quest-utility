package app.questbattery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RateTest {
    /** Readings every half minute, as the app takes them. [level] gives the true level at a minute. */
    private fun meter(
        minutes: Int, pluggedIn: Boolean = false, charge: Boolean = false, meter: RateMeter = RateMeter(), from: Int = 0,
        level: (Float) -> Float,
    ) = meter.apply {
        for (half in from * 2..(from + minutes) * 2) {
            val now = level(half / 2f)
            add(Reading(half * 30_000L, now.toInt(), pluggedIn, if (charge) (now * 50_000).toInt() else null))
        }
    }

    @Test fun `a game draining 40 percent an hour`() {
        assertEquals(-40f, meter(20) { 90.5f - it * 40 / 60 }.perHour()!!, 3f)
        assertEquals(-40f, meter(20, charge = true) { 90.5f - it * 40 / 60 }.perHour()!!, 1f)
    }

    @Test fun `charging at 60 percent an hour`() =
        assertEquals(60f, meter(20, pluggedIn = true) { 20.5f + it }.perHour()!!, 3f)

    @Test fun `plugged in but still draining`() =
        assertEquals(-12f, meter(10, pluggedIn = true, charge = true) { 50.5f - it * 12 / 60 }.perHour()!!, 1f)

    @Test fun `the fine charge reading gives an answer after two minutes`() {
        assertNull(meter(1, charge = true) { 80f - it * 40 / 60 }.perHour())
        assertNotNull(meter(2, charge = true) { 80f - it * 40 / 60 }.perHour())
    }

    @Test fun `percentages alone wait for two whole steps`() {
        assertNull(meter(3) { 80.5f - it * 40 / 60 }.perHour())
        assertNotNull(meter(7) { 80.5f - it * 40 / 60 }.perHour())
    }

    @Test fun `follows a change of game`() {
        val meter = meter(30) { 90.5f - it * 10 / 60 }
        meter(15, meter = meter, from = 30) { 85.5f - (it - 30) * 50 / 60 }
        assertEquals(-50f, meter.perHour()!!, 6f)
    }

    @Test fun `slows down when the next step is overdue`() {
        val meter = meter(15) { 90.5f - it * 40 / 60 }
        meter(30, meter = meter, from = 15) { 80.5f }
        assertEquals(-5f, meter.perHour()!!, 3f)
    }

    @Test fun `plugging in, unplugging and sleep start afresh`() {
        val meter = meter(20, charge = true) { 90f - it * 40 / 60 }
        meter.add(Reading(21 * 60_000L, 76, pluggedIn = true, charge = 3_800_000))
        assertNull(meter.perHour())
        assertEquals(76, meter.start?.percent)
        meter.add(Reading(60 * 60_000L, 95, pluggedIn = true, charge = 4_750_000))
        assertEquals("after a long silence", 95, meter.start?.percent)
    }

    @Test fun `a gauge that corrects itself is not a drain`() {
        val meter = meter(20) { 90.5f - it * 40 / 60 }
        meter.add(Reading(20 * 60_000L + 30_000, 50, pluggedIn = false))
        assertNull(meter.perHour())
        assertEquals(50, meter.start?.percent)
    }

    @Test fun `time left`() {
        assertEquals(95, minutesLeft(62, -39.2f))
        assertEquals(30, minutesLeft(70, 60f))
        assertNull(minutesLeft(100, 0f))
        assertEquals(listOf("7 min", "35 min", "1 h", "1 h 35 min", "2 days"), listOf(7, 33, 58, 94, 4_000).map(::roughDuration))
    }

    @Test fun `rates read naturally`() =
        assertEquals(listOf("-38%", "+45%", "-4.2%", "+5%", "0%"), listOf(-38.4f, 45f, -4.2f, 5f, 0.01f).map(::signedPercent))
}
