package hu.szfvbus.watch

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import hu.szfvbus.SzfvBusApp
import hu.szfvbus.util.DevClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A pontos járatfigyelés előtérszolgáltatása: az indulás előtti fél órától addig, amíg a busz el nem hagyja
 * a megállót, sűrűn ellenőriz, így lezárt telefonnál is pár másodpercen belül szól és frissít. Amint minden
 * figyelt indulás lezárult, leáll.
 */
class TripWatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var foreground = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A foreground-indítást mindenképp nyugtázni kell, különben a rendszer leállítja az alkalmazást.
        if (!foreground) {
            val notification = TripWatchNotifier.ongoing(this, emptyList())
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(TripWatchNotifier.ONGOING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(TripWatchNotifier.ONGOING_ID, notification)
            }
            foreground = true
        }
        if (job == null) {
            acquireWakeLock()
            job = scope.launch { watch() }
        }
        return START_NOT_STICKY
    }

    private suspend fun watch() {
        try {
            while (true) {
                val active = TripWatchEngine.tick(this).filter { it.occurrence.watch.precise }
                if (active.isEmpty()) break
                TripWatchNotifier.updateOngoing(this, TripWatchNotifier.ongoing(this, active))
                // A fejlesztői gyorsított időben a lekérdezések is sűrűbbek.
                delay((TICK_MS / DevClock.speed).toLong().coerceAtLeast(MIN_TICK_MS))
            }
        } finally {
            // A következő pontos figyelés ébresztője (vagy a takarékos munka) a leállás előtt beáll.
            (application as SzfvBusApp).container.scope.launch { TripWatchScheduler.schedule(applicationContext) }
            wakeLock?.takeIf { it.isHeld }?.release()
            job = null
            foreground = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        // Lezárt képernyőnél is ébren kell maradnia a lekérdezéseknek; a korlát csak biztonsági háló.
        wakeLock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SzfvBusz:tripwatch")
            ?.apply {
                setReferenceCounted(false)
                acquire(MAX_RUN_MS)
            }
    }

    companion object {
        private const val TICK_MS = 20_000L
        private const val MIN_TICK_MS = 3_000L
        private const val MAX_RUN_MS = 90 * 60 * 1000L

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, TripWatchService::class.java))
            } catch (_: IllegalStateException) {
                // A rendszer most nem engedi; a következő ütemezés (pl. az app megnyitása) újra próbálja.
            }
        }
    }
}

/**
 * A pontos figyelés ébresztője indítja a szolgáltatást; újraindítás, frissítés, időátállítás vagy az
 * ébresztési engedély változása után újraütemez. Az elhúzott értesítés indulását lezárja.
 */
class TripWatchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (TripWatchScheduler.isAlarm(intent)) {
            TripWatchService.start(context)
            return
        }
        val dismissed = intent?.takeIf { it.action == TripWatchNotifier.ACTION_DISMISS }?.getStringExtra(TripWatchNotifier.EXTRA_KEY)
        if (dismissed == null && intent?.action !in RESCHEDULE_ACTIONS) return
        val pending = goAsync()
        (context.applicationContext as SzfvBusApp).container.scope.launch {
            try {
                if (dismissed != null) TripWatchEngine.dismiss(context, dismissed)
                TripWatchScheduler.schedule(context)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val RESCHEDULE_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
