package com.filmenglish.player

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import java.util.concurrent.CancellationException

@androidx.media3.common.util.UnstableApi
internal object AiProtection {
    @Volatile var watching = false

    fun workers(context: Context): Int {
        val power = context.getSystemService(PowerManager::class.java)
        val thermal = if (Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus ?: 0 else 0
        return PipelineRules.workers(Runtime.getRuntime().availableProcessors(), thermal, watching)
    }

    // Only digital near-silence; quiet speech and music are deliberately retained.
    fun silent(pcm: ShortArray, used: Int): Boolean {
        if (used <= 0) return false
        for (i in 0 until used) if (kotlin.math.abs(pcm[i].toInt()) > 2) return false
        return true
    }

    fun awaitSafe(context: Context, cancelled: () -> Boolean, percent: Int) {
        val power = context.getSystemService(PowerManager::class.java)
        var cooling = false
        while (true) {
            if (cancelled()) throw CancellationException()
            val battery =
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
            val low = !plugged && level >= 0 && scale > 0 && level * 100L <= scale * 15L
            val thermal = if (Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus ?: 0 else 0
            if (thermal >= 3) cooling = true
            if (thermal <= 1) cooling = false
            if (!low && !cooling) return
            val reason =
                if (cooling) "Telefon soğuyana kadar bekleniyor"
                else "Pil %15 veya altında; şarj bekleniyor"
            AiWorkService.progress(percent.coerceIn(0, 99), reason)
            SystemClock.sleep(2000)
        }
    }
}
