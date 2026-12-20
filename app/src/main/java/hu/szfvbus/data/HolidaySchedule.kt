package hu.szfvbus.data

import hu.szfvbus.util.Lang
import hu.szfvbus.util.tr
import java.time.LocalDate

/**
 * Az év végi időszak napjai, amikor a helyi buszok a szokásostól eltérő menetrend szerint járnak. A MÁV adata
 * már tartalmazza az ünnepi menetrendet, ezért az alkalmazás indulási idői eleve jók; ez csak figyelmeztet,
 * hogy ne a megszokott indulásokkal számoljanak.
 *
 * Forrás: Székesfehérvár hivatalos közleménye (szekesfehervar.hu, 2026. 12. 17., „Az ünnepi időszakban
 * változik az autóbuszok menetrendje”):
 * - dec. 21–23. és 28–31.: tanszünetes munkanap;
 * - dec. 24–27.: munkaszüneti menetrend; szenteste 16 órakor indulnak az utolsó járatok a belvárosi
 *   végállomásokról, a külvárosiakról menetrend szerint jönnek vissza;
 * - dec. 31.: tanszünetes munkanap, de 19 órakor indulnak az utolsó járatok a belvárosi végállomásokról;
 * - jan. 1. és 3.: munkaszüneti nap, jan. 2.: szombat, jan. 4-től újra tanítási nap.
 * Éjszakai járat a MÁV adata szerint sem szenteste, sem szilveszterkor nincs (ellenőrizve 2026. 12. 15-én).
 */
enum class Holiday(
    private val hu: Texts,
    private val en: Texts,
    /** Igaz, ha az előző napon is szólni kell róla (a téli szünet hétköznapjainál nem kell). */
    val warnDayBefore: Boolean = true,
) {
    WINTER_BREAK(
        Texts(
            "Téli szünet",
            "A téli szünetben hétköznap is ritkábban, tanszünetes menetrend szerint járnak a buszok. " +
                "Január 4-től újra a megszokott rend szerint.",
            "",
        ),
        Texts(
            "Winter break",
            "During the school winter break, buses run less often on weekdays, on the school holiday timetable. " +
                "The regular timetable returns on January 4.",
            "",
        ),
        warnDayBefore = false,
    ),
    CHRISTMAS_EVE(
        Texts(
            "Szenteste",
            "Ma munkaszüneti (vasárnapi) menetrend szerint járnak a buszok, és a belvárosi végállomásokról " +
                "már 16 órakor indulnak az utolsó járatok.",
            "Holnap munkaszüneti (vasárnapi) menetrend szerint járnak a buszok, és a belvárosi végállomásokról " +
                "már 16 órakor indulnak az utolsó járatok.",
        ),
        Texts(
            "Christmas Eve",
            "Buses run on the public holiday (Sunday) timetable today, and the last buses leave the city centre " +
                "terminals at 4 pm.",
            "Buses run on the public holiday (Sunday) timetable tomorrow, and the last buses leave the city centre " +
                "terminals at 4 pm.",
        ),
    ),
    CHRISTMAS_DAY(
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
        Texts(
            "Szilveszter",
            "Ma tanszünetes menetrend szerint járnak a buszok, de a belvárosi végállomásokról már 19 órakor " +
                "indulnak az utolsó járatok. Éjszakai járat nincs.",
            "Holnap tanszünetes menetrend szerint járnak a buszok, de a belvárosi végállomásokról már 19 órakor " +
                "indulnak az utolsó járatok. Éjszakai járat nincs.",
        ),
        Texts(
            "New Year's Eve",
            "Buses run on the school holiday timetable today, but the last buses leave the city centre terminals " +
                "at 7 pm. There are no night buses.",
            "Buses run on the school holiday timetable tomorrow, but the last buses leave the city centre terminals " +
                "at 7 pm. There are no night buses.",
        ),
    ),
    NEW_YEARS_DAY(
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

    companion object {
        /**
         * A 2026/27-es időszak napjai. Az idők évről évre változnak, ezért csak ezekre a napokra szól; jövőre
         * az új közlemény alapján kell frissíteni, addig nem jelenik meg elavult figyelmeztetés.
         */
        private val days: Map<LocalDate, Holiday> = buildMap {
            for (d in listOf(21, 22, 23, 28, 29, 30)) put(LocalDate.of(2026, 12, d), WINTER_BREAK)
            put(LocalDate.of(2026, 12, 24), CHRISTMAS_EVE)
            put(LocalDate.of(2026, 12, 25), CHRISTMAS_DAY)
            put(LocalDate.of(2026, 12, 26), BOXING_DAY)
            put(LocalDate.of(2026, 12, 31), NEW_YEARS_EVE)
            put(LocalDate.of(2027, 1, 1), NEW_YEARS_DAY)
        }

        fun on(date: LocalDate): Holiday? = days[date]
    }
}

/** Az aznap mutatandó ünnepi figyelmeztetés: [today] igaz, ha maga a nap ünnep, hamis, ha a következő. */
data class HolidayNotice(val holiday: Holiday, val date: LocalDate, val today: Boolean) {
    /** Naponként külön azonosító, így a bezárt sáv másnap újra megjelenik, ha akkor is van mit mondani. */
    val id: String get() = "holiday-$date-${if (today) "today" else "tomorrow"}"

    val title: String
        get() = if (today) holiday.title else tr("Holnap: ${holiday.title.lowercase()}", "Tomorrow: ${holiday.title}")

    val text: String get() = if (today) holiday.todayText else holiday.tomorrowText

    /** A sávra koppintva megnyíló hivatalos közlemény. */
    val url: String get() = HOLIDAY_SOURCE_URL
}

/** Székesfehérvár hivatalos közleménye a 2026/27-es ünnepi menetrendről (Városportál, 2026. 12. 17.). */
const val HOLIDAY_SOURCE_URL = "https://www.szekesfehervar.hu/az-unnepi-idoszakban-valtozik-az-autobuszok-menetrendje"

/**
 * A [date] napon mutatandó figyelmeztetés. A másnapi ünnep előre szól, és megelőzi az aznapi téli szünetet
 * (dec. 23-án már szenteste a téma); maga az ünnepnap a másnapinál fontosabb.
 */
fun holidayNoticeFor(date: LocalDate): HolidayNotice? {
    val today = Holiday.on(date)
    if (today != null && today != Holiday.WINTER_BREAK) return HolidayNotice(today, date, today = true)
    Holiday.on(date.plusDays(1))?.takeIf { it.warnDayBefore }?.let { return HolidayNotice(it, date, today = false) }
    return today?.let { HolidayNotice(it, date, today = true) }
}
