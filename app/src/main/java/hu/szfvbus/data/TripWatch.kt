package hu.szfvbus.data

import hu.szfvbus.data.model.Departure
import hu.szfvbus.data.model.GeoPoint
import hu.szfvbus.data.model.TripDetails
import hu.szfvbus.data.model.Vehicle
import hu.szfvbus.util.TimeUtil
import hu.szfvbus.util.distanceM
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs

/**
 * Járatfigyelés (egyéni értesítés): az adott megállóból adott időben induló járatról szól, amikor elindul
 * (élőben vagy menetrend szerint), majd megállóról megállóra mutatja, mennyi van még hátra a megállóig.
 */
@Serializable
data class TripWatch(
    val id: String,
    val routeId: String,
    val line: String,
    val headsign: String,
    val isLocal: Boolean = true,
    val stopId: String,
    val stopName: String,
    /** Az indulás a megállóból, az üzemnap kezdete óta eltelt másodpercben (24 órán túl is lehet). */
    val timeSec: Int,
    /** Egyszeri figyelésnél az üzemnap (yyyyMMdd); ismétlődőnél null. */
    val date: String? = null,
    /** Ismétlődő figyelésnél a hét napjai (1 = hétfő … 7 = vasárnap). */
    val days: Set<Int> = emptySet(),
    /** A járat azonosítója, ha egy konkrét indulásból készült; a menetrendi egyezés mellett ezt is keressük. */
    val tripId: String? = null,
    /** Pontos figyelés: előtérszolgáltatás a figyelés idejére; különben a rendszer ütemezi a háttérellenőrzést. */
    val precise: Boolean = true,
    val enabled: Boolean = true,
) {
    val repeating: Boolean get() = date == null

    val serviceDate: LocalDate? get() = date?.let { runCatching { LocalDate.parse(it, TimeUtil.serviceDateFormat) }.getOrNull() }
}

/** Egy figyelés egy adott napi indulása. */
data class WatchOccurrence(val watch: TripWatch, val date: LocalDate, val scheduled: Long) {
    /** A már lezárt indulások nyilvántartásának kulcsa. */
    val key: String get() = "${watch.id}@${TimeUtil.serviceDate(date)}"

    /** Jelzi, hogy az indulás egy hangos pontjáról (lásd [TripWatchPlan.alertStages]) már szóltunk. */
    fun stageKey(stage: String): String = "$key!$stage"

    /** Ettől kezdve figyeljük a járatot. */
    val windowStart: Long get() = scheduled - TripWatchPlan.LEAD_SEC

    /** Eddig figyeljük az indulást: egy késő busz is beérhet addig. */
    val windowEnd: Long get() = scheduled + TripWatchPlan.LATE_SEC
}

/** A figyelt busz helyzete a felszállási megállóhoz képest. */
sealed interface WatchProgress {
    /** Még nem indult el; [startsAt]-kor indul a kezdőállomásról. */
    data class Waiting(val startsAt: Long, val eta: Long, val realtime: Boolean) : WatchProgress

    /**
     * Úton van a megálló felé. [stopsLeft]: hány megállót ér még el addig, a felszállásit is beleértve
     * (1 = a következő megálló az; 0 = a GPS szerint épp ott van, vagy a kezdőállomásról hamarosan indul).
     * [eta]: mikor indul a megállóból.
     */
    data class Coming(
        val stopsLeft: Int,
        val stopsTotal: Int,
        val eta: Long,
        val delaySec: Int,
        val realtime: Boolean,
    ) : WatchProgress

    /** Már elhagyta a megállót [at]-kor. */
    data class Gone(val at: Long, val realtime: Boolean) : WatchProgress

    /** Aznap nincs ilyen indulás a menetrendben (pl. ünnepnap). */
    data object NotRunning : WatchProgress
}

/** A járatfigyelések időzítése és kiértékelése; a hálózattól és az Androidtól független, így tesztelhető. */
object TripWatchPlan {
    /** Ennyivel az indulás előtt kezdjük figyelni a járatot. */
    const val LEAD_SEC = 30 * 60

