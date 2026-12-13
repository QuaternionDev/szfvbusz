package hu.szfvbus.watch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import hu.szfvbus.AppActivity
import hu.szfvbus.BuildConfig
import hu.szfvbus.R
import hu.szfvbus.data.TripWatchPlan
import hu.szfvbus.data.WatchOccurrence
import hu.szfvbus.data.WatchProgress
import hu.szfvbus.util.DevClock
import hu.szfvbus.util.TimeUtil

/** Egy épp figyelt indulás: a busz legutóbb ismert helyzete (null, ha még nem sikerült lekérdezni) és a járata. */
data class WatchStatus(val occurrence: WatchOccurrence, val progress: WatchProgress?, val tripId: String? = null)

/**
 * A járatfigyelés értesítései. Indulásonként egy: amikor a busz elindul, felugrik, utána csendben frissül
 * (hány megálló és mennyi idő van hátra), végül a megálló elhagyása után magától eltűnik. A pontos
 * figyelés alatt ezen felül egy csendes állandó értesítés is látszik.
 */
object TripWatchNotifier {
    private const val CHANNEL_RESULT = "trip_watch"
    private const val CHANNEL_ONGOING = "trip_watch_ongoing"
    const val ONGOING_ID = 3001
    private const val BLUE = 0xFF1565C0.toInt()
    private const val GREEN = 0xFF2E7D32.toInt()
    private const val GREY = 0xFF616161.toInt()

    /** Egy elakadt (már nem frissülő) értesítés ennyi idő után magától eltűnik. */
    private const val STALE_MS = 20 * 60 * 1000L
    private const val GONE_MS = 3 * 60 * 1000L

    const val EXTRA_OPEN_TRIP_ID = "hu.szfvbus.OPEN_TRIP_ID"
    const val EXTRA_OPEN_TRIP_DAY = "hu.szfvbus.OPEN_TRIP_DAY"
    const val EXTRA_OPEN_WATCHES = "hu.szfvbus.OPEN_WATCHES"
    const val ACTION_DISMISS = "hu.szfvbus.watch.DISMISS"
    const val EXTRA_KEY = "hu.szfvbus.watch.KEY"

