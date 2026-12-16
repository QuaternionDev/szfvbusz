package hu.szfvbus.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

object TimeUtil {
    val ZONE: ZoneId = ZoneId.of("Europe/Budapest")

    private val clock = DateTimeFormatter.ofPattern("HH:mm")
    val serviceDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val serviceDate = serviceDateFormat
    private val months = listOf("jan.", "febr.", "márc.", "ápr.", "máj.", "jún.", "júl.", "aug.", "szept.", "okt.", "nov.", "dec.")
    private val weekdays = listOf("hétfő", "kedd", "szerda", "csütörtök", "péntek", "szombat", "vasárnap")
    private val monthsEn = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val weekdaysEn = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val weekdayShortHu = listOf("H", "K", "Sze", "Cs", "P", "Szo", "V")
    private val weekdayShortEn = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    /** A hét napjainak rövidítése (1 = hétfő … 7 = vasárnap). */
    val WEEKDAY_SHORT: List<String> get() = if (Lang.english) weekdayShortEn else weekdayShortHu

    /** "dec. 12., szombat"; angolul "Saturday, 12 Dec". */
    fun dayText(date: LocalDate): String = if (Lang.english) {
        "${weekdaysEn[date.dayOfWeek.value - 1]}, ${date.dayOfMonth} ${monthsEn[date.monthValue - 1]}"
    } else {
        "${months[date.monthValue - 1]} ${date.dayOfMonth}., ${weekdays[date.dayOfWeek.value - 1]}"
    }

    /** "hétköznap", "hétvégén", "minden nap", vagy a napok rövidítése: "H, Sze, P". */
    fun daysText(days: Set<Int>): String = when (days) {
        (1..7).toSet() -> tr("minden nap", "every day")
        (1..5).toSet() -> tr("hétköznap", "on weekdays")
        setOf(6, 7) -> tr("hétvégén", "at weekends")
        else -> days.sorted().joinToString(", ") { WEEKDAY_SHORT[it - 1] }
    }
    private val isoDate = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val isoTime = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun nowSec(): Long = DevClock.nowMs() / 1000

    fun nowDateTime(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(DevClock.nowMs()), ZONE)

    fun today(): LocalDate = nowDateTime().toLocalDate()

    fun clock(epochSec: Long): String =
        clock.format(Instant.ofEpochSecond(epochSec).atZone(ZONE))

    fun serviceDate(date: LocalDate): String = serviceDate.format(date)

    fun serviceDateOf(serviceDayEpochSec: Long): LocalDate =
        Instant.ofEpochSecond(serviceDayEpochSec).atZone(ZONE).toLocalDate()

    fun isoDate(dateTime: LocalDateTime): String = isoDate.format(dateTime)

    fun isoTime(dateTime: LocalDateTime): String = isoTime.format(dateTime)

    /** Egész percek az [epochSec] időpontig, lefelé kerekítve; negatív, ha már elmúlt. */
    fun minutesUntil(epochSec: Long, now: Long = nowSec()): Int =
        Math.floorDiv(epochSec - now, 60L).toInt()

    /** "most", "3 perc", "1 ó 5 p", vagy a távoli indulásoknál az óra:perc. */
    fun relative(epochSec: Long, now: Long = nowSec()): String {
        val min = minutesUntil(epochSec, now)
        return when {
            min <= 0 -> tr("most", "now")
            min < 60 -> tr("$min perc", "$min min")
            else -> clock(epochSec)
        }
    }

    /** Olvasható késés, pl. "3 perc késés", "1 perc siet", "pontos". */
    fun delayText(delaySec: Int): String {
        val min = (delaySec / 60.0).roundToInt()
        return when {
            min > 0 -> tr("$min perc késés", "$min min late")
            min < 0 -> tr("${-min} perc siet", "${-min} min early")
            else -> tr("pontos", "on time")
        }
    }

    fun durationText(seconds: Long): String {
        val totalMin = ((seconds + 59) / 60).toInt()
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) tr("$h ó $m p", "$h h $m min") else tr("$m perc", "$m min")
    }
}
