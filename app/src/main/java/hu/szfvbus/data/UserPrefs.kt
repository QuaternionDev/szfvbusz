package hu.szfvbus.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import hu.szfvbus.util.tr
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "prefs")

data class Prefs(
    /** Megállócsoportok nevei (lásd [hu.szfvbus.data.model.StopGroup]). */
    val favoriteStops: Set<String> = emptySet(),
    /** A vonalak gtfsId-i. */
    val favoriteLines: Set<String> = emptySet(),
    /** Kedvenc megállóirányok, irányonként egy peron azonosítójával (lásd [hu.szfvbus.data.model.StopGroup.sameDirection]). */
    val favoriteDirections: Set<String> = emptySet(),
    val showIntercity: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: ColorTheme = ColorTheme.SZFVBUSZ,
    /** A karácsonyi téma előtti színvilág: a szezon végén erre áll vissza. */
    val colorThemeBeforeChristmas: ColorTheme? = null,
    /** Értesítések az új forgalmi változásokról. */
    val notifyAlerts: Boolean = true,
    /** A rejtett fejlesztői mód, a Névjegyből kapcsolható be. */
    val devMode: Boolean = false,
    /** Az indítási figyelmeztetések, amelyeknél a „Ne mutasd újra” gombot választották. */
    val hiddenNotices: Set<String> = emptySet(),
    /** Induláskor (naponta legfeljebb egyszer) megnézi, van-e új verzió a GitHubon. */
    val checkUpdates: Boolean = true,
    /** A verzió, amelynél a „Kihagyom” gombot választották; erről nem szól többet. */
    val skippedVersion: String? = null,
    /** A Közelben fül keresési sugara méterben, a [NEARBY_RADII] egyike. */
    val nearbyRadiusM: Int = DEFAULT_NEARBY_RADIUS,
    /** A választott indítóikon; null esetén a build alapértelmezettje (lásd [AppIcon.default]). */
    val appIcon: AppIcon? = null,
    /** A bérlet fajtája; null, ha a felhasználó nem válaszolt (vagy kihagyta). */
    val passType: PassType? = null,
    /** Az elektronikus bérletet tároló alkalmazás; null, ha nincs megadva. */
    val passApp: PassApp? = null,
    /** A névtelen használati statisztika (lásd [UsageStats]); a menüben kikapcsolható. */
    val usageStats: Boolean = true,
)

/** A felhasználó bérlete. */
enum class PassType(private val hu: String, private val en: String) {
    NONE("Nincs bérletem", "I have no pass"),
    PAPER("Papír alapú", "Paper pass"),
    ELECTRONIC("Elektronikus", "Electronic"),
    ;

    val label: String get() = tr(hu, en)
}

/** Az elektronikus bérletet tároló alkalmazások; a [packageName] a Google Play azonosító. */
enum class PassApp(val label: String, val description: String, val packageName: String) {
    MOBILJEGY("Mobiljegy", "Nemzeti Mobilfizetési Zrt.", "hu.nemzetimobilfizetes.mobiljegyapp"),
    SIMPLE("Simple", "OTP Mobil", "com.otpmobil.simple.phoenix"),
}

/** Az alkalmazás, amelyet a Bérletem gomb megnyit: csak elektronikus bérletnél, ha meg van adva. */
val Prefs.passAppToOpen: PassApp? get() = passApp.takeIf { passType == PassType.ELECTRONIC }

/** A Közelben fülön választható keresési sugarak méterben. */
val NEARBY_RADII = listOf(300, 500, 700, 1000, 1500)
const val DEFAULT_NEARBY_RADIUS = 700

enum class ThemeMode(private val hu: String, private val en: String) {
    SYSTEM("Rendszer szerint", "Follow system"),
    LIGHT("Világos", "Light"),
    DARK("Sötét", "Dark"),
    ;

    val label: String get() = tr(hu, en)
}

/** Az alkalmazás színvilága, a világos/sötét módtól függetlenül választható. */
enum class ColorTheme(private val names: Pair<String, String>, private val descriptions: Pair<String, String>) {
    SZFVBUSZ("SzfvBusz" to "SzfvBusz", "Az alapértelmezett kék" to "The default blue"),
    BUDAPESTGO("BudapestGO" to "BudapestGO", "A BudapestGO alkalmazás lilája" to "The purple of the BudapestGO app"),
    /** Csak a karácsonyi időszakban választható (lásd [ChristmasSeason]). */
    CHRISTMAS("Karácsonyi" to "Christmas", "Fenyőzöld és piros, a karácsonyi hangulatért" to "Pine green and red, for the festive mood"),
    ;

