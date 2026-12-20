package hu.szfvbus.ui.changelog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hu.szfvbus.BuildConfig
import hu.szfvbus.ui.theme.LocalTransitColors
import hu.szfvbus.util.tr

enum class ChangeKind(private val hu: String, private val en: String) {
    NEW("Új", "New"),
    IMPROVED("Fejlesztés", "Improved"),
    FIXED("Javítás", "Fixed"),
    ;

    val label: String get() = tr(hu, en)
}

/** Egy változás magyarul ([hu]) és angolul ([en]). */
data class Change(val kind: ChangeKind, private val hu: String, private val en: String) {
    val text: String get() = tr(hu, en)
}

/** Egy verzió; a [title] a kiadás neve, ha van (például az adventi frissítéseknél). */
data class Release(val version: String, val changes: List<Change>, private val titles: Pair<String, String>? = null) {
    val title: String? get() = titles?.let { tr(it.first, it.second) }
}

/** Az adventi frissítések címe mindkét nyelven. */
private fun advent(n: Int) = "Adventi frissítés #$n 🕯️" to "Advent update #$n 🕯️"

private fun new(hu: String, en: String) = Change(ChangeKind.NEW, hu, en)
private fun improved(hu: String, en: String) = Change(ChangeKind.IMPROVED, hu, en)
private fun fixed(hu: String, en: String) = Change(ChangeKind.FIXED, hu, en)

