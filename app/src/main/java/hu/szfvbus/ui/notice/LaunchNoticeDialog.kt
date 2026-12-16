package hu.szfvbus.ui.notice

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hu.szfvbus.data.ChristmasSeason
import hu.szfvbus.data.model.LaunchNotice
import hu.szfvbus.ui.theme.christmasRed
import hu.szfvbus.ui.common.alertAccent
import hu.szfvbus.ui.common.period
import hu.szfvbus.util.Lang
import hu.szfvbus.util.LineNameComparator
import hu.szfvbus.util.tr

/** A térképen és az élő követésről szóló figyelmeztetésen használt sárga. */
val LiveCoverageYellow = Color(0xFFFFC107)
val OnLiveCoverageYellow = Color(0xFF3A2C00)

/** A figyelmeztetés címke- és ikonszíne; világos témán a sárga helyett sötétebb borostyán, hogy olvasható maradjon. */
@Composable
private fun liveCoverageAccent(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) LiveCoverageYellow else Color(0xFF8A6100)

/** Egy bekezdés vége, amelyet újabb bekezdés követ. */
private val paragraphBreak = Regex("""</p>\s*(?=<(p|div|h\d)[\s>])""")

private val LIVE_COVERAGE_TITLE: String get() = tr("Nem minden busz követhető még élőben", "Not every bus can be tracked live yet")

private val LIVE_COVERAGE_BODY: String
    get() = tr(
        "<p>A fehérvári helyi buszokra felszerelték a <b>fedélzeti egységeket (OBU)</b>, amelyek GPS " +
            "alapján küldik a busz helyzetét. A hivatalos közlemény szerint (2026. november 16.) mára " +
            "<b>minden helyi busz megkapta</b>.</p>" +
            "<p>A tapasztalataink szerint azonban <b>még nem minden busz látszik élőben</b>, és várhatóan " +
            "<b>2027 elejéig</b> lesznek olyan járatok, amelyek nem követhetők. Ami a térképen látszik, az valós " +
            "helyzet. Ha egy járat nem látszik, attól még <b>közlekedhet</b>: ilyenkor a menetrend szerinti " +
            "időket mutatjuk, ÉLŐ jelzés nélkül.</p>" +
            "<p>Ez a figyelmeztetés akkor tűnik el, amikor a tapasztalatok szerint is minden buszon ténylegesen " +
            "működik az élő követés.</p>",
        "<p>The local buses of Székesfehérvár have been fitted with <b>on-board units (OBU)</b> that send the " +
            "bus position based on GPS. According to the official announcement (16 November 2026), " +
            "<b>every local bus has one by now</b>.</p>" +
            "<p>In our experience, however, <b>not every bus shows up live yet</b>, and there will probably be " +
            "trips that cannot be tracked <b>until early 2027</b>. What you see on the map is the real " +
            "position. If a trip is not visible, it may still <b>be running</b>: in that case we show the " +
            "scheduled times, without the LIVE label.</p>" +
            "<p>This notice will disappear once live tracking actually works on every bus in our " +
            "experience too.</p>",
    )

/** A Székesfehérvár Városportál cikke az OBU-k felszereléséről. */
private const val OBU_ARTICLE_URL =
    "https://www.szekesfehervar.hu/obu-a-fehervari-buszokon-ujabb-lepes-az-utasbarat-kozossegi-kozlekedes-erdekeben"

/** Hibajelzéshez és a jogtulajdonosok megkereséseihez. */
const val CONTACT_EMAIL = "szfvbuszapp@quaternion.hu"

val UNOFFICIAL_TITLE: String get() = tr("Nem hivatalos alkalmazás", "Unofficial app")

private val PAY_AND_GO_TITLE: String get() = tr("Bankkártyával is fizethetsz a buszon", "You can also pay by bank card on the bus")