    val label: String get() = tr(names.first, names.second)
    val description: String get() = tr(descriptions.first, descriptions.second)
}

/** Az alkalmazás indítóikonja. A karácsonyi csak a szezonban, a debug csak a debug buildben választható. */
enum class AppIcon(private val names: Pair<String, String>, private val descriptions: Pair<String, String>) {
    STANDARD("Sima" to "Standard", "A megszokott kék busz" to "The familiar blue bus"),
    CHRISTMAS("Karácsonyi" to "Christmas", "Busz mikulássapkában, december 28-áig" to "A bus in a Santa hat, until 28 December"),
    DEBUG("Debug" to "Debug", "A fejlesztői build szürke ikonja" to "The grey icon of the development build"),
    ;

    val label: String get() = tr(names.first, names.second)
    val description: String get() = tr(descriptions.first, descriptions.second)

    companion object {
        fun default(debug: Boolean): AppIcon = if (debug) DEBUG else STANDARD

        fun available(debug: Boolean, inChristmasSeason: Boolean): List<AppIcon> = entries.filter {
            when (it) {
                STANDARD -> true
                CHRISTMAS -> inChristmasSeason
                DEBUG -> debug
            }
        }
    }
}

/** A ténylegesen használt indítóikon: a szezonon kívül a karácsonyi helyett az alapértelmezett. */
fun Prefs.effectiveAppIcon(debug: Boolean, inChristmasSeason: Boolean = ChristmasSeason.isActive()): AppIcon =
    appIcon?.takeIf { it in AppIcon.available(debug, inChristmasSeason) } ?: AppIcon.default(debug)

/** A ténylegesen használt színvilág: a karácsonyi téma a szezonon kívül a korábbira vált. */
fun Prefs.effectiveColorTheme(inChristmasSeason: Boolean = ChristmasSeason.isActive()): ColorTheme =
    if (colorTheme == ColorTheme.CHRISTMAS && !inChristmasSeason) {
        colorThemeBeforeChristmas ?: ColorTheme.SZFVBUSZ
    } else {
        colorTheme
    }

class UserPrefs(private val context: Context) {
    private val favStopsKey = stringSetPreferencesKey("favorite_stops")
    private val favLinesKey = stringSetPreferencesKey("favorite_lines")
    private val favDirectionsKey = stringSetPreferencesKey("favorite_directions")
    private val intercityKey = booleanPreferencesKey("show_intercity")
    private val themeKey = stringPreferencesKey("theme_mode")
    private val colorThemeKey = stringPreferencesKey("color_theme")
    private val colorThemeBeforeChristmasKey = stringPreferencesKey("color_theme_before_christmas")
    private val notifyKey = booleanPreferencesKey("notify_alerts")
    private val devModeKey = booleanPreferencesKey("dev_mode")
    private val seenAlertsKey = stringSetPreferencesKey("seen_alerts")
    private val hiddenNoticesKey = stringSetPreferencesKey("hidden_notices")
    private val checkUpdatesKey = booleanPreferencesKey("check_updates")
    private val skippedVersionKey = stringPreferencesKey("skipped_version")
    private val lastUpdateCheckKey = longPreferencesKey("last_update_check")
    private val nearbyRadiusKey = intPreferencesKey("nearby_radius")
    private val appIconKey = stringPreferencesKey("app_icon")
    private val passTypeKey = stringPreferencesKey("pass_type")
    private val passAppKey = stringPreferencesKey("pass_app")
    private val tripWatchesKey = stringPreferencesKey("trip_watches")
    private val tripWatchDoneKey = stringSetPreferencesKey("trip_watch_done")
    private val usageStatsKey = booleanPreferencesKey("usage_stats")
    private val statsLastDayKey = stringPreferencesKey("stats_last_day")
    private val statsLastMonthKey = stringPreferencesKey("stats_last_month")
    private val statsSentEverKey = booleanPreferencesKey("stats_sent_ever")
    private val watchJson = Json { ignoreUnknownKeys = true }
    private val watchListSerializer = ListSerializer(TripWatch.serializer())

    /** A beállított járatfigyelések (egyéni értesítések). */
    val tripWatches: Flow<List<TripWatch>> = context.dataStore.data.map { decodeWatches(it[tripWatchesKey]) }

    private fun decodeWatches(raw: String?): List<TripWatch> =
        raw?.let { runCatching { watchJson.decodeFromString(watchListSerializer, it) }.getOrNull() }.orEmpty()

