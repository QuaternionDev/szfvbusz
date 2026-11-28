package hu.szfvbus.data

import hu.szfvbus.data.model.LaunchNotice
import hu.szfvbus.data.model.noticeQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ChristmasThemeTest {

    @Test
    fun seasonIsFirstToTwentyEighthOfDecember() {
        assertFalse(ChristmasSeason.isActive(LocalDate.of(2026, 11, 30)))
        assertTrue(ChristmasSeason.isActive(LocalDate.of(2026, 12, 1)))
        assertTrue(ChristmasSeason.isActive(LocalDate.of(2026, 12, 24)))
        assertTrue(ChristmasSeason.isActive(LocalDate.of(2026, 12, 28)))
        assertFalse(ChristmasSeason.isActive(LocalDate.of(2026, 12, 29)))
        assertFalse(ChristmasSeason.isActive(LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun christmasThemeFallsBackOutsideTheSeason() {
        val p = Prefs(colorTheme = ColorTheme.CHRISTMAS, colorThemeBeforeChristmas = ColorTheme.BUDAPESTGO)
        assertEquals(ColorTheme.CHRISTMAS, p.effectiveColorTheme(inChristmasSeason = true))
        assertEquals(ColorTheme.BUDAPESTGO, p.effectiveColorTheme(inChristmasSeason = false))
        // Ha nincs megjegyzett korábbi téma, az alapértelmezett marad.
        assertEquals(ColorTheme.SZFVBUSZ, Prefs(colorTheme = ColorTheme.CHRISTMAS).effectiveColorTheme(false))
        // A többi téma a szezontól független.
        assertEquals(ColorTheme.BUDAPESTGO, Prefs(colorTheme = ColorTheme.BUDAPESTGO).effectiveColorTheme(false))
    }

    @Test
    fun christmasNoticeIsShownOncePerYearAfterPayAndGo() {
        val notice = LaunchNotice.Christmas(2026)
        assertEquals("christmas-2026", notice.id)
        assertTrue(notice.showOnce)
        assertEquals(
            listOf(LaunchNotice.LiveCoverage.id, LaunchNotice.Unofficial.id, LaunchNotice.PayAndGo.id, notice.id),
            noticeQueue(emptyList(), emptySet(), emptySet(), notice).map { it.id },
        )
        // Az idei elrejtése után jövőre újra szól.
        assertTrue(noticeQueue(emptyList(), setOf(notice.id), emptySet(), notice).none { it is LaunchNotice.Christmas })
        assertTrue(noticeQueue(emptyList(), setOf(notice.id), emptySet(), LaunchNotice.Christmas(2027)).any { it is LaunchNotice.Christmas })
    }
}