    /** A menetrendi indulás után eddig követjük még a (késő) buszt; utána szó nélkül kimarad. */
    const val LATE_SEC = 30 * 60

    /** Ha a felszállási megálló a kezdőállomás, az indulás előtt ennyivel szólunk (élő adatnál már előbb). */
    const val FIRST_STOP_NOTICE_SEC = 5 * 60

    /** Az indulások lekérdezése ennyivel a menetrendi idő előtt kezdődik, hogy a korábban járó busz is meglegyen. */
    const val QUERY_BEFORE_SEC = 40 * 60

    /** Ennyi méteren belül a busz a GPS szerint a megállónál van. */
    const val AT_STOP_M = 50.0

    /** Ennél régebbi járműpozíciót nem veszünk figyelembe. */
    const val VEHICLE_MAX_AGE_SEC = 120

    /** Az értesítés hangos pontjai: az indulás, a „Már csak 2 megálló”, és amikor a megállóhoz ér. */
    const val STAGE_START = "start"
    const val STAGE_NEAR = "near"
    const val STAGE_AT = "at"

    /** A menetrendi idő egyezésének tűrése. */
    private const val MATCH_TOLERANCE_SEC = 60

    /** Az üzemnap kezdete a GTFS szerint: a nap dele mínusz 12 óra (az óraátállítás napján is). */
    fun serviceDayStart(date: LocalDate): Long =
        date.atTime(12, 0).atZone(TimeUtil.ZONE).toEpochSecond() - 12 * 3600

    fun runsOn(watch: TripWatch, date: LocalDate): Boolean =
        if (watch.date != null) watch.date == TimeUtil.serviceDate(date) else date.dayOfWeek.value in watch.days

    /** A figyelés következő, még le nem zárt indulása (ami még tart vagy ezután jön), vagy null. */
    fun next(watch: TripWatch, now: Long, done: Set<String>): WatchOccurrence? {
        if (!watch.enabled) return null
        val today = Instant.ofEpochSecond(now).atZone(TimeUtil.ZONE).toLocalDate()
        // A tegnapi üzemnap éjfél utáni indulásai is ide tartozhatnak (24 óránál nagyobb időpont).
        for (offset in -1L..8L) {
            val date = today.plusDays(offset)
            if (!runsOn(watch, date)) continue
            val occurrence = WatchOccurrence(watch, date, serviceDayStart(date) + watch.timeSec)
            if (occurrence.windowEnd <= now || occurrence.key in done) continue
            return occurrence
        }
        return null
    }

    /** A most figyelendő indulások: amelyeknek elkezdődött, de még nem ért véget az ideje. */
    fun due(watches: List<TripWatch>, now: Long, done: Set<String>): List<WatchOccurrence> =
        watches.mapNotNull { next(it, now, done) }.filter { it.windowStart <= now }

    /** Az egyszeri figyelés lejárt: az indulása lezárult vagy elmúlt, így törölhető. */
    fun expired(watch: TripWatch, now: Long, done: Set<String>): Boolean =
        watch.date != null && next(watch.copy(enabled = true), now, done) == null

    /** A figyelt indulás a megálló [departures] listájából: a saját járata, vagy az azonos vonal akkori indulása. */
    fun match(occurrence: WatchOccurrence, departures: List<Departure>): Departure? {
        val watch = occurrence.watch
        return departures.firstOrNull { watch.tripId != null && it.tripId == watch.tripId && it.isNear(occurrence.scheduled) }
            ?: departures.firstOrNull { it.routeId == watch.routeId && it.isNear(occurrence.scheduled) }
    }

