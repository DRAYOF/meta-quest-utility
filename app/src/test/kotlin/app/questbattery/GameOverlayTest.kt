package app.questbattery

import org.junit.Assert.assertEquals
import org.junit.Test

class GameOverlayTest {
    private fun line(percent: Int, pluggedIn: Boolean, perHour: Float?) =
        GameOverlay.line(Battery(percent, pluggedIn, perHour, perHour?.let { minutesLeft(percent, it) }))

    @Test fun `says how fast and how long`() {
        assertEquals("-38%/h, 1 h 40 min left", line(62, false, -38f))
        assertEquals("<color=#8FD694>+60%/h, full in 40 min</color>", line(60, true, 60f))
        assertEquals("0%/h", line(60, false, 0f))
    }

    @Test fun `before there is a rate`() {
        assertEquals("Measuring", line(62, false, null))
        assertEquals("<color=#8FD694>Charging</color>", line(62, true, null))
        assertEquals("<color=#8FD694>Full</color>", line(100, true, null))
    }

    @Test fun `stands out when low, even on a charger that cannot keep up`() {
        assertEquals("<color=#FF7A70>LOW -40%/h, 23 min left</color>", line(15, false, -40f))
        assertEquals("<color=#FF7A70>LOW -5%/h, 2 h left</color>", line(10, true, -5f))
        assertEquals("<color=#8FD694>+50%/h, full in 1 h 40 min</color>", line(15, true, 50f))
    }
}
