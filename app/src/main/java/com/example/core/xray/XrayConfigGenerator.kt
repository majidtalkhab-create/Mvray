package com.example.core.xray

import com.example.core.model.RoutingMode
import com.example.core.model.SecurityType
import com.example.core.model.ServerConfig
import com.example.core.model.TransportType
import com.example.core.model.VpnProtocol
import com.example.core.model.VpnSettings
import com.example.core.security.LogSanitizer
import org.json.JSONArray
import org.json.JSONObject

/**
 * Compiles any [ServerConfig] and [VpnSettings] into a standards-compliant Xray-core JSON document
 * supporting VLESS, VMess, Trojan, Shadowsocks, SOCKS5, HTTP, TLS, REALITY, XTLS Vision,
 * WebSocket, gRPC, Routing, DNS leak protection, and Fragmentation.
 */
object XrayConfigGenerator {

    fun generateXrayJson(server: ServerConfig, settings: VpnSettings): String {
        if (server.protocol == VpnProtocol.XRAY_JSON && server.rawConfig.trim().startsWith("{")) {
            return try {
                JSONObject(server.rawConfig).toString(2)
            } catch (_: Exception) {
                server.rawConfig
            }
        }

        val root = JSONObject()

        // 1. Log (privacy-safe warning level)
        root.put(
            "log",
            JSONObject().apply {
                put("loglevel", "warning")
                put("access", "none")
            }
        )

        // 2. DNS Configuration (leak prevention)
        root.put("dns", buildDnsConfig(settings))

        // 3. Local Inbounds (SOCKS5 + HTTP proxy for TUN bridge)
        root.put(
            "inbounds",
            JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("tag", "socks-in")
                        put("port", 10808)
                        put("listen", "127.0.0.1")
                        put("protocol", "socks")
                        put("settings", JSONObject().apply {
                            put("auth", "noauth")
                            put("udp", true)
                        })
                        put("sniffing", JSONObject().apply {
                            put("enabled", true)
                            put("destOverride", JSONArray(listOf("http", "tls", "quic")))
                            put("routeOnly", false)
                        })
                    }
                )
                put(
                    JSONObject().apply {
                        put("tag", "http-in")
                        put("port", 10809)
                        put("listen", "127.0.0.1")
                        put("protocol", "http")
                        put("sniffing", JSONObject().apply {
                            put("enabled", true)
                            put("destOverride", JSONArray(listOf("http", "tls")))
                        })
                    }
                )
            }
        )

        // 4. Outbounds (Proxy + Optional Fragment + Direct + Block)
        val outbounds = JSONArray()
        outbounds.put(buildProxyOutbound(server, settings))

        if (settings.fragmentationEnabled) {
            outbounds.put(
                JSONObject().apply {
                    put("tag", "fragment")
                    put("protocol", "freedom")
                    put("settings", JSONObject().apply {
                        put("fragment", JSONObject().apply {
                            put("packets", settings.fragmentPackets.ifBlank { "tlshello" })
                            put("length", settings.fragmentLength.ifBlank { "100-200" })
                            put("interval", settings.fragmentInterval.ifBlank { "10-20" })
                        })
                    })
                    put("streamSettings", JSONObject().apply {
                        put("sockopt", JSONObject().apply {
                            put("tcpNoDelay", true)
                        })
                    })
                }
            )
        }

        outbounds.put(
            JSONObject().apply {
                put("tag", "direct")
                put("protocol", "freedom")
                put("settings", JSONObject().apply {
                    put("domainStrategy", if (settings.ipv6Enabled) "UseIP" else "UseIPv4")
                })
            }
        )

        outbounds.put(
            JSONObject().apply {
                put("tag", "block")
                put("protocol", "blackhole")
                put("settings", JSONObject().apply {
                    put("response", JSONObject().put("type", "http"))
                })
            }
        )

        root.put("outbounds", outbounds)

        // 5. Routing Rules
        root.put("routing", buildRoutingConfig(settings))

        return root.toString(2)
    }

    /**
     * Generates the Xray JSON with all sensitive credentials masked for safe UI inspection or sharing.
     */
    fun generateSanitizedJson(server: ServerConfig, settings: VpnSettings): String {
        return LogSanitizer.sanitizeText(generateXrayJson(server, settings))
    }

    private fun buildDnsConfig(settings: VpnSettings): JSONObject {
        val servers = JSONArray().apply {
            put(settings.dnsServerPrimary.ifBlank { "1.1.1.1" })
            put(settings.dnsServerSecondary.ifBlank { "8.8.8.8" })
            if (settings.dnsLeakProtection) {
                put("https+local://1.1.1.1/dns-query")
            }
        }
        return JSONObject().apply {
            put("servers", servers)
            put("queryStrategy", if (settings.ipv6Enabled) "UseIP" else "UseIPv4")
            put("disableFallback", settings.dnsLeakProtection)
        }
    }

    private fun buildProxyOutbound(server: ServerConfig, settings: VpnSettings): JSONObject {
        val outbound = JSONObject()
        outbound.put("tag", "proxy")

        when (server.protocol) {
            VpnProtocol.VLESS -> {
                outbound.put("protocol", "vless")
                val user = JSONObject().apply {
                    put("id", server.credential)
                    put("encryption", server.method.ifBlank { "none" })
                    if (server.flow.isNotBlank()) put("flow", server.flow)
                }
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "vnext",
                        JSONArray().put(
                            JSONObject().apply {
                                put("address", server.address)
                                put("port", server.port)
                                put("users", JSONArray().put(user))
                            }
                        )
                    )
                )
            }

            VpnProtocol.VMESS -> {
                outbound.put("protocol", "vmess")
                val user = JSONObject().apply {
                    put("id", server.credential)
                    put("alterId", server.alterId)
                    put("security", server.method.ifBlank { "auto" })
                }
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "vnext",
                        JSONArray().put(
                            JSONObject().apply {
                                put("address", server.address)
                                put("port", server.port)
                                put("users", JSONArray().put(user))
                            }
                        )
                    )
                )
            }

            VpnProtocol.TROJAN -> {
                outbound.put("protocol", "trojan")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "servers",
                        JSONArray().put(
                            JSONObject().apply {
                                put("address", server.address)
                                put("port", server.port)
                                put("password", server.credential)
                            }
                        )
                    )
                )
            }

            VpnProtocol.SHADOWSOCKS -> {
                outbound.put("protocol", "shadowsocks")
                outbound.put(
                    "settings",
                    JSONObject().put(
                        "servers",
                        JSONArray().put(
                            JSONObject().apply {
                                put("address", server.address)
                                put("port", server.port)
                                put("method", server.method)
                                put("password", server.credential)
                            }
                        )
                    )
                )
            }

            VpnProtocol.SOCKS -> {
                outbound.put("protocol", "socks")
                val serverObj = JSONObject().apply {
                    put("address", server.address)
                    put("port", server.port)
                    if (server.credential.contains(":")) {
                        val user = server.credential.substringBefore(":")
                        val pass = server.credential.substringAfter(":")
                        put(
                            "users",
                            JSONArray().put(
                                JSONObject().put("user", user).put("pass", pass)
                            )
                        )
                    }
                }
                outbound.put("settings", JSONObject().put("servers", JSONArray().put(serverObj)))
            }

            VpnProtocol.HTTP -> {
                outbound.put("protocol", "http")
                val serverObj = JSONObject().apply {
                    put("address", server.address)
                    put("port", server.port)
                    if (server.credential.contains(":")) {
                        val user = server.credential.substringBefore(":")
                        val pass = server.credential.substringAfter(":")
                        put(
                            "users",
                            JSONArray().put(
                                JSONObject().put("user", user).put("pass", pass)
                            )
                        )
                    }
                }
                outbound.put("settings", JSONObject().put("servers", JSONArray().put(serverObj)))
            }

            VpnProtocol.XRAY_JSON -> {
                outbound.put("protocol", "vless")
            }
        }

        outbound.put("streamSettings", buildStreamSettings(server, settings))
        return outbound
    }

    private fun buildStreamSettings(server: ServerConfig, settings: VpnSettings): JSONObject {
        val stream = JSONObject()
        stream.put("network", server.transport.wireValue)
        stream.put("security", server.security.wireValue)

        when (server.security) {
            SecurityType.TLS -> {
                stream.put(
                    "tlsSettings",
                    JSONObject().apply {
                        if (server.sni.isNotBlank()) put("serverName", server.sni)
                        put("allowInsecure", server.allowInsecure)
                        if (server.fingerprint.isNotBlank()) put("fingerprint", server.fingerprint)
                        if (server.alpn.isNotBlank()) {
                            val alpnList = server.alpn.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            put("alpn", JSONArray(alpnList))
                        }
                    }
                )
            }

            SecurityType.REALITY -> {
                stream.put(
                    "realitySettings",
                    JSONObject().apply {
                        if (server.sni.isNotBlank()) put("serverName", server.sni)
                        put("fingerprint", server.fingerprint.ifBlank { "chrome" })
                        put("publicKey", server.realityPublicKey)
                        put("shortId", server.realityShortId)
                        put("spiderX", server.realitySpiderX.ifBlank { "/" })
                    }
                )
            }

            SecurityType.NONE -> Unit
        }

        when (server.transport) {
            TransportType.WEBSOCKET -> {
                stream.put(
                    "wsSettings",
                    JSONObject().apply {
                        put("path", server.path.ifBlank { "/" })
                        if (server.host.isNotBlank()) {
                            put("headers", JSONObject().put("Host", server.host))
                        }
                    }
                )
            }

            TransportType.GRPC -> {
                stream.put(
                    "grpcSettings",
                    JSONObject().apply {
                        put("serviceName", server.grpcServiceName.ifBlank { server.path })
                        put("multiMode", false)
                    }
                )
            }

            TransportType.HTTP_UPGRADE -> {
                stream.put(
                    "httpupgradeSettings",
                    JSONObject().apply {
                        put("path", server.path.ifBlank { "/" })
                        if (server.host.isNotBlank()) put("host", server.host)
                    }
                )
            }

            TransportType.XHTTP -> {
                stream.put(
                    "xhttpSettings",
                    JSONObject().apply {
                        put("path", server.path.ifBlank { "/" })
                        if (server.host.isNotBlank()) put("host", server.host)
                    }
                )
            }

            TransportType.TCP -> Unit
        }

        if (settings.fragmentationEnabled) {
            stream.put(
                "sockopt",
                JSONObject().apply {
                    put("dialerProxy", "fragment")
                    put("tcpKeepAliveIdle", 100)
                }
            )
        }

        return stream
    }

    private fun buildRoutingConfig(settings: VpnSettings): JSONObject {
        val rules = JSONArray()

        // Always bypass local loopback and private DNS when configured
        if (settings.routingMode == RoutingMode.BYPASS_LAN ||
            settings.routingMode == RoutingMode.BYPASS_PRIVATE_AND_IRAN
        ) {
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ip", JSONArray(listOf("geoip:private")))
                    put("outboundTag", "direct")
                }
            )
        }

        if (settings.routingMode == RoutingMode.BYPASS_PRIVATE_AND_IRAN) {
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("domain", JSONArray(listOf("regexp:.*\\.ir$", "geosite:ir")))
                    put("outboundTag", "direct")
                }
            )
        }

        // Default catch-all route to proxy
        rules.put(
            JSONObject().apply {
                put("type", "field")
                put("port", "0-65535")
                put("outboundTag", "proxy")
            }
        )

        return JSONObject().apply {
            put("domainStrategy", "IPIfNonMatch")
            put("rules", rules)
        }
    }
}
