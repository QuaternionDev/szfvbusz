package hu.szfvbus.ui

import android.Manifest
import android.app.Activity
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import hu.szfvbus.SzfvBusApp
import hu.szfvbus.data.ColorTheme
import hu.szfvbus.data.ThemeMode
import hu.szfvbus.data.effectiveColorTheme
import hu.szfvbus.data.model.Departure
import hu.szfvbus.data.model.LaunchNotice
import hu.szfvbus.notify.AlertCheckWorker
import hu.szfvbus.notify.AlertNotifier
import hu.szfvbus.ui.alerts.AlertsScreen
import hu.szfvbus.ui.changelog.ChangelogScreen
import hu.szfvbus.ui.common.DebugRibbon
import hu.szfvbus.ui.common.Load
import hu.szfvbus.ui.common.Snowfall
import hu.szfvbus.ui.common.isChristmasTheme
import hu.szfvbus.ui.common.appViewModelFactory
import hu.szfvbus.ui.dev.DevScreen
import hu.szfvbus.ui.favorites.FavoritesScreen
import hu.szfvbus.ui.lines.LinesScreen
import hu.szfvbus.ui.map.MapScreen
import hu.szfvbus.ui.map.MapViewModel
import hu.szfvbus.ui.map.Selection
import hu.szfvbus.ui.nearby.NearbyScreen
import hu.szfvbus.ui.notice.LaunchNoticeDialog
import hu.szfvbus.ui.notice.TravelPassDialog
import hu.szfvbus.ui.notice.UpdateDialog
import hu.szfvbus.ui.planner.Endpoint
import hu.szfvbus.ui.planner.PlannerScreen
import hu.szfvbus.ui.planner.PlannerViewModel
import hu.szfvbus.ui.search.SearchPurpose
import hu.szfvbus.ui.search.SearchScreen
import hu.szfvbus.ui.theme.SzfvBusTheme
import hu.szfvbus.ui.theme.christmasNavContainer
import hu.szfvbus.ui.timetable.TimetableScreen
import hu.szfvbus.ui.watch.CustomNotificationsScreen
import hu.szfvbus.ui.watch.WatchDraft
import hu.szfvbus.util.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Tab(private val hu: String, private val en: String, val icon: ImageVector) {
    MAP("Térkép", "Map", Icons.Default.Map),
    NEARBY("Közelben", "Nearby", Icons.Default.NearMe),
    LINES("Járatok", "Lines", Icons.Default.FormatListNumbered),
    PLANNER("Tervező", "Planner", Icons.Default.Directions),
    FAVORITES("Kedvencek", "Favourites", Icons.Default.Star),
    ;

    val label: String get() = tr(hu, en)
}

/** A fülek fölött megnyíló, teljes képernyős oldalak. */
sealed interface Overlay {
    data class Search(val purpose: SearchPurpose) : Overlay
    data class Timetable(val groupName: String, val routeId: String?) : Overlay
    data object Alerts : Overlay
    data object Developer : Overlay
    data object Changelog : Overlay
    /** Egyéni értesítések; a [draft] egy járat paneljéről kitöltött járatfigyelés. */
    data class CustomNotifications(val draft: WatchDraft?) : Overlay
}

/** Egy járat megnyitása kívülről (a járatfigyelés értesítéséről). */
data class TripRequest(val tripId: String, val serviceDay: Long?)

/** Egy megálló megnyitása kívülről (a widgetről); a [stopId] peron iránya kerül előre. */
data class StopRequest(val name: String, val stopId: String?)

/**
 * A térkép minden fül alatt megmarad, így megtartja a kameraállását és a betöltött csempéket;
 * a többi fül és a ráhelyezett oldalak fölé rajzolódnak.
 */
