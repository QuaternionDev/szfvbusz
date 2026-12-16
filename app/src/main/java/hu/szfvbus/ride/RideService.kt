package hu.szfvbus.ride

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import hu.szfvbus.SzfvBusApp
import hu.szfvbus.data.model.RidePhase
import hu.szfvbus.data.model.RideStatus
import hu.szfvbus.data.model.TripDetails
import hu.szfvbus.util.DevClock
import hu.szfvbus.util.TimeUtil
import hu.szfvbus.util.enPlural
import hu.szfvbus.util.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Előtérszolgáltatás a „Felszállok” idejére: akkor is figyeli a járatot és rezeg a leszállás előtt, ha az
 * utas appot vált vagy lezárja a képernyőt. Amíg a térkép látszik, annak az adataiból dolgozik, egyébként
 * maga kérdezi le a járatot és a buszát.
 */
class RideService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wakeLock: PowerManager.WakeLock? = null
    private var foreground = false
    private var job: Job? = null
    private var lastNotification: Triple<String, String, Boolean>? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END) {
            // Az értesítés „Leszállok” gombja: a térkép is befejezi az utazást, a figyelés pedig leáll.
            RideSession.end()
            if (!foreground) stopSelf()
            return START_NOT_STICKY
        }
        // A foreground-indítást mindenképp nyugtázni kell, különben a rendszer leállítja az alkalmazást.
        if (!foreground) {
            RideAlerts.ensureChannels(this)
            showNotification(tr("Felszállok", "Board"), tr("A járat betöltése…", "Loading the trip…"), alightSoon = false)
        }
        if (RideSession.request.value == null) {
            stopRide()
            return START_NOT_STICKY
        }
        if (job == null) {
            acquireWakeLock()
            job = scope.launch { track() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        RideAlerts.cancelAlight(this)
        super.onDestroy()
    }

    private suspend fun track() {
        val repo = (application as SzfvBusApp).container.transit
        var arrivedSince: Long? = null
        var lastPhase: RidePhase? = null
        while (true) {
            val req = RideSession.request.value ?: break
            val snap = RideSession.snapshot.value?.takeIf { it.details.tripId == req.tripId }
            // Ha a térkép nem frissít, maga kérdezi le a járatot és a buszát.
            if (snap == null || SystemClock.elapsedRealtime() - snap.updatedAt > STALE_MS) {
                try {
                    val details = repo.trip(req.tripId, req.serviceDate) ?: snap?.details
                    if (details != null) {
                        val vehicles = repo.vehicles()
                        val vehicle = vehicles.firstOrNull { it.tripId == req.tripId }
                            ?: req.vehicleId?.let { id -> vehicles.firstOrNull { it.id == id } }
                        RideSession.publish(details, vehicle)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Hálózati hiba: a legutóbbi adatokkal és a menetrenddel számol tovább.
                }
            }

            val current = RideSession.snapshot.value?.takeIf { it.details.tripId == req.tripId }
            if (current != null) {
                val now = TimeUtil.nowSec()
                val status = RideSession.statusOf(req, current.details, current.vehicle, now)
                update(req, current.details, status, now, lastPhase)
                lastPhase = status.phase

                // A megérkezés után egy idő múlva magától véget ér, ha az utas elfelejtené befejezni.
                if (status.phase == RidePhase.ARRIVED) {
                    val since = arrivedSince ?: SystemClock.elapsedRealtime().also { arrivedSince = it }
                    if (!RideSession.mapVisible && SystemClock.elapsedRealtime() - since > AUTO_END_MS) {
                        RideSession.end()
                        break
                    }
                } else {
                    arrivedSince = null
                }
            }

            // Gyorsított fejlesztői időben sűrűbben, ahogy a térkép is.
            val tick = (TICK_MS / DevClock.speed).toLong().coerceAtLeast(MIN_TICK_MS)
            // Ha közben befejeződik vagy megváltozik az utazás (pl. új leszállási megálló), azonnal továbblép.
            withTimeoutOrNull(tick) { RideSession.request.first { it != req } }
        }
        stopRide()
    }

    private fun update(req: RideRequest, trip: TripDetails, status: RideStatus, now: Long, lastPhase: RidePhase?) {
        val target = trip.stops[status.targetIndex]
        val targetLabel = if (req.alightStopId != null) tr("Leszállás", "Get off") else tr("Végállomás", "Terminus")
        val title = "${trip.line} → ${trip.headsign}"
        val text = when (status.phase) {
            RidePhase.WAITING -> {
                val board = trip.stops[trip.indexOfStop(req.boardStopId, req.boardStopName) ?: 0]
                tr("Felszállás: ", "Board: ") + "${board.name}, ${TimeUtil.clock(board.expectedDeparture)} " +
                    "(${TimeUtil.relative(board.expectedDeparture, now)})"
            }
            RidePhase.RIDING -> {
                val next = status.nextIndex?.let { trip.stops.getOrNull(it) }
                tr("Következő: ", "Next: ") + "${next?.name.orEmpty()} · $targetLabel: ${target.name}, " +
                    "${TimeUtil.clock(target.expectedArrival)} · " +
                    tr("még ${status.stopsLeft} megálló", enPlural(status.stopsLeft, "1 more stop", "${status.stopsLeft} more stops"))
            }
            RidePhase.ALIGHT_NEXT ->
                if (req.alightStopId != null) tr("A következő megállónál szállj le: ", "Get off at the next stop: ") + target.name
                else tr("Következő: végállomás, ", "Next: terminus, ") + target.name
            RidePhase.ARRIVED -> tr("Megérkeztél: ", "You have arrived: ") + target.name
        }
        val alightSoon = status.phase == RidePhase.ALIGHT_NEXT || status.phase == RidePhase.ARRIVED
        showNotification(title, text, alightSoon)

        // Ha a leszállás előtti megálló kimaradt (pl. a busz gyorsan haladt), a megérkezéskor szól.
        val due = status.phase == RidePhase.ALIGHT_NEXT ||
            (status.phase == RidePhase.ARRIVED && lastPhase == RidePhase.RIDING)
        if (due && RideSession.claimAlert(req.tripId, status.targetIndex)) {
            val alertTitle = if (req.alightStopId != null) tr("A következő megállónál szállj le!", "Get off at the next stop!") else tr("Következő: végállomás", "Next: terminus")
            RideAlerts.alertAlight(this, alertTitle, "${target.name} · ${trip.line} → ${trip.headsign}")
        }
    }

    private fun showNotification(title: String, text: String, alightSoon: Boolean) {
        val key = Triple(title, text, alightSoon)
        if (foreground && key == lastNotification) return
        lastNotification = key
        val notification = RideAlerts.ongoing(this, title, text, alightSoon)
        if (!foreground) {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(RideAlerts.ONGOING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(RideAlerts.ONGOING_ID, notification)
            }
            foreground = true
        } else {
            try {
                NotificationManagerCompat.from(this).notify(RideAlerts.ONGOING_ID, notification)
            } catch (_: SecurityException) {
                // Értesítési engedély nélkül a szolgáltatás és a rezgés értesítés nélkül is működik.
            }
        }
    }

    private fun acquireWakeLock() {
        // Lezárt képernyőnél is ébren kell maradnia a lekérdezéseknek; a korlát csak biztonsági háló.
        wakeLock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SzfvBusz:ride")
            ?.apply {
                setReferenceCounted(false)
                acquire(MAX_RIDE_MS)
            }
    }

    private fun stopRide() {
        RideAlerts.cancelAlight(this)
        wakeLock?.takeIf { it.isHeld }?.release()
        foreground = false
        job = null
        lastNotification = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val ACTION_END = "hu.szfvbus.ride.END"
        private const val TICK_MS = 5_000L
        private const val MIN_TICK_MS = 500L

        /** Ennél régebbi adatnál a szolgáltatás maga kérdez le (a térkép 10 másodpercenként frissít). */
        private const val STALE_MS = 15_000L
        private const val AUTO_END_MS = 10 * 60 * 1000L
        private const val MAX_RIDE_MS = 4 * 60 * 60 * 1000L

        /** Elindítja a szolgáltatást a [RideSession]-ben már beállított utazáshoz. */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, RideService::class.java))
            } catch (_: IllegalStateException) {
                // A háttérből a rendszer nem engedi; a térkép látható állapotában ez nem fordul elő.
            }
        }

        fun endIntent(context: Context): PendingIntent = PendingIntent.getService(
            context,
            0,
            Intent(context, RideService::class.java).setAction(ACTION_END),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