/** Az eddigi összes verzió, a legújabb elöl. Az első mindig az éppen készülő verzió. */
val RELEASES = listOf(
    Release(
        "0.6.4",
        titles = advent(4),
        changes = listOf(
            new(
                "Gyorsmenü: nyomd hosszan az alkalmazás ikonját, és egyből a Közelben, a Kedvencek vagy a Tervező " +
                    "fület nyithatod meg.",
                "Shortcuts: long-press the app icon to open the Nearby, Favourites or Planner tab directly.",
            ),
            new(
                "Angol nyelv (BÉTA): az alkalmazás angolul is használható. A menü Nyelv · Language pontjában " +
                    "válthatsz; idegen nyelvű telefonon az első indításkor fel is ajánljuk.",
                "English language (BETA): the app can now be used in English. Switch in the menu under " +
                    "Nyelv · Language; on phones set to another language, we also offer it on first launch.",
            ),
            new(
                "Ünnepi menetrend: a téli szünetben, szenteste, karácsonykor, szilveszterkor és újévkor (és az " +
                    "ünnepek előtti napon) egy sáv a térkép tetején figyelmeztet, hogy a buszok a szokásostól " +
                    "eltérően járnak, és mikor indul az utolsó busz. Koppintásra megnyílik a város hivatalos " +
                    "közleménye. Az indulási idők már az ünnepi menetrendet mutatják.",
                "Holiday timetable: during the winter break, on Christmas Eve, Christmas, New Year's Eve and New " +
                    "Year's Day (and the day before each holiday) a bar at the top of the map warns that buses run " +
                    "differently from usual, and when the last bus leaves. Tap it to open the city's official " +
                    "notice. The departure times already follow the " +
                    "holiday timetable.",
            ),
            new(
                "Névtelen használati statisztika: az alkalmazás naponta legfeljebb egyszer jelzi a verziószámát, " +
                    "hogy lássuk, nagyjából hányan használják. Azonosító és helyadat nélkül; a menü Névtelen " +
                    "statisztika pontjában kikapcsolható.",
                "Anonymous usage statistics: once a day at most, the app reports its version number, so we can " +
                    "see roughly how many people use it. No identifier or location; it can be turned off in the menu " +
                    "under Anonymous statistics.",
            ),
        ),
    ),
    Release(
        "0.6.3",
        titles = advent(3),
        changes = listOf(
            new(
                "Bérlet (BÉTA): ha elektronikus bérleted van a Mobiljegy vagy a Simple alkalmazásban, a térkép bal alsó " +
                    "sarkában lévő jegy gombbal egy koppintással megnyithatod, utazás közben pedig a Bérletem " +
                    "gombbal. Az első indításkor rákérdezünk, később a menü Bérlet pontjában módosíthatod.",
                "Travel pass (BETA): if you have an electronic pass in the Mobiljegy or Simple app, you can open " +
                    "it with one tap using the ticket button in the bottom left corner of the map, and with the My " +
                    "pass button during a ride. We ask on first launch; you can change it later in the menu under " +
                    "Travel pass.",
            ),
            new(
                "Egyéni értesítések (BÉTA): járatfigyelés. Válassz ki egy buszt (a menüben, vagy egy járat paneljén " +
                    "a harang gombbal), és szólunk, amikor elindul, utána pedig az értesítés mutatja, hány megálló és " +
                    "mennyi idő van még hátra a megállódig. Lehet egyszeri vagy rendszeres.",
                "Custom notifications (BETA): trip watch. Choose a bus (in the menu, or with the bell button on a " +
                    " trip panel) and we let you know when it departs; after that, the notification shows how many " +
                    "stops and how much time are left until your stop. It can be one-off or regular.",
            ),
            improved(
                "Felszállok: a leszállás előtt akkor is rezeg a telefon, ha közben másik alkalmazást használsz, " +
                    "vagy lezártad a képernyőt. Utazás közben egy értesítés mutatja a következő megállót, " +
                    "a Leszállok gombbal onnan is befejezheted az utazást.",
                "Board: the phone vibrates before your stop even if you are using another app or have locked the " +
                    "screen. During a ride a notification shows the next stop, and you can end the ride from there " +
                    "with the Get off button.",
            ),
        ),
    ),
    Release(
        "0.6.2",
        titles = advent(2),
        changes = listOf(
            new(
                "Karácsonyi alkalmazásikon: mikulássapkás busz fenyőzöldben. A Téma menüben választható a sima " +
                    "ikon helyett december 1. és 28. között, utána magától visszaáll a sima ikon.",
                "Christmas app icon: a bus in a Santa hat, in pine green. You can choose it instead of the " +
                    "standard icon in the Theme menu between 1 and 28 December; after that, the standard icon returns " +
                    " by itself.",
            ),
            new(
                "Kedvenc megállók widget (BÉTA): a kezdőképernyőn is látod a kedvenc megállóid következő " +
                    "indulásait. Egy megállóra koppintva megnyílik az alkalmazásban. A Kedvencek fülről egy " +
                    "gombbal ki is teheted.",
                "Favourite stops widget (BETA): see the next departures from your favourite stops on the home " +
                    "screen. Tap a stop to open it in the app. You can add it with a button on the Favourites tab.",
            ),
            improved(
                "Ha kiválasztasz egy járatot, a térképen csak az ő busza látszik, így könnyebb követni.",
                "When you select a trip, only its bus is shown on the map, so it is easier to follow.",
            ),
            fixed(
                "Felszállok: amíg a buszra vársz, a követett busz a képernyő szabadon látható részének közepén " +
                    "marad, nem csúszik a felső kártya alá.",
                "Board: while you wait for the bus, the followed bus stays in the middle of the visible part of " +
                    "the screen instead of sliding under the top card.",
            ),
            fixed(
                "Érthetőbb hibaüzenetek: az angol rendszerüzenetek helyett magyarul látszik, mi a baj, " +
                    "például ha nincs internetkapcsolat, vagy a MÁV szervere nem válaszol.",
                "Clearer error messages: instead of English system messages, the app explains in Hungarian what " +
                    "went wrong, for example when there is no internet connection or the MÁV server does not respond.",
            ),
        ),
    ),
    Release(
        "0.6.1",
        titles = advent(1),
        changes = listOf(
            new(
                "Karácsonyi téma december 1. és 28. között: fenyőzöld és piros színek világos és sötét módban, " +
                    "ünneplőbe öltözött keresősáv, és egy kis hóesés, amikor megnyitod az alkalmazást. " +
                    "December 1-jén az alkalmazás szól róla, és egy gombbal rögtön át is válthatsz rá. " +
                    "December 28. után magától visszaáll a korábbi színvilág.",
                "Christmas theme between 1 and 28 December: pine green and red colours in light and dark mode, a " +
                    "festive search bar, and a little snowfall when you open the app. On 1 December the app tells you " +
                    " about it, and you can switch to it right away with one button. After 28 December the previous " +
                    "colour scheme returns by itself.",
            ),
            improved(
                "Útvonaltervezés: a kiválasztott útvonalnál a térképen csak azok a buszok látszanak, amelyekkel " +
                    "utazni fogsz, így jobban látszik az útvonal és a megállók.",
                "Route planning: for the selected route, the map shows only the buses you will travel on, so the " +
                    "route and the stops are easier to see.",
            ),
        ),
    ),
    Release(
        "0.6.0",
        listOf(
            new(
                "Színvilág választó a Téma menüben: az alapértelmezett kék mellett BudapestGO színekkel is " +
                    "használható az alkalmazás, világos és sötét módban is.",
                "Colour scheme picker in the Theme menu: besides the default blue, the app can also be used with " +
                    "BudapestGO colours, in light and dark mode.",
            ),
            new(
                "Pay&GO: bankkártya ikon jelöli azokat a buszokat, amelyeken bankkártyával, telefonnal vagy " +
                    "okosórával is vehetsz jegyet (a járat adatainál, utazás közben és az indulási listákban). " +
                    "Az indításkor megjelenő tájékoztató elmondja a részleteket. A jelölés még néhol pontatlan lehet.",
                "Pay&GO: a bank card icon marks the buses where you can also buy a ticket with a bank card, phone " +
                    " or smartwatch (in the trip details, during a ride and in the departure lists). The notice shown " +
                    " at launch explains the details. The marking may still be inaccurate in places.",
            ),
            new(
                "Navigáció felszállás után (BÉTA): amíg a buszra vársz, a térkép a buszt követi, felszállás után " +
                    "pedig a saját helyzetedet, navigációs nézetben, a busz útvonalára igazítva. Még kísérleti, " +
                    "ezért BÉTA jelvény jelzi.",
                "Navigation after boarding (BETA): while you wait for the bus the map follows the bus, and after " +
                    "boarding it follows your own position in a navigation view aligned with the bus route. It is " +
                    "still experimental, hence the BETA badge.",
            ),
            improved(
                "Megújult utazási nézet: alul navigációs sáv az érkezési idővel, a hátralévő idővel és " +
                    "megállószámmal, a követés és a „Leszállok” gombbal. Felhúzva a járat adatai és a hátralévő " +
                    "megállók látszanak.",
                "Redesigned ride view: a navigation bar at the bottom with the arrival time, the time and stops " +
                    "left, and the follow and Get off buttons. Pull it up to see the trip details and the remaining " +
                    "stops.",
            ),
            new(
                "Figyelmeztetés a gyanúsan korai élő adatnál: ha egy busz 15 percnél többel a menetrend előtt " +
                    "jár, valószínűleg még el sem indult, ezért a menetrend szerinti idő a fő.",
                "A warning for suspiciously early live data: if a bus is more than 15 minutes ahead of schedule, " +
                    "it has probably not even started, so the scheduled time is what counts.",
            ),
            fixed(
                "A buszok élő követés közben nem ugranak vissza: a szerver néha régebbi helyzeteket küld, " +
                    "ezeket most kihagyja.",
                "Buses no longer jump back during live tracking: the server sometimes sends older positions, " +
                    "which are now skipped.",
            ),
        ),
    ),
    Release(
        "0.5.2",
        listOf(
            new(
                "Közelben fül: választható keresési távolság (300 m, 500 m, 700 m, 1 km vagy 1,5 km). " +
                    "A választás megmarad.",
                "Nearby tab: choose the search distance (300 m, 500 m, 700 m, 1 km or 1.5 km). Your choice is " +
                    "kept.",
            ),
            new(
                "Kedvenc irány: egy megállónak csak az egyik iránya is a kedvencek közé tehető, az iránya melletti " +
                    "☆ gombbal a megálló paneljén vagy a Közelben fülön. A Kedvencekben saját kártyán látszik.",
                "Favourite direction: you can add just one direction of a stop to your favourites with the ☆ " +
                    "button next to it, on the stop panel or the Nearby tab. It gets its own card in Favourites.",
            ),
            new(
                "Fejlesztői mód: utazásteszt, amellyel a felszállás a megállóban várakozástól a leszállásig " +
                    "kipróbálható, szimulált busszal, helyzettel és gyorsított idővel.",
                "Developer mode: a ride test that lets you try boarding from waiting at the stop to getting off, " +
                    "with a simulated bus, position and accelerated time.",
            ),
        ),
    ),
    Release(
        "0.5.1",
        listOf(
            new(
                "Értesítés új verzióról: induláskor, naponta legfeljebb egyszer megnézi a GitHubon, van-e újabb " +
                    "kiadás. A menüben kikapcsolható.",
                "Update notification: at launch, at most once a day, the app checks GitHub for a newer release. " +
                    "It can be turned off in the menu.",
            ),
            new(
                "Hibajelentés gomb hozzáadása a fejlesztői beállításokhoz.",
                "Added a bug report button to the developer settings.",
            ),
            improved(
                "Éjszakai üzenet hozzáadása a busz számlálóhoz.",
                "Added a night-time message to the bus counter.",
            ),
            improved(
                "Alkalmazás egyes szövegeinek finomítása.",
                "Polished some of the app's texts.",
            ),
        ),
    ),
    Release(
        "0.5.0",
        listOf(
            new(
                "Teljes képernyős figyelmeztetések indításkor: elsőként mindig az élő követésről szóló, " +
                    "utána a forgalmi változások. A „Rendben” csak most zárja be, a „Ne mutasd újra” végleg.",
                "Full-screen notices at launch: always the one about live tracking first, then the service " +
                    "changes. OK closes it for now only, Don't show again closes it for good.",
            ),
            new(
                "Tájékoztatás arról, hogy Székesfehérváron most kezdődött a buszok fedélzeti egységeinek (OBU) " +
                    "beszerzése, így még nem minden busz követhető élőben.",
                "Information that Székesfehérvár has just started procuring on-board units (OBU) for its buses, " +
                    "so not every bus can be tracked live yet.",
            ),
            improved(
                "Pontosabb szövegek: a vonalnál, a térkép összesítőjében és a járatnál azt írja, hány busz " +
                    "látszik élőben, és nem azt, hogy „nem közlekedik jármű”, hiszen a nem látható buszok is " +
                    "közlekedhetnek.",
                "More accurate texts: for lines, in the map summary and for trips, the app says how many buses " +
                    "are visible live instead of “no vehicle running”, since buses that are not visible may still be " +
                    "running.",
            ),
            new(
                "Fejlesztői mód: az indítási figyelmeztetések újrajátszása.",
                "Developer mode: replay the launch notices.",
            ),
        ),
    ),
    Release(
        "0.4.0",
        listOf(
            new(
                "Kocsiállás-számok a több azonos nevű megállós csomópontokban (Vasútállomás, " +
                    "Autóbusz-állomás, Jancsár utca): az irányoknál, az indulásoknál, a térképen, a járat és " +
                    "az utazás megállólistájában, valamint a tervezőben.",
                "Bay numbers at hubs with several stops of the same name (Railway station, Bus station, Jancsár " +
                    "utca): in the directions, departures, on the map, in the trip and ride stop lists, and in the " +
                    "planner.",
            ),
            new(
                "Változásnapló a menüben és a Névjegyben.",
                "Changelog in the menu and under About.",
            ),
            improved(
                "Megállóra koppintva az az irány kerül felülre, amelyikre koppintottál: a térképen, a járat " +
                    "megállólistájában, a Közelben és a Kedvencek fülön pedig az irány fejlécére koppintva. " +
                    "Ha arra éppen nem indul busz, azt is jelzi.",
                "Tapping a stop puts the direction you tapped on top: on the map, in the trip stop list, and on " +
                    "the Nearby and Favourites tabs by tapping the direction header. If no bus departs that way right " +
                    " now, the app says so.",
            ),
            improved(
                "Adatvédelem: a Közelben fül nem küldi el a helyzetedet. A közeli megállókat a telefon keresi " +
                    "meg a tárolt megállólistából, a szerver csak a megállók azonosítóit kapja.",
                "Privacy: the Nearby tab does not send your location. The phone finds the nearby stops in the " +
                    "stored stop list; the server receives only the stop identifiers.",
            ),
            improved(
                "Kevesebb adatforgalom: a forgalmi hírek csak akkor frissülnek, ha az alkalmazás látszik " +
                    "(a háttérben a 30 perces ellenőrzés marad), és a hírek szövege a telefonon tárolódik, " +
                    "így általában csak a hírlistát kell letölteni.",
                "Less data usage: service news is refreshed only while the app is visible (the 30-minute " +
                    "background check stays), and the news text is stored on the phone, so usually only the news list " +
                    " needs downloading.",
            ),
        ),
    ),
    Release(
        "0.3.0",
        listOf(
            new(
                "Forgalmi változások a MÁVINFORM-ról: terelések, megállóáthelyezések és más változások a " +
                    "helyi járatoknál.",
                "Service changes from MÁVINFORM: diversions, relocated stops and other changes on local lines.",
            ),
            new(
                "Értesítés új forgalmi változásról (30 percenként és induláskor ellenőrizve, első " +
                    "alkalommal egy összesítő). A menüben kikapcsolható.",
                "Notification about new service changes (checked every 30 minutes and at launch, with a summary " +
                    "the first time). It can be turned off in the menu.",
            ),
            new(
                "Sárga banner az érintett vonal, járat és utazás paneljén; a Járatok fülön összesítő és " +
                    "„Forgalmi változás” címke. A megállók és az útvonal ilyenkor is a menetrend szerintiek maradnak.",
                "A yellow banner on the panel of the affected line, trip and ride; a summary and a “Service " +
                    "change” label on the Lines tab. The stops and the route still follow the timetable in such " +
                    "cases.",
            ),
            new(
                "Rejtett fejlesztői mód (a Névjegyben hétszer a verziószámra koppintva): időeltolás és " +
                    "gyorsítás, szimulált buszok, késés-szimuláció, teszt forgalmi változás és értesítések.",
                "Hidden developer mode (tap the version number seven times under About): time shift and " +
                    "acceleration, simulated buses, delay simulation, a test service change and notifications.",
            ),
            fixed(
                "Felszállás után a térkép akkor is ráközelít a buszra, ha az csak később jelenik meg.",
                "After boarding, the map zooms to the bus even if it appears only later.",
            ),
        ),
    ),
    Release(
        "0.2.0",
        listOf(
            new(
                "Felszállok: a 20 percen belül induló járatoknál navigációs nézet a következő megállóval, " +
                    "a hátralévő idővel és a késéssel. Rezgés a leszállás előtt; a „Leszállok” gomb zárja be.",
                "Board: for trips departing within 20 minutes, a navigation view with the next stop, the time " +
                    "left and the delay. Vibration before your stop; the Get off button closes it.",
            ),
            new(
                "Tervező: „Legkevesebb séta” mód, ez lett az alapértelmezett.",
                "Planner: “Least walking” mode, now the default.",
            ),
            new(
                "Téma: rendszer szerint, világos vagy sötét.",
                "Theme: follow system, light or dark.",
            ),
            improved(
                "A megállók indulásai irányok szerint szétválasztva, a térképen is jelölve.",
                "Departures of a stop split by direction, also marked on the map.",
            ),
            improved(
                "Megújult „ÉLŐ” jelvény a Járatok fülön.",
                "Redesigned “LIVE” badge on the Lines tab.",
            ),
            improved(
                "Verziószám és készítő a Névjegyben.",
                "Version number and author under About.",
            ),
        ),
    ),
    Release(
        "0.1.0",
        listOf(
            new(
                "Élő térkép az összes közlekedő helyi busszal, 5 másodpercenként frissítve.",
                "Live map with all running local buses, refreshed every 5 seconds.",
            ),
            new(
                "Busz kiválasztása: rendszám, késés, sebesség, akadálymentesség, a járat megállói valós " +
                    "idejű időkkel, követés mód.",
                "Select a bus: plate number, delay, speed, accessibility, the trip's stops with real-time times, " +
                    "follow mode.",
            ),
            new(
                "Megállók indulásai valós idejű időkkel, menetrend dátumválasztóval, kedvencek.",
                "Stop departures with real-time times, a timetable date picker and favourites.",
            ),
            new(
                "Vonalak irányokkal, megállólistával és útvonallal; Járatok fül a közlekedő buszok számával.",
                "Lines with directions, stop lists and routes; a Lines tab with the number of running buses.",
            ),
            new(
                "Közelben fül a környező megállók indulásaival.",
                "Nearby tab with departures from the surrounding stops.",
            ),
            new(
                "Útvonaltervező saját helyzetből, megállóból vagy címről, indulási vagy érkezési időre; " +
                    "a térképen hosszan nyomva is.",
                "Route planner from your location, a stop or an address, for a departure or arrival time; also by " +
                    " long-pressing the map.",
            ),
            new(
                "Keresés megállóra, vonalra és címre; forgalmi hírek; helyközi buszok be- és kikapcsolása.",
                "Search for stops, lines and addresses; service news; intercity buses on and off.",
            ),
        ),
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Változásnapló", "Changelog")) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Vissza", "Back")) }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(RELEASES, key = { it.version }) { release ->
                ReleaseCard(release, current = release.version == BuildConfig.VERSION_NAME)
            }
        }
    }
}

@Composable
private fun ReleaseCard(release: Release, current: Boolean) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "v${release.version}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    release.title?.let {
                        Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (current) {
                    Tag(tr("Jelenlegi verzió", "Current version"), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                }
            }
            release.changes.forEach { change ->
                Row(verticalAlignment = Alignment.Top) {
                    val (background, foreground) = kindColors(change.kind)
                    Tag(change.kind.label, background, foreground, Modifier.widthIn(min = 84.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(change.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun kindColors(kind: ChangeKind): Pair<Color, Color> = when (kind) {
    // Zöld, mint az élő adatok, így az újdonságok elválnak a kék fejlesztésektől.
    ChangeKind.NEW -> LocalTransitColors.current.realtime.copy(alpha = 0.16f) to LocalTransitColors.current.realtime
    ChangeKind.IMPROVED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    ChangeKind.FIXED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
}

@Composable
private fun Tag(text: String, background: Color, foreground: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = foreground,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}
