package app.questbattery

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.core.content.edit
import androidx.core.net.toUri
import com.oculus.metrics.OVRMetricsToolClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Where the readout sits, in degrees from straight ahead. */
enum class Place(val label: String, val pitch: Float, val yaw: Float) {
    TOP_LEFT("Top left", 20f, -20f), TOP("Top", 20f, 0f), TOP_RIGHT("Top right", 20f, 20f),
    BOTTOM_LEFT("Bottom left", -20f, -20f), BOTTOM("Bottom", -20f, 0f), BOTTOM_RIGHT("Bottom right", -20f, 20f),
}

enum class TextSize(val label: String, val scale: Float) { SMALL("Small", 1f), MEDIUM("Medium", 1.5f), LARGE("Large", 2f) }

data class OverlayChoice(val on: Boolean, val place: Place, val size: TextSize)

/**
 * The readout over games.
 *
 * Meta documents no way for an ordinary app to draw over a VR game. Its free OVR Metrics Tool can, and
 * takes settings and a line of text from other apps, so this hands it the battery. See Meta's page:
 * https://developers.meta.com/vr/documentation/native/android/ts-ovrmetricstool/
 */
class GameOverlay(private val context: Context, private val prefs: SharedPreferences) {
    private val _choice = MutableStateFlow(
        OverlayChoice(
            on = prefs.getBoolean("overlay", false),
            place = Place.entries.firstOrNull { it.name == prefs.getString("place", null) } ?: Place.TOP_RIGHT,
            size = TextSize.entries.firstOrNull { it.name == prefs.getString("size", null) } ?: TextSize.SMALL,
        ),
    )
    val choice: StateFlow<OverlayChoice> = _choice

    fun toolInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(TOOL, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun set(new: OverlayChoice) {
        prefs.edit { putBoolean("overlay", new.on).putString("place", new.place.name).putString("size", new.size.name) }
        _choice.value = new
        if (new.on) show(new) else command("DISABLE_OVERLAY")
    }

    /** Sends the settings again, in case the tool was installed or reset since. */
    fun restore() = _choice.value.let { if (it.on) show(it) }

    private fun show(choice: OverlayChoice) {
        command("ENABLE_OVERLAY") {
            putExtra("headlocked", true)
            putExtra("pitch", choice.place.pitch)
            putExtra("yaw", choice.place.yaw)
            putExtra("scale", choice.size.scale)
        }
        command("DISABLE_GRAPH") // Otherwise it also shows a frame rate graph.
        command("ENABLE_STATS")
        command("ENABLE_STAT") { putExtra("stat", "battery_level_percentage") }
    }

    private fun command(action: String, extras: Intent.() -> Unit = {}) = context.sendBroadcast(
        Intent("$TOOL.$action").setClassName(TOOL, "$TOOL.SettingsBroadcastReceiver")
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES).apply(extras),
    )

    /** Puts [line] under the numbers the tool shows itself. Blocking. False if the tool did not get it. */
    fun say(line: String): Boolean =
        // It answers true even while nothing is connected, so the error is what counts.
        OVRMetricsToolClient.setOverlayDebugString(context, line) && OVRMetricsToolClient.getError().isNullOrEmpty()

    fun connect() = OVRMetricsToolClient.bind(context)

    fun disconnect() = OVRMetricsToolClient.shutdown(context)

    fun openTool(): Intent = context.packageManager.getLaunchIntentForPackage(TOOL) ?: Intent(Intent.ACTION_VIEW, "omms://app".toUri())

    companion object {
        private const val TOOL = "com.oculus.ovrmonitormetricsservice"
        const val STORE_PAGE = "https://www.meta.com/experiences/ovr-metrics-tool/2372625889463779/"

        /** The rate and time left. The tool shows the percentage itself, just above. */
        fun line(battery: Battery): String {
            val perHour = battery.perHour
            val words = when {
                battery.isFull -> "Full"
                perHour == null -> if (battery.pluggedIn) "Charging" else "Measuring"
                battery.minutesLeft == null -> "${signedPercent(perHour)}/h"
                perHour > 0 -> "${signedPercent(perHour)}/h, full in ${roughDuration(battery.minutesLeft)}"
                else -> "${signedPercent(perHour)}/h, ${roughDuration(battery.minutesLeft)} left"
            }
            return when {
                battery.isLow -> "<color=#FF7A70>LOW $words</color>"
                battery.pluggedIn && (perHour ?: 1f) > 0 -> "<color=#8FD694>$words</color>"
                else -> words
            }
        }
    }
}
