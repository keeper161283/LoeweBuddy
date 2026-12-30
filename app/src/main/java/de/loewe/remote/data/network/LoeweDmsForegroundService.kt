package de.loewe.remote.data.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import de.loewe.remote.MainActivity
import de.loewe.remote.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android Foreground Service, der den eingebauten DLNA-Medienserver (DMS) auch bei
 * ausgeschaltetem Display zuverlässig im Hintergrund am Laufen hält.
 *
 * Hält aktiv `PARTIAL_WAKE_LOCK`, `WifiLock` (`LOW_LATENCY`) sowie `MulticastLock`,
 * damit Androids App-Freezer (z. B. Samsung One UI `FreecessHandler`) weder Sockets noch
 * SSDP-Multicast beim Abschalten des Displays einfriert.
 */
class LoeweDmsForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Log.i(TAG, "Stop action received – stopping DMS Foreground Service")
            onStopRequested?.invoke()
            LocalDlnaMediaServer.getInstanceIfCreated()?.stopInternalOnly()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val server = LocalDlnaMediaServer.getInstance(applicationContext)
        val serverName = intent?.getStringExtra(EXTRA_SERVER_NAME).orEmpty()
            .ifBlank { server.serverDisplayName }
        val itemCount = intent?.getIntExtra(EXTRA_ITEM_COUNT, server.sharedItems.size)
            ?: server.sharedItems.size

        ensureNotificationChannel()
        val notification = buildNotification(serverName, itemCount)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            _isRunning.value = true
            Log.i(TAG, "DMS Foreground Service active: name=$serverName items=$itemCount")
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed: ${e.message}", e)
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        acquireLocks()
        // Sicherstellen, dass der HTTP/SSDP-Server aktiv läuft (auch nach Prozess-Neustart durch START_STICKY)
        if (!server.isRunning) {
            server.startSocketsOnly()
        } else {
            server.announceSsdpNow()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        Log.i(TAG, "DMS Foreground Service destroyed")
        _isRunning.value = false
        releaseLocks()
        super.onDestroy()
    }

    private fun acquireLocks() {
        if (wakeLock?.isHeld != true) {
            runCatching {
                val pm = getSystemService(POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LoeweBuddy:DmsWakeLock")?.apply {
                    setReferenceCounted(false)
                    acquire(8 * 60 * 60 * 1000L) // bis zu 8 Stunden bei langen Filmabenden
                }
            }.onFailure { Log.w(TAG, "WakeLock acquire failed: ${it.message}") }
        }
        if (wifiLock?.isHeld != true) {
            runCatching {
                val wm = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "LoeweBuddy:DmsWifiLock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.onFailure { Log.w(TAG, "WifiLock acquire failed: ${it.message}") }
        }
        if (multicastLock?.isHeld != true) {
            runCatching {
                val wm = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager
                multicastLock = wm?.createMulticastLock("LoeweBuddy:DmsServiceMulticast")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.onFailure { Log.w(TAG, "MulticastLock acquire failed: ${it.message}") }
        }
    }

    private fun releaseLocks() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }
        runCatching { multicastLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
        wifiLock = null
        multicastLock = null
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Loewe Buddy DLNA-Medienserver",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Hält freigegebene Medien auch bei ausgeschaltetem Display im Heimnetz verfügbar."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(serverName: String, itemCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, LoeweDmsForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val subtitle = if (itemCount > 0) {
            "$serverName · $itemCount Medium/Medien aktiv (Display-aus bereit)"
        } else {
            "$serverName · aktiv im Heimnetz (Display kann ausgeschaltet werden)"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dms_notification)
            .setContentTitle("DLNA-Medienserver läuft")
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, "Stoppen", stopPending)
            .build()
    }

    companion object {
        private const val TAG = "LoeweDmsFgs"
        private const val CHANNEL_ID = "loewe_buddy_dms_channel"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_STOP = "de.loewe.remote.action.STOP_DMS"
        private const val EXTRA_SERVER_NAME = "extra_server_name"
        private const val EXTRA_ITEM_COUNT = "extra_item_count"

        private val _isRunning = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunning.asStateFlow()

        @Volatile
        var onStopRequested: (() -> Unit)? = null

        fun start(context: Context, serverName: String, itemCount: Int): Boolean =
            runCatching {
                val intent = Intent(context.applicationContext, LoeweDmsForegroundService::class.java).apply {
                    putExtra(EXTRA_SERVER_NAME, serverName)
                    putExtra(EXTRA_ITEM_COUNT, itemCount)
                }
                ContextCompat.startForegroundService(context.applicationContext, intent)
                true
            }.onFailure { err ->
                Log.e(TAG, "Failed to launch DMS Foreground Service: ${err.message}", err)
            }.getOrDefault(false)

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context.applicationContext, LoeweDmsForegroundService::class.java)
                context.applicationContext.stopService(intent)
            }
            _isRunning.value = false
        }
    }
}
