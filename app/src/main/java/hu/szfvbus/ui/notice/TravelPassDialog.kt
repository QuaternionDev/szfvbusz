package hu.szfvbus.ui.notice

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hu.szfvbus.data.PassApp
import hu.szfvbus.data.PassType
import hu.szfvbus.ui.common.BetaBadge
import hu.szfvbus.util.tr

/** A bérletre vonatkozó kérdéssor lépései. */
private enum class PassStep { HAS_PASS, TYPE, APP, DONE }

/**
 * Megnyitja az elektronikus bérletet tároló alkalmazást. Ha nincs telepítve, a Play Áruházban az
 * oldalát (ha az sincs, a böngészőben).
 */
fun openPassApp(context: Context, app: PassApp) {
    val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
    if (launch != null) {
        runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return
    }
    Toast.makeText(context, tr("A ${app.label} nincs telepítve, megnyitjuk a Play Áruházat", "${app.label} is not installed, opening the Play Store"), Toast.LENGTH_SHORT).show()
    val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${app.packageName}"))
    try {
        context.startActivity(market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${app.packageName}"))
        runCatching { context.startActivity(web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** Kis, felirat nélküli jegy gomb a térkép bal alsó sarkában: megnyitja a bérletet tároló alkalmazást. */
@Composable
fun PassMapButton(app: PassApp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    SmallFloatingActionButton(
        onClick = { openPassApp(context, app) },
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier.size(48.dp),
    ) {
        Icon(Icons.Default.ConfirmationNumber, contentDescription = tr("Bérletem", "My pass") + " (${app.label})")
    }
}

/** Utazás közben feliratos „Bérletem” gomb, hogy ellenőrzéskor gyorsan elő lehessen venni a bérletet. */
@Composable
fun PassRideButton(app: PassApp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Surface(
        onClick = { openPassApp(context, app) },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 4.dp,
        modifier = modifier.height(48.dp),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Bérletem", "My pass"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            BetaBadge()
        }
    }
}

/**
 * A bérletre vonatkozó kérdéssor: van-e bérlet, milyen, és ha elektronikus, melyik alkalmazásban.
 * Az első indításkor a figyelmeztetések sorában jelenik meg ([position] / [total]), ott a „Kihagyás”
 * a már megválaszolt lépésekig menti a választ. A menüből megnyitva ([fromMenu]) a jelenlegi választás
 * ki van emelve, és a „Mégse” semmit nem változtat. Az [onDone] a választást kapja, az [onDismiss]
 * változtatás nélkül zár be.
 */
@Composable
fun TravelPassDialog(
    position: Int,
    total: Int,
    fromMenu: Boolean,
    currentType: PassType?,
    currentApp: PassApp?,
    onDone: (PassType?, PassApp?) -> Unit,
    onDismiss: () -> Unit,
) {
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.86f
    var step by rememberSaveable { mutableStateOf(PassStep.HAS_PASS) }
    var chosenApp by rememberSaveable { mutableStateOf<PassApp?>(null) }

    val back: () -> Unit = {
        step = when (step) {
            PassStep.HAS_PASS -> PassStep.HAS_PASS
            PassStep.TYPE -> PassStep.HAS_PASS
            PassStep.APP -> PassStep.TYPE
            PassStep.DONE -> PassStep.APP
        }
    }
    // A kihagyott lépésig megválaszoltak: igen után a fajta, elektronikus után az alkalmazás hiányzik.
    val skip: () -> Unit = {
        when {
            fromMenu || step == PassStep.HAS_PASS -> onDismiss()
            step == PassStep.TYPE -> onDone(null, null)
            else -> onDone(PassType.ELECTRONIC, null)
        }
    }

    Dialog(
        onDismissRequest = { if (step == PassStep.HAS_PASS) skip() else back() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(max = maxHeight),
        ) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp)) {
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
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(56.dp).align(Alignment.CenterHorizontally),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(32.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                // A funkció még kísérleti, ezért BÉTA jelvény jelzi.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        tr("BÉRLET", "TRAVEL PASS"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    BetaBadge()
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    when (step) {
                        PassStep.HAS_PASS -> tr("Van bérleted?", "Do you have a pass?")
                        PassStep.TYPE -> tr("Milyen bérleted van?", "What kind of pass do you have?")
                        PassStep.APP -> tr("Melyik alkalmazásban van a bérleted?", "Which app holds your pass?")
                        PassStep.DONE -> tr("Kész is vagyunk", "All done")
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (step) {
                        PassStep.HAS_PASS -> {
                            Explanation(
                                tr(
                                    "Ha elektronikus bérleted van, a térképről egy koppintással megnyithatod az " +
                                        "alkalmazást, amelyben tárolod, így ellenőrzéskor gyorsan előveheted.",
                                    "If you have an electronic pass, you can open the app that holds it with one tap " +
                                        "from the map, so you can show it quickly during an inspection.",
                                ),
                            )
                            PassOption(
                                icon = Icons.Default.ConfirmationNumber,
                                title = tr("Igen, van bérletem", "Yes, I have a pass"),
                                selected = fromMenu && currentType != null && currentType != PassType.NONE,
                                onClick = { step = PassStep.TYPE },
                            )
                            PassOption(
                                icon = Icons.Default.Block,
                                title = tr("Nincs bérletem", "I have no pass"),
                                selected = fromMenu && currentType == PassType.NONE,
                                onClick = { onDone(PassType.NONE, null) },
                            )
                        }
                        PassStep.TYPE -> {
                            PassOption(
                                icon = Icons.Default.Description,
                                title = PassType.PAPER.label,
                                subtitle = tr("Papírra nyomtatott bérletszelvény", "A pass printed on paper"),
                                selected = fromMenu && currentType == PassType.PAPER,
                                onClick = { onDone(PassType.PAPER, null) },
                            )
                            PassOption(
                                icon = Icons.Default.Smartphone,
                                title = PassType.ELECTRONIC.label,
                                subtitle = tr("Telefonos alkalmazásban tárolt bérlet", "A pass stored in a phone app"),
                                selected = fromMenu && currentType == PassType.ELECTRONIC,
                                onClick = { step = PassStep.APP },
                            )
                        }
                        PassStep.APP -> PassApp.entries.forEach { app ->
                            PassOption(
                                icon = Icons.Default.Smartphone,
                                title = app.label,
                                subtitle = app.description,
                                selected = fromMenu && currentType == PassType.ELECTRONIC && currentApp == app,
                                onClick = {
                                    chosenApp = app
                                    step = PassStep.DONE
                                },
                            )
                        }
                        PassStep.DONE -> Explanation(
                            tr(
                                "A térkép bal alsó sarkában lévő jegy gombbal bármikor megnyithatod a " +
                                    "${chosenApp?.label} alkalmazást. Utazás közben ugyanott a Bérletem gomb vár.\n\n" +
                                    "Ezt később a menü Bérlet pontjában módosíthatod.",
                                "You can open the ${chosenApp?.label} app any time with the ticket button in the " +
                                    "bottom left corner of the map. During a ride, the My pass button waits in the same place.\n\n" +
                                    "You can change this later in the menu under Travel pass.",
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (step == PassStep.DONE) {
                    Button(
                        onClick = { onDone(PassType.ELECTRONIC, chosenApp) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(tr("Rendben", "OK")) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (step != PassStep.HAS_PASS) TextButton(onClick = back) { Text(tr("Vissza", "Back")) }
                    Spacer(Modifier.weight(1f))
                    if (step != PassStep.DONE) TextButton(onClick = skip) { Text(if (fromMenu) tr("Mégse", "Cancel") else tr("Kihagyás", "Skip")) }
                }
            }
        }
    }
}

@Composable
private fun Explanation(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    )
}

/** Egy koppintható válasz; a menüből megnyitva a jelenlegi választás ki van emelve. */
@Composable
private fun PassOption(icon: ImageVector, title: String, selected: Boolean, onClick: () -> Unit, subtitle: String? = null) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
