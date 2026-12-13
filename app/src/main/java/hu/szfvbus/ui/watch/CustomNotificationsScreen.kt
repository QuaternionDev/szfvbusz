package hu.szfvbus.ui.watch

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import hu.szfvbus.SzfvBusApp
import hu.szfvbus.data.TripWatch
import hu.szfvbus.data.TripWatchPlan
import hu.szfvbus.notify.AlertNotifier
import hu.szfvbus.ui.common.BetaBadge
import hu.szfvbus.ui.common.EmptyBox
import hu.szfvbus.ui.common.ErrorBox
import hu.szfvbus.ui.common.LineBadge
import hu.szfvbus.ui.common.Load
import hu.szfvbus.ui.common.LoadingBox
import hu.szfvbus.ui.common.SectionHeader
import hu.szfvbus.ui.common.lineColorOf
import hu.szfvbus.util.TimeUtil
import hu.szfvbus.watch.TripWatchScheduler

/**
 * Egyéni értesítések: egyelőre a járatfigyelés. A lista mellett itt van a beállítás is; egy járat
 * paneljéről a [draft] kitöltve érkezik.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomNotificationsScreen(draft: WatchDraft?, onBack: () -> Unit) {
    val vm: WatchViewModel = viewModel(
        factory = viewModelFactory { initializer { WatchViewModel(this[APPLICATION_KEY] as SzfvBusApp) } },
    )
    val editor by vm.editor.collectAsStateWithLifecycle()
    val watches by vm.watches.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // A nézetmodell az oldal bezárása után is megmarad, ezért megnyitáskor (elforgatáskor nem) újrakezdjük:
    // a járat paneljéről érkező járattal a beállítás nyílik meg, különben a lista.
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!opened) {
            opened = true
            if (draft != null) vm.startFromDraft(draft) else vm.close()
        }
    }

    // Az engedélyek a rendszerbeállításokban változhatnak, ezért visszatéréskor újra megnézzük őket.
    var canNotify by remember { mutableStateOf(AlertNotifier.canNotify(context)) }
    var canExact by remember { mutableStateOf(TripWatchScheduler.canScheduleExact(context)) }
    LifecycleResumeEffect(Unit) {
        canNotify = AlertNotifier.canNotify(context)
        canExact = TripWatchScheduler.canScheduleExact(context)
        onPauseOrDispose { }
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = AlertNotifier.canNotify(context)
    }
    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        }
    }
    val requestExact: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                )
            }
        }
    }

    BackHandler(enabled = editor != null) { vm.back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (editor == null) "Egyéni értesítések" else "Járatfigyelés")
                        Spacer(Modifier.width(8.dp))
                        BetaBadge()
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (editor != null) vm.back() else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Vissza")
                    }
                },
            )
        },
        floatingActionButton = {
            if (editor == null) {
                ExtendedFloatingActionButton(
                    onClick = vm::startNew,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Új figyelés") },
                )
            }
        },
    ) { padding ->
        val state = editor
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state == null) {
                WatchList(
                    watches = watches,
                    canNotify = canNotify,
                    canExact = canExact,
                    onRequestNotifications = requestNotifications,
                    onRequestExact = requestExact,
                    onEdit = vm::edit,
                    onDelete = vm::delete,
                    onEnabled = vm::setEnabled,
                )
            } else {
                WatchEditor(
                    state = state,
                    vm = vm,
                    canExact = canExact,
                    onRequestExact = requestExact,
                    onSave = {
                        if (vm.save() && !canNotify) requestNotifications()
                    },
                )
            }
        }
    }
}

@Composable
private fun WatchList(
    watches: List<TripWatch>,
    canNotify: Boolean,
    canExact: Boolean,
    onRequestNotifications: () -> Unit,
    onRequestExact: () -> Unit,
    onEdit: (TripWatch) -> Unit,
    onDelete: (TripWatch) -> Unit,
    onEnabled: (TripWatch, Boolean) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Text(
                "Válassz ki egy járatot, és szólunk, amikor elindul. Utána értesítésben látod, hány megálló és " +
                    "mennyi idő van még hátra, amíg a megállódhoz ér.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Text(
                "A FUNKCIÓ BETA állapotban van, ezért előfordulhatnak hibák, ne bízz 100%-ig a funkcióban. Ha valami nem működik, kérjük jelezd nekünk.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (!canNotify) {
            item {
                WarningCard(
                    icon = { Icon(Icons.Default.NotificationsOff, contentDescription = null) },
                    text = "Az értesítések ki vannak kapcsolva, így nem tudunk értesítést küldeni.",
                    action = "Bekapcsolás",
                    onAction = onRequestNotifications,
                )
            }
        }
        if (!canExact && watches.any { it.precise && it.enabled }) {
            item {
                WarningCard(
                    icon = { Icon(Icons.Default.AlarmOn, contentDescription = null) },
                    text = "A folyamatos frissítéshez kell a „Riasztások és emlékeztetők” engedély. Enélkül csak pár percenként frissül.",
                    action = "Engedélyezés",
                    onAction = onRequestExact,
                )
            }
        }
        item { SectionHeader("Figyelt járatok") }
        if (watches.isEmpty()) {
            item {
                EmptyBox(
                    "Még nem figyelsz egy járatot sem. Egy busz paneljén a harang gombbal, vagy lent az Új figyelés " +
                        "gombbal adhatsz hozzá.",
                )
            }
        }
        items(watches, key = { it.id }) { watch ->
            WatchCard(watch, onClick = { onEdit(watch) }, onDelete = { onDelete(watch) }, onEnabled = { onEnabled(watch, it) })
        }
    }
}

@Composable
private fun WatchCard(watch: TripWatch, onClick: () -> Unit, onDelete: () -> Unit, onEnabled: (Boolean) -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineBadge(watch.line, lineColorOf(watch.line, watch.isLocal), small = true)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "→ ${watch.headsign}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    "${watch.stopName} · ${timeText(watch.timeSec)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val schedule = watch.serviceDate?.let { TimeUtil.dayText(it) }
                    ?: TimeUtil.daysText(watch.days).replaceFirstChar { it.uppercase() }
                Text(
                    if (watch.precise) schedule else "$schedule · takarékos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = watch.enabled, onCheckedChange = onEnabled)
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Törlés", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun WarningCard(icon: @Composable () -> Unit, text: String, action: String, onAction: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun WatchEditor(
    state: EditorState,
    vm: WatchViewModel,
    canExact: Boolean,
    onRequestExact: () -> Unit,
    onSave: () -> Unit,
) {
    val lines by vm.lines.collectAsStateWithLifecycle()
    val route by vm.route.collectAsStateWithLifecycle()
    val times by vm.times.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        when (state.step) {
            EditorStep.LINE -> {
                stepHeader(1, "Melyik vonal?")
                loadItems(lines, vm::loadLines) { list -> item { LinePicker(list.map { it.shortName to it }, vm::pickLine) } }
            }
            EditorStep.DIRECTION -> {
                stepHeader(2, "Melyik irányba?")
                loadItems(route, { state.line?.let { vm.loadRoute(it.id) } }) { details ->
                    itemsIndexed(details.mainPatterns) { index, pattern ->
                        ChoiceRow("→ ${pattern.headsign}", "${pattern.stops.size} megálló") { vm.pickDirection(index) }
                    }
                }
            }
            EditorStep.STOP -> {
                stepHeader(3, "Hol szállsz fel?")
                loadItems(route, { state.line?.let { vm.loadRoute(it.id) } }) { details ->
                    val pattern = details.mainPatterns.getOrNull(state.patternIndex) ?: details.mainPatterns.firstOrNull()
                    items(pattern?.stops?.dropLast(1).orEmpty()) { stop ->
                        ChoiceRow(stop.name, stop.platformLabel) { vm.pickStop(stop) }
                    }
                }
            }
            EditorStep.TIME -> {
                stepHeader(4, "Hánykor?")
                item { DatePicker(state.date, vm::pickDate) }
                loadItems(times, vm::loadTimes) { options ->
                    if (options.isEmpty()) {
                        item { EmptyBox("Ezen a napon innen nem indul ez a busz.") }
                    } else {
                        item { TimePicker(options, state.date, vm::pickTime) }
                    }
                }
            }
            EditorStep.OPTIONS -> item {
                OptionsForm(state, vm, canExact, onRequestExact, onSave)
            }
        }
    }
}

private fun LazyListScope.stepHeader(step: Int, title: String) {
    item {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                "$step / 4",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
    }
}

private fun <T> LazyListScope.loadItems(load: Load<T>, onRetry: () -> Unit, content: LazyListScope.(T) -> Unit) {
    when (load) {
        Load.Loading -> item { LoadingBox() }
        is Load.Error -> item { ErrorBox(load.message, onRetry) }
        is Load.Success -> content(load.data)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> LinePicker(lines: List<Pair<String, T>>, onPick: (T) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        lines.forEach { (name, value) ->
            LineBadge(name, lineColorOf(name, true), Modifier.clickable { onPick(value) })
        }
    }
}

@Composable
private fun ChoiceRow(title: String, subtitle: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DatePicker(selected: java.time.LocalDate, onPick: (java.time.LocalDate) -> Unit) {
    val today = TimeUtil.today()
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (0L..6L).forEach { offset ->
            val date = today.plusDays(offset)
            val label = when (offset) {
                0L -> "Ma"
                1L -> "Holnap"
                else -> "${TimeUtil.WEEKDAY_SHORT[date.dayOfWeek.value - 1]} ${date.dayOfMonth}."
            }
            FilterChip(selected = date == selected, onClick = { onPick(date) }, label = { Text(label) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimePicker(options: List<TimeOption>, date: java.time.LocalDate, onPick: (TimeOption) -> Unit) {
    val now = TimeUtil.nowSec()
    val dayStart = TripWatchPlan.serviceDayStart(date)
    val headsigns = options.map { it.headsign }.distinct()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "Rendszeres figyeléshez a már elment indulások is jók.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        headsigns.forEach { headsign ->
            if (headsigns.size > 1) {
                Text("→ $headsign", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 6.dp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.filter { it.headsign == headsign }.forEach { option ->
                    val gone = dayStart + option.timeSec < now
                    FilterChip(
                        selected = false,
                        onClick = { onPick(option) },
                        label = {
                            Text(
                                timeText(option.timeSec),
                                color = if (gone) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface,
                            )
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionsForm(
    state: EditorState,
    vm: WatchViewModel,
    canExact: Boolean,
    onRequestExact: () -> Unit,
    onSave: () -> Unit,
) {
    val draft = state.draft ?: return
    val problem = WatchViewModel.problemOf(state)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // A figyelt járat
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineBadge(draft.line, lineColorOf(draft.line, draft.isLocal))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "→ ${draft.headsign}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StopSelector(draft, vm::pickDraftStop)
                TextButton(onClick = vm::chooseAnother, contentPadding = PaddingValues(0.dp)) { Text("Másik járat") }
            }
        }

        Text("Mikor?", style = MaterialTheme.typography.titleMedium)
        OptionCard(
            selected = !state.repeating,
            title = "Csak egyszer",
            text = "${TimeUtil.dayText(draft.serviceDate)}, ${timeText(draft.stop.timeSec)}",
            onClick = { vm.setRepeating(false) },
        )
        OptionCard(
            selected = state.repeating,
            title = "Rendszeresen",
            text = if (state.repeating) "Ezeken a napokon, ${timeText(draft.stop.timeSec)}:" else "A kiválasztott napokon, ${timeText(draft.stop.timeSec)}",
            onClick = { vm.setRepeating(true) },
        ) {
            if (state.repeating) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimeUtil.WEEKDAY_SHORT.forEachIndexed { i, label ->
                        FilterChip(selected = (i + 1) in state.days, onClick = { vm.toggleDay(i + 1) }, label = { Text(label) })
                    }
                }
            }
        }

        Text("Frissítés", style = MaterialTheme.typography.titleMedium)
        OptionCard(
            selected = state.precise,
            title = "Folyamatos",
            text = "Félpercenként frissül, lezárt telefonnál is. Közben egy csendes értesítés jelzi, hogy figyelünk.",
            onClick = { vm.setPrecise(true) },
        ) {
            if (state.precise && !canExact) {
                Text(
                    "Ehhez kell a „Riasztások és emlékeztetők” engedély, addig takarékosan frissül.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                OutlinedButton(onClick = onRequestExact) { Text("Engedélyezés") }
            }
        }
        OptionCard(
            selected = !state.precise,
            title = "Takarékos",
            text = "Kíméli az akkumulátort: csak pár percenként frissül, lezárt telefonnál késhet is.",
            onClick = { vm.setPrecise(false) },
        )

        Text(
            "Szólunk, amikor a busz elindul (élő adat alapján, vagy ha az nincs, menetrend szerint), utána az " +
                "értesítés mutatja, hány megálló és mennyi idő van hátra.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (problem != null) {
            Text(problem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        Button(onClick = onSave, enabled = problem == null, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Figyelés mentése")
        }
    }
}

/** A járat megállói közül választható, ahonnan indulunk; egyetlen megállónál csak kiírja. */
@Composable
private fun StopSelector(draft: WatchDraft, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val stop = draft.stop
    Box {
        Surface(
            onClick = { if (draft.stops.size > 1) open = true },
            enabled = draft.stops.size > 1,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Itt szállsz fel", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${stop.name} · ${timeText(stop.timeSec)}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (draft.stops.size > 1) Icon(Icons.Default.ExpandMore, contentDescription = "Másik megálló")
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            draft.stops.forEachIndexed { index, s ->
                DropdownMenuItem(
                    text = { Text("${timeText(s.timeSec)}  ${s.name}") },
                    onClick = {
                        open = false
                        onPick(index)
                    },
                )
            }
        }
    }
}

@Composable
private fun OptionCard(
    selected: Boolean,
    title: String,
    text: String,
    onClick: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    Card(
        onClick = onClick,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
            RadioButton(selected = selected, onClick = onClick)
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                extra()
            }
        }
    }
}

/** Az üzemnap kezdete óta eltelt másodperc óra:perc alakban; éjfél után is 24 óránál kisebbként. */
private fun timeText(timeSec: Int): String {
    val minutes = (timeSec / 60) % (24 * 60)
    return "%02d:%02d".format(minutes / 60, minutes % 60)
}
