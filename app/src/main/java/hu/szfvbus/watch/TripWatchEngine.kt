package hu.szfvbus.watch

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import hu.szfvbus.SzfvBusApp
import hu.szfvbus.data.TripWatchPlan
import hu.szfvbus.data.TransitRepository
import hu.szfvbus.data.WatchOccurrence
import hu.szfvbus.data.WatchProgress
import hu.szfvbus.data.model.Vehicle
import hu.szfvbus.util.TimeUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.concurrent.TimeUnit

/** A járatfigyelések ellenőrzése: a pontos figyelés szolgáltatása és a takarékos háttérmunka is ezt hívja. */
object TripWatchEngine {
    /** A szolgáltatás és a háttérmunka egyszerre is futhat; egy indulásról így is csak egyszer szólunk. */
    private val mutex = Mutex()

    /** A figyelt indulások járatai (indulás-kulcs → járat), hogy ne kelljen minden körben újra keresni. */
    private val trips = HashMap<String, String>()

    /**
     * Végignézi a most figyelt indulásokat: szól, ha a busz elindult, ha már csak 2 megálló van hátra, és ha
     * a megállóhoz ért; közben frissíti, hány megálló van még hátra, és lezárja azokat, amelyeknél a busz már
     * elhagyta a megállót. A még figyelt indulásokkal tér vissza.
     */
    suspend fun tick(context: Context): List<WatchStatus> = mutex.withLock {
        val container = (context.applicationContext as SzfvBusApp).container
        val prefs = container.prefs
        val now = TimeUtil.nowSec()
        val watches = prefs.tripWatches.first()
        val done = prefs.doneWatchOccurrences()
        val keepFrom = TimeUtil.serviceDate(Instant.ofEpochSecond(now).atZone(TimeUtil.ZONE).toLocalDate().minusDays(2))
        val due = TripWatchPlan.due(watches, now, done)
        trips.keys.retainAll(due.map { it.key }.toSet())
        val active = ArrayList<WatchStatus>()
        // A járművek helyzetét körönként legfeljebb egyszer kérdezzük le, és csak ha egy élő járatnak kell.
        var vehicles: List<Vehicle>? = null
        val vehiclesOnce: suspend () -> List<Vehicle> = {
            vehicles ?: container.transit.vehicles().also { vehicles = it }
        }
        for (occurrence in due) {
            val progress = try {
                check(container.transit, occurrence, now, vehiclesOnce)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Hálózati hiba: a következő körben újra próbáljuk, amíg az indulás ideje tart.
                null
            }
            val status = WatchStatus(occurrence, progress, trips[occurrence.key])
            val announced = occurrence.stageKey(TripWatchPlan.STAGE_START) in done
            when (progress) {
                null, is WatchProgress.Waiting -> active += status
                is WatchProgress.Coming -> {
                    // Minden hangos pontról egyszer szólunk; ha egyszerre több is új, akkor is csak egyszer.
                    val fresh = TripWatchPlan.alertStages(progress).map(occurrence::stageKey).filter { it !in done }
                    TripWatchNotifier.progress(context, status, progress, alert = fresh.isNotEmpty(), first = !announced)
                    fresh.forEach { prefs.markWatchOccurrence(it, keepFrom) }
                    active += status
                }
                is WatchProgress.Gone -> {
                    TripWatchNotifier.gone(context, status, progress, alert = !announced)
                    prefs.markWatchOccurrence(occurrence.key, keepFrom)
                }
                WatchProgress.NotRunning -> {
                    TripWatchNotifier.notRunning(context, occurrence)
                    prefs.markWatchOccurrence(occurrence.key, keepFrom)
                }
            }
        }
        // A lezajlott egyszeri figyelések maguktól eltűnnek a listából.
        val doneNow = prefs.doneWatchOccurrences()
        prefs.removeTripWatches(watches.filter { TripWatchPlan.expired(it, now, doneNow) }.map { it.id }.toSet())
        active
    }

