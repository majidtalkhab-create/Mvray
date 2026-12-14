package com.example.core.model

import java.util.UUID

enum class VpnProtocol(val displayName: String, val scheme: String) {
    VLESS("VLESS", "vless"),
    VMESS("VMess", "vmess"),
    TROJAN("Trojan", "trojan"),
    SHADOWSOCKS("Shadowsocks", "ss"),
    SOCKS("SOCKS5", "socks"),
    HTTP("HTTP Proxy", "http"),
    XRAY_JSON("Xray JSON", "json")
}

enum class TransportType(val wireValue: String, val label: String) {
    TCP("tcp", "TCP"),
    WEBSOCKET("ws", "WebSocket"),
    GRPC("grpc", "gRPC"),
    HTTP_UPGRADE("httpupgrade", "HTTPUpgrade"),
    XHTTP("xhttp", "XHTTP")
}

enum class SecurityType(val wireValue: String, val label: String) {
    NONE("none", "بدون رمزنگاری"),
    TLS("tls", "TLS"),
    REALITY("reality", "REALITY")
}

enum class RoutingMode(val id: String, val titleFa: String, val subtitleFa: String) {
    ALL_TRAFFIC("all", "همه ترافیک از VPN", "تمام ترافیک دستگاه از طریق تونل رمزنگاری‌شده عبور می‌کند"),
    BYPASS_LAN("bypass_lan", "عبور مستقیم شبکه محلی (LAN)", "آدرس‌های شبکه داخلی و روتر بدون VPN متصل می‌شوند"),
    BYPASS_PRIVATE_AND_IRAN(
        "bypass_iran",
        "عبور مستقیم شبکه محلی و آدرس‌های داخلی",
        "دامنه‌های .ir و رنج‌های خصوصی مستقیم و بقیه از تونل VPN"
    )
}

enum class ThemeMode(val id: String, val titleFa: String) {
    DARK("dark", "تاریک (پیشنهادی)"),
    LIGHT("light", "روشن"),
    SYSTEM("system", "مطابق سیستم")
}

enum class AppLanguage(val code: String, val title: String, val isRtl: Boolean) {
    PERSIAN("fa", "فارسی (RTL)", true),
    ENGLISH("en", "English (LTR)", false)
}

enum class ServerSortOption(val titleFa: String) {
    FASTEST_PING("سریع‌ترین پینگ"),
    NAME_ASC("نام سرور (الف تا ی)"),
    RECENTLY_USED("آخرین اتصال"),
    PROTOCOL("نوع پروتکل")
}

data class CountryInfo(
    val code: String,
    val flagEmoji: String,
    val nameFa: String,
    val nameEn: String
)

data class ServerConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: VpnProtocol,
    val address: String,
    val port: Int,
    val credential: String = "", // UUID for VLESS/VMess, password for Trojan/SS, user:pass for SOCKS/HTTP
    val method: String = "none", // Cipher for SS, security for VMess, encryption for VLESS
    val alterId: Int = 0,
    val transport: TransportType = TransportType.TCP,
    val security: SecurityType = SecurityType.NONE,
    val sni: String = "",
    val host: String = "",
    val path: String = "",
    val grpcServiceName: String = "",
    val flow: String = "", // e.g., xtls-rprx-vision
    val fingerprint: String = "chrome",
    val alpn: String = "",
    val realityPublicKey: String = "",
    val realityShortId: String = "",
    val realitySpiderX: String = "",
    val allowInsecure: Boolean = false,
    val rawConfig: String = "", // Full raw URI or raw Xray JSON
    val groupName: String = "عمومی",
    val subscriptionId: String? = null,
    val countryCode: String = "UN",
    val resolvedIp: String = "",
    val resolvedCity: String = "",
    val resolvedCountryName: String = "",
    val pingMs: Int? = null, // null = untested, -1 = timeout/unreachable
    val lastResponseTimeMs: Int? = null,
    val bytesUsed: Long = 0L,
    val lastConnectedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    /** Unique fingerprint used to detect duplicate servers safely. */
    fun deduplicationKey(): String {
        return "${protocol.name}|${address.lowercase().trim()}|$port|${credential.trim()}|${transport.wireValue}|${security.wireValue}|${sni.lowercase().trim()}|${path.trim()}"
    }

    val countryInfo: CountryInfo
        get() = CountryMapper.resolveByCode(countryCode, resolvedCountryName)

    val countryLocationLabel: String
        get() = buildString {
            append(countryInfo.nameFa)
            if (resolvedCity.isNotBlank()) {
                append(" • ")
                append(resolvedCity)
            }
        }
}

data class ConfigIpGeoInfo(
    val resolvedIp: String,
    val countryCode: String,
    val countryName: String,
    val city: String = "",
    val isp: String = ""
)

data class SubscriptionItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val autoUpdate: Boolean = true,
    val updateIntervalHours: Int = 24,
    val serverCount: Int = 0,
    val lastUpdatedAt: Long? = null,
    val lastError: String? = null
)

data class VpnSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: AppLanguage = AppLanguage.PERSIAN,
    val killSwitchEnabled: Boolean = true,
    val ipv6Enabled: Boolean = false,
    val dnsServerPrimary: String = "1.1.1.1",
    val dnsServerSecondary: String = "8.8.8.8",
    val dnsLeakProtection: Boolean = true,
    val routingMode: RoutingMode = RoutingMode.BYPASS_LAN,
    val fragmentationEnabled: Boolean = false,
    val fragmentPackets: String = "tlshello",
    val fragmentLength: String = "100-200",
    val fragmentInterval: String = "10-20",
    val autoUpdateSubscriptions: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val activeServerId: String? = null
)

sealed interface VpnConnectionState {
    data object Disconnected : VpnConnectionState
    data class Connecting(val serverName: String) : VpnConnectionState
    data class Connected(val serverId: String, val serverName: String, val connectedSinceMs: Long) : VpnConnectionState
    data class Disconnecting(val serverName: String) : VpnConnectionState
    data class Error(val messageFa: String) : VpnConnectionState
}

data class PublicIpInfo(
    val ip: String = "—",
    val country: String = "",
    val countryCode: String = "",
    val isp: String = "",
    val isLoading: Boolean = false
)

data class ConnectionStats(
    val downloadSpeedBps: Long = 0L,
    val uploadSpeedBps: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val totalUploadBytes: Long = 0L,
    val durationSeconds: Long = 0L,
    val pingMs: Int? = null,
    val tunAddressV4: String = "10.10.0.2/30",
    val tunAddressV6: String = "fd00:10::2/126",
    val mtu: Int = 1500,
    val engineModeLabel: String = "Xray Config + Android TUN",
    val activeNetworkType: String = "Wi-Fi",
    val downloadHistoryKbps: List<Float> = List(24) { 0f },
    val uploadHistoryKbps: List<Float> = List(24) { 0f }
)

sealed interface ValidationResult<out T> {
    data class Valid<T>(val data: T) : ValidationResult<T>
    data class Invalid(val reasonFa: String) : ValidationResult<Nothing>
}
