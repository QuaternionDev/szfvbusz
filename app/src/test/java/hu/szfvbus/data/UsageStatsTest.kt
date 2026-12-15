package hu.szfvbus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UsageStatsTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val fresh = StatsState(enabled = true, noticeSeen = true, lastDay = null, lastMonth = null, sentEver = false)

    private fun ping(state: StatsState, installedRecently: Boolean = false, debug: Boolean = false) =
        UsageStats.pingFor(state, today, "0.6.4", debug, installedRecently)

    @Test
    fun nothingIsSentWhenOffOrBeforeTheNotice() {
        assertNull(ping(fresh.copy(enabled = false)))
        assertNull(ping(fresh.copy(noticeSeen = false)))
    }

    @Test
    fun atMostOncePerDay() {
        assertNull(ping(fresh.copy(lastDay = "2026-12-20", lastMonth = "2026-12", sentEver = true)))
        val next = ping(fresh.copy(lastDay = "2026-12-19", lastMonth = "2026-12", sentEver = true))!!
        assertFalse(next.firstOfMonth)
        assertFalse(next.newInstall)
    }

    @Test
    fun firstOfMonthAndNewInstall() {
        val first = ping(fresh, installedRecently = true)!!
        assertEquals(StatsPing("android", "0.6.4", "release", firstOfMonth = true, newInstall = true), first)
        // Frissítésnél (régi telepítés) az első jelzés nem új telepítés.
        assertFalse(ping(fresh, installedRecently = false)!!.newInstall)
        assertTrue(ping(fresh.copy(lastDay = "2026-11-30", lastMonth = "2026-11", sentEver = true))!!.firstOfMonth)
    }

    @Test
    fun debugBuildsUseTheirOwnChannel() {
        assertEquals("debug", ping(fresh, debug = true)!!.channel)
    }
}
