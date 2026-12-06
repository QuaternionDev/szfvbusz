package hu.szfvbus.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import hu.szfvbus.BuildConfig
import hu.szfvbus.SzfvBusApp
import hu.szfvbus.data.AppIcon
import hu.szfvbus.data.ChristmasSeason
import hu.szfvbus.data.UserPrefs
import hu.szfvbus.data.effectiveAppIcon
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Az indítóikon váltása: minden ikonhoz egy activity-alias tartozik a manifestben, és mindig pontosan egy
 * engedélyezett. A váltás csak akkor történik, amikor az alkalmazás a háttérbe kerül, mert az éppen használt
 * alias letiltása egyes telefonokon bezárná az alkalmazást.
 */
object LauncherIcons {
    /** Az alapikon aliasa a korábbi indító tevékenység nevén, hogy a kezdőképernyős ikonok megmaradjanak. */
    private const val MAIN_ALIAS = "hu.szfvbus.MainActivity"
    private const val CHRISTMAS_ALIAS = "hu.szfvbus.ChristmasLauncher"
    /** Csak a debug buildben létezik: ott az alapikon a debug ikon, a kiadott ikon külön alias. */
    private const val STANDARD_ALIAS = "hu.szfvbus.StandardLauncher"

    private fun aliasOf(icon: AppIcon, debug: Boolean): String = when (icon) {
        AppIcon.CHRISTMAS -> CHRISTMAS_ALIAS
        AppIcon.STANDARD -> if (debug) STANDARD_ALIAS else MAIN_ALIAS
        AppIcon.DEBUG -> MAIN_ALIAS
    }

    private fun component(context: Context, alias: String) = ComponentName(context.packageName, alias)

    /** Az ikonhoz tartozó kép a választóhoz, akkor is, ha az aliasa éppen le van tiltva. */
    fun drawable(context: Context, icon: AppIcon): Drawable? = runCatching {
        val pm = context.packageManager
        pm.getActivityInfo(component(context, aliasOf(icon, BuildConfig.DEBUG)), PackageManager.MATCH_DISABLED_COMPONENTS)
            .loadIcon(pm)
    }.getOrNull()

    /** Az éppen látható indítóikon. */
    fun current(context: Context): AppIcon {
        val debug = BuildConfig.DEBUG
        val pm = context.packageManager
        return AppIcon.available(debug, inChristmasSeason = true).firstOrNull { icon ->
            val alias = aliasOf(icon, debug)
            if (alias == MAIN_ALIAS) return@firstOrNull false
            pm.getComponentEnabledSetting(component(context, alias)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: AppIcon.default(debug)
    }

    /**
     * Az indítóikont a beállításhoz igazítja. A szezon végén a karácsonyi ikon véglegesen az alapértelmezettre
     * vált (mint a karácsonyi téma), hogy jövő decemberben ne kapcsoljon vissza magától.
     */
    suspend fun sync(context: Context, prefs: UserPrefs) {
        val debug = BuildConfig.DEBUG
        val inSeason = ChristmasSeason.isActive()
        val p = prefs.prefs.first()
        if (p.appIcon == AppIcon.CHRISTMAS && !inSeason) prefs.setAppIcon(null)
        val icon = p.effectiveAppIcon(debug, inSeason)
        apply(context, icon, debug)
        if (icon == AppIcon.CHRISTMAS) ChristmasIconWorker.scheduleSeasonEnd(context)
    }

    private fun apply(context: Context, icon: AppIcon, debug: Boolean) {
        val pm = context.packageManager
        val wanted = aliasOf(icon, debug)
        // Előbb az új ikon kapcsol be, csak utána a régi ki, így egy pillanatra sem tűnik el az alkalmazás.
        val aliases = AppIcon.available(debug, inChristmasSeason = true).map { aliasOf(it, debug) }.distinct()
            .sortedByDescending { it == wanted }
        for (alias in aliases) {
            // A .MainActivity a manifest szerint engedélyezett, a többi tiltott; az alapállapot a manifesté.
            val enabledByDefault = alias == MAIN_ALIAS
            val state = when {
                alias == wanted && enabledByDefault -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                alias == wanted -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                enabledByDefault -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                else -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
            val c = component(context, alias)
            if (pm.getComponentEnabledSetting(c) != state) {
                pm.setComponentEnabledSetting(c, state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}

/** A szezon végén akkor is visszaállítja a karácsonyi ikont, ha az alkalmazást addig nem nyitják meg. */
class ChristmasIconWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        LauncherIcons.sync(applicationContext, (applicationContext as SzfvBusApp).container.prefs)
        return Result.success()
    }

    companion object {
        private const val NAME = "christmas-icon-season-end"

        /** A szezon utolsó napja utáni éjfélre (valós idő szerint). */
        fun scheduleSeasonEnd(context: Context) {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val end = LocalDate.of(today.year, 12, ChristmasSeason.LAST_DAY).plusDays(1)
            val delayMs = end.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000 - System.currentTimeMillis()
            if (delayMs <= 0) return
            val request = OneTimeWorkRequestBuilder<ChristmasIconWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
