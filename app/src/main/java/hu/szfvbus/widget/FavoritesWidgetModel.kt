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
    /** A keret és a fejléc a címmel, a BÉTA címkével és a frissítés gombbal. */
    const val CHROME_DP = 56
    const val STOP_HEADER_DP = 24
    const val ROW_DP = 26
    const val MAX_ROWS_PER_STOP = 3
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
        if (left < WidgetSizes.STOP_HEADER_DP + WidgetSizes.ROW_DP) break
        rows += 1
        left -= WidgetSizes.STOP_HEADER_DP + WidgetSizes.ROW_DP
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
