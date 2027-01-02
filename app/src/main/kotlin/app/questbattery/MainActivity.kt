package app.questbattery

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    private val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private var toolInstalled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, whatever the system theme.
        enableEdgeToEdge(SystemBarStyle.dark(AndroidColor.TRANSPARENT), SystemBarStyle.dark(AndroidColor.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme = colors, typography = type) {
                Surface(Modifier.fillMaxSize()) {
                    val now by battery.monitor.battery.collectAsStateWithLifecycle()
                    BoxWithConstraints(Modifier.safeDrawingPadding()) {
                        val small = maxHeight < 320.dp
                        when (val seen = now) {
                            null -> Box(Modifier.fillMaxSize(), Alignment.Center) { Body("This headset does not report its battery.") }
                            else -> if (small) SmallWindow(seen) else FullWindow(seen)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        toolInstalled = battery.overlay.toolInstalled()
        BatteryService.update(this)
    }

    /** For keeping open beside something else. */
    @Composable
    private fun SmallWindow(now: Battery) = Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Level(now) }

    @Composable
    private fun FullWindow(now: Battery) = Column(
        Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(Modifier.fillMaxWidth()) { Box(Modifier.padding(20.dp)) { Level(now) } }
        OverGames()
        Details(now)
    }

    @Composable
    private fun Level(now: Battery) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val perHour = now.perHour
        val filling = now.pluggedIn && (perHour ?: 1f) >= 0
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                painterResource(if (now.pluggedIn) R.drawable.ic_battery_charging else R.drawable.ic_battery),
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                tint = when {
                    now.isLow -> MaterialTheme.colorScheme.error
                    filling -> chargingGreen
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            Text("${now.percent}%", fontSize = 56.sp, lineHeight = 60.sp)
        }
        Text(
            when {
                now.isFull -> "Fully charged"
                perHour == null -> if (now.pluggedIn) "Charging, measuring how fast" else "Measuring how fast it drains"
                else -> "${signedPercent(perHour)} an hour"
            },
            style = MaterialTheme.typography.titleLarge,
        )
        if (!now.isFull) {
            now.minutesLeft?.let { Body(if (filling) "Full in about ${roughDuration(it)}" else "About ${roughDuration(it)} left") }
        }
        if (now.pluggedIn && perHour != null && perHour < 0) Body("Plugged in, but using more than the charger gives.")
    }

    @Composable
    private fun OverGames() = Section("Show over games") {
        val choice by battery.overlay.choice.collectAsStateWithLifecycle()
        fun change(new: OverlayChoice) {
            battery.overlay.set(new)
            BatteryService.update(this@MainActivity)
            if (new.on && !choice.on && Build.VERSION.SDK_INT >= 33) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!toolInstalled) {
            Body("Needs OVR Metrics Tool, a free app by Meta that can draw over VR games.")
            OutlinedButton({ open(Intent(Intent.ACTION_VIEW, GameOverlay.STORE_PAGE.toUri())) }, Modifier.heightIn(52.dp)) {
                Text("Get OVR Metrics Tool")
            }
        } else {
            Row(
                Modifier.fillMaxWidth().toggleable(choice.on, role = Role.Switch) { change(choice.copy(on = it)) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Battery readout", style = MaterialTheme.typography.bodyLarge)
                    Body("Level, rate and time left")
                }
                Switch(choice.on, onCheckedChange = null)
            }
            if (choice.on) {
                Choices(Place.entries, choice.place, Place::label) { change(choice.copy(place = it)) }
                Choices(TextSize.entries, choice.size, TextSize::label) { change(choice.copy(size = it)) }
                Body(
                    "Do this once: open OVR Metrics Tool and switch on Enable Persistent Overlay and Display Debug Data " +
                        "on Overlay. If the level is missing, tick Battery Level on its Stats tab. Then restart your game.",
                )
                OutlinedButton({ open(battery.overlay.openTool()) }, Modifier.heightIn(52.dp)) { Text("Open OVR Metrics Tool") }
            }
        }
    }

    @Composable
    private fun <T> Choices(all: List<T>, chosen: T, label: (T) -> String, onChoose: (T) -> Unit) =
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
            all.forEach { FilterChip(it == chosen, { onChoose(it) }, { Text(label(it)) }, Modifier.heightIn(48.dp)) }
        }

    @Composable
    private fun Details(now: Battery) = Section("Details") {
        val change = when {
            now.stretchPercent == 0 -> "no change"
            else -> "${abs(now.stretchPercent)}% ${if (now.stretchPercent < 0) "used" else "added"}"
        }
        Detail("Measured so far", "${roughDuration(now.stretchMinutes)}, $change")
        now.watts?.let { Detail("Power", "%.1f W".format(Locale.ROOT, it)) }
        now.celsius?.let { Detail("Temperature", "%.0f °C".format(Locale.ROOT, it)) }
        now.volts?.let { Detail("Voltage", "%.2f V".format(Locale.ROOT, it)) }
        now.fullMilliampHours?.let { Detail("Holds when full", "about $it mAh") }
        now.chargeCycles?.let { Detail("Charge cycles", "$it") }
    }

    @Composable
    private fun Detail(name: String, value: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Body(name, Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }

    private fun open(intent: Intent) = try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Nothing on this headset can open it. The guide names the app to look for.
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

@Composable
private fun Body(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

private val chargingGreen = Color(0xFF8FD694)

// Meta advises against pure black and white, which glare in the headset.
private val colors = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF10233F),
    secondaryContainer = Color(0xFF3B4D6B),
    onSecondaryContainer = Color(0xFFDADADA),
    background = Color(0xFF1C1E21),
    onBackground = Color(0xFFDADADA),
    surface = Color(0xFF1C1E21),
    onSurface = Color(0xFFDADADA),
    onSurfaceVariant = Color(0xFFB8BCC2),
    surfaceContainerHighest = Color(0xFF2B2E33),
    error = Color(0xFFF2A59D),
)

private val type = Typography(
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 28.sp),
    bodyLarge = TextStyle(fontSize = 18.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
)