    private suspend fun editWatches(change: (List<TripWatch>) -> List<TripWatch>) {
        context.dataStore.edit { p ->
            p[tripWatchesKey] = watchJson.encodeToString(watchListSerializer, change(decodeWatches(p[tripWatchesKey])))
        }
    }

    /** Új figyelés, vagy a [TripWatch.id] szerint meglévő cseréje. */
    suspend fun saveTripWatch(watch: TripWatch) = editWatches { list ->
        if (list.any { it.id == watch.id }) list.map { if (it.id == watch.id) watch else it } else list + watch
    }

    suspend fun removeTripWatches(ids: Set<String>) {
        if (ids.isNotEmpty()) editWatches { list -> list.filter { it.id !in ids } }
    }

    suspend fun setTripWatchEnabled(id: String, enabled: Boolean) = editWatches { list ->
        list.map { if (it.id == id) it.copy(enabled = enabled) else it }
    }

    /** A lezárt és a már bejelentett indulások kulcsai, lásd [WatchOccurrence.key] és [WatchOccurrence.stageKey]. */
    suspend fun doneWatchOccurrences(): Set<String> = context.dataStore.data.first()[tripWatchDoneKey].orEmpty()

    /** Megjegyez egy indulás-kulcsot; a [keepFrom] üzemnapnál (yyyyMMdd) régebbi kulcsok közben kikerülnek. */
    suspend fun markWatchOccurrence(key: String, keepFrom: String) {
        context.dataStore.edit { p ->
            val kept = p[tripWatchDoneKey].orEmpty().filter { it.substringAfter('@') >= keepFrom }
            p[tripWatchDoneKey] = (kept + key).toSet()
        }
    }

    /** Elfelejti a lezárt és bejelentett indulásokat (fejlesztői teszthez), így újra szólhatunk róluk. */
    suspend fun clearWatchOccurrences() {
        context.dataStore.edit { it.remove(tripWatchDoneKey) }
    }

    val prefs: Flow<Prefs> = context.dataStore.data.map { p ->
        Prefs(
            favoriteStops = p[favStopsKey].orEmpty(),
            favoriteLines = p[favLinesKey].orEmpty(),
            favoriteDirections = p[favDirectionsKey].orEmpty(),
            showIntercity = p[intercityKey] ?: false,
            themeMode = ThemeMode.entries.firstOrNull { it.name == p[themeKey] } ?: ThemeMode.SYSTEM,
            colorTheme = ColorTheme.entries.firstOrNull { it.name == p[colorThemeKey] } ?: ColorTheme.SZFVBUSZ,
            colorThemeBeforeChristmas = ColorTheme.entries.firstOrNull { it.name == p[colorThemeBeforeChristmasKey] },
            notifyAlerts = p[notifyKey] ?: true,
            devMode = p[devModeKey] ?: false,
            hiddenNotices = p[hiddenNoticesKey].orEmpty(),
            checkUpdates = p[checkUpdatesKey] ?: true,
            skippedVersion = p[skippedVersionKey],
            nearbyRadiusM = p[nearbyRadiusKey]?.takeIf { it in NEARBY_RADII } ?: DEFAULT_NEARBY_RADIUS,
            appIcon = AppIcon.entries.firstOrNull { it.name == p[appIconKey] },
            passType = PassType.entries.firstOrNull { it.name == p[passTypeKey] },
            passApp = PassApp.entries.firstOrNull { it.name == p[passAppKey] },
            usageStats = p[usageStatsKey] ?: true,
        )
    }

    suspend fun setUsageStats(value: Boolean) {
        context.dataStore.edit { it[usageStatsKey] = value }
    }

    /** A statisztika állapota: be van-e kapcsolva, látta-e a felhasználó a tájékoztatót, és mikor ment jelzés. */
    suspend fun statsState(): StatsState {
        val p = context.dataStore.data.first()
        return StatsState(
            enabled = p[usageStatsKey] ?: true,
            noticeSeen = hu.szfvbus.data.model.LaunchNotice.UsageStats.id in p[hiddenNoticesKey].orEmpty(),
            lastDay = p[statsLastDayKey],
            lastMonth = p[statsLastMonthKey],
            sentEver = p[statsSentEverKey] ?: false,
        )
    }

    /** Egy sikeresen elküldött jelzés napja (yyyy-MM-dd) és hónapja (yyyy-MM). */
    suspend fun markStatsSent(day: String, month: String) {
        context.dataStore.edit {
            it[statsLastDayKey] = day
            it[statsLastMonthKey] = month
            it[statsSentEverKey] = true
        }
    }

