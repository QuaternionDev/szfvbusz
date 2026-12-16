package hu.szfvbus.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import hu.szfvbus.AppActivity
import hu.szfvbus.R
import hu.szfvbus.SzfvBusApp
import hu.szfvbus.data.LineColors
import hu.szfvbus.data.model.directionGroups
import hu.szfvbus.data.model.earlyLoginSuspected
import hu.szfvbus.util.TimeUtil
import hu.szfvbus.util.tr
import hu.szfvbus.util.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

/**
 * Kezdőképernyős widget a kedvenc megállók következő indulásaival (BÉTA). Az adatokat a
 * [FavoritesWidgetWorker] tölti le; a rendszer félóránként, a felhasználó a frissítés gombbal, az
 * alkalmazás pedig a bezárásakor kér frissítést.
 */
class FavoritesWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        FavoritesWidgetWorker.refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        // Android 12-től a rendszer maga választ a méretváltozatok közül; korábban újra kell rajzolni.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) FavoritesWidgetWorker.refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) FavoritesWidgetWorker.refresh(context)
    }

    companion object {
        private const val ACTION_REFRESH = "hu.szfvbus.widget.REFRESH"

        /** Az alkalmazás megnyitása egy megállónál: a widget sorai erre mutatnak. */
        const val ACTION_OPEN_STOP = "hu.szfvbus.OPEN_STOP"
        const val EXTRA_STOP_NAME = "stop_name"
        const val EXTRA_STOP_ID = "stop_id"

        fun widgetIds(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, FavoritesWidget::class.java))

        /** Frissít, ha van kitett widget (például amikor az alkalmazás a háttérbe kerül). */
        fun refreshIfPlaced(context: Context) {
            if (widgetIds(context).isNotEmpty()) FavoritesWidgetWorker.refresh(context)
        }

        /** A legutóbb letöltött indulások, hogy egy sikertelen frissítés után se tűnjenek el. */
        private var lastStops: List<WidgetStop>? = null
        private var lastUpdated: String? = null

        /**
         * Kirajzolja a widgeteket. Android 12-től minden lehetséges magassághoz elkészül egy változat, és a
         * rendszer a widget tényleges méretéhez illőt mutatja, így átméretezéskor azonnal annyi megálló
         * látszik, amennyi elfér. Korábban a widget megadott magasságához készül egy.
         */
        internal fun render(context: Context, stops: List<WidgetStop>, status: String? = null) {
            val updated = TimeUtil.clock(TimeUtil.nowSec())
            lastStops = stops
            lastUpdated = updated
            draw(context, stops, status ?: tr("Frissítve $updated", "Updated $updated"))
        }

        /** Sikertelen frissítéskor a korábbi indulások maradnak, csak az állapotsor szól. */
        internal fun showError(context: Context, message: String) {
            val stops = lastStops
            if (stops != null) {
                draw(context, stops, tr("Nem sikerült frissíteni", "Could not refresh") + " (${lastUpdated.orEmpty()})")
            } else {
                draw(context, emptyList(), tr("Nem sikerült frissíteni", "Could not refresh"), message)
            }
        }

        private fun draw(context: Context, stops: List<WidgetStop>, status: String, message: String? = null) {
            val manager = AppWidgetManager.getInstance(context)
            val badges = HashMap<Pair<String, Int>, Bitmap>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val views = RemoteViews(
                    SIZE_STEPS_DP.associate { h ->
                        SizeF(MIN_WIDTH_DP, h.toFloat()) to views(context, stops, h, status, message, badges)
                    },
                )
                for (id in widgetIds(context)) manager.updateAppWidget(id, views)
                return
            }
            for (id in widgetIds(context)) {
                val heightDp = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                    .takeIf { it > 0 } ?: DEFAULT_HEIGHT_DP
                manager.updateAppWidget(id, views(context, stops, heightDp, status, message, badges))
            }
        }

        private fun views(
            context: Context,
            stops: List<WidgetStop>,
            heightDp: Int,
            status: String,
            message: String?,
            badges: MutableMap<Pair<String, Int>, Bitmap>,
        ): RemoteViews {
            val root = RemoteViews(context.packageName, R.layout.widget_favorites)
            root.setOnClickPendingIntent(R.id.widget_title, openApp(context, null, null))
            root.setOnClickPendingIntent(R.id.widget_refresh, refreshIntent(context))
            // Az alkalmazáson belül választott nyelven, ami eltérhet a telefonétól.
            root.setTextViewText(R.id.widget_heading, tr("★ Kedvencek", "★ Favourites"))
            root.setTextViewText(R.id.widget_beta, tr("BÉTA", "BETA"))
            root.setContentDescription(R.id.widget_refresh, tr("Frissítés", "Refresh"))
            root.setTextViewText(R.id.widget_status, status)
            root.removeAllViews(R.id.widget_rows)
            if (stops.isEmpty()) {
                root.setViewVisibility(R.id.widget_message, View.VISIBLE)
                root.setTextViewText(
                    R.id.widget_message,
                    message ?: tr(
                        "Még nincs kedvenc megállód. Az alkalmazásban egy megálló ☆ gombjával adhatsz hozzá.",
                        "No favourite stops yet. Add one in the app with the ☆ button of a stop.",
                    ),
                )
                return root
            }
            root.setViewVisibility(R.id.widget_message, View.GONE)
            val rows = fitRows(stops, heightDp)
            stops.zip(rows).forEach { (stop, count) ->
                val open = openApp(context, stop.name, stop.stopId)
                root.addView(
                    R.id.widget_rows,
                    RemoteViews(context.packageName, R.layout.widget_favorites_stop).apply {
                        setTextViewText(R.id.stop_name, stop.name)
                        setTextViewText(R.id.stop_direction, stop.direction.orEmpty())
                        setViewVisibility(R.id.stop_direction, if (stop.direction != null) View.VISIBLE else View.GONE)
                        setOnClickPendingIntent(R.id.stop_root, open)
                    },
                )
                if (stop.departures.isEmpty()) {
                    root.addView(
                        R.id.widget_rows,
                        RemoteViews(context.packageName, R.layout.widget_favorites_departure).apply {
                            setViewVisibility(R.id.dep_badge, View.GONE)
                            setTextViewText(R.id.dep_headsign, tr("Nincs indulás a következő órákban", "No departures in the next few hours"))
                            setTextViewText(R.id.dep_time, "")
                            setOnClickPendingIntent(R.id.dep_root, open)
                        },
                    )
                }
                stop.departures.take(count).forEach { dep ->
                    root.addView(
                        R.id.widget_rows,
                        RemoteViews(context.packageName, R.layout.widget_favorites_departure).apply {
                            // Ugyanaz a kép minden méretváltozatban, így csak egyszer kerül át a kezdőképernyőre.
                            setImageViewBitmap(R.id.dep_badge, badges.getOrPut(dep.line to dep.color) { badge(context, dep.line, dep.color) })
                            setTextViewText(R.id.dep_headsign, dep.headsign)
                            setTextViewText(R.id.dep_time, dep.time)
                            setTextColor(
                                R.id.dep_time,
                                context.getColor(if (dep.realtime) R.color.widget_realtime else R.color.widget_text),
                            )
                            setOnClickPendingIntent(R.id.dep_root, open)
                        },
                    )
                }
            }
            return root
        }

        private fun openApp(context: Context, stopName: String?, stopId: String?): PendingIntent {
            val intent = Intent(context, AppActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (stopName != null) {
                intent.action = ACTION_OPEN_STOP
                intent.putExtra(EXTRA_STOP_NAME, stopName).putExtra(EXTRA_STOP_ID, stopId)
            }
            // Megállónként külön kérés, különben a rendszer egyetlen PendingIntentet használna mindegyikhez.
            val requestCode = listOf(stopName, stopId).hashCode()
            return PendingIntent.getActivity(
                context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, FavoritesWidget::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** A vonalszám színes jelvénye, mint az alkalmazásban (a widget csak képként tud lekerekített színes hátteret). */
        private fun badge(context: Context, line: String, color: Int): Bitmap {
            val density = context.resources.displayMetrics.density
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 14 * density
                typeface = Typeface.DEFAULT_BOLD
                this.color = LineColors.WHITE
                textAlign = Paint.Align.CENTER
            }
            val height = (24 * density).toInt()
            val width = maxOf((34 * density).toInt(), (paint.measureText(line) + 12 * density).toInt())
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val radius = 7 * density
            canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
            val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2
            canvas.drawText(line, width / 2f, baseline, paint)
            return bitmap
        }

        private const val DEFAULT_HEIGHT_DP = 180

        /** A méretváltozatok magasságai (dp); a szélességük kicsi, hogy mindig elférjenek. */
        private val SIZE_STEPS_DP = (110..710 step 50).toList()
        private const val MIN_WIDTH_DP = 100f
    }
}

