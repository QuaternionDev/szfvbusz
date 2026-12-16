package hu.szfvbus.ui.watch

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import hu.szfvbus.SzfvBusApp
import hu.szfvbus.data.TripWatch
import hu.szfvbus.data.TripWatchPlan
import hu.szfvbus.data.model.Line
import hu.szfvbus.data.model.RouteDetails
import hu.szfvbus.data.model.Stop
import hu.szfvbus.data.model.TripDetails
import hu.szfvbus.ui.common.Load
import hu.szfvbus.util.LineNameComparator
import hu.szfvbus.util.TimeUtil
import hu.szfvbus.util.tr
import hu.szfvbus.util.userMessage
import hu.szfvbus.watch.TripWatchScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** Egy megálló a figyelhető járaton, az indulási idejével (az üzemnap kezdete óta, másodpercben). */
data class DraftStop(val stopId: String, val name: String, val timeSec: Int)

/** A figyelendő járat: egy járat paneljéről vagy a varázslóból kitöltve. */
data class WatchDraft(
    val routeId: String,
    val line: String,
    val headsign: String,
    val isLocal: Boolean,
    val tripId: String?,
    val serviceDate: LocalDate,
    val stops: List<DraftStop>,
    val stopIndex: Int,
) {
    val stop: DraftStop get() = stops[stopIndex.coerceIn(stops.indices)]

    companion object {
        /** Egy járat panelje alapján; a megálló az, ahonnan a járatot megnyitották, különben a következő. */
        fun fromTrip(trip: TripDetails, fallbackDate: LocalDate?, fromStopId: String?, fromStopName: String?, now: Long): WatchDraft? {
            val dayStart = trip.serviceDay.takeIf { it > 0 }
                ?: TripWatchPlan.serviceDayStart(fallbackDate ?: TimeUtil.today())
            // A dél mínusz 12 óra az óraátállítás napján nem éjfél, ezért a napot délben olvassuk le.
            val date = Instant.ofEpochSecond(dayStart + 12 * 3600).atZone(TimeUtil.ZONE).toLocalDate()
            // A végállomásról nem indul tovább, így onnan nincs mit figyelni.
            val candidates = trip.stops.dropLast(1).ifEmpty { return null }
            val stops = candidates.map { DraftStop(it.stopId, it.name, (it.scheduledDeparture - dayStart).toInt()) }
            val index = candidates.indexOfFirst { it.stopId == fromStopId }.takeIf { it >= 0 }
                ?: candidates.indexOfFirst { fromStopName != null && it.name == fromStopName }.takeIf { it >= 0 }
                ?: candidates.indexOfFirst { it.expectedDeparture >= now }.takeIf { it >= 0 }
                ?: 0
            return WatchDraft(trip.routeId, trip.line, trip.headsign, trip.isLocal, trip.tripId, date, stops, index)
        }
    }
}

/** Egy indulás a megálló menetrendjéből. */
data class TimeOption(val timeSec: Int, val headsign: String)

enum class EditorStep { LINE, DIRECTION, STOP, TIME, OPTIONS }

data class EditorState(
    val step: EditorStep,
    val line: Line? = null,
    val patternIndex: Int = 0,
    val stop: Stop? = null,
    val date: LocalDate = TimeUtil.today(),
    val draft: WatchDraft? = null,
    val repeating: Boolean = false,
    val days: Set<Int> = emptySet(),
    val precise: Boolean = true,
    /** A szerkesztett figyelés, amelyet a mentés lecserél. */
    val replacingId: String? = null,
    /** A varázslóból jutott a beállításokhoz, így a Vissza oda lép. */
    val fromWizard: Boolean = false,
)

class WatchViewModel(app: SzfvBusApp) : ViewModel() {
    private val appContext: Context = app.applicationContext
    private val container = app.container
    private val repo = container.transit

    val watches = container.prefs.tripWatches.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _editor = MutableStateFlow<EditorState?>(null)
    val editor = _editor.asStateFlow()

    private val _lines = MutableStateFlow<Load<List<Line>>>(Load.Loading)
    val lines = _lines.asStateFlow()

    private val _route = MutableStateFlow<Load<RouteDetails>>(Load.Loading)
    val route = _route.asStateFlow()

    private val _times = MutableStateFlow<Load<List<TimeOption>>>(Load.Loading)
    val times = _times.asStateFlow()

    private var routeJob: Job? = null
    private var timesJob: Job? = null

    fun startNew() {
        _editor.value = EditorState(EditorStep.LINE)
        loadLines()
    }

    fun startFromDraft(draft: WatchDraft) {
        _editor.value = EditorState(EditorStep.OPTIONS, draft = draft, days = TripWatchPlan.defaultDays(draft.serviceDate))
    }

    fun edit(watch: TripWatch) {
        val date = watch.serviceDate
            ?: TripWatchPlan.next(watch.copy(enabled = true), TimeUtil.nowSec(), emptySet())?.date
            ?: TimeUtil.today()
        val draft = WatchDraft(
            watch.routeId, watch.line, watch.headsign, watch.isLocal, watch.tripId, date,
            listOf(DraftStop(watch.stopId, watch.stopName, watch.timeSec)), 0,
        )
        _editor.value = EditorState(
            EditorStep.OPTIONS,
            draft = draft,
            repeating = watch.repeating,
            days = watch.days.ifEmpty { TripWatchPlan.defaultDays(date) },
            precise = watch.precise,
            replacingId = watch.id,
        )
    }

    fun loadLines() {
        viewModelScope.launch {
            _lines.value = Load.Loading
            _lines.value = load {
                repo.network().lines.filter { it.isLocal }.sortedWith(compareBy(LineNameComparator) { it.shortName })
            }
        }
    }

