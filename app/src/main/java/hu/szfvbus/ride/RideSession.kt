package hu.szfvbus.ride

import android.os.SystemClock
import hu.szfvbus.data.model.RideStatus
import hu.szfvbus.data.model.TripDetails
import hu.szfvbus.data.model.Vehicle
import hu.szfvbus.data.model.rideStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** A folyamatban lévő utazás: melyik járaton, honnan és hová utazik az utas. */
data class RideRequest(
    val tripId: String,
    val vehicleId: String?,
    val serviceDate: LocalDate?,
    val boardStopId: String,
    /** A felszállási megálló neve, összevont peronoknál ezzel is megtalálható a járatban. */
    val boardStopName: String?,
    /** Ahol az utas leszáll; null esetén a végállomáson. */
    val alightStopId: String?,
)

/** A járat és a busza legutóbb ismert állapota. */
data class RideSnapshot(
    val details: TripDetails,
    val vehicle: Vehicle?,
    /** Mikor frissült, [SystemClock.elapsedRealtime] szerint. */
    val updatedAt: Long = SystemClock.elapsedRealtime(),
)

/**
 * Az utazás közös állapota a térkép és a háttérszolgáltatás között. Amíg a térkép látszik, ő tölti fel
 * friss adatokkal; ha az alkalmazás a háttérbe kerül, a [RideService] kérdezi le maga a járatot.
 */
object RideSession {
    private val _request = MutableStateFlow<RideRequest?>(null)
    val request: StateFlow<RideRequest?> = _request.asStateFlow()

    private val _snapshot = MutableStateFlow<RideSnapshot?>(null)
    val snapshot: StateFlow<RideSnapshot?> = _snapshot.asStateFlow()

    /** Látszik-e éppen a térkép, amely ilyenkor maga frissíti az adatokat. */
    @Volatile
    var mapVisible: Boolean = false

    /** Az utolsó cél, amelyről már szóltunk (járat és megálló), hogy egy leszállásnál csak egyszer rezegjen. */
    private var alertedFor: Pair<String, Int>? = null

    fun start(request: RideRequest) {
        if (_request.value?.tripId != request.tripId) {
            _snapshot.value = null
            alertedFor = null
        }
        _request.value = request
    }

    fun setAlightStop(stopId: String?) {
        _request.value = _request.value?.copy(alightStopId = stopId)
    }

    fun end() {
        _request.value = null
        _snapshot.value = null
        alertedFor = null
    }

    fun publish(details: TripDetails, vehicle: Vehicle?) {
        if (details.tripId != _request.value?.tripId || details.stops.isEmpty()) return
        _snapshot.value = RideSnapshot(details, vehicle)
    }

    /** Az utazás állapota a [now] pillanatban (másodperc), ha már ismert a járat. */
    fun status(now: Long): RideStatus? {
        val req = _request.value ?: return null
        val details = _snapshot.value?.details?.takeIf { it.tripId == req.tripId } ?: return null
        return statusOf(req, details, _snapshot.value?.vehicle, now)
    }

    fun statusOf(req: RideRequest, details: TripDetails, vehicle: Vehicle?, now: Long): RideStatus {
        val board = details.indexOfStop(req.boardStopId, req.boardStopName) ?: 0
        val alight = req.alightStopId?.let { details.indexOfStop(it, null) }?.takeIf { it > board }
        return rideStatus(details, board, alight, details.nextStopIndex(now, vehicle?.nextStopName))
    }

    /**
     * Igaz, ha erről a leszállásról még nem szóltunk; ilyenkor meg is jegyzi. A térkép és a szolgáltatás is
     * hívja, és amelyik előbb észleli, az rezeg.
     */
    @Synchronized
    fun claimAlert(tripId: String, targetIndex: Int): Boolean {
        val key = tripId to targetIndex
        if (alertedFor == key) return false
        alertedFor = key
        return true
    }
}
