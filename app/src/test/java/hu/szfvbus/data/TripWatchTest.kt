package hu.szfvbus.data

import hu.szfvbus.data.model.Departure
import hu.szfvbus.data.model.TripDetails
import hu.szfvbus.data.model.TripStop
import hu.szfvbus.data.model.Vehicle
import hu.szfvbus.ui.watch.EditorState
import hu.szfvbus.ui.watch.EditorStep
import hu.szfvbus.ui.watch.DraftStop
import hu.szfvbus.ui.watch.WatchDraft
import hu.szfvbus.ui.watch.WatchViewModel
import hu.szfvbus.util.TimeUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TripWatchTest {
    // 2026. december 11., péntek
    private val friday = LocalDate.of(2026, 12, 11)
    private val fridayStart = TripWatchPlan.serviceDayStart(friday)
    private val at712 = 7 * 3600 + 12 * 60

    private fun watch(
        date: LocalDate? = null,
        days: Set<Int> = emptySet(),
        timeSec: Int = at712,
        tripId: String? = null,
    ) = TripWatch(
        id = "w",
        routeId = "r32",
        line = "32",
        headsign = "Lövölde utca",
        stopId = "s1",
        stopName = "Szent István tér",
        timeSec = timeSec,
        date = date?.let(TimeUtil::serviceDate),
        days = days,
        tripId = tripId,
    )

    private fun dep(scheduled: Long, realtime: Boolean, routeId: String = "r32", tripId: String = "t1", delay: Int = 0) =
        Departure(tripId, "s1", routeId, "32", "Lövölde utca", scheduled, scheduled + delay, delay, realtime, true, fridayStart)

    @Test
    fun serviceDayStartIsLocalMidnight() {
        assertEquals("00:00", TimeUtil.clock(fridayStart))
        // Az óraátállítás napján (márc. 29.) dél mínusz 12 óra még téli időben 23:00 előző nap – ez a GTFS szabálya.
        assertEquals("23:00", TimeUtil.clock(TripWatchPlan.serviceDayStart(LocalDate.of(2026, 3, 29))))
        assertEquals("07:12", TimeUtil.clock(fridayStart + at712))
    }

    @Test
    fun oneOffOccursOnlyOnItsDay() {
        val w = watch(date = friday)
        val now = fridayStart + 6 * 3600
        val next = TripWatchPlan.next(w, now, emptySet())
        assertNotNull(next)
        assertEquals(friday, next!!.date)
        assertEquals(fridayStart + at712, next.scheduled)
        assertEquals(next.scheduled - 30 * 60, next.windowStart)
        // Az indulás után fél órával már lejárt.
        val after = next.scheduled + TripWatchPlan.LATE_SEC
        assertNull(TripWatchPlan.next(w, after, emptySet()))
        assertTrue(TripWatchPlan.expired(w, after, emptySet()))
        // Lezárás után is lejárt, még az indulás előtt.
        assertTrue(TripWatchPlan.expired(w, now, setOf(next.key)))
    }

    @Test
    fun repeatingSkipsDaysAndDoneOccurrences() {
        val w = watch(days = (1..5).toSet())
        // Péntek 8:00-kor a mai már elment: a következő a hétfői.
        val now = fridayStart + 8 * 3600
        val next = TripWatchPlan.next(w, now, emptySet())!!
        assertEquals(friday.plusDays(3), next.date)
        // Péntek 7:00-kor a mai jön, de ha már lezárult, akkor a hétfői.
        val early = fridayStart + 7 * 3600
        val today = TripWatchPlan.next(w, early, emptySet())!!
        assertEquals(friday, today.date)
        assertEquals(friday.plusDays(3), TripWatchPlan.next(w, early, setOf(today.key))!!.date)
        // Kikapcsolva nincs következő indulás, és nem is számít lejártnak.
        assertNull(TripWatchPlan.next(w.copy(enabled = false), early, emptySet()))
    }

    @Test
    fun dueOnlyInsideTheWindow() {
        val w = watch(date = friday)
        val scheduled = fridayStart + at712
        assertTrue(TripWatchPlan.due(listOf(w), scheduled - 31 * 60, emptySet()).isEmpty())
        assertEquals(1, TripWatchPlan.due(listOf(w), scheduled - 29 * 60, emptySet()).size)
        assertEquals(1, TripWatchPlan.due(listOf(w), scheduled + 5 * 60, emptySet()).size)
    }

    @Test
    fun afterMidnightTripBelongsToPreviousServiceDay() {
        // A péntek üzemnap 24:30-as indulása szombat 0:30-kor.
        val w = watch(days = setOf(5), timeSec = 24 * 3600 + 30 * 60)
        val saturday0010 = fridayStart + 24 * 3600 + 10 * 60
        val next = TripWatchPlan.next(w, saturday0010, emptySet())!!
        assertEquals(friday, next.date)
        assertEquals("00:30", TimeUtil.clock(next.scheduled))
    }

    @Test
    fun matchFindsTheDeparture() {
        val occ = TripWatchPlan.next(watch(date = friday), fridayStart, emptySet())!!
        val s = occ.scheduled
        assertEquals("t1", TripWatchPlan.match(occ, listOf(dep(s + 30, true)))?.tripId)
        // Másik vonal vagy másik időpont nem számít
        assertNull(TripWatchPlan.match(occ, listOf(dep(s, true, routeId = "r31"))))
        assertNull(TripWatchPlan.match(occ, listOf(dep(s + 600, true))))
    }

    @Test
    fun matchPrefersTheSameTrip() {
        val occ = TripWatchPlan.next(watch(date = friday, tripId = "mine"), fridayStart, emptySet())!!
        val s = occ.scheduled
        val list = listOf(dep(s, true, tripId = "other"), dep(s, false, tripId = "mine"))
        assertEquals("mine", TripWatchPlan.match(occ, list)?.tripId)
    }

    /** Kezdőállomás 7:00, köztes megálló 7:05, a figyelt megálló 7:11–7:12, végállomás 7:20; kb. 1 km-enként. */
    private fun trip(delay: Int = 0, realtime: Boolean = false): TripDetails {
        fun stop(id: String, arr: Int, dep: Int) = TripStop(
            id, id, latOf(id), 18.4,
            fridayStart + arr, fridayStart + arr + delay, fridayStart + dep, fridayStart + dep + delay, delay, realtime,
        )
        val stops = listOf(
            stop("start", 7 * 3600, 7 * 3600),
            stop("mid", 7 * 3600 + 5 * 60, 7 * 3600 + 5 * 60),
            stop("s1", 7 * 3600 + 11 * 60, at712),
            stop("end", 7 * 3600 + 20 * 60, 7 * 3600 + 20 * 60),
        )
        return TripDetails("t1", "r32", "32", "Lövölde utca", true, false, emptyList(), stops, fridayStart)
    }

    private fun latOf(stopId: String) = 47.19 + 0.01 * listOf("start", "mid", "s1", "end").indexOf(stopId)

    private fun at(h: Int, m: Int, s: Int = 0) = fridayStart + h * 3600 + m * 60 + s

    private fun bus(nextStop: String, status: String = "IN_TRANSIT_TO", lat: Double = latOf(nextStop) - 0.005) =
        Vehicle("v1", "RVY631", lat, 18.4, null, null, 0, "t1", "r32", "32", "Lövölde utca", true, nextStop, status)

    @Test
    fun progressCountsStopsLeft() {
        val occ = TripWatchPlan.next(watch(date = friday), fridayStart, emptySet())!!
        val t = trip()
        assertEquals(WatchProgress.Waiting(at(7, 0), at(7, 12), false), TripWatchPlan.progress(occ, t, at(6, 50)))
        // Elindult: a köztes megálló, majd a figyelt jön
        assertEquals(WatchProgress.Coming(2, 2, at(7, 12), 0, false), TripWatchPlan.progress(occ, t, at(7, 1)))
        assertEquals(1, (TripWatchPlan.progress(occ, t, at(7, 6)) as WatchProgress.Coming).stopsLeft)
        // Járműpozíció nélkül a megállóban töltött idő nem látszik: 1 megálló, majd rögtön elment.
        assertEquals(1, (TripWatchPlan.progress(occ, t, at(7, 11, 30)) as WatchProgress.Coming).stopsLeft)
        assertEquals(WatchProgress.Gone(at(7, 12), false), TripWatchPlan.progress(occ, t, at(7, 13)))
        // Más megálló nincs a járatban
        assertNull(TripWatchPlan.progress(occ.copy(watch = occ.watch.copy(stopId = "x", stopName = "x")), t, at(7, 1)))
    }

    @Test
    fun progressUsesTrustedRealtime() {
        val occ = TripWatchPlan.next(watch(date = friday), fridayStart, emptySet())!!
        // Két perc késéssel 7:01-kor még a kezdőállomáson áll.
        val late = TripWatchPlan.progress(occ, trip(delay = 120, realtime = true), at(7, 1))
        assertEquals(WatchProgress.Waiting(at(7, 2), at(7, 14), true), late)
        assertEquals(WatchProgress.Coming(2, 2, at(7, 14), 120, true), TripWatchPlan.progress(occ, trip(120, true), at(7, 3)))
        // Gyanúsan korai élő adatnál a menetrend számít.
        val early = TripWatchPlan.progress(occ, trip(delay = -20 * 60, realtime = true), at(6, 50))
        assertEquals(WatchProgress.Waiting(at(7, 0), at(7, 12), false), early)
    }

    @Test
    fun progressFollowsTheVehicle() {
        val occ = TripWatchPlan.next(watch(date = friday), fridayStart, emptySet())!!
        val t = trip(realtime = true)
        fun left(v: Vehicle, now: Long = at(7, 8)) = (TripWatchPlan.progress(occ, t, now, v) as WatchProgress.Coming).stopsLeft
        // A köztes megálló felé tart / ott áll
        assertEquals(2, left(bus("mid"), at(7, 3)))
        assertEquals(1, left(bus("mid", "STOPPED_AT", latOf("mid")), at(7, 5)))
        // A figyelt megálló felé tart, majd odaér (állapot vagy 50 m-en belüli pozíció szerint)
        assertEquals(1, left(bus("s1")))
        assertEquals(0, left(bus("s1", "STOPPED_AT")))
        assertEquals(0, left(bus("s1", lat = latOf("s1") - 0.0003)))
        // Már a következő felé tart, de még a megállónál van
        assertEquals(0, left(bus("end", lat = latOf("s1") + 0.0002), at(7, 12, 30)))
        // Elhagyta a megállót
        assertEquals(WatchProgress.Gone(at(7, 13), true), TripWatchPlan.progress(occ, t, at(7, 13), bus("end")))
        // Késik: az idő szerint már elment volna, de a busz még csak most közeledik
        assertEquals(1, left(bus("s1"), at(7, 14)))
    }

    @Test
    fun alertStages() {
        fun stages(left: Int, total: Int = 6) = TripWatchPlan.alertStages(WatchProgress.Coming(left, total, 0, 0, true))
        assertEquals(setOf(TripWatchPlan.STAGE_START), stages(4))
        assertEquals(setOf(TripWatchPlan.STAGE_START, TripWatchPlan.STAGE_NEAR), stages(2))
        assertEquals(setOf(TripWatchPlan.STAGE_START, TripWatchPlan.STAGE_NEAR), stages(1))
        assertEquals(setOf(TripWatchPlan.STAGE_START, TripWatchPlan.STAGE_NEAR, TripWatchPlan.STAGE_AT), stages(0))
        // A kezdőállomásról induló járatnál csak az indulásról szólunk.
        assertEquals(setOf(TripWatchPlan.STAGE_START), stages(0, total = 0))
    }

    @Test
    fun progressFromTheFirstStop() {
        val occ = TripWatchPlan.next(watch(date = friday, timeSec = 7 * 3600), fridayStart, emptySet())!!
        val first = occ.copy(watch = occ.watch.copy(stopId = "start", stopName = "start"))
        assertTrue(TripWatchPlan.progress(first, trip(), at(6, 50)) is WatchProgress.Waiting)
        // Öt perccel előtte, vagy ha már élőben követhető, szólunk.
        assertEquals(WatchProgress.Coming(0, 0, at(7, 0), 0, false), TripWatchPlan.progress(first, trip(), at(6, 56)))
        assertTrue(TripWatchPlan.progress(first, trip(realtime = true), at(6, 40)) is WatchProgress.Coming)
        assertTrue(TripWatchPlan.progress(first, trip(), at(7, 1)) is WatchProgress.Gone)
    }

    @Test
    fun editorBuildsWatchAndValidates() {
        val draft = WatchDraft("r32", "32", "Lövölde utca", true, "t1", friday, listOf(DraftStop("s1", "Szent István tér", at712)), 0)
        val state = EditorState(EditorStep.OPTIONS, draft = draft, days = TripWatchPlan.defaultDays(friday))
        assertEquals((1..5).toSet(), state.days)

        val once = WatchViewModel.buildWatch(state)!!
        assertEquals("20261211", once.date)
        assertEquals("t1", once.tripId)
        assertNull(WatchViewModel.problemOf(state, fridayStart + 6 * 3600))
        assertNotNull(WatchViewModel.problemOf(state, fridayStart + 8 * 3600))

        val repeating = state.copy(repeating = true)
        val weekly = WatchViewModel.buildWatch(repeating)!!
        assertNull(weekly.date)
        assertNull(weekly.tripId)
        assertNull(WatchViewModel.problemOf(repeating, fridayStart + 8 * 3600))
        assertNotNull(WatchViewModel.problemOf(repeating.copy(days = emptySet()), fridayStart))
    }

    @Test
    fun dayTexts() {
        assertEquals("dec. 11., péntek", TimeUtil.dayText(friday))
        assertEquals("hétköznap", TimeUtil.daysText((1..5).toSet()))
        assertEquals("hétvégén", TimeUtil.daysText(setOf(6, 7)))
        assertEquals("H, Sze, P", TimeUtil.daysText(setOf(5, 1, 3)))
        assertEquals(setOf(6), TripWatchPlan.defaultDays(friday.plusDays(1)))
    }
}