    fun pickLine(line: Line) {
        update { it.copy(step = EditorStep.DIRECTION, line = line, patternIndex = 0) }
        loadRoute(line.id)
    }

    fun loadRoute(routeId: String) {
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            _route.value = Load.Loading
            _route.value = load { repo.route(routeId) ?: throw IllegalStateException(tr("Ez a vonal nem található.", "This line was not found.")) }
        }
    }

    fun pickDirection(index: Int) = update { it.copy(step = EditorStep.STOP, patternIndex = index) }

    fun pickStop(stop: Stop) {
        update { it.copy(step = EditorStep.TIME, stop = stop) }
        loadTimes()
    }

    fun pickDate(date: LocalDate) {
        update { it.copy(date = date) }
        loadTimes()
    }

    fun loadTimes() {
        val state = _editor.value ?: return
        val stop = state.stop ?: return
        val routeId = state.line?.id ?: return
        timesJob?.cancel()
        timesJob = viewModelScope.launch {
            _times.value = Load.Loading
            _times.value = load {
                repo.timetable(listOf(stop.id), state.date)
                    .filter { it.routeId == routeId }
                    .flatMap { p -> p.departures.map { TimeOption(it, p.headsign) } }
                    .distinctBy { it.timeSec }
                    .sortedBy { it.timeSec }
            }
        }
    }

    fun pickTime(option: TimeOption) = update { state ->
        val line = state.line ?: return@update state
        val stop = state.stop ?: return@update state
        state.copy(
            step = EditorStep.OPTIONS,
            draft = WatchDraft(
                line.id, line.shortName, option.headsign, line.isLocal, null, state.date,
                listOf(DraftStop(stop.id, stop.name, option.timeSec)), 0,
            ),
            days = state.days.ifEmpty { TripWatchPlan.defaultDays(state.date) },
            fromWizard = true,
        )
    }

    /** Másik járat választása a varázslóval, a többi beállítás megtartásával. */
    fun chooseAnother() {
        update { it.copy(step = EditorStep.LINE, draft = null, fromWizard = false) }
        loadLines()
    }

    fun pickDraftStop(index: Int) = update { s -> s.copy(draft = s.draft?.copy(stopIndex = index)) }

    fun setRepeating(repeating: Boolean) = update { it.copy(repeating = repeating) }

    fun toggleDay(day: Int) = update { s -> s.copy(days = if (day in s.days) s.days - day else s.days + day) }

    fun setPrecise(precise: Boolean) = update { it.copy(precise = precise) }

    /** Egy lépés vissza; az első lépésről (vagy a kitöltött járat beállításairól) bezárja a szerkesztőt. */
    fun back() = update { s ->
        when (s.step) {
            EditorStep.LINE -> null
            EditorStep.DIRECTION -> s.copy(step = EditorStep.LINE)
            EditorStep.STOP -> s.copy(step = EditorStep.DIRECTION)
            EditorStep.TIME -> s.copy(step = EditorStep.STOP)
            EditorStep.OPTIONS -> if (s.fromWizard) s.copy(step = EditorStep.TIME) else null
        }
    }

    fun close() {
        _editor.value = null
    }

    /** A mentett figyelés, vagy null, ha a beállítás még nem menthető (lásd [problemOf]). */
    fun save(): Boolean {
        val state = _editor.value ?: return false
        val watch = buildWatch(state) ?: return false
        if (problemOf(state) != null) return false
        _editor.value = null
        viewModelScope.launch {
            state.replacingId?.let { container.prefs.removeTripWatches(setOf(it)) }
            container.prefs.saveTripWatch(watch)
            TripWatchScheduler.schedule(appContext)
        }
        return true
    }

    fun delete(watch: TripWatch) {
        viewModelScope.launch {
            container.prefs.removeTripWatches(setOf(watch.id))
            TripWatchScheduler.schedule(appContext)
        }
    }

    fun setEnabled(watch: TripWatch, enabled: Boolean) {
        viewModelScope.launch {
            container.prefs.setTripWatchEnabled(watch.id, enabled)
            TripWatchScheduler.schedule(appContext)
        }
    }

    private inline fun update(change: (EditorState) -> EditorState?) {
        _editor.value = _editor.value?.let(change)
    }

    private suspend fun <T> load(block: suspend () -> T): Load<T> = try {
        Load.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Load.Error(e.userMessage())
    }

    companion object {
        /** Új azonosítóval készül, így egy szerkesztett figyelés mai indulása sem számít már lezártnak. */
        fun buildWatch(state: EditorState): TripWatch? {
            val draft = state.draft ?: return null
            val stop = draft.stop
            return TripWatch(
                id = UUID.randomUUID().toString(),
                routeId = draft.routeId,
                line = draft.line,
                headsign = draft.headsign,
                isLocal = draft.isLocal,
                stopId = stop.stopId,
                stopName = stop.name,
                timeSec = stop.timeSec,
                date = if (state.repeating) null else TimeUtil.serviceDate(draft.serviceDate),
                days = if (state.repeating) state.days else emptySet(),
                tripId = draft.tripId.takeIf { !state.repeating },
                precise = state.precise,
            )
        }

        /** Miért nem menthető még a beállítás; null, ha menthető. */
        fun problemOf(state: EditorState, now: Long = TimeUtil.nowSec()): String? {
            val watch = buildWatch(state) ?: return tr("Válassz járatot.", "Choose a trip.")
            return when {
                state.repeating && state.days.isEmpty() -> tr("Válassz legalább egy napot.", "Choose at least one day.")
                !state.repeating && TripWatchPlan.next(watch, now, emptySet()) == null ->
                    tr("Ez az indulás már elment. Válassz egy későbbit, vagy figyeld rendszeresen.", "This departure has already left. Choose a later one, or watch it regularly.")
                else -> null
            }
        }
    }
}
