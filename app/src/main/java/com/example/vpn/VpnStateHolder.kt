package com.example.vpn

import com.example.core.model.ConnectionStats
import com.example.core.model.PublicIpInfo
import com.example.core.model.ServerConfig
import com.example.core.model.VpnConnectionState
import com.example.core.security.LogSanitizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Process-scoped state holder shared between [NoorRayVpnService] and the Compose UI layer.
 * Ensures seamless state recovery when the Activity is closed and reopened while VPN stays active.
 */
object VpnStateHolder {

    private val _connectionState = MutableStateFlow<VpnConnectionState>(VpnConnectionState.Disconnected)
    val connectionState: StateFlow<VpnConnectionState> = _connectionState.asStateFlow()

    private val _connectedServer = MutableStateFlow<ServerConfig?>(null)
    val connectedServer: StateFlow<ServerConfig?> = _connectedServer.asStateFlow()

    private val _stats = MutableStateFlow(ConnectionStats())
    val stats: StateFlow<ConnectionStats> = _stats.asStateFlow()

    private val _publicIp = MutableStateFlow(PublicIpInfo())
    val publicIp: StateFlow<PublicIpInfo> = _publicIp.asStateFlow()

    private val _sanitizedLogs = MutableStateFlow<List<String>>(emptyList())
    val sanitizedLogs: StateFlow<List<String>> = _sanitizedLogs.asStateFlow()

    private val _compiledSanitizedJson = MutableStateFlow("")
    val compiledSanitizedJson: StateFlow<String> = _compiledSanitizedJson.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun updateConnectionState(state: VpnConnectionState) {
        _connectionState.value = state
    }

    fun updateConnectedServer(server: ServerConfig?) {
        _connectedServer.value = server
    }

    fun updateStats(stats: ConnectionStats) {
        _stats.value = stats
    }

    fun updatePublicIp(info: PublicIpInfo) {
        _publicIp.value = info
    }

    fun updateCompiledSanitizedJson(json: String) {
        _compiledSanitizedJson.value = LogSanitizer.sanitizeText(json)
    }

    fun appendLog(message: String) {
        val timestamp = timeFormat.format(Date())
        val safeLine = "[$timestamp] ${LogSanitizer.sanitizeText(message)}"
        val current = _sanitizedLogs.value
        _sanitizedLogs.value = (current + safeLine).takeLast(60)
    }

    fun resetDisconnectedStats() {
        _stats.value = ConnectionStats()
        _connectedServer.value = null
    }
}