/** Letölti a kedvenc megállók indulásait, és kirajzolja velük a widgeteket. */
class FavoritesWidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (FavoritesWidget.widgetIds(context).isEmpty()) return Result.success()
        val stops = try {
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FavoritesWidget.showError(context, e.userMessage())
            return Result.success()
        }
        FavoritesWidget.render(context, stops)
        return Result.success()
    }

    private suspend fun load(): List<WidgetStop> = coroutineScope {
        val container = (applicationContext as SzfvBusApp).container
        val repo = container.transit
        val prefs = container.prefs.prefs.first()
        val net = repo.network()
        val now = TimeUtil.nowSec()

        fun toWidget(list: List<hu.szfvbus.data.model.Departure>) = list
            .filter { (prefs.showIntercity || it.isLocal) && it.expected >= now - 60 }
            .sortedBy { it.expected }
            .take(WidgetSizes.MAX_ROWS_PER_STOP)
            .map { dep ->
                // A gyanúsan korai élő időnél a menetrend szerinti idő a megbízhatóbb.
                val early = dep.earlyLoginSuspected
                WidgetDeparture(
                    line = dep.line,
                    color = LineColors.forLine(dep.line, dep.isLocal),
                    headsign = dep.headsign,
                    time = TimeUtil.clock(if (early) dep.scheduled else dep.expected),
                    realtime = dep.isRealtime && !early,
                )
            }

        val whole = prefs.favoriteStops.sorted().mapNotNull { name ->
            val group = net.group(name) ?: return@mapNotNull null
            async { WidgetStop(name, null, null, toWidget(repo.departures(group.ids, count = 4, rangeSec = RANGE_SEC))) }
        }
        val directions = prefs.favoriteDirections.mapNotNull { id ->
            val stop = net.stops[id] ?: return@mapNotNull null
            val group = net.group(stop.name) ?: return@mapNotNull null
            async {
                val departures = repo.departures(group.sameDirection(listOf(id)), count = 4, rangeSec = RANGE_SEC)
                val label = directionGroups(departures, net.stops, firstStopId = id).firstOrNull()?.label
                WidgetStop(stop.name, label ?: stop.directionLabel, id, toWidget(departures))
            }
        }
        // Mint a Kedvencek fülön: név szerint, egy megállón belül az egész megálló elöl.
        (whole.awaitAll() + directions.awaitAll())
            .sortedWith(compareBy<WidgetStop> { it.name }.thenBy { it.direction != null }.thenBy { it.direction })
    }

    companion object {
        private const val NAME = "favorites-widget-refresh"
        private const val RANGE_SEC = 12 * 3600

        fun refresh(context: Context) {
            val request = OneTimeWorkRequestBuilder<FavoritesWidgetWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