    /**
     * Hol tart a busz a felszállási megállóhoz képest. Az élő adatot csak akkor vesszük figyelembe, ha nem
     * gyanúsan korai (lásd [hu.szfvbus.data.model.EARLY_LOGIN_SEC]); különben a menetrend szerint számolunk.
     * Élőben követett járatnál a busz [vehicle] pozíciója felülírja az időt: csak így tudható, hogy épp a
     * megállónál van (a menetrendben ott töltött idő nulla), vagy hogy késve, de még nem ért oda.
     * Null, ha a megálló nincs a járatban.
     */
    fun progress(occurrence: WatchOccurrence, trip: TripDetails, now: Long, vehicle: Vehicle? = null): WatchProgress? {
        val stops = trip.stops
        val board = trip.indexOfStop(occurrence.watch.stopId, occurrence.watch.stopName) ?: return null
        val live = trip.isRealtime && !trip.earlyLoginSuspected
        fun departs(i: Int) = if (live) stops[i].expectedDeparture else stops[i].scheduledDeparture
        val eta = departs(board)
        val delay = if (live) stops[board].delaySec else 0
        val next = stops.indices.firstOrNull { departs(it) >= now }
        if (board == 0) {
            return when {
                next == null || next > 0 -> WatchProgress.Gone(eta, live)
                live || now >= eta - FIRST_STOP_NOTICE_SEC -> WatchProgress.Coming(0, 0, eta, delay, live)
                else -> WatchProgress.Waiting(eta, eta, live)
            }
        }
        if (live && vehicle != null) {
            byVehicle(trip, board, next, vehicle, eta, delay, now)?.let { return it }
        }
        return when {
            next == null || next > board -> WatchProgress.Gone(eta, live)
            next == 0 -> WatchProgress.Waiting(departs(0), eta, live)
            else -> WatchProgress.Coming(board - next + 1, board, eta, delay, live)
        }
    }

    /** A busz helyzete a jármű saját jelentése szerint, vagy null, ha abból nem állapítható meg. */
    private fun byVehicle(trip: TripDetails, board: Int, next: Int?, vehicle: Vehicle, eta: Long, delay: Int, now: Long): WatchProgress? {
        val stops = trip.stops
        val stop = stops[board]
        val near = distanceM(GeoPoint(vehicle.lat, vehicle.lon), GeoPoint(stop.lat, stop.lon)) <= AT_STOP_M
        // A jármű által jelentett megálló a várt hely körül (azonos nevű megállóból több is lehet).
        val around = next ?: stops.lastIndex
        val reported = vehicle.nextStopName?.let { name ->
            stops.indices.filter { stops[it].name == name && abs(it - around) <= 3 }.minByOrNull { abs(it - around) }
        }
        val stopped = vehicle.stopStatus == "STOPPED_AT"
        return when {
            reported == null -> if (near) WatchProgress.Coming(0, board, eta, delay, true) else null
            reported < board -> {
                // Egy korábbi megállóban állva az már nem számít hátralévőnek.
                val left = board - reported + if (stopped) 0 else 1
                WatchProgress.Coming(left, board, eta, delay, true)
            }
            reported == board -> WatchProgress.Coming(if (stopped || near) 0 else 1, board, eta, delay, true)
            near -> WatchProgress.Coming(0, board, eta, delay, true)
            else -> WatchProgress.Gone(now, true)
        }
    }

    /** Mely hangos pontokat érte már el a busz; amelyikről még nem szóltunk, arról felugrik az értesítés. */
    fun alertStages(progress: WatchProgress.Coming): Set<String> = buildSet {
        add(STAGE_START)
        if (progress.stopsTotal > 0 && progress.stopsLeft <= 2) add(STAGE_NEAR)
        if (progress.stopsTotal > 0 && progress.stopsLeft == 0) add(STAGE_AT)
    }

    private fun Departure.isNear(scheduledSec: Long) = abs(scheduled - scheduledSec) <= MATCH_TOLERANCE_SEC

    /** Az alapértelmezett ismétlődés egy napra: hétköznapra a hétköznapok, hétvégére az adott nap. */
    fun defaultDays(date: LocalDate): Set<Int> = when (date.dayOfWeek) {
        DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> setOf(date.dayOfWeek.value)
        else -> (1..5).toSet()
    }
}
