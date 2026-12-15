package hu.szfvbus.data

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
enum class Holiday(val month: Month, val day: Int, val title: String, val todayText: String, val tomorrowText: String) {
    CHRISTMAS_EVE(
        Month.DECEMBER, 24, "Szenteste",
        "Ma ünnepi menetrend szerint járnak a buszok, és a közlekedés már délután véget ér.",
        "Holnap ünnepi menetrend szerint járnak a buszok, és a közlekedés már délután véget ér.",
    ),
    CHRISTMAS_DAY(
        Month.DECEMBER, 25, "Karácsony",
        "Ma munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
        "Holnap munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
    ),
    BOXING_DAY(
        Month.DECEMBER, 26, "Karácsony másnapja",
        "Ma is munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
        "Holnap is munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
    ),
    NEW_YEARS_EVE(
        Month.DECEMBER, 31, "Szilveszter",
        "Ma ünnepi menetrend szerint járnak a buszok, és a közlekedés már este véget ér, éjszakai járatok nélkül.",
        "Holnap ünnepi menetrend szerint járnak a buszok, és a közlekedés már este véget ér, éjszakai járatok nélkül.",
    ),
    NEW_YEARS_DAY(
        Month.JANUARY, 1, "Újév",
        "Ma munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
        "Holnap munkaszüneti napi (vasárnapi) menetrend szerint járnak a buszok.",
    ),
    ;

    fun isOn(date: LocalDate): Boolean = date.month == month && date.dayOfMonth == day

    companion object {
        fun on(date: LocalDate): Holiday? = entries.firstOrNull { it.isOn(date) }
    }
}

/** Az aznap mutatandó ünnepi figyelmeztetés: [today] igaz, ha maga a nap ünnep, hamis, ha a következő. */
data class HolidayNotice(val holiday: Holiday, val date: LocalDate, val today: Boolean) {
    /** Naponként külön azonosító, így a bezárt sáv másnap újra megjelenik, ha akkor is van mit mondani. */
    val id: String get() = "holiday-$date-${if (today) "today" else "tomorrow"}"

    val title: String get() = if (today) holiday.title else "Holnap: ${holiday.title.lowercase()}"

    val text: String get() = if (today) holiday.todayText else holiday.tomorrowText
}

/** A [date] napon mutatandó figyelmeztetés: ha aznap ünnep van, arról szól, különben a másnapiról, ha az ünnep. */
fun holidayNoticeFor(date: LocalDate): HolidayNotice? {
    Holiday.on(date)?.let { return HolidayNotice(it, date, today = true) }
    Holiday.on(date.plusDays(1))?.let { return HolidayNotice(it, date, today = false) }
    return null
}