    fun ensureChannels(context: Context) {
        val result = NotificationChannel(CHANNEL_RESULT, "Járatfigyelés", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Szól, amikor a figyelt busz elindul, és mutatja, hány megálló van még hátra"
        }
        val ongoing = NotificationChannel(CHANNEL_ONGOING, "Járatfigyelés háttérben", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Pontos figyelésnél látszik, amíg a busz meg nem érkezik"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(result, ongoing))
    }

    /**
     * A busz úton van a megálló felé. [alert]: felugrik és szól (indulás, 2 megálló, a megállónál), különben
     * csendben frissül. [first]: az indulásról most szólunk először.
     */
    fun progress(context: Context, status: WatchStatus, progress: WatchProgress.Coming, alert: Boolean, first: Boolean = alert) {
        val occurrence = status.occurrence
        val watch = occurrence.watch
        val now = TimeUtil.nowSec()
        val headline = when {
            progress.stopsLeft >= 3 -> "Még ${progress.stopsLeft} megálló"
            progress.stopsLeft >= 1 -> "Már csak ${progress.stopsLeft} megálló"
            progress.eta > now + 60 -> "Hamarosan indul"
            else -> "A megállóban van"
        }
        val started = if (first && progress.stopsTotal > 0) "Elindult. " else ""
        val text = "$started${watch.stopName}: ${TimeUtil.clock(progress.eta)} · ${sourceText(progress.realtime, progress.delaySec)}"
        val builder = base(context, CHANNEL_RESULT, if (progress.realtime) GREEN else BLUE, "$headline · ${route(occurrence)}", text)
            .setContentIntent(openTrip(context, status))
            .setDeleteIntent(dismissIntent(context, occurrence))
            .setOnlyAlertOnce(!alert)
            .setSilent(!alert)
            .setTimeoutAfter(STALE_MS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
        if (progress.eta > now) {
            // Visszaszámlálás a megállóból való indulásig; a két lekérdezés között is pontosan jár. A rendszer
            // valós órája szerint jár, ezért a fejlesztői (eltolt, gyorsított) idő átszámítva.
            val etaRealMs = System.currentTimeMillis() + ((progress.eta * 1000 - DevClock.nowMs()) / DevClock.speed).toLong()
            builder.setWhen(etaRealMs).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
        }
        if (progress.stopsTotal > 0) builder.setProgress(progress.stopsTotal, progress.stopsTotal - progress.stopsLeft, false)
        send(context, occurrence.key.hashCode(), builder.build())
    }

    /** A busz elhagyta a megállót: rövid ideig még látszik, aztán eltűnik. */
    fun gone(context: Context, status: WatchStatus, progress: WatchProgress.Gone, alert: Boolean) {
        val occurrence = status.occurrence
        val text = "${occurrence.watch.stopName}: ${TimeUtil.clock(progress.at)} · ${if (progress.realtime) "élő adat szerint" else "menetrend szerint"}"
        val notification = base(context, CHANNEL_RESULT, GREY, "Elment · ${route(occurrence)}", text)
            .setContentIntent(openTrip(context, status))
            .setOnlyAlertOnce(true)
            .setSilent(!alert)
            .setTimeoutAfter(GONE_MS)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .build()
        send(context, occurrence.key.hashCode(), notification)
    }

    fun notRunning(context: Context, occurrence: WatchOccurrence) {
        val watch = occurrence.watch
        val notification = base(
            context,
            CHANNEL_RESULT,
            GREY,
            "Ma nem közlekedik · ${watch.line}, ${TimeUtil.clock(occurrence.scheduled)}",
            "${watch.stopName} → ${watch.headsign}: a mai menetrendben nincs ilyen indulás.",
        )
            .setContentIntent(openWatches(context, occurrence.key.hashCode()))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        send(context, occurrence.key.hashCode(), notification)
    }

    /** A pontos figyelés állandó értesítése. */
    fun ongoing(context: Context, statuses: List<WatchStatus>): Notification {
        val first = statuses.firstOrNull()
        val title = when {
            first == null -> "Járatfigyelés"
            statuses.size == 1 -> "Figyeljük: ${route(first.occurrence)}"
            else -> "${statuses.size} járatot figyelünk"
        }
        val text = when {
            first == null -> "Betöltés…"
            statuses.size == 1 -> stateText(first)
            else -> statuses.joinToString("\n") { "${it.occurrence.watch.line}: ${stateText(it)}" }
        }
        return base(context, CHANNEL_ONGOING, BLUE, title, text)
            .setContentIntent(openWatches(context, 0))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun stateText(status: WatchStatus): String = when (val p = status.progress) {
        null -> "${status.occurrence.watch.stopName}, ${TimeUtil.clock(status.occurrence.scheduled)} · betöltés…"
        is WatchProgress.Waiting ->
            "Még nem indult el (${TimeUtil.clock(p.startsAt)}), szólunk, ha elindul" + if (p.realtime) " · élőben követhető" else ""
        is WatchProgress.Coming -> if (p.stopsLeft > 0) "Úton van, még ${p.stopsLeft} megálló" else "A megállónál"
        is WatchProgress.Gone -> "Elment"
        WatchProgress.NotRunning -> "Ma nem közlekedik"
    }

    private fun sourceText(realtime: Boolean, delaySec: Int): String = when {
        !realtime -> "menetrend szerint (nem követhető élőben)"
        delaySec in -59..59 -> "élő adat, pontos"
        else -> "élő adat, ${TimeUtil.delayText(delaySec)}"
    }

    private fun route(occurrence: WatchOccurrence) = "${occurrence.watch.line} → ${occurrence.watch.headsign}"

    private fun base(context: Context, channel: String, color: Int, title: String, text: String): NotificationCompat.Builder {
        ensureChannels(context)
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(color)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .apply { if (BuildConfig.DEBUG) setSubText("Debug build") }
    }

    fun cancel(context: Context, key: String) {
        NotificationManagerCompat.from(context).cancel(key.hashCode())
    }

    fun updateOngoing(context: Context, notification: Notification) = send(context, ONGOING_ID, notification)

    private fun openTrip(context: Context, status: WatchStatus): PendingIntent {
        val tripId = status.tripId ?: return openWatches(context, status.occurrence.key.hashCode())
        val intent = Intent(context, AppActivity::class.java)
            .putExtra(EXTRA_OPEN_TRIP_ID, tripId)
            .putExtra(EXTRA_OPEN_TRIP_DAY, TripWatchPlan.serviceDayStart(status.occurrence.date))
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, status.occurrence.key.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Ha a felhasználó elhúzza az értesítést, azt az indulást már nem követjük tovább. */
    private fun dismissIntent(context: Context, occurrence: WatchOccurrence): PendingIntent {
        val intent = Intent(context, TripWatchReceiver::class.java)
            .setAction(ACTION_DISMISS)
            .putExtra(EXTRA_KEY, occurrence.key)
        return PendingIntent.getBroadcast(
            context, occurrence.key.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openWatches(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, AppActivity::class.java)
            .putExtra(EXTRA_OPEN_WATCHES, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, REQUEST_WATCHES + requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private const val REQUEST_WATCHES = 7000

    private fun send(context: Context, id: Int, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Az engedélyt időközben visszavonták.
        }
    }
}
