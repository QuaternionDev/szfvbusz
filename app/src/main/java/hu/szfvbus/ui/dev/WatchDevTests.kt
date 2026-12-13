package hu.szfvbus.ui.dev

import android.content.Context
import hu.szfvbus.AppContainer
import hu.szfvbus.data.DevTools
import hu.szfvbus.data.TripWatch
import hu.szfvbus.data.TripWatchPlan
import hu.szfvbus.data.WatchOccurrence
import hu.szfvbus.data.WatchProgress
import hu.szfvbus.util.DevClock
import hu.szfvbus.util.TimeUtil
import hu.szfvbus.watch.TripWatchNotifier
import hu.szfvbus.watch.TripWatchScheduler
import hu.szfvbus.watch.TripWatchService
import hu.szfvbus.watch.WatchStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * A járatfigyelés fejlesztői tesztjei: az értesítések előnézete kitalált adatokkal, egy gyors végigjátszás,
 * és egy valódi járaton, gyorsított időben lefutó teljes figyelés.
 */
object WatchDevTests {
    private const val ID_PREFIX = "dev-watch-"

    /** A teszt felszállási megállója ennyi megálló után jön, hogy legyen mit visszaszámolni. */
    private const val MIN_STOPS_BEFORE = 3

    /** A teszt megállója legfeljebb ennyivel indul a kezdőállomás után, hogy a figyelés ablakába essen. */
    private const val MAX_RIDE_SEC = 15 * 60

    /** Az óra ennyivel a járat indulása elé kerül. */
    private const val LEAD_SEC = 90

    enum class Preview(val label: String) {
        STARTED("Elindult"),
        TWO_LEFT("Már csak 2 megálló"),
        ONE_LEFT("Már csak 1 megálló"),
        AT_STOP("A megállóban (GPS)"),
        SCHEDULED("Menetrend szerint"),
        GONE("Elment"),
        NOT_RUNNING("Nem közlekedik"),
    }

    private var demo: Job? = null

    /** Kitalált indulás az előnézetekhez; minden előnézet ugyanazt az értesítést cseréli. */
    private fun sample(): WatchOccurrence {
        val now = TimeUtil.nowSec()
        val date = TimeUtil.today()
        val scheduled = now + 6 * 60
        val watch = TripWatch(
            id = "${ID_PREFIX}preview",
            routeId = "",
            line = "32",
            headsign = "Lövölde utca",
            stopId = "",
            stopName = "Szent István tér",
            timeSec = (scheduled - TripWatchPlan.serviceDayStart(date)).toInt(),
            date = TimeUtil.serviceDate(date),
        )
        return WatchOccurrence(watch, date, scheduled)
    }

    fun preview(context: Context, kind: Preview) {
        demo?.cancel()
        val occurrence = sample()
        val status = WatchStatus(occurrence, null)
        val now = TimeUtil.nowSec()
        // Előbb eltüntetjük az előzőt, hogy az új felugró értesítésként jöjjön.
        TripWatchNotifier.cancel(context, occurrence.key)
        when (kind) {
            Preview.STARTED -> TripWatchNotifier.progress(
                context, status, WatchProgress.Coming(5, 6, now + 6 * 60, 120, true), alert = true,
            )
            Preview.TWO_LEFT -> TripWatchNotifier.progress(
                context, status, WatchProgress.Coming(2, 6, now + 3 * 60, 60, true), alert = true, first = false,
            )
            Preview.ONE_LEFT -> TripWatchNotifier.progress(
                context, status, WatchProgress.Coming(1, 6, now + 90, 60, true), alert = false, first = false,
            )
            Preview.AT_STOP -> TripWatchNotifier.progress(
                context, status, WatchProgress.Coming(0, 6, now + 20, 0, true), alert = true, first = false,
            )
            Preview.SCHEDULED -> TripWatchNotifier.progress(
                context, status, WatchProgress.Coming(4, 6, now + 5 * 60, 0, false), alert = true,
            )
            Preview.GONE -> TripWatchNotifier.gone(context, status, WatchProgress.Gone(now - 30, true), alert = true)
            Preview.NOT_RUNNING -> TripWatchNotifier.notRunning(context, occurrence)
        }
    }

