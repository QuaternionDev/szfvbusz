package hu.szfvbus

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import hu.szfvbus.launcher.LauncherIcons
import hu.szfvbus.notify.AlertCheckWorker
import hu.szfvbus.notify.AlertNotifier
import hu.szfvbus.ui.StopRequest
import hu.szfvbus.ui.SzfvBusAppUi
import hu.szfvbus.widget.FavoritesWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class AppActivity : ComponentActivity() {
    /** A forgalmi változásokról szóló értesítésekre koppintások száma; mindegyik megnyitja a forgalmi híreket. */
    private val openAlertsRequests = MutableStateFlow(0)

    /** A widgetről megnyitott megálló, amíg a térkép meg nem nyitja. */
    private val openStopRequests = MutableStateFlow<StopRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIntent(intent)
            // Friss hírek azonnal, a következő időszakos ellenőrzés kivárása nélkül.
            AlertCheckWorker.runNow(this)
        }
        setContent { SzfvBusAppUi(openAlertsRequests, openStopRequests) }
    }

    override fun onStop() {
        super.onStop()
        // Az ikonváltás a háttérben történik, hogy a használt alias letiltása ne zárja be az alkalmazást.
        if (!isChangingConfigurations) {
            val container = (application as SzfvBusApp).container
            container.scope.launch { LauncherIcons.sync(applicationContext, container.prefs) }
            // A kedvencek közben változhattak.
            FavoritesWidget.refreshIfPlaced(applicationContext)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(AlertNotifier.EXTRA_OPEN_ALERTS, false) == true) {
            intent.removeExtra(AlertNotifier.EXTRA_OPEN_ALERTS)
            openAlertsRequests.value++
        }
        if (intent?.action == FavoritesWidget.ACTION_OPEN_STOP) {
            intent.getStringExtra(FavoritesWidget.EXTRA_STOP_NAME)?.let { name ->
                openStopRequests.value = StopRequest(name, intent.getStringExtra(FavoritesWidget.EXTRA_STOP_ID))
            }
            // Elforgatás után ne nyíljon meg újra.
            intent.action = null
        }
    }
}