private val PAY_AND_GO_BODY: String
    get() = tr(
        "<p>2026. november 16-tól a fehérvári helyi buszok egy részén, egyelőre tesztüzemben <b>36 járművön</b> " +
            "<b>bankkártyával, telefonnal vagy okosórával</b> is vehetsz vonaljegyet (Pay&amp;GO): csak érintsd " +
            "a kártyát a buszon lévő készülékhez. Nem kell regisztrálni, sem alkalmazást letölteni.</p>" +
            "<p><b>Melyik buszon?</b> A lehetőség nem vonalhoz, hanem buszhoz kötött. A MÁV tájékoztatása szerint " +
            "az <b>RVY rendszámú csuklós (újabb csuklós Mercedes)</b> és az <b>elektromos</b> buszokon biztosan van készülék.</p>" +
            "<p>Ezeket a buszokat az alkalmazásban <b>bankkártya ikon</b> jelöli, amikor élőben látszanak: a járat " +
            "adatainál, utazás közben és az indulási listákban.</p>" +
            "<p><b>A jelölés még néhol pontatlan lehet</b>, mert a készülékkel rendelkező buszokat mi is " +
            "folyamatosan vesszük fel. Ha egy buszon nincs ikon, attól még lehet rajta készülék. Ha eltérést " +
            "látsz, írj a <b>$CONTACT_EMAIL</b> címre.</p>" +
            "<p>Jó tudni: a jegy ugyanannyiba kerül, mint a buszvezetőnél, egy érintéssel legfeljebb két jegyet " +
            "vehetsz, és csak Mastercard vagy Visa kártyával lehet fizetni. A jegy csak arra a buszra érvényes, " +
            "átszállni nem lehet vele. Ellenőrzéskor azt a kártyát, telefont vagy órát kell felmutatnod, " +
            "amellyel fizettél.</p>",
        "<p>Since 16 November 2026, on some of the local buses of Székesfehérvár (for now a trial on " +
            "<b>36 vehicles</b>) you can buy a single ticket <b>with a bank card, phone or smartwatch</b> " +
            "(Pay&amp;GO): just tap the card on the reader on the bus. No registration or app is needed.</p>" +
            "<p><b>Which bus?</b> The option depends on the bus, not the line. According to MÁV, the " +
            "<b>articulated buses with RVY plates (newer articulated Mercedes)</b> and the <b>electric</b> buses " +
            "certainly have a reader.</p>" +
            "<p>The app marks these buses with a <b>bank card icon</b> when they are visible live: in the trip " +
            "details, during a ride and in the departure lists.</p>" +
            "<p><b>The marking may still be inaccurate in places</b>, because we keep adding the buses with a " +
            "reader as we learn about them. A bus without the icon may still have a reader. If you notice a " +
            "mismatch, write to <b>$CONTACT_EMAIL</b>.</p>" +
            "<p>Good to know: the ticket costs the same as from the driver, one tap buys at most two tickets, " +
            "and only Mastercard or Visa cards are accepted. The ticket is valid only on that bus; you cannot " +
            "transfer with it. During an inspection, show the card, phone or watch you paid with.</p>",
    )

private val CHRISTMAS_TITLE: String get() = tr("Megérkezett a karácsonyi téma", "The Christmas theme is here")

private val CHRISTMAS_BODY: String
    get() = tr(
        "<p>December ${ChristmasSeason.LAST_DAY}-ig ünnepi színekben is használhatod az alkalmazást: " +
            "<b>fenyőzöld és piros</b>, világos és sötét módban is.</p>" +
            "<p>Bármikor visszaválthatsz a menü <b>Téma</b> pontjában. December ${ChristmasSeason.LAST_DAY}. után " +
            "az alkalmazás magától visszaáll a korábbi színvilágra.</p>" +
            "<p>Kellemes ünnepeket kívánunk! 🎄</p>",
        "<p>Until ${ChristmasSeason.LAST_DAY} December you can use the app in festive colours: " +
            "<b>pine green and red</b>, in both light and dark mode.</p>" +
            "<p>You can switch back any time in the menu under <b>Theme</b>. After ${ChristmasSeason.LAST_DAY} " +
            "December the app returns to your previous colour scheme by itself.</p>" +
            "<p>Happy holidays! 🎄</p>",
    )

