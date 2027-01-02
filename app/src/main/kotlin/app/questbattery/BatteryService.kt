package app.questbattery

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps measuring and feeding the readout while a game is in front. Runs while the readout is on. */
class BatteryService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var feeding = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(this, 1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (!feeding) {
            feeding = true
            scope.launch { feed() }
        }
        return START_STICKY
    }

    private suspend fun feed() {
        val overlay = battery.overlay
        var connected = false
        var misses = 0
        overlay.restore()
        overlay.connect()
        while (true) {
            // It forgets the line after a while, so keep repeating it.
            delay(if (connected) 1_000 else 5_000)
            val line = battery.monitor.battery.value?.let(GameOverlay::line) ?: continue
            if (overlay.say(line)) {
                if (!connected) Log.i("QuestBattery", "Readout connected")
                connected = true
                misses = 0
            } else {
                // After the tool closed or was updated, only a fresh connection gets through.
                if (connected || ++misses % 6 == 0) overlay.disconnect()
                if (connected) Log.i("QuestBattery", "Readout lost, connecting again")
                connected = false
                overlay.connect()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        battery.overlay.disconnect()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Battery readout", NotificationManager.IMPORTANCE_MIN),
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_battery)
            .setContentTitle("Battery readout is on")
            .setContentText("Open Quest Battery to change it or turn it off.")
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .build()
    }

    companion object {
        private const val CHANNEL = "readout"

        /** Starts or stops the service to match the user's choice. */
        fun update(context: Context) {
            val intent = Intent(context, BatteryService::class.java)
            if (context.battery.overlay.choice.value.on) ContextCompat.startForegroundService(context, intent) else context.stopService(intent)
        }
    }
}

/** Brings the readout back after a restart or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            BatteryService.update(context)
        }
    }
}
