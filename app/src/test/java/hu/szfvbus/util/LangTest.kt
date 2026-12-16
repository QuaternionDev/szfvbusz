package hu.szfvbus.util

import hu.szfvbus.data.Holiday
import hu.szfvbus.data.holidayNoticeFor
import hu.szfvbus.ui.changelog.RELEASES
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LangTest {
    @After
    fun backToHungarian() = Lang.setForTest(AppLanguage.HU)

    @Test
    fun hungarianIsTheDefault() {
        assertEquals(AppLanguage.HU, Lang.current)
        assertEquals("Közelben", tr("Közelben", "Nearby"))
        assertEquals(AppLanguage.HU, AppLanguage.of("de"))
        assertEquals(AppLanguage.EN, AppLanguage.of("en"))
    }

    @Test
    fun englishTexts() {
        Lang.setForTest(AppLanguage.EN)
        assertEquals("Nearby", tr("Közelben", "Nearby"))
        assertEquals("5 min late", TimeUtil.delayText(300))
        assertEquals("on time", TimeUtil.delayText(10))
        assertEquals("1 h 5 min", TimeUtil.durationText(3900))
        assertEquals("Saturday, 12 Dec", TimeUtil.dayText(LocalDate.of(2026, 12, 12)))
        assertEquals("on weekdays", TimeUtil.daysText((1..5).toSet()))
        assertEquals("Mon, Wed", TimeUtil.daysText(setOf(1, 3)))
        assertEquals("Bay 12", platformText(listOf("12")))
        assertEquals("Bays 11 and 12", platformText(listOf("11", "12")))
        assertEquals("1 stop", enPlural(1, "1 stop", "2 stops"))
        assertEquals("Tomorrow: Christmas Eve", holidayNoticeFor(LocalDate.of(2026, 12, 23))!!.title)
        assertEquals("Boxing Day", Holiday.BOXING_DAY.title)
    }

    @Test
    fun everyChangelogEntryIsTranslated() {
        val hungarian = RELEASES.flatMap { r -> r.changes.map { it.text } }
        Lang.setForTest(AppLanguage.EN)
        val english = RELEASES.flatMap { r -> r.changes.map { it.text } }
        english.zip(hungarian).forEach { (en, hu) ->
            assertTrue(en.isNotBlank())
            assertNotEquals(hu, en)
        }
        assertEquals("Advent update #4 🕯️", RELEASES.first().title)
    }
}
