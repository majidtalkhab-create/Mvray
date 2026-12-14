package com.example

import com.example.core.model.SecurityType
import com.example.core.model.TransportType
import com.example.core.model.ValidationResult
import com.example.core.model.VpnProtocol
import com.example.core.model.VpnSettings
import com.example.core.parser.ConfigParser
import com.example.core.security.LogSanitizer
import com.example.core.xray.XrayConfigGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class ConfigAndXrayUnitTest {

    @Test
    fun parseVlessRealityVision_succeedsAndGeneratesValidXrayJson() {
        val uri = "vless://123e4567-e89b-12d3-a456-426614174000@de.example.com:443" +
            "?encryption=none&security=reality&pbk=AbCdEf123456789&sid=a1b2c3&sni=www.google.com" +
            "&fp=chrome&flow=xtls-rprx-vision&type=tcp#Germany-Reality"

        val result = ConfigParser.parseSingle(uri)
        assertTrue(result is ValidationResult.Valid)
        val server = (result as ValidationResult.Valid).data

        assertEquals(VpnProtocol.VLESS, server.protocol)
        assertEquals("de.example.com", server.address)
        assertEquals(443, server.port)
        assertEquals(SecurityType.REALITY, server.security)
        assertEquals("xtls-rprx-vision", server.flow)
        assertEquals("DE", server.countryCode)

        val settings = VpnSettings(fragmentationEnabled = true, ipv6Enabled = true)
        val rawJson = XrayConfigGenerator.generateXrayJson(server, settings)
        assertTrue(rawJson.contains("\"protocol\": \"vless\""))
        assertTrue(rawJson.contains("\"realitySettings\""))
        assertTrue(rawJson.contains("\"dialerProxy\": \"fragment\""))

        val sanitized = XrayConfigGenerator.generateSanitizedJson(server, settings)
        assertFalse(sanitized.contains("123e4567-e89b-12d3-a456-426614174000"))
        assertFalse(sanitized.contains("AbCdEf123456789"))
    }

    @Test
    fun parseVmessTrojanShadowsocksAndSocks_allValidateProperly() {
        val vmessJson = """{"v":"2","ps":"NL-WS","add":"nl.example.org","port":"443","id":"123e4567-e89b-12d3-a456-426614174000","aid":"0","net":"ws","host":"cdn.example.org","path":"/ws","tls":"tls"}"""
        val vmessUri = "vmess://${Base64.getEncoder().encodeToString(vmessJson.toByteArray())}"
        val vmessRes = ConfigParser.parseSingle(vmessUri) as ValidationResult.Valid
        assertEquals(VpnProtocol.VMESS, vmessRes.data.protocol)
        assertEquals(TransportType.WEBSOCKET, vmessRes.data.transport)
        assertEquals("NL", vmessRes.data.countryCode)

        val trojanUri = "trojan://superSecretPass@fr.example.net:443?security=tls&sni=fr.example.net&type=grpc&serviceName=grpcSvc#France-gRPC"
        val trojanRes = ConfigParser.parseSingle(trojanUri) as ValidationResult.Valid
        assertEquals(VpnProtocol.TROJAN, trojanRes.data.protocol)
        assertEquals(TransportType.GRPC, trojanRes.data.transport)
        assertEquals("grpcSvc", trojanRes.data.grpcServiceName)

        val ssUser = Base64.getEncoder().encodeToString("aes-256-gcm:myStrongPass".toByteArray())
        val ssUri = "ss://$ssUser@us.example.com:8388#USA-SS"
        val ssRes = ConfigParser.parseSingle(ssUri) as ValidationResult.Valid
        assertEquals(VpnProtocol.SHADOWSOCKS, ssRes.data.protocol)
        assertEquals("aes-256-gcm", ssRes.data.method)

        val socksRes = ConfigParser.parseSingle("socks://user:pass@1.2.3.4:1080#MySocks") as ValidationResult.Valid
        assertEquals(VpnProtocol.SOCKS, socksRes.data.protocol)
        assertEquals(1080, socksRes.data.port)
    }

    @Test
    fun parseInvalidConfigs_rejectsGracefully() {
        val badUuid = ConfigParser.parseSingle("vless://not-a-uuid@example.com:443#Bad")
        assertTrue(badUuid is ValidationResult.Invalid)

        val badPort = ConfigParser.parseSingle("trojan://secret@example.com:99999#BadPort")
        assertTrue(badPort is ValidationResult.Invalid)

        val unknownScheme = ConfigParser.parseSingle("ftp://example.com:21")
        assertTrue(unknownScheme is ValidationResult.Invalid)
    }

    @Test
    fun logSanitizer_masksUrlsAndSecrets() {
        val masked = LogSanitizer.maskUrl("https://sub.example.com/api/v1/client/subscribe?token=secret123456")
        assertFalse(masked.contains("secret123456"))
        assertTrue(masked.startsWith("https://sub.example.com/"))
    }
}
