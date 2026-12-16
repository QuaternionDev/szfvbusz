package hu.szfvbus.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Az alkalmazás nyelvei; az alapértelmezett a magyar, a telefon nyelvétől függetlenül. */
enum class AppLanguage(val tag: String, val label: String) {
    HU("hu", "Magyar"),
    EN("en", "English (BETA)"),
    ;

    val locale: Locale get() = Locale.forLanguageTag(tag)

    companion object {
        fun of(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: HU
    }
}

/**
 * Az alkalmazás nyelve. A szövegek a kódban, a [tr] hívásokban vannak, magyarul és angolul egymás mellett, így
 * a felület bármely rétege (képernyők, értesítések, widget, hibaüzenetek) fordítható környezet (Context) nélkül.
 *
 * A nyelv Compose-állapot: a nyelvváltás után minden [tr] hívást tartalmazó képernyőrész újrarajzolódik.
 * Android 13-tól a rendszer alkalmazásonkénti nyelvbeállításával (LocaleManager) egyezik, korábban saját
 * beállításban tárolódik.
 */
object Lang {
    private const val PREFS = "language"
    private const val KEY = "app_language"

    var current: AppLanguage by mutableStateOf(AppLanguage.HU)
        private set

    val english: Boolean get() = current == AppLanguage.EN

    /** Csak a tesztekhez: a nyelv átállítása mentés és képernyő nélkül. */
    internal fun setForTest(language: AppLanguage) {
        current = language
    }

    /** Az alkalmazás indulásakor, minden más előtt. */
    fun init(context: Context) {
        current = read(context)
    }

    private fun read(context: Context): AppLanguage =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            if (locales.isEmpty) AppLanguage.HU else AppLanguage.of(locales[0].language)
        } else {
            AppLanguage.of(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
        }

    /** Átvált a [language] nyelvre, és újraindítja a képernyőt, hogy az erőforrásokból jövő szövegek is váltsanak. */
    fun set(context: Context, language: AppLanguage) {
        if (language == current) return
        current = language
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                LocaleList.forLanguageTags(language.tag)
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language.tag).apply()
        }
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()?.recreate()
    }

    /** A képernyő nyelvi beállítása (az Activity attachBaseContext-jében), hogy a rendszer elemei is egyezzenek. */
    fun overrideConfiguration(): Configuration = Configuration().apply { setLocale(current.locale) }

    /** Igaz, ha a telefon elsődleges nyelve nem magyar; ekkor egyszer felajánljuk az angolt. */
    fun systemIsForeign(): Boolean = Resources.getSystem().configuration.locales[0]?.language != "hu"
}

/** A szöveg a jelenlegi nyelven: [hu] magyarul, [en] angolul. */
fun tr(hu: String, en: String): String = if (Lang.english) en else hu

/** Angol egyes/többes szám: a magyarban a számnév után egyes szám áll, az angolban nem. */
fun enPlural(count: Number, one: String, other: String): String = if (count.toDouble() == 1.0) one else other