    /**
     * A teljes menet néhány másodpercenként: elindul, fogynak a megállók, a megállóban áll, majd elmegy. Ahogy
     * élesben: az indulásnál, 2 megállónál és a megállónál szól, a többi frissítés csendes.
     */
    fun playDemo(context: Context, scope: CoroutineScope) {
        demo?.cancel()
        demo = scope.launch {
            val occurrence = sample()
            val status = WatchStatus(occurrence, null)
            TripWatchNotifier.cancel(context, occurrence.key)
            val total = 5
            for (left in total downTo 0) {
                val eta = TimeUtil.nowSec() + left * 60L + 20
                val coming = WatchProgress.Coming(left, total, eta, (total - left) * 30, true)
                TripWatchNotifier.progress(context, status, coming, alert = left == total || left == 2 || left == 0, first = left == total)
                delay(STEP_MS)
            }
            TripWatchNotifier.gone(context, status, WatchProgress.Gone(TimeUtil.nowSec(), true), alert = false)
        }
    }

    /**
     * Valódi figyelés gyorsított időben: egy hamarosan induló helyi járat egyik megállóját figyeli (legalább
     * [MIN_STOPS_BEFORE] megállóval a kezdőállomás után), az órát a járat indulása elé teszi [speed]-szeres
     * tempóval, és elindítja a pontos figyelést. A [groupName] megállóból indul, ha van, különben a
     * legforgalmasabból. Siker esetén igaz, és mindkét esetben egy üzenet.
     */
    suspend fun startLive(context: Context, container: AppContainer, groupName: String?, speed: Double): Pair<Boolean, String> {
        val transit = container.transit
        val net = transit.network()
        val group = groupName?.let { net.group(it) } ?: net.groups.maxByOrNull { it.lines.size }
            ?: return false to "Nincs megálló"
        val candidates = transit.departures(group.ids, count = 8, rangeSec = 12 * 3600, startTime = TimeUtil.nowSec() + 60)
            .filter { it.isLocal }
        for (dep in candidates) {
            val date = TimeUtil.serviceDateOf(dep.serviceDay)
            val trip = transit.trip(dep.tripId, date) ?: continue
            val start = trip.stops.firstOrNull()?.scheduledDeparture ?: continue
            // A legkésőbbi megálló, amely még belefér az időbe, de nem a végállomás.
            val board = (MIN_STOPS_BEFORE until trip.stops.lastIndex)
                .lastOrNull { trip.stops[it].scheduledDeparture - start <= MAX_RIDE_SEC }
                ?: continue
            val stop = trip.stops[board]
            stopLive(context, container)
            val watch = TripWatch(
                id = ID_PREFIX + UUID.randomUUID(),
                routeId = trip.routeId,
                line = trip.line,
                headsign = trip.headsign,
                isLocal = trip.isLocal,
                stopId = stop.stopId,
                stopName = stop.name,
                timeSec = (stop.scheduledDeparture - TripWatchPlan.serviceDayStart(date)).toInt(),
                date = TimeUtil.serviceDate(date),
                tripId = trip.tripId,
                precise = true,
            )
            container.prefs.saveTripWatch(watch)
            DevClock.set((start - LEAD_SEC) * 1000, speed)
            val label = "${trip.line} → ${trip.headsign}, ${stop.name} ${TimeUtil.clock(stop.scheduledDeparture)}"
            DevTools.update { it.copy(watchTest = label) }
            TripWatchService.start(context)
            return true to "$label (indul ${TimeUtil.clock(start)}-kor, $board megállóval előtte)"
        }
        return false to "${group.name}: a következő 12 órában nincs megfelelő helyi járat"
    }

    /** Leállítja a valódi tesztet: törli a tesztfigyeléseket és az értesítéseiket, és visszaállítja az órát. */
    suspend fun stopLive(context: Context, container: AppContainer) {
        val tests = container.prefs.tripWatches.first().filter { it.id.startsWith(ID_PREFIX) }
        tests.forEach { watch ->
            watch.serviceDate?.let { TripWatchNotifier.cancel(context, WatchOccurrence(watch, it, 0).key) }
        }
        container.prefs.removeTripWatches(tests.map { it.id }.toSet())
        if (DevTools.current.watchTest != null) {
            DevTools.update { it.copy(watchTest = null) }
            DevClock.reset()
        }
        TripWatchScheduler.schedule(context)
    }

    private const val STEP_MS = 3_000L
}
