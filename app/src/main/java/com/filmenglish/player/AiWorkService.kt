package com.filmenglish.player

import android.app.*
import android.content.*
import android.os.*
import java.util.concurrent.atomic.AtomicBoolean

@androidx.media3.common.util.UnstableApi
class AiWorkService : Service() {
    companion object {
        private const val CHANNEL = "ai_work"
        private const val ID = 931
        @Volatile private var pending: (() -> Unit)? = null
        @Volatile private var token: AtomicBoolean? = null
        @Volatile private var instance: AiWorkService? = null
        val busy: Boolean
            get() = token != null

        fun requestStop() {
            token?.set(true)
        }

        @Synchronized
        fun launch(context: Context, cancel: AtomicBoolean, work: () -> Unit) {
            check(!busy) { "AI işlemi zaten sürüyor" }
            token = cancel
            pending = work
            try {
                val intent = Intent(context, AiWorkService::class.java)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (e: Exception) {
                pending = null
                token = null
                throw e
            }
        }

        fun progress(p: Int, message: String) {
            instance?.publish(p, message)
        }

        @Synchronized
        fun complete(message: String) {
            val service = instance
            if (service == null) {
                token = null
                pending = null
            } else service.finishWork(message)
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null
    private var running = false
    private var lastPublish = 0L
    private val manager
        get() = requireNotNull(getSystemService(NotificationManager::class.java))

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        if (Build.VERSION.SDK_INT >= 26)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    "AI altyazı işlemleri",
                    NotificationManager.IMPORTANCE_LOW,
                )
            )
    }

    private fun notification(p: Int, message: String, ongoing: Boolean): Notification {
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, AiWorkService::class.java).setAction("STOP"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val b =
            if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL)
            else Notification.Builder(this)
        b.setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Film English • AI Altyazı")
            .setContentText(message.replace('\n', ' '))
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
        if (ongoing)
            b.setProgress(100, p.coerceIn(0, 100), false)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Durdur", stop)
        return b.build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            token?.set(true)
            if (running) manager.notify(ID, notification(0, "Mevcut işlem bitince duracak…", true))
            else stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        val work = pending
        if (work == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(ID, notification(0, "Hazırlanıyor…", true))
        pending = null
        running = true
        wake =
            requireNotNull(getSystemService(PowerManager::class.java))
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FilmEnglish:AI")
                .apply {
                    setReferenceCounted(false)
                    acquire(6 * 60 * 60 * 1000L)
                }
        Thread {
                try {
                    work()
                } catch (t: Throwable) {
                    val reason = "AI işlemi başarısız. " + (t.message ?: t.javaClass.simpleName)
                    AiRun.failed(reason)
                    complete(reason)
                }
            }
            .start()
        return START_NOT_STICKY
    }

    private fun publish(p: Int, message: String) {
        main.post {
            if (
                running &&
                    token?.get() == false &&
                    SystemClock.elapsedRealtime() - lastPublish >= 750
            ) {
                lastPublish = SystemClock.elapsedRealtime()
                manager.notify(ID, notification(p, message, true))
            }
        }
    }

    private fun finishWork(message: String) {
        main.post {
            if (!running) return@post
            running = false
            token = null
            pending = null
            wake?.let { if (it.isHeld) it.release() }
            wake = null
            stopForeground(true)
            manager.notify(ID + 1, notification(100, message, false))
            stopSelf()
        }
    }

    override fun onDestroy() {
        token?.set(true)
        if (!running) {
            token = null
            pending = null
        }
        wake?.let { if (it.isHeld) it.release() }
        if (instance === this) instance = null
        super.onDestroy()
    }
}