/** A MÁV-csoport Pay&GO tájékoztató oldala. */
private const val PAY_AND_GO_URL = "https://www.mavcsoport.hu/payandgo"

private val UNOFFICIAL_BODY: String
    get() = tr(
        "<p>Az SzfvBusz <b>független projekt</b>: nem a MÁV-csoport vagy a Volánbusz terméke, és nem áll " +
            "kapcsolatban velük.</p>" +
            "<p>Az adatokat a MÁV-csoport nyilvános utazástervezőjéből tölti le. Ezek eltérhetnek a valóságtól, " +
            "ezért utazás előtt érdemes a <b>hivatalos forrásokat</b> is megnézni.</p>" +
            "<p>Hibát találtál, vagy kérdésed van? Írj a <b>$CONTACT_EMAIL</b> címre. Ezt a címet a Névjegyben " +
            "is megtalálod.</p>",
        "<p>SzfvBusz is an <b>independent project</b>: it is not a product of MÁV Group or Volánbusz, and " +
            "it is not affiliated with them.</p>" +
            "<p>It downloads its data from the public journey planner of MÁV Group. The data may differ from " +
            "reality, so it is worth checking the <b>official sources</b> before you travel.</p>" +
            "<p>Found a bug or have a question? Write to <b>$CONTACT_EMAIL</b>. You can also find this address " +
            "under About.</p>",
    )

private const val LANGUAGE_BODY =
    "<p>The app is now also available in <b>English</b> (beta). You can switch now, or any time later in the " +
        "menu under <b>Nyelv · Language</b>.</p>" +
        "<p>Az alkalmazás mostantól <b>angolul</b> is használható. A menü <b>Nyelv · Language</b> pontjában " +
        "bármikor válthatsz.</p>"

/** A forgalmi hírek a MÁV-tól csak magyarul érkeznek; angol nyelvnél ezt jelezzük mellettük. */
const val HUNGARIAN_ONLY_NOTE = "Service notices are published by MÁV in Hungarian only."

private val USAGE_STATS_TITLE: String get() = tr("Névtelen használati statisztika", "Anonymous usage statistics")

private val USAGE_STATS_BODY: String
    get() = tr(
        "<p>Szeretnénk tudni, nagyjából hányan használják az SzfvBuszt, és melyik verziót. Ezért az alkalmazás " +
            "<b>naponta legfeljebb egyszer</b> küld egy rövid jelzést a saját számlálónknak.</p>" +
            "<p>A jelzésben csak ennyi van: a <b>platform</b> (Android), a <b>verziószám</b>, és hogy ez-e a hónap " +
            "első jelzése, illetve egy új telepítés első jelzése. <b>Nincs benne azonosító, helyadat, kedvenc vagy " +
            "keresés</b>, az IP-címedet sem tároljuk. Csak napi összesítések készülnek belőle.</p>" +
            "<p>Ha nem szeretnéd, kapcsold ki itt, vagy később bármikor a menü <b>Névtelen statisztika</b> " +
            "pontjában.</p>",
        "<p>We would like to know roughly how many people use SzfvBusz, and which version. So the app sends " +
            "a short signal to our own counter <b>at most once a day</b>.</p>" +
            "<p>The signal contains only this: the <b>platform</b> (Android), the <b>version number</b>, and " +
            "whether it is the first signal of the month or the first signal of a new install. <b>It contains " +
            "no identifier, location, favourites or searches</b>, and we do not store your IP address either. " +
            "Only daily totals are kept.</p>" +
            "<p>If you would rather not, turn it off here, or any time later in the menu under " +
            "<b>Anonymous statistics</b>.</p>",
    )

