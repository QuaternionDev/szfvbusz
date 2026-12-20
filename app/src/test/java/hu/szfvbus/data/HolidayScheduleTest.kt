package hu.szfvbus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HolidayScheduleTest {

    @Test
    fun ordinaryDaysHaveNoNotice() {
        assertNull(holidayNoticeFor(LocalDate.of(2026, 12, 15)))
        assertNull(holidayNoticeFor(LocalDate.of(2026, 12, 19)))
        assertNull(holidayNoticeFor(LocalDate.of(2026, 12, 27)))
        assertNull(holidayNoticeFor(LocalDate.of(2027, 1, 2)))
    }

    @Test
    fun winterBreakWeekdaysShowNotice() {
        val n = holidayNoticeFor(LocalDate.of(2026, 12, 21))!!
        assertEquals(Holiday.WINTER_BREAK, n.holiday)
        assertTrue(n.today)
        assertEquals(Holiday.WINTER_BREAK, holidayNoticeFor(LocalDate.of(2026, 12, 29))!!.holiday)
        // A téli szünetről előző nap (vasárnap) nem szól.
        assertNull(holidayNoticeFor(LocalDate.of(2026, 12, 20)))
    }

    @Test
    fun dayBeforeWarnsAboutTomorrow() {
        // December 23-án a másnapi szenteste fontosabb, mint az aznapi téli szünet.
        val eve = holidayNoticeFor(LocalDate.of(2026, 12, 23))!!
        assertEquals(Holiday.CHRISTMAS_EVE, eve.holiday)
        assertFalse(eve.today)
        assertEquals("Holnap: szenteste", eve.title)
        assertEquals(Holiday.NEW_YEARS_EVE, holidayNoticeFor(LocalDate.of(2026, 12, 30))!!.holiday)
    }

    @Test
    fun holidayItselfWinsOverTheNextOne() {
        // December 24-én szenteste a téma, nem a másnapi karácsony.
        val notice = holidayNoticeFor(LocalDate.of(2026, 12, 24))!!
        assertEquals(Holiday.CHRISTMAS_EVE, notice.holiday)
        assertTrue(notice.today)
        assertEquals(Holiday.BOXING_DAY, holidayNoticeFor(LocalDate.of(2026, 12, 26))!!.holiday)
        // Szilveszterkor a szilveszter, nem az újév.
        assertEquals(Holiday.NEW_YEARS_EVE, holidayNoticeFor(LocalDate.of(2026, 12, 31))!!.holiday)
        assertEquals(Holiday.NEW_YEARS_DAY, holidayNoticeFor(LocalDate.of(2027, 1, 1))!!.holiday)
    }

    @Test
    fun idChangesEveryDaySoClosedBannerReturns() {
        val a = holidayNoticeFor(LocalDate.of(2026, 12, 24))!!
        val b = holidayNoticeFor(LocalDate.of(2026, 12, 25))!!
        assertNotEquals(a.id, b.id)
        assertEquals("holiday-2026-12-24-today", a.id)
    }

    @Test
    fun noStaleNoticeInOtherYears() {
        // Az idők évente változnak, ezért csak a 2026/27-es időszakra szól.
        assertNull(holidayNoticeFor(LocalDate.of(2027, 12, 24)))
    }
}