    /**
     * Elrejti az [id] figyelmeztetést. Ha túl sok gyűlt össze, csak a még érvényesek ([current])
     * maradnak meg, így a lejárt forgalmi változások nem halmozódnak fel.
     */
    suspend fun hideNotice(id: String, current: Set<String>) {
        context.dataStore.edit { p ->
            val hidden = p[hiddenNoticesKey].orEmpty() + id
            p[hiddenNoticesKey] = if (hidden.size <= MAX_HIDDEN_NOTICES) hidden else hidden.filter { it in current || it == id }.toSet()
        }
    }

    suspend fun clearHiddenNotices() {
        context.dataStore.edit { it.remove(hiddenNoticesKey) }
    }

    /** A forgalmi változások azonosítói, amelyekről már ment értesítés; az első ellenőrzés előtt null. */
    suspend fun seenAlerts(): Set<String>? = context.dataStore.data.first()[seenAlertsKey]

    suspend fun setSeenAlerts(ids: Set<String>?) {
        context.dataStore.edit { if (ids == null) it.remove(seenAlertsKey) else it[seenAlertsKey] = ids }
    }

    suspend fun setNotifyAlerts(value: Boolean) {
        context.dataStore.edit { it[notifyKey] = value }
    }

    suspend fun setCheckUpdates(value: Boolean) {
        context.dataStore.edit { it[checkUpdatesKey] = value }
    }

    suspend fun setSkippedVersion(version: String?) {
        context.dataStore.edit { if (version == null) it.remove(skippedVersionKey) else it[skippedVersionKey] = version }
    }

    /** A legutóbbi sikeres frissítéskeresés ideje (epoch ms), vagy 0. */
    suspend fun lastUpdateCheck(): Long = context.dataStore.data.first()[lastUpdateCheckKey] ?: 0

    suspend fun setLastUpdateCheck(epochMs: Long) {
        context.dataStore.edit { it[lastUpdateCheckKey] = epochMs }
    }

    suspend fun setNearbyRadius(meters: Int) {
        context.dataStore.edit { it[nearbyRadiusKey] = meters }
    }

    suspend fun setAppIcon(icon: AppIcon?) {
        context.dataStore.edit { if (icon == null) it.remove(appIconKey) else it[appIconKey] = icon.name }
    }

    /** A bérlet adatai; a null érték törli a mentettet. Alkalmazás csak elektronikus bérlethez tartozhat. */
    suspend fun setPass(type: PassType?, app: PassApp?) {
        context.dataStore.edit { p ->
            if (type == null) p.remove(passTypeKey) else p[passTypeKey] = type.name
            val keptApp = app.takeIf { type == PassType.ELECTRONIC }
            if (keptApp == null) p.remove(passAppKey) else p[passAppKey] = keptApp.name
        }
    }

    suspend fun setDevMode(value: Boolean) {
        context.dataStore.edit { it[devModeKey] = value }
    }

    suspend fun toggleFavoriteStop(groupName: String) = toggle(favStopsKey, groupName)

    suspend fun toggleFavoriteLine(routeId: String) = toggle(favLinesKey, routeId)

    /**
     * Egy megállóirány, amelynek a peronjai [stopIds]: ha bármelyikük kedvenc, mind kikerül,
     * különben az első bekerül.
     */
    suspend fun toggleFavoriteDirection(stopIds: List<String>) {
        if (stopIds.isEmpty()) return
        context.dataStore.edit { p ->
            val current = p[favDirectionsKey].orEmpty()
            p[favDirectionsKey] = if (stopIds.any { it in current }) current - stopIds.toSet() else current + stopIds.first()
        }
    }

    suspend fun setShowIntercity(value: Boolean) {
        context.dataStore.edit { it[intercityKey] = value }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[themeKey] = mode.name }
    }

    /** A karácsonyi témára váltáskor megjegyzi az addigit, hogy a szezon végén arra álljon vissza. */
    suspend fun setColorTheme(theme: ColorTheme) {
        context.dataStore.edit { p ->
            val current = p[colorThemeKey]
            if (theme == ColorTheme.CHRISTMAS && current != null && current != ColorTheme.CHRISTMAS.name) {
                p[colorThemeBeforeChristmasKey] = current
            }
            p[colorThemeKey] = theme.name
        }
    }

    private suspend fun toggle(key: Preferences.Key<Set<String>>, value: String) {
        context.dataStore.edit { p ->
            val current = p[key].orEmpty()
            p[key] = if (value in current) current - value else current + value
        }
    }

    private companion object {
        const val MAX_HIDDEN_NOTICES = 100
    }
}
