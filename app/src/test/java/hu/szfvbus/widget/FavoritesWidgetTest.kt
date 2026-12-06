package hu.szfvbus.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesWidgetTest {
    private fun stop(departures: Int, direction: String? = null) = WidgetStop(
        name = "Megálló",
        direction = direction,
        stopId = null,
        departures = List(departures) { WidgetDeparture("14", 0, "Úti cél", "12:00", realtime = false) },
    )

    @Test
    fun everyStopGetsARowBeforeAnyGetsMore() {
        // Két megállóhoz a keret mellett két fejléc és három sor fér el.
        val height = WidgetSizes.CHROME_DP + 2 * WidgetSizes.STOP_HEADER_DP + 3 * WidgetSizes.ROW_DP
        assertEquals(listOf(2, 1), fitRows(listOf(stop(3), stop(3)), height))
    }

    @Test
    fun rowsAreCappedByDeparturesAndTheLimit() {
        val tall = 1000
        assertEquals(listOf(3, 1, 1), fitRows(listOf(stop(5), stop(1), stop(0)), tall))
    }

    @Test
    fun stopsThatDoNotFitAreLeftOut() {
        val height = WidgetSizes.CHROME_DP + WidgetSizes.STOP_HEADER_DP + WidgetSizes.ROW_DP + 10
        assertEquals(listOf(1), fitRows(listOf(stop(3), stop(3)), height))
    }

    @Test
    fun directionLineTakesExtraHeight() {
        val height = WidgetSizes.CHROME_DP + WidgetSizes.STOP_HEADER_DP + WidgetSizes.ROW_DP
        assertEquals(listOf(1), fitRows(listOf(stop(3)), height))
        assertEquals(emptyList<Int>(), fitRows(listOf(stop(3, direction = "Belváros felé")), height))
    }
}