    /** Hol tart a figyelt indulás busza; null, ha most nem állapítható meg. */
    private suspend fun check(
        transit: TransitRepository,
        occurrence: WatchOccurrence,
        now: Long,
        vehicles: suspend () -> List<Vehicle>,
    ): WatchProgress? {
        val tripId = trips[occurrence.key] ?: run {
            val departures = transit.departures(
                listOf(occurrence.watch.stopId),
                count = 100,
                rangeSec = 90 * 60,
                startTime = occurrence.scheduled - TripWatchPlan.QUERY_BEFORE_SEC,
            )
            val match = TripWatchPlan.match(occurrence, departures) ?: return WatchProgress.NotRunning
            match.tripId.also { trips[occurrence.key] = it }
        }
        val trip = transit.trip(tripId, occurrence.date)?.takeIf { it.stops.isNotEmpty() } ?: return null
        // A busz pozíciója csak élő járatnál van; a járműlista hibája miatt az idő szerinti állapot még jó.
        val vehicle = if (trip.isRealtime) {
            val realNow = System.currentTimeMillis() / 1000
            runCatching { vehicles() }.getOrNull()?.firstOrNull {
                it.tripId == tripId && (it.lastUpdated == 0L || realNow - it.lastUpdated <= TripWatchPlan.VEHICLE_MAX_AGE_SEC)
            }
        } else {
            null
        }
        return TripWatchPlan.progress(occurrence, trip, now, vehicle)
    }

    /** A felhasználó elhúzta az indulás értesítését: azt már nem követjük tovább. */
    suspend fun dismiss(context: Context, key: String) = mutex.withLock {
        val prefs = (context.applicationContext as SzfvBusApp).container.prefs
        val keepFrom = TimeUtil.serviceDate(TimeUtil.today().minusDays(2))
        prefs.markWatchOccurrence(key, keepFrom)
        trips.remove(key)
    }
}

/**
 * Az ébresztők és a háttérmunka beállítása a figyelések szerint. A pontos figyelés pontos ébresztővel
 * indítja az előtérszolgáltatást (csak ez indíthatja a háttérből); engedély nélkül, és a takarékos
 * figyelésnél a WorkManager ellenőriz néhány percenként.
 */
object TripWatchScheduler {
    private const val WORK = "trip-watch"
    private const val SAVER_INTERVAL_SEC = 2 * 60L
    private const val ACTION_ALARM = "hu.szfvbus.watch.ALARM"

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** A figyelések változása, indítás, újraindítás vagy egy ellenőrzés után hívandó. */
    suspend fun schedule(context: Context, fromWorker: Boolean = false) {
        val app = context.applicationContext
        val prefs = (app as SzfvBusApp).container.prefs
        val now = TimeUtil.nowSec()
        val done = prefs.doneWatchOccurrences()
        val upcoming = prefs.tripWatches.first().mapNotNull { TripWatchPlan.next(it, now, done) }
        val exact = canScheduleExact(app)
        val (precise, saver) = upcoming.partition { exact && it.watch.precise }

        val nextPrecise = precise.minOfOrNull { it.windowStart }
        if (nextPrecise == null) cancelAlarm(app) else setAlarm(app, maxOf(nextPrecise, now))

        val nextSaver = saver.minOfOrNull { if (it.windowStart <= now) now + SAVER_INTERVAL_SEC else it.windowStart }
        val work = WorkManager.getInstance(app)
        if (nextSaver == null) {
            if (!fromWorker) work.cancelUniqueWork(WORK)
            return
        }
        val request = OneTimeWorkRequestBuilder<TripWatchWorker>()
            .setInitialDelay((nextSaver - now).coerceAtLeast(0), TimeUnit.SECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        // A futó munkából a következő utána sorakozik, különben lecserélné (és leállítaná) önmagát.
        val policy = if (fromWorker) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
        work.enqueueUniqueWork(WORK, policy, request)
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, TripWatchReceiver::class.java).setAction(ACTION_ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun setAlarm(context: Context, atSec: Long) {
        val manager = context.getSystemService(AlarmManager::class.java)
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atSec * 1000, alarmIntent(context))
        } catch (_: SecurityException) {
            // Az engedélyt épp visszavonták; a következő ütemezés már a takarékos módot választja.
        }
    }

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context))
    }

    fun isAlarm(intent: Intent?) = intent?.action == ACTION_ALARM
}

/** A takarékos járatfigyelés háttérmunkája: ellenőriz, majd beütemezi a következő kört. */
class TripWatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        TripWatchEngine.tick(applicationContext)
        TripWatchScheduler.schedule(applicationContext, fromWorker = true)
        return Result.success()
    }
}
