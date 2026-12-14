package com.example.data.network

import com.example.core.model.ConfigIpGeoInfo
import com.example.core.model.PublicIpInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Performs real TCP latency tests, config IP geolocation lookups,
 * public IP lookups, and HTTP subscription downloads.
 */
class NetworkDiagnostics {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val geoCache = ConcurrentHashMap<String, ConfigIpGeoInfo>()

    /**
     * Measures real TCP handshake latency to [host]:[port].
     * Returns latency in milliseconds, or -1 if unreachable/timed out.
     */
    suspend fun measureTcpPing(host: String, port: Int, timeoutMs: Int = 3500): Int =
        withContext(Dispatchers.IO) {
            if (host.isBlank() || port !in 1..65535) return@withContext -1
            val startNs = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                }
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt()
                elapsedMs.coerceAtLeast(1)
            } catch (_: Exception) {
                -1
            }
        }

    /**
     * Resolves a config's domain or IP [address] to its real IP and queries HTTPS geolocation
     * endpoints to determine the server's actual country code, country name, city, and ISP.
     */
    suspend fun resolveConfigIpCountry(address: String): ConfigIpGeoInfo? = withContext(Dispatchers.IO) {
        val cleanHost = address.trim().removePrefix("[").removeSuffix("]")
        if (cleanHost.isBlank() || cleanHost == "custom-xray") return@withContext null

        geoCache[cleanHost.lowercase()]?.let { return@withContext it }

        val resolvedIp = try {
            InetAddress.getByName(cleanHost).hostAddress ?: cleanHost
        } catch (_: Exception) {
            cleanHost
        }

        geoCache[resolvedIp]?.let { cached ->
            geoCache[cleanHost.lowercase()] = cached
            return@withContext cached
        }

        // Primary lookup: ipwho.is (HTTPS, no key required)
        val primary = queryIpWhoIs(resolvedIp)
        if (primary != null) {
            geoCache[resolvedIp] = primary
            geoCache[cleanHost.lowercase()] = primary
            return@withContext primary
        }

        // Secondary fallback: ipapi.co (HTTPS)
        val fallback = queryIpApiCo(resolvedIp)
        if (fallback != null) {
            geoCache[resolvedIp] = fallback
            geoCache[cleanHost.lowercase()] = fallback
            return@withContext fallback
        }

        null
    }

    private fun queryIpWhoIs(ip: String): ConfigIpGeoInfo? {
        return try {
            val req = Request.Builder()
                .url("https://ipwho.is/$ip")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                if (!json.optBoolean("success", false)) return null
                val code = json.optString("country_code", "").uppercase().trim()
                if (code.length != 2) return null
                ConfigIpGeoInfo(
                    resolvedIp = json.optString("ip", ip).ifBlank { ip },
                    countryCode = code,
                    countryName = json.optString("country", code),
                    city = json.optString("city", ""),
                    isp = json.optJSONObject("connection")?.optString("isp", "").orEmpty()
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryIpApiCo(ip: String): ConfigIpGeoInfo? {
        return try {
            val req = Request.Builder()
                .url("https://ipapi.co/$ip/json/")
                .header("Accept", "application/json")
                .header("User-Agent", "NoorRay-Android/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                if (json.optBoolean("error", false)) return null
                val code = json.optString("country_code", "").uppercase().trim()
                if (code.length != 2) return null
                ConfigIpGeoInfo(
                    resolvedIp = json.optString("ip", ip).ifBlank { ip },
                    countryCode = code,
                    countryName = json.optString("country_name", code),
                    city = json.optString("city", ""),
                    isp = json.optString("org", "")
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Fetches the device's current public IP and geo metadata from real HTTP endpoints.
     */
    suspend fun fetchPublicIp(): PublicIpInfo = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://ipwho.is/")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    if (json.optBoolean("success", true)) {
                        val ip = json.optString("ip", "—")
                        val country = json.optString("country", "")
                        val code = json.optString("country_code", "")
                        val isp = json.optJSONObject("connection")?.optString("isp", "").orEmpty()
                        return@withContext PublicIpInfo(
                            ip = ip,
                            country = country,
                            countryCode = code,
                            isp = isp,
                            isLoading = false
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to secondary endpoint
        }

        try {
            val fallbackReq = Request.Builder()
                .url("https://api.ipify.org?format=json")
                .build()
            client.newCall(fallbackReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    return@withContext PublicIpInfo(
                        ip = json.optString("ip", "—"),
                        isLoading = false
                    )
                }
            }
        } catch (_: Exception) {
            // Unreachable / offline
        }

        PublicIpInfo(ip = "آفلاین", isLoading = false)
    }

    /**
     * Fetches a remote V2Ray/Xray subscription URL over HTTPS/HTTP.
     */
    suspend fun fetchSubscriptionBody(url: String): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", true) && !trimmed.startsWith("http://", true)) {
            return@withContext Result.failure(IllegalArgumentException("آدرس اشتراک باید با https:// یا http:// شروع شود."))
        }
        try {
            val request = Request.Builder()
                .url(trimmed)
                .header("User-Agent", "NoorRay-Android/1.0 v2rayNG")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("خطای سرور اشتراک (کد ${response.code})")
                    )
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("پاسخ اشتراک خالی بود."))
                }
                Result.success(body)
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("خطا در دریافت اشتراک: ${e.localizedMessage ?: "عدم دسترسی به شبکه"}"))
        }
    }
}
