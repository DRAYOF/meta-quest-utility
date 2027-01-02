package app.questbattery

import android.app.Application
import android.content.Context
import kotlinx.coroutines.MainScope

class BatteryApp : Application() {
    lateinit var monitor: BatteryMonitor
        private set
    lateinit var overlay: GameOverlay
        private set

    override fun onCreate() {
        super.onCreate()
        monitor = BatteryMonitor(this, MainScope())
        overlay = GameOverlay(this, getSharedPreferences("settings", MODE_PRIVATE))
    }
}

val Context.battery: BatteryApp get() = applicationContext as BatteryApp
