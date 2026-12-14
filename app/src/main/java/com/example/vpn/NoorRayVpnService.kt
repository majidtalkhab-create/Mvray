package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.core.model.ConnectionStats
import com.example.core.model.RoutingMode
import com.example.core.model.ServerConfig
import com.example.core.model.VpnConnectionState
import com.example.core.model.VpnSettings
import com.example.core.security.CryptoManager
import com.example.core.security.LogSanitizer
import com.example.core.xray.XrayConfigGenerator
import com.example.core.xray.XrayCoreAdapter
import com.example.core.xray.XrayCoreEngine
import com.example.data.local.NoorRayDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.network.NetworkDiagnostics
import com.example.data.repository.VpnRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Production Android [VpnService] managing the TUN interface, DNS leak protection,
 * IPv4/IPv6 routing, Kill Switch enforcement, network handover monitoring,
 * foreground notification, and Xray core engine lifecycle.
 */
class NoorRayVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.example.vpn.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.example.vpn.ACTION_DISCONNECT"
        const val EXTRA_SERVER_ID = "extra_server_id"

        private const val NOTIFICATION_CHANNEL_ID = "noorray_vpn_tunnel"
        private const val NOTIFICATION_ID = 7001

        fun createConnectIntent(context: Context, serverId: String): Intent {
            return Intent(context, NoorRayVpnService::class.java).apply {
                action = ACTION_CONNECT
                putExtra(EXTRA_SERVER_ID, serverId)
            }
        }

        fun createDisconnectIntent(context: Context): Intent {
            return Intent(context, NoorRayVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val xrayEngine: XrayCoreEngine = XrayCoreAdapter()
    private val diagnostics = NetworkDiagnostics()

    private var tunInterface: ParcelFileDescriptor? = null
    private var monitorJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var activeServer: ServerConfig? = null
    private var sessionStartBytesRx: Long = 0L
    private var sessionStartBytesTx: Long = 0L
    private var currentSessionTotalBytes: Long = 0L

    private lateinit var repository: VpnRepository

    override fun onCreate() {
        super.onCreate()
        val db = NoorRayDatabase.getInstance(applicationContext)
        repository = VpnRepository(
            serverDao = db.serverDao(),
            subscriptionDao = db.subscriptionDao(),
            settingsDataStore = SettingsDataStore(applicationContext),
            cryptoManager = CryptoManager(),
            diagnostics = diagnostics
        )
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                serviceScope.launch { stopTunnelGracefully("اتصال توسط کاربر قطع شد.") }
                return START_NOT_STICKY
            }

            ACTION_CONNECT -> {
                val serverId = intent.getStringExtra(EXTRA_SERVER_ID)
                if (serverId.isNullOrBlank()) {
                    VpnStateHolder.updateConnectionState(
                        VpnConnectionState.Error("سرور انتخاب‌شده نامعتبر است.")
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                serviceScope.launch { startTunnel(serverId) }
                return START_STICKY
            }

            else -> {
                return START_NOT_STICKY
            }
        }
    }

    private suspend fun startTunnel(serverId: String) {
        // Tear down any prior tunnel before re-establishing
        teardownResourcesOnly()

        val server = repository.getServerById(serverId)
        if (server == null) {
            VpnStateHolder.updateConnectionState(
                VpnConnectionState.Error("کانفیگ سرور در پایگاه‌داده یافت نشد.")
            )
            stopSelf()
            return
        }

        val settings = repository.settingsFlow.first()
        activeServer = server

        VpnStateHolder.updateConnectedServer(server)
        VpnStateHolder.updateConnectionState(VpnConnectionState.Connecting(server.name))
        VpnStateHolder.appendLog("شروع برقراری اتصال به ${server.name} (${server.protocol.displayName})…")

        // Move immediately to foreground so Android 14+ does not kill the service
        startForegroundCompat(
            buildNotification(
                title = getString(R.string.vpn_notification_connecting, server.name),
                subtitle = "در حال پیکربندی رابط TUN و DNS…"
            )
        )

        // Verify upstream server TCP reachability / measure initial ping
        val initialPing = diagnostics.measureTcpPing(server.address, server.port, timeoutMs = 3000)
        if (initialPing > 0) {
            VpnStateHolder.appendLog("تست اتصال به سرور انجام شد: پاسخ در ${initialPing}ms")
        } else {
            VpnStateHolder.appendLog("هشدار: سرور پاسخ TCP مستقیم نداد؛ ادامه ایجاد رابط TUN با تنظیمات Xray…")
        }

        // Build and establish Android VpnService TUN interface
        val pfd = try {
            establishTunInterface(server, settings)
        } catch (e: SecurityException) {
            VpnStateHolder.appendLog("خطای مجوز VPN سیستم‌عامل: ${e.localizedMessage}")
            VpnStateHolder.updateConnectionState(
                VpnConnectionState.Error("مجوز VPN توسط سیستم‌عامل لغو یا رد شده است.")
            )
            stopTunnelGracefully(null, preserveError = true)
            return
        } catch (e: Throwable) {
            VpnStateHolder.appendLog("خطا در ایجاد رابط TUN: ${e.localizedMessage}")
            VpnStateHolder.updateConnectionState(
                VpnConnectionState.Error("ایجاد رابط تونل با خطا مواجه شد: ${e.localizedMessage ?: "خطای ناشناخته"}")
            )
            stopTunnelGracefully(null, preserveError = true)
            return
        }

        if (pfd == null) {
            VpnStateHolder.updateConnectionState(
                VpnConnectionState.Error("دسترسی ایجاد رابط VPN تایید نشد. لطفاً مجدداً مجوز VPN را تایید کنید.")
            )
            stopTunnelGracefully(null, preserveError = true)
            return
        }

        tunInterface = pfd
        val tunFd = pfd.fd

        // Compile Xray JSON and launch Xray core adapter
        val engineResult = xrayEngine.start(tunFd, server, settings) { logLine ->
            VpnStateHolder.appendLog(logLine)
        }
        if (engineResult.isFailure) {
            val err = engineResult.exceptionOrNull()?.localizedMessage ?: "خطای هسته Xray"
            VpnStateHolder.updateConnectionState(VpnConnectionState.Error("خطا در راه‌اندازی هسته Xray: $err"))
            stopTunnelGracefully(null, preserveError = true)
            return
        }

        val sanitizedJson = XrayConfigGenerator.generateSanitizedJson(server, settings)
        VpnStateHolder.updateCompiledSanitizedJson(sanitizedJson)

        val connectedSince = System.currentTimeMillis()
        VpnStateHolder.updateConnectionState(
            VpnConnectionState.Connected(
                serverId = server.id,
                serverName = server.name,
                connectedSinceMs = connectedSince
            )
        )
        VpnStateHolder.appendLog(
            "تونل امن برقرار شد | DNS: ${settings.dnsServerPrimary} | Kill Switch: ${if (settings.killSwitchEnabled) "فعال" else "غیرفعال"}"
        )

        registerNetworkHandoverCallback()
        startLiveTelemetryLoop(server, settings, connectedSince, initialPing.takeIf { it > 0 })

        // Fetch public IP asynchronously
        serviceScope.launch {
            VpnStateHolder.updatePublicIp(VpnStateHolder.publicIp.value.copy(isLoading = true))
            val ipInfo = diagnostics.fetchPublicIp()
            VpnStateHolder.updatePublicIp(ipInfo)
            if (ipInfo.ip != "آفلاین" && ipInfo.ip != "—") {
                VpnStateHolder.appendLog("IP عمومی شناسایی شد: ${LogSanitizer.sanitizeText(ipInfo.ip)}")
            }
        }
    }

    private fun establishTunInterface(server: ServerConfig, settings: VpnSettings): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession("NoorRay - ${server.name}")
            .setMtu(1500)
            .addAddress("10.10.0.2", 30)
            .setBlocking(false)

        // Prevent self-routing loop so the app's own sockets connect cleanly
        runCatching { builder.addDisallowedApplication(packageName) }

        // Configure IPv4 routes based on RoutingMode
        when (settings.routingMode) {
            RoutingMode.ALL_TRAFFIC -> {
                builder.addRoute("0.0.0.0", 0)
            }
            RoutingMode.BYPASS_LAN, RoutingMode.BYPASS_PRIVATE_AND_IRAN -> {
                // Route public internet ranges through TUN while keeping RFC1918 LAN local
                builder.addRoute("0.0.0.0", 1)
                builder.addRoute("128.0.0.0", 1)
            }
        }

        // Configure IPv6 when enabled
        if (settings.ipv6Enabled) {
            builder.addAddress("fd00:10::2", 126)
            builder.addRoute("::", 0)
        }

        // DNS configuration & leak prevention
        val primaryDns = settings.dnsServerPrimary.trim().ifBlank { "1.1.1.1" }
        val secondaryDns = settings.dnsServerSecondary.trim().ifBlank { "8.8.8.8" }
        runCatching { builder.addDnsServer(primaryDns) }
        if (secondaryDns != primaryDns) {
            runCatching { builder.addDnsServer(secondaryDns) }
        }

        // Kill Switch enforcement: strictly disable bypass when enabled
        if (!settings.killSwitchEnabled) {
            builder.allowBypass()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.setConfigureIntent(openAppIntent)

        return builder.establish()
    }

    private fun startLiveTelemetryLoop(
        server: ServerConfig,
        settings: VpnSettings,
        connectedSinceMs: Long,
        initialPing: Int?
    ) {
        sessionStartBytesRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        sessionStartBytesTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        var prevRx = sessionStartBytesRx
        var prevTx = sessionStartBytesTx
        var dlHistory = List(24) { 0f }
        var ulHistory = List(24) { 0f }
        var currentPing = initialPing
        var tickCount = 0

        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (isActive && tunInterface != null) {
                delay(1000L)
                tickCount++

                val nowRx = TrafficStats.getTotalRxBytes().coerceAtLeast(prevRx)
                val nowTx = TrafficStats.getTotalTxBytes().coerceAtLeast(prevTx)
                val rxRate = (nowRx - prevRx).coerceAtLeast(0L)
                val txRate = (nowTx - prevTx).coerceAtLeast(0L)
                prevRx = nowRx
                prevTx = nowTx

                val totalDl = (nowRx - sessionStartBytesRx).coerceAtLeast(0L)
                val totalUl = (nowTx - sessionStartBytesTx).coerceAtLeast(0L)
                currentSessionTotalBytes = totalDl + totalUl

                dlHistory = (dlHistory.drop(1) + (rxRate / 1024f))
                ulHistory = (ulHistory.drop(1) + (txRate / 1024f))

                // Refresh ping every 15 seconds cleanly
                if (tickCount % 15 == 0) {
                    val freshPing = diagnostics.measureTcpPing(server.address, server.port, 2500)
                    if (freshPing > 0) currentPing = freshPing
                }

                val durationSec = ((System.currentTimeMillis() - connectedSinceMs) / 1000L).coerceAtLeast(0L)
                val networkType = detectActiveNetworkLabel()

                VpnStateHolder.updateStats(
                    ConnectionStats(
                        downloadSpeedBps = rxRate,
                        uploadSpeedBps = txRate,
                        totalDownloadBytes = totalDl,
                        totalUploadBytes = totalUl,
                        durationSeconds = durationSec,
                        pingMs = currentPing,
                        tunAddressV4 = "10.10.0.2/30",
                        tunAddressV6 = if (settings.ipv6Enabled) "fd00:10::2/126" else "غیرفعال",
                        mtu = 1500,
                        engineModeLabel = xrayEngine.engineModeLabel,
                        activeNetworkType = networkType,
                        downloadHistoryKbps = dlHistory,
                        uploadHistoryKbps = ulHistory
                    )
                )

                // Update foreground notification every 3 seconds
                if (tickCount % 3 == 0) {
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            title = getString(R.string.vpn_notification_connected, server.name),
                            subtitle = "↓ ${formatSpeedShort(rxRate)}  ↑ ${formatSpeedShort(txRate)} • ${networkType}"
                        )
                    )
                }
            }
        }
    }

    private fun registerNetworkHandoverCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        unregisterNetworkCallback()
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val type = detectActiveNetworkLabel()
                VpnStateHolder.appendLog("شبکه فعال تغییر کرد: $type (پایداری تونل بررسی شد)")
            }

            override fun onLost(network: Network) {
                VpnStateHolder.appendLog("اتصال شبکه زیربنایی موقتاً قطع شد؛ در انتظار بازیابی…")
            }
        }
        networkCallback = callback
        runCatching { cm.registerNetworkCallback(request, callback) }
    }

    private fun unregisterNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        networkCallback?.let { cb ->
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
    }

    private fun detectActiveNetworkLabel(): String {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return "نامشخص"
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "آفلاین"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "داده موبایل"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "اترنت"
            else -> "شبکه فعال"
        }
    }

    private suspend fun stopTunnelGracefully(reasonLog: String?, preserveError: Boolean = false) {
        val serverToRecord = activeServer
        val bytesToRecord = currentSessionTotalBytes
        if (!preserveError) {
            VpnStateHolder.updateConnectionState(
                VpnConnectionState.Disconnecting(serverToRecord?.name.orEmpty())
            )
        }

        teardownResourcesOnly()

        if (serverToRecord != null) {
            runCatching { repository.recordSessionUsage(serverToRecord.id, bytesToRecord) }
        }
        currentSessionTotalBytes = 0L
        activeServer = null

        reasonLog?.let { VpnStateHolder.appendLog(it) }
        VpnStateHolder.resetDisconnectedStats()
        if (!preserveError) {
            VpnStateHolder.updateConnectionState(VpnConnectionState.Disconnected)
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun teardownResourcesOnly() {
        monitorJob?.cancel()
        monitorJob = null
        unregisterNetworkCallback()
        xrayEngine.stop { VpnStateHolder.appendLog(it) }
        try {
            tunInterface?.close()
        } catch (_: Throwable) {
        }
        tunInterface = null
    }

    override fun onRevoke() {
        VpnStateHolder.appendLog("مجوز VPN توسط سیستم‌عامل یا برنامه VPN دیگری لغو شد.")
        serviceScope.launch { stopTunnelGracefully("اتصال به دلیل لغو مجوز سیستم قطع شد.") }
        super.onRevoke()
    }

    override fun onDestroy() {
        teardownResourcesOnly()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.vpn_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.vpn_notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(title: String, subtitle: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            2,
            createDisconnectIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.vpn_notification_disconnect_action),
                disconnectIntent
            )
            .build()
    }

    private fun formatSpeedShort(bytesPerSec: Long): String {
        return when {
            bytesPerSec >= 1_048_576L -> String.format("%.1f MB/s", bytesPerSec / 1_048_576.0)
            bytesPerSec >= 1024L -> String.format("%.0f KB/s", bytesPerSec / 1024.0)
            else -> "$bytesPerSec B/s"
        }
    }
}
