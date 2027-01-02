package app.questbattery

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** One look at the battery. [at] is in milliseconds since the headset started, sleep included. */
data class Reading(
    val at: Long,
    val percent: Int,
    val pluggedIn: Boolean,
    /** Charge left in microamp hours. Finer than [percent], but not every device reports it. */
    val charge: Int? = null,
)

/**
 * Works out how fast the battery fills or drains.
 *
 * Holds the current stretch only: plugging in, unplugging, a long silence such as sleep, or the
 * gauge correcting itself starts afresh, so an hour on the charger never blurs into the next game.
 */
class RateMeter {
    private val recent = ArrayDeque<Reading>()

    /** The moments the percentage changed. The first reading is not one: that was mid-percent. */
    private val steps = ArrayDeque<Reading>()

    /** Where the current stretch began. */
    var start: Reading? = null
        private set

    fun add(new: Reading) {
        val last = recent.lastOrNull()
        if (last == null || last.pluggedIn != new.pluggedIn || new.at - last.at > SILENCE_MS || jumped(last, new)) {
            recent.clear()
            steps.clear()
            start = new
        } else if (last.percent != new.percent) {
            steps += new
        }
        recent += new
        while (new.at - recent.first().at > WINDOW_MS) recent.removeFirst()
        while (steps.isNotEmpty() && new.at - steps.first().at > LONGEST_MS) steps.removeFirst()
    }

    /** No battery moves this fast: the gauge corrected itself. */
    private fun jumped(last: Reading, new: Reading): Boolean {
        val change = abs(new.percent - last.percent)
        return change > 3 && change > FASTEST * hours(new.at - last.at)
    }

    /** Percent per hour, negative while draining. Null until there is enough to go on. */
    fun perHour(): Float? = fromCharge() ?: fromSteps()

    private fun fromCharge(): Float? {
        val last = recent.lastOrNull() ?: return null
        val first = recent.firstOrNull { it.charge != null } ?: return null
        val now = last.charge ?: return null
        if (now <= 0 || last.percent <= 0 || last.at - first.at < SHORTEST_MS) return null
        val change = now - first.charge!!
        if (change == 0) return null // Perhaps it only moves together with the percentage.
        val full = now * 100f / last.percent
        return change / full * 100 / hours(last.at - first.at)
    }

    private fun fromSteps(): Float? {
        val last = steps.lastOrNull() ?: return null
        // The latest stretch that says enough, so that a new game shows up soon.
        val first = steps.lastOrNull { abs(last.percent - it.percent) >= 2 && last.at - it.at >= SHORTEST_MS } ?: return null
        val change = last.percent - first.percent
        val speed = abs(change) / hours(last.at - first.at)
        // When the next step is overdue, the battery has slowed down.
        val atMost = (abs(change) + 1) / hours(recent.last().at - first.at)
        return min(speed, atMost) * if (change < 0) -1 else 1
    }

    private fun hours(ms: Long) = ms / 3_600_000f

    private companion object {
        const val SHORTEST_MS = 2 * 60_000L
        const val WINDOW_MS = 10 * 60_000L
        const val LONGEST_MS = 60 * 60_000L
        const val SILENCE_MS = 5 * 60_000L
        const val FASTEST = 300
    }
}

/** Minutes until full or empty at [perHour]. Null when it is barely moving. */
fun minutesLeft(percent: Int, perHour: Float): Int? = when {
    perHour >= BARELY -> ((100 - percent) / perHour * 60).roundToInt()
    perHour <= -BARELY -> (percent / -perHour * 60).roundToInt()
    else -> null
}

private const val BARELY = 0.5f

/** "12 min", "1 h 35 min" or "2 days". From half an hour up it rounds to 5 minutes, as it is an estimate. */
fun roughDuration(minutes: Int): String {
    val rough = if (minutes < 30) minutes else (minutes + 2) / 5 * 5
    val hours = rough / 60
    return when {
        rough < 60 -> "$rough min"
        hours >= 48 -> "${hours / 24} days"
        rough % 60 == 0 -> "$hours h"
        else -> "$hours h ${rough % 60} min"
    }
}

/** "+45%" or "-38%", with a decimal only when it is slow enough to matter. */
fun signedPercent(value: Float): String {
    val size = abs(value)
    val number = if (size < 9.95f) "%.1f".format(java.util.Locale.ROOT, size) else "${size.roundToInt()}"
    return when (number) {
        "0.0" -> "0%"
        else -> (if (value < 0) "-" else "+") + number.removeSuffix(".0") + "%"
    }
}
