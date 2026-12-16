package hu.szfvbus.data.model

/** Az alkalmazás indításakor teljes képernyőn, egymás után megjelenő figyelmeztetés. */
sealed interface LaunchNotice {
    val id: String

    /** Csak egyszer jelenik meg: a „Rendben” is végleg elrejti. */
    val showOnce: Boolean get() = false

    /** Székesfehérváron még nem minden busz küldi a helyzetét, így nem mind követhető élőben. */
    data object LiveCoverage : LaunchNotice {
        override val id = "live-coverage"
    }

    /** Az első indításkor: az alkalmazás nem hivatalos, nem a MÁV-csoport terméke. */
    data object Unofficial : LaunchNotice {
        override val id = "unofficial"
        override val showOnce get() = true
    }

    /**
     * Egyszer megkérdezi, van-e bérlete a felhasználónak, és ha elektronikus, melyik alkalmazásban.
     * A válasz vagy a kihagyás után többet nem jelenik meg; a menü Bérlet pontjában módosítható.
     */
    data object TravelPass : LaunchNotice {
        override val id = "travel-pass"
        override val showOnce get() = true
    }

    /** Elindult a Pay&Go: egyes buszokon bankkártyával is lehet jegyet venni; ezeket kártya ikon jelöli. */
    data object PayAndGo : LaunchNotice {
        override val id = "pay-and-go"
    }

    /**
     * Decembertől elérhető a karácsonyi téma; szezononként egyszer jelenik meg, gombbal azonnal át lehet
     * váltani rá. Az azonosítóban az év, így a következő karácsonykor újra szól.
     */
    data class Christmas(val year: Int) : LaunchNotice {
        override val id get() = "christmas-$year"
        override val showOnce get() = true
    }

    /**
     * A névtelen használati statisztikáról: mit küld az alkalmazás, és hogyan kapcsolható ki. Amíg ez meg
     * nem jelent, jelzés sem megy (lásd [hu.szfvbus.data.UsageStats]).
     */
    data object UsageStats : LaunchNotice {
        override val id = "usage-stats"
        override val showOnce get() = true
    }

    /**
     * Idegen nyelvű telefonon egyszer, mindkét nyelven: az alkalmazás angolul is használható. A sor elején jön,
     * hogy átváltás után a többi figyelmeztetés már angolul jelenjen meg.
     */
    data object Language : LaunchNotice {
        override val id = "language-en"
        override val showOnce get() = true
    }

    data class TrafficChange(val alert: Alert) : LaunchNotice {
        override val id get() = alert.id
    }
}

/**
 * A még megjelenítendő figyelmeztetések sorban: legelöl az angol nyelv felajánlása, ha a telefon nem magyar
 * nyelvű ([offerEnglish]), utána mindig az élő követésről szóló, utána (az első
 * indításkor) a nem hivatalos alkalmazásról szóló és a bérletre vonatkozó kérdés, majd a Pay&Go-ról szóló,
 * a karácsonyi időszakban a karácsonyi témáról szóló ([christmas]), a névtelen statisztikáról szóló, végül a
 * forgalmi változások. Kimarad,
 * amit a felhasználó elrejtett ([hidden]), vagy ebben a menetben már bezárt ([closed]).
 */
fun noticeQueue(
    alerts: List<Alert>,
    hidden: Set<String>,
    closed: Set<String>,
    christmas: LaunchNotice.Christmas? = null,
    offerEnglish: Boolean = false,
): List<LaunchNotice> =
    (listOfNotNull(LaunchNotice.Language.takeIf { offerEnglish }, LaunchNotice.LiveCoverage, LaunchNotice.Unofficial, LaunchNotice.TravelPass, LaunchNotice.PayAndGo, christmas, LaunchNotice.UsageStats) +
        alerts.map(LaunchNotice::TrafficChange))
        .distinctBy { it.id }
        .filter { it.id !in hidden && it.id !in closed }