/** Kis sárga felkiáltójel a térképen, mindig látható; az élő követésről szóló figyelmeztetést nyitja meg. */
@Composable
fun LiveCoverageMark(onClick: () -> Unit, modifier: Modifier = Modifier) {
    // A jel kicsi, de a koppintható terület a szokásos 48 dp.
    Box(modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = LiveCoverageYellow,
            contentColor = OnLiveCoverageYellow,
            shadowElevation = 4.dp,
            modifier = Modifier.size(30.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.PriorityHigh, contentDescription = LIVE_COVERAGE_TITLE, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Teljes képernyős figyelmeztetés: ikon, cím, görgethető szöveg, alatta „Ne mutasd újra” és
 * „Rendben”. A [position] / [total] számláló több figyelmeztetésnél mutatja, hányadiknál tart a sor.
 * Ha van [onAction], a fő gomb azt indítja (például átvált a karácsonyi témára), a „Rendben” helyén
 * pedig „Most nem” áll. Ha van [onDecline], a „Rendben” fölött a [declineText] gombja jelenik meg
 * (például a statisztika kikapcsolása).
 */
@Composable
fun LaunchNoticeDialog(
    notice: LaunchNotice,
    position: Int,
    total: Int,
    canHide: Boolean,
    onOk: () -> Unit,
    onHide: () -> Unit,
    onAction: (() -> Unit)? = null,
    onDecline: (() -> Unit)? = null,
    declineText: String = "",
) {
    val context = LocalContext.current
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.86f
    val icon: ImageVector
    val iconBackground: Color
    val iconTint: Color
    val kicker: String
    val accent: Color
    val title: String
    val body: String
    val details: List<String>
    val url: String?
    var linkText = tr("Teljes hír megnyitása", "Open the full article")
    var actionText = ""
    when (notice) {
        LaunchNotice.LiveCoverage -> {
            icon = Icons.Default.PriorityHigh
            iconBackground = LiveCoverageYellow
            iconTint = OnLiveCoverageYellow
            kicker = tr("ÉLŐ KÖVETÉS", "LIVE TRACKING")
            accent = liveCoverageAccent()
            title = LIVE_COVERAGE_TITLE
            body = LIVE_COVERAGE_BODY
            details = emptyList()
            url = OBU_ARTICLE_URL
            linkText = tr("A város cikke az OBU-król", "The city's article about the OBUs")
        }
        LaunchNotice.Unofficial -> {
            icon = Icons.Default.Info
            accent = MaterialTheme.colorScheme.primary
            iconBackground = accent
            iconTint = MaterialTheme.colorScheme.onPrimary
            kicker = tr("FIGYELEM", "PLEASE NOTE")
            title = UNOFFICIAL_TITLE
            body = UNOFFICIAL_BODY
            details = emptyList()
            url = "mailto:$CONTACT_EMAIL"
            linkText = tr("E-mail írása", "Write an e-mail")
        }
        // Saját ablakban jelenik meg (lásd TravelPassDialog); ide csak a teljesség kedvéért tartozik szöveg.
        LaunchNotice.TravelPass -> {
            icon = Icons.Default.ConfirmationNumber
            accent = MaterialTheme.colorScheme.primary
            iconBackground = accent
            iconTint = MaterialTheme.colorScheme.onPrimary
            kicker = tr("BÉRLET", "TRAVEL PASS")
            title = tr("Van elektronikus bérleted?", "Do you have an electronic pass?")
            body = tr(
                "<p>A menü <b>Bérlet</b> pontjában megadhatod, melyik alkalmazásban van a bérleted, " +
                    "és a térképről egy koppintással megnyithatod.</p>",
                "<p>In the menu under <b>Travel pass</b> you can set which app holds your pass, " +
                    "and open it from the map with one tap.</p>",
            )
            details = emptyList()
            url = null
        }
        LaunchNotice.PayAndGo -> {
            icon = Icons.Default.CreditCard
            accent = MaterialTheme.colorScheme.primary
            iconBackground = accent
            iconTint = MaterialTheme.colorScheme.onPrimary
            kicker = tr("ÚJ: PAY&GO", "NEW: PAY&GO")
            title = PAY_AND_GO_TITLE
            body = PAY_AND_GO_BODY
            details = emptyList()
            url = PAY_AND_GO_URL
            linkText = tr("Részletek a MÁV-csoport oldalán", "Details on the MÁV Group website")
        }
        is LaunchNotice.Christmas -> {
            icon = Icons.Default.Park
            accent = christmasRed(dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f)
            iconBackground = accent
            iconTint = MaterialTheme.colorScheme.surfaceContainerHigh
            kicker = tr("ÚJ: KARÁCSONYI TÉMA", "NEW: CHRISTMAS THEME")
            title = CHRISTMAS_TITLE
            body = CHRISTMAS_BODY
            details = emptyList()
            url = null
            actionText = tr("Átváltok a karácsonyi témára", "Switch to the Christmas theme")
        }
        LaunchNotice.UsageStats -> {
            icon = Icons.Default.Insights
            accent = MaterialTheme.colorScheme.primary
            iconBackground = accent
            iconTint = MaterialTheme.colorScheme.onPrimary
            kicker = tr("ÚJ: STATISZTIKA", "NEW: STATISTICS")
            title = USAGE_STATS_TITLE
            body = USAGE_STATS_BODY
            details = emptyList()
            url = null
        }
        // Az idegen nyelvű telefonokon egyszer, mindkét nyelven: angolul is használható az alkalmazás.
        LaunchNotice.Language -> {
            icon = Icons.Default.Translate
            accent = MaterialTheme.colorScheme.primary
            iconBackground = accent
            iconTint = MaterialTheme.colorScheme.onPrimary
            kicker = "NEW: ENGLISH · ÚJ: ANGOL NYELV"
            title = "SzfvBusz in English"
            body = LANGUAGE_BODY
            details = emptyList()
            url = null
            actionText = "Switch to English"
        }
        is LaunchNotice.TrafficChange -> {
            val alert = notice.alert
            accent = alertAccent()
            icon = Icons.Default.Warning
            iconBackground = accent
            iconTint = MaterialTheme.colorScheme.surfaceContainerHigh
            kicker = tr("FORGALMI VÁLTOZÁS", "SERVICE CHANGE")
            title = alert.header
            body = alert.description
            details = listOfNotNull(
                alert.lines.takeIf { it.isNotEmpty() }
                    ?.sortedWith(LineNameComparator)
                    ?.joinToString(", ", prefix = tr("Érintett vonalak: ", "Affected lines: ")),
                alert.period(),
                HUNGARIAN_ONLY_NOTE.takeIf { Lang.english },
            )
            url = alert.url?.takeIf { it.startsWith("http") }
        }
    }
    val html = remember(body) {
        // A Compose HTML-átalakítója nem tesz üres sort a bekezdések közé; a hosszabb szöveg így tagoltabb.
        val text = AnnotatedString.fromHtml(body.replace(paragraphBreak, "</p><br>"))
        text.subSequence(0, text.text.trimEnd().length)
    }

    Dialog(
        onDismissRequest = onOk,
        // A háttérre koppintás ne zárja be véletlenül; a vissza gomb a „Rendben”-nel egyezik.
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(max = maxHeight),
        ) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 20.dp)) {
                Box(Modifier.fillMaxWidth().height(20.dp)) {
                    if (total > 1) {
                        Text(
                            "$position / $total",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = iconBackground,
                    contentColor = iconTint,
                    modifier = Modifier.size(56.dp).align(Alignment.CenterHorizontally),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    kicker,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    details.forEach {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(html, style = MaterialTheme.typography.bodyLarge)
                    if (url != null) {
                        TextButton(
                            onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } },
                            contentPadding = PaddingValues(0.dp),
                        ) { Text(linkText, color = accent) }
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (canHide) {
                    OutlinedButton(onClick = onHide, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(tr("Ne mutasd újra", "Don't show again"))
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (onAction != null) {
                    OutlinedButton(onClick = onOk, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(tr("Most nem", "Not now"))
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onAction, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(actionText)
                    }
                } else {
                    if (onDecline != null) {
                        OutlinedButton(onClick = onDecline, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Text(declineText)
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Button(onClick = onOk, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(tr("Rendben", "OK"))
                    }
                }
            }
        }
    }
}
