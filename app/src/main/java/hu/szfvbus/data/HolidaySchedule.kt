package hu.szfvbus.data

import hu.szfvbus.util.Lang
import hu.szfvbus.util.tr
import java.time.LocalDate
import java.time.Month

/**
 * Az év végi ünnepnapok, amikor a helyi buszok a szokásostól eltérő menetrend szerint járnak. A MÁV adata
 * már tartalmazza az ünnepi menetrendet, ezért az alkalmazás indulási idői eleve jók; ez csak figyelmeztet,
 * hogy ne a megszokott indulásokkal számoljanak.
 *
 * A 2026-os adat alapján (ellenőrizve 2026. 12. 15-én): szenteste a helyi járatok délután fél öt körül
 * indulnak utoljára, szilveszterkor este fél nyolc körül, és éjszakai járat egyik este sincs; karácsony két
 * napján és újévkor a vasárnapi menetrend az irányadó.
 */
enum class Holiday(
    val month: Month,
    val day: Int,
    private val hu: Texts,
    private val en: Texts,
) {
    CHRISTMAS_EVE(
        Month.DECEMBER, 24,
        Texts(
            "Szenteste",
            "Ma ünnepi menetrend szerint járnak a buszok, és a közlekedés már délután véget ér.",
            "Holnap ünnepi menetrend szerint járnak a buszok, és a közlekedés már délután véget ér.",
        ),
        Texts(
            "Christmas Eve",
            "Buses run on a holiday timetable today, and service ends in the afternoon.",
            "Buses run on a holiday timetable tomorrow, and service ends in the afternoon.",
        ),
    ),
    CHRISTMAS_DAY(
        Month.DECEMBER, 25,
        Texts(
            "Karácsony",
            "Ma munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
            "Holnap munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
        ),
        Texts(
            "Christmas Day",
            "Buses run on the public holiday (Sunday) timetable today.",
            "Buses run on the public holiday (Sunday) timetable tomorrow.",
        ),
    ),
    BOXING_DAY(
        Month.DECEMBER, 26,
        Texts(
            "Karácsony másnapja",
            "Ma is munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
            "Holnap is munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
        ),
        Texts(
            "Boxing Day",
            "Buses run on the public holiday (Sunday) timetable today as well.",
            "Buses run on the public holiday (Sunday) timetable tomorrow as well.",
        ),
    ),
    NEW_YEARS_EVE(
        Month.DECEMBER, 31,
        Texts(
            "Szilveszter",
            "Ma ünnepi menetrend szerint járnak a buszok, és a közlekedés már este véget ér, éjszakai járatok nélkül.",
            "Holnap ünnepi menetrend szerint járnak a buszok, és a közlekedés már este véget ér, éjszakai járatok nélkül.",
        ),
        Texts(
            "New Year's Eve",
            "Buses run on a holiday timetable today, and service ends in the evening, with no night buses.",
            "Buses run on a holiday timetable tomorrow, and service ends in the evening, with no night buses.",
        ),
    ),
    NEW_YEARS_DAY(
        Month.JANUARY, 1,
        Texts(
            "Újév",
            "Ma munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
            "Holnap munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
        ),
        Texts(
            "New Year's Day",
            "Buses run on the public holiday (Sunday) timetable today.",
            "Buses run on the public holiday (Sunday) timetable tomorrow.",
        ),
    ),
    ;

    /** Egy nyelv szövegei: a nap neve, és a figyelmeztetés aznapra, illetve előző napra. */
    class Texts(val title: String, val today: String, val tomorrow: String)

    private val texts: Texts get() = if (Lang.english) en else hu
    val title: String get() = texts.title
    val todayText: String get() = texts.today
    val tomorrowText: String get() = texts.tomorrow

    fun isOn(date: LocalDate): Boolean = date.month == month && date.dayOfMonth == day

    companion object {
        fun on(date: LocalDate): Holiday? = entries.firstOrNull { it.isOn(date) }
    }
}

/** Az aznap mutatandó ünnepi figyelmeztetés: [today] igaz, ha maga a nap ünnep, hamis, ha a következő. */
data class HolidayNotice(val holiday: Holiday, val date: LocalDate, val today: Boolean) {
    /** Naponként külön azonosító, így a bezárt sáv másnap újra megjelenik, ha akkor is van mit mondani. */
    val id: String get() = "holiday-$date-${if (today) "today" else "tomorrow"}"

    val title: String
        get() = if (today) holiday.title else tr("Holnap: ${holiday.title.lowercase()}", "Tomorrow: ${holiday.title}")

    val text: String get() = if (today) holiday.todayText else holiday.tomorrowText
}

/** A [date] napon mutatandó figyelmeztetés: ha aznap ünnep van, arról szól, különben a másnapiról, ha az ünnep. */
fun holidayNoticeFor(date: LocalDate): HolidayNotice? {
    Holiday.on(date)?.let { return HolidayNotice(it, date, today = true) }
    Holiday.on(date.plusDays(1))?.let { return HolidayNotice(it, date, today = false) }
    return null
}
