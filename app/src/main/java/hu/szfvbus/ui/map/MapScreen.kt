package hu.szfvbus.ui.map

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.NotificationAdd
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import hu.szfvbus.BuildConfig
import hu.szfvbus.R
import hu.szfvbus.data.AppIcon
import hu.szfvbus.data.ChristmasSeason
import hu.szfvbus.data.HolidayNotice
import hu.szfvbus.data.holidayNoticeFor
import hu.szfvbus.data.effectiveAppIcon
import hu.szfvbus.launcher.LauncherIcons
import hu.szfvbus.data.ColorTheme
import hu.szfvbus.data.effectiveColorTheme
import hu.szfvbus.data.passAppToOpen
import hu.szfvbus.data.ThemeMode
import hu.szfvbus.ui.theme.previewColor
import hu.szfvbus.data.model.GeoPoint
import hu.szfvbus.data.model.LegMode
import hu.szfvbus.data.model.Place
import hu.szfvbus.data.model.RidePhase
import hu.szfvbus.data.model.Stop
import hu.szfvbus.data.model.rideStatus
import hu.szfvbus.ride.RideAlerts
import hu.szfvbus.ride.RideService
import hu.szfvbus.ride.RideSession
import hu.szfvbus.ui.common.DebugBadge
import hu.szfvbus.ui.common.SantaHat
import hu.szfvbus.ui.common.isChristmasTheme
import hu.szfvbus.ui.common.DebugRed
import hu.szfvbus.ui.common.Load
import hu.szfvbus.ui.common.isDebugBuild
import hu.szfvbus.ui.common.rememberNow
import hu.szfvbus.ui.dev.devStatusText
import hu.szfvbus.ui.notice.CONTACT_EMAIL
import hu.szfvbus.ui.notice.LiveCoverageMark
import hu.szfvbus.ui.notice.PassMapButton
import hu.szfvbus.ui.notice.PassRideButton
import hu.szfvbus.ui.notice.TravelPassDialog
import hu.szfvbus.ui.notice.UNOFFICIAL_TITLE
import hu.szfvbus.util.DevClock
import hu.szfvbus.util.AppLanguage
import hu.szfvbus.util.Lang
import hu.szfvbus.util.tr
import kotlinx.coroutines.launch
import hu.szfvbus.util.TimeUtil
import hu.szfvbus.ui.watch.WatchDraft
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    vm: MapViewModel,
    active: Boolean,
    darkTheme: Boolean,
    onOpenSearch: () -> Unit,
    onOpenTimetable: (groupName: String, routeId: String?) -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenDev: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenWatches: (WatchDraft?) -> Unit,
    onLiveCoverageInfo: () -> Unit,
    onPayAndGoInfo: () -> Unit,
    onPlanFrom: (Place) -> Unit,
    onPlanTo: (Place) -> Unit,
    onRequestLocation: () -> Unit,
) {
    val network by vm.network.collectAsStateWithLifecycle()
    val vehicles by vm.vehicles.collectAsStateWithLifecycle()
    val updatedAt by vm.vehiclesUpdatedAt.collectAsStateWithLifecycle()
    val vehicleError by vm.vehicleError.collectAsStateWithLifecycle()
    val holidayHidden by vm.holidayHidden.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val departures by vm.departures.collectAsStateWithLifecycle()
    val trip by vm.trip.collectAsStateWithLifecycle()
    val route by vm.route.collectAsStateWithLifecycle()
    val direction by vm.direction.collectAsStateWithLifecycle()
    val follow by vm.follow.collectAsStateWithLifecycle()
    val myLocation by vm.myLocation.collectAsStateWithLifecycle()
    val myFix by vm.myFix.collectAsStateWithLifecycle()
    val overlay by vm.overlay.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val alightStopId by vm.alightStopId.collectAsStateWithLifecycle()
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    // Gyorsított fejlesztői időben sűrűbben, hogy az utazás egyik szakasza se maradjon ki.
    val now = rememberNow((5_000 / DevClock.speed).toLong().coerceAtLeast(500))
    val context = LocalContext.current

    val rideInfo = (selection as? Selection.Ride)?.let { sel ->
        val details = (trip as? Load.Success)?.data?.takeIf { it.tripId == sel.tripId && it.stops.isNotEmpty() }
            ?: return@let null
        val vehicle = vm.findVehicle(sel.tripId, sel.vehicleId).takeIf { vehicles.isNotEmpty() }
        val boardName = (network as? Load.Success)?.data?.stops?.get(sel.boardStopId)?.name
        val board = details.indexOfStop(sel.boardStopId, boardName) ?: 0
        val alight = alightStopId?.let { details.indexOfStop(it, null) }?.takeIf { it > board }
        val next = details.nextStopIndex(now, vehicle?.nextStopName)
        RideInfo(details, vehicle, board, alight, rideStatus(details, board, alight, next))
    }
    val ridePhase = rideInfo?.status?.phase
    // A rezgésről a háttérszolgáltatás is gondoskodik; amelyik előbb észleli, az szól, a másik már nem.
    LaunchedEffect(ridePhase, rideInfo?.status?.targetIndex) {
        val info = rideInfo ?: return@LaunchedEffect
        if (ridePhase == RidePhase.ALIGHT_NEXT && RideSession.claimAlert(info.trip.tripId, info.status.targetIndex)) {
            RideAlerts.vibrate(context)
        }
    }
    // Utazás közben előtérszolgáltatás figyeli a járatot, hogy appváltás és lezárt képernyő mellett is
    // szóljon a leszállás előtt. Android 13-tól az értesítéséhez engedély kell; ha nincs, a rezgés úgy is működik.
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val ridingTrip = (selection as? Selection.Ride)?.tripId
    LaunchedEffect(ridingTrip) {
        if (ridingTrip == null) return@LaunchedEffect
        RideService.start(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Felszállás után a kamera a busz helyett az utast követi, navigációs nézetben.
    val boarded = ridePhase != null && ridePhase != RidePhase.WAITING
    LaunchedEffect(boarded) { vm.setRideBoarded(boarded) }
    // Utazás közben a kijelző ébren marad, mint egy navigációs alkalmazásban.
    val view = LocalView.current
    val riding = selection is Selection.Ride
    DisposableEffect(riding) {
        view.keepScreenOn = riding
        onDispose { view.keepScreenOn = false }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(active) {
        if (active) lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.runWhileVisible() }
    }

    // Az utazás csak a „Leszállok” gombbal ér véget.
    BackHandler(enabled = active && selection != Selection.None && !riding) { vm.clearSelection() }

    val sheetState = rememberStandardBottomSheetState(
        initialValue = SheetValue.PartiallyExpanded,
        skipHiddenState = true,
    )
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
    var controller by remember { mutableStateOf<MapController?>(null) }
    var longPressPoint by remember { mutableStateOf<GeoPoint?>(null) }
    var showAbout by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }
    var showPass by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val toggleSheet: () -> Unit = {
        scope.launch {
            if (sheetState.currentValue == SheetValue.Expanded) sheetState.partialExpand() else sheetState.expand()
        }
    }

    // Új kijelölésnél a panel a kezdő magasságán nyílik.
    LaunchedEffect(selection) {
        if (sheetState.currentValue == SheetValue.Expanded) sheetState.partialExpand()
    }
    // Utazás közben a vissza gomb csak a felhúzott panelt engedi le.
    BackHandler(enabled = active && riding && sheetState.currentValue == SheetValue.Expanded) {
        scope.launch { sheetState.partialExpand() }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenHeight = maxHeight
        val screenHeightPx = constraints.maxHeight
        // Utazás közben nincs alsó navigációs sáv, ezért a panel a rendszer sávja fölött áll meg.
        val peekHeight = when {
            riding -> RideSheetPeek + with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
            selection == Selection.None -> 200.dp
            else -> screenHeight * 0.42f
        }
        val peekPx = with(density) { peekHeight.roundToPx() }
        val statusBarTop = WindowInsets.statusBars.getTop(density)
        val topBarPx = statusBarTop + with(density) { 72.dp.roundToPx() }
        // A kamera azért mozdul, mert valamit kijelöltek, ezért helyet hagy a kijelölt állapot paneljének;
        // utazás közben csak az alacsony sávnak.
        val cameraPaddingPx by rememberUpdatedState(
            if (riding) peekPx + with(density) { 24.dp.roundToPx() } else with(density) { (screenHeight * 0.42f).roundToPx() },
        )
        // A navigációs nézetben az utas a képernyő alsó részén van, előtte látszik az út.
        val navigationTopPx by rememberUpdatedState((screenHeightPx * 0.6f).roundToInt())
        // Az utazási kártya magasabb a keresősávnál; a valódi magassága a kirajzolás után derül ki.
        var rideBannerPx by remember { mutableIntStateOf(0) }
        val rideTopPx = rideBannerPx.takeIf { it > 0 } ?: (statusBarTop + with(density) { 190.dp.roundToPx() })
        val fitTopPx by rememberUpdatedState(if (riding) rideTopPx else topBarPx)
        // A navigációs járműkövetésnél a busz a kártya és az alsó sáv közötti rész közepén van.
        val followTopPx by rememberUpdatedState(if (riding) rideTopPx else 0)
        LaunchedEffect(controller, rideTopPx) { controller?.updateNavigationTopPadding(rideTopPx) }

        // A térkép eseményeinek bekötése a nézetmodellbe.
        LaunchedEffect(controller) {
            val c = controller ?: return@LaunchedEffect
            c.onVehicleClick = { if (vm.selection.value !is Selection.Ride) vm.selectVehicle(it) }
            c.onStopClick = { if (vm.selection.value !is Selection.Ride) vm.selectStop(it) }
            c.onEmptyClick = { }
            c.onLongClick = { longPressPoint = it }
            c.onUserGesture = { vm.stopFollowing() }
        }
        LaunchedEffect(controller, network) {
            val net = (network as? Load.Success)?.data ?: return@LaunchedEffect
            controller?.setStops(net.stops.values)
        }
        val selectedVehicleId = when (val sel = selection) {
            is Selection.Trip -> vm.findVehicle(sel)?.id
            is Selection.Ride -> vm.findVehicle(sel.tripId, sel.vehicleId)?.id
            else -> null
        }
        val shownVehicles = remember(vehicles, selection, selectedVehicleId) {
            when (val sel = selection) {
                is Selection.Line -> vehicles.filter { it.routeId == sel.routeId }
                // Tervezett útvonalnál csak az útvonal járatain közlekedő buszok látszanak, a többi
                // eltakarná a vonalat és a megállókat.
                is Selection.Route -> {
                    val tripIds = sel.itinerary.transitLegs.mapNotNullTo(HashSet()) { it.tripId }
                    vehicles.filter { it.tripId in tripIds }
                }
                // Egy járatnál (és utazás közben) csak a saját busza látszik, hogy könnyű legyen követni;
                // ha a busz nem látszik élőben, egy sem.
                is Selection.Trip, is Selection.Ride -> vehicles.filter { it.id == selectedVehicleId }
                else -> vehicles
            }
        }
        LaunchedEffect(controller, shownVehicles, selectedVehicleId) {
            controller?.setVehicles(shownVehicles, vehicleColors(shownVehicles), selectedVehicleId)
        }
        LaunchedEffect(controller, overlay) { controller?.setOverlay(overlay) }
        LaunchedEffect(controller, myFix, boarded) { controller?.setMyLocation(myFix, arrow = boarded) }
        LaunchedEffect(controller) {
            val c = controller ?: return@LaunchedEffect
            vm.camera.collect { cmd ->
                when (cmd) {
                    is CameraCommand.Center -> c.moveTo(cmd.point, cmd.zoom, cameraPaddingPx)
                    is CameraCommand.Fit -> c.fit(cmd.points, cameraPaddingPx, fitTopPx)
                    is CameraCommand.Follow -> c.follow(
                        cmd.vehicleId,
                        cameraPaddingPx,
                        cmd.navigation,
                        if (cmd.navigation) followTopPx else 0,
                    )
                    CameraCommand.FollowLocation -> c.followLocation(cameraPaddingPx, navigationTopPx)
                    CameraCommand.ResetTilt -> c.resetTilt()
                }
            }
        }

        BottomSheetScaffold(
            scaffoldState = scaffoldState,
            sheetPeekHeight = peekHeight,
            sheetShadowElevation = 8.dp,
            sheetDragHandle = if (riding) { { RideDragHandle() } } else { { BottomSheetDefaults.DragHandle() } },
            sheetContent = {
                Box(Modifier.fillMaxWidth().height(screenHeight * 0.88f)) {
                    SheetContent(
                        vm = vm,
                        selection = selection,
                        network = network,
                        vehicles = vehicles,
                        updatedAt = updatedAt,
                        vehicleError = vehicleError,
                        departures = departures,
                        trip = trip,
                        route = route,
                        direction = direction,
                        follow = follow,
                        favoriteStops = prefs.favoriteStops,
                        favoriteDirections = prefs.favoriteDirections,
                        favoriteLines = prefs.favoriteLines,
                        rideInfo = rideInfo,
                        // Felszállás előtt a buszt, utána az utas helyzetét lehet követni.
                        canFollowRide = rideInfo?.vehicle != null || (boarded && myLocation != null),
                        alerts = alerts,
                        now = now,
                        onOpenTimetable = onOpenTimetable,
                        onPayAndGoInfo = onPayAndGoInfo,
                        onOpenWatches = onOpenWatches,
                        onToggleSheet = toggleSheet,
                    )
                }
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                TransitMap(
                    darkTheme = darkTheme,
                    topInset = with(density) { topBarPx.toDp() },
                    onController = { controller = it },
                    modifier = Modifier.fillMaxSize(),
                )

                if (riding) {
                    if (rideInfo != null) RideBanner(rideInfo, now, Modifier.onSizeChanged { rideBannerPx = it.height })
                } else {
                    TopBar(
                        showIntercity = prefs.showIntercity,
                        notifyAlerts = prefs.notifyAlerts,
                        checkUpdates = prefs.checkUpdates,
                        usageStats = prefs.usageStats,
                        devMode = prefs.devMode,
                        // Minden óraütéskor újraolvasva.
                        devStatus = if (prefs.devMode && now > 0) devStatusText() else null,
                        offline = vehicleError != null,
                        // Az óraütések miatt éjfélkor magától a következő napra vált.
                        holiday = holidayNoticeFor(TimeUtil.today())?.takeIf { !holidayHidden },
                        onCloseHoliday = vm::hideHoliday,
                        onSearch = onOpenSearch,
                        onToggleIntercity = { vm.setShowIntercity(!prefs.showIntercity) },
                        onToggleNotify = { vm.setNotifyAlerts(!prefs.notifyAlerts) },
                        onToggleUpdates = { vm.setCheckUpdates(!prefs.checkUpdates) },
                        onToggleUsageStats = { vm.setUsageStats(!prefs.usageStats) },
                        onAlerts = onOpenAlerts,
                        onTheme = { showTheme = true },
                        onLanguage = { showLanguage = true },
                        onPass = { showPass = true },
                        onWatches = { onOpenWatches(null) },
                        onDev = onOpenDev,
                        onChangelog = onOpenChangelog,
                        onAbout = { showAbout = true },
                    )
                }

                // A lebegő gombok közvetlenül a panel fölött úsznak.
                val sheetTop = runCatching { sheetState.requireOffset() }.getOrNull()
                val fabSize = with(density) { 48.dp.roundToPx() }
                val margin = with(density) { 12.dp.roundToPx() }
                val sheetTopPx = sheetTop?.roundToInt() ?: (screenHeightPx - peekPx)
                if (sheetTopPx > screenHeightPx * 0.35f) {
                    // Szemben a saját helyzet gombjával: a bérlet gombja (ha van elektronikus bérlet) a sarokban,
                    // mellette a jel, hogy nem minden busz követhető élőben.
                    val passApp = prefs.passAppToOpen
                    Row(
                        Modifier
                            .align(Alignment.TopStart)
                            .offset { IntOffset(if (passApp != null) margin else margin / 2, sheetTopPx - fabSize - margin) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (passApp != null) {
                            // Utazás közben feliratos, hogy ellenőrzéskor könnyű legyen megtalálni.
                            if (riding) PassRideButton(passApp) else PassMapButton(passApp)
                        }
                        LiveCoverageMark(onClick = onLiveCoverageInfo)
                    }
                    Column(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset { IntOffset(-margin, sheetTopPx - fabSize - margin) },
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                if (!vm.centerOnMyLocation()) onRequestLocation()
                            },
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = tr("Saját helyzet", "My location"))
                        }
                    }
                }
            }
        }
    }

    longPressPoint?.let { point ->
        AlertDialog(
            onDismissRequest = { longPressPoint = null },
            title = { Text(tr("Útvonaltervezés", "Route planning")) },
            text = { Text(tr("Mi legyen a kijelölt pont?", "What should the selected point be?")) },
            confirmButton = {
                TextButton(onClick = {
                    longPressPoint = null
                    onPlanTo(Place(tr("Kijelölt pont", "Selected point"), point.lat, point.lon))
                }) { Text(tr("Útvonal ide", "Route here")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    longPressPoint = null
                    onPlanFrom(Place(tr("Kijelölt pont", "Selected point"), point.lat, point.lon))
                }) { Text(tr("Útvonal innen", "Route from here")) }
            },
            icon = { Icon(Icons.Default.TripOrigin, contentDescription = null) },
        )
    }

    if (showPass) {
        TravelPassDialog(
            position = 1,
            total = 1,
            fromMenu = true,
            currentType = prefs.passType,
            currentApp = prefs.passApp,
            onDone = { type, app ->
                showPass = false
                vm.setPass(type, app)
            },
            onDismiss = { showPass = false },
        )
    }

    if (showTheme) {
        AlertDialog(
            onDismissRequest = { showTheme = false },
            title = { Text(tr("Téma", "Theme")) },
            icon = { Icon(Icons.Default.Palette, contentDescription = null) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.setThemeMode(mode)
                                    showTheme = false
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = prefs.themeMode == mode, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Text(
                        tr("Színvilág", "Colour scheme"),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                    )
                    // A karácsonyi téma csak a szezonban választható.
                    val christmas = ChristmasSeason.isActive()
                    val selectedTheme = prefs.effectiveColorTheme(christmas)
                    ColorTheme.entries.filter { it != ColorTheme.CHRISTMAS || christmas }.forEach { theme ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.setColorTheme(theme)
                                    // A karácsonyi témánál bezárul, hogy a hóesés látsszon.
                                    if (theme == ColorTheme.CHRISTMAS) showTheme = false
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selectedTheme == theme, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(theme.previewColor(darkTheme)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(theme.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    theme.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    AppIconPicker(
                        selected = prefs.effectiveAppIcon(isDebugBuild, christmas),
                        icons = AppIcon.available(isDebugBuild, christmas),
                        onSelect = vm::setAppIcon,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showTheme = false }) { Text(tr("Bezárás", "Close")) } },
        )
    }

    if (showLanguage) {
        AlertDialog(
            onDismissRequest = { showLanguage = false },
            title = { Text("Nyelv · Language") },
            icon = { Icon(Icons.Default.Translate, contentDescription = null) },
            text = {
                Column {
                    AppLanguage.entries.forEach { language ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLanguage = false
                                    Lang.set(context, language)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = Lang.current == language, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(language.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLanguage = false }) { Text(tr("Bezárás", "Close")) } },
        )
    }

    if (showAbout) {
        // Mint magában az Androidban: hét koppintás a verziószámra bekapcsolja a fejlesztői módot.
        var versionTaps by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text(if (isDebugBuild) "SzfvBusz Debug" else "SzfvBusz") },
            icon = { Icon(Icons.Default.DirectionsBus, contentDescription = null) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (isDebugBuild) {
                        Text(
                            tr("Ez egy fejlesztői (debug) build, nem a kiadott verzió.", "This is a development (debug) build, not the released version."),
                            color = DebugRed,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    Text(
                        tr("Verzió", "Version") + ": v${BuildConfig.VERSION_NAME}" + if (isDebugBuild) " (debug)" else "",
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            versionTaps++
                            val left = DEV_MODE_TAPS - versionTaps
                            when {
                                prefs.devMode -> toast(context, tr("A fejlesztői mód már be van kapcsolva", "Developer mode is already on"))
                                left == 0 -> {
                                    vm.setDevMode(true)
                                    toast(context, tr("Fejlesztői mód bekapcsolva – a menüben találod", "Developer mode is on – find it in the menu"))
                                }
                                left in 1..3 -> toast(context, tr("Még $left koppintás a fejlesztői módhoz", "$left more taps to developer mode"))
                            }
                        },
                    )
                    AboutText()
                }
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text(tr("Rendben", "OK")) } },
            dismissButton = {
                TextButton(onClick = {
                    showAbout = false
                    onOpenChangelog()
                }) { Text(tr("Változásnapló", "Changelog")) }
            },
        )
    }
}

