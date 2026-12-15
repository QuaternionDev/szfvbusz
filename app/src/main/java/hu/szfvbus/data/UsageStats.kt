package hu.szfvbus.data

import android.content.Context
import android.util.Log
import hu.szfvbus.BuildConfig
import hu.szfvbus.util.TimeUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import java.time.ZoneId

/** A statisztika mentett állapota (lásd [UserPrefs.statsState]). */
data class StatsState(
    val enabled: Boolean,
    /** A felhasználó látta-e a statisztikáról szóló tájékoztatót; addig nem megy jelzés. */
    val noticeSeen: Boolean,
    /** A legutóbbi elküldött jelzés napja (yyyy-MM-dd). */
    val lastDay: String?,
    /** A legutóbbi elküldött jelzés hónapja (yyyy-MM). */
    val lastMonth: String?,
    val sentEver: Boolean,
)

/**
 * Egy jelzés teljes tartalma; ennél több nem megy el. Nincs benne azonosító, helyadat vagy bármi a
 * használatról: csak a platform, a verzió, és hogy ez a hónap első, illetve egy új telepítés első jelzése-e.
 * A [channel] a debug buildek jelzéseit választja külön, hogy a tesztelés ne torzítsa a számokat.
 */
@Serializable
data class StatsPing(
    @SerialName("platform") val platform: String,
    @SerialName("version") val version: String,
    @SerialName("channel") val channel: String,
    @SerialName("firstOfMonth") val firstOfMonth: Boolean,
    @SerialName("newInstall") val newInstall: Boolean,
)

/**
 * Névtelen használati statisztika: az alkalmazás naponta legfeljebb egyszer jelez a saját számlálónknak
 * (stats/ mappa, Cloudflare Worker), amely csak napi összesítéseket tárol, IP-címet nem. Ebből látszik,
 * nagyjából hányan használják naponta és havonta, melyik verziót, és hány az új telepítés. A menüben
 * kikapcsolható, és a tájékoztató megjelenése előtt nem küld semmit.
 */
class UsageStats(private val context: Context, private val http: OkHttpClient, private val prefs: UserPrefs) {
    private val json = Json { encodeDefaults = true }
    private val mutex = Mutex()

    /** Elküldi a mai jelzést, ha még nem ment el, és a felhasználó nem kapcsolta ki. Hiba esetén legközelebb újra próbálja. */
    suspend fun sendIfDue() {
        if (ENDPOINT.isEmpty()) return
        // Egyszerre csak egy küldés fusson, különben két gyors előtérbe lépés két jelzést küldhetne.
        mutex.withLock {
            val today = LocalDate.now(ZONE)
            val ping = pingFor(prefs.statsState(), today, BuildConfig.VERSION_NAME, BuildConfig.DEBUG, installedRecently(today))
                ?: return
            val sent = withContext(Dispatchers.IO) {
                runCatching {
                    val request = Request.Builder()
                        .url(ENDPOINT)
                        .post(json.encodeToString(StatsPing.serializer(), ping).toRequestBody(JSON_TYPE))
                        .build()
                    http.newCall(request).execute().use { it.isSuccessful }
                }.onFailure { Log.d(TAG, "A statisztika küldése nem sikerült", it) }.getOrDefault(false)
            }
            if (sent) prefs.markStatsSent(today.toString(), month(today))
        }
    }

    /** Az első telepítés a tegnapi vagy a mai napon volt-e (frissítéskor a régi dátum marad). */
    private fun installedRecently(today: LocalDate): Boolean = runCatching {
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        !java.time.Instant.ofEpochMilli(installed).atZone(ZONE).toLocalDate().isBefore(today.minusDays(1))
    }.getOrDefault(false)

    companion object {
        private const val TAG = "UsageStats"

        /**
         * A számláló címe. Üresen nem megy jelzés; a Cloudflare Worker telepítése után kerül ide a címe
         * (lásd stats/README.md).
         */
        const val ENDPOINT = ""

        // A napváltás a felhasználó idejében, a fejlesztői órától függetlenül.
        private val ZONE: ZoneId = TimeUtil.ZONE
        private val JSON_TYPE = "application/json".toMediaType()

        private fun month(day: LocalDate) = day.toString().substring(0, 7)

        /** A [today] napra küldendő jelzés, vagy null, ha nem kell (vagy nem szabad) küldeni. */
        fun pingFor(state: StatsState, today: LocalDate, version: String, debug: Boolean, installedRecently: Boolean): StatsPing? {
            if (!state.enabled || !state.noticeSeen || state.lastDay == today.toString()) return null
            return StatsPing(
                platform = "android",
                version = version,
                channel = if (debug) "debug" else "release",
                firstOfMonth = state.lastMonth != month(today),
                newInstall = !state.sentEver && installedRecently,
            )
        }
    }
}
