package hu.szfvbus.ride

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import hu.szfvbus.AppActivity
import hu.szfvbus.BuildConfig
import hu.szfvbus.R
import hu.szfvbus.util.tr

/** Az utazás értesítései és a leszállás előtti rezgés. */
object RideAlerts {
    /** Az utazás állandó, csendes értesítése, amíg a szolgáltatás fut. */
    const val CHANNEL_RIDE = "ride"

    /** A leszállás előtti, felugró figyelmeztetés. */
    private const val CHANNEL_ALIGHT = "ride_alight"

    const val ONGOING_ID = 100
    private const val ALIGHT_ID = 101

    private const val ORANGE = 0xFFE65100.toInt()
    private const val BLUE = 0xFF0D5C91.toInt()

    private val PATTERN = longArrayOf(0, 350, 150, 350, 150, 600)

    fun canNotify(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val ride = NotificationChannel(CHANNEL_RIDE, tr("Utazás", "Ride"), NotificationManager.IMPORTANCE_LOW).apply {
            description = tr("A Felszállok használata közben: a következő megálló és a leszállás", "While using Board: the next stop and getting off")
            setShowBadge(false)
        }
        // A rezgést maga az alkalmazás adja ébresztőként, hogy néma módban és energiatakarékosan is érezhető legyen.
        val alight = NotificationChannel(CHANNEL_ALIGHT, tr("Leszállás", "Getting off"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = tr("Figyelmeztetés a leszállási megálló előtt", "Alert before the stop where you get off")
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannels(listOf(ride, alight))
    }

    /** Megnyitja az alkalmazást az utazásnál. */
    fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, AppActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Az utazás állandó értesítése, a „Leszállok” gombbal. */
    fun ongoing(context: Context, title: String, text: String, alightSoon: Boolean): Notification =
        NotificationCompat.Builder(context, CHANNEL_RIDE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(if (alightSoon) ORANGE else BLUE)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, tr("Leszállok", "Get off"), RideService.endIntent(context))
            .apply { if (BuildConfig.DEBUG) setSubText("Debug build") }
            .build()

    /**
     * Szól, hogy a következő megállónál le kell szállni: rezeg, és ha a térkép nem látszik, felugró
     * értesítést is küld.
     */
    fun alertAlight(context: Context, title: String, text: String) {
        vibrate(context)
        if (RideSession.mapVisible || !canNotify(context)) return
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ALIGHT)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ORANGE)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setTimeoutAfter(ALIGHT_TIMEOUT_MS)
            .apply { if (BuildConfig.DEBUG) setSubText("Debug build") }
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ALIGHT_ID, notification)
        } catch (_: SecurityException) {
            // Az engedélyt időközben visszavonták; a rezgés így is megvan.
        }
    }

    fun cancelAlight(context: Context) {
        NotificationManagerCompat.from(context).cancel(ALIGHT_ID)
    }

    /**
     * Jól érezhető rezgés a leszállási megálló előtt. Ébresztőként rezeg, mert a rendszer a háttérben, néma
     * módban és energiatakarékos módban is csak ezt nem nyomja el.
     */
    @Suppress("DEPRECATION")
    fun vibrate(context: Context) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        } ?: return
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(PATTERN, -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private const val ALIGHT_TIMEOUT_MS = 10 * 60 * 1000L
}