private const val DEV_MODE_TAPS = 7

/** Az indítóikon választója a Téma ablakban, az ikonok képével. */
@Composable
private fun AppIconPicker(selected: AppIcon, icons: List<AppIcon>, onSelect: (AppIcon) -> Unit) {
    val context = LocalContext.current
    // A kezdőképernyőn látható ikon az ablak megnyitásakor; a váltás csak a háttérbe lépéskor történik meg.
    val shown = remember { LauncherIcons.current(context) }
    Text(
        tr("Alkalmazásikon", "App icon"),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
    icons.forEach { icon ->
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onSelect(icon) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected == icon, onClick = null)
            Spacer(Modifier.width(12.dp))
            AppIconImage(icon, Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(icon.label, style = MaterialTheme.typography.bodyLarge)
                Text(
                    icon.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (selected != shown) {
        Text(
            tr(
                "Az új ikon akkor jelenik meg, amikor kilépsz az alkalmazásból. Egyes telefonokon a kezdőképernyőre " +
                    "kitett ikon ilyenkor eltűnik: tedd ki újra az alkalmazások listájából.",
                "The new icon appears when you leave the app. On some phones the icon on the home screen disappears " +
                    "at that point: add it again from the app list.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun AppIconImage(icon: AppIcon, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { 32.dp.roundToPx() }
    val bitmap = remember(icon) { LauncherIcons.drawable(context, icon)?.toBitmap(sizePx, sizePx)?.asImageBitmap() }
    if (bitmap != null) Image(bitmap, contentDescription = null, modifier = modifier) else Spacer(modifier)
}

/** Az alkalmazás forráskódja. */
private const val SOURCE_URL = "https://github.com/QuaternionDev/szfvbusz"

private var lastToast: Toast? = null

private fun toast(context: android.content.Context, text: String) {
    lastToast?.cancel()
    lastToast = Toast.makeText(context, text, Toast.LENGTH_SHORT).also { it.show() }
}

@Composable
private fun AboutText() {
    val context = LocalContext.current
    Text(
        tr(
            "Készítette: QuaternionDev\n\nAndroid alkalmazás Székesfehérvár helyi buszközlekedéséhez.",
            "Made by QuaternionDev\n\nAndroid app for the local buses of Székesfehérvár.",
        ),
    )
    Spacer(Modifier.height(12.dp))
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(12.dp)) {
            Text(UNOFFICIAL_TITLE, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                tr(
                    "Független projekt: nem a MÁV-csoport vagy a Volánbusz terméke, és nem áll kapcsolatban " +
                        "velük. A pontos információkért lásd a MÁV-csoport oldalait.",
                    "An independent project: not a product of MÁV Group or Volánbusz, and not affiliated with " +
                        "them. For authoritative information, see the MÁV Group websites.",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(tr("Kapcsolat", "Contact"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Text(
        tr("Hibajelzés, kérdés, vagy ha az alkalmazás a jogait sérti:", "Bug reports, questions, or if the app infringes your rights:"),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        CONTACT_EMAIL,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$CONTACT_EMAIL"))) }
            }
            .padding(vertical = 6.dp),
    )
    Spacer(Modifier.height(4.dp))
    OutlinedButton(
        onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL))) } },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(painterResource(R.drawable.ic_github), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(tr("Forráskód a GitHubon", "Source code on GitHub"))
    }
    Spacer(Modifier.height(12.dp))
    Text(
        tr(
            "Menetrend és járműadatok: MÁV-csoport (MÁV Plusz utazástervező). " +
                "Térkép: OpenFreeMap, © OpenMapTiles, © OpenStreetMap közreműködők. " +
                "Címkeresés: Photon (komoot).\n\n" +
                "Forgalmi változások: MÁVINFORM (mavcsoport.hu).\n\n" +
                "Névtelen statisztika: naponta legfeljebb egy jelzés a platformmal és a verziószámmal, azonosító és " +
                "helyadat nélkül. A menü Névtelen statisztika pontjában kikapcsolható.",
            "Timetable and vehicle data: MÁV Group (MÁV Plusz journey planner). " +
                "Map: OpenFreeMap, © OpenMapTiles, © OpenStreetMap contributors. " +
                "Address search: Photon (komoot).\n\n" +
                "Service changes: MÁVINFORM (mavcsoport.hu).\n\n" +
                "Anonymous statistics: at most one signal a day with the platform and the version number, without " +
                "an identifier or location. It can be turned off in the menu under Anonymous statistics.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TopBar(
    showIntercity: Boolean,
    notifyAlerts: Boolean,
    checkUpdates: Boolean,
    usageStats: Boolean,
    devMode: Boolean,
    devStatus: String?,
    offline: Boolean,
    holiday: HolidayNotice?,
    onCloseHoliday: () -> Unit,
    onSearch: () -> Unit,
    onToggleIntercity: () -> Unit,
    onToggleNotify: () -> Unit,
    onToggleUpdates: () -> Unit,
    onToggleUsageStats: () -> Unit,
    onAlerts: () -> Unit,
    onTheme: () -> Unit,
    onLanguage: () -> Unit,
    onPass: () -> Unit,
    onWatches: () -> Unit,
    onDev: () -> Unit,
    onChangelog: () -> Unit,
    onAbout: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    shadowElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().height(52.dp).clickable(onClick = onSearch),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Search, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            tr("Megálló vagy vonal keresése", "Search stops or lines"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isDebugBuild) {
                            Spacer(Modifier.width(8.dp))
                            DebugBadge()
                        }
                    }
                }
                // Karácsonyi témában mikulássapka ül a keresősáv bal sarkán.
                if (isChristmasTheme) {
                    SantaHat(Modifier.offset(x = (-2).dp, y = (-15).dp).rotate(-18f).size(width = 30.dp, height = 27.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            Box {
                Surface(
                    shape = CircleShape,
                    shadowElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(52.dp),
                ) {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.Layers, contentDescription = tr("Beállítások", "Settings"))
                    }
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("Helyközi buszok mutatása", "Show intercity buses")) },
                        leadingIcon = { Checkbox(checked = showIntercity, onCheckedChange = null) },
                        onClick = {
                            menuOpen = false
                            onToggleIntercity()
                        },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(tr("Forgalmi hírek", "Service news")) },
                        leadingIcon = { Icon(Icons.Default.NotificationsActive, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onAlerts()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Értesítés új változásról", "Notify about new changes")) },
                        leadingIcon = { Checkbox(checked = notifyAlerts, onCheckedChange = null) },
                        onClick = {
                            menuOpen = false
                            onToggleNotify()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Új verzió keresése", "Check for updates")) },
                        leadingIcon = { Checkbox(checked = checkUpdates, onCheckedChange = null) },
                        onClick = {
                            menuOpen = false
                            onToggleUpdates()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Névtelen statisztika", "Anonymous statistics")) },
                        leadingIcon = { Checkbox(checked = usageStats, onCheckedChange = null) },
                        onClick = {
                            menuOpen = false
                            onToggleUsageStats()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Egyéni értesítések", "Custom notifications")) },
                        leadingIcon = { Icon(Icons.Default.NotificationAdd, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onWatches()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Bérlet", "Travel pass")) },
                        leadingIcon = { Icon(Icons.Default.ConfirmationNumber, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onPass()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Téma", "Theme")) },
                        leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onTheme()
                        },
                    )
                    // Mindkét nyelven, hogy az is megtalálja, aki a másikat nem érti.
                    DropdownMenuItem(
                        text = { Text("Nyelv · Language") },
                        leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onLanguage()
                        },
                    )
                    if (devMode) {
                        DropdownMenuItem(
                            text = { Text(tr("Fejlesztői mód", "Developer mode")) },
                            leadingIcon = { Icon(Icons.Default.BugReport, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onDev()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(tr("Változásnapló", "Changelog")) },
                        leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onChangelog()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Névjegy", "About")) },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onAbout()
                        },
                    )
                }
            }
        }
        if (holiday != null) {
            HolidayBanner(holiday, onClose = onCloseHoliday, Modifier.padding(top = 8.dp))
        }
        if (devStatus != null) {
            Surface(
                onClick = onDev,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tr("TESZT", "TEST") + " · $devStatus",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (offline) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Nincs kapcsolat, újrapróbálkozás…", "No connection, retrying…"), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun SheetContent(
    vm: MapViewModel,
    selection: Selection,
    network: Load<hu.szfvbus.data.model.Network>,
    vehicles: List<hu.szfvbus.data.model.Vehicle>,
    updatedAt: Long?,
    vehicleError: String?,
    departures: Load<List<hu.szfvbus.data.model.Departure>>,
    trip: Load<hu.szfvbus.data.model.TripDetails>,
    route: Load<hu.szfvbus.data.model.RouteDetails>,
    direction: Int,
    follow: Boolean,
    favoriteStops: Set<String>,
    favoriteDirections: Set<String>,
    favoriteLines: Set<String>,
    rideInfo: RideInfo?,
    canFollowRide: Boolean,
    alerts: List<hu.szfvbus.data.model.Alert>,
    now: Long,
    onOpenTimetable: (groupName: String, routeId: String?) -> Unit,
    onPayAndGoInfo: () -> Unit,
    onOpenWatches: (WatchDraft?) -> Unit,
    onToggleSheet: () -> Unit,
) {
    val net = (network as? Load.Success)?.data
    val payAndGoTrips by vm.payAndGoTrips.collectAsStateWithLifecycle()
    when (selection) {
        Selection.None -> OverviewPanel(
            network = network,
            vehicles = vehicles,
            updatedAt = updatedAt,
            error = vehicleError,
            onLineClick = vm::selectLine,
            onRetryNetwork = { vm.loadNetwork(force = true) },
        )
        is Selection.StopGroup -> StopPanel(
            group = net?.group(selection.name),
            stops = net?.stops.orEmpty(),
            firstStopId = selection.stopId,
            departures = departures,
            isFavorite = selection.name in favoriteStops,
            favoriteDirections = favoriteDirections,
            payAndGoTrips = payAndGoTrips,
            now = now,
            onFavorite = { vm.toggleFavoriteStop(selection.name) },
            onFavoriteDirection = vm::toggleFavoriteDirection,
            onTimetable = { onOpenTimetable(selection.name, null) },
            onDepartureClick = { vm.selectTrip(it.tripId, it.serviceDay, it.stopId) },
            onBoard = vm::startRide,
            onClose = vm::clearSelection,
            onRetry = vm::retrySelection,
        )
        is Selection.Trip -> TripPanel(
            trip = trip,
            vehicle = vm.findVehicle(selection).takeIf { vehicles.isNotEmpty() },
            alerts = alerts,
            follow = follow,
            now = now,
            onFollow = vm::toggleFollow,
            onPayAndGoInfo = onPayAndGoInfo,
            onStopClick = vm::selectStop,
            onLineClick = vm::selectLine,
            onWatch = { details ->
                val stopName = selection.stopId?.let { (network as? Load.Success)?.data?.stops?.get(it)?.name }
                WatchDraft.fromTrip(details, selection.serviceDate, selection.stopId, stopName, TimeUtil.nowSec())
                    ?.let(onOpenWatches)
            },
            onClose = vm::clearSelection,
            onRetry = vm::retrySelection,
        )
        is Selection.Line -> LinePanel(
            route = route,
            alerts = alerts,
            direction = direction,
            vehiclesOnLine = vehicles.count { it.routeId == selection.routeId },
            isFavorite = selection.routeId in favoriteLines,
            onDirection = vm::setDirection,
            onFavorite = { vm.toggleFavoriteLine(selection.routeId) },
            onStopClick = { stop: Stop -> onOpenTimetable(stop.name, selection.routeId) },
            onClose = vm::clearSelection,
            onRetry = vm::retrySelection,
        )
        is Selection.Route -> ItineraryPanel(
            itinerary = selection.itinerary,
            onLegClick = { leg ->
                if (leg.mode != LegMode.WALK && leg.tripId != null) vm.selectTrip(leg.tripId, leg.serviceDay)
            },
            onClose = vm::clearSelection,
        )
        is Selection.Ride -> RidePanel(
            trip = trip,
            info = rideInfo,
            alerts = alerts,
            follow = follow,
            canFollow = canFollowRide,
            now = now,
            onFollow = vm::toggleFollow,
            onPayAndGoInfo = onPayAndGoInfo,
            onAlightStop = vm::setAlightStop,
            onEnd = vm::endRide,
            onRetry = vm::retrySelection,
            onToggleSheet = onToggleSheet,
        )
    }
}
