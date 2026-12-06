package hu.szfvbus.widget

/** Egy indulás a widgeten: a vonal, az úti cél és az indulás ideje. */
data class WidgetDeparture(
    val line: String,
    val color: Int,
    val headsign: String,
    val time: String,
    val realtime: Boolean,
)

/** Egy kedvenc megálló (vagy egy kedvenc iránya) a widgeten. */
data class WidgetStop(
    val name: String,
    /** Kedvenc iránynál az irány neve. */
    val direction: String?,
    /** Koppintásra ez a peron iránya kerül előre a megállóban. */
    val stopId: String?,
    val departures: List<WidgetDeparture>,
)

/** A widget méretei dp-ben, a layoutokkal összhangban. */
internal object WidgetSizes {
    /** A keret (2 × 12 dp) és a fejléc a címmel, a BÉTA címkével és a frissítés gombbal. */
    const val CHROME_DP = 64
    /** A megálló neve a fölötte lévő térközzel. */
    const val STOP_HEADER_DP = 32
    /** Kedvenc iránynál a név alatti irány sora. */
    const val DIRECTION_DP = 18
    const val ROW_DP = 32
    const val MAX_ROWS_PER_STOP = 3

    fun header(stop: WidgetStop) = STOP_HEADER_DP + if (stop.direction != null) DIRECTION_DP else 0
}

/**
 * Megállónként hány sor fér el a [heightDp] magas widgetben. Előbb minden megálló kap egy sort, amíg
 * elfér, utána a maradék hely körbejárva oszlik el, így minél több kedvenc látszik. Egy megálló, ahonnan
 * nem indul semmi, egy „nincs indulás” sort kap.
 */
fun fitRows(stops: List<WidgetStop>, heightDp: Int): List<Int> {
    var left = heightDp - WidgetSizes.CHROME_DP
    val rows = mutableListOf<Int>()
    for (stop in stops) {
        val needed = WidgetSizes.header(stop) + WidgetSizes.ROW_DP
        if (left < needed) break
        rows += 1
        left -= needed
    }
    var grew = true
    while (grew) {
        grew = false
        for (i in rows.indices) {
            val wanted = stops[i].departures.size.coerceIn(1, WidgetSizes.MAX_ROWS_PER_STOP)
            if (rows[i] < wanted && left >= WidgetSizes.ROW_DP) {
                rows[i]++
                left -= WidgetSizes.ROW_DP
                grew = true
            }
        }
    }
    return rows
}
