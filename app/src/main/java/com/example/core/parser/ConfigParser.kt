package com.example.core.parser

import com.example.core.model.CountryMapper
import com.example.core.model.SecurityType
import com.example.core.model.ServerConfig
import com.example.core.model.TransportType
import com.example.core.model.ValidationResult
import com.example.core.model.VpnProtocol
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Parses and strictly validates V2Ray / Xray configuration links and JSON documents:
 * VLESS, VMess, Trojan, Shadowsocks (SIP002 & Legacy), SOCKS5, HTTP Proxy, and Xray JSON.
 */
object ConfigParser {

    private val uuidRegex = Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    )
    private val hostRegex = Regex("^[a-zA-Z0-9._:\\-\\[\\]]+$")

    data class BatchParseResult(
        val validServers: List<ServerConfig>,
        val invalidCount: Int,
        val errors: List<String>
    )

    fun parseSingle(
        rawInput: String,
        groupName: String = "عمومی",
        subscriptionId: String? = null
    ): ValidationResult<ServerConfig> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult.Invalid("متن کانفیگ خالی است.")
        }

        return when {
            trimmed.startsWith("{") -> parseXrayJson(trimmed, groupName, subscriptionId)
            trimmed.startsWith("vless://", ignoreCase = true) -> parseVless(trimmed, groupName, subscriptionId)
            trimmed.startsWith("vmess://", ignoreCase = true) -> parseVmess(trimmed, groupName, subscriptionId)
            trimmed.startsWith("trojan://", ignoreCase = true) -> parseTrojan(trimmed, groupName, subscriptionId)
            trimmed.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(trimmed, groupName, subscriptionId)
            trimmed.startsWith("socks://", ignoreCase = true) ||
                trimmed.startsWith("socks5://", ignoreCase = true) -> parseSocks(trimmed, groupName, subscriptionId)
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> parseHttpProxy(trimmed, groupName, subscriptionId)
            else -> ValidationResult.Invalid("پروتکل پشتیبانی نمی‌شود. لینک باید با vless, vmess, trojan, ss, socks, http یا JSON معتبر شروع شود.")
        }
    }

    /**
     * Parses multi-line URI lists, Base64-encoded subscription bodies, or a single Xray JSON document.
     */
    fun parseBatch(
        rawPayload: String,
        groupName: String = "عمومی",
        subscriptionId: String? = null
    ): BatchParseResult {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) {
            return BatchParseResult(emptyList(), 1, listOf("ورودی خالی است."))
        }

        // Direct JSON file
        if (trimmed.startsWith("{")) {
            return when (val res = parseXrayJson(trimmed, groupName, subscriptionId)) {
                is ValidationResult.Valid -> BatchParseResult(listOf(res.data), 0, emptyList())
                is ValidationResult.Invalid -> BatchParseResult(emptyList(), 1, listOf(res.reasonFa))
            }
        }

        // Check if payload is Base64-encoded subscription content
        val normalizedText = if (!containsKnownScheme(trimmed)) {
            val decoded = decodeBase64Flexible(trimmed)
            if (decoded != null && containsKnownScheme(decoded)) decoded else trimmed
        } else {
            trimmed
        }

        val lines = normalizedText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        val valid = mutableListOf<ServerConfig>()
        val errors = mutableListOf<String>()

        for (line in lines) {
            when (val res = parseSingle(line, groupName, subscriptionId)) {
                is ValidationResult.Valid -> valid.add(res.data)
                is ValidationResult.Invalid -> errors.add(res.reasonFa)
            }
        }

        return BatchParseResult(
            validServers = valid,
            invalidCount = errors.size,
            errors = errors.distinct().take(5)
        )
    }

    fun validateServer(server: ServerConfig): ValidationResult<ServerConfig> {
        if (server.name.isBlank()) {
            return ValidationResult.Invalid("نام سرور نمی‌تواند خالی باشد.")
        }
        if (server.protocol != VpnProtocol.XRAY_JSON) {
            val hostError = validateHostAndPort(server.address, server.port)
            if (hostError != null) return ValidationResult.Invalid(hostError)
        }
        when (server.protocol) {
            VpnProtocol.VLESS, VpnProtocol.VMESS -> {
                if (server.credential.isBlank()) {
                    return ValidationResult.Invalid("شناسه UUID برای ${server.protocol.displayName} الزامی است.")
                }
                if (!uuidRegex.matches(server.credential.trim())) {
                    return ValidationResult.Invalid("فرمت UUID نامعتبر است (مثال: 123e4567-e89b-12d3-a456-426614174000).")
                }
            }
            VpnProtocol.TROJAN -> {
                if (server.credential.isBlank()) {
                    return ValidationResult.Invalid("رمز عبور Trojan الزامی است.")
                }
            }
            VpnProtocol.SHADOWSOCKS -> {
                if (server.credential.isBlank() || server.method.isBlank()) {
                    return ValidationResult.Invalid("روش رمزنگاری و رمز عبور Shadowsocks الزامی است.")
                }
            }
            VpnProtocol.XRAY_JSON -> {
                if (server.rawConfig.isBlank()) {
                    return ValidationResult.Invalid("محتوای Xray JSON خالی است.")
                }
                try {
                    JSONObject(server.rawConfig)
                } catch (_: Exception) {
                    return ValidationResult.Invalid("ساختار Xray JSON معتبر نیست.")
                }
            }
            VpnProtocol.SOCKS, VpnProtocol.HTTP -> Unit
        }
        if (server.security == SecurityType.REALITY && server.realityPublicKey.isBlank()) {
            return ValidationResult.Invalid("در حالت REALITY وارد کردن کلید عمومی (pbk) الزامی است.")
        }
        return ValidationResult.Valid(server)
    }

    private fun parseVless(
        uriText: String,
        groupName: String,
        subscriptionId: String?
    ): ValidationResult<ServerConfig> {
        return try {
            val uri = URI(uriText)
            val uuid = uri.userInfo?.trim().orEmpty()
            val host = uri.host?.trim().orEmpty()
            val port = uri.port
            val params = parseQueryParams(uri.rawQuery)
            val name = urlDecode(uri.rawFragment).ifBlank { "VLESS $host" }

            val security = parseSecurity(params["security"])
            val transport = parseTransport(params["type"])
            val server = ServerConfig(
                name = name,
                protocol = VpnProtocol.VLESS,
                address = host,
                port = port,
                credential = uuid,
                method = params["encryption"]?.ifBlank { "none" } ?: "none",
                transport = transport,
                security = security,
                sni = params["sni"].orEmpty(),
                host = params["host"].orEmpty(),
                path = urlDecode(params["path"]),
                grpcServiceName = params["serviceName"].orEmpty(),
                flow = params["flow"].orEmpty(),
                fingerprint = params["fp"]?.ifBlank { "chrome" } ?: "chrome",
                alpn = urlDecode(params["alpn"]),
                realityPublicKey = params["pbk"].orEmpty(),
                realityShortId = params["sid"].orEmpty(),
                realitySpiderX = urlDecode(params["spx"]),
                allowInsecure = params["allowInsecure"] == "1" || params["allowInsecure"] == "true",
                rawConfig = uriText,
                groupName = groupName,
                subscriptionId = subscriptionId,
                countryCode = CountryMapper.inferCountryCode(name, host)
            )
            validateServer(server)
        } catch (_: Exception) {
            ValidationResult.Invalid("ساختار لینک VLESS نامعتبر است.")
        }
    }

    private fun parseVmess(
        uriText: String,
        groupName: String,
        subscriptionId: String?
    ): ValidationResult<ServerConfig> {
        val encodedPart = uriText.substringAfter("://").trim()
        val jsonStr = decodeBase64Flexible(encodedPart)
            ?: return ValidationResult.Invalid("کدگذاری Base64 در لینک VMess نامعتبر است.")

        return try {
            val obj = JSONObject(jsonStr)
            val host = obj.optString("add").trim()
            val port = obj.optString("port").trim().toIntOrNull() ?: obj.optInt("port", -1)
            val uuid = obj.optString("id").trim()
            val alterId = obj.optString("aid").trim().toIntOrNull() ?: obj.optInt("aid", 0)
            val name = obj.optString("ps").trim().ifBlank { "VMess $host" }
            val net = obj.optString("net", "tcp")
            val tlsRaw = obj.optString("tls", "")
            val security = if (tlsRaw.equals("tls", true)) SecurityType.TLS else SecurityType.NONE

            val server = ServerConfig(
                name = name,
                protocol = VpnProtocol.VMESS,
                address = host,
                port = port,
                credential = uuid,
                method = obj.optString("scy", "auto").ifBlank { "auto" },
                alterId = alterId,
                transport = parseTransport(net),
                security = security,
                sni = obj.optString("sni", ""),
                host = obj.optString("host", ""),
                path = obj.optString("path", ""),
                grpcServiceName = if (net.equals("grpc", true)) obj.optString("path", "") else "",
                fingerprint = obj.optString("fp", "chrome").ifBlank { "chrome" },
                alpn = obj.optString("alpn", ""),
                rawConfig = uriText,
                groupName = groupName,
                subscriptionId = subscriptionId,
                countryCode = CountryMapper.inferCountryCode(name, host)
            )
            validateServer(server)
        } catch (_: Exception) {
            ValidationResult.Invalid("ساختار JSON داخلی لینک VMess نامعتبر است.")
        }
    }

    private fun parseTrojan(
        uriText: String,
        groupName: String,
        subscriptionId: String?
    ): ValidationResult<ServerConfig> {
        return try {
            val uri = URI(uriText)
            val password = urlDecode(uri.rawUserInfo)
            val host = uri.host?.trim().orEmpty()
            val port = uri.port
            val params = parseQueryParams(uri.rawQuery)
            val name = urlDecode(uri.rawFragment).ifBlank { "Trojan $host" }

            val security = parseSecurity(params["security"] ?: "tls")
            val transport = parseTransport(params["type"])
            val server = ServerConfig(
                name = name,
                protocol = VpnProtocol.TROJAN,
                address = host,
                port = port,
                credential = password,
                transport = transport,
                security = security,
                sni = params["sni"].orEmpty().ifBlank { params["peer"].orEmpty() },
                host = params["host"].orEmpty(),
                path = urlDecode(params["path"]),
                grpcServiceName = params["serviceName"].orEmpty(),
                fingerprint = params["fp"]?.ifBlank { "chrome" } ?: "chrome",
                alpn = urlDecode(params["alpn"]),
                realityPublicKey = params["pbk"].orEmpty(),
                realityShortId = params["sid"].orEmpty(),
                allowInsecure = params["allowInsecure"] == "1" || params["allowInsecure"] == "true",
                rawConfig = uriText,
                groupName = groupName,
                subscriptionId = subscriptionId,
                countryCode = CountryMapper.inferCountryCode(name, host)
            )
            validateServer(server)
        } catch (_: Exception) {
            ValidationResult.Invalid("ساختار لینک Trojan نامعتبر است.")
        }
    }

    private fun parseShadowsocks(
        uriText: String,
        groupName: String,
        subscriptionId: String?
    ): ValidationResult<ServerConfig> {
        return try {
            val withoutScheme = uriText.substringAfter("://")
            val fragment = withoutScheme.substringAfter('#', "")
            val mainPart = withoutScheme.substringBefore('#').substringBefore('?')
            val nameFromFrag = urlDecode(fragment)

            val method: String
            val password: String
            val host: String
            val port: Int

            if (mainPart.contains("@")) {
                // SIP002: base64(method:password)@host:port OR plain method:password@host:port
                val userPart = mainPart.substringBefore('@')
                val hostPortPart = mainPart.substringAfter('@')
                val decodedUser = if (userPart.contains(':')) userPart else (decodeBase64Flexible(userPart) ?: userPart)
                method = decodedUser.substringBefore(':').trim()
                password = decodedUser.substringAfter(':', "").trim()
                val hp = splitHostPort(hostPortPart)
                    ?: return ValidationResult.Invalid("آدرس یا پورت Shadowsocks نامعتبر است.")
                host = hp.first
                port = hp.second
            } else {
                // Legacy: ss://base64(method:password@host:port)
                val decoded = decodeBase64Flexible(mainPart)
                    ?: return ValidationResult.Invalid("کدگذاری Base64 در لینک Shadowsocks نامعتبر است.")
                val userPart = decoded.substringBeforeLast('@', "")
                val hostPortPart = decoded.substringAfterLast('@', "")
                if (userPart.isEmpty() || hostPortPart.isEmpty()) {
                    return ValidationResult.Invalid("فرمت لینک Shadowsocks ناقص است.")
                }
                method = userPart.substringBefore(':').trim()
                password = userPart.substringAfter(':', "").trim()
                val hp = splitHostPort(hostPortPart)
                    ?: return ValidationResult.Invalid("آدرس یا پورت Shadowsocks نامعتبر است.")
                host = hp.first
                port = hp.second
            }

            val name = nameFromFrag.ifBlank { "SS $host" }
            val server = ServerConfig(
                name = name,
                protocol = VpnProtocol.SHADOWSOCKS,
                address = host,
                port = port,
                credential = password,
                method = method,
                transport = TransportType.TCP,
                security = SecurityType.NONE,
                rawConfig = uriText,
                groupName = groupName,
                subscriptionId = subscriptionId,
                countryCode = CountryMapper.inferCountryCode(name, host)
            )
            validateServer(server)
        } catch (_: Exception) {
            ValidationResult.Invalid("ساختار لینک Shadowsocks نامعتبر است.")
        }
    }

    private fun parseSocks(
        uriText: String,
        groupName: String,
        subscriptionId: String?
    ): ValidationResult<ServerConfig> {
        return try {
            val normalized = if (uriText.startsWith("socks5://", true)) {
                "socks://" + uriText.substringAfter("://")
            } else uriText
            val uri = URI(normalized)
            val rawUser = uri.rawUserInfo.orEmpty()
            val credential = if (rawUser.isNotEmpty() && !rawUser.contains(':')) {
                decodeBase64Flexible(rawUser) ?: urlDecode(rawUser)
            } else {
                urlDecode(rawUser)
            }
            val host = uri.host?.trim().orEmpty()
            val port = uri.port
            val name = urlDecode(uri.rawFragment).ifBlank { "SOCKS5 $host" }

            val server = ServerConfig(
                name = name,
                protocol = VpnProtocol.SOCKS,
                address = host,
                port = port,
                credential = credential,
                transport = TransportType.TCP,
                security = SecurityType.NONE,
                rawConfig = uriText,
                groupName = groupName,
                subscriptionId = subscriptionId,
                countryCode = CountryMapper.inferCountryCode(name, host)
            )
            validateServer(server)
        } catch (_: Exception) {
            ValidationResult.Invalid("ساختار لینک SOCKS نامعتبر است.")
        }
    }

    private fun parseHttpProxy(
        uriText: String,
        groupName: String,
        subscriptionId: String?
    ): ValidationResult<ServerConfig> {
        return try {
            val uri = URI(uriText)
            val host = uri.host?.trim().orEmpty()
            val isTls = uri.scheme.equals("https", true)
            val port = if (uri.port > 0) uri.port else if (isTls) 443 else 80
            val credential = urlDecode(uri.rawUserInfo)
            val name = urlDecode(uri.rawFragment).ifBlank { "HTTP $host" }

            val server = ServerConfig(
                name = name,
                protocol = VpnProtocol.HTTP,
                address = host,
                port = port,
                credential = credential,
                transport = TransportType.TCP,
                security = if (isTls) SecurityType.TLS else SecurityType.NONE,
                sni = if (isTls) host else "",
                rawConfig = uriText,
                groupName = groupName,
                subscriptionId = subscriptionId,
                countryCode = CountryMapper.inferCountryCode(name, host)
            )
            validateServer(server)
        } catch (_: Exception) {
            ValidationResult.Invalid("ساختار لینک HTTP Proxy نامعتبر است.")
        }
    }

    private fun parseXrayJson(
        jsonText: String,
        groupName: String,
        subscriptionId: String?
    ): ValidationResult<ServerConfig> {
        return try {
            val root = JSONObject(jsonText)
            val outbounds = root.optJSONArray("outbounds")
                ?: return ValidationResult.Invalid("فایل Xray JSON باید شامل آرایه outbounds باشد.")
            if (outbounds.length() == 0) {
                return ValidationResult.Invalid("آرایه outbounds در Xray JSON خالی است.")
            }

            var primaryOutbound = outbounds.getJSONObject(0)
            for (i in 0 until outbounds.length()) {
                val item = outbounds.getJSONObject(i)
                val proto = item.optString("protocol").lowercase()
                if (proto in setOf("vless", "vmess", "trojan", "shadowsocks", "socks", "http")) {
                    primaryOutbound = item
                    break
                }
            }

            val protoName = primaryOutbound.optString("protocol", "xray").lowercase()
            val settings = primaryOutbound.optJSONObject("settings")
            var address = "custom-xray"
            var port = 443
            var credential = ""

            val vnext = settings?.optJSONArray("vnext")?.optJSONObject(0)
            val servers = settings?.optJSONArray("servers")?.optJSONObject(0)
            if (vnext != null) {
                address = vnext.optString("address", address)
                port = vnext.optInt("port", port)
                credential = vnext.optJSONArray("users")?.optJSONObject(0)?.optString("id", "").orEmpty()
            } else if (servers != null) {
                address = servers.optString("address", address)
                port = servers.optInt("port", port)
                credential = servers.optString("password", "")
            }

            val stream = primaryOutbound.optJSONObject("streamSettings")
            val transport = parseTransport(stream?.optString("network"))
            val security = parseSecurity(stream?.optString("security"))
            val remarks = root.optString("remarks").ifBlank {
                primaryOutbound.optString("tag").ifBlank { "Xray ${protoName.uppercase()} ($address)" }
            }

            val server = ServerConfig(
                name = remarks,
                protocol = VpnProtocol.XRAY_JSON,
                address = address,
                port = port.coerceIn(1, 65535),
                credential = credential,
                transport = transport,
                security = security,
                rawConfig = root.toString(2),
                groupName = groupName,
                subscriptionId = subscriptionId,
                countryCode = CountryMapper.inferCountryCode(remarks, address)
            )
            ValidationResult.Valid(server)
        } catch (_: Exception) {
            ValidationResult.Invalid("ساختار فایل Xray JSON معتبر نیست.")
        }
    }

    /** Generates a clean shareable URI for supported protocols. */
    fun exportToUri(server: ServerConfig): String {
        if (server.protocol == VpnProtocol.XRAY_JSON) return server.rawConfig
        if (server.rawConfig.isNotBlank() && !server.rawConfig.startsWith("{")) return server.rawConfig
        val encodedName = URLEncoder.encode(server.name, "UTF-8").replace("+", "%20")
        return when (server.protocol) {
            VpnProtocol.VLESS -> {
                val query = buildList {
                    add("encryption=${server.method.ifBlank { "none" }}")
                    add("security=${server.security.wireValue}")
                    add("type=${server.transport.wireValue}")
                    if (server.sni.isNotBlank()) add("sni=${server.sni}")
                    if (server.host.isNotBlank()) add("host=${server.host}")
                    if (server.path.isNotBlank()) add("path=${URLEncoder.encode(server.path, "UTF-8")}")
                    if (server.grpcServiceName.isNotBlank()) add("serviceName=${server.grpcServiceName}")
                    if (server.flow.isNotBlank()) add("flow=${server.flow}")
                    if (server.fingerprint.isNotBlank()) add("fp=${server.fingerprint}")
                    if (server.realityPublicKey.isNotBlank()) add("pbk=${server.realityPublicKey}")
                    if (server.realityShortId.isNotBlank()) add("sid=${server.realityShortId}")
                }.joinToString("&")
                "vless://${server.credential}@${server.address}:${server.port}?$query#$encodedName"
            }
            VpnProtocol.VMESS -> {
                val json = JSONObject().apply {
                    put("v", "2")
                    put("ps", server.name)
                    put("add", server.address)
                    put("port", server.port.toString())
                    put("id", server.credential)
                    put("aid", server.alterId.toString())
                    put("scy", server.method.ifBlank { "auto" })
                    put("net", server.transport.wireValue)
                    put("host", server.host)
                    put("path", server.path)
                    put("tls", if (server.security == SecurityType.TLS) "tls" else "")
                    put("sni", server.sni)
                    put("fp", server.fingerprint)
                }
                "vmess://${encodeBase64(json.toString())}"
            }
            VpnProtocol.TROJAN -> {
                val query = buildList {
                    add("security=${server.security.wireValue}")
                    add("type=${server.transport.wireValue}")
                    if (server.sni.isNotBlank()) add("sni=${server.sni}")
                    if (server.host.isNotBlank()) add("host=${server.host}")
                    if (server.path.isNotBlank()) add("path=${URLEncoder.encode(server.path, "UTF-8")}")
                }.joinToString("&")
                "trojan://${URLEncoder.encode(server.credential, "UTF-8")}@${server.address}:${server.port}?$query#$encodedName"
            }
            VpnProtocol.SHADOWSOCKS -> {
                val userInfo = encodeBase64("${server.method}:${server.credential}")
                "ss://$userInfo@${server.address}:${server.port}#$encodedName"
            }
            VpnProtocol.SOCKS -> {
                val auth = if (server.credential.isNotBlank()) "${server.credential}@" else ""
                "socks://$auth${server.address}:${server.port}#$encodedName"
            }
            VpnProtocol.HTTP -> {
                val scheme = if (server.security == SecurityType.TLS) "https" else "http"
                val auth = if (server.credential.isNotBlank()) "${server.credential}@" else ""
                "$scheme://$auth${server.address}:${server.port}#$encodedName"
            }
            VpnProtocol.XRAY_JSON -> server.rawConfig
        }
    }

    private fun validateHostAndPort(host: String, port: Int): String? {
        if (host.isBlank() || !hostRegex.matches(host)) {
            return "آدرس سرور (Host/IP) نامعتبر است."
        }
        if (port !in 1..65535) {
            return "شماره پورت باید بین ۱ تا ۶۵۵۳۵ باشد."
        }
        return null
    }

    private fun parseTransport(value: String?): TransportType {
        return when (value?.lowercase()?.trim()) {
            "ws", "websocket" -> TransportType.WEBSOCKET
            "grpc" -> TransportType.GRPC
            "httpupgrade" -> TransportType.HTTP_UPGRADE
            "xhttp", "splithttp" -> TransportType.XHTTP
            else -> TransportType.TCP
        }
    }

    private fun parseSecurity(value: String?): SecurityType {
        return when (value?.lowercase()?.trim()) {
            "reality" -> SecurityType.REALITY
            "tls", "xtls" -> SecurityType.TLS
            else -> SecurityType.NONE
        }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else pair.substring(0, idx) to pair.substring(idx + 1)
        }.toMap()
    }

    private fun splitHostPort(hostPort: String): Pair<String, Int>? {
        val trimmed = hostPort.trim()
        return if (trimmed.startsWith("[")) {
            val closeIdx = trimmed.indexOf(']')
            if (closeIdx == -1) return null
            val host = trimmed.substring(1, closeIdx)
            val portStr = trimmed.substring(closeIdx + 1).removePrefix(":")
            val port = portStr.toIntOrNull() ?: return null
            host to port
        } else {
            val colonIdx = trimmed.lastIndexOf(':')
            if (colonIdx <= 0) return null
            val host = trimmed.substring(0, colonIdx)
            val port = trimmed.substring(colonIdx + 1).toIntOrNull() ?: return null
            host to port
        }
    }

    private fun containsKnownScheme(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("vless://") ||
            lower.contains("vmess://") ||
            lower.contains("trojan://") ||
            lower.contains("ss://") ||
            lower.contains("socks://") ||
            lower.contains("socks5://") ||
            lower.contains("http://") ||
            lower.contains("https://")
    }

    private fun urlDecode(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }
    }

    fun decodeBase64Flexible(input: String): String? {
        val cleaned = input.trim().replace("\n", "").replace("\r", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        val standard = cleaned.replace('-', '+').replace('_', '/')
        val padded = when (standard.length % 4) {
            2 -> "$standard=="
            3 -> "$standard="
            else -> standard
        }
        return try {
            val bytes = java.util.Base64.getDecoder().decode(padded)
            String(bytes, Charsets.UTF_8)
        } catch (_: Throwable) {
            try {
                val bytes = android.util.Base64.decode(padded, android.util.Base64.DEFAULT)
                String(bytes, Charsets.UTF_8)
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun encodeBase64(input: String): String {
        val bytes = input.toByteArray(Charsets.UTF_8)
        return try {
            java.util.Base64.getEncoder().encodeToString(bytes)
        } catch (_: Throwable) {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }
    }
}
