package app.questbattery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Everything known about the battery right now. Null means this headset does not report it. */
data class Battery(
    val percent: Int,
    val pluggedIn: Boolean,
    /** Percent per hour, negative while draining. Null while still measuring. */
    val perHour: Float? = null,
    /** Until full or until empty, whichever way it is heading. */
    val minutesLeft: Int? = null,
    /** Since measuring began, or since it was last plugged in, unplugged or woken up. */
    val stretchMinutes: Int = 0,
    val stretchPercent: Int = 0,
    val celsius: Float? = null,
    val volts: Float? = null,
    val watts: Float? = null,
    val fullMilliampHours: Int? = null,
    val chargeCycles: Int? = null,
) {
    val isFull get() = pluggedIn && percent >= 100
    val isLow get() = percent <= LOW && (perHour ?: if (pluggedIn) 1f else -1f) < 0
}

const val LOW = 20

/** Watches the battery for as long as the app is running. Main thread only. */
class BatteryMonitor(private val context: Context, scope: CoroutineScope) {
    private val manager = context.getSystemService(BatteryManager::class.java)
    private val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    private val meter = RateMeter()

    private val _battery = MutableStateFlow<Battery?>(null)
    val battery: StateFlow<Battery?> = _battery

    init {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = look(intent)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)?.let(::look)
        scope.launch {
            // Android only announces changes, and the rate also needs to know when nothing changed.
            while (true) {
                delay(LOOK_EVERY_MS)
                ContextCompat.registerReceiver(context, null, filter, ContextCompat.RECEIVER_NOT_EXPORTED)?.let(::look)
            }
        }
    }

    private fun look(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return
        val percent = level * 100 / scale
        val pluggedIn = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val charge = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER).takeIf { it > 0 }
        val now = SystemClock.elapsedRealtime()
        meter.add(Reading(now, percent, pluggedIn, charge))

        val perHour = meter.perHour()
        val start = meter.start
        val volts = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0).takeIf { it > 0 }?.let { it / 1000f }
        _battery.value = Battery(
            percent, pluggedIn, perHour,
            minutesLeft = if (perHour != null) minutesLeft(percent, perHour) else androidEstimate(pluggedIn),
            stretchMinutes = start?.let { ((now - it.at) / 60_000).toInt() } ?: 0,
            stretchPercent = start?.let { percent - it.percent } ?: 0,
            celsius = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0).takeIf { it != 0 }?.let { it / 10f },
            volts = volts,
            watts = volts?.let { v -> amps()?.let { it * v } },
            // Some devices count in other units, which gives sizes no headset battery has.
            fullMilliampHours = charge?.takeIf { percent >= 20 }?.let { it / 10 / percent }?.takeIf { it in 1_000..30_000 },
            chargeCycles = intent.getIntExtra(EXTRA_CYCLE_COUNT, 0).takeIf { it > 0 },
        )
    }

    /** Always positive, because devices disagree on which direction counts as negative. */
    private fun amps(): Float? {
        val raw = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (raw == 0 || raw == Int.MIN_VALUE) return null
        // Meant to be microamps, but some devices give milliamps.
        val size = abs(raw.toFloat())
        return if (size < 20_000) size / 1_000 else size / 1_000_000
    }

    private fun androidEstimate(pluggedIn: Boolean): Int? =
        if (pluggedIn) manager.computeChargeTimeRemaining().takeIf { it > 0 }?.let { (it / 60_000).toInt() } else null

    private companion object {
        const val LOOK_EVERY_MS = 30_000L

        /** BatteryManager.EXTRA_CYCLE_COUNT, which older versions do not know by name. */
        const val EXTRA_CYCLE_COUNT = "android.os.extra.CYCLE_COUNT"
    }
}
