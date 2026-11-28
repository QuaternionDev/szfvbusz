package hu.szfvbus.data

import hu.szfvbus.util.TimeUtil
import java.time.LocalDate
import java.time.Month

/** A karácsonyi időszak, amikor a karácsonyi téma választható: december 1-jétől 28-áig. */
object ChristmasSeason {
    const val FIRST_DAY = 1
    const val LAST_DAY = 28

    /** A [date] a szezonba esik-e; alapból a mai nap (a fejlesztői óra szerint). */
    fun isActive(date: LocalDate = TimeUtil.today()): Boolean =
        date.month == Month.DECEMBER && date.dayOfMonth in FIRST_DAY..LAST_DAY
}