@Composable
fun SzfvBusAppUi(
    openAlertsRequests: StateFlow<Int> = MutableStateFlow(0),
    openStopRequests: MutableStateFlow<StopRequest?> = MutableStateFlow(null),
    openTripRequests: MutableStateFlow<TripRequest?> = MutableStateFlow(null),
    openWatchesRequests: StateFlow<Int> = MutableStateFlow(0),
    openTabRequests: MutableStateFlow<Tab?> = MutableStateFlow(null),
) {
    val mapVm: MapViewModel = viewModel(factory = appViewModelFactory { MapViewModel(it) })
    val appPrefs = mapVm.prefs.collectAsStateWithLifecycle().value
    val themeMode = appPrefs.themeMode
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // Az állapot- és a navigációs sáv ikonjai az alkalmazás témáját követik, nem a rendszerét.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    val colorTheme = appPrefs.effectiveColorTheme()
    // Hóesés, amikor a karácsonyi téma bekerül: indításkor (a beállítások betöltésekor) és átváltáskor.
    // Az előző téma elfordításkor is megmarad, így attól nem esik újra.
    var snowTrigger by remember { mutableIntStateOf(0) }
    var lastColorTheme by rememberSaveable { mutableStateOf<ColorTheme?>(null) }
    LaunchedEffect(colorTheme) {
        if (colorTheme == ColorTheme.CHRISTMAS && lastColorTheme != ColorTheme.CHRISTMAS) snowTrigger++
        lastColorTheme = colorTheme
    }
    SzfvBusTheme(darkTheme, colorTheme) {
        val context = LocalContext.current
        val container = (context.applicationContext as SzfvBusApp).container
        val plannerVm: PlannerViewModel = viewModel(factory = appViewModelFactory { PlannerViewModel(it) })

        var tab by rememberSaveable { mutableStateOf(Tab.MAP) }
        val overlays = remember { mutableStateListOf<Overlay>() }
        var locationVersion by remember { mutableIntStateOf(0) }
        var hasLocation by remember { mutableStateOf(container.location.hasPermission()) }

        val network by mapVm.network.collectAsStateWithLifecycle()
        val prefs by mapVm.prefs.collectAsStateWithLifecycle()
        val vehicles by mapVm.vehicles.collectAsStateWithLifecycle()
        val alerts by mapVm.alerts.collectAsStateWithLifecycle()
        val launchNotices by mapVm.launchNotices.collectAsStateWithLifecycle()
        val closedNotices by mapVm.closedNoticeCount.collectAsStateWithLifecycle()
        val selection by mapVm.selection.collectAsStateWithLifecycle()
        val update by mapVm.update.collectAsStateWithLifecycle()
        // A térkép sárga jelével kézzel megnyitott figyelmeztetés.
        var openedNotice by remember { mutableStateOf<LaunchNotice?>(null) }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { result ->
            if (result.values.any { it }) {
                hasLocation = true
                locationVersion++
                mapVm.onLocationPermissionGranted()
            }
        }
        val requestLocation: () -> Unit = {
            if (container.location.hasPermission()) {
                hasLocation = true
                locationVersion++
                if (tab == Tab.MAP && !mapVm.centerOnMyLocation()) {
                    Toast.makeText(context, tr("Helymeghatározás folyamatban…", "Finding your location…"), Toast.LENGTH_SHORT).show()
                }
            } else {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
        }

        fun showOnMap(action: () -> Unit) {
            overlays.clear()
            tab = Tab.MAP
            action()
        }
        val openDeparture: (Departure) -> Unit = { dep -> showOnMap { mapVm.selectTrip(dep.tripId, dep.serviceDay, dep.stopId) } }
        val boardDeparture: (Departure) -> Unit = { dep -> showOnMap { mapVm.startRide(dep) } }
        val openStopGroup: (name: String, stopId: String?) -> Unit = { name, stopId ->
            showOnMap { mapVm.selectStopGroup(name, stopId) }
        }

        // A forgalmi hírek frissülnek, amíg az alkalmazás látszik; a háttérben az időszakos ellenőrzés fut.
        val lifecycleOwner = LocalLifecycleOwner.current
        LaunchedEffect(Unit) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { mapVm.keepAlertsFresh() }
        }

        // A forgalmi változásról szóló értesítésre koppintva megnyílnak a hírek.
        val openAlerts by openAlertsRequests.collectAsStateWithLifecycle()
        LaunchedEffect(openAlerts) {
            if (openAlerts > 0) {
                overlays.clear()
                overlays += Overlay.Alerts
            }
        }

        // A járatfigyelés értesítésére koppintva a járat nyílik meg a térképen.
        val openTrip by openTripRequests.collectAsStateWithLifecycle()
        LaunchedEffect(openTrip) {
            val request = openTrip ?: return@LaunchedEffect
            // Utazás közben az értesítés nem szakítja meg a navigációt.
            if (mapVm.selection.value !is Selection.Ride) {
                showOnMap { mapVm.selectTrip(request.tripId, request.serviceDay) }
            }
            openTripRequests.value = null
        }
        val openWatches by openWatchesRequests.collectAsStateWithLifecycle()
        LaunchedEffect(openWatches) {
            if (openWatches > 0) {
                overlays.clear()
                overlays += Overlay.CustomNotifications(null)
            }
        }

        // A gyorsmenüből választott fül nyílik meg; a ráhelyezett oldalak bezárulnak.
        val openTab by openTabRequests.collectAsStateWithLifecycle()
        LaunchedEffect(openTab) {
            val requested = openTab ?: return@LaunchedEffect
            overlays.clear()
            tab = requested
            openTabRequests.value = null
        }

        // A widgetről választott megálló a térképen nyílik meg, amint a megállók betöltődtek.
        val openStop by openStopRequests.collectAsStateWithLifecycle()
        val networkReady = network is Load.Success
        LaunchedEffect(openStop, networkReady) {
            val request = openStop ?: return@LaunchedEffect
            if (!networkReady) return@LaunchedEffect
            // Utazás közben a widget nem szakítja meg a navigációt.
            if (mapVm.selection.value !is Selection.Ride) openStopGroup(request.name, request.stopId)
            openStopRequests.value = null
        }

        // Android 13-tól az alkalmazásnak engedélyt kell kérnie az értesítéshez; induláskor egyszer kérjük,
        // ha az értesítések be vannak kapcsolva.
        val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) AlertCheckWorker.runNow(context)
        }
        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= 33 && prefs.notifyAlerts && !AlertNotifier.canNotify(context)) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        BackHandler(enabled = overlays.isNotEmpty() || tab != Tab.MAP) {
            if (overlays.isNotEmpty()) overlays.removeAt(overlays.lastIndex) else tab = Tab.MAP
        }

        val riding = selection is Selection.Ride
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                // Utazás közben a térkép a teljes képernyőt kapja, mint egy navigációs alkalmazásban.
                // Karácsonyi témában a sáv fenyőzöld, a kijelölt fül piros.
                val christmas = isChristmasTheme
                val itemColors = if (christmas) {
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.secondary,
                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    )
                } else {
                    NavigationBarItemDefaults.colors()
                }
                if (!(riding && tab == Tab.MAP && overlays.isEmpty())) NavigationBar(
                    containerColor = if (christmas) christmasNavContainer(darkTheme) else NavigationBarDefaults.containerColor,
                ) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t && overlays.isEmpty(),
                            onClick = {
                                overlays.clear()
                                tab = t
                            },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label, maxLines = 1) },
                            colors = itemColors,
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                MapScreen(
                    vm = mapVm,
                    active = tab == Tab.MAP && overlays.isEmpty(),
                    darkTheme = darkTheme,
                    onOpenSearch = { overlays += Overlay.Search(SearchPurpose.BROWSE) },
                    onOpenTimetable = { group, routeId -> overlays += Overlay.Timetable(group, routeId) },
                    onOpenAlerts = { overlays += Overlay.Alerts },
                    onOpenDev = { overlays += Overlay.Developer },
                    onOpenChangelog = { overlays += Overlay.Changelog },
                    onOpenWatches = { draft -> overlays += Overlay.CustomNotifications(draft) },
                    onLiveCoverageInfo = { openedNotice = LaunchNotice.LiveCoverage },
                    onPayAndGoInfo = { openedNotice = LaunchNotice.PayAndGo },
                    onPlanFrom = { place ->
                        plannerVm.setFrom(Endpoint.Fixed(place))
                        tab = Tab.PLANNER
                    },
                    onPlanTo = { place ->
                        plannerVm.setTo(Endpoint.Fixed(place))
                        tab = Tab.PLANNER
                    },
                    onRequestLocation = requestLocation,
                )

                if (tab != Tab.MAP) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        when (tab) {
                            Tab.NEARBY -> NearbyScreen(
                                permissionVersion = locationVersion,
                                onRequestLocation = requestLocation,
                                onStopGroup = openStopGroup,
                                onDeparture = openDeparture,
                                onBoard = boardDeparture,
                            )
                            Tab.LINES -> LinesScreen(
                                network = network,
                                favoriteLines = prefs.favoriteLines,
                                runningLines = vehicles.filter { it.isLocal }.mapNotNull { it.routeId }.groupingBy { it }.eachCount(),
                                alerts = alerts,
                                onLine = { line -> showOnMap { mapVm.selectLine(line.id) } },
                                onAlerts = { overlays += Overlay.Alerts },
                                onRetry = { mapVm.loadNetwork(force = true) },
                            )
                            Tab.PLANNER -> PlannerScreen(
                                vm = plannerVm,
                                onPickFrom = { overlays += Overlay.Search(SearchPurpose.PLAN_FROM) },
                                onPickTo = { overlays += Overlay.Search(SearchPurpose.PLAN_TO) },
                                onItinerary = { itinerary -> showOnMap { mapVm.selectItinerary(itinerary) } },
                            )
                            Tab.FAVORITES -> FavoritesScreen(
                                lines = (network as? Load.Success)?.data?.lines.orEmpty(),
                                onStopGroup = openStopGroup,
                                onDeparture = openDeparture,
                                onBoard = boardDeparture,
                                onLine = { line -> showOnMap { mapVm.selectLine(line.id) } },
                            )
                            Tab.MAP -> Unit
                        }
                    }
                }
            }
        }

        // A ráhelyezett oldalak a navigációs sávot is eltakarják.
        overlays.lastOrNull()?.let { overlay ->
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                val close: () -> Unit = { overlays.removeAt(overlays.lastIndex) }
                when (overlay) {
                    is Overlay.Search -> SearchScreen(
                        purpose = overlay.purpose,
                        network = network,
                        hasLocation = hasLocation,
                        onBack = close,
                        onStopGroup = { group ->
                            when (overlay.purpose) {
                                SearchPurpose.BROWSE -> openStopGroup(group.name, null)
                                SearchPurpose.PLAN_FROM -> {
                                    close()
                                    plannerVm.setFrom(Endpoint.Fixed(group.toPlace()))
                                }
                                SearchPurpose.PLAN_TO -> {
                                    close()
                                    plannerVm.setTo(Endpoint.Fixed(group.toPlace()))
                                }
                            }
                        },
                        onLine = { line -> showOnMap { mapVm.selectLine(line.id) } },
                        onPlace = { place ->
                            close()
                            if (overlay.purpose == SearchPurpose.PLAN_FROM) {
                                plannerVm.setFrom(Endpoint.Fixed(place))
                            } else {
                                plannerVm.setTo(Endpoint.Fixed(place))
                            }
                        },
                        onMyLocation = {
                            close()
                            if (overlay.purpose == SearchPurpose.PLAN_FROM) {
                                plannerVm.setFrom(Endpoint.MyLocation)
                            } else {
                                plannerVm.setTo(Endpoint.MyLocation)
                            }
                        },
                    )
                    is Overlay.Timetable -> TimetableScreen(
                        groupName = overlay.groupName,
                        routeId = overlay.routeId,
                        onBack = close,
                    )
                    Overlay.Alerts -> AlertsScreen(onBack = close)
                    Overlay.Developer -> DevScreen(
                        vm = mapVm,
                        onBack = close,
                        onOpenAlerts = { overlays += Overlay.Alerts },
                    )
                    Overlay.Changelog -> ChangelogScreen(onBack = close)
                    is Overlay.CustomNotifications -> key(overlay) {
                        CustomNotificationsScreen(draft = overlay.draft, onBack = close)
                    }
                }
            }
        }

        Snowfall(snowTrigger)

        // A debug buildet minden oldalon jelöli; a párbeszédablakok saját ablakban, fölötte nyílnak.
        DebugRibbon()

        // Az indítási figyelmeztetések egymás után jönnek, utánuk a frissítés; utazás közben nem ugranak fel.
        val opened = openedNotice
        val queued = launchNotices.firstOrNull()?.takeIf { !riding }
        val pendingUpdate = update?.takeIf { !riding }
        when {
            opened != null -> LaunchNoticeDialog(
                notice = opened,
                position = 1,
                total = 1,
                canHide = opened.id !in prefs.hiddenNotices,
                onOk = { openedNotice = null },
                onHide = {
                    mapVm.hideNotice(opened.id)
                    openedNotice = null
                },
            )
            // A kulcs miatt minden figyelmeztetés a szöveg elejéről indul.
            // A bérletre vonatkozó kérdés saját, többlépéses ablakban jön.
            queued == LaunchNotice.TravelPass -> key(queued.id) {
                TravelPassDialog(
                    position = closedNotices + 1,
                    total = closedNotices + launchNotices.size,
                    fromMenu = false,
                    currentType = prefs.passType,
                    currentApp = prefs.passApp,
                    onDone = mapVm::setPass,
                    onDismiss = { mapVm.hideNotice(queued.id) },
                )
            }
            // A statisztikáról szóló a „Kikapcsolom” gombbal is bezárható; a válasz után küldhet jelzést.
            queued == LaunchNotice.UsageStats -> key(queued.id) {
                LaunchNoticeDialog(
                    notice = queued,
                    position = closedNotices + 1,
                    total = closedNotices + launchNotices.size,
                    canHide = false,
                    onOk = { mapVm.answerUsageStats(keepOn = true) },
                    onHide = {},
                    onDecline = { mapVm.answerUsageStats(keepOn = false) },
                    declineText = tr("Kikapcsolom", "Turn it off"),
                )
            }
            queued != null -> key(queued.id) {
                LaunchNoticeDialog(
                    notice = queued,
                    position = closedNotices + 1,
                    total = closedNotices + launchNotices.size,
                    canHide = !queued.showOnce,
                    onOk = { if (queued.showOnce) mapVm.hideNotice(queued.id) else mapVm.closeNotice(queued.id) },
                    onHide = { mapVm.hideNotice(queued.id) },
                    onAction = when (queued) {
                        is LaunchNotice.Christmas -> { { mapVm.acceptChristmasTheme(queued) } }
                        LaunchNotice.Language -> { { mapVm.acceptEnglish(context) } }
                        else -> null
                    },
                )
            }
            pendingUpdate != null -> UpdateDialog(
                release = pendingUpdate,
                onLater = mapVm::dismissUpdate,
                onSkip = { mapVm.skipUpdate(pendingUpdate) },
            )
        }
    }
}

private fun hu.szfvbus.data.model.StopGroup.toPlace() =
    hu.szfvbus.data.model.Place(name = name, lat = center.lat, lon = center.lon, stopGroup = name)
